package io.github.abdurazaaqmohammed.ui.editor;

import io.github.abdurazaaqmohammed.ui.editor.hex.HexEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorSaveState;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.CRC32;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * HexEditorActivity dialog tail (Wave F): the eleven former raw
 * MaterialAlertDialogBuilder sites now go through BaseDialog +
 * DialogUtil.showHorizontal with the activity-local applyDialogChrome
 * helper (title/message/all buttons under the seeded app font, buttons
 * at 48dp). Legs drive the real dialogs and assert both chrome and the
 * production handler outcomes (type selection, copy formats, delete +
 * undo, range selection, paste, revert, goto, discard save/minimize/
 * delete, and large-file enable-editing).
 */
public class HexEditorDialogsInstrumentedTest {

    private static final byte[] FIXTURE = {
            0x12, 0x34, 0x56, 0x78, (byte) 0x9A, (byte) 0xBC, (byte) 0xDE, (byte) 0xF0,
            0x11, 0x22, 0x33, 0x44, 0x55, 0x66, 0x77, (byte) 0x88
    };

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final List<Activity> activities = new ArrayList<>();
    private final List<File> files = new ArrayList<>();
    private Context context;
    private MainActivity main;
    private HexEditorActivity activity;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
    private int min48Px;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        min48Px = (int) (48 * context.getResources().getDisplayMetrics().density + 0.5f);

        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false).commit();
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation().executeShellCommand(
                "appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            while (input.read(buffer) != -1) { /* wait for appops */ }
        }

        main = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        activities.add(main);
        instrumentation.waitForIdleSync();

        // Seed the bundled app font: copy fonts/mono.ttf into the cache
        // dir, point AppFont.PREF_KEY at it (the snapshot predates this,
        // so tearDown's restore covers it) and invalidate the cached
        // typeface before any HexEditorActivity is created.
        fontFile = File.createTempFile("hex-dialogs-font-", ".ttf", context.getCacheDir());
        files.add(fontFile);
        try (InputStream input = context.getAssets().open("fonts/mono.ttf");
             FileOutputStream output = new FileOutputStream(fontFile)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
        }
        assertTrue("App font preference saved", prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit());
        instrumentation.runOnMainSync(() -> AppFont.invalidate());
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() {
        instrumentation.runOnMainSync(() -> {
            for (int i = activities.size() - 1; i >= 0; i--) {
                Activity a = activities.get(i);
                if (a != main) MinimizedEditors.unregister(a);
                if (!a.isDestroyed()) a.finish();
            }
        });
        instrumentation.waitForIdleSync();
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
            });
            instrumentation.waitForIdleSync();
        }
        for (File file : files) {
            if (file.exists()) file.delete();
        }
    }

    // ------------------------------------------------------------------
    // T1: data-type dropdowns (search + replace)
    // ------------------------------------------------------------------

    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void dropdownDialogsSelectTypes() throws Exception {
        HexEditorActivity a = open(fixtureFile());
        assertEquals(0, searchIntField(a, "searchTypeIndex"));
        assertEquals("Hex Text", textOfViewOnMain(activityView(R.id.searchType)));

        clickView(activityView(R.id.searchType));
        View dialog = pollDialogByTitle(context.getString(R.string.data_type), 20_000);
        assertNotNull("Search data-type dialog shown", dialog);
        awaitButtonsAtLeast48(dialog, android.R.id.button2);
        assertTitleChrome(dialog, context.getString(R.string.data_type), null);
        assertButtonChrome(dialog, android.R.id.button2, context.getString(android.R.string.cancel));

        // DATA_TYPES order mirrors the TYPE_* constants: UTF-8 is index 3.
        clickDialogRowByText(dialog, "UTF-8 String");
        assertNull("Data-type dialog dismissed after selection",
                pollDialogByTitle(context.getString(R.string.data_type), 0));
        assertEquals("UTF-8 String", textOfViewOnMain(activityView(R.id.searchType)));
        assertEquals(3, searchIntField(a, "searchTypeIndex"));
        // endianApplies(TYPE_UTF8) is false in production wiring.
        assertFalse("UTF-8 does not apply the big-endian toggle",
                enabledOnMain(activityView(R.id.searchBigEndian)));

        // Re-drive and cancel: selection unchanged.
        clickView(activityView(R.id.searchType));
        dialog = pollDialogByTitle(context.getString(R.string.data_type), 20_000);
        assertNotNull("Search data-type dialog re-shown", dialog);
        clickButton(dialog, android.R.id.button2);
        assertEquals("UTF-8 String", textOfViewOnMain(activityView(R.id.searchType)));
        assertEquals(3, searchIntField(a, "searchTypeIndex"));

        // Replace dropdown: expand the replace area first (replaceArea
        // starts GONE), then the identical flow against replaceTypeIndex.
        clickView(activityView(R.id.replaceHeaderRow));
        assertEquals(0, searchIntField(a, "replaceTypeIndex"));
        clickView(activityView(R.id.replaceType));
        dialog = pollDialogByTitle(context.getString(R.string.replace_data_type), 20_000);
        assertNotNull("Replace data-type dialog shown", dialog);
        awaitButtonsAtLeast48(dialog, android.R.id.button2);
        assertTitleChrome(dialog, context.getString(R.string.replace_data_type), null);
        assertButtonChrome(dialog, android.R.id.button2, context.getString(android.R.string.cancel));

        clickDialogRowByText(dialog, "UTF-8 String");
        assertEquals("UTF-8 String", textOfViewOnMain(activityView(R.id.replaceType)));
        assertEquals(3, searchIntField(a, "replaceTypeIndex"));
        assertFalse("UTF-8 does not apply the replace big-endian toggle",
                enabledOnMain(activityView(R.id.replaceBigEndian)));

        clickView(activityView(R.id.replaceType));
        dialog = pollDialogByTitle(context.getString(R.string.replace_data_type), 20_000);
        assertNotNull("Replace data-type dialog re-shown", dialog);
        clickButton(dialog, android.R.id.button2);
        assertEquals("UTF-8 String", textOfViewOnMain(activityView(R.id.replaceType)));
        assertEquals(3, searchIntField(a, "replaceTypeIndex"));
    }

    // ------------------------------------------------------------------
    // T2: cell menu -> copy-as (Hex + CRC32)
    // ------------------------------------------------------------------

    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void cellMenuAndCopyAsFormats() throws Exception {
        HexEditorActivity a = open(fixtureFile());
        // Pin the menu range: no selection, cursor on the first byte, so
        // the copy formats operate on FIXTURE[0] alone.
        call("clearSelection", new Class<?>[0]);
        call("setCursor", new Class<?>[]{long.class, boolean.class}, 0L, false);
        assertEquals(-1L, longField(a, "selStart"));

        call("showCellMenu", new Class<?>[0]);
        View dialog = pollDialogByTitle(context.getString(R.string.select), 20_000);
        assertNotNull("Cell menu dialog shown", dialog);
        assertTitleChrome(dialog, context.getString(R.string.select), null);
        ListView menuList = awaitDialogList(dialog);
        assertEquals("Cell menu items with no selection", 5, dialogListCountOnMain(menuList));

        clickDialogRowByText(dialog, context.getString(R.string.hex_copy_as));
        View copyDialog = pollDialogByTitle(context.getString(R.string.hex_copy_as), 20_000);
        assertNotNull("Copy-as dialog shown", copyDialog);
        assertTitleChrome(copyDialog, context.getString(R.string.hex_copy_as), null);
        ListView copyList = awaitDialogList(copyDialog);
        assertEquals("Copy-as format count", 8, dialogListCountOnMain(copyList));

        clickDialogRowByText(copyDialog, context.getString(R.string.hex_copy_hex));
        String expectedHex = String.format(Locale.US, "%02X", FIXTURE[0] & 0xFF);
        assertEquals(expectedHex, awaitClipboardText(expectedHex, 10_000));

        // CRC32 leg: drive showCopyAsDialog directly, same menu range.
        call("showCopyAsDialog", new Class<?>[0]);
        View crcDialog = pollDialogByTitle(context.getString(R.string.hex_copy_as), 20_000);
        assertNotNull("Copy-as dialog re-shown", crcDialog);
        assertTitleChrome(crcDialog, context.getString(R.string.hex_copy_as), null);
        clickDialogRowByText(crcDialog, context.getString(R.string.hex_copy_crc32));
        CRC32 crc = new CRC32();
        crc.update(new byte[]{FIXTURE[0]});
        String expectedCrc = String.format(Locale.US, "%08X", crc.getValue());
        assertEquals(expectedCrc, awaitClipboardText(expectedCrc, 10_000));
    }

    // ------------------------------------------------------------------
    // T3: delete confirmation (Cancel, then OK + undo on a fresh instance)
    // ------------------------------------------------------------------

    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void deleteConfirmCancelThenOkUndo() throws Exception {
        HexEditorActivity a = open(fixtureFile());
        call("clearSelection", new Class<?>[0]);
        call("setCursor", new Class<?>[]{long.class, boolean.class}, 0L, false);
        long sizeBefore = longField(a, "size");
        assertEquals(FIXTURE.length, sizeBefore);
        assertArrayEquals(FIXTURE, readRange(0, sizeBefore));

        call("deleteSelectionOrByte", new Class<?>[0]);
        View dialog = pollDialogByTitle(context.getString(R.string.delete), 20_000);
        assertNotNull("Delete confirmation shown", dialog);
        awaitButtonsAtLeast48(dialog, android.R.id.button1, android.R.id.button2);
        assertTitleChrome(dialog, context.getString(R.string.delete),
                context.getString(R.string.hex_delete_selection_msg, 1));
        assertButtonChrome(dialog, android.R.id.button1, context.getString(android.R.string.ok));
        assertButtonChrome(dialog, android.R.id.button2, context.getString(android.R.string.cancel));

        clickButton(dialog, android.R.id.button2);
        assertEquals(sizeBefore, longField(a, "size"));
        assertArrayEquals(FIXTURE, readRange(0, sizeBefore));

        // OK leg on a fresh instance (destructive).
        finishAndWaitDestroyed(a);
        HexEditorActivity b = open(fixtureFile());
        call("clearSelection", new Class<?>[0]);
        call("setCursor", new Class<?>[]{long.class, boolean.class}, 0L, false);
        call("deleteSelectionOrByte", new Class<?>[0]);
        dialog = pollDialogByTitle(context.getString(R.string.delete), 20_000);
        assertNotNull("Delete confirmation shown on fresh instance", dialog);
        awaitButtonsAtLeast48(dialog, android.R.id.button1, android.R.id.button2);
        assertTitleChrome(dialog, context.getString(R.string.delete),
                context.getString(R.string.hex_delete_selection_msg, 1));
        assertButtonChrome(dialog, android.R.id.button1, context.getString(android.R.string.ok));
        assertButtonChrome(dialog, android.R.id.button2, context.getString(android.R.string.cancel));

        clickButton(dialog, android.R.id.button1);
        assertEquals(FIXTURE.length - 1L, longField(b, "size"));
        assertEquals(1, ((ArrayDeque<?>) field(b, "undoStack")).size());

        call("undo", new Class<?>[0]);
        assertEquals(FIXTURE.length, longField(b, "size"));
        assertArrayEquals(FIXTURE, readRange(0, FIXTURE.length));
    }

    // ------------------------------------------------------------------
    // T4: select-range custom dialog (valid + invalid legs)
    // ------------------------------------------------------------------

    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void selectRangeDialogAppliesAndRejects() throws Exception {
        HexEditorActivity a = open(fixtureFile());

        call("showSelectRangeDialog", new Class<?>[0]);
        View dialog = pollDialogByTitle(context.getString(R.string.hex_select_range), 20_000);
        assertNotNull("Select-range dialog shown", dialog);
        awaitButtonsAtLeast48(dialog, android.R.id.button1, android.R.id.button2);
        assertTitleChrome(dialog, context.getString(R.string.hex_select_range), null);
        assertButtonChrome(dialog, android.R.id.button1, context.getString(android.R.string.ok));
        assertButtonChrome(dialog, android.R.id.button2, context.getString(android.R.string.cancel));
        assertTrue("Two outlined fields present",
                countByTypeOnMain(dialog, TextInputLayout.class) >= 2);

        List<EditText> fields = awaitEditTexts(dialog, 2);
        // Fields default to hex + start+length: start 1, length 2 -> 1..2.
        setTextOnMain(fields.get(0), "1");
        setTextOnMain(fields.get(1), "2");
        clickButton(dialog, android.R.id.button1);
        assertEquals(1L, longField(a, "selStart"));
        assertEquals(2L, longField(a, "selEnd"));
        assertEquals(1L, longField(a, "cursorPos"));

        // Invalid leg: start 9 with length 0 makes end (8) < start; the
        // handler toasts and applies nothing.
        long selStartBefore = longField(a, "selStart");
        long selEndBefore = longField(a, "selEnd");
        long cursorBefore = longField(a, "cursorPos");
        call("showSelectRangeDialog", new Class<?>[0]);
        dialog = pollDialogByTitle(context.getString(R.string.hex_select_range), 20_000);
        assertNotNull("Select-range dialog re-shown", dialog);
        fields = awaitEditTexts(dialog, 2);
        setTextOnMain(fields.get(0), "9");
        setTextOnMain(fields.get(1), "0");
        clickButton(dialog, android.R.id.button1);
        assertEquals(selStartBefore, longField(a, "selStart"));
        assertEquals(selEndBefore, longField(a, "selEnd"));
        assertEquals(cursorBefore, longField(a, "cursorPos"));
    }

    // ------------------------------------------------------------------
    // T5: paste-from chain (format list -> hex prompt -> bytes written)
    // ------------------------------------------------------------------

    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void pasteFromChainWritesHexBytes() throws Exception {
        HexEditorActivity a = open(fixtureFile());
        String previousClip = clipboardTextOnMain();
        try {
            instrumentation.runOnMainSync(() -> {
                ClipboardManager cm =
                        (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                assertNotNull("Clipboard manager present", cm);
                cm.setPrimaryClip(ClipData.newPlainText("hex", "ABCD"));
            });
            instrumentation.waitForIdleSync();

            call("setCursor", new Class<?>[]{long.class, boolean.class}, 0L, false);
            long cursorBefore = longField(a, "cursorPos");

            call("showPasteFromDialog", new Class<?>[0]);
            View dialog = pollDialogByTitle(context.getString(R.string.hex_paste_from), 20_000);
            assertNotNull("Paste-from dialog shown", dialog);
            awaitButtonsAtLeast48(dialog, android.R.id.button2);
            assertTitleChrome(dialog, context.getString(R.string.hex_paste_from), null);
            assertButtonChrome(dialog, android.R.id.button2,
                    context.getString(android.R.string.cancel));

            clickDialogRowByText(dialog, context.getString(R.string.hex_paste_hex));
            String expectedTitle = context.getString(R.string.hex_paste_from_x, "hex");
            View prompt = pollDialogByTitle(expectedTitle, 20_000);
            assertNotNull("Paste-from-hex prompt shown", prompt);
            assertTrue("Prompt title names the hex format",
                    titleTextOnMain(prompt).contains("hex"));
            awaitButtonsAtLeast48(prompt, android.R.id.button1, android.R.id.button2);
            assertTitleChrome(prompt, expectedTitle, null);
            assertButtonChrome(prompt, android.R.id.button1, context.getString(android.R.string.ok));
            assertButtonChrome(prompt, android.R.id.button2,
                    context.getString(android.R.string.cancel));

            List<EditText> inputs = awaitEditTexts(prompt, 1);
            setTextOnMain(inputs.get(0), "0AFF");
            clickButton(prompt, android.R.id.button1);
            assertArrayEquals(new byte[]{0x0A, (byte) 0xFF},
                    readRange(cursorBefore, cursorBefore + 2));
        } finally {
            if (previousClip != null) {
                instrumentation.runOnMainSync(() -> {
                    ClipboardManager cm = (ClipboardManager)
                            context.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("hex", previousClip));
                });
            }
        }
    }

    // ------------------------------------------------------------------
    // T6: revert confirmation (Cancel keeps mods, OK clears them)
    // ------------------------------------------------------------------

    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void revertDialogCancelAndOk() throws Exception {
        HexEditorActivity a = open(fixtureFile());
        nibble(a, 10);
        assertFalse("Nibble edit recorded in mods",
                ((Map<?, ?>) field(a, "mods")).isEmpty());

        call("revertChanges", new Class<?>[0]);
        View dialog = pollDialogByTitle(context.getString(R.string.hex_revert), 20_000);
        assertNotNull("Revert dialog shown", dialog);
        awaitButtonsAtLeast48(dialog, android.R.id.button1, android.R.id.button2);
        assertTitleChrome(dialog, context.getString(R.string.hex_revert),
                context.getString(R.string.hex_revert_msg));
        assertButtonChrome(dialog, android.R.id.button1, context.getString(android.R.string.ok));
        assertButtonChrome(dialog, android.R.id.button2, context.getString(android.R.string.cancel));

        clickButton(dialog, android.R.id.button2);
        assertFalse("Cancel keeps the mods",
                ((Map<?, ?>) field(a, "mods")).isEmpty());

        call("revertChanges", new Class<?>[0]);
        dialog = pollDialogByTitle(context.getString(R.string.hex_revert), 20_000);
        assertNotNull("Revert dialog re-shown", dialog);
        clickButton(dialog, android.R.id.button1);
        assertTrue("OK clears the mods", ((Map<?, ?>) field(a, "mods")).isEmpty());
        assertArrayEquals(FIXTURE, readRange(0, FIXTURE.length));
    }

    // ------------------------------------------------------------------
    // T7: goto-offset dialog (valid + invalid legs)
    // ------------------------------------------------------------------

    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void gotoDialogMovesCursorAndRejectsInvalid() throws Exception {
        HexEditorActivity a = open(fixtureFile());

        call("showGotoDialog", new Class<?>[0]);
        View dialog = pollDialogByTitle(context.getString(R.string.hex_go_offset), 20_000);
        assertNotNull("Goto dialog shown", dialog);
        awaitButtonsAtLeast48(dialog, android.R.id.button1, android.R.id.button2);
        assertTitleChrome(dialog, context.getString(R.string.hex_go_offset), null);
        assertButtonChrome(dialog, android.R.id.button1, context.getString(android.R.string.ok));
        assertButtonChrome(dialog, android.R.id.button2, context.getString(android.R.string.cancel));

        List<EditText> inputs = awaitEditTexts(dialog, 1);
        setTextOnMain(inputs.get(0), "2");
        clickButton(dialog, android.R.id.button1);
        assertEquals(2L, longField(a, "cursorPos"));

        call("showGotoDialog", new Class<?>[0]);
        dialog = pollDialogByTitle(context.getString(R.string.hex_go_offset), 20_000);
        assertNotNull("Goto dialog re-shown", dialog);
        inputs = awaitEditTexts(dialog, 1);
        setTextOnMain(inputs.get(0), "ZZ");
        clickButton(dialog, android.R.id.button1);
        assertEquals("Invalid offset leaves the cursor put", 2L, longField(a, "cursorPos"));
    }

    // ------------------------------------------------------------------
    // T8-T10: discard confirmation (Minimize / Delete / Save)
    // Button mapping (production): button1=Save (positive),
    // button2=Minimize (negative), button3=Delete (neutral).
    // ------------------------------------------------------------------

    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void discardMinimizeParksEditor() throws Exception {
        HexEditorActivity a = open(fixtureFile());
        nibble(a, 10);
        assertFalse(((Map<?, ?>) field(a, "mods")).isEmpty());
        hideInspectorIfVisible();

        instrumentation.runOnMainSync(a::onBackPressed);
        View dialog = pollDialogByTitle(context.getString(R.string.hex_unsaved), 20_000);
        assertNotNull("Discard dialog shown", dialog);
        awaitButtonsAtLeast48(dialog,
                android.R.id.button1, android.R.id.button2, android.R.id.button3);
        assertDiscardChrome(dialog);

        clickButton(dialog, android.R.id.button2);
        awaitFinishingOrDestroyed(a, 10_000);
        assertFalse("Minimized editor retained its mods",
                ((Map<?, ?>) field(a, "mods")).isEmpty());
    }

    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void discardDeleteLeavesDiskUntouched() throws Exception {
        File fixture = filesDirFixtureFile();
        HexEditorActivity a = open(fixture);
        nibble(a, 10);
        hideInspectorIfVisible();

        instrumentation.runOnMainSync(a::onBackPressed);
        View dialog = pollDialogByTitle(context.getString(R.string.hex_unsaved), 20_000);
        assertNotNull("Discard dialog shown", dialog);
        awaitButtonsAtLeast48(dialog,
                android.R.id.button1, android.R.id.button2, android.R.id.button3);
        assertDiscardChrome(dialog);

        byte[] beforeClick = Files.readAllBytes(fixture.toPath());
        clickButton(dialog, android.R.id.button3);
        awaitFinishingOrDestroyed(a, 10_000);
        assertArrayEquals("Delete finishes without saving",
                beforeClick, Files.readAllBytes(fixture.toPath()));
    }

    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void discardSaveWritesFixtureAndFinishes() throws Exception {
        File fixture = filesDirFixtureFile();
        HexEditorActivity a = open(fixture);
        nibble(a, 10);
        hideInspectorIfVisible();

        instrumentation.runOnMainSync(a::onBackPressed);
        View dialog = pollDialogByTitle(context.getString(R.string.hex_unsaved), 20_000);
        assertNotNull("Discard dialog shown", dialog);
        awaitButtonsAtLeast48(dialog,
                android.R.id.button1, android.R.id.button2, android.R.id.button3);
        assertDiscardChrome(dialog);

        clickButton(dialog, android.R.id.button1);
        // Save is async (DeadMan guard assess -> EditorSaveState worker ->
        // completion observer -> finish); a filesDir fixture assesses
        // safe and proceeds without a competing dialog, so poll both the
        // disk write and finishing with a generous bound.
        awaitSavedAndFinishing(fixture, a, 60_000);
        assertEquals((byte) 0xA2, Files.readAllBytes(fixture.toPath())[0]);
        byte[] expected = FIXTURE.clone();
        expected[0] = (byte) 0xA2;
        assertArrayEquals("Save writes only the nibble-edited byte",
                expected, Files.readAllBytes(fixture.toPath()));
    }

    // ------------------------------------------------------------------
    // T11: enable-editing confirmation on a large (read-only) file
    // ------------------------------------------------------------------

    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void enableEditingDialogOnLargeFile() throws Exception {
        File big = file(".bin", new byte[]{0x12});
        try (RandomAccessFile output = new RandomAccessFile(big, "rw")) {
            output.setLength(40L * 1024 * 1024);
        }
        HexEditorActivity a = open(big);
        awaitReadOnly(a, true, 10_000);
        assertEquals(View.GONE, activityView(R.id.hexKeypad).getVisibility());

        clickView(activityView(R.id.btnToggleKeypad));
        View dialog = pollDialogByTitle(
                context.getString(R.string.editor_enable_editing), 20_000);
        assertNotNull("Enable-editing dialog shown", dialog);
        awaitButtonsAtLeast48(dialog, android.R.id.button1, android.R.id.button2);
        assertTitleChrome(dialog, context.getString(R.string.editor_enable_editing),
                context.getString(R.string.editor_enable_large_editing_warning));
        assertButtonChrome(dialog, android.R.id.button1, context.getString(android.R.string.ok));
        assertButtonChrome(dialog, android.R.id.button2,
                context.getString(android.R.string.cancel));

        clickButton(dialog, android.R.id.button2);
        assertTrue("Cancel keeps the file read-only",
                (Boolean) field(a, "readOnly"));

        clickView(activityView(R.id.btnToggleKeypad));
        dialog = pollDialogByTitle(context.getString(R.string.editor_enable_editing), 20_000);
        assertNotNull("Enable-editing dialog re-shown", dialog);
        clickButton(dialog, android.R.id.button1);
        awaitReadOnly(a, false, 10_000);
    }

    // ------------------------------------------------------------------
    // Chrome helpers
    // ------------------------------------------------------------------

    private void assertDiscardChrome(View dialog) {
        assertTitleChrome(dialog, context.getString(R.string.hex_unsaved),
                context.getString(R.string.hex_discard_unsaved));
        assertButtonChrome(dialog, android.R.id.button1, context.getString(R.string.save));
        assertButtonChrome(dialog, android.R.id.button2, context.getString(R.string.minimize));
        assertButtonChrome(dialog, android.R.id.button3, context.getString(R.string.delete));
    }

    private void assertTitleChrome(View dialog, String expectedTitle, String expectedMessage) {
        instrumentation.runOnMainSync(() -> {
            Typeface appFont = AppFont.typeface(activity);
            assertNotNull("Seeded app font loaded", appFont);
            TextView titleView = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            assertNotNull("Dialog title present", titleView);
            assertEquals(expectedTitle, titleView.getText().toString());
            assertAppFont(titleView, "dialog title", appFont);
            if (expectedMessage != null) {
                TextView message = dialog.findViewById(android.R.id.message);
                assertNotNull("Dialog message present", message);
                assertEquals(expectedMessage, message.getText().toString());
                assertAppFont(message, "dialog message", appFont);
            }
        });
    }

    private void assertButtonChrome(View dialog, int buttonId, String expectedText) {
        instrumentation.runOnMainSync(() -> {
            Typeface appFont = AppFont.typeface(activity);
            assertNotNull("Seeded app font loaded", appFont);
            TextView button = dialog.findViewById(buttonId);
            assertNotNull("Dialog button present: " + buttonId, button);
            if (expectedText != null) {
                assertEquals(expectedText, button.getText().toString());
            }
            assertAppFont(button, "dialog button " + buttonId, appFont);
        });
    }

    private static void assertAppFont(TextView view, String role, Typeface font) {
        assertNotNull(role + " present", view);
        Typeface actual = view.getTypeface();
        assertNotNull(role + " typeface", actual);
        int style = actual.getStyle();
        assertEquals("App font applied to " + role,
                Typeface.create(font, style), actual);
    }

    private void awaitButtonsAtLeast48(View dialog, int... buttonIds)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean measured = false;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> ok = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> {
                boolean all = true;
                for (int id : buttonIds) {
                    View button = dialog.findViewById(id);
                    if (button == null || button.getWidth() <= 0
                            || button.getHeight() < min48Px) {
                        all = false;
                        break;
                    }
                }
                ok.set(all);
            });
            if (Boolean.TRUE.equals(ok.get())) {
                measured = true;
                break;
            }
            Thread.sleep(200);
        }
        assertTrue("Dialog buttons measured >=48dp high", measured);
    }

    // ------------------------------------------------------------------
    // Dialog discovery / interaction helpers
    // ------------------------------------------------------------------

    private View pollDialogByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != activity) continue;
                View titleView = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (titleView instanceof TextView textView
                        && title.equals(textView.getText().toString())) {
                    return root;
                }
            }
            if (timeoutMs <= 0 || SystemClock.uptimeMillis() >= deadline) return null;
            Thread.sleep(200);
        }
    }

    private static Activity ownerActivity(View root) {
        Context c = root.getContext();
        while (c instanceof ContextWrapper wrapper) {
            if (c instanceof Activity activity) return activity;
            c = wrapper.getBaseContext();
        }
        return c instanceof Activity activity ? activity : null;
    }

    private void clickButton(View dialog, int buttonId) {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(buttonId);
            assertNotNull("Dialog button present: " + buttonId, button);
            button.performClick();
        });
        instrumentation.waitForIdleSync();
    }

    private void clickView(View view) {
        instrumentation.runOnMainSync(() -> {
            assertNotNull("Clickable view present", view);
            view.performClick();
        });
        instrumentation.waitForIdleSync();
    }

    private static ListView dialogListIn(View host) {
        if (host == null) return null;
        View byId = host.findViewById(android.R.id.list);
        if (byId instanceof ListView list) return list;
        return findByType(host, ListView.class);
    }

    private ListView awaitDialogList(View dialog) throws InterruptedException {
        AtomicReference<ListView> found = new AtomicReference<>();
        long deadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                ListView list = dialogListIn(dialog);
                if (list != null && list.getAdapter() != null
                        && list.getAdapter().getCount() > 0) {
                    found.set(list);
                }
            });
            if (found.get() != null) return found.get();
            Thread.sleep(200);
        }
        fail("Dialog list with entries never appeared");
        return null;
    }

    private int dialogListCountOnMain(ListView list) {
        AtomicReference<Integer> count = new AtomicReference<>(-1);
        instrumentation.runOnMainSync(() -> count.set(list.getAdapter().getCount()));
        return count.get();
    }

    private void selectListRow(ListView list, int position) {
        AtomicReference<Boolean> clicked = new AtomicReference<>(false);
        instrumentation.runOnMainSync(() -> {
            View row = null;
            int childIndex = position - list.getFirstVisiblePosition();
            if (childIndex >= 0 && childIndex < list.getChildCount()) {
                row = list.getChildAt(childIndex);
            }
            View viewForClick = row != null && row.isShown() ? row
                    : list.getAdapter().getView(position, null, list);
            clicked.set(list.performItemClick(viewForClick, position,
                    list.getAdapter().getItemId(position)));
        });
        instrumentation.waitForIdleSync();
        assertTrue("Row selection performed for position " + position,
                Boolean.TRUE.equals(clicked.get()));
    }

    private void clickDialogRowByText(View dialog, String text) throws InterruptedException {
        ListView list = awaitDialogList(dialog);
        AtomicReference<Integer> position = new AtomicReference<>(-1);
        long deadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                if (list.getAdapter() == null) return;
                for (int i = 0; i < list.getAdapter().getCount(); i++) {
                    Object item = list.getAdapter().getItem(i);
                    if (item != null && text.equals(item.toString())) {
                        position.set(i);
                        return;
                    }
                }
            });
            if (position.get() >= 0) break;
            Thread.sleep(200);
        }
        assertTrue("Dialog row present: " + text, position.get() >= 0);
        selectListRow(list, position.get());
    }

    private List<EditText> awaitEditTexts(View dialog, int minCount) throws InterruptedException {
        AtomicReference<List<EditText>> found = new AtomicReference<>();
        long deadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                List<View> views = new ArrayList<>();
                collectByType(dialog, EditText.class, views);
                if (views.size() >= minCount) {
                    List<EditText> edits = new ArrayList<>(views.size());
                    for (View view : views) edits.add((EditText) view);
                    found.set(edits);
                }
            });
            if (found.get() != null) return found.get();
            Thread.sleep(200);
        }
        fail("Dialog EditTexts never appeared (wanted " + minCount + ")");
        return null;
    }

    private int countByTypeOnMain(View root, Class<? extends View> type) {
        AtomicReference<Integer> count = new AtomicReference<>(0);
        instrumentation.runOnMainSync(() -> {
            List<View> views = new ArrayList<>();
            collectByType(root, type, views);
            count.set(views.size());
        });
        return count.get();
    }

    private static void collectByType(View view, Class<? extends View> type, List<View> out) {
        if (type.isInstance(view)) out.add(view);
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                collectByType(group.getChildAt(i), type, out);
            }
        }
    }

    private static <T extends View> T findByType(View root, Class<T> type) {
        if (type.isInstance(root)) return type.cast(root);
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = findByType(group.getChildAt(i), type);
                if (found != null) return found;
            }
        }
        return null;
    }

    private void setTextOnMain(EditText edit, String text) {
        instrumentation.runOnMainSync(() -> edit.setText(text));
        instrumentation.waitForIdleSync();
    }

    private String titleTextOnMain(View dialog) {
        AtomicReference<String> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            ref.set(title != null ? title.getText().toString() : null);
        });
        return ref.get();
    }

    // ------------------------------------------------------------------
    // Clipboard helpers
    // ------------------------------------------------------------------

    private String clipboardTextOnMain() {
        AtomicReference<String> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            ClipboardManager cm =
                    (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null) return;
            ClipData clip = cm.getPrimaryClip();
            if (clip != null && clip.getItemCount() > 0 && clip.getItemAt(0).getText() != null) {
                ref.set(clip.getItemAt(0).getText().toString());
            }
        });
        return ref.get();
    }

    private String awaitClipboardText(String expected, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        String last = null;
        while (SystemClock.uptimeMillis() < deadline) {
            last = clipboardTextOnMain();
            if (expected.equals(last)) return last;
            Thread.sleep(200);
        }
        fail("Clipboard never became '" + expected + "' (was '" + last + "')");
        return null;
    }

    // ------------------------------------------------------------------
    // Activity / reflective helpers (EditorRegressionTest shapes)
    // ------------------------------------------------------------------

    private File file(String extension, byte[] content) throws Exception {
        File file = File.createTempFile("hex-dialogs-", extension, context.getCacheDir());
        try (FileOutputStream output = new FileOutputStream(file)) {
            output.write(content);
        }
        files.add(file);
        return file;
    }

    private File fixtureFile() throws Exception {
        return file(".bin", FIXTURE.clone());
    }

    /**
     * Fixture under filesDir for legs that assert on-disk bytes after
     * the activity finishes: finish-time staged cleanup deletes
     * cacheDir copies, so a cacheDir fixture is gone by assertion time.
     * Tracked in {@link #files} like the cacheDir fixtures, so the
     * {@code @After} deletion covers it.
     */
    private File filesDirFixtureFile() throws Exception {
        File file = File.createTempFile("hex-dialogs-", ".bin", context.getFilesDir());
        try (FileOutputStream output = new FileOutputStream(file)) {
            output.write(FIXTURE.clone());
        }
        files.add(file);
        return file;
    }

    private HexEditorActivity open(File file) {
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                HexEditorActivity.class.getName(), null, false);
        instrumentation.runOnMainSync(() -> {
            Intent intent = new Intent(main, HexEditorActivity.class)
                    .putExtra("path", file.getAbsolutePath());
            main.startActivity(intent);
        });
        Activity opened = instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
        instrumentation.removeMonitor(monitor);
        assertNotNull("HexEditorActivity launched", opened);
        activity = (HexEditorActivity) opened;
        activities.add(activity);
        instrumentation.waitForIdleSync();
        return activity;
    }

    private void finishAndWaitDestroyed(Activity a) throws InterruptedException {
        instrumentation.runOnMainSync(() -> {
            MinimizedEditors.unregister(a);
            if (!a.isDestroyed()) a.finish();
        });
        awaitDestroyed(a, 15_000);
        activities.remove(a);
        if (activity == a) activity = null;
    }

    private void hideInspectorIfVisible() throws Exception {
        View panel = (View) field(activity, "inspectorPanel");
        instrumentation.runOnMainSync(() -> {
            if (panel.getVisibility() == View.VISIBLE) panel.setVisibility(View.GONE);
        });
    }

    private Object field(Object target, String name) throws Exception {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(target);
            } catch (NoSuchFieldException ignored) {
                // walk up to the superclass
            }
        }
        throw new NoSuchFieldException(name);
    }

    private Object objectFieldOnMain(Object target, String name) {
        AtomicReference<Object> value = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                for (Class<?> type = target.getClass(); type != null;
                     type = type.getSuperclass()) {
                    try {
                        Field field = type.getDeclaredField(name);
                        field.setAccessible(true);
                        value.set(field.get(target));
                        return;
                    } catch (NoSuchFieldException ignored) {
                        // walk up to the superclass
                    }
                }
                fail("No field named " + name);
            } catch (AssertionError e) {
                throw e;
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        return value.get();
    }

    private long longField(Object target, String name) throws Exception {
        return ((Number) field(target, name)).longValue();
    }

    private int intField(Object target, String name) throws Exception {
        return ((Number) field(target, name)).intValue();
    }

    private int searchIntField(HexEditorActivity a, String name) throws Exception {
        return intField(field(a, "searchController"), name);
    }

    private Object call(String name, Class<?>[] types, Object... args) throws Exception {
        Method method = HexEditorActivity.class.getDeclaredMethod(name, types);
        method.setAccessible(true);
        AtomicReference<Object> result = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                result.set(method.invoke(activity, args));
            } catch (Exception error) {
                throw new AssertionError(error);
            }
        });
        return result.get();
    }

    private byte[] readRange(long start, long end) throws Exception {
        return (byte[]) call("readRange",
                new Class<?>[]{long.class, long.class}, start, end);
    }

    private void nibble(Activity activity, int digit) throws Exception {
        Method method = HexEditorActivity.class.getDeclaredMethod("inputNibble", int.class);
        method.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                method.invoke(activity, digit);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
    }

    private View activityView(int viewId) {
        AtomicReference<View> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> ref.set(activity.findViewById(viewId)));
        return ref.get();
    }

    private String textOfViewOnMain(View view) {
        AtomicReference<String> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> ref.set(((TextView) view).getText().toString()));
        return ref.get();
    }

    private boolean enabledOnMain(View view) {
        AtomicReference<Boolean> ref = new AtomicReference<>(false);
        instrumentation.runOnMainSync(() -> ref.set(view.isEnabled()));
        return Boolean.TRUE.equals(ref.get());
    }

    // ------------------------------------------------------------------
    // Async await helpers
    // ------------------------------------------------------------------

    private void awaitReadOnly(HexEditorActivity a, boolean expected, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            Object value = objectFieldOnMain(a, "readOnly");
            if (Boolean.valueOf(expected).equals(value)) return;
            Thread.sleep(200);
        }
        fail("readOnly never became " + expected + " (was " + objectFieldOnMain(a, "readOnly") + ")");
    }

    private void awaitFinishingOrDestroyed(Activity a, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> done = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> done.set(a.isFinishing() || a.isDestroyed()));
            if (Boolean.TRUE.equals(done.get())) return;
            Thread.sleep(200);
        }
        fail("Activity did not finish or destroy within " + timeoutMs + "ms; "
                + activityDump(a));
    }

    private void awaitDestroyed(Activity a, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> done = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> done.set(a.isDestroyed()));
            if (Boolean.TRUE.equals(done.get())) return;
            Thread.sleep(200);
        }
        fail("Activity was not destroyed within " + timeoutMs + "ms; " + activityDump(a));
    }

    private void awaitSavedAndFinishing(File fixture, Activity a, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        boolean fileChanged = false;
        boolean finishing = false;
        while (SystemClock.uptimeMillis() < deadline) {
            byte[] disk = Files.readAllBytes(fixture.toPath());
            fileChanged = disk.length > 0 && disk[0] == (byte) 0xA2;
            AtomicReference<Boolean> done = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> done.set(a.isFinishing() || a.isDestroyed()));
            finishing = Boolean.TRUE.equals(done.get());
            if (fileChanged && finishing) return;
            Thread.sleep(250);
        }
        fail("Save did not land within " + timeoutMs + "ms (fileChanged="
                + fileChanged + ", finishing=" + finishing + "); " + activityDump(a));
    }

    private String activityDump(Activity a) {
        try {
            Object mods = field(a, "mods");
            int modSize = mods instanceof Map ? ((Map<?, ?>) mods).size() : -1;
            return "finishing=" + a.isFinishing() + ", destroyed=" + a.isDestroyed()
                    + ", mods=" + modSize + ", cursorPos=" + field(a, "cursorPos")
                    + ", busy=" + field(a, "busy");
        } catch (Exception e) {
            return "state dump failed: " + e;
        }
    }

    private static void restore(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Boolean) edit.putBoolean(entry.getKey(), (Boolean) value);
            else if (value instanceof Integer) edit.putInt(entry.getKey(), (Integer) value);
            else if (value instanceof Long) edit.putLong(entry.getKey(), (Long) value);
            else if (value instanceof Float) edit.putFloat(entry.getKey(), (Float) value);
            else if (value instanceof String) edit.putString(entry.getKey(), (String) value);
            else if (value instanceof Set) {
                @SuppressWarnings("unchecked")
                Set<String> strings = (Set<String>) value;
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        edit.commit();
    }
}

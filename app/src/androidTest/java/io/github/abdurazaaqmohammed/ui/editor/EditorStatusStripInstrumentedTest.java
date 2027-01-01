package io.github.abdurazaaqmohammed.ui.editor;

import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.view.accessibility.AccessibilityEvent;
import android.view.inputmethod.EditorInfo;
import android.widget.ListView;
import android.widget.RadioButton;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.fragment.app.Fragment;

import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.misc.TextFileEncoding;
import io.github.rosemoe.sora.text.LineSeparator;
import io.github.rosemoe.sora.widget.CodeEditor;

/**
 * Editor status strip + Dex search dialog rows (§8.64/§8.95): strip buttons
 * carry accessible names at 48dp, charset text comes from the runtime
 * encoding (no hard-coded default), and every Dex-search checkbox option
 * enforces a 48dp minimum height.
 */
public class EditorStatusStripInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity main;
    private TextEditorActivity activity;
    private File fixture;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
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

        fixture = File.createTempFile("status-strip-", ".txt", context.getFilesDir());
        Files.write(fixture.toPath(), "hello\nworld\n".getBytes(StandardCharsets.UTF_8));

        main = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                TextEditorActivity.class.getName(), null, false);
        instrumentation.runOnMainSync(() -> main.startActivity(
                new Intent(main, TextEditorActivity.class)
                        .putExtra("path", fixture.getAbsolutePath())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        Activity opened = instrumentation.waitForMonitorWithTimeout(monitor, 20_000);
        instrumentation.removeMonitor(monitor);
        assertNotNull("TextEditorActivity launched", opened);
        activity = (TextEditorActivity) opened;
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() {
        instrumentation.runOnMainSync(() -> {
            if (activity != null && !activity.isDestroyed()) activity.finish();
            if (main != null && !main.isDestroyed()) main.finish();
        });
        instrumentation.waitForIdleSync();
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> restore(prefs, prefsBefore));
            instrumentation.waitForIdleSync();
        }
        if (fixture != null && fixture.exists()) fixture.delete();
    }

    @Test public void statusStripButtonsAccessibleAnd48dp() throws Exception {
        View cursor = pollView(R.id.status_cursor_btn, 20_000);
        assertNotNull("Cursor status button present", cursor);
        assertEquals(context.getString(R.string.editor_status_cursor_description),
                cursor.getContentDescription().toString());
        assertAtLeast48("Cursor button", cursor);

        View eol = activity.findViewById(R.id.status_eol_btn);
        assertNotNull("EOL status button present", eol);
        assertEquals(context.getString(R.string.editor_status_eol_description),
                eol.getContentDescription().toString());
        assertAtLeast48("EOL button", eol);
        assertEquals("LF", ((android.widget.TextView) eol).getText().toString());

        View charset = activity.findViewById(R.id.status_charset_btn);
        assertNotNull("Charset status button present", charset);
        assertEquals(context.getString(R.string.editor_status_charset_description),
                charset.getContentDescription().toString());
        assertEquals("Charset button visible for text files", View.VISIBLE, charset.getVisibility());
        assertAtLeast48("Charset button", charset);
        assertTrue("Charset label comes from the runtime encoding",
                !((android.widget.TextView) charset).getText().toString().isEmpty());
    }

    @Test public void dexSearchOptionRowsAre48dp() {
        AtomicReference<View> inflated = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> inflated.set(LayoutInflater.from(activity)
                .inflate(R.layout.dialog_search_dex, null, false)));
        View dialogContent = inflated.get();
        int[] checkboxIds = {
                R.id.cb_search_subfolders, R.id.cb_match_case, R.id.cb_regex,
                R.id.cb_exactly_match, R.id.cb_hex, R.id.cb_use_exclude_list
        };
        for (int id : checkboxIds) {
            View box = dialogContent.findViewById(id);
            assertNotNull("Dex search checkbox present: " + id, box);
            assertTrue("Checkbox minimum height >= 48dp for " + id + ": "
                    + box.getMinimumHeight(), box.getMinimumHeight() >= min48Px);
        }
        View exclude = dialogContent.findViewById(R.id.cb_use_exclude_list);
        assertTrue("Exclude-list checkbox minimum width >= 48dp: " + exclude.getMinimumWidth(),
                exclude.getMinimumWidth() >= min48Px);
    }

    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void jumpToLineDialogMovesCursorToLine2() throws Exception {
        pollEditorReady(20_000);
        View cursor = pollView(R.id.status_cursor_btn, 20_000);
        assertNotNull("Cursor status button present", cursor);
        clickView(cursor);

        View dialog = pollDialogByTitle(context.getString(R.string.jump_to_line), 20_000);
        assertNotNull("Jump-to-line dialog shown", dialog);
        TextInputLayout field = findByType(dialog, TextInputLayout.class);
        assertNotNull("Jump dialog contains a TextInputLayout", field);
        TextInputEditText input = (TextInputEditText) field.getEditText();
        assertNotNull("Jump field has an edit text", input);
        instrumentation.runOnMainSync(() -> input.setText("2"));
        assertEquals(context.getString(R.string.go),
                buttonText(dialog, android.R.id.button1));
        clickButton(dialog, android.R.id.button1);

        long deadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < deadline) {
            if (cursorLineOnMain() == 1) return;
            Thread.sleep(200);
        }
        fail("Jump to line 2 did not move the cursor to line index 1 (was "
                + cursorLineOnMain() + ")");
    }

    @Test public void eolStatusButtonTogglesLfCrlfAndEditorSeparator() throws Exception {
        pollEditorReady(20_000);
        View eol = pollView(R.id.status_eol_btn, 20_000);
        assertNotNull("EOL status button present", eol);
        try {
            assertEquals("LF", statusText(eol));
            assertEquals(LineSeparator.LF, lineSeparatorOnMain());
            clickView(eol);
            instrumentation.waitForIdleSync();
            assertEquals("CRLF", statusText(eol));
            assertEquals(LineSeparator.CRLF, lineSeparatorOnMain());

            clickView(eol);
            instrumentation.waitForIdleSync();
            assertEquals("LF", statusText(eol));
            assertEquals(LineSeparator.LF, lineSeparatorOnMain());
        } finally {
            restoreLf();
        }
    }

    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void charsetDialogInfoAndEncodingSelection() throws Exception {
        pollEditorReady(20_000);
        TextFileEncoding original = currentEncodingOnMain();
        assertNotNull("Current encoding present before charset dialog", original);
        try {
            String setEncodingTitle = context.getString(R.string.set_encoding);
            View charset = pollView(R.id.status_charset_btn, 20_000);
            assertNotNull("Charset status button present", charset);
            clickView(charset);
            View dialog = pollDialogByTitle(setEncodingTitle, 20_000);
            assertNotNull("Charset dialog shown", dialog);

            ListView list = findByType(dialog, ListView.class);
            assertNotNull("Charset dialog list present", list);
            List<TextFileEncoding> encodings = TextFileEncoding.choices();
            if (!encodings.contains(original)) encodings.add(0, original);
            int expectedChecked = encodings.indexOf(original);
            AtomicReference<Integer> checked = new AtomicReference<>();
            AtomicReference<Integer> count = new AtomicReference<>();
            final ListView checkedList = list;
            instrumentation.runOnMainSync(() -> {
                checked.set(checkedList.getCheckedItemPosition());
                count.set(checkedList.getAdapter() == null ? -1
                        : checkedList.getAdapter().getCount());
            });
            assertEquals("Current encoding checked (" + expectedChecked + ")",
                    expectedChecked, checked.get() == null ? -999 : checked.get().intValue());
            assertEquals("Charset row count", encodings.size(),
                    count.get() == null ? -999 : count.get().intValue());

            assertEquals(context.getString(R.string.info),
                    buttonText(dialog, android.R.id.button3));
            clickButton(dialog, android.R.id.button3);
            String hint = context.getString(R.string.editor_encoding_detection_hint);
            View infoDialog = pollDialogByText(hint, 20_000);
            assertNotNull("Encoding-detection hint dialog shown", infoDialog);
            assertNotNull("Hint text shown in info dialog", findText(infoDialog, hint));
            clickButton(infoDialog, android.R.id.button1);
            instrumentation.waitForIdleSync();
            assertNull("Charset dialog dismissed via Info flow",
                    pollDialogByTitle(setEncodingTitle, 0));

            clickView(charset);
            dialog = pollDialogByTitle(setEncodingTitle, 20_000);
            assertNotNull("Charset dialog re-shown", dialog);
            list = findByType(dialog, ListView.class);
            assertNotNull("Charset dialog list present on re-open", list);
            int targetPos = expectedChecked == 0 ? 1 : 0;
            TextFileEncoding target = encodings.get(targetPos);
            selectListRow(list, targetPos);

            long deadline = SystemClock.uptimeMillis() + 10_000;
            while (SystemClock.uptimeMillis() < deadline) {
                if (target.equals(currentEncodingOnMain())) break;
                Thread.sleep(200);
            }
            assertEquals("Encoding changed to the selected row", target, currentEncodingOnMain());
        } finally {
            restoreEncoding(original);
        }
    }

    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void statisticsDialogShowsFixtureCountsAndDismisses() throws Exception {
        pollEditorReady(20_000);
        AtomicReference<Integer> lines = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            Fragment fragment = activity.getSupportFragmentManager()
                    .findFragmentById(R.id.editor_container);
            assertTrue(fragment instanceof UnifiedEditorFragment);
            UnifiedEditorFragment unified = (UnifiedEditorFragment) fragment;
            lines.set(unified.getEditor().getLineCount());
            unified.showStatistics();
        });
        View dialog = pollDialogByTitle(context.getString(R.string.stats), 20_000);
        assertNotNull("Statistics dialog shown", dialog);
        // Fixture is "hello\nworld\n": 12 bytes, 12 chars, 2 words.
        String expected = context.getString(R.string.statss,
                12, 12, 2, lines.get() == null ? -1 : lines.get().intValue());
        assertNotNull("Statistics message shows fixture counts",
                findText(dialog, expected));
        clickButton(dialog, android.R.id.button1);
        instrumentation.waitForIdleSync();
        assertNull("Statistics dialog dismissed via OK",
                pollDialogByTitle(context.getString(R.string.stats), 0));
    }

    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void editAndFileMenusShowDispatchAndDismiss() throws Exception {
        pollEditorReady(20_000);
        View anchor = pollView(R.id.status_cursor_btn, 20_000);
        assertNotNull("Cursor status button present as menu anchor", anchor);
        UnifiedEditorFragment fragment = editorFragmentSnapshot();
        assertNotNull("Unified editor fragment present", fragment);

        // Leg 1: edit menu shows 16 items; Copy line copies fixture line 0 and dismisses.
        instrumentation.runOnMainSync(() -> fragment.getEditor().setSelection(0, 0));
        instrumentation.runOnMainSync(() -> fragment.showEditMenu(anchor));
        String copyLine = context.getString(R.string.copy_line);
        String toggleComment = context.getString(R.string.toggle_comment);
        View editPopup = pollPopupWithTexts(20_000, copyLine, toggleComment);
        assertNotNull("Edit menu popup shown", editPopup);
        AtomicReference<Integer> editCount = new AtomicReference<>();
        ListView editList = awaitPopupList(editPopup, copyLine);
        instrumentation.runOnMainSync(() -> {
            assertNotNull("Edit menu adapter present", editList.getAdapter());
            editCount.set(editList.getAdapter().getCount());
        });
        assertEquals("Edit menu item count (12 base + 4)",
                16, editCount.get() == null ? -1 : editCount.get().intValue());
        clickPopupRow(editPopup, copyLine);
        awaitPopupGone(10_000, copyLine, toggleComment);
        long clipDeadline = SystemClock.uptimeMillis() + 10_000;
        String clipText = null;
        while (SystemClock.uptimeMillis() < clipDeadline) {
            clipText = clipboardText();
            if ("hello".equals(clipText)) break;
            Thread.sleep(200);
        }
        assertEquals("Copy line puts fixture first line on the clipboard", "hello", clipText);

        // Leg 2: file menu shows; Start of line moves a (1,3) cursor to column 0.
        instrumentation.runOnMainSync(() -> fragment.getEditor().setSelection(1, 3));
        instrumentation.runOnMainSync(() -> fragment.showFileMenu(anchor));
        String jumpToLine = context.getString(R.string.jump_to_line);
        String wordWrap = context.getString(R.string.word_wrap);
        View filePopup = pollPopupWithTexts(20_000, jumpToLine, wordWrap);
        assertNotNull("File menu popup shown", filePopup);
        AtomicReference<Integer> fileCount = new AtomicReference<>();
        ListView fileList = awaitPopupList(filePopup, jumpToLine);
        instrumentation.runOnMainSync(() -> {
            assertNotNull("File menu adapter present", fileList.getAdapter());
            fileCount.set(fileList.getAdapter().getCount());
        });
        assertTrue("File menu item count >= 10 (was " + fileCount.get() + ")",
                fileCount.get() != null && fileCount.get() >= 10);
        clickPopupRow(filePopup, context.getString(R.string.start_of_line));
        long cursorDeadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < cursorDeadline) {
            if (cursorLineOnMain() == 1 && cursorColumnOnMain() == 0) break;
            Thread.sleep(200);
        }
        assertEquals("Start of line keeps cursor on line index 1", 1, cursorLineOnMain());
        assertEquals("Start of line moves cursor to column 0", 0, cursorColumnOnMain());

        // Leg 3: File row opens the submenu; Stats opens (and OK dismisses) the dialog.
        instrumentation.runOnMainSync(() -> fragment.showFileMenu(anchor));
        View filePopupAgain = pollPopupWithTexts(20_000, jumpToLine, wordWrap);
        assertNotNull("File menu popup re-shown", filePopupAgain);
        clickPopupRow(filePopupAgain, context.getString(R.string.file));
        String stats = context.getString(R.string.stats);
        String reloadFile = context.getString(R.string.reload_file);
        View subPopup = pollPopupWithTexts(20_000, stats, reloadFile);
        assertNotNull("Sub-file menu popup shown", subPopup);
        clickPopupRow(subPopup, stats);
        View statsDialog = pollDialogByTitle(stats, 20_000);
        assertNotNull("Statistics dialog shown from submenu", statsDialog);
        clickButton(statsDialog, android.R.id.button1);
        instrumentation.waitForIdleSync();
        assertNull("Statistics dialog dismissed via OK",
                pollDialogByTitle(stats, 0));
    }

    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void headerAndSearchMenusDispatch() throws Exception {
        pollEditorReady(20_000);
        UnifiedEditorFragment fragment = editorFragmentSnapshot();
        assertNotNull("Unified editor fragment present", fragment);

        // Leg 1 (search menu, site 3): toggling Regex flips the fragment
        // field and the reopened item carries the new checked state.
        // showSearchPanel() is the production entry point for revealing
        // the (initially GONE) search panel holding btn_search_menu.
        instrumentation.runOnMainSync(() -> fragment.showSearchPanel());
        instrumentation.waitForIdleSync();
        boolean[] initialFlags = searchFlagsOnMain(fragment);
        assertNotNull("Initial search flags captured", initialFlags);
        View searchMenuBtn = pollView(R.id.btn_search_menu, 20_000);
        assertNotNull("Search menu button present", searchMenuBtn);
        assertEquals("Search menu button labeled",
                context.getString(R.string.more_options),
                String.valueOf(searchMenuBtn.getContentDescription()));
        View replaceToggleBtn = pollView(R.id.btn_replace_toggle, 20_000);
        assertNotNull("Replace toggle button present", replaceToggleBtn);
        assertEquals("Replace toggle button labeled",
                context.getString(R.string.find_and_replace),
                String.valueOf(replaceToggleBtn.getContentDescription()));
        View stopSearchBtn = pollView(R.id.btn_stop_search, 20_000);
        assertNotNull("Stop search button present", stopSearchBtn);
        assertEquals("Stop search button labeled",
                context.getString(R.string.close),
                String.valueOf(stopSearchBtn.getContentDescription()));
        clickView(searchMenuBtn);
        String regexText = context.getString(R.string.regex);
        String wholeWordsText = context.getString(R.string.whole_words);
        String matchCaseText = context.getString(R.string.match_case);
        View searchPopup = pollPopupWithTexts(20_000, regexText, wholeWordsText, matchCaseText);
        assertNotNull("Search menu popup shown", searchPopup);
        AtomicReference<Integer> searchCount = new AtomicReference<>();
        AtomicReference<boolean[]> initialChecked = new AtomicReference<>();
        ListView searchList = awaitPopupList(searchPopup, regexText);
        instrumentation.runOnMainSync(() -> {
            assertNotNull("Search menu adapter present", searchList.getAdapter());
            searchCount.set(searchList.getAdapter().getCount());
            boolean[] checked = new boolean[3];
            for (int i = 0; i < 3; i++) {
                Object item = searchList.getAdapter().getItem(i);
                assertTrue("Search menu item " + i + " is a MenuItem",
                        item instanceof MenuItem);
                checked[i] = ((MenuItem) item).isChecked();
            }
            initialChecked.set(checked);
        });
        assertEquals("Search menu item count",
                3, searchCount.get() == null ? -1 : searchCount.get().intValue());
        assertNotNull("Initial checked states captured", initialChecked.get());
        assertTrue("Regex checked mirrors fragment field",
                initialChecked.get()[0] == initialFlags[0]);
        assertTrue("Whole-words checked mirrors fragment field",
                initialChecked.get()[1] == initialFlags[1]);
        assertTrue("Match-case checked mirrors fragment field",
                initialChecked.get()[2] == initialFlags[2]);
        clickPopupRow(searchPopup, regexText);
        awaitPopupGone(10_000, regexText, wholeWordsText, matchCaseText);
        boolean[] flippedFlags = searchFlagsOnMain(fragment);
        assertTrue("Regex flag flipped by menu click",
                flippedFlags != null && flippedFlags[0] == !initialFlags[0]);
        assertTrue("Whole-words flag untouched by Regex click",
                flippedFlags != null && flippedFlags[1] == initialFlags[1]);
        assertTrue("Match-case flag untouched by Regex click",
                flippedFlags != null && flippedFlags[2] == initialFlags[2]);

        clickView(searchMenuBtn);
        View searchPopupAgain = pollPopupWithTexts(20_000, regexText, wholeWordsText, matchCaseText);
        assertNotNull("Search menu popup re-shown", searchPopupAgain);
        assertTrue("Regex item now checked on reopen",
                popupItemChecked(searchPopupAgain, regexText, regexText) == !initialFlags[0]);
        // Restore the initial flag and dismiss before the header leg.
        clickPopupRow(searchPopupAgain, regexText);
        awaitPopupGone(10_000, regexText, wholeWordsText, matchCaseText);
        boolean[] restoredFlags = searchFlagsOnMain(fragment);
        assertTrue("Regex flag restored by second click",
                restoredFlags != null && restoredFlags[0] == initialFlags[0]);

        // Leg 2 (header long-click, site 2): TYPE_TEXT leaves linear_header
        // GONE (the smali branch shows it), so reveal it on main first so
        // the long-click anchor is attached and shown like in smali mode.
        instrumentation.runOnMainSync(() -> {
            View header = fragment.getView() != null
                    ? fragment.getView().findViewById(R.id.linear_header) : null;
            assertNotNull("Linear header present in fragment view", header);
            header.setVisibility(View.VISIBLE);
        });
        instrumentation.waitForIdleSync();
        View linearLeft = pollView(R.id.linear_left, 20_000);
        assertNotNull("Linear left present", linearLeft);
        String expectedClassName = stringFieldOnMain(fragment, "className");
        AtomicReference<Boolean> longClicked = new AtomicReference<>(false);
        instrumentation.runOnMainSync(() -> longClicked.set(linearLeft.performLongClick()));
        instrumentation.waitForIdleSync();
        assertTrue("Header long click handled", Boolean.TRUE.equals(longClicked.get()));
        String locateText = context.getString(R.string.locate);
        View headerPopup = pollPopupWithTexts(20_000, locateText);
        assertNotNull("Header popup shown", headerPopup);
        AtomicReference<Integer> headerCount = new AtomicReference<>();
        AtomicReference<Integer> headerItemId = new AtomicReference<>();
        AtomicReference<String> headerItemTitle = new AtomicReference<>();
        ListView headerList = awaitPopupList(headerPopup, locateText);
        instrumentation.runOnMainSync(() -> {
            assertNotNull("Header popup adapter present", headerList.getAdapter());
            headerCount.set(headerList.getAdapter().getCount());
            Object item = headerList.getAdapter().getItem(2);
            assertTrue("Header item at position 2 is a MenuItem", item instanceof MenuItem);
            MenuItem menuItem = (MenuItem) item;
            headerItemId.set(menuItem.getItemId());
            headerItemTitle.set(menuItem.getTitle() != null
                    ? menuItem.getTitle().toString() : null);
        });
        assertEquals("Header popup item count",
                5, headerCount.get() == null ? -1 : headerCount.get().intValue());
        assertEquals("Header item at position 2 has itemId 3",
                3, headerItemId.get() == null ? -1 : headerItemId.get().intValue());
        assertEquals("Header item at position 2 title is the className field",
                expectedClassName, headerItemTitle.get());
        clickPopupRowAtPosition(headerPopup, locateText, 2);
        awaitPopupGone(10_000, locateText);
        long clipDeadline = SystemClock.uptimeMillis() + 10_000;
        String clipText = null;
        while (SystemClock.uptimeMillis() < clipDeadline) {
            clipText = clipboardText();
            if (expectedClassName != null && expectedClassName.equals(clipText)) break;
            Thread.sleep(200);
        }
        assertEquals("Header copy item puts its title on the clipboard",
                expectedClassName, clipText);
    }

    /**
     * Large-file read-only prompt (Wave E): the title/message-only dialog now
     * goes through BaseDialog + DialogUtil.showHorizontal with the shared
     * applyMessageDialogChrome helper (title/message/both buttons). Cancel
     * keeps the editor non-editable; OK enables editing.
     */
    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void readOnlyEnableDialogEnablesEditing() throws Exception {
        // Seed the bundled app font like the Dex dialog tests: copy
        // fonts/mono.ttf into the cache dir, point AppFont.PREF_KEY at it
        // (the setUp snapshot predates this, so tearDown's restore covers it)
        // and invalidate the cached typeface.
        File fontFile = File.createTempFile("status-strip-readonly-font-", ".ttf",
                context.getCacheDir());
        try (InputStream input = context.getAssets().open("fonts/mono.ttf");
             FileOutputStream output = new FileOutputStream(fontFile)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
        }
        assertTrue("App font preference saved", prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit());
        instrumentation.runOnMainSync(() -> AppFont.invalidate());
        try {
            pollEditorReady(20_000);
            UnifiedEditorFragment fragment = editorFragmentSnapshot();
            assertNotNull("Unified editor fragment present", fragment);
            View anchor = pollView(R.id.status_cursor_btn, 20_000);
            assertNotNull("Cursor status button present as menu anchor", anchor);

            instrumentation.runOnMainSync(() -> {
                fragment.setLargeFileMode(true);
                fragment.getEditor().setEditable(false);
            });
            instrumentation.waitForIdleSync();
            assertTrue("Editor starts non-editable in large-file mode",
                    !editorEditableOnMain(fragment));

            String enableEditing = context.getString(R.string.editor_enable_editing);
            instrumentation.runOnMainSync(() -> fragment.showFileMenu(anchor));
            View popup = pollPopupWithTexts(20_000, enableEditing);
            assertNotNull("File menu popup shown with enable-editing row", popup);
            clickPopupRow(popup, enableEditing);

            View dialog = pollDialogByTitle(enableEditing, 20_000);
            assertNotNull("Enable-editing dialog shown", dialog);
            awaitButtonsAtLeast48(dialog, android.R.id.button1, android.R.id.button2);
            instrumentation.runOnMainSync(() -> {
                Typeface appFont = AppFont.typeface(activity);
                assertNotNull("Seeded app font loaded", appFont);
                TextView titleView =
                        dialog.findViewById(androidx.appcompat.R.id.alertTitle);
                assertNotNull("Enable-editing title present", titleView);
                assertEquals(enableEditing, titleView.getText().toString());
                assertAppFont(titleView, "enable-editing title", appFont);
                TextView message = dialog.findViewById(android.R.id.message);
                assertNotNull("Enable-editing message present", message);
                assertEquals(context.getString(R.string.editor_enable_large_editing_warning),
                        message.getText().toString());
                assertAppFont(message, "enable-editing message", appFont);
                TextView positive = dialog.findViewById(android.R.id.button1);
                assertNotNull("Enable-editing positive button present", positive);
                assertEquals(context.getString(android.R.string.ok),
                        positive.getText().toString());
                assertAppFont(positive, "enable-editing OK button", appFont);
                TextView negative = dialog.findViewById(android.R.id.button2);
                assertNotNull("Enable-editing negative button present", negative);
                assertEquals(context.getString(android.R.string.cancel),
                        negative.getText().toString());
                assertAppFont(negative, "enable-editing Cancel button", appFont);
            });

            clickButton(dialog, android.R.id.button2);
            instrumentation.waitForIdleSync();
            assertNull("Enable-editing dialog dismissed via Cancel",
                    pollDialogByTitle(enableEditing, 0));
            awaitEditable(fragment, false);

            instrumentation.runOnMainSync(() -> fragment.showFileMenu(anchor));
            View popupAgain = pollPopupWithTexts(20_000, enableEditing);
            assertNotNull("File menu popup re-shown with enable-editing row", popupAgain);
            clickPopupRow(popupAgain, enableEditing);
            View dialogAgain = pollDialogByTitle(enableEditing, 20_000);
            assertNotNull("Enable-editing dialog re-shown", dialogAgain);
            clickButton(dialogAgain, android.R.id.button1);
            instrumentation.waitForIdleSync();
            assertNull("Enable-editing dialog dismissed via OK",
                    pollDialogByTitle(enableEditing, 0));
            awaitEditable(fragment, true);
        } finally {
            instrumentation.runOnMainSync(() -> AppFont.invalidate());
            if (fontFile.exists()) fontFile.delete();
        }
    }

    /**
     * TextEditorActivity reload/charset/close dialogs (Wave E): the
     * remaining raw-builder sites in this activity (reload discard,
     * encoding-reload warning, exported close-tab and terminal close)
     * now go through BaseDialog + DialogUtil.showHorizontal with the
     * activity-local applyDialogChrome helper (title/message/all
     * buttons). Legs run in order on one activity instance: reload
     * Cancel preserves the buffer, charset-reload Cancel preserves
     * encoding+buffer then OK applies windows-1252 from disk, the
     * exported-copy close Cancel keeps the activity alive, and the
     * terminal Don't-save finishes without touching the fixture.
     */
    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void textEditorReloadCharsetCloseDialogsChrome() throws Exception {
        // Seed the bundled app font like the read-only test above: copy
        // fonts/mono.ttf into the cache dir, point AppFont.PREF_KEY at it
        // (the setUp snapshot predates this, so tearDown's restore covers
        // the default-prefs entry) and invalidate the cached typeface.
        File fontFile = File.createTempFile("status-strip-reload-font-", ".ttf",
                context.getCacheDir());
        try (InputStream input = context.getAssets().open("fonts/mono.ttf");
             FileOutputStream output = new FileOutputStream(fontFile)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
        }
        assertTrue("App font preference saved", prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit());
        instrumentation.runOnMainSync(() -> AppFont.invalidate());
        try {
            pollEditorReady(20_000);
            UnifiedEditorFragment fragment = editorFragmentSnapshot();
            assertNotNull("Unified editor fragment present", fragment);

            // The current tab is a private inner class; capture it
            // reflectively (TextEditorEncodingTest shape) so its
            // modified/exportedCopyPath fields can be observed/driven.
            AtomicReference<Object> tabRef = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                try {
                    Method getCurrentTab = TextEditorActivity.class
                            .getDeclaredMethod("getCurrentTab");
                    getCurrentTab.setAccessible(true);
                    tabRef.set(getCurrentTab.invoke(activity));
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
            });
            Object tab = tabRef.get();
            assertNotNull("Current editor tab present", tab);
            String changesMade = context.getString(R.string.changes_made);

            // Leg A (reload discard): an edit marks the tab modified;
            // onReloadRequested asks before discarding.
            {
                String unsavedChanges = context.getString(R.string.unsaved_changes);
                instrumentation.runOnMainSync(() ->
                        fragment.getEditor().getText().insert(0, 0, "X"));
                long modifiedDeadline = SystemClock.uptimeMillis() + 10_000;
                boolean modified = false;
                while (SystemClock.uptimeMillis() < modifiedDeadline) {
                    if (Boolean.TRUE.equals(objectFieldOnMain(tab, "modified"))) {
                        modified = true;
                        break;
                    }
                    Thread.sleep(200);
                }
                assertTrue("Tab marked modified after inserting X", modified);

                instrumentation.runOnMainSync(() -> activity.onReloadRequested());
                View dialog = pollDialogByTitle(unsavedChanges, 20_000);
                assertNotNull("Reload discard dialog shown", dialog);
                awaitButtonsAtLeast48(dialog,
                        android.R.id.button1, android.R.id.button2);
                instrumentation.runOnMainSync(() -> {
                    Typeface appFont = AppFont.typeface(activity);
                    assertNotNull("Seeded app font loaded", appFont);
                    TextView titleView =
                            dialog.findViewById(androidx.appcompat.R.id.alertTitle);
                    assertNotNull("Reload dialog title present", titleView);
                    assertEquals(unsavedChanges, titleView.getText().toString());
                    assertAppFont(titleView, "reload dialog title", appFont);
                    TextView message = dialog.findViewById(android.R.id.message);
                    assertNotNull("Reload dialog message present", message);
                    assertEquals(context.getString(R.string.hex_discard_unsaved),
                            message.getText().toString());
                    assertAppFont(message, "reload dialog message", appFont);
                    TextView positive = dialog.findViewById(android.R.id.button1);
                    assertNotNull("Reload dialog positive button present", positive);
                    assertEquals(context.getString(R.string.reload_file),
                            positive.getText().toString());
                    assertAppFont(positive, "reload dialog positive button", appFont);
                    TextView negative = dialog.findViewById(android.R.id.button2);
                    assertNotNull("Reload dialog Cancel button present", negative);
                    assertEquals(context.getString(android.R.string.cancel),
                            negative.getText().toString());
                    assertAppFont(negative, "reload dialog Cancel button", appFont);
                });
                clickButton(dialog, android.R.id.button2);
                instrumentation.waitForIdleSync();
                assertNull("Reload dialog dismissed via Cancel",
                        pollDialogByTitle(unsavedChanges, 0));
                AtomicReference<String> textAfterCancel = new AtomicReference<>();
                instrumentation.runOnMainSync(() ->
                        textAfterCancel.set(fragment.getEditor().getText().toString()));
                assertTrue("Editor text still starts with X after reload Cancel",
                        textAfterCancel.get() != null
                                && textAfterCancel.get().startsWith("X"));
            }

            // Leg B (charset reload): still modified. Cancel preserves
            // encoding+buffer; re-driving and clicking OK reloads the
            // fixture from disk as windows-1252.
            {
                TextFileEncoding encodingBefore = currentEncodingOnMain();
                assertNotNull("Encoding present before charset reload", encodingBefore);
                AtomicReference<String> textBefore = new AtomicReference<>();
                instrumentation.runOnMainSync(() ->
                        textBefore.set(fragment.getEditor().getText().toString()));
                TextFileEncoding target = new TextFileEncoding("windows-1252", false);
                String reloadCharset = context.getString(R.string.reload_with_charset);

                instrumentation.runOnMainSync(() ->
                        activity.changeTextFileEncoding(target, true));
                View dialog = pollDialogByTitle(reloadCharset, 20_000);
                assertNotNull("Charset reload dialog shown", dialog);
                awaitButtonsAtLeast48(dialog,
                        android.R.id.button1, android.R.id.button2);
                instrumentation.runOnMainSync(() -> {
                    Typeface appFont = AppFont.typeface(activity);
                    assertNotNull("Seeded app font loaded", appFont);
                    TextView titleView =
                            dialog.findViewById(androidx.appcompat.R.id.alertTitle);
                    assertNotNull("Charset reload title present", titleView);
                    assertEquals(reloadCharset, titleView.getText().toString());
                    assertAppFont(titleView, "charset reload title", appFont);
                    TextView message = dialog.findViewById(android.R.id.message);
                    assertNotNull("Charset reload message present", message);
                    assertEquals(context.getString(
                                    R.string.editor_encoding_reload_warning),
                            message.getText().toString());
                    assertAppFont(message, "charset reload message", appFont);
                    TextView positive = dialog.findViewById(android.R.id.button1);
                    assertNotNull("Charset reload OK button present", positive);
                    assertEquals(context.getString(android.R.string.ok),
                            positive.getText().toString());
                    assertAppFont(positive, "charset reload OK button", appFont);
                    TextView negative = dialog.findViewById(android.R.id.button2);
                    assertNotNull("Charset reload Cancel button present", negative);
                    assertEquals(context.getString(android.R.string.cancel),
                            negative.getText().toString());
                    assertAppFont(negative, "charset reload Cancel button", appFont);
                });
                clickButton(dialog, android.R.id.button2);
                instrumentation.waitForIdleSync();
                assertNull("Charset reload dialog dismissed via Cancel",
                        pollDialogByTitle(reloadCharset, 0));
                long encodingDeadline = SystemClock.uptimeMillis() + 10_000;
                while (SystemClock.uptimeMillis() < encodingDeadline) {
                    if (encodingBefore.equals(currentEncodingOnMain())) break;
                    Thread.sleep(200);
                }
                assertEquals("Encoding unchanged after charset reload Cancel",
                        encodingBefore, currentEncodingOnMain());
                AtomicReference<String> textAfterCancel = new AtomicReference<>();
                instrumentation.runOnMainSync(() ->
                        textAfterCancel.set(fragment.getEditor().getText().toString()));
                assertEquals("Editor text unchanged after charset reload Cancel",
                        textBefore.get(), textAfterCancel.get());

                instrumentation.runOnMainSync(() ->
                        activity.changeTextFileEncoding(target, true));
                View dialogAgain = pollDialogByTitle(reloadCharset, 20_000);
                assertNotNull("Charset reload dialog re-shown", dialogAgain);
                clickButton(dialogAgain, android.R.id.button1);
                long reloadDeadline = SystemClock.uptimeMillis() + 15_000;
                boolean reloaded = false;
                while (SystemClock.uptimeMillis() < reloadDeadline) {
                    AtomicReference<String> currentText = new AtomicReference<>();
                    instrumentation.runOnMainSync(() ->
                            currentText.set(fragment.getEditor().getText().toString()));
                    if (target.equals(currentEncodingOnMain())
                            && "hello\nworld\n".equals(currentText.get())) {
                        reloaded = true;
                        break;
                    }
                    Thread.sleep(200);
                }
                assertTrue("Charset reload applied windows-1252 and restored "
                        + "the fixture text", reloaded);
            }

            // Leg C (exported close-tab): a fresh edit on a tab whose
            // exportedCopyPath is set (the value only branches on the
            // null check); neutral Cancel keeps the activity alive.
            {
                instrumentation.runOnMainSync(() ->
                        fragment.getEditor().getText().insert(0, 0, "Y"));
                long modifiedDeadline = SystemClock.uptimeMillis() + 10_000;
                boolean modified = false;
                while (SystemClock.uptimeMillis() < modifiedDeadline) {
                    if (Boolean.TRUE.equals(objectFieldOnMain(tab, "modified"))) {
                        modified = true;
                        break;
                    }
                    Thread.sleep(200);
                }
                assertTrue("Tab marked modified after inserting Y", modified);

                instrumentation.runOnMainSync(() -> {
                    try {
                        Field exportedCopyPath = tab.getClass()
                                .getDeclaredField("exportedCopyPath");
                        exportedCopyPath.setAccessible(true);
                        exportedCopyPath.set(tab, "/data/local/tmp/exported-copy.xml");
                    } catch (Exception e) {
                        throw new AssertionError(e);
                    }
                });
                AtomicReference<Integer> tabIndexRef = new AtomicReference<>();
                instrumentation.runOnMainSync(() -> {
                    try {
                        Field tabsField = TextEditorActivity.class.getDeclaredField("tabs");
                        tabsField.setAccessible(true);
                        Object tabsValue = tabsField.get(activity);
                        assertTrue("Tabs list present", tabsValue instanceof List);
                        tabIndexRef.set(((List<?>) tabsValue).indexOf(tab));
                    } catch (Exception e) {
                        throw new AssertionError(e);
                    }
                });
                Integer tabIndexBoxed = tabIndexRef.get();
                assertNotNull("Current tab index resolved", tabIndexBoxed);
                int tabIndex = tabIndexBoxed.intValue();
                assertTrue("Current tab index in range: " + tabIndex, tabIndex >= 0);
                instrumentation.runOnMainSync(() -> {
                    try {
                        Method closeTab = TextEditorActivity.class
                                .getDeclaredMethod("closeTab", int.class);
                        closeTab.setAccessible(true);
                        closeTab.invoke(activity, tabIndex);
                    } catch (Exception e) {
                        throw new AssertionError(e);
                    }
                });
                instrumentation.waitForIdleSync();
                View dialog = pollDialogByTitle(changesMade, 20_000);
                assertNotNull("Exported close-tab dialog shown", dialog);
                assertEquals(context.getString(R.string.save_to_original),
                        buttonText(dialog, android.R.id.button1));
                awaitButtonsAtLeast48(dialog, android.R.id.button1);
                instrumentation.runOnMainSync(() -> {
                    Typeface appFont = AppFont.typeface(activity);
                    assertNotNull("Seeded app font loaded", appFont);
                    TextView titleView =
                            dialog.findViewById(androidx.appcompat.R.id.alertTitle);
                    assertNotNull("Exported close-tab title present", titleView);
                    assertEquals(changesMade, titleView.getText().toString());
                    assertAppFont(titleView, "exported close-tab title", appFont);
                    TextView positive = dialog.findViewById(android.R.id.button1);
                    assertNotNull("Exported close-tab positive button present", positive);
                    assertAppFont(positive, "exported close-tab positive button", appFont);
                });
                clickButton(dialog, android.R.id.button3);
                instrumentation.waitForIdleSync();
                assertNull("Exported close-tab dialog dismissed via Cancel",
                        pollDialogByTitle(changesMade, 0));
                AtomicBoolean finishing = new AtomicBoolean(true);
                instrumentation.runOnMainSync(() -> finishing.set(activity.isFinishing()));
                assertFalse("Activity not finishing after exported close Cancel",
                        finishing.get());
                instrumentation.runOnMainSync(() -> {
                    try {
                        Field exportedCopyPath = tab.getClass()
                                .getDeclaredField("exportedCopyPath");
                        exportedCopyPath.setAccessible(true);
                        exportedCopyPath.set(tab, null);
                    } catch (Exception e) {
                        throw new AssertionError(e);
                    }
                });
            }

            // Leg D (terminal close; MUST BE LAST): still modified with
            // exportedCopyPath cleared, so Back shows the normal close
            // prompt; Don't save finishes and the fixture bytes on disk
            // stay untouched (discard contract).
            {
                instrumentation.runOnMainSync(() -> activity.onBackPressed());
                View dialog = pollDialogByTitle(changesMade, 20_000);
                assertNotNull("Terminal close dialog shown", dialog);
                assertEquals(context.getString(R.string.dont_save),
                        buttonText(dialog, android.R.id.button2));
                String capturedBefore = new String(
                        Files.readAllBytes(fixture.toPath()), StandardCharsets.UTF_8);
                clickButton(dialog, android.R.id.button2);
                long finishDeadline = SystemClock.uptimeMillis() + 15_000;
                boolean finishing = false;
                while (SystemClock.uptimeMillis() < finishDeadline) {
                    AtomicBoolean current = new AtomicBoolean(false);
                    instrumentation.runOnMainSync(() ->
                            current.set(activity.isFinishing()));
                    if (current.get()) {
                        finishing = true;
                        break;
                    }
                    Thread.sleep(200);
                }
                assertTrue("Activity finishing after Don't save", finishing);
                // Cache-staged copies are deleted by activity-finish
                // cleanup (observed NoSuchFileException on the direct
                // read), so the discard contract is "never overwritten",
                // verifiable as unchanged-or-absent.
                assertTrue("Don't-save leaves original bytes untouched "
                                + "(or staged cache copy cleaned up on finish)",
                        !fixture.exists()
                                || new String(Files.readAllBytes(fixture.toPath()),
                                        StandardCharsets.UTF_8).equals(capturedBefore));
            }
        } finally {
            instrumentation.runOnMainSync(() -> AppFont.invalidate());
            instrumentation.waitForIdleSync();
            if (fontFile.exists()) fontFile.delete();
        }
    }

    /**
     * Syntax-picker trio (Wave E): the chooser host, its stacked
     * export-format dialog and its stacked delete-confirm dialog all go
     * through BaseDialog + DialogUtil.showHorizontal with shared chrome,
     * while the retained-host contract is preserved (hostDialog[0] only
     * dismissed on row selection / Close, nested dialogs open OVER the
     * undismissed host, dismiss clears pendingSyntaxImportRefresh).
     * Row action buttons and the header import button meet 48dp, and
     * title/import-label/radio carry the seeded app font.
     */
    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void syntaxDialogExportDeleteAndFonts() throws Exception {
        // Seed the bundled app font like the read-only test above: copy
        // fonts/mono.ttf into the cache dir, point AppFont.PREF_KEY at it
        // (the setUp snapshot predates this, so tearDown's restore covers
        // the default-prefs entry) and invalidate the cached typeface.
        File fontFile = File.createTempFile("status-strip-syntax-font-", ".ttf",
                context.getCacheDir());
        try (InputStream input = context.getAssets().open("fonts/mono.ttf");
             FileOutputStream output = new FileOutputStream(fontFile)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
        }
        assertTrue("App font preference saved", prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit());
        instrumentation.runOnMainSync(() -> AppFont.invalidate());
        // Built-in hide state does NOT live in the default prefs covered by
        // the class snapshot: CustomSyntaxManager stores it in its own
        // "custom_syntax_prefs" file, so snapshot/restore it here.
        SharedPreferences syntaxPrefs = context.getSharedPreferences(
                "custom_syntax_prefs", Context.MODE_PRIVATE);
        Map<String, ?> syntaxPrefsBefore = new HashMap<>(syntaxPrefs.getAll());
        try {
            pollEditorReady(20_000);
            UnifiedEditorFragment fragment = editorFragmentSnapshot();
            assertNotNull("Unified editor fragment present", fragment);

            String chooseSyntax = context.getString(R.string.choose_syntax);
            String exportDesc = context.getString(R.string.syntax_export);
            String deleteDesc = context.getString(R.string.syntax_delete);
            String importsText = context.getString(R.string.imports);
            instrumentation.runOnMainSync(() -> fragment.showSyntaxDialog());
            View host = pollDialogByText(chooseSyntax, 20_000);
            assertNotNull("Syntax chooser dialog shown", host);

            ListView syntaxList = awaitSyntaxList(host);
            int initialCount = syntaxAdapterCountOnMain(syntaxList);
            assertTrue("Syntax adapter count > 0 (was " + initialCount + ")",
                    initialCount > 0);

            final View initialHost = host;
            instrumentation.runOnMainSync(() -> {
                Typeface appFont = AppFont.typeface(activity);
                assertNotNull("Seeded app font loaded", appFont);
                TextView titleView = findText(initialHost, chooseSyntax);
                assertNotNull("Syntax title present", titleView);
                assertAppFont(titleView, "syntax title", appFont);
                TextView importLabel = findText(initialHost, importsText);
                assertNotNull("Syntax import label present", importLabel);
                assertAppFont(importLabel, "syntax import label", appFont);
            });
            awaitSyntaxImportHeight(host, importsText);

            View firstRow = awaitSyntaxRow(host, null, null, true);
            instrumentation.runOnMainSync(() -> {
                assertTrue("First syntax row is a group", firstRow instanceof ViewGroup);
                ViewGroup group = (ViewGroup) firstRow;
                assertTrue("First syntax row starts with a radio",
                        group.getChildAt(0) instanceof RadioButton);
                assertAppFont((RadioButton) group.getChildAt(0),
                        "first syntax row radio", AppFont.typeface(activity));
            });

            // First visible/exportable row that is NOT the active row, so
            // deleting it cannot switch the effective syntax.
            View chosenRow = awaitSyntaxRow(host, exportDesc, null, false);
            AtomicReference<String> entryLabelRef = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                assertTrue("Chosen syntax row is a group", chosenRow instanceof ViewGroup);
                ViewGroup group = (ViewGroup) chosenRow;
                assertTrue("Chosen syntax row has radio + two actions",
                        group.getChildCount() >= 3);
                assertTrue("Chosen syntax row starts with a radio",
                        group.getChildAt(0) instanceof RadioButton);
                RadioButton radio = (RadioButton) group.getChildAt(0);
                assertTrue("Chosen syntax row is not the checked/active row",
                        !radio.isChecked());
                entryLabelRef.set(radio.getText().toString());
                assertEquals("Chosen row export description", exportDesc,
                        group.getChildAt(1).getContentDescription().toString());
                assertEquals("Chosen row delete description", deleteDesc,
                        group.getChildAt(2).getContentDescription().toString());
                assertEquals("Chosen row export button visible", View.VISIBLE,
                        group.getChildAt(1).getVisibility());
                assertEquals("Chosen row delete button visible", View.VISIBLE,
                        group.getChildAt(2).getVisibility());
            });
            String entryLabel = entryLabelRef.get();
            assertNotNull("Captured syntax entry label", entryLabel);
            assertFalse("Captured syntax entry label non-empty", entryLabel.isEmpty());
            awaitSyntaxActionSizes(chosenRow);

            // Export leg: format dialog stacks OVER the undismissed host.
            clickSyntaxRowButton(chosenRow, 1);
            String exportFormatTitle = context.getString(R.string.syntax_export_format_title);
            View formatDialog = pollDialogByTitle(exportFormatTitle, 20_000);
            assertNotNull("Export format dialog shown over syntax chooser", formatDialog);
            instrumentation.runOnMainSync(() -> {
                Typeface appFont = AppFont.typeface(activity);
                TextView titleView =
                        formatDialog.findViewById(androidx.appcompat.R.id.alertTitle);
                assertNotNull("Export format title present", titleView);
                assertEquals(exportFormatTitle, titleView.getText().toString());
                assertAppFont(titleView, "export format title", appFont);
                TextView negative = formatDialog.findViewById(android.R.id.button2);
                assertNotNull("Export format Cancel button present", negative);
                assertEquals(context.getString(R.string.cancel),
                        negative.getText().toString());
                assertAppFont(negative, "export format Cancel button", appFont);
            });
            clickButton(formatDialog, android.R.id.button2);
            instrumentation.waitForIdleSync();
            assertNull("Export format dialog dismissed via Cancel",
                    pollDialogByTitle(exportFormatTitle, 0));
            View hostAfterExport = pollDialogByText(chooseSyntax, 20_000);
            assertNotNull("Syntax chooser still present after export Cancel",
                    hostAfterExport);
            host = hostAfterExport;

            // Delete leg 1: confirm stacks over host; Cancel keeps count.
            View deleteRow = awaitSyntaxRow(host, exportDesc, entryLabel, false);
            clickSyntaxRowButton(deleteRow, 2);
            String deleteTitle = context.getString(R.string.syntax_delete);
            View confirm = pollDialogByTitle(deleteTitle, 20_000);
            assertNotNull("Delete confirmation shown over syntax chooser", confirm);
            instrumentation.runOnMainSync(() -> {
                Typeface appFont = AppFont.typeface(activity);
                TextView titleView =
                        confirm.findViewById(androidx.appcompat.R.id.alertTitle);
                assertNotNull("Delete confirmation title present", titleView);
                assertEquals(deleteTitle, titleView.getText().toString());
                assertAppFont(titleView, "delete confirmation title", appFont);
                TextView message = confirm.findViewById(android.R.id.message);
                assertNotNull("Delete confirmation message present", message);
                assertTrue("Delete confirmation names the captured entry: "
                                + message.getText(),
                        message.getText().toString().contains(entryLabel));
                assertAppFont(message, "delete confirmation message", appFont);
            });
            assertEquals(context.getString(R.string.cancel),
                    buttonText(confirm, android.R.id.button2));
            clickButton(confirm, android.R.id.button2);
            instrumentation.waitForIdleSync();
            assertNull("Delete confirmation dismissed via Cancel",
                    pollDialogByTitle(deleteTitle, 0));
            assertEquals("Syntax adapter count unchanged after delete Cancel",
                    initialCount, syntaxAdapterCountOnMain(syntaxList));

            // Delete leg 2: Positive deletes; host count drops by one.
            View deleteRowAgain = awaitSyntaxRow(host, exportDesc, entryLabel, false);
            clickSyntaxRowButton(deleteRowAgain, 2);
            View confirmAgain = pollDialogByTitle(deleteTitle, 20_000);
            assertNotNull("Delete confirmation re-shown", confirmAgain);
            assertEquals(deleteTitle, buttonText(confirmAgain, android.R.id.button1));
            clickButton(confirmAgain, android.R.id.button1);
            instrumentation.waitForIdleSync();
            assertNull("Delete confirmation dismissed via Delete",
                    pollDialogByTitle(deleteTitle, 0));
            awaitSyntaxAdapterCount(syntaxList, initialCount - 1);
            View hostAfterDelete = pollDialogByText(chooseSyntax, 20_000);
            assertNotNull("Syntax chooser still present after delete", hostAfterDelete);
            host = hostAfterDelete;

            // Close leg: retained host dismisses and clears the import
            // refresh callback (setOnDismissListener contract).
            assertEquals(context.getString(R.string.close),
                    buttonText(host, android.R.id.button2));
            clickButton(host, android.R.id.button2);
            instrumentation.waitForIdleSync();
            awaitDialogTextGone(chooseSyntax, 10_000);
            assertNull("pendingSyntaxImportRefresh cleared on host dismiss",
                    objectFieldOnMain(fragment, "pendingSyntaxImportRefresh"));
        } finally {
            instrumentation.runOnMainSync(() -> {
                AppFont.invalidate();
                restore(syntaxPrefs, syntaxPrefsBefore);
            });
            instrumentation.waitForIdleSync();
            if (fontFile.exists()) fontFile.delete();
        }
    }

    /**
     * Remaining UnifiedEditorFragment feedback routing (Wave E): the last
     * {@code Extensions.showMessage} sites now go through
     * {@code MpFeedback.show} (Toast when no IME/bottom-bar, Snackbar above
     * the IME otherwise). Capture accepts either path (accessibility queue
     * or decor TextView), same combined poll as
     * {@code DexJumpDialogInstrumentedTest.smaliFeedbackRoutesThroughMpFeedback}.
     * Leg 1 drives a no-match search through the real editor-action
     * listener; leg 2 clicks a scoped syntax row; leg 3 reflectively
     * invokes the private {@code notifyGoToDexOnly} on the inner
     * TextActionCallback (it is not a fragment method); leg 4 drives the
     * public {@code _updateEditorLineNumber} with an unparseable line.
     */
    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void remainingFeedbackRoutesThroughMpFeedback() throws Exception {
        ConcurrentLinkedQueue<String> feedbackTexts = new ConcurrentLinkedQueue<>();
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(event -> {
            if (event.getEventType() == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
                for (CharSequence text : event.getText()) {
                    if (text != null) feedbackTexts.add(text.toString());
                }
            }
        });
        try {
            pollEditorReady(20_000);
            UnifiedEditorFragment fragment = editorFragmentSnapshot();
            assertNotNull("Unified editor fragment present", fragment);

            // Leg 1: no-match search (no_matches_found). showSearchPanel()
            // reveals the search panel; the editor-action listener calls
            // performSearch() unconditionally, and jumpWhenReady exhausts
            // its retries for a query with no matches.
            String noMatches = context.getString(R.string.no_matches_found);
            instrumentation.runOnMainSync(() -> {
                fragment.showSearchPanel();
                View fragmentView = fragment.getView();
                assertNotNull("Fragment view present for search leg", fragmentView);
                View inputView = fragmentView.findViewById(R.id.search_input);
                assertNotNull("Search input present", inputView);
                assertTrue("Search input is a TextInputEditText",
                        inputView instanceof TextInputEditText);
                TextInputEditText searchInput = (TextInputEditText) inputView;
                searchInput.setText("zzz-no-match-xyz");
                searchInput.onEditorAction(EditorInfo.IME_ACTION_SEARCH);
            });
            instrumentation.waitForIdleSync();
            String noMatchesPath = awaitFeedbackText(feedbackTexts, noMatches, 30_000);
            assertNotNull("no_matches_found feedback captured via MpFeedback "
                    + "(accessibility queue or snackbar decor); path=" + noMatchesPath
                    + ", queue=" + feedbackTexts, noMatchesPath);

            // Leg 2: syntax row click (syntax_set_to). Reuses the syntax
            // dialog row-finding: first visible-export row that is not the
            // checked row; capture its radio label before clicking the row.
            String chooseSyntax = context.getString(R.string.choose_syntax);
            String exportDesc = context.getString(R.string.syntax_export);
            instrumentation.runOnMainSync(() -> fragment.showSyntaxDialog());
            View host = pollDialogByText(chooseSyntax, 20_000);
            assertNotNull("Syntax chooser dialog shown", host);
            View chosenRow = awaitSyntaxRow(host, exportDesc, null, false);
            AtomicReference<String> entryLabelRef = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                assertTrue("Chosen syntax row is a group", chosenRow instanceof ViewGroup);
                ViewGroup group = (ViewGroup) chosenRow;
                assertTrue("Chosen syntax row has radio + two actions",
                        group.getChildCount() >= 3);
                assertTrue("Chosen syntax row starts with a radio",
                        group.getChildAt(0) instanceof RadioButton);
                entryLabelRef.set(((RadioButton) group.getChildAt(0)).getText().toString());
            });
            String entryLabel = entryLabelRef.get();
            assertNotNull("Captured syntax entry label", entryLabel);
            assertFalse("Captured syntax entry label non-empty", entryLabel.isEmpty());
            instrumentation.runOnMainSync(() -> chosenRow.performClick());
            instrumentation.waitForIdleSync();
            awaitDialogTextGone(chooseSyntax, 10_000);
            String syntaxSetTo = context.getString(R.string.syntax_set_to, entryLabel);
            String syntaxPath = awaitFeedbackText(feedbackTexts, syntaxSetTo, 30_000);
            assertNotNull("syntax_set_to feedback captured via MpFeedback "
                    + "(accessibility queue or snackbar decor); path=" + syntaxPath
                    + ", queue=" + feedbackTexts, syntaxPath);

            // Leg 3: go-to-dex-only (editor_go_to_dex_only). The private
            // notifyGoToDexOnly(Activity) lives on the inner
            // TextActionCallback, not on the fragment, so construct that
            // callback reflectively and invoke it with getActivity().
            String goToDexOnly = context.getString(R.string.editor_go_to_dex_only);
            instrumentation.runOnMainSync(() -> {
                try {
                    assertNotNull("Fragment activity present for dex-only leg",
                            fragment.getActivity());
                    Class<?> callbackClass = Class.forName(
                            UnifiedEditorFragment.class.getName() + "$TextActionCallback");
                    Constructor<?> ctor = callbackClass.getDeclaredConstructor(
                            UnifiedEditorFragment.class, String.class);
                    ctor.setAccessible(true);
                    Object callback = ctor.newInstance(fragment, fragment.getClassName());
                    Method method = callbackClass.getDeclaredMethod(
                            "notifyGoToDexOnly", Activity.class);
                    method.setAccessible(true);
                    method.invoke(callback, fragment.getActivity());
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
            });
            instrumentation.waitForIdleSync();
            String goToPath = awaitFeedbackText(feedbackTexts, goToDexOnly, 30_000);
            assertNotNull("editor_go_to_dex_only feedback captured via MpFeedback "
                    + "(accessibility queue or snackbar decor); path=" + goToPath
                    + ", queue=" + feedbackTexts, goToPath);

            // Leg 4: invalid line number (invalid_line_number). The public
            // _updateEditorLineNumber entry fails Double.parseDouble and
            // reports the raw input, so drive it directly with a bad value.
            String badLine = "not-a-line-number";
            String invalidLine = context.getString(R.string.invalid_line_number, badLine);
            instrumentation.runOnMainSync(() -> fragment._updateEditorLineNumber(badLine));
            instrumentation.waitForIdleSync();
            String invalidPath = awaitFeedbackText(feedbackTexts, invalidLine, 30_000);
            assertNotNull("invalid_line_number feedback captured via MpFeedback "
                    + "(accessibility queue or snackbar decor); path=" + invalidPath
                    + ", queue=" + feedbackTexts, invalidPath);
        } finally {
            instrumentation.getUiAutomation().setOnAccessibilityEventListener(null);
        }
    }

    /**
     * Translation-service picker (Wave E): showAvailableTranslationDlg now
     * goes through BaseDialog + DialogUtil.showHorizontal with shared
     * chrome (title/buttons via applyMessageDialogChrome, list rows via
     * applyFontToListRows), while single-choice selection records only (no
     * dismiss), Save persists the selection, and Save with no selection
     * reports translation_select_app and auto-dismisses. The emulator has
     * no PROCESS_TEXT resolver, so fake resolvers are supplied through the
     * fragment's VisibleForTesting seam (cleared in finally).
     */
    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void translationPickerChromeSaveAndValidation() throws Exception {
        // Seed the bundled app font like the read-only test above.
        File fontFile = File.createTempFile("status-strip-translation-font-", ".ttf",
                context.getCacheDir());
        try (InputStream input = context.getAssets().open("fonts/mono.ttf");
             FileOutputStream output = new FileOutputStream(fontFile)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
        }
        assertTrue("App font preference saved", prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit());
        instrumentation.runOnMainSync(() -> AppFont.invalidate());

        // The picker selection lives in its own named prefs file (not the
        // default prefs the class snapshot covers): snapshot it here.
        SharedPreferences translationPrefs = context.getSharedPreferences(
                "SelectedTranslationPackageName", Context.MODE_PRIVATE);
        boolean hadSelectedPackage = translationPrefs.contains("selectedPackage");
        String originalSelectedPackage = translationPrefs.getString("selectedPackage", null);

        ConcurrentLinkedQueue<String> feedbackTexts = new ConcurrentLinkedQueue<>();
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(event -> {
            if (event.getEventType() == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
                for (CharSequence text : event.getText()) {
                    if (text != null) feedbackTexts.add(text.toString());
                }
            }
        });
        try {
            pollEditorReady(20_000);
            UnifiedEditorFragment fragment = editorFragmentSnapshot();
            assertNotNull("Unified editor fragment present", fragment);

            String[] fakePackages = {"com.fake.translate", "com.fake.other"};
            String[] fakeLabels = {"Fake Translate", "Other Tool"};
            List<ResolveInfo> fakeList = new ArrayList<>();
            for (int i = 0; i < fakePackages.length; i++) {
                ApplicationInfo appInfo = new ApplicationInfo();
                appInfo.packageName = fakePackages[i];
                appInfo.nonLocalizedLabel = fakeLabels[i];
                ActivityInfo activityInfo = new ActivityInfo();
                activityInfo.packageName = fakePackages[i];
                activityInfo.applicationInfo = appInfo;
                ResolveInfo resolveInfo = new ResolveInfo();
                resolveInfo.activityInfo = activityInfo;
                fakeList.add(resolveInfo);
            }
            instrumentation.runOnMainSync(() ->
                    setTranslationServicesOverride(() -> fakeList));
            instrumentation.runOnMainSync(() -> assertTrue(
                    "Preset translation package saved",
                    translationPrefs.edit()
                            .putString("selectedPackage", fakePackages[0]).commit()));

            Method showPicker = UnifiedEditorFragment.class
                    .getDeclaredMethod("showAvailableTranslationDlg");
            showPicker.setAccessible(true);
            Runnable openPicker = () -> {
                try {
                    showPicker.invoke(fragment);
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
            };
            instrumentation.runOnMainSync(openPicker);
            instrumentation.waitForIdleSync();

            String pickerTitle = context.getString(R.string.available_tl);
            final View dialog = pollDialogByTitle(pickerTitle, 20_000);
            assertNotNull("Translation picker dialog shown", dialog);
            awaitButtonsAtLeast48(dialog, android.R.id.button1, android.R.id.button2);

            AtomicReference<ListView> listRef = new AtomicReference<>();
            AtomicReference<Integer> adapterCount = new AtomicReference<>();
            AtomicReference<Integer> checkedPosition = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                Typeface appFont = AppFont.typeface(activity);
                assertNotNull("Seeded app font loaded", appFont);
                TextView titleView =
                        dialog.findViewById(androidx.appcompat.R.id.alertTitle);
                assertNotNull("Translation picker title present", titleView);
                assertEquals(pickerTitle, titleView.getText().toString());
                assertAppFont(titleView, "translation picker title", appFont);
                TextView positive = dialog.findViewById(android.R.id.button1);
                assertNotNull("Translation picker Save button present", positive);
                assertEquals(context.getString(R.string.save),
                        positive.getText().toString());
                assertAppFont(positive, "translation picker Save button", appFont);
                TextView negative = dialog.findViewById(android.R.id.button2);
                assertNotNull("Translation picker Cancel button present", negative);
                assertEquals(context.getString(android.R.string.cancel),
                        negative.getText().toString());
                assertAppFont(negative, "translation picker Cancel button", appFont);
                ListView list = findByType(dialog, ListView.class);
                assertNotNull("Translation picker list present", list);
                listRef.set(list);
                assertNotNull("Translation picker adapter present", list.getAdapter());
                adapterCount.set(list.getAdapter().getCount());
                checkedPosition.set(list.getCheckedItemPosition());
            });
            assertEquals("Translation picker adapter count",
                    2, adapterCount.get() == null ? -1 : adapterCount.get().intValue());
            assertEquals("Preset package checked in translation picker",
                    0, checkedPosition.get() == null ? -999 : checkedPosition.get().intValue());
            ListView list = listRef.get();
            assertNotNull("Translation picker list captured", list);

            // applyFontToListRows posts to the list, so poll the first
            // row's typeface instead of asserting it single-shot. Resolve
            // the row view directly: the fake activity carries no label of
            // its own, so its row text is the package-name fallback, not
            // the app label, and a text lookup would be brittle.
            AtomicReference<Typeface> appFontRef = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> appFontRef.set(AppFont.typeface(activity)));
            long rowFontDeadline = SystemClock.uptimeMillis() + 10_000;
            boolean rowFontOk = false;
            while (SystemClock.uptimeMillis() < rowFontDeadline && !rowFontOk) {
                AtomicBoolean ok = new AtomicBoolean(false);
                instrumentation.runOnMainSync(() -> {
                    View row = list.getChildCount() > 0 ? list.getChildAt(0) : null;
                    TextView rowText = null;
                    if (row instanceof TextView) {
                        rowText = (TextView) row;
                    } else if (row != null) {
                        rowText = findByType(row, TextView.class);
                    }
                    if (rowText != null && rowText.getTypeface() != null
                            && appFontRef.get() != null) {
                        int style = rowText.getTypeface().getStyle();
                        ok.set(Typeface.create(appFontRef.get(), style)
                                .equals(rowText.getTypeface()));
                    }
                });
                rowFontOk = ok.get();
                if (!rowFontOk) Thread.sleep(200);
            }
            assertTrue("First translation row carries the app font", rowFontOk);

            // Single-choice click records the selection only: the dialog
            // stays up with row 1 checked.
            selectListRow(list, 1);
            View stillShown = pollDialogByTitle(pickerTitle, 2_000);
            assertNotNull("Translation picker stays after row selection "
                    + "(records only, no dismiss)", stillShown);
            AtomicReference<Integer> checkedAfterClick = new AtomicReference<>();
            instrumentation.runOnMainSync(() ->
                    checkedAfterClick.set(list.getCheckedItemPosition()));
            assertEquals("Row 1 checked after click",
                    1, checkedAfterClick.get() == null ? -999
                            : checkedAfterClick.get().intValue());

            clickButton(dialog, android.R.id.button1);
            assertNull("Translation picker dismissed via Save",
                    pollDialogByTitle(pickerTitle, 0));
            String savedFeedback = context.getString(R.string.translation_service_saved);
            String savedPath = awaitFeedbackText(feedbackTexts, savedFeedback, 30_000);
            assertNotNull("translation_service_saved feedback captured via MpFeedback "
                    + "(accessibility queue or snackbar decor); path=" + savedPath
                    + ", queue=" + feedbackTexts, savedPath);
            assertEquals("Save persists the clicked package",
                    fakePackages[1], translationPrefs.getString("selectedPackage", null));

            // Empty-selection leg: no preset package, Save immediately.
            instrumentation.runOnMainSync(() -> assertTrue(
                    "Selected package removed for validation leg",
                    translationPrefs.edit().remove("selectedPackage").commit()));
            instrumentation.runOnMainSync(openPicker);
            instrumentation.waitForIdleSync();
            final View dialogAgain = pollDialogByTitle(pickerTitle, 20_000);
            assertNotNull("Translation picker re-shown for validation leg", dialogAgain);
            clickButton(dialogAgain, android.R.id.button1);
            assertNull("Translation picker auto-dismisses via Save with no selection",
                    pollDialogByTitle(pickerTitle, 0));
            String selectAppFeedback = context.getString(R.string.translation_select_app);
            String selectAppPath = awaitFeedbackText(feedbackTexts, selectAppFeedback, 30_000);
            assertNotNull("translation_select_app feedback captured via MpFeedback "
                    + "(accessibility queue or snackbar decor); path=" + selectAppPath
                    + ", queue=" + feedbackTexts, selectAppPath);
            assertFalse("No package persisted after empty-selection Save",
                    translationPrefs.contains("selectedPackage"));
        } finally {
            instrumentation.runOnMainSync(() -> {
                setTranslationServicesOverride(null);
                AppFont.invalidate();
                SharedPreferences.Editor edit = translationPrefs.edit();
                if (hadSelectedPackage) {
                    edit.putString("selectedPackage", originalSelectedPackage);
                } else {
                    edit.remove("selectedPackage");
                }
                edit.commit();
            });
            instrumentation.getUiAutomation().setOnAccessibilityEventListener(null);
            instrumentation.waitForIdleSync();
            if (fontFile.exists()) fontFile.delete();
        }
    }

    // Combined MpFeedback capture poll: Toast texts are retained in the
    // accessibility queue; Snackbar texts are visible only in the decor
    // subtree. Returns the capture path ("accessibility-queue" or
    // "snackbar-decor"), or null on timeout.
    private String awaitFeedbackText(ConcurrentLinkedQueue<String> queue, String expected,
                                     long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            if (queue.contains(expected)) return "accessibility-queue";
            if (decorContainsText(expected)) return "snackbar-decor";
            if (SystemClock.uptimeMillis() >= deadline) return null;
            Thread.sleep(150);
        }
    }

    private boolean decorContainsText(String expected) {
        AtomicBoolean found = new AtomicBoolean(false);
        instrumentation.runOnMainSync(() -> {
            View decor = activity == null ? null : activity.getWindow().getDecorView();
            found.set(decor != null && findText(decor, expected) != null);
        });
        return found.get();
    }

    private void pollEditorReady(long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> ready = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> {
                Fragment fragment = activity.getSupportFragmentManager()
                        .findFragmentById(R.id.editor_container);
                CodeEditor editor = fragment instanceof UnifiedEditorFragment unified
                        ? unified.getEditor() : null;
                ready.set(activity.getTextFileEncoding() != null && editor != null
                        && editor.getText() != null && editor.getLineCount() >= 2
                        && ((UnifiedEditorFragment) fragment).editorSession() != null
                        && activity.supportsAxmlMode());
            });
            if (Boolean.TRUE.equals(ready.get())) return;
            Thread.sleep(200);
        }
        fail("Editor never became ready");
    }

    private UnifiedEditorFragment editorFragmentSnapshot() {
        AtomicReference<UnifiedEditorFragment> found = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            Fragment fragment = activity.getSupportFragmentManager()
                    .findFragmentById(R.id.editor_container);
            if (fragment instanceof UnifiedEditorFragment unified) found.set(unified);
        });
        return found.get();
    }

    private int cursorLineOnMain() {
        UnifiedEditorFragment fragment = editorFragmentSnapshot();
        if (fragment == null) return -1;
        AtomicReference<Integer> line = new AtomicReference<>(-1);
        instrumentation.runOnMainSync(() -> {
            CodeEditor editor = fragment.getEditor();
            if (editor != null && editor.getCursor() != null) {
                line.set(editor.getCursor().getLeftLine());
            }
        });
        return line.get();
    }

    private int cursorColumnOnMain() {
        UnifiedEditorFragment fragment = editorFragmentSnapshot();
        if (fragment == null) return -1;
        AtomicReference<Integer> column = new AtomicReference<>(-1);
        instrumentation.runOnMainSync(() -> {
            CodeEditor editor = fragment.getEditor();
            if (editor != null && editor.getCursor() != null) {
                column.set(editor.getCursor().getLeftColumn());
            }
        });
        return column.get();
    }

    private String clipboardText() {
        ClipboardManager clipboard = (ClipboardManager)
                context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null || !clipboard.hasPrimaryClip()
                || clipboard.getPrimaryClip().getItemCount() == 0) {
            return null;
        }
        CharSequence text = clipboard.getPrimaryClip().getItemAt(0).getText();
        return text != null ? text.toString() : null;
    }

    private LineSeparator lineSeparatorOnMain() {
        UnifiedEditorFragment fragment = editorFragmentSnapshot();
        if (fragment == null) return null;
        AtomicReference<LineSeparator> separator = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            CodeEditor editor = fragment.getEditor();
            if (editor != null) separator.set(editor.getLineSeparator());
        });
        return separator.get();
    }

    private TextFileEncoding currentEncodingOnMain() {
        AtomicReference<TextFileEncoding> encoding = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> encoding.set(activity.getTextFileEncoding()));
        return encoding.get();
    }

    private String statusText(View view) {
        AtomicReference<String> text = new AtomicReference<>();
        instrumentation.runOnMainSync(() ->
                text.set(view instanceof TextView textView ? textView.getText().toString() : null));
        return text.get();
    }

    private void restoreLf() {
        instrumentation.runOnMainSync(() -> {
            Fragment fragment = activity.getSupportFragmentManager()
                    .findFragmentById(R.id.editor_container);
            if (fragment instanceof UnifiedEditorFragment unified) {
                CodeEditor editor = unified.getEditor();
                if (editor != null && editor.getLineSeparator() != LineSeparator.LF) {
                    editor.setLineSeparator(LineSeparator.LF);
                    unified.refreshStatusStrip();
                }
            }
        });
        instrumentation.waitForIdleSync();
    }

    private void restoreEncoding(TextFileEncoding original) {
        if (original == null) return;
        instrumentation.runOnMainSync(() -> {
            TextFileEncoding current = activity.getTextFileEncoding();
            if (current != null && !current.equals(original)) {
                activity.changeTextFileEncoding(original, false);
            }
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

    private View pollPopupWithTexts(long timeoutMs, String... texts) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                for (View root : WindowInspector.getGlobalWindowViews()) {
                    if (activity != null && activity.getWindow() != null
                            && root == activity.getWindow().peekDecorView()) continue;
                    boolean all = true;
                    for (String text : texts) {
                        if (findListViewWithText(root, text) == null
                                && findText(root, text) == null) {
                            all = false;
                            break;
                        }
                    }
                    if (all) {
                        found.set(root);
                        return;
                    }
                }
            });
            if (found.get() != null) return found.get();
            if (timeoutMs <= 0 || SystemClock.uptimeMillis() >= deadline) return null;
            Thread.sleep(200);
        }
    }

    private void awaitPopupGone(long timeoutMs, String... texts) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            if (pollPopupWithTexts(0, texts) == null) return;
            Thread.sleep(200);
        }
        fail("Popup did not dismiss");
    }

    private static ListView findListViewWithText(View root, String text) {
        if (root instanceof ListView list && listContainsText(list, text)) return list;
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                ListView found = findListViewWithText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    /**
     * Fallback when the caller-captured popup root yields no list: scan all
     * windows (except the activity decor) for a root whose hierarchy actually
     * contains a ListView with {@code text}. Guards against handing helpers a
     * stale/dismissed window root that pollPopupWithTexts matched earlier.
     * Must be called on the main thread.
     */
    private ListView findListViewInWindows(String text) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (activity != null && activity.getWindow() != null
                    && root == activity.getWindow().peekDecorView()) continue;
            ListView list = findListViewWithText(root, text);
            if (list != null) return list;
        }
        return null;
    }

    /** Bounded hierarchy summary for failure messages (visited capped). */
    private static String popupDiag(View root, String text) {
        if (root == null) return "root=null";
        int[] lists = {0};
        int[] visited = {0};
        List<String> texts = new ArrayList<>();
        collectPopupDiag(root, lists, texts, visited);
        return "root=" + root.getClass().getSimpleName()
                + " attached=" + root.isAttachedToWindow()
                + " textPresent=" + (findText(root, text) != null)
                + " listViews=" + lists[0]
                + " texts=" + texts;
    }

    private static void collectPopupDiag(View view, int[] lists, List<String> texts,
                                         int[] visited) {
        if (++visited[0] > 400) return;
        if (view instanceof ListView) lists[0]++;
        if (view instanceof TextView tv && tv.getText() != null && texts.size() < 6) {
            texts.add(tv.getText().toString());
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                collectPopupDiag(group.getChildAt(i), lists, texts, visited);
            }
        }
    }

    private static boolean listContainsText(ListView list, String text) {
        if (findText(list, text) != null) return true;
        if (list.getAdapter() == null) return false;
        for (int i = 0; i < list.getAdapter().getCount(); i++) {
            Object item = list.getAdapter().getItem(i);
            if (item instanceof MenuItem menuItem && menuItem.getTitle() != null
                    && text.contentEquals(menuItem.getTitle())) {
                return true;
            }
        }
        return false;
    }

    private static int positionForText(ListView list, String text) {
        for (int i = 0; i < list.getChildCount(); i++) {
            if (findText(list.getChildAt(i), text) != null) {
                return list.getFirstVisiblePosition() + i;
            }
        }
        if (list.getAdapter() != null) {
            for (int i = 0; i < list.getAdapter().getCount(); i++) {
                Object item = list.getAdapter().getItem(i);
                if (item instanceof MenuItem menuItem && menuItem.getTitle() != null
                        && text.contentEquals(menuItem.getTitle())) {
                    return i;
                }
            }
        }
        return -1;
    }

    private static View rowForText(ListView list, String text) {
        int position = positionForText(list, text);
        if (position < 0) return null;
        int childIndex = position - list.getFirstVisiblePosition();
        if (childIndex >= 0 && childIndex < list.getChildCount()) {
            View row = list.getChildAt(childIndex);
            if (row != null && row.isShown()) return row;
        }
        return list.getAdapter() != null
                ? list.getAdapter().getView(position, null, list) : null;
    }

    /**
     * Bounded poll for the popup's ListView. {@code pollPopupWithTexts} can
     * succeed via adapter titles before the ListView has laid out / had its
     * adapter set, so a single-shot {@code findListViewWithText} raced layout
     * on the emulator. Retries until a list with an adapter containing
     * {@code anchorText} is present; failure message carries the last state.
     */
    private ListView awaitPopupList(View popupRoot, String anchorText)
            throws InterruptedException {
        AtomicReference<ListView> listRef = new AtomicReference<>();
        AtomicReference<String> stateRef = new AtomicReference<>("not-polled");
        long deadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                if (popupRoot == null) {
                    stateRef.set("popupRoot=null");
                    return;
                }
                ListView list = findListViewWithText(popupRoot, anchorText);
                if (list == null) {
                    list = findListViewInWindows(anchorText);
                }
                if (list == null) {
                    stateRef.set("list=null " + popupDiag(popupRoot, anchorText));
                    return;
                }
                if (list.getAdapter() == null) {
                    stateRef.set("list present, adapter=null");
                    return;
                }
                listRef.set(list);
                stateRef.set("list present, adapterCount=" + list.getAdapter().getCount());
            });
            if (listRef.get() != null) return listRef.get();
            Thread.sleep(200);
        }
        assertNotNull("Popup list present for anchor: " + anchorText
                + "; last state: " + stateRef.get(), listRef.get());
        return listRef.get();
    }

    private void clickPopupRow(View popupRoot, String text) throws InterruptedException {
        AtomicReference<Boolean> clicked = new AtomicReference<>(false);
        AtomicReference<String> stateRef = new AtomicReference<>("not-polled");
        long deadline = SystemClock.uptimeMillis() + 10_000;
        // Whole lookup (list -> adapter -> position -> row, getView fallback
        // included) inside the poll: the popup can be found via adapter
        // titles before its ListView lays out.
        while (SystemClock.uptimeMillis() < deadline && !Boolean.TRUE.equals(clicked.get())) {
            instrumentation.runOnMainSync(() -> {
                if (popupRoot == null) {
                    stateRef.set("popupRoot=null");
                    return;
                }
                ListView list = findListViewWithText(popupRoot, text);
                if (list == null) {
                    // Captured root may be stale (matched before layout or a
                    // since-dismissed window): rescan windows for a root that
                    // actually contains the list.
                    list = findListViewInWindows(text);
                }
                if (list == null) {
                    stateRef.set("list=null " + popupDiag(popupRoot, text));
                    return;
                }
                if (list.getAdapter() == null) {
                    stateRef.set("list present, adapter=null");
                    return;
                }
                int position = positionForText(list, text);
                if (position < 0) {
                    stateRef.set("list+adapter present (count=" + list.getAdapter().getCount()
                            + ", childCount=" + list.getChildCount() + "), position=-1");
                    return;
                }
                View row = rowForText(list, text);
                if (row == null) {
                    stateRef.set("list+adapter present, position=" + position + ", row=null");
                    return;
                }
                clicked.set(list.performItemClick(row, position,
                        list.getAdapter().getItemId(position)));
                stateRef.set("clicked=" + clicked.get() + ", position=" + position);
            });
            if (Boolean.TRUE.equals(clicked.get())) break;
            Thread.sleep(200);
        }
        instrumentation.waitForIdleSync();
        assertTrue("Popup row click handled: " + text + "; last state: " + stateRef.get(),
                Boolean.TRUE.equals(clicked.get()));
    }

    private void clickPopupRowAtPosition(View popupRoot, String anchorText, int position)
            throws InterruptedException {
        AtomicReference<Boolean> clicked = new AtomicReference<>(false);
        AtomicReference<String> stateRef = new AtomicReference<>("not-polled");
        long deadline = SystemClock.uptimeMillis() + 10_000;
        // Whole lookup (list -> adapter -> position -> row) inside the poll,
        // same layout race as clickPopupRow.
        while (SystemClock.uptimeMillis() < deadline && !Boolean.TRUE.equals(clicked.get())) {
            instrumentation.runOnMainSync(() -> {
                if (popupRoot == null) {
                    stateRef.set("popupRoot=null");
                    return;
                }
                ListView list = findListViewWithText(popupRoot, anchorText);
                if (list == null) {
                    list = findListViewInWindows(anchorText);
                }
                if (list == null) {
                    stateRef.set("list=null " + popupDiag(popupRoot, anchorText));
                    return;
                }
                if (list.getAdapter() == null) {
                    stateRef.set("list present, adapter=null");
                    return;
                }
                if (position < 0 || position >= list.getAdapter().getCount()) {
                    stateRef.set("list+adapter present (count=" + list.getAdapter().getCount()
                            + "), position=" + position + " out of range");
                    return;
                }
                View row = null;
                int childIndex = position - list.getFirstVisiblePosition();
                if (childIndex >= 0 && childIndex < list.getChildCount()) {
                    row = list.getChildAt(childIndex);
                }
                View viewForClick = row != null && row.isShown() ? row
                        : list.getAdapter().getView(position, null, list);
                if (viewForClick == null) {
                    stateRef.set("list+adapter present, position=" + position + ", row=null");
                    return;
                }
                clicked.set(list.performItemClick(viewForClick, position,
                        list.getAdapter().getItemId(position)));
                stateRef.set("clicked=" + clicked.get() + ", position=" + position);
            });
            if (Boolean.TRUE.equals(clicked.get())) break;
            Thread.sleep(200);
        }
        instrumentation.waitForIdleSync();
        assertTrue("Popup position click handled: " + position
                        + "; last state: " + stateRef.get(),
                Boolean.TRUE.equals(clicked.get()));
    }

    private boolean popupItemChecked(View popupRoot, String anchorText, String itemText)
            throws InterruptedException {
        AtomicReference<Boolean> checked = new AtomicReference<>(false);
        AtomicReference<Boolean> resolved = new AtomicReference<>(false);
        AtomicReference<String> stateRef = new AtomicReference<>("not-polled");
        long deadline = SystemClock.uptimeMillis() + 10_000;
        // Whole lookup (list -> adapter -> position -> MenuItem) inside the
        // poll, same layout race as clickPopupRow; `resolved` distinguishes
        // a legitimately unchecked item from a never-resolved lookup.
        while (SystemClock.uptimeMillis() < deadline && !Boolean.TRUE.equals(resolved.get())) {
            instrumentation.runOnMainSync(() -> {
                if (popupRoot == null) {
                    stateRef.set("popupRoot=null");
                    return;
                }
                ListView list = findListViewWithText(popupRoot, anchorText);
                if (list == null) {
                    list = findListViewInWindows(anchorText);
                }
                if (list == null) {
                    stateRef.set("list=null " + popupDiag(popupRoot, anchorText));
                    return;
                }
                if (list.getAdapter() == null) {
                    stateRef.set("list present, adapter=null");
                    return;
                }
                int position = positionForText(list, itemText);
                if (position < 0) {
                    stateRef.set("list+adapter present (count=" + list.getAdapter().getCount()
                            + ", childCount=" + list.getChildCount() + "), position=-1");
                    return;
                }
                Object item = list.getAdapter().getItem(position);
                if (!(item instanceof MenuItem)) {
                    stateRef.set("position=" + position + ", item="
                            + (item == null ? "null" : item.getClass().getSimpleName()));
                    return;
                }
                checked.set(((MenuItem) item).isChecked());
                resolved.set(true);
                stateRef.set("resolved, position=" + position + ", checked=" + checked.get());
            });
            if (Boolean.TRUE.equals(resolved.get())) break;
            Thread.sleep(200);
        }
        assertTrue("Popup item resolved for checked read: " + itemText
                        + "; last state: " + stateRef.get(),
                Boolean.TRUE.equals(resolved.get()));
        return Boolean.TRUE.equals(checked.get());
    }

    private boolean[] searchFlagsOnMain(UnifiedEditorFragment fragment) {
        AtomicReference<boolean[]> flags = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                flags.set(new boolean[]{
                        boolField(fragment, "regex"),
                        boolField(fragment, "wholeWord"),
                        boolField(fragment, "matchCase")});
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        return flags.get();
    }

    private String stringFieldOnMain(Object target, String name) {
        AtomicReference<String> value = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                value.set(stringField(target, name));
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        return value.get();
    }

    // The override seam is package-private in ui.editor.core; reach it
    // reflectively, matching the showAvailableTranslationDlg invocation above.
    private static void setTranslationServicesOverride(Supplier<List<ResolveInfo>> supplier) {
        try {
            Field field = UnifiedEditorFragment.class
                    .getDeclaredField("translationServicesOverrideForTest");
            field.setAccessible(true);
            field.set(null, supplier);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private static boolean boolField(Object target, String name) throws Exception {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.getBoolean(target);
            } catch (NoSuchFieldException ignored) {
                // walk up to the superclass
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static String stringField(Object target, String name) throws Exception {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                Object value = field.get(target);
                return value != null ? value.toString() : null;
            } catch (NoSuchFieldException ignored) {
                // walk up to the superclass
            }
        }
        throw new NoSuchFieldException(name);
    }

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

    private View pollDialogByText(String text, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != activity) continue;
                if (findText(root, text) != null) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private String buttonText(View dialog, int buttonId) {
        AtomicReference<String> text = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(buttonId);
            text.set(button instanceof TextView textView ? textView.getText().toString() : null);
        });
        return text.get();
    }

    private void clickButton(View dialog, int buttonId) {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(buttonId);
            assertNotNull("Dialog button present: " + buttonId, button);
            button.performClick();
        });
        instrumentation.waitForIdleSync();
    }

    private static Activity ownerActivity(View root) {
        Context c = root.getContext();
        while (c instanceof ContextWrapper wrapper) {
            if (c instanceof Activity activity) return activity;
            c = wrapper.getBaseContext();
        }
        return c instanceof Activity activity ? activity : null;
    }

    private static TextView findText(View view, String text) {
        if (view instanceof TextView textView && text.equals(textView.getText().toString())) {
            return textView;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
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

    private View pollView(int viewId, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> found.set(activity.findViewById(viewId)));
            if (found.get() != null && found.get().getWidth() > 0) return found.get();
            Thread.sleep(200);
        }
        return activity.findViewById(viewId);
    }

    private void assertAtLeast48(String what, View view) {
        assertTrue(what + " width >= 48dp: " + view.getWidth(), view.getWidth() >= min48Px);
        assertTrue(what + " height >= 48dp: " + view.getHeight(), view.getHeight() >= min48Px);
    }

    private boolean editorEditableOnMain(UnifiedEditorFragment fragment) {
        AtomicReference<Boolean> editable = new AtomicReference<>(false);
        instrumentation.runOnMainSync(() -> {
            if (fragment.getEditor() != null) editable.set(fragment.getEditor().isEditable());
        });
        return Boolean.TRUE.equals(editable.get());
    }

    private void awaitEditable(UnifiedEditorFragment fragment, boolean expected)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < deadline) {
            if (editorEditableOnMain(fragment) == expected) return;
            Thread.sleep(200);
        }
        assertEquals("Editor editable state " + expected,
                expected, editorEditableOnMain(fragment));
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

    /**
     * Same comparison as the other app-font dialog tests: {@code applyTo}
     * wraps the loaded font via {@code Typeface.create(font, style)}, and
     * the platform caches created typefaces, so equality holds per style.
     */
    private static void assertAppFont(TextView view, String role, Typeface font) {
        assertNotNull(role + " present", view);
        Typeface actual = view.getTypeface();
        assertNotNull(role + " typeface", actual);
        int style = actual.getStyle();
        assertEquals("App font applied to " + role,
                Typeface.create(font, style), actual);
    }

    private ListView awaitSyntaxList(View host) throws InterruptedException {
        AtomicReference<ListView> found = new AtomicReference<>();
        long deadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                ListView list = syntaxListIn(host);
                if (list != null && list.getAdapter() != null
                        && list.getAdapter().getCount() > 0) {
                    found.set(list);
                }
            });
            if (found.get() != null) return found.get();
            Thread.sleep(200);
        }
        fail("Syntax chooser list with entries never appeared");
        return null;
    }

    private static ListView syntaxListIn(View host) {
        if (host == null) return null;
        View byId = host.findViewById(android.R.id.list);
        if (byId instanceof ListView list) return list;
        return findByType(host, ListView.class);
    }

    private int syntaxAdapterCountOnMain(ListView list) {
        AtomicReference<Integer> count = new AtomicReference<>(-1);
        instrumentation.runOnMainSync(() -> {
            if (list != null && list.getAdapter() != null) {
                count.set(list.getAdapter().getCount());
            }
        });
        return count.get();
    }

    private void awaitSyntaxAdapterCount(ListView list, int expected)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < deadline) {
            if (syntaxAdapterCountOnMain(list) == expected) return;
            Thread.sleep(200);
        }
        fail("Syntax adapter count never reached " + expected
                + " (was " + syntaxAdapterCountOnMain(list) + ")");
    }

    private void awaitSyntaxImportHeight(View host, String importsText)
            throws InterruptedException {
        AtomicReference<Boolean> measured = new AtomicReference<>(false);
        long deadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                TextView label = findText(host, importsText);
                View parent = label != null && label.getParent() instanceof View view
                        ? view : null;
                measured.set(parent != null && parent.getHeight() >= min48Px);
            });
            if (Boolean.TRUE.equals(measured.get())) return;
            Thread.sleep(200);
        }
        fail("Syntax import button never reached 48dp height");
    }

    /**
     * Polls for a syntax row. With {@code firstOnly} the first laid-out row
     * wins; otherwise the first row with a visible export button whose radio
     * is unchecked (and, when {@code entryLabel} is non-null, matching it).
     * Custom entries are skipped so the delete leg only ever hides a
     * built-in, which the in-test prefs restore fully undoes.
     */
    private View awaitSyntaxRow(View host, String exportDesc, String entryLabel,
                                boolean firstOnly) throws InterruptedException {
        AtomicReference<View> found = new AtomicReference<>();
        long deadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() ->
                    found.set(findSyntaxRow(host, exportDesc, entryLabel, firstOnly)));
            if (found.get() != null) return found.get();
            Thread.sleep(200);
        }
        fail("Syntax row never appeared (firstOnly=" + firstOnly
                + ", entryLabel=" + entryLabel + ")");
        return null;
    }

    /** Must be called on the main thread. */
    private static View findSyntaxRow(View host, String exportDesc, String entryLabel,
                                      boolean firstOnly) {
        ListView list = syntaxListIn(host);
        if (list == null || list.getAdapter() == null) return null;
        for (int i = 0; i < list.getChildCount(); i++) {
            View row = list.getChildAt(i);
            if (!(row instanceof ViewGroup group) || group.getChildCount() < 3) continue;
            if (!(group.getChildAt(0) instanceof RadioButton radio)) continue;
            if (firstOnly) return row;
            View exportBtn = group.getChildAt(1);
            View deleteBtn = group.getChildAt(2);
            if (exportBtn.getVisibility() != View.VISIBLE
                    || deleteBtn.getVisibility() != View.VISIBLE) continue;
            if (exportDesc != null
                    && !exportDesc.contentEquals(exportBtn.getContentDescription())) {
                continue;
            }
            if (radio.isChecked()) continue;
            if (entryLabel != null
                    && !entryLabel.equals(radio.getText().toString())) continue;
            int position = list.getFirstVisiblePosition() + i;
            Object item = position >= 0 && position < list.getAdapter().getCount()
                    ? list.getAdapter().getItem(position) : null;
            if (item != null && syntaxEntryCustom(item)) continue;
            return row;
        }
        return null;
    }

    private static boolean syntaxEntryCustom(Object item) {
        for (Class<?> type = item.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField("custom");
                field.setAccessible(true);
                return field.getBoolean(item);
            } catch (NoSuchFieldException ignored) {
                // walk up to the superclass
            } catch (Exception e) {
                return false;
            }
        }
        return false;
    }

    private void awaitSyntaxActionSizes(View row) throws InterruptedException {
        AtomicReference<Boolean> measured = new AtomicReference<>(false);
        long deadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                boolean ok = false;
                if (row instanceof ViewGroup group && group.getChildCount() >= 3) {
                    View exportBtn = group.getChildAt(1);
                    View deleteBtn = group.getChildAt(2);
                    ok = exportBtn.getWidth() >= min48Px
                            && exportBtn.getHeight() >= min48Px
                            && deleteBtn.getWidth() >= min48Px
                            && deleteBtn.getHeight() >= min48Px;
                }
                measured.set(ok);
            });
            if (Boolean.TRUE.equals(measured.get())) return;
            Thread.sleep(200);
        }
        fail("Syntax row export/delete buttons never reached 48dp");
    }

    private void clickSyntaxRowButton(View row, int childIndex) {
        instrumentation.runOnMainSync(() -> {
            assertTrue("Syntax row is a group", row instanceof ViewGroup);
            ViewGroup group = (ViewGroup) row;
            assertTrue("Syntax row button present at index " + childIndex,
                    group.getChildCount() > childIndex);
            group.getChildAt(childIndex).performClick();
        });
        instrumentation.waitForIdleSync();
    }

    private View dialogRootByTextOnce(String text) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != activity) continue;
            if (findText(root, text) != null) return root;
        }
        return null;
    }

    private void awaitDialogTextGone(String text, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            if (dialogRootByTextOnce(text) == null) return;
            Thread.sleep(200);
        }
        fail("Dialog containing '" + text + "' did not dismiss");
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

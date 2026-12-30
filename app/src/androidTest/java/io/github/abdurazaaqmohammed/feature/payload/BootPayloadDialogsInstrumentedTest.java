package io.github.abdurazaaqmohammed.feature.payload;
import io.github.abdurazaaqmohammed.ui.payload.PayloadDialog;

import io.github.abdurazaaqmohammed.util.archive.payload.PayloadEntry;
import io.github.abdurazaaqmohammed.util.archive.payload.PayloadParser;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Dialog;
import android.app.Instrumentation;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inspector.WindowInspector;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.view.WindowCallbackWrapper;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.boot.BootInspectManager;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.misc.SettingsBackupHelper;
import io.github.abdurazaaqmohammed.util.text.FileSize;

/**
 * BootInspect repack prompt and PayloadDialog chrome over a MainActivity host.
 * The boot session is registered synthetically and dirtied on disk; cancelling
 * the prompt retakes the snapshot and leaves the original image untouched.
 * The payload dialog runs on synthetic PayloadInfo/entries: search field,
 * partition rows, row-action copy-hash, and manifest info are driven, but no
 * extraction or repack is ever invoked.
 */
@SdkSuppress(minSdkVersion = 29)
public class BootPayloadDialogsInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity host;
    private SharedPreferences prefs;
    private SharedPreferences packPrefs;
    private SharedPreferences internalPrefs;
    private Map<String, ?> defaultsBefore;
    private Map<String, ?> packsBefore;
    private Map<String, ?> internalBefore;
    private File fixtureDirectory;
    private File payloadFile;
    private File fontFile;
    private final List<File> ownedFiles = new ArrayList<>();

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        packPrefs = context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE);
        internalPrefs = context.getSharedPreferences(
                SettingsBackupHelper.INTERNAL_STATE_PREF, Context.MODE_PRIVATE);
        defaultsBefore = new HashMap<>(prefs.getAll());
        packsBefore = new HashMap<>(packPrefs.getAll());
        internalBefore = new HashMap<>(internalPrefs.getAll());
        assertTrue("First-run state suppressed", internalPrefs.edit()
                .putBoolean("first_run_handled", true)
                .putBoolean("auto_backup_init_seen", true).commit());

        // Not cacheDir: MainActivity.onDestroy wipes every cache child.
        fixtureDirectory = new File(context.getFilesDir(), "boot-payload-" + UUID.randomUUID());
        assertTrue("Fixture directory created", fixtureDirectory.mkdirs());
        payloadFile = new File(fixtureDirectory, "payload.bin");
        ownedFiles.add(payloadFile);
        Files.write(payloadFile.toPath(), new byte[2048]);
        fontFile = new File(fixtureDirectory, "bundled-app-font.ttf");
        ownedFiles.add(fontFile);
        try (InputStream input = context.getAssets().open("fonts/mono.ttf");
             FileOutputStream output = new FileOutputStream(fontFile)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
        }
        instrumentation.runOnMainSync(() -> {
            ThemePacks.deactivate(context);
            ThemeRegistry.reload(context);
        });
    }

    @After public void tearDown() throws Exception {
        Throwable failure = null;
        try {
            finishHost();
        } catch (Throwable cleanupFailure) {
            failure = appendFailure(failure, cleanupFailure);
        }
        if (defaultsBefore != null) {
            try {
                restorePreferences(prefs, defaultsBefore);
                restorePreferences(packPrefs, packsBefore);
                restorePreferences(internalPrefs, internalBefore);
            } catch (Throwable cleanupFailure) {
                failure = appendFailure(failure, cleanupFailure);
            }
            try {
                instrumentation.runOnMainSync(() -> {
                    ThemePacks.invalidateCachedSnapshot();
                    AppFont.invalidate();
                    ThemeRegistry.reload(context);
                });
            } catch (Throwable cleanupFailure) {
                failure = appendFailure(failure, cleanupFailure);
            }
        }
        try {
            deleteTree(fixtureDirectory);
            assertFalse("Fixture directory removed", fixtureDirectory.exists());
        } catch (Throwable cleanupFailure) {
            failure = appendFailure(failure, cleanupFailure);
        }
        if (failure instanceof InterruptedException) Thread.currentThread().interrupt();
        if (failure instanceof Exception exception) throw exception;
        if (failure instanceof Error error) throw error;
        if (failure != null) throw new AssertionError("Cleanup failed", failure);
    }

    @Test public void bootRepackPromptAcrossThemesAndFonts() throws Exception {
        String[] themes = {BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID};
        Map<String, Integer> defaultStyles = new HashMap<>();
        for (String theme : themes) {
            for (boolean customFont : new boolean[]{false, true}) {
                configureAppearance(theme, customFont);
                launch();
                runBootPrompt(theme, customFont, defaultStyles);
                finishHost();
            }
        }
    }

    @Test public void payloadDialogsAcrossThemesAndFonts() throws Exception {
        String[] themes = {BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID};
        Map<String, Integer> defaultStyles = new HashMap<>();
        for (String theme : themes) {
            for (boolean customFont : new boolean[]{false, true}) {
                configureAppearance(theme, customFont);
                launch();
                runPayloadDialogs(theme, customFont, defaultStyles);
                finishHost();
            }
        }
    }

    // ---------- boot prompt ----------

    private void runBootPrompt(String theme, boolean customFont,
                               Map<String, Integer> defaultStyles) throws Exception {
        File bootRoot = new File(fixtureDirectory, "boot-" + UUID.randomUUID());
        File inspectDir = new File(bootRoot, "inspect");
        File ramdiskDir = new File(inspectDir, "ramdisk");
        assertTrue("Ramdisk directory created", ramdiskDir.mkdirs());
        File original = new File(bootRoot, "boot.img");
        Files.writeString(original.toPath(), "original-image");
        File init = new File(ramdiskDir, "init");
        Files.writeString(init.toPath(), "v1");
        assertTrue("Init mtime set", init.setLastModified(1_700_000_000_000L));

        BootInspectManager.Session session =
                new BootInspectManager.Session(original, inspectDir, ramdiskDir);
        registerSession(inspectDir, ramdiskDir, session);
        try {
            assertFalse("Clean session is not dirty", session.isDirty());
            long timestamp = init.lastModified();
            Files.writeString(init.toPath(), "v2");
            assertTrue(init.setLastModified(timestamp));
            assertTrue("Init mtime changed", init.setLastModified(1_700_000_060_000L));
            assertTrue("Modified ramdisk is dirty", session.isDirty());

            instrumentation.runOnMainSync(() ->
                    BootInspectManager.checkAndRepackIfNeeded(host, ramdiskDir, true));
            View dialog = requireDialog("Save Changes to Boot Image?");
            awaitButtonHeight(dialog, android.R.id.button1);
            awaitButtonHeight(dialog, android.R.id.button2);
            instrumentation.runOnMainSync(() -> {
                assertEquals("Requested built-in theme applied", theme, ThemeRegistry.appliedBaseId(host));
                assertEquals("Requested light/dark configuration applied",
                        BuiltInThemes.LIGHT_ID.equals(theme) ? Configuration.UI_MODE_NIGHT_NO
                                : Configuration.UI_MODE_NIGHT_YES,
                        host.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK);
                if (BuiltInThemes.BLACK_ID.equals(theme)) {
                    assertEquals("Black theme retains a black dialog surface", Color.BLACK,
                            MaterialColors.getColor(dialog,
                                    com.google.android.material.R.attr.colorSurface, Color.WHITE));
                }
                TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
                TextView message = dialog.findViewById(android.R.id.message);
                TextView yes = dialog.findViewById(android.R.id.button1);
                TextView cancel = dialog.findViewById(android.R.id.button2);
                assertEquals("Exact prompt title", "Save Changes to Boot Image?",
                        title.getText().toString());
                assertEquals("Exact prompt message",
                        "Modifications were detected in the ramdisk. Do you want to repack and update 'boot.img'?",
                        message.getText().toString());
                assertEquals("Yes action text", host.getString(R.string.yes), yes.getText().toString());
                assertEquals("Cancel action text", host.getString(android.R.string.cancel),
                        cancel.getText().toString());
                assertHorizontalActions(yes, cancel);
                Typeface selectedFont = selectedFont(customFont);
                assertFont(title, theme + "/boot/title", customFont, selectedFont, defaultStyles);
                assertFont(message, theme + "/boot/message", customFont, selectedFont, defaultStyles);
                assertFont(yes, theme + "/boot/yes", customFont, selectedFont, defaultStyles);
                assertFont(cancel, theme + "/boot/cancel", customFont, selectedFont, defaultStyles);
            });
            clickButton(dialog, android.R.id.button2);
            assertFalse("Cancel retakes the snapshot, clearing dirty", session.isDirty());
            assertEquals("Original image untouched by cancel", "original-image",
                    Files.readString(original.toPath()));
        } finally {
            unregisterSessions(inspectDir, ramdiskDir);
        }
    }

    private void registerSession(File inspectDir, File ramdiskDir, BootInspectManager.Session session)
            throws Exception {
        Field field = BootInspectManager.class.getDeclaredField("activeSessions");
        field.setAccessible(true);
        @SuppressWarnings("unchecked") Map<String, BootInspectManager.Session> sessions =
                (Map<String, BootInspectManager.Session>) field.get(null);
        sessions.put(inspectDir.getAbsolutePath(), session);
        sessions.put(ramdiskDir.getAbsolutePath(), session);
    }

    private void unregisterSessions(File inspectDir, File ramdiskDir) throws Exception {
        Field field = BootInspectManager.class.getDeclaredField("activeSessions");
        field.setAccessible(true);
        @SuppressWarnings("unchecked") Map<String, BootInspectManager.Session> sessions =
                (Map<String, BootInspectManager.Session>) field.get(null);
        sessions.remove(inspectDir.getAbsolutePath());
        sessions.remove(ramdiskDir.getAbsolutePath());
    }

    // ---------- payload dialogs ----------

    private void runPayloadDialogs(String theme, boolean customFont,
                                   Map<String, Integer> defaultStyles) throws Exception {
        byte[] bootHash = new byte[32];
        byte[] systemHash = new byte[32];
        for (int i = 0; i < 32; i++) {
            bootHash[i] = (byte) i;
            systemHash[i] = (byte) (32 + i);
        }
        PayloadEntry boot = new PayloadEntry("boot_a", 4096, bootHash);
        PayloadEntry system = new PayloadEntry("system", 8192, systemHash);
        PayloadParser.PayloadInfo info = new PayloadParser.PayloadInfo(
                payloadFile, 2, 4096, 1234, 0, 0, List.of(boot, system));

        instrumentation.runOnMainSync(() -> {
            try {
                Method display = PayloadDialog.class.getDeclaredMethod("displayDialog",
                        MainActivity.class, File.class, PayloadParser.PayloadInfo.class, boolean.class);
                display.setAccessible(true);
                display.invoke(null, host, payloadFile, info, true);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        View dialog = requireDialog("payload.bin");
        assertPayloadMainDialog(dialog, boot, theme, customFont, defaultStyles);

        clickFirstRow(dialog);
        View actions = requireDialog("boot_a.img (" + boot.getDisplaySize() + ")");
        assertPartitionActions(actions, boot, theme, customFont, defaultStyles);
        clickButton(actions, android.R.id.button2);

        // Copy-hash next: clipboard reads are only reliable once no dialog
        // window holds focus, so dismiss the main dialog before verifying.
        clickFirstRow(dialog);
        View actionsAgain = requireDialog("boot_a.img (" + boot.getDisplaySize() + ")");
        clickItem(actionsAgain, 2);
        await("Action dialog did not dismiss after copy",
                () -> findDialog("boot_a.img (" + boot.getDisplaySize() + ")") == null);
        // The copy branch reports via toast; direct clipboard reads return
        // null on this emulator even with the activity focused, so the toast
        // text is the observable evidence that the copy ran.
        await("Copy toast did not appear", () -> {
            String copied = context.getString(R.string.flutter_copied);
            for (View windowRoot : WindowInspector.getGlobalWindowViews()) {
                for (TextView text : all(windowRoot, TextView.class)) {
                    if (copied.contentEquals(text.getText())) return true;
                }
            }
            return false;
        });
        clickButton(dialog, android.R.id.button2);

        // Info button auto-dismisses the main dialog, so relaunch it for this check.
        instrumentation.runOnMainSync(() -> {
            try {
                Method display = PayloadDialog.class.getDeclaredMethod("displayDialog",
                        MainActivity.class, File.class, PayloadParser.PayloadInfo.class, boolean.class);
                display.setAccessible(true);
                display.invoke(null, host, payloadFile, info, true);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        View relaunched = requireDialog("payload.bin");
        instrumentation.runOnMainSync(() -> {
            TextView infoButton = relaunched.findViewById(android.R.id.button3);
            assertNotNull("Info action present", infoButton);
            assertTrue("Info click handled", infoButton.performClick());
        });
        View infoDialog = requireDialog("Payload Manifest Info");
        assertPayloadInfo(infoDialog, info, theme, customFont, defaultStyles);
        clickButton(infoDialog, android.R.id.button1);
    }

    private void assertPayloadMainDialog(View dialog, PayloadEntry boot, String theme,
                                         boolean customFont, Map<String, Integer> defaultStyles) throws Exception {
        awaitButtonHeight(dialog, android.R.id.button1);
        instrumentation.runOnMainSync(() -> {
            assertEquals("Requested built-in theme applied", theme, ThemeRegistry.appliedBaseId(host));
            TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            assertEquals("Exact payload title", "payload.bin", title.getText().toString());
            TextView summary = findTextView(dialog, context.getString(
                    R.string.payload_partitions_count, 2,
                    FileSize.getHumanReadableFileSize(12288)));
            assertNotNull("Summary present", summary);
            TextInputLayout searchLayout = findLayoutByPlaceholder(dialog,
                    context.getString(R.string.payload_search_hint));
            assertNotNull("Search outlined field present", searchLayout);
            assertEquals("Search field outlined", TextInputLayout.BOX_BACKGROUND_OUTLINE,
                    searchLayout.getBoxBackgroundMode());

            RecyclerView list = first(dialog, RecyclerView.class);
            assertNotNull("Partition list present", list);
            assertEquals("Both partitions listed", 2, list.getAdapter().getItemCount());
            View row = list.getChildAt(0);
            assertNotNull("First partition row laid out", row);
            TextView rowTitle = row.findViewById(android.R.id.text1);
            TextView rowSub = row.findViewById(android.R.id.text2);
            assertEquals("First row is boot_a", "boot_a.img", rowTitle.getText().toString());
            assertEquals("Row subtitle", boot.getDisplaySize() + " • 0 ops",
                    rowSub.getText().toString());
            assertEquals("Row title bold", Typeface.BOLD, rowTitle.getTypeface().getStyle());
            assertTrue("Row is focusable", row.isFocusable());
            assertEquals("Row accessible description",
                    "boot_a.img, " + boot.getDisplaySize() + " • 0 ops",
                    String.valueOf(row.getContentDescription()));
            View icon = row.findViewById(android.R.id.icon);
            assertEquals("Row icon hidden from accessibility",
                    View.IMPORTANT_FOR_ACCESSIBILITY_NO, icon.getImportantForAccessibility());

            TextView extractAll = dialog.findViewById(android.R.id.button1);
            TextView cancel = dialog.findViewById(android.R.id.button2);
            TextView infoButton = dialog.findViewById(android.R.id.button3);
            assertEquals("Extract-all action", context.getString(R.string.payload_extract_all),
                    extractAll.getText().toString());
            assertEquals("Info action", "Info", infoButton.getText().toString());
            // Three actions may legitimately stack vertically in the responsive
            // helper when the labels do not fit one row at large font scales.
            assertEquals("Actions share the same button bar", extractAll.getParent(), cancel.getParent());
            assertTrue("Extract action is at least 48dp high", extractAll.getHeight() >= dp(48));
            assertTrue("Cancel action is at least 48dp high", cancel.getHeight() >= dp(48));
            Typeface selectedFont = selectedFont(customFont);
            assertFont(title, theme + "/payload/title", customFont, selectedFont, defaultStyles);
            assertFont(summary, theme + "/payload/summary", customFont, selectedFont, defaultStyles);
            assertFont((TextView) searchLayout.getEditText(), theme + "/payload/search",
                    customFont, selectedFont, defaultStyles);
            assertFont(rowTitle, theme + "/payload/row-title", customFont, selectedFont, defaultStyles);
            assertFont(rowSub, theme + "/payload/row-sub", customFont, selectedFont, defaultStyles);
            assertFont(extractAll, theme + "/payload/extract-all", customFont, selectedFont, defaultStyles);
            assertFont(infoButton, theme + "/payload/info", customFont, selectedFont, defaultStyles);
        });
    }

    private void assertPartitionActions(View dialog, PayloadEntry boot, String theme,
                                        boolean customFont, Map<String, Integer> defaultStyles) {
        instrumentation.runOnMainSync(() -> {
            TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            assertEquals("Exact actions title", "boot_a.img (" + boot.getDisplaySize() + ")",
                    title.getText().toString());
            ListView list = first(dialog, ListView.class);
            assertNotNull("Actions list present", list);
            assertEquals("Boot partition offers three actions", 3, list.getAdapter().getCount());
            assertEquals("Extract action", context.getString(R.string.payload_extract_partition),
                    String.valueOf(list.getAdapter().getItem(0)));
            assertEquals("Boot inspector action", context.getString(R.string.payload_open_boot_inspector),
                    String.valueOf(list.getAdapter().getItem(1)));
            assertEquals("Copy action", context.getString(R.string.payload_copy_hash),
                    String.valueOf(list.getAdapter().getItem(2)));
            assertFont(title, theme + "/payload-actions/title", customFont,
                    selectedFont(customFont), defaultStyles);
        });
    }

    private void assertPayloadInfo(View dialog, PayloadParser.PayloadInfo info, String theme,
                                   boolean customFont, Map<String, Integer> defaultStyles) {
        String expected = "• File: payload.bin\n"
                + "• Size: " + FileSize.getHumanReadableFileSize(payloadFile.length()) + "\n"
                + "• Total Uncompressed: " + FileSize.getHumanReadableFileSize(info.getTotalUncompressedSize()) + "\n"
                + "• OTA Version: 2 (Full A/B OTA)\n"
                + "• Block Size: 4096 bytes\n"
                + "• Partitions: 2\n"
                + "• Manifest Size: " + FileSize.getHumanReadableFileSize(info.manifestSize);
        instrumentation.runOnMainSync(() -> {
            TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            TextView message = dialog.findViewById(android.R.id.message);
            assertEquals("Exact info title", "Payload Manifest Info", title.getText().toString());
            assertEquals("Exact info message", expected, message.getText().toString());
            Typeface selectedFont = selectedFont(customFont);
            assertFont(title, theme + "/payload-info/title", customFont, selectedFont, defaultStyles);
            assertFont(message, theme + "/payload-info/message", customFont, selectedFont, defaultStyles);
        });
    }

    private void clickFirstRow(View dialog) throws Exception {
        await("First partition row did not lay out", () -> {
            View current = findDialog("payload.bin");
            if (current == null) return false;
            RecyclerView list = first(current, RecyclerView.class);
            if (list == null || list.getChildCount() == 0) return false;
            View row = list.getChildAt(0);
            return row != null && row.isLaidOut() && !row.isLayoutRequested() && row.isShown();
        });
        instrumentation.runOnMainSync(() -> {
            View current = findDialog("payload.bin");
            RecyclerView list = first(current, RecyclerView.class);
            assertNotNull("Partition list present", list);
            list.getChildAt(0).performClick();
        });
        instrumentation.waitForIdleSync();
    }

    private static String hexOf(byte[] bytes) {
        StringBuilder out = new StringBuilder();
        for (byte b : bytes) out.append(String.format("%02x", b & 0xff));
        return out.toString();
    }

    // ---------- shared assertions ----------

    private Typeface selectedFont(boolean customFont) {
        Typeface selectedFont = AppFont.typeface(host);
        if (customFont) {
            assertNotNull("Bundled app font loaded", selectedFont);
            assertFalse("Bundled app font differs from default", Typeface.DEFAULT.equals(selectedFont));
        } else {
            assertNull("Default app font has no custom override", selectedFont);
        }
        return selectedFont;
    }

    private void assertFont(TextView text, String role, boolean customFont,
                            Typeface selectedFont, Map<String, Integer> defaultStyles) {
        assertNotNull("Typeface present: " + role, text.getTypeface());
        if (customFont) {
            Integer originalStyle = defaultStyles.get(role);
            assertNotNull("Default-font emphasis captured: " + role, originalStyle);
            assertEquals("Bundled font preserves original emphasis: " + role,
                    originalStyle.intValue(), text.getTypeface().getStyle());
            assertEquals("Chrome uses bundled app font: " + role,
                    Typeface.create(selectedFont, originalStyle), text.getTypeface());
        } else {
            defaultStyles.put(role, text.getTypeface().getStyle());
        }
    }

    private void assertHorizontalActions(TextView first, TextView second) {
        assertTrue("Actions share a button bar", first.getParent() instanceof LinearLayout);
        assertEquals("Actions share the same button bar", first.getParent(), second.getParent());
        assertEquals("Dialog helper keeps actions horizontal", LinearLayout.HORIZONTAL,
                ((LinearLayout) first.getParent()).getOrientation());
        assertTrue("Action is at least 48dp high", first.getHeight() >= dp(48));
        assertTrue("Action is at least 48dp high", second.getHeight() >= dp(48));
    }

    private void awaitButtonHeight(View dialog, int id) throws Exception {
        await("Button did not reach 48dp: " + id, () -> {
            View button = dialog.findViewById(id);
            return button != null && button.isLaidOut() && button.getHeight() >= dp(48);
        });
    }

    // ---------- harness ----------

    private void configureAppearance(String theme, boolean customFont) throws InterruptedException {
        finishHost();
        SharedPreferences.Editor edit = prefs.edit()
                .putString(ThemeRegistry.PREF_KEY, theme)
                .remove(ThemeRegistry.ACCENT_PREF_KEY)
                .remove(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY)
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .putString("working_mode", "non_root");
        if (customFont) edit.putString(AppFont.PREF_KEY, fontFile.getAbsolutePath());
        else edit.remove(AppFont.PREF_KEY);
        assertTrue("Appearance preferences saved", edit.commit());
        instrumentation.runOnMainSync(() -> {
            AppFont.invalidate();
            ThemeRegistry.reload(context);
        });
    }

    private void launch() throws InterruptedException {
        host = (MainActivity) instrumentation.startActivitySync(new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        await("Main host did not become foreground", () -> host != null && !host.isDestroyed()
                && host.getWindow() != null && host.getWindow().getDecorView().isLaidOut());
    }

    private void finishHost() throws InterruptedException {
        MainActivity closing = host;
        if (closing == null) return;
        if (!closing.isDestroyed()) {
            instrumentation.runOnMainSync(() -> {
                dismissHostDialogs(closing);
                closing.finishAndRemoveTask();
            });
            await("Main host did not finish destroying", closing::isDestroyed);
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private void dismissHostDialogs(MainActivity closing) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != closing || root == closing.getWindow().peekDecorView()) continue;
            try {
                Field field = root.getClass().getDeclaredField("mWindow");
                field.setAccessible(true);
                if (!(field.get(root) instanceof Window window)) continue;
                Window.Callback callback = window.getCallback();
                while (callback instanceof WindowCallbackWrapper wrapper) callback = wrapper.getWrapped();
                if (callback instanceof Dialog dialog) dialog.dismiss();
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
        }
    }

    private static Activity ownerActivity(View root) {
        Context current = root.getContext();
        while (current instanceof ContextWrapper wrapper) {
            if (current instanceof Activity activity) return activity;
            current = wrapper.getBaseContext();
        }
        return current instanceof Activity activity ? activity : null;
    }

    private View requireDialog(String title) throws Exception {
        AtomicReference<View> found = new AtomicReference<>();
        await("Dialog did not appear: " + title, () -> {
            View root = findDialog(title);
            if (root == null || !root.isLaidOut() || root.isLayoutRequested()) return false;
            found.set(root);
            return true;
        });
        return found.get();
    }

    private View findDialog(String title) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || !root.isShown() || root == host.getWindow().peekDecorView()) continue;
            TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
            if (candidate != null && title.contentEquals(candidate.getText())) return root;
        }
        return null;
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Dialog button present", button);
            assertTrue("Dialog button handled", button.performClick());
        });
        await("Dialog did not dismiss", () -> !dialog.isAttachedToWindow() || !dialog.isShown());
    }

    private void clickItem(View dialog, int position) throws Exception {
        AtomicReference<ListView> found = new AtomicReference<>();
        await("Dialog list did not appear", () -> {
            for (ListView list : all(dialog, ListView.class)) {
                if (list.isShown() && list.getAdapter() != null && list.getAdapter().getCount() > position) {
                    found.set(list);
                    return true;
                }
            }
            return false;
        });
        instrumentation.runOnMainSync(() -> found.get().setSelection(position));
        instrumentation.waitForIdleSync();
        await("Dialog item did not lay out", () -> {
            ListView list = found.get();
            View row = list.getChildAt(position - list.getFirstVisiblePosition());
            return row != null && row.isLaidOut() && !row.isLayoutRequested();
        });
        instrumentation.runOnMainSync(() -> {
            ListView list = found.get();
            View row = list.getChildAt(position - list.getFirstVisiblePosition());
            assertTrue("Dialog item click handled",
                    list.performItemClick(row, position, list.getAdapter().getItemId(position)));
        });
        instrumentation.waitForIdleSync();
    }

    private TextInputLayout findLayoutByPlaceholder(View root, String placeholder) {
        for (TextInputLayout layout : all(root, TextInputLayout.class)) {
            if (placeholder.contentEquals(layout.getPlaceholderText())) return layout;
        }
        return null;
    }

    private TextView findTextView(View root, String text) {
        for (TextView candidate : all(root, TextView.class)) {
            if (text.contentEquals(candidate.getText())) return candidate;
        }
        return null;
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private void await(String description, BooleanSupplier condition) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicBoolean ready = new AtomicBoolean();
            instrumentation.runOnMainSync(() -> ready.set(condition.getAsBoolean()));
            if (ready.get()) return;
            Thread.sleep(50);
        }
        throw new AssertionError(description);
    }

    private static <T extends View> T first(View root, Class<T> type) {
        List<T> all = all(root, type);
        return all.isEmpty() ? null : all.get(0);
    }

    private static <T extends View> List<T> all(View root, Class<T> type) {
        List<T> out = new ArrayList<>();
        collect(root, type, out);
        return out;
    }

    private static <T extends View> void collect(View view, Class<T> type, List<T> out) {
        if (type.isInstance(view)) out.add(type.cast(view));
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), type, out);
        }
    }

    private static void deleteTree(File root) throws Exception {
        if (root == null || !root.exists()) return;
        try (Stream<java.nio.file.Path> stream = Files.walk(root.toPath())) {
            stream.sorted((a, b) -> b.compareTo(a)).forEach(path -> path.toFile().delete());
        }
    }

    private static Throwable appendFailure(Throwable previous, Throwable next) {
        if (previous == null) return next;
        previous.addSuppressed(next);
        return previous;
    }

    private static void restorePreferences(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            String key = entry.getKey();
            if (value instanceof String text) edit.putString(key, text);
            else if (value instanceof Boolean flag) edit.putBoolean(key, flag);
            else if (value instanceof Integer number) edit.putInt(key, number);
            else if (value instanceof Long number) edit.putLong(key, number);
            else if (value instanceof Float number) edit.putFloat(key, number);
            else if (value instanceof Set<?> set) {
                Set<String> strings = new HashSet<>();
                for (Object item : set) strings.add((String) item);
                edit.putStringSet(key, strings);
            }
        }
        assertTrue("Original preferences restored", edit.commit());
    }
}

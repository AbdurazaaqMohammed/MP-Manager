package io.github.abdurazaaqmohammed.feature.apk.flutter;
import io.github.abdurazaaqmohammed.ui.apk.flutter.FlutterToolsDialog;

import io.github.abdurazaaqmohammed.domain.apk.tools.FlutterVersionInfo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Dialog;
import android.app.Instrumentation;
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
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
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
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.misc.SettingsBackupHelper;
import io.github.abdurazaaqmohammed.util.text.FileSize;

/**
 * FlutterTools dialogs over a MainActivity host with synthetic FlutterVersionInfo and
 * Dart string items: APK and library action dialogs, snapshot-info dialog,
 * and the strings list (search filtering, row copy toast). SSL bypass,
 * asset/string extraction to disk, and export are never invoked.
 */
@SdkSuppress(minSdkVersion = 29)
public class FlutterToolsDialogsInstrumentedTest {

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
    private File apkFile;
    private File libFile;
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
        fixtureDirectory = new File(context.getFilesDir(), "flutter-dialogs-" + UUID.randomUUID());
        assertTrue("Fixture directory created", fixtureDirectory.mkdirs());
        apkFile = new File(fixtureDirectory, "flutter.apk");
        ownedFiles.add(apkFile);
        Files.write(apkFile.toPath(), new byte[2048]);
        libFile = new File(fixtureDirectory, "libflutter.so");
        ownedFiles.add(libFile);
        Files.write(libFile.toPath(), new byte[1024]);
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

    @Test public void apkLibraryStringsAndInfoAcrossThemesAndFonts() throws Exception {
        String[] themes = {BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID};
        Map<String, Integer> defaultStyles = new HashMap<>();
        for (String theme : themes) {
            for (boolean customFont : new boolean[]{false, true}) {
                configureAppearance(theme, customFont);
                launch();
                FlutterVersionInfo info = syntheticInfo();

                invokeStatic("displayApkDialog", new Class<?>[]{android.app.Activity.class, File.class, String.class, FlutterVersionInfo.class},
                        host, apkFile, "flutter.apk", info);
                View apkDialog = requireDialog(context.getString(R.string.flutter_tools_title));
                assertApkDialog(apkDialog, info, theme, customFont, defaultStyles);
                clickItem(apkDialog, 3);
                View infoDialog = requireDialog(context.getString(R.string.flutter_snapshot_info));
                assertSnapshotInfo(infoDialog, info, theme, customFont, defaultStyles);
                clickButton(infoDialog, android.R.id.button1);

                invokeStatic("displayLibraryDialog", new Class<?>[]{android.app.Activity.class, File.class, String.class, FlutterVersionInfo.class},
                        host, libFile, "libflutter.so", info);
                View libDialog = requireDialog(context.getString(R.string.flutter_tools_title));
                assertLibraryDialog(libDialog, info, theme, customFont, defaultStyles);
                clickButton(libDialog, android.R.id.button2);

                invokeStringsList();
                View stringsDialog = requireDialog(context.getString(R.string.flutter_extract_strings));
                assertStringsDialog(stringsDialog, theme, customFont, defaultStyles);
                finishHost();
            }
        }
    }

    // ---------- contracts ----------

    private void assertApkDialog(View dialog, FlutterVersionInfo info, String theme, boolean customFont,
                                 Map<String, Integer> defaultStyles) {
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
            assertEquals("Exact tools title", context.getString(R.string.flutter_tools_title),
                    title.getText().toString());
            String header = "flutter.apk (" + FileSize.getHumanReadableFileSize(apkFile.length()) + ")";
            TextView headerView = findTextView(dialog, header);
            assertNotNull("APK header present", headerView);
            assertEquals("Header is bold", Typeface.BOLD, headerView.getTypeface().getStyle());
            String expectedDetails = "Architectures: arm64-v8a, armeabi-v7a\n"
                    + context.getString(R.string.flutter_engine_version, truncate(info.engineCommit(), 16)) + "\n"
                    + context.getString(R.string.flutter_dart_version, truncate(info.dartSnapshotHash(), 16)) + "\n"
                    + "Flutter assets: 3 files";
            TextView details = findTextView(dialog, expectedDetails);
            assertNotNull("APK details present", details);
            assertEquals("Details use the variant color",
                    MaterialColors.getColor(details,
                            com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY),
                    details.getCurrentTextColor());

            ListView list = first(dialog, ListView.class);
            assertNotNull("Action list present", list);
            assertEquals("Four APK actions", 4, list.getAdapter().getCount());
            assertEquals("SSL action", context.getString(R.string.flutter_ssl_unpin),
                    String.valueOf(list.getAdapter().getItem(0)));
            assertEquals("Strings action", context.getString(R.string.flutter_extract_strings),
                    String.valueOf(list.getAdapter().getItem(1)));
            assertEquals("Assets action", context.getString(R.string.flutter_extract_assets),
                    String.valueOf(list.getAdapter().getItem(2)));
            assertEquals("Snapshot action", context.getString(R.string.flutter_snapshot_info),
                    String.valueOf(list.getAdapter().getItem(3)));

            TextView cancel = dialog.findViewById(android.R.id.button2);
            Typeface selectedFont = selectedFont(customFont);
            assertFont(title, theme + "/apk/title", customFont, selectedFont, defaultStyles);
            assertFont(headerView, theme + "/apk/header", customFont, selectedFont, defaultStyles);
            assertFont(details, theme + "/apk/details", customFont, selectedFont, defaultStyles);
            assertFont(cancel, theme + "/apk/cancel", customFont, selectedFont, defaultStyles);
        });
    }

    private void assertLibraryDialog(View dialog, FlutterVersionInfo info, String theme, boolean customFont,
                                     Map<String, Integer> defaultStyles) {
        instrumentation.runOnMainSync(() -> {
            TextView details = findTextView(dialog,
                    context.getString(R.string.flutter_engine_version, info.engineCommit()));
            assertNotNull("Library engine details present", details);
            ListView list = first(dialog, ListView.class);
            assertNotNull("Library action list present", list);
            assertEquals("Engine library offers three actions", 3, list.getAdapter().getCount());
            assertEquals("SSL action first for the engine library",
                    context.getString(R.string.flutter_ssl_unpin),
                    String.valueOf(list.getAdapter().getItem(0)));
            TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            assertFont(title, theme + "/lib/title", customFont, selectedFont(customFont), defaultStyles);
            assertFont(details, theme + "/lib/details", customFont, selectedFont(customFont), defaultStyles);
        });
    }

    private void assertSnapshotInfo(View dialog, FlutterVersionInfo info, String theme, boolean customFont,
                                    Map<String, Integer> defaultStyles) {
        String expected = "• Engine Commit: \n  " + info.engineCommit() + "\n\n"
                + "• Dart Snapshot Hash: \n  " + info.dartSnapshotHash() + "\n\n"
                + "• Snapshot Features: \n  " + info.dartFeatures() + "\n\n"
                + "• Target ABIs: \n  arm64-v8a, armeabi-v7a\n\n"
                + "• Assets: \n  3 files (Manifest: yes)";
        instrumentation.runOnMainSync(() -> {
            TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            TextView message = dialog.findViewById(android.R.id.message);
            assertEquals("Exact snapshot title", context.getString(R.string.flutter_snapshot_info),
                    title.getText().toString());
            assertEquals("Exact snapshot message", expected, message.getText().toString());
            Typeface selectedFont = selectedFont(customFont);
            assertFont(title, theme + "/info/title", customFont, selectedFont, defaultStyles);
            assertFont(message, theme + "/info/message", customFont, selectedFont, defaultStyles);
        });
    }

    private void assertStringsDialog(View dialog, String theme, boolean customFont,
                                     Map<String, Integer> defaultStyles) throws Exception {
        TextView search = findLayoutByPlaceholder(dialog,
                context.getString(R.string.flutter_search_hint)).getEditText();
        RecyclerView list = first(dialog, RecyclerView.class);
        assertNotNull("Strings list present", list);
        await("String rows did not lay out", () -> {
            View row = list.getChildAt(0);
            return row != null && row.isLaidOut() && !row.isLayoutRequested() && row.isShown();
        });
        instrumentation.runOnMainSync(() -> {
            TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            assertEquals("Exact strings title", context.getString(R.string.flutter_extract_strings),
                    title.getText().toString());
            TextView count = findTextView(dialog, context.getString(R.string.flutter_strings_count, 3));
            assertNotNull("String count present", count);
            View row = list.getChildAt(0);
            TextView t1 = (TextView) ((ViewGroup) row).getChildAt(0);
            TextView t2 = (TextView) ((ViewGroup) row).getChildAt(1);
            assertEquals("First string row", "hello_dart_world", t1.getText().toString());
            assertEquals("First row category", "text", t2.getText().toString());
            assertTrue("String row is focusable", row.isFocusable());
            assertEquals("Row accessible description", "hello_dart_world, text",
                    String.valueOf(row.getContentDescription()));
            Typeface selectedFont = selectedFont(customFont);
            assertFont(title, theme + "/strings/title", customFont, selectedFont, defaultStyles);
            assertFont(search, theme + "/strings/search", customFont, selectedFont, defaultStyles);
            assertFont(count, theme + "/strings/count", customFont, selectedFont, defaultStyles);
            assertFont(t1, theme + "/strings/row-title", customFont, selectedFont, defaultStyles);
            assertFont(t2, theme + "/strings/row-sub", customFont, selectedFont, defaultStyles);
        });

        instrumentation.runOnMainSync(() -> search.setText("hello"));
        await("Filtered count did not update", () -> list.getAdapter() != null
                && list.getAdapter().getItemCount() == 2
                && findTextView(dialog, context.getString(R.string.flutter_strings_count, 2)) != null);
        instrumentation.runOnMainSync(() -> search.setText("nomatch"));
        await("Empty filter did not clear the list", () -> list.getAdapter() != null
                && list.getAdapter().getItemCount() == 0);
        instrumentation.runOnMainSync(() -> search.setText(""));
        await("Clearing the filter did not restore rows", () -> list.getAdapter() != null
                && list.getAdapter().getItemCount() == 3);

        await("Restored first row did not lay out", () -> {
            View row = list.getChildAt(0);
            return row != null && row.isLaidOut() && !row.isLayoutRequested();
        });
        instrumentation.runOnMainSync(() -> list.getChildAt(0).performClick());
        await("Copy toast did not appear", () -> findTextInAnyWindow(
                context.getString(R.string.flutter_copied)));
        clickButton(dialog, android.R.id.button1);
    }

    private boolean findTextInAnyWindow(String text) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            for (TextView candidate : all(root, TextView.class)) {
                if (text.contentEquals(candidate.getText())) return true;
            }
        }
        return false;
    }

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

    // ---------- harness ----------

    private static FlutterVersionInfo syntheticInfo() {
        return new FlutterVersionInfo("abcdef0123456789ABCDEF", "fedcba9876543210XYZ", "features-x",
                List.of("arm64-v8a", "armeabi-v7a"), 3, true);
    }

    private static String truncate(String s, int max) {
        if (s == null) return "Unknown";
        return s.length() > max ? s.substring(0, max) + "…" : s;
    }

    private void invokeStatic(String name, Class<?>[] parameterTypes, Object... arguments) throws Exception {
        instrumentation.runOnMainSync(() -> {
            try {
                Method method = FlutterToolsDialog.class.getDeclaredMethod(name, parameterTypes);
                method.setAccessible(true);
                method.invoke(null, arguments);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        instrumentation.waitForIdleSync();
    }

    private void invokeStringsList() throws Exception {
        List<io.github.abdurazaaqmohammed.domain.apk.tools.DartStringEntry> items = List.of(
                new io.github.abdurazaaqmohammed.domain.apk.tools.DartStringEntry("hello_dart_world", "text"),
                new io.github.abdurazaaqmohammed.domain.apk.tools.DartStringEntry("another_string_here", "url"),
                new io.github.abdurazaaqmohammed.domain.apk.tools.DartStringEntry("hello_second_match", "text"));
        invokeStatic("displayStringsList",
                new Class<?>[]{android.app.Activity.class, File.class, List.class}, host, apkFile, items);
    }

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

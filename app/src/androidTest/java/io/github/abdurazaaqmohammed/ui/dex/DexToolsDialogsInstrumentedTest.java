package io.github.abdurazaaqmohammed.ui.dex;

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
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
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
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.stream.Stream;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.misc.SettingsBackupHelper;
import io.github.abdurazaaqmohammed.re.dex.DexTools;
import io.github.abdurazaaqmohammed.re.impl.DexDialogApiImpl;

/**
 * DexTools dialog chrome: dex options single-choice dialog into the
 * string-replace form (outlined fields, MaterialCheckBox), string-decrypt and
 * anti-confuse forms, and the multi-dex picker panel. Drives the real dialogs
 * over a MainActivity host with a fake dex file name; every form is cancelled
 * and no replace/decrypt/scan/merge/open action is ever invoked.
 */
@SdkSuppress(minSdkVersion = 29)
public class DexToolsDialogsInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity host;
    private DexTools tools;
    private SharedPreferences prefs;
    private SharedPreferences packPrefs;
    private SharedPreferences internalPrefs;
    private Map<String, ?> defaultsBefore;
    private Map<String, ?> packsBefore;
    private Map<String, ?> internalBefore;
    private File fixtureDirectory;
    private File dexFile;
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
        fixtureDirectory = new File(context.getFilesDir(), "dex-tools-dialogs-" + UUID.randomUUID());
        assertTrue("Private fixture directory created", fixtureDirectory.mkdir());
        dexFile = new File(fixtureDirectory, "classes.dex");
        ownedFiles.add(dexFile);
        try (FileOutputStream output = new FileOutputStream(dexFile)) {
            output.write(new byte[64]);
        }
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

    @Test public void optionsReplaceDecryptAndAntiConfuseAcrossThemesAndFonts() throws Exception {
        String[] themes = {BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID};
        Map<String, Integer> defaultStyles = new HashMap<>();
        for (String theme : themes) {
            for (boolean customFont : new boolean[]{false, true}) {
                configureAppearance(theme, customFont);
                launch();
                tools = new DexTools(host, new DialogUtil(host), true, null, new DexDialogApiImpl(host, true));

                instrumentation.runOnMainSync(() -> tools.showDexOptionsDialog(
                        dexFile, null, "classes.dex", "classes.dex"));
                View options = requireDialog("classes.dex");
                assertOptionsDialog(options, theme, customFont, defaultStyles);
                clickItem(options, 6);

                View replaceForm = requireDialog("classes.dex");
                assertReplaceForm(replaceForm, theme, customFont, defaultStyles);
                clickButton(replaceForm, android.R.id.button2);

                invokePrivate("showDexStringDecryptDialog", dexFile, null);
                View decryptForm = requireDialog(context.getString(R.string.dex_decrypt_strings));
                assertDecryptForm(decryptForm, theme, customFont, defaultStyles);
                clickButton(decryptForm, android.R.id.button2);

                invokePrivate("showDexAntiConfuseDialog", dexFile, null);
                View antiForm = requireDialog("Anti Confuse");
                assertAntiConfuseForm(antiForm, theme, customFont, defaultStyles);
                clickButton(antiForm, android.R.id.button2);

                finishHost();
            }
        }
    }

    @Test public void multiDexPickerTogglesSelectionAndDismisses() throws Exception {
        configureAppearance(BuiltInThemes.LIGHT_ID, false);
        launch();
        tools = new DexTools(host, new DialogUtil(host), true, null, new DexDialogApiImpl(host, true));
        boolean[] selected = {true, false, true};
        AtomicInteger dismissals = new AtomicInteger();
        AtomicReference<boolean[]> confirmed = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                Method method = DexTools.class.getDeclaredMethod("showMultiDexPickerDialog",
                        List.class, boolean[].class, Runnable.class, Consumer.class);
                method.setAccessible(true);
                method.invoke(tools,
                        List.of("classes.dex", "classes2.dex", "classes3.dex"),
                        selected,
                        (Runnable) dismissals::incrementAndGet,
                        (Consumer<boolean[]>) value -> confirmed.set(Arrays.copyOf(value, value.length)));
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        View picker = requireDialog(context.getString(R.string.fo_multidex));
        instrumentation.runOnMainSync(() -> {
            TextView title = picker.findViewById(androidx.appcompat.R.id.alertTitle);
            assertEquals("Exact picker title", context.getString(R.string.fo_multidex),
                    title.getText().toString());
            assertNotNull("Picker title font present", title.getTypeface());
            List<MaterialButton> buttons = all(picker, MaterialButton.class);
            assertTrue("Select-all header action present", buttons.stream()
                    .anyMatch(b -> context.getString(android.R.string.selectAll).contentEquals(b.getText())));
            TextView ok = picker.findViewById(android.R.id.button1);
            assertEquals("OK action text", host.getString(android.R.string.ok), ok.getText().toString());
            assertNotNull("OK action font present", ok.getTypeface());
        });
        clickItem(picker, 1);
        assertTrue("Row click toggles the second dex on", selected[1]);
        clickButton(picker, android.R.id.button1);
        assertNotNull("Confirmation delivered", confirmed.get());
        assertTrue("Confirmed selection includes the toggled row",
                Arrays.equals(new boolean[]{true, true, true}, confirmed.get()));
        assertEquals("Dismiss listener ran once", 1, dismissals.get());
    }

    // ---------- contracts ----------

    private void assertOptionsDialog(View dialog, String theme, boolean customFont,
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
            assertEquals("Exact options title", "classes.dex", title.getText().toString());
            Typeface selectedFont = selectedFont(customFont);
            assertFont(title, theme + "/options/title", customFont, selectedFont, defaultStyles);
            ListView list = first(dialog, ListView.class);
            assertNotNull("Options list present", list);
            assertEquals("Exact option count", 11, list.getAdapter().getCount());
            assertEquals("First option", context.getString(R.string.dex_editor_plus),
                    String.valueOf(list.getAdapter().getItem(0)));
            assertEquals("Replace-strings option", context.getString(R.string.dex_replace_strings),
                    String.valueOf(list.getAdapter().getItem(6)));
            assertEquals("Anti-confuse option", "Anti Confuse (remove array-payload junk)",
                    String.valueOf(list.getAdapter().getItem(8)));
            assertEquals("Last option", context.getString(R.string.dex_browser),
                    String.valueOf(list.getAdapter().getItem(10)));
        });
    }

    private void assertReplaceForm(View dialog, String theme, boolean customFont,
                                   Map<String, Integer> defaultStyles) {
        instrumentation.runOnMainSync(() -> {
            TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            assertEquals("Form title is the dex name", "classes.dex", title.getText().toString());
            TextInputLayout findLayout = findLayoutByHint(dialog, context.getString(R.string.find));
            TextInputLayout replaceLayout = findLayoutByHint(dialog, context.getString(R.string.replace_with));
            assertNotNull("Find outlined field present", findLayout);
            assertNotNull("Replace outlined field present", replaceLayout);
            assertEquals("Find field outlined", TextInputLayout.BOX_BACKGROUND_OUTLINE,
                    findLayout.getBoxBackgroundMode());
            MaterialCheckBox matchCase = findCheckBoxByText(dialog, context.getString(R.string.match_case));
            assertNotNull("Match-case checkbox present", matchCase);
            assertTrue("Match case starts checked", matchCase.isChecked());
            assertTrue("Match-case checkbox meets the 48dp target height",
                    matchCase.getMinimumHeight() >= dp(48));
            TextView replace = dialog.findViewById(android.R.id.button1);
            TextView cancel = dialog.findViewById(android.R.id.button2);
            assertEquals("Replace action text", context.getString(R.string.replace),
                    replace.getText().toString());
            assertHorizontalActions(replace, cancel);
            Typeface selectedFont = selectedFont(customFont);
            assertFont(title, theme + "/replace/title", customFont, selectedFont, defaultStyles);
            assertFont((TextView) findLayout.getEditText(), theme + "/replace/find",
                    customFont, selectedFont, defaultStyles);
            assertFont(matchCase, theme + "/replace/match-case", customFont, selectedFont, defaultStyles);
            assertFont(replace, theme + "/replace/action", customFont, selectedFont, defaultStyles);
            assertFont(cancel, theme + "/replace/cancel", customFont, selectedFont, defaultStyles);
        });
    }

    private void assertDecryptForm(View dialog, String theme, boolean customFont,
                                   Map<String, Integer> defaultStyles) {
        instrumentation.runOnMainSync(() -> {
            TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            assertEquals("Decrypt title", context.getString(R.string.dex_decrypt_strings),
                    title.getText().toString());
            TextView desc = findTextView(dialog,
                    "Scans and decrypts static encrypted strings (Base64, XOR, Caesar, or custom decryptor) and replaces them with plaintext const-strings.");
            assertNotNull("Decrypt description present", desc);
            TextInputLayout methodLayout = findLayoutByPlaceholder(dialog,
                    "Custom method or signature (optional)");
            assertNotNull("Method outlined field present", methodLayout);
            TextView decrypt = dialog.findViewById(android.R.id.button1);
            assertEquals("Decrypt action text", "Decrypt", decrypt.getText().toString());
            Typeface selectedFont = selectedFont(customFont);
            assertFont(title, theme + "/decrypt/title", customFont, selectedFont, defaultStyles);
            assertFont(desc, theme + "/decrypt/desc", customFont, selectedFont, defaultStyles);
            assertFont((TextView) methodLayout.getEditText(), theme + "/decrypt/method",
                    customFont, selectedFont, defaultStyles);
            assertFont(decrypt, theme + "/decrypt/action", customFont, selectedFont, defaultStyles);
        });
    }

    private void assertAntiConfuseForm(View dialog, String theme, boolean customFont,
                                       Map<String, Integer> defaultStyles) {
        instrumentation.runOnMainSync(() -> {
            TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            assertEquals("Anti Confuse title", "Anti Confuse", title.getText().toString());
            TextView desc = findTextView(dialog,
                    "Removes the unreachable array-data payload junk that Protect/confuse (APKEditor) appends to every method (odd element width 3-19, nothing references it). No mappings needed. It does NOT reverse renamed classes/methods or encrypted strings — de-renaming needs the original mapping file, and other string fog needs its algorithm and key.");
            assertNotNull("Anti Confuse description present", desc);
            TextView scan = dialog.findViewById(android.R.id.button1);
            assertEquals("Scan action text", "Scan", scan.getText().toString());
            TextView cancel = dialog.findViewById(android.R.id.button2);
            assertHorizontalActions(scan, cancel);
            Typeface selectedFont = selectedFont(customFont);
            assertFont(title, theme + "/anti/title", customFont, selectedFont, defaultStyles);
            assertFont(desc, theme + "/anti/desc", customFont, selectedFont, defaultStyles);
            assertFont(scan, theme + "/anti/action", customFont, selectedFont, defaultStyles);
        });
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

    private void assertHorizontalActions(TextView first, TextView second) {
        assertTrue("Actions share a button bar", first.getParent() instanceof LinearLayout);
        assertEquals("Actions share the same button bar", first.getParent(), second.getParent());
        assertEquals("Dialog helper keeps actions horizontal", LinearLayout.HORIZONTAL,
                ((LinearLayout) first.getParent()).getOrientation());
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
        tools = null;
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

    private void invokePrivate(String name, File dexFile, File zipFile) throws Exception {
        instrumentation.runOnMainSync(() -> {
            try {
                Method method = DexTools.class.getDeclaredMethod(name, File.class, File.class);
                method.setAccessible(true);
                method.invoke(tools, dexFile, zipFile);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        instrumentation.waitForIdleSync();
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

    private TextInputLayout findLayoutByHint(View root, String hint) {
        for (TextInputLayout layout : all(root, TextInputLayout.class)) {
            if (hint.contentEquals(layout.getHint())) return layout;
        }
        return null;
    }

    private TextInputLayout findLayoutByPlaceholder(View root, String placeholder) {
        for (TextInputLayout layout : all(root, TextInputLayout.class)) {
            if (placeholder.contentEquals(layout.getPlaceholderText())) return layout;
        }
        return null;
    }

    private MaterialCheckBox findCheckBoxByText(View root, String text) {
        for (MaterialCheckBox box : all(root, MaterialCheckBox.class)) {
            if (text.contentEquals(box.getText())) return box;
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

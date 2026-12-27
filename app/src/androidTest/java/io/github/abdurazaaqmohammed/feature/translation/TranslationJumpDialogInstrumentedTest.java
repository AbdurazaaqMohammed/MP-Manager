package io.github.abdurazaaqmohammed.feature.translation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.TranslationModeActivity;

/**
 * TranslationMode jump dialog (Wave E, guarded modder tree, one dialog only):
 * shared construction through {@code BaseDialog}/{@code MpFields} with a
 * bounded scroll body and explicit app-font chrome, keep-open validation for
 * empty/out-of-range/non-numeric input, and the preserved jump contract
 * (scroll to the requested string and open its edit dialog). The remaining
 * TranslationMode dialogs and draft-in-dialog recreation retention remain
 * open: a dialog draft resets on recreation, while the underlying strings
 * and scroll position restore through the retained {@code TranslationViewState}.
 */
@SdkSuppress(minSdkVersion = 29)
public class TranslationJumpDialogInstrumentedTest {

    private static final String[] VALUES = {
            "Apple", "Banana", "Cherry", "Delta", "Eagle", "Forest", "Garden",
            "Harbor", "Island", "Jungle", "Kitten", "Lemon", "Mango", "Nectar",
            "Ocean", "Penguin", "Quilt", "River", "Sunset", "Tiger", "Umber",
            "Violet", "Walnut", "Xenon", "Yellow", "Zebra", "Anchor", "Breeze",
            "Cinder", "Dune"
    };

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private SharedPreferences hintPrefs;
    private boolean hintHad;
    private boolean hintBefore;
    private SharedPreferences translationPrefs;
    private boolean filterHad;
    private boolean filterBefore;
    private boolean lastFilterHad;
    private String lastFilterBefore;
    private TranslationModeActivity host;
    private File fixtureDir;
    private File fixtureFile;
    private File fontFile;
    private String fixtureJson;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        fixtureDir = new File(context.getFilesDir(), "translation-jump-fixture");
        fixtureFile = new File(fixtureDir, "strings.json");
        fontFile = new File(context.getFilesDir(), "translation-jump-font.ttf");
        fixtureJson = buildFixtureJson();
        if (fontFile.exists()) fontFile.delete();
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath());
        }
        // BaseActivity may redirect to the All-files-access settings page
        // without this grant, detaching any dialog shown from it.
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
        // Suppress the post-load long-press hint dialog so it cannot mask the
        // jump/edit dialogs; restore the previous value in tearDown.
        hintPrefs = context.getSharedPreferences(
                EditorLongPressHints.PREFS_NAME, Context.MODE_PRIVATE);
        String hintKey = EditorLongPressHints.prefKey("translation_mode");
        hintHad = hintPrefs.contains(hintKey);
        hintBefore = hintPrefs.getBoolean(hintKey, false);
        instrumentation.runOnMainSync(() -> assertTrue(hintPrefs.edit()
                .putBoolean(hintKey, true).commit()));
        // Ensure the noise filter defaults on; restore both keys afterwards.
        translationPrefs = context.getSharedPreferences("translation_prefs", Context.MODE_PRIVATE);
        filterHad = translationPrefs.contains("translation_filter_non_translatable");
        filterBefore = translationPrefs.getBoolean("translation_filter_non_translatable", true);
        lastFilterHad = translationPrefs.contains("translation_last_filter");
        lastFilterBefore = translationPrefs.getString("translation_last_filter", null);
        instrumentation.runOnMainSync(() -> assertTrue(translationPrefs.edit()
                .remove("translation_filter_non_translatable")
                .remove("translation_last_filter").commit()));
        resetFixture();
    }

    @After public void tearDown() throws Exception {
        closeHost();
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (hintPrefs != null) {
            String hintKey = EditorLongPressHints.prefKey("translation_mode");
            SharedPreferences.Editor edit = hintPrefs.edit();
            if (hintHad) edit.putBoolean(hintKey, hintBefore);
            else edit.remove(hintKey);
            edit.commit();
        }
        if (translationPrefs != null) {
            SharedPreferences.Editor edit = translationPrefs.edit();
            if (filterHad) edit.putBoolean("translation_filter_non_translatable", filterBefore);
            else edit.remove("translation_filter_non_translatable");
            if (lastFilterHad) edit.putString("translation_last_filter", lastFilterBefore);
            else edit.remove("translation_last_filter");
            edit.commit();
        }
        deleteTree(fixtureDir);
        if (fontFile != null) fontFile.delete();
    }

    @Test public void jumpDialogChromeAndValidationAcrossThemes() throws Exception {
        byte[] fixtureBefore = Files.readAllBytes(fixtureFile.toPath());
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            openHost(theme);
            int n = pollLoaded();
            assertTrue("Loaded count positive", n > 0);
            View dialog = showJumpDialog();
            String hint = host.getString(R.string.translation_jump_hint, n);
            instrumentation.runOnMainSync(() -> {
                assertEquals("Requested theme applied", theme,
                        ThemeRegistry.appliedBaseId(host));
                assertFalse("Nested scroll descendant present",
                        all(dialog, NestedScrollView.class).isEmpty());
                TextInputLayout box = fieldByHint(dialog, hint);
                assertEquals("Jump field outlined", TextInputLayout.BOX_BACKGROUND_OUTLINE,
                        box.getBoxBackgroundMode());
                assertAppFont(box.getEditText(), "jump input");
                assertEquals("Jump input number class", InputType.TYPE_CLASS_NUMBER,
                        box.getEditText().getInputType() & InputType.TYPE_MASK_CLASS);
                TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
                assertNotNull("Jump title", title);
                assertAppFont(title, "jump title");
                assertAppFont((TextView) dialog.findViewById(android.R.id.button1),
                        "jump positive button");
                assertAppFont((TextView) dialog.findViewById(android.R.id.button2),
                        "jump negative button");
            });
            assertButton48(dialog, android.R.id.button1);
            assertButton48(dialog, android.R.id.button2);

            clickButton(dialog, android.R.id.button1);
            assertDialogShown(dialog, "Empty jump input keeps dialog open");

            setJumpText(dialog, hint, "999999");
            clickButton(dialog, android.R.id.button1);
            assertDialogShown(dialog, "Out-of-range jump keeps dialog open");

            setJumpText(dialog, hint, "abc");
            clickButton(dialog, android.R.id.button1);
            assertDialogShown(dialog, "Non-numeric jump keeps dialog open");

            clickButton(dialog, android.R.id.button2);
            awaitDetached(dialog);
            assertTrue("Fixture JSON bytes unchanged for " + theme,
                    Arrays.equals(fixtureBefore, Files.readAllBytes(fixtureFile.toPath())));
            closeHost();
        }
        assertTrue("Fixture JSON bytes unchanged after all themes",
                Arrays.equals(fixtureBefore, Files.readAllBytes(fixtureFile.toPath())));
    }

    @Test public void jumpScrollsOpensEditAndRecreationRestores() throws Exception {
        openHost(BuiltInThemes.DARK_ID);
        int n = pollLoaded();
        assertTrue("Need at least 10 strings to jump, got " + n, n >= 10);
        String hint = host.getString(R.string.translation_jump_hint, n);

        View jump = showJumpDialog();
        setJumpText(jump, hint, "25");
        clickButton(jump, android.R.id.button1);
        awaitDetached(jump);
        View edit = pollSecondaryDialog(15_000);
        assertNotNull("Edit dialog opened after jump", edit);
        clickButton(edit, android.R.id.button2);
        awaitDetached(edit);
        int settledFirst = pollSpreadContains(24, 15_000);
        assertTrue("Jump scrolled the list (firstVisible moved off 0)", settledFirst > 0);

        // Draft recreation: open jump again, type without confirming, recreate.
        View jump2 = showJumpDialog();
        setJumpText(jump2, hint, "7");
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                TranslationModeActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(() -> host.recreate());
            android.app.Activity restored =
                    instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            assertNotNull("Host recreated", restored);
            assertTrue("Restored host type",
                    restored instanceof TranslationModeActivity);
            host = (TranslationModeActivity) restored;
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        instrumentation.waitForIdleSync();
        int nAfter = pollLoaded();
        assertEquals("Loaded count restored after recreation", n, nAfter);
        pollFirstVisible(settledFirst, 15_000);
        assertTrue("Previous jump dialog detached after recreation",
                pollDetached(jump2, 5_000));

        View jump3 = showJumpDialog();
        instrumentation.runOnMainSync(() -> assertEquals(
                "Jump draft resets on recreation", "",
                fieldByHint(jump3, hint).getEditText().getText().toString()));
        clickButton(jump3, android.R.id.button2);
        awaitDetached(jump3);
        closeHost();
    }

    private void openHost(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        host = (TranslationModeActivity) instrumentation.startActivitySync(new Intent(context,
                TranslationModeActivity.class)
                .putExtra(TranslationModeActivity.EXTRA_JSON_FILE,
                        fixtureFile.getAbsolutePath())
                .putExtra(TranslationModeActivity.EXTRA_JSON_TITLE, "Fixture")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    private void closeHost() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private int pollLoaded() throws Exception {
        Pattern pattern = Pattern.compile("^0/(\\d+)$");
        long deadline = SystemClock.uptimeMillis() + 30_000;
        int[] found = {-1};
        String[] last = {null};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                found[0] = -1;
                CharSequence subtitle = null;
                if (host != null && host.getSupportActionBar() != null) {
                    subtitle = host.getSupportActionBar().getSubtitle();
                }
                last[0] = subtitle == null ? null : subtitle.toString().trim();
                if (last[0] != null) {
                    Matcher matcher = pattern.matcher(last[0]);
                    if (matcher.matches()) found[0] = Integer.parseInt(matcher.group(1));
                }
            });
            if (found[0] > 0) return found[0];
            Thread.sleep(200);
        }
        fail("Timed out waiting for loaded subtitle 0/N; last=" + last[0]);
        return -1;
    }

    private View showJumpDialog() throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = host.findViewById(R.id.btn_jump);
            assertNotNull("Jump button present", button);
            assertTrue("Jump button click handled", button.performClick());
        });
        instrumentation.waitForIdleSync();
        View dialog = pollByTitle(host.getString(R.string.translation_jump), 30_000);
        assertNotNull("Jump dialog shown", dialog);
        return dialog;
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate != null && candidate.getText() != null
                        && title.contentEquals(candidate.getText())) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private View pollSecondaryDialog(long timeoutMs) throws InterruptedException {
        String jumpTitle = host.getString(R.string.translation_jump);
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate == null || candidate.getText() == null
                        || jumpTitle.contentEquals(candidate.getText())) continue;
                if (root.findViewById(android.R.id.button1) == null) continue;
                return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private int pollSpreadContains(int target, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        int[] first = {-1};
        int[] last = {-1};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                first[0] = -1;
                last[0] = -1;
                RecyclerView list = host.findViewById(R.id.translation_list);
                if (list != null
                        && list.getLayoutManager() instanceof LinearLayoutManager manager) {
                    first[0] = manager.findFirstVisibleItemPosition();
                    last[0] = manager.findLastVisibleItemPosition();
                }
            });
            if (first[0] > 0 && first[0] <= target && last[0] >= target) return first[0];
            Thread.sleep(100);
        }
        fail("Timed out waiting for visible spread to contain " + target
                + "; first=" + first[0] + ", last=" + last[0]);
        return -1;
    }

    private void pollFirstVisible(int expected, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        int[] actual = {-1};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                actual[0] = -1;
                RecyclerView list = host.findViewById(R.id.translation_list);
                if (list != null
                        && list.getLayoutManager() instanceof LinearLayoutManager manager) {
                    actual[0] = manager.findFirstVisibleItemPosition();
                }
            });
            if (actual[0] == expected) return;
            Thread.sleep(100);
        }
        assertEquals("First visible position", expected, actual[0]);
    }

    private void setJumpText(View dialog, String hint, String text) throws Exception {
        instrumentation.runOnMainSync(() -> fieldByHint(dialog, hint).getEditText().setText(text));
        instrumentation.waitForIdleSync();
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            assertTrue("Button click handled: " + id, button.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private void assertDialogShown(View dialog, String role) throws Exception {
        instrumentation.runOnMainSync(() -> assertTrue(role,
                dialog.isShown() && dialog.isAttachedToWindow()));
    }

    private void assertButton48(View dialog, int id) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] tall = {false};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                View button = dialog.findViewById(id);
                tall[0] = button != null && button.getHeight() >= dp(48);
            });
            if (tall[0]) return;
            Thread.sleep(100);
        }
        assertTrue("Action keeps a 48dp target: " + id, tall[0]);
    }

    private void awaitDetached(View root) throws Exception {
        if (!pollDetached(root, 10_000)) {
            assertFalse("Dialog dismissed", root.isAttachedToWindow());
        }
    }

    private boolean pollDetached(View root, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        boolean[] attached = {true};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return true;
            Thread.sleep(50);
        }
        instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
        return !attached[0];
    }

    private TextInputLayout fieldByHint(View root, String hint) {
        for (TextInputLayout field : all(root, TextInputLayout.class)) {
            if (field.getHint() != null && hint.contentEquals(field.getHint())) return field;
        }
        throw new AssertionError("Field missing: " + hint);
    }

    private void assertAppFont(TextView view, String role) {
        Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Custom app font loaded for " + role, font);
        Typeface actual = view.getTypeface();
        int style = actual == null ? Typeface.NORMAL : actual.getStyle();
        assertEquals("App font applied to " + role,
                Typeface.create(font, style), actual);
    }

    private void resetFixture() throws Exception {
        if (!fixtureDir.isDirectory()) Files.createDirectories(fixtureDir.toPath());
        Files.write(fixtureFile.toPath(), fixtureJson.getBytes(StandardCharsets.UTF_8));
    }

    private static String buildFixtureJson() {
        StringBuilder json = new StringBuilder("{");
        for (int i = 0; i < VALUES.length; i++) {
            if (i > 0) json.append(',');
            json.append("\"k");
            if (i + 1 < 10) json.append('0');
            json.append(i + 1).append("\":\"").append(VALUES[i]).append('"');
        }
        return json.append('}').toString();
    }

    private int dp(int value) {
        return Math.round(value * host.getResources().getDisplayMetrics().density);
    }

    private static android.app.Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof android.app.Activity activity) return activity;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof android.app.Activity activity ? activity : null;
    }

    private static <T extends View> List<T> all(View root, Class<T> type) {
        List<T> result = new ArrayList<>();
        if (type.isInstance(root)) result.add(type.cast(root));
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                result.addAll(all(group.getChildAt(i), type));
            }
        }
        return result;
    }

    private static void deleteTree(File directory) {
        if (directory == null || !directory.exists()) return;
        File[] children = directory.listFiles();
        if (children != null) {
            for (File child : children) deleteTree(child);
        }
        directory.delete();
    }

    private String shellRead(String command) throws Exception {
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation()
                .executeShellCommand(command);
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            int read;
            StringBuilder out = new StringBuilder();
            while ((read = input.read(buffer)) != -1) out.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
            return out.toString().trim();
        }
    }

    private static void restore(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Boolean flag) edit.putBoolean(entry.getKey(), flag);
            else if (value instanceof Integer number) edit.putInt(entry.getKey(), number);
            else if (value instanceof Long number) edit.putLong(entry.getKey(), number);
            else if (value instanceof Float number) edit.putFloat(entry.getKey(), number);
            else if (value instanceof String text) edit.putString(entry.getKey(), text);
            else if (value instanceof java.util.Set<?> set) {
                java.util.Set<String> strings = new java.util.HashSet<>();
                for (Object item : set) strings.add(String.valueOf(item));
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        assertTrue("Preferences restored", edit.commit());
    }
}

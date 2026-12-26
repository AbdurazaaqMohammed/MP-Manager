package io.github.abdurazaaqmohammed.feature.translation;

import static org.junit.Assert.assertEquals;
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
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.BufferedWriter;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.TranslationModeActivity;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.AutoTranslateClient;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.SavedDictionaryHelper;

/**
 * TranslationMode auto-translate dialogs (Wave E, guarded modder tree, two
 * related dialogs): the confirm dialog and the non-cancelable progress
 * dialog, now built through {@code BaseDialog} via
 * {@code DialogUtil.showHorizontal} with explicit app-font chrome
 * ({@code applyChrome}, plus {@code AppFont} on the progress text created
 * with the dialog context), preserving the target/scope computation, the
 * Start / Service options / Cancel listeners, the progress-view padding
 * and text, and the cancel flag from the raw
 * {@code MaterialAlertDialogBuilder} constructions.
 * <p>
 * The dictionary-provider execution is exercised end-to-end on device
 * (no network) against a large generated dictionary fixture: the
 * Service options chain is entered from the confirm dialog and cancelled,
 * then a fresh confirm's Start runs the dictionary auto-translate to
 * completion while the progress dialog is captured. API-provider network
 * execution, cancel-mid-run, the remaining editor chrome (including the
 * exit confirm), draft retention, large-font behavior and real TalkBack
 * acceptance remain open.
 */
@SdkSuppress(minSdkVersion = 29)
public class TranslationAutoTranslateDialogInstrumentedTest {

    private static final String[] VALUES = {
            "Apple", "Banana", "Cherry", "Delta", "Eagle", "Forest", "Garden",
            "Harbor", "Island", "Jungle", "Kite", "Lemon", "Mango", "Night",
            "Ocean", "Panda", "Queen", "River", "Solar", "Tiger", "Umber",
            "Violet", "Window", "Yellow", "Zebra", "Anchor", "Beacon", "Cedar",
            "Desert", "Ember"
    };

    private static final String FIXTURE_JSON =
            "{\"w01\":\"Apple\",\"w02\":\"Banana\",\"w03\":\"Cherry\","
                    + "\"w04\":\"Delta\",\"w05\":\"Eagle\",\"w06\":\"Forest\","
                    + "\"w07\":\"Garden\",\"w08\":\"Harbor\",\"w09\":\"Island\","
                    + "\"w10\":\"Jungle\",\"w11\":\"Kite\",\"w12\":\"Lemon\","
                    + "\"w13\":\"Mango\",\"w14\":\"Night\",\"w15\":\"Ocean\","
                    + "\"w16\":\"Panda\",\"w17\":\"Queen\",\"w18\":\"River\","
                    + "\"w19\":\"Solar\",\"w20\":\"Tiger\",\"w21\":\"Umber\","
                    + "\"w22\":\"Violet\",\"w23\":\"Window\",\"w24\":\"Yellow\","
                    + "\"w25\":\"Zebra\",\"w26\":\"Anchor\",\"w27\":\"Beacon\","
                    + "\"w28\":\"Cedar\",\"w29\":\"Desert\",\"w30\":\"Ember\"}";

    private static final int FILLER_ENTRIES = 120_000;

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private SharedPreferences hintPrefs;
    private boolean hintHad;
    private boolean hintBefore;
    private SharedPreferences translationPrefs;
    private Map<String, ?> translationPrefsBefore;
    private SharedPreferences bottomBarPrefs;
    private Map<String, ?> bottomBarPrefsBefore;
    private TranslationModeActivity host;
    private File fixtureDir;
    private File fixtureFile;
    private File appFixtureDir;
    private File bigDictFile;
    private File fontFile;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        fixtureDir = new File(context.getFilesDir(), "translation-auto-fixture");
        fixtureFile = new File(fixtureDir, "strings.json");
        appFixtureDir = new File(context.getFilesDir(), "translation-auto-app");
        bigDictFile = new File(new File(appFixtureDir, "dictionaries"), "big.json");
        fontFile = new File(context.getFilesDir(), "translation-auto-font.ttf");
        if (fontFile.exists()) fontFile.delete();
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath());
        }
        // BaseActivity may redirect to the All-files-access settings page
        // without this grant, detaching any dialog shown from it.
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        // Snapshot (prefsBefore above) is taken first; the app_path_dir
        // override pointing at the generated dictionary app fixture
        // ({@code <app_path_dir>/dictionaries/big.json}) is restored
        // whole-file with the other default prefs in tearDown.
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath())
                .putString("app_path_dir", appFixtureDir.getAbsolutePath()).commit()));
        AppFont.invalidate();
        // Suppress the post-load long-press hint dialog so it cannot mask the
        // auto-translate dialogs; restore the previous value in tearDown.
        hintPrefs = context.getSharedPreferences(
                EditorLongPressHints.PREFS_NAME, Context.MODE_PRIVATE);
        String hintKey = EditorLongPressHints.prefKey("translation_mode");
        hintHad = hintPrefs.contains(hintKey);
        hintBefore = hintPrefs.getBoolean(hintKey, false);
        instrumentation.runOnMainSync(() -> assertTrue(hintPrefs.edit()
                .putBoolean(hintKey, true).commit()));
        // Snapshot both whole preference files (the default prefs above and
        // translation_prefs here, whose whole-file restore also covers the
        // at_* service keys), then ensure the noise filter defaults on and
        // the bottom-bar long-press actions are at their defaults so the
        // translate button keeps its default action; both files are
        // restored whole-file in tearDown.
        translationPrefs = context.getSharedPreferences("translation_prefs", Context.MODE_PRIVATE);
        translationPrefsBefore = new HashMap<>(translationPrefs.getAll());
        bottomBarPrefs = context.getSharedPreferences(
                "translation_bottom_bar_lp", Context.MODE_PRIVATE);
        bottomBarPrefsBefore = new HashMap<>(bottomBarPrefs.getAll());
        instrumentation.runOnMainSync(() -> assertTrue(translationPrefs.edit()
                .remove("translation_filter_non_translatable")
                .remove("translation_last_filter").commit()));
        instrumentation.runOnMainSync(() -> assertTrue(bottomBarPrefs.edit()
                .clear().commit()));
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
        if (translationPrefs != null && translationPrefsBefore != null) {
            Map<String, ?> snapshot = translationPrefsBefore;
            instrumentation.runOnMainSync(() -> restore(translationPrefs, snapshot));
        }
        if (bottomBarPrefs != null && bottomBarPrefsBefore != null) {
            Map<String, ?> snapshot = bottomBarPrefsBefore;
            instrumentation.runOnMainSync(() -> restore(bottomBarPrefs, snapshot));
        }
        deleteTree(fixtureDir);
        deleteTree(appFixtureDir);
        if (fontFile != null) fontFile.delete();
    }

    @Test public void autoConfirmChromeAcrossThemes() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            setAutoTranslateServicePrefs();
            openHost(theme);
            int n = pollLoaded();
            assertEquals("Loaded count", 30, n);

            View dialog = openAutoConfirm();
            instrumentation.runOnMainSync(() -> {
                assertEquals("Requested theme applied", theme,
                        ThemeRegistry.appliedBaseId(host));

                TextView message = dialog.findViewById(android.R.id.message);
                assertNotNull("Auto-confirm message", message);
                assertEquals("Auto-confirm dictionary message",
                        host.getString(R.string.translation_auto_confirm_dictionary, 30,
                                host.getString(R.string.translation_scope_all),
                                host.getString(R.string.translation_dict_all)),
                        message.getText().toString());
                assertAppFont(message, "auto-confirm message");

                TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
                assertNotNull("Auto-confirm title", title);
                assertEquals("Auto-confirm title text",
                        host.getString(R.string.translation_auto_confirm_title),
                        title.getText().toString());
                assertAppFont(title, "auto-confirm title");

                TextView start = dialog.findViewById(android.R.id.button1);
                assertNotNull("Start positive present", start);
                assertEquals("Start button text",
                        host.getString(R.string.translation_start),
                        start.getText().toString());
                assertAppFont(start, "auto-confirm start button");

                TextView service = dialog.findViewById(android.R.id.button3);
                assertNotNull("Service options neutral present", service);
                assertEquals("Service options button text",
                        host.getString(R.string.translation_service_options),
                        service.getText().toString());
                assertAppFont(service, "auto-confirm service options button");

                TextView cancel = dialog.findViewById(android.R.id.button2);
                assertNotNull("Cancel negative present", cancel);
                assertEquals("Cancel button text",
                        host.getString(android.R.string.cancel),
                        cancel.getText().toString());
                assertAppFont(cancel, "auto-confirm cancel button");
            });
            assertButton48(dialog, android.R.id.button1);
            assertButton48(dialog, android.R.id.button3);
            assertButton48(dialog, android.R.id.button2);

            clickButton(dialog, android.R.id.button2);
            awaitDetached(dialog);
            pollSubtitleExact("0/30", 10_000);

            closeHost();
        }
    }

    @Test public void serviceOptionsChainAndDictionaryRunCompletes() throws Exception {
        byte[] fixtureBefore = Files.readAllBytes(fixtureFile.toPath());
        byte[] bigBefore = Files.readAllBytes(bigDictFile.toPath());
        setAutoTranslateServicePrefs();
        openHost(BuiltInThemes.DARK_ID);
        int n = pollLoaded();
        assertEquals("Loaded count", 30, n);
        assertEquals("Subtitle before run", "0/30", captureSubtitleOnMain());

        // Service-options chain sanity: Service options dismisses the
        // confirm, the service dialog opens, and its Cancel dismisses it
        // without saving or running anything (subtitle stays 0/30).
        View confirm = openAutoConfirm();
        clickButton(confirm, android.R.id.button3);
        awaitDetached(confirm);
        View service = pollByTitle(
                host.getString(R.string.translation_service_options), 15_000);
        assertNotNull("Service options dialog shown", service);
        clickButton(service, android.R.id.button2);
        awaitDetached(service);
        assertEquals("No run started from the cancelled service chain",
                "0/30", captureSubtitleOnMain());

        // Dictionary run: reopen the confirm and start; capture the
        // non-cancelable progress dialog while the large dictionary is
        // parsed/applied, then wait for completion.
        View confirmAgain = openAutoConfirm();
        clickButton(confirmAgain, android.R.id.button1);
        View progress = pollCaptureProgressDialog(20_000);
        pollSubtitleExact("30/30", 30_000);
        assertNotNull("Progress dialog observed during dictionary run", progress);
        instrumentation.runOnMainSync(() -> {
            TextView title = progress.findViewById(androidx.appcompat.R.id.alertTitle);
            assertNotNull("Progress title", title);
            assertEquals("Progress title text",
                    host.getString(R.string.translation_auto_running_title),
                    title.getText().toString());
            assertAppFont(title, "auto progress title");

            // The rendered progress string is "%1$d / %2$d" (spaced), so
            // match digits, optional spaces, slash, optional spaces, 30.
            TextView progressText = progressTextView(progress);
            assertNotNull("Progress text matching translation_auto_progress",
                    progressText);
            assertAppFont(progressText, "auto progress text");

            TextView cancel = progress.findViewById(android.R.id.button2);
            assertNotNull("Progress cancel present", cancel);
            assertEquals("Progress cancel text",
                    host.getString(android.R.string.cancel),
                    cancel.getText().toString());
            assertAppFont(cancel, "auto progress cancel button");
        });
        assertButton48(progress, android.R.id.button2);

        // The retained dictionary translations survive recreation.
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
        pollSubtitleExact("30/30", 30_000);

        closeHost();
        assertTrue("Fixture JSON bytes unchanged (edits stay in memory)",
                Arrays.equals(fixtureBefore, Files.readAllBytes(fixtureFile.toPath())));
        assertTrue("Big dictionary bytes unchanged (read-only)",
                Arrays.equals(bigBefore, Files.readAllBytes(bigDictFile.toPath())));
    }

    private void setAutoTranslateServicePrefs() throws Exception {
        instrumentation.runOnMainSync(() -> assertTrue(translationPrefs.edit()
                .putInt("at_provider", AutoTranslateClient.PROVIDER_DICTIONARY)
                .putString("at_dictionary", SavedDictionaryHelper.ALL_DICTIONARIES)
                .commit()));
        instrumentation.waitForIdleSync();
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

    private View openAutoConfirm() throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = host.findViewById(R.id.btn_translate);
            assertNotNull("Auto translate button present", button);
            assertTrue("Auto translate click handled", button.performClick());
        });
        instrumentation.waitForIdleSync();
        View dialog = pollByTitle(
                host.getString(R.string.translation_auto_confirm_title), 30_000);
        assertNotNull("Auto-confirm dialog shown", dialog);
        return dialog;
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

    private String captureSubtitleOnMain() throws Exception {
        String[] captured = {null};
        instrumentation.runOnMainSync(() -> {
            CharSequence subtitle = null;
            if (host != null && host.getSupportActionBar() != null) {
                subtitle = host.getSupportActionBar().getSubtitle();
            }
            captured[0] = subtitle == null ? null : subtitle.toString().trim();
        });
        return captured[0];
    }

    private void pollSubtitleExact(String expected, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        String last = null;
        while (SystemClock.uptimeMillis() < deadline) {
            last = captureSubtitleOnMain();
            if (expected.equals(last)) return;
            Thread.sleep(200);
        }
        fail("Timed out waiting for subtitle " + expected + "; last=" + last);
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (host == null || ownerActivity(root) != host || !root.isShown()
                        || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate != null && candidate.getText() != null
                        && title.contentEquals(candidate.getText())) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    /**
     * Scans every 50ms for the running-title progress dialog, also watching
     * the subtitle so the scan ends (without a capture) as soon as the run
     * completes; returns the first captured root, or null on
     * completion-before-capture / timeout.
     */
    private View pollCaptureProgressDialog(long timeoutMs) throws Exception {
        String title = host.getString(R.string.translation_auto_running_title);
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (host == null || ownerActivity(root) != host || !root.isShown()
                        || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate != null && candidate.getText() != null
                        && title.contentEquals(candidate.getText())) return root;
            }
            if ("30/30".equals(captureSubtitleOnMain())) return null;
            Thread.sleep(50);
        }
        return null;
    }

    private TextView progressTextView(View root) {
        Pattern pattern = Pattern.compile("^\\d+\\s*/\\s*30$");
        for (TextView candidate : all(root, TextView.class)) {
            CharSequence text = candidate.getText();
            if (text != null && pattern.matcher(text.toString().trim()).matches()) {
                return candidate;
            }
        }
        return null;
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            assertTrue("Button click handled: " + id, button.performClick());
        });
        instrumentation.waitForIdleSync();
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
            assertTrue("Dialog dismissed", !root.isAttachedToWindow());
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
        Files.write(fixtureFile.toPath(), FIXTURE_JSON.getBytes(StandardCharsets.UTF_8));
        File dictionaryDir = bigDictFile.getParentFile();
        if (!dictionaryDir.isDirectory()) Files.createDirectories(dictionaryDir.toPath());
        // The 30 needed entries plus a large filler tail widen the io parse
        // window so the non-cancelable progress dialog stays observable
        // long enough for the capture scan on device.
        try (BufferedWriter writer = Files.newBufferedWriter(
                bigDictFile.toPath(), StandardCharsets.UTF_8)) {
            writer.write('{');
            boolean first = true;
            for (String value : VALUES) {
                if (!first) writer.write(',');
                first = false;
                writer.write('"');
                writer.write(value);
                writer.write("\":\"T-");
                writer.write(value);
                writer.write('"');
            }
            for (int i = 1; i <= FILLER_ENTRIES; i++) {
                writer.write(",\"filler");
                writer.write(String.format(Locale.US, "%06d", i));
                writer.write("\":\"x\"");
            }
            writer.write('}');
        }
        assertTrue("Big dictionary fixture exceeds 2MB so the progress dialog "
                        + "is observable; length=" + bigDictFile.length(),
                bigDictFile.length() > 2L * 1024 * 1024);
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

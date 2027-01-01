package io.github.abdurazaaqmohammed.ui.apk.privacy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import io.github.abdurazaaqmohammed.ui.apk.privacy.PrivacyAuditDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.radiobutton.MaterialRadioButton;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.re.api.ReHost;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.domain.privacy.DetectedThreat;
import io.github.abdurazaaqmohammed.domain.privacy.PrivacyAuditReport;
import io.github.abdurazaaqmohammed.domain.privacy.SanitizationMode;

/**
 * Privacy audit dialog (Wave C #244): audit-dialog construction scope only —
 * shared builder context, bounded scroll body, 48dp radio/jump/checkbox
 * targets, mode/autosign preference wiring, app-font chrome, and the
 * keep-open sanitize guard over a real MainActivity host. The scan engine,
 * sanitize/write/sign execution, recreation drafts, and hardcoded-English
 * strings beyond the {@code privacy_*} set remain open. Note:
 * {@code displayDialog} is invoked reflectively with a hand-built report
 * (the scanner itself is covered by the JVM {@code PrivacySanitizerTest}).
 */
@SdkSuppress(minSdkVersion = 29)
public class PrivacyAuditDialogInstrumentedTest {

    private static final String AUTOSIGN_LABEL = "Auto-sign output APK after sanitization";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private MainActivity host;
    private File fixtureApk;
    private File fontFile;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // Not cacheDir: MainActivity.onDestroy wipes every cacheDir child.
        fixtureApk = new File(context.getFilesDir(), "privacy-fixture.apk");
        Files.write(fixtureApk.toPath(), "fixture".getBytes(StandardCharsets.UTF_8));
        deleteSanitizedSiblings();
        fontFile = new File(context.getFilesDir(), "privacy-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath());
        }
        // MainActivity redirects to the All-files-access settings page
        // without this grant, detaching any dialog shown from it.
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
    }

    @After public void tearDown() throws Exception {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (fontFile != null) fontFile.delete();
        deleteSanitizedSiblings();
        if (fixtureApk != null) fixtureApk.delete();
    }

    @Test public void auditDialogChromeAcrossThemes() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            resetPrivacyPrefs();
            openHost(theme);
            View dialog = showDialog(buildReport(true));

            MaterialRadioButton[] standardHolder = {null};
            MaterialRadioButton[] aggressiveHolder = {null};
            MaterialCheckBox[] autosignHolder = {null};
            ImageButton[] topHolder = {null};
            ImageButton[] bottomHolder = {null};
            RecyclerView[] listHolder = {null};
            instrumentation.runOnMainSync(() -> {
                assertEquals("Requested theme applied", theme,
                        ThemeRegistry.appliedBaseId(host));
                assertFalse("Bounded scroll body present",
                        all(dialog, NestedScrollView.class).isEmpty());

                TextView scoreTitle = textViewContaining(dialog, "42/100 (MODERATE)");
                assertAppFont(scoreTitle, "score title");
                TextView stats = textViewContaining(dialog,
                        host.getString(R.string.privacy_hw_score, 10));
                assertAppFont(stats, "stats summary");

                standardHolder[0] = radioByTitle(dialog, R.string.privacy_mode_standard_title);
                aggressiveHolder[0] = radioByTitle(dialog, R.string.privacy_mode_aggressive_title);
                assertTrue("Standard checked by default", standardHolder[0].isChecked());
                assertFalse("Aggressive unchecked by default", aggressiveHolder[0].isChecked());
                assertAppFont(standardHolder[0], "standard radio");
                assertAppFont(aggressiveHolder[0], "aggressive radio");

                assertAppFont(textViewContaining(dialog, "(8)"), "threats header");

                topHolder[0] = imageButtonByDescription(dialog, R.string.top);
                bottomHolder[0] = imageButtonByDescription(dialog, R.string.bottom);

                autosignHolder[0] = checkByExactText(dialog, AUTOSIGN_LABEL);
                assertFalse("Autosign unchecked (seeded)", autosignHolder[0].isChecked());
                assertAppFont(autosignHolder[0], "autosign checkbox");

                TextView sanitize = dialog.findViewById(android.R.id.button1);
                assertEquals("Sanitize button label",
                        host.getString(R.string.privacy_sanitize_btn),
                        sanitize.getText().toString());
                assertAppFont(sanitize, "sanitize button");
                assertAppFont(dialog.findViewById(android.R.id.button2), "cancel button");

                assertFalse("Threats list present", all(dialog, RecyclerView.class).isEmpty());
                listHolder[0] = all(dialog, RecyclerView.class).get(0);
            });
            awaitHeightAtLeast(standardHolder[0], "standard radio");
            awaitHeightAtLeast(aggressiveHolder[0], "aggressive radio");
            awaitHeightAtLeast(topHolder[0], "top jump button");
            awaitHeightAtLeast(bottomHolder[0], "bottom jump button");
            awaitHeightAtLeast(autosignHolder[0], "autosign checkbox");
            instrumentation.runOnMainSync(() -> {
                for (ImageButton jump : new ImageButton[]{topHolder[0], bottomHolder[0]}) {
                    assertTrue("Jump button keeps 48dp width",
                            jump.getWidth() >= dp(48));
                    assertTrue("Jump button keeps 48dp height",
                            jump.getHeight() >= dp(48));
                }
            });

            instrumentation.runOnMainSync(() -> {
                MaterialRadioButton standard = radioByTitle(dialog,
                        R.string.privacy_mode_standard_title);
                MaterialRadioButton aggressive = radioByTitle(dialog,
                        R.string.privacy_mode_aggressive_title);
                // MaterialRadioButton.performClick() returns false in this dialog
                // tree even though the radio works, so drive it via setChecked.
                aggressive.setChecked(true);
                assertTrue("Aggressive checked after setChecked", aggressive.isChecked());
                assertTrue("Standard unchecked after aggressive setChecked",
                        !standard.isChecked());
                assertEquals("Mode persisted",
                        SanitizationMode.AGGRESSIVE.name(),
                        prefs.getString("privacy_mode", null));
            });

            instrumentation.runOnMainSync(() -> {
                MaterialCheckBox autosign = checkByExactText(dialog, AUTOSIGN_LABEL);
                autosign.setChecked(true);
                assertTrue("Autosign persisted", prefs.getBoolean("autosign", false));
            });

            RecyclerView list = listHolder[0];
            View firstRow = pollRowAtLeast48(list, 0);
            instrumentation.runOnMainSync(() -> {
                MaterialCheckBox checkbox = all(firstRow, MaterialCheckBox.class).get(0);
                assertTrue("First threat checkbox enabled", checkbox.isEnabled());
                assertTrue("First threat checked by default", checkbox.isChecked());
                assertAppFont(textViewContaining(firstRow, "Logging leak A"),
                        "first threat title");
                assertNotNull("First threat occurrence count",
                        textViewContaining(firstRow, "(3 occurrences)"));
            });

            instrumentation.runOnMainSync(() -> assertTrue(
                    "Bottom jump click handled", bottomHolder[0].performClick()));
            pollLastVisible(list, 7);
            instrumentation.runOnMainSync(() -> {
                LinearLayoutManager layoutManager =
                        (LinearLayoutManager) list.getLayoutManager();
                View lastRow = layoutManager.findViewByPosition(7);
                assertNotNull("Last row laid out after bottom jump", lastRow);
                MaterialCheckBox checkbox = all(lastRow, MaterialCheckBox.class).get(0);
                assertFalse("Audit-only threat checkbox disabled", checkbox.isEnabled());
            });

            clickButton(dialog, android.R.id.button2);
            awaitDetached(dialog);
            assertNoSanitizedFile();
            closeHost();
        }
    }

    @Test public void sanitizeWithNothingSelectedKeepsDialogOpen() throws Exception {
        resetPrivacyPrefs();
        openHost(BuiltInThemes.DARK_ID);
        View dialog = showDialog(buildReport(false));

        RecyclerView[] listHolder = {null};
        instrumentation.runOnMainSync(() -> {
            assertFalse("Threats list present", all(dialog, RecyclerView.class).isEmpty());
            listHolder[0] = all(dialog, RecyclerView.class).get(0);
        });
        View firstRow = pollRowAtLeast48(listHolder[0], 0);
        instrumentation.runOnMainSync(() -> {
            MaterialCheckBox checkbox = all(firstRow, MaterialCheckBox.class).get(0);
            assertFalse("First threat unchecked (nothing selected)", checkbox.isChecked());
        });

        clickButton(dialog, android.R.id.button1);
        instrumentation.waitForIdleSync();
        long deadline = SystemClock.uptimeMillis() + 500;
        boolean[] stillShown = {true};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() ->
                    stillShown[0] = dialog.isAttachedToWindow() && dialog.isShown());
            if (!stillShown[0]) break;
            Thread.sleep(50);
        }
        assertTrue("Dialog stays open when nothing is selected", stillShown[0]);
        assertNoSanitizedFile();

        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
        assertNoSanitizedFile();
        closeHost();
    }

    private PrivacyAuditReport buildReport(boolean anySelected) {
        PrivacyAuditReport report = new PrivacyAuditReport();
        report.overallScore = 42;
        report.hardwareScore = 10;
        report.trackerScore = 20;
        report.surveillanceScore = 30;
        report.logLeakScore = 5;

        DetectedThreat first = threat(DetectedThreat.Category.LOG_LEAK, "Logging leak A");
        first.occurrences = 3;
        report.threats.add(first);
        report.threats.add(threat(DetectedThreat.Category.LOG_LEAK, "Logging leak B"));
        report.threats.add(threat(DetectedThreat.Category.HARDWARE_FINGERPRINT,
                "Telephony ID access"));
        report.threats.add(threat(DetectedThreat.Category.SURVEILLANCE,
                "Developer mode detection"));
        report.threats.add(threat(DetectedThreat.Category.WORKER,
                "Periodic worker enqueue"));

        DetectedThreat trackerSdk = new DetectedThreat(DetectedThreat.Category.TRACKER_SDK,
                "Tracker SDK X", "Tracker SDK detected", "com.fixture.Tracker",
                "track", DetectedThreat.ExcisionType.AUDIT_ONLY, false);
        DetectedThreat drm = new DetectedThreat(DetectedThreat.Category.LOG_LEAK,
                "DRM / Widevine probe", "DRM probe detected", "com.fixture.Drm",
                "probe", DetectedThreat.ExcisionType.AUDIT_ONLY, true);
        DetectedThreat domain = new DetectedThreat(DetectedThreat.Category.DOMAIN,
                "Telemetry endpoint", "Telemetry endpoint detected", "com.fixture.Telemetry",
                "send", DetectedThreat.ExcisionType.MANIFEST_STRIP, false);
        report.threats.add(trackerSdk);
        report.threats.add(drm);
        report.threats.add(domain);

        if (!anySelected) {
            for (DetectedThreat threat : report.threats) {
                if (threat.excisionType == DetectedThreat.ExcisionType.NOP_INVOKE) {
                    threat.selectedForExcision = false;
                }
            }
        }
        return report;
    }

    private DetectedThreat threat(DetectedThreat.Category category, String title) {
        return new DetectedThreat(category, title, title + " detected",
                "com.fixture.Target", "call",
                DetectedThreat.ExcisionType.NOP_INVOKE, false);
    }

    private void resetPrivacyPrefs() {
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .remove("privacy_mode")
                .putBoolean("autosign", false)
                .commit()));
    }

    private View showDialog(PrivacyAuditReport report) throws Exception {
        instrumentation.runOnMainSync(() -> {
            try {
                Method displayDialog = PrivacyAuditDialog.class.getDeclaredMethod(
                        "displayDialog", ReHost.class, File.class,
                        PrivacyAuditReport.class);
                displayDialog.setAccessible(true);
                displayDialog.invoke(null, host, fixtureApk, report);
            } catch (InvocationTargetException e) {
                throw new AssertionError("displayDialog failed", e.getCause());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError("displayDialog reflection failed", e);
            }
        });
        View dialog = pollByTitle(host.getString(R.string.privacy_audit_title), 30_000);
        assertNotNull("Privacy audit dialog shown", dialog);
        return dialog;
    }

    private void openHost(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        host = (MainActivity) instrumentation.startActivitySync(new Intent(context,
                MainActivity.class).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    private void closeHost() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate != null && title.contentEquals(candidate.getText())) return root;
            }
            Thread.sleep(200);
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

    private void awaitHeightAtLeast(View view, String role) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] tall = {false};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() ->
                    tall[0] = view != null && view.getHeight() >= dp(48));
            if (tall[0]) return;
            Thread.sleep(100);
        }
        assertTrue("Control keeps a 48dp target: " + role, tall[0]);
    }

    private View pollRowAtLeast48(RecyclerView list, int position) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        View[] row = {null};
        boolean[] tall = {false};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                RecyclerView.LayoutManager layoutManager = list.getLayoutManager();
                row[0] = layoutManager == null ? null
                        : layoutManager.findViewByPosition(position);
                tall[0] = row[0] != null && row[0].getHeight() >= dp(48);
            });
            if (tall[0]) return row[0];
            Thread.sleep(100);
        }
        throw new AssertionError("Threat row missing or under 48dp at position " + position);
    }

    private void pollLastVisible(RecyclerView list, int expected) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        int[] lastVisible = {-1};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                RecyclerView.LayoutManager layoutManager = list.getLayoutManager();
                lastVisible[0] = layoutManager instanceof LinearLayoutManager linear
                        ? linear.findLastVisibleItemPosition() : -1;
            });
            if (lastVisible[0] == expected) return;
            instrumentation.waitForIdleSync();
            Thread.sleep(100);
        }
        assertEquals("Last visible position after bottom jump", expected, lastVisible[0]);
    }

    private void awaitDetached(View root) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] attached = {true};
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return;
            Thread.sleep(50);
        }
        assertFalse("Dialog dismissed", root.isAttachedToWindow());
    }

    private TextView textViewContaining(View root, String substring) {
        for (TextView text : all(root, TextView.class)) {
            if (text.getText() != null && text.getText().toString().contains(substring)) {
                return text;
            }
        }
        throw new AssertionError("TextView containing missing: " + substring);
    }

    private MaterialRadioButton radioByTitle(View root, int titleRes) {
        String title = host.getString(titleRes);
        for (MaterialRadioButton radio : all(root, MaterialRadioButton.class)) {
            if (radio.getText() != null && radio.getText().toString().contains(title)) {
                return radio;
            }
        }
        throw new AssertionError("Radio missing: " + title);
    }

    private MaterialCheckBox checkByExactText(View root, String label) {
        for (MaterialCheckBox check : all(root, MaterialCheckBox.class)) {
            if (label.contentEquals(check.getText())) return check;
        }
        throw new AssertionError("Checkbox missing: " + label);
    }

    private ImageButton imageButtonByDescription(View root, int descriptionRes) {
        String description = host.getString(descriptionRes);
        for (ImageButton button : all(root, ImageButton.class)) {
            if (description.contentEquals(button.getContentDescription())) return button;
        }
        throw new AssertionError("ImageButton missing: " + description);
    }

    private void assertNoSanitizedFile() {
        File[] siblings = context.getFilesDir().listFiles();
        if (siblings == null) return;
        for (File sibling : siblings) {
            assertFalse("No sanitized sibling created: " + sibling.getName(),
                    sibling.getName().startsWith("privacy-fixture_sanitized"));
        }
    }

    private void deleteSanitizedSiblings() {
        File[] siblings = context.getFilesDir().listFiles();
        if (siblings == null) return;
        for (File sibling : siblings) {
            if (sibling.getName().startsWith("privacy-fixture_sanitized")) sibling.delete();
        }
    }

    private void assertAppFont(TextView view, String role) {
        Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Custom app font loaded for " + role, font);
        Typeface actual = view.getTypeface();
        int style = actual == null ? Typeface.NORMAL : actual.getStyle();
        assertEquals("App font applied to " + role,
                Typeface.create(font, style), actual);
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

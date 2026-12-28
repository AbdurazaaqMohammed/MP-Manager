package io.github.abdurazaaqmohammed.feature.apk;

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
import android.widget.TextView;

import androidx.appcompat.view.WindowCallbackWrapper;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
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
import io.github.abdurazaaqmohammed.ui.system.StorageManagerActivity;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.internal.InstallerConfig;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.system.StorageManagerActivity;

/**
 * InstallInfoDialog pre-install comparison sheet on synthetic analyses:
 * same-signer install (summary, signature/hash rows, dont-show-again
 * persistence onto the install action) and different-signer installed app
 * (warning card, disabled direct install without root, signature/hash detail
 * dialogs). The uninstall-and-install and Core Patch actions are never
 * invoked.
 */
@SdkSuppress(minSdkVersion = 29)
public class InstallInfoDialogsInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private StorageManagerActivity host;
    private SharedPreferences prefs;
    private SharedPreferences packPrefs;
    private Map<String, ?> defaultsBefore;
    private Map<String, ?> packsBefore;
    private File fixtureDirectory;
    private File fontFile;
    private final List<File> ownedFiles = new ArrayList<>();

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        packPrefs = context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE);
        defaultsBefore = new HashMap<>(prefs.getAll());
        packsBefore = new HashMap<>(packPrefs.getAll());
        // The install sheet probes su via canSaveData on the main thread.
        // On this emulator su hangs until the probe deadline and the
        // transient result is never cached, which blocks instrumentation
        // key dispatch. Point su_command at a missing binary so the probe
        // fails fast (these tests already assume root is unavailable);
        // tearDown restores the snapshot above.
        prefs.edit().putString("su_command", "/nonexistent-su-for-tests").apply();

        fixtureDirectory = new File(context.getFilesDir(), "install-info-" + UUID.randomUUID());
        assertTrue("Fixture directory created", fixtureDirectory.mkdirs());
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

    @Test public void sameAndDifferentSignerAcrossThemesAndFonts() throws Exception {
        String[] themes = {BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID};
        Map<String, Integer> defaultStyles = new HashMap<>();
        for (String theme : themes) {
            for (boolean customFont : new boolean[]{false, true}) {
                configureAppearance(theme, customFont);
                launch();
                runSameSigner(theme, customFont, defaultStyles);
                runDifferentSigner(theme, customFont, defaultStyles);
                finishHost();
            }
        }
    }

    @Test public void highRiskScanCardAndModeMatrix() throws Exception {
        launch();
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport high = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                io.github.abdurazaaqmohammed.re.apk.ApkSignatureInfo.STATUS_NOT_SIGNED, ApkInstallAnalysis.SIGNER_UNKNOWN,
                Collections.emptyList(), 0, 0, false, false);
        assertEquals("Unsigned scan is HIGH", io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.HIGH, high.level);
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport medium = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                io.github.abdurazaaqmohammed.re.apk.ApkSignatureInfo.STATUS_VERIFIED, ApkInstallAnalysis.SIGNER_SAME,
                Collections.singletonList("packer"), 0, 0, false, false);
        assertEquals("Packer-only scan is MEDIUM", io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.Level.MEDIUM, medium.level);

        ApkInstallAnalysis highAnalysis = makeAnalysis(true,
                ApkInstallAnalysis.VERSION_NEWER, ApkInstallAnalysis.SIGNER_SAME, false, high);
        ApkInstallAnalysis mediumAnalysis = makeAnalysis(true,
                ApkInstallAnalysis.VERSION_NEWER, ApkInstallAnalysis.SIGNER_SAME, false, medium);

        // shouldShow matrix spot-checks via the same preference the dialog uses.
        instrumentation.runOnMainSync(() -> {
            InstallerConfig.setInstallInfoMode(host,
                    InstallerConfig.INFO_MODE_WHEN_SIGNATURE_DIFFERS);
            assertTrue("WHEN_DIFFERS shows a HIGH scan",
                    InstallInfoDialog.shouldShow(host, highAnalysis));
            assertFalse("WHEN_DIFFERS hides a MEDIUM scan",
                    InstallInfoDialog.shouldShow(host, mediumAnalysis));
            InstallerConfig.setInstallInfoMode(host, InstallerConfig.INFO_MODE_NEVER);
            assertFalse("NEVER hides even a HIGH scan",
                    InstallInfoDialog.shouldShow(host, highAnalysis));
            InstallerConfig.setInstallInfoMode(host, InstallerConfig.INFO_MODE_ALWAYS);
            assertTrue("ALWAYS shows a MEDIUM scan",
                    InstallInfoDialog.shouldShow(host, mediumAnalysis));
        });

        // HIGH report renders the scan card with the HIGH header and its reason.
        AtomicBoolean installed = new AtomicBoolean(false);
        instrumentation.runOnMainSync(() -> InstallInfoDialog.show(
                host, new DialogUtil(host), "Example", highAnalysis, () -> installed.set(true)));
        View dialog = requireDialog(context.getString(R.string.apk_compare_title, "Example"));
        awaitButtonHeight(dialog, android.R.id.button1);
        instrumentation.runOnMainSync(() -> {
            assertNotNull("HIGH scan title present",
                    findTextView(dialog, context.getString(
                            R.string.install_security_scan_high_title)));
            assertNotNull("Unsigned scan line present",
                    findTextView(dialog, "• " + context.getString(
                            R.string.install_security_scan_unsigned)));
            assertNull("No different-signer warning card for the same signer",
                    findTextView(dialog, context.getString(
                            R.string.apk_compare_signature_warning)));
        });
        clickButton(dialog, android.R.id.button2);
        assertFalse("Cancelling never installs", installed.get());

        // Dedupe: with the different-signer warning card present, the scan
        // card must not repeat the different-signer line.
        io.github.abdurazaaqmohammed.re.apk.SecurityScanReport differentHigh = io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.build(
                io.github.abdurazaaqmohammed.re.apk.ApkSignatureInfo.STATUS_NOT_SIGNED, ApkInstallAnalysis.SIGNER_DIFFERENT,
                Collections.emptyList(), 0, 0, false, false);
        ApkInstallAnalysis differentAnalysis = makeAnalysis(true,
                ApkInstallAnalysis.VERSION_NEWER, ApkInstallAnalysis.SIGNER_DIFFERENT,
                false, differentHigh);
        instrumentation.runOnMainSync(() -> InstallInfoDialog.show(
                host, new DialogUtil(host), "Example", differentAnalysis,
                () -> installed.set(true)));
        View differentDialog = requireDialog(
                context.getString(R.string.apk_compare_title, "Example"));
        awaitButtonHeight(differentDialog, android.R.id.button1);
        instrumentation.runOnMainSync(() -> {
            assertNotNull("Different-signer warning card present",
                    findTextView(differentDialog, context.getString(
                            R.string.apk_compare_signature_warning)));
            assertNotNull("HIGH scan title present alongside warning card",
                    findTextView(differentDialog, context.getString(
                            R.string.install_security_scan_high_title)));
            assertNotNull("Unsigned scan line still listed",
                    findTextView(differentDialog, "• " + context.getString(
                            R.string.install_security_scan_unsigned)));
            assertNull("Different-signer line deduped out of the scan card",
                    findTextView(differentDialog, "• " + context.getString(
                            R.string.install_security_scan_different_signer)));
        });
        clickButton(differentDialog, android.R.id.button2);
        assertFalse("Cancelling never installs", installed.get());
    }

    @Test public void downgradeSameSignerPromptsWithUninstallFirst() throws Exception {
        launch();
        // Candidate is older than the installed copy but carries the same
        // signer: the plain installer refuses it (INSTALL_FAILED_VERSION_
        // DOWNGRADE) unless the newer version is uninstalled first.
        ApkInstallAnalysis downgrade = makeAnalysis(true,
                ApkInstallAnalysis.VERSION_OLDER, ApkInstallAnalysis.SIGNER_SAME, false);
        assertTrue("Fixture is a downgrade", downgrade.isDowngrade());
        assertFalse("Fixture signer matches", downgrade.isDifferentSigner());

        instrumentation.runOnMainSync(() -> {
            InstallerConfig.setInstallInfoMode(host,
                    InstallerConfig.INFO_MODE_WHEN_SIGNATURE_DIFFERS);
            assertTrue("WHEN_DIFFERS shows a same-signer downgrade",
                    InstallInfoDialog.shouldShow(host, downgrade));
            InstallerConfig.setInstallInfoMode(host, InstallerConfig.INFO_MODE_NEVER);
            assertFalse("NEVER hides a same-signer downgrade",
                    InstallInfoDialog.shouldShow(host, downgrade));
            InstallerConfig.setInstallInfoMode(host,
                    InstallerConfig.INFO_MODE_WHEN_SIGNATURE_DIFFERS);
        });

        AtomicBoolean installed = new AtomicBoolean(false);
        instrumentation.runOnMainSync(() -> InstallInfoDialog.show(
                host, new DialogUtil(host), "Example", downgrade, () -> installed.set(true)));
        View dialog = requireDialog(context.getString(R.string.apk_compare_title, "Example"));
        awaitButtonHeight(dialog, android.R.id.button1);
        instrumentation.runOnMainSync(() -> {
            assertNotNull("Downgrade warning card present",
                    findTextView(dialog, context.getString(
                            R.string.apk_compare_downgrade_warning)));
            assertNull("No signature warning for a same-signer downgrade",
                    findTextView(dialog, context.getString(
                            R.string.apk_compare_signature_warning)));
            android.widget.Button neutral = dialog.findViewById(android.R.id.button3);
            assertNotNull("Uninstall-and-install action offered", neutral);
            assertEquals(context.getString(R.string.uninstall_and_install),
                    neutral.getText().toString());
            android.widget.Button positive = dialog.findViewById(android.R.id.button1);
            // Mirror the dialog's UI-thread-safe readiness check (cached root
            // + silent prefs, or Shizuku silent ready); never probe su here.
            boolean downgradeReady = (PrivilegeManager.Root.isRootAvailableCached(host)
                    && PrivilegeManager.Root.isSilentInstallEnabled(host))
                    || PrivilegeManager.Installer.isShizukuSilentReady(host);
            assertEquals("Direct install disabled unless a privileged installer can downgrade",
                    !downgradeReady, !positive.isEnabled());
        });
        clickButton(dialog, android.R.id.button2);
        assertFalse("Cancelling never installs", installed.get());
    }

    private void runSameSigner(String theme, boolean customFont,
                               Map<String, Integer> defaultStyles) throws Exception {
        ApkInstallAnalysis analysis = makeAnalysis(true,
                ApkInstallAnalysis.VERSION_NEWER, ApkInstallAnalysis.SIGNER_SAME, false);
        AtomicBoolean installed = new AtomicBoolean(false);
        instrumentation.runOnMainSync(() -> InstallInfoDialog.show(
                host, new DialogUtil(host), "Example", analysis, () -> installed.set(true)));
        View dialog = requireDialog(context.getString(R.string.apk_compare_title, "Example"));
        awaitButtonHeight(dialog, android.R.id.button1);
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
            assertEquals("Exact title", context.getString(R.string.apk_compare_title, "Example"),
                    title.getText().toString());
            String expectedSummary = "2.0 (200)\n" + analysis.summary(host);
            TextView summary = findTextView(dialog, expectedSummary);
            assertNotNull("Summary present", summary);
            assertEquals("Summary is bold", Typeface.BOLD, summary.getTypeface().getStyle());

            TextView sigLabel = findTextView(dialog, context.getString(R.string.signature) + ": ");
            assertNotNull("Signature label present", sigLabel);
            TextView sigStatus = findTextView(dialog, context.getString(R.string.signature_identical));
            assertNotNull("Identical signature status present", sigStatus);
            assertNotNull("Verified suffix present",
                    findTextView(dialog, " (" + context.getString(R.string.sig_status_verified) + ")"));
            TextView hashStatus = findTextView(dialog, context.getString(R.string.apk_compare_different_file));
            assertNotNull("Different-file hash status present", hashStatus);
            assertNull("No warning card for the same signer",
                    findTextView(dialog, context.getString(R.string.apk_compare_signature_warning)));
            View neutral = dialog.findViewById(android.R.id.button3);
            assertTrue("No uninstall action for the same signer",
                    neutral == null || neutral.getVisibility() != View.VISIBLE);

            MaterialCheckBox dontShow = dialog.findViewWithTag("dontShow");
            assertNotNull("Dont-show checkbox present", dontShow);
            assertFalse("Dont-show starts unchecked", dontShow.isChecked());
            TextView install = dialog.findViewById(android.R.id.button1);
            TextView cancel = dialog.findViewById(android.R.id.button2);
            assertEquals("Install action", context.getString(R.string.install), install.getText().toString());
            assertTrue("Install action enabled for the same signer", install.isEnabled());
            assertHorizontalActions(install, cancel);

            Typeface selectedFont = selectedFont(customFont);
            assertFont(title, theme + "/same/title", customFont, selectedFont, defaultStyles);
            assertFont(summary, theme + "/same/summary", customFont, selectedFont, defaultStyles);
            assertFont(sigLabel, theme + "/same/sig-label", customFont, selectedFont, defaultStyles);
            assertFont(sigStatus, theme + "/same/sig-status", customFont, selectedFont, defaultStyles);
            assertFont(hashStatus, theme + "/same/hash-status", customFont, selectedFont, defaultStyles);
            assertFont(dontShow, theme + "/same/dont-show", customFont, selectedFont, defaultStyles);
            assertFont(install, theme + "/same/install", customFont, selectedFont, defaultStyles);
        });

        instrumentation.runOnMainSync(() -> {
            MaterialCheckBox dontShow = dialog.findViewWithTag("dontShow");
            dontShow.setChecked(true);
            View install = dialog.findViewById(android.R.id.button1);
            assertTrue("Install click handled", install.performClick());
        });
        await("Dialog did not dismiss after install", () -> !dialog.isAttachedToWindow() || !dialog.isShown());
        assertTrue("Install action ran the callback", installed.get());
        assertEquals("Dont-show-again persisted NEVER mode",
                InstallerConfig.INFO_MODE_NEVER, InstallerConfig.getInstallInfoMode(host));
    }

    private void runDifferentSigner(String theme, boolean customFont,
                                    Map<String, Integer> defaultStyles) throws Exception {
        ApkInstallAnalysis analysis = makeAnalysis(true,
                ApkInstallAnalysis.VERSION_NEWER, ApkInstallAnalysis.SIGNER_DIFFERENT, false);
        AtomicBoolean installed = new AtomicBoolean(false);
        instrumentation.runOnMainSync(() -> InstallInfoDialog.show(
                host, new DialogUtil(host), "Example", analysis, () -> installed.set(true)));
        View dialog = requireDialog(context.getString(R.string.apk_compare_title, "Example"));
        awaitButtonHeight(dialog, android.R.id.button1);
        instrumentation.runOnMainSync(() -> {
            TextView warning = findTextView(dialog,
                    context.getString(R.string.apk_compare_signature_warning));
            assertNotNull("Warning card present for a different signer", warning);
            TextView corePatch = findTextView(dialog, context.getString(R.string.install_core_patch));
            assertNotNull("Core Patch hint present", corePatch);
            assertTrue("Core Patch hint is a focusable target", corePatch.isFocusable());
            assertTrue("Core Patch hint meets the 48dp target height",
                    corePatch.getMinimumHeight() >= dp(48));
            TextView install = dialog.findViewById(android.R.id.button1);
            TextView neutral = dialog.findViewById(android.R.id.button3);
            assertNotNull("Uninstall-and-install action present", neutral);
            assertEquals("Neutral action text", context.getString(R.string.uninstall_and_install),
                    neutral.getText().toString());
            boolean canSave = AppReinstaller.canSaveData(host);
            if (!canSave) {
                assertFalse("Direct install disabled without root over a conflicting signature",
                        install.isEnabled());
                assertEquals("Disabled install is dimmed", 0.5f, install.getAlpha(), 0.001f);
            }
            Typeface selectedFont = AppFont.typeface(host);
            assertFont(warning, theme + "/diff/warning", customFont, selectedFont, defaultStyles);
            assertFont(corePatch, theme + "/diff/corepatch", customFont, selectedFont, defaultStyles);
            assertFont(neutral, theme + "/diff/neutral", customFont, selectedFont, defaultStyles);
        });

        // Signature details dialog.
        TextView sigStatus = findTextView(dialog, context.getString(R.string.signature_different));
        assertNotNull("Different signature status present", sigStatus);
        instrumentation.runOnMainSync(() -> assertTrue("Signature status click handled",
                sigStatus.performClick()));
        View sigDialog = requireDialog(context.getString(R.string.install_info_signature));
        instrumentation.runOnMainSync(() -> {
            TextView messageTitle = sigDialog.findViewById(androidx.appcompat.R.id.alertTitle);
            assertEquals("Exact signature dialog title", context.getString(R.string.install_info_signature),
                    messageTitle.getText().toString());
            assertNotNull("Candidate owner row present",
                    findTextView(sigDialog, "CN=Candidate"));
            assertNotNull("Installed owner row present",
                    findTextView(sigDialog, "CN=Installed"));
            assertNotNull("Candidate cert row present",
                    findTextView(sigDialog, "candidate-cert-sha256"));
            assertNotNull("Signature dialog title font present", messageTitle.getTypeface());
        });
        clickButton(sigDialog, android.R.id.button1);

        // Hash details dialog.
        TextView hashStatus = findTextView(dialog, context.getString(R.string.apk_compare_different_file));
        assertNotNull("Hash status present", hashStatus);
        instrumentation.runOnMainSync(() -> assertTrue("Hash status click handled",
                hashStatus.performClick()));
        View hashDialog = requireDialog(context.getString(R.string.install_info_hashes));
        instrumentation.runOnMainSync(() -> {
            assertNotNull("Candidate checksum row present",
                    findTextView(hashDialog, "candidate-checksum"));
            assertNotNull("Installed checksum row present",
                    findTextView(hashDialog, "installed-checksum"));
            TextView copy = hashDialog.findViewById(android.R.id.button2);
            assertEquals("Copy action text", host.getString(android.R.string.copy),
                    copy.getText().toString());
            assertNotNull("Copy action font present", copy.getTypeface());
        });
        clickButton(hashDialog, android.R.id.button1);

        clickButton(dialog, android.R.id.button2);
        assertFalse("Cancelling never installs", installed.get());
    }

    private ApkInstallAnalysis makeAnalysis(boolean installed, int versionRelation,
                                            int signerRelation, boolean sameBytes) throws Exception {
        return makeAnalysis(installed, versionRelation, signerRelation, sameBytes, null);
    }

    private ApkInstallAnalysis makeAnalysis(boolean installed, int versionRelation,
                                            int signerRelation, boolean sameBytes,
                                            io.github.abdurazaaqmohammed.re.apk.SecurityScanReport securityScan) throws Exception {
        Constructor<ApkInstallAnalysis> constructor = ApkInstallAnalysis.class.getDeclaredConstructor(
                boolean.class, String.class, String.class, long.class,
                String.class, long.class, int.class,
                int.class, boolean.class, String.class, String.class,
                String.class, String.class,
                String.class, String.class,
                int.class, io.github.abdurazaaqmohammed.re.apk.SecurityScanReport.class);
        constructor.setAccessible(true);
        return constructor.newInstance(installed, "com.example.app", "2.0", 200L,
                "1.0", 100L, versionRelation,
                signerRelation, sameBytes, "candidate-checksum", "installed-checksum",
                "CN=Candidate", "CN=Installed",
                "candidate-cert-sha256", "installed-cert-sha256",
                io.github.abdurazaaqmohammed.re.apk.ApkSignatureInfo.STATUS_VERIFIED, securityScan);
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
                .putString("working_mode", "non_root")
                .remove("frida_gadget_config");
        if (customFont) edit.putString(AppFont.PREF_KEY, fontFile.getAbsolutePath());
        else edit.remove(AppFont.PREF_KEY);
        assertTrue("Appearance preferences saved", edit.commit());
        instrumentation.runOnMainSync(() -> {
            AppFont.invalidate();
            ThemeRegistry.reload(context);
        });
    }

    private void launch() throws InterruptedException {
        host = (StorageManagerActivity) instrumentation.startActivitySync(new Intent(context,
                        StorageManagerActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        await("Host did not become foreground", () -> !host.isDestroyed() && host.hasWindowFocus());
    }

    private void finishHost() throws InterruptedException {
        StorageManagerActivity closing = host;
        if (closing == null) return;
        if (!closing.isDestroyed()) {
            instrumentation.runOnMainSync(() -> {
                dismissHostDialogs(closing);
                closing.finishAndRemoveTask();
            });
            await("Host did not finish destroying", closing::isDestroyed);
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private void dismissHostDialogs(StorageManagerActivity closing) {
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
        awaitButtonHeight(dialog, id);
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Dialog button present", button);
            assertTrue("Dialog button handled", button.performClick());
        });
        await("Dialog did not dismiss", () -> !dialog.isAttachedToWindow() || !dialog.isShown());
    }

    private void awaitButtonHeight(View dialog, int id) throws Exception {
        await("Button did not reach 48dp: " + id, () -> {
            View button = dialog.findViewById(id);
            return button != null && button.isLaidOut() && button.getHeight() >= dp(48);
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
        assertTrue("Action is at least 48dp high", first.getHeight() >= dp(48));
        assertTrue("Action is at least 48dp high", second.getHeight() >= dp(48));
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

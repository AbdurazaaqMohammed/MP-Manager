package io.github.abdurazaaqmohammed.feature.system;
import io.github.abdurazaaqmohammed.ui.system.CacheCleaner;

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
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inspector.WindowInspector;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.view.WindowCallbackWrapper;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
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

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.util.text.FileSize;
import io.github.abdurazaaqmohammed.ui.system.StorageManagerActivity;

/**
 * Exercises StorageManager's page/cache chrome only: programmatic text font and
 * theme colors, the clear-mode exposed select and its persisted pref, bucket,
 * volume, file-row and cache-row contracts, and the non-root cache-dialog chain
 * (root-needed then enable-autoclear). No scan, deletion, cache clearing,
 * accessibility-service enablement, or app-info intent is ever triggered.
 * Checked large-file/cache selections are restored across recreation
 * once rows repopulate.
 */
@SdkSuppress(minSdkVersion = 29)
public class StorageManagerPageInstrumentedTest {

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

        AtomicBoolean cleanerRunning = new AtomicBoolean();
        instrumentation.runOnMainSync(() -> cleanerRunning.set(CacheCleaner.isRunning()));
        Assume.assumeFalse("Leave an existing CacheCleaner session untouched", cleanerRunning.get());

        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        packPrefs = context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE);
        defaultsBefore = new HashMap<>(prefs.getAll());
        packsBefore = new HashMap<>(packPrefs.getAll());

        fixtureDirectory = new File(context.getCacheDir(), "storage-page-" + UUID.randomUUID());
        assertTrue("Private cache fixture directory created", fixtureDirectory.mkdir());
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
            } catch (Throwable cleanupFailure) {
                failure = appendFailure(failure, cleanupFailure);
            }
            try {
                restorePreferences(packPrefs, packsBefore);
            } catch (Throwable cleanupFailure) {
                failure = appendFailure(failure, cleanupFailure);
            }
            try {
                ThemePacks.invalidateCachedSnapshot();
            } catch (Throwable cleanupFailure) {
                failure = appendFailure(failure, cleanupFailure);
            }
            try {
                instrumentation.runOnMainSync(() -> {
                    AppFont.invalidate();
                    ThemeRegistry.reload(context);
                });
            } catch (Throwable cleanupFailure) {
                failure = appendFailure(failure, cleanupFailure);
            }
        }
        for (File file : ownedFiles) {
            try {
                if (file.exists() && !file.delete()) {
                    throw new AssertionError("Owned fixture removed: " + file.getName());
                }
            } catch (Throwable cleanupFailure) {
                failure = appendFailure(failure, cleanupFailure);
            }
        }
        try {
            if (fixtureDirectory != null && fixtureDirectory.exists() && !fixtureDirectory.delete()) {
                throw new AssertionError("Private fixture directory removed");
            }
        } catch (Throwable cleanupFailure) {
            failure = appendFailure(failure, cleanupFailure);
        }
        if (failure instanceof InterruptedException) Thread.currentThread().interrupt();
        if (failure instanceof Exception exception) throw exception;
        if (failure instanceof Error error) throw error;
        if (failure != null) throw new AssertionError("Cleanup failed", failure);
    }

    @Test public void pageChromeAcrossThemesAndFonts() throws Exception {
        String[] themes = {BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID};
        Map<String, Integer> defaultStyles = new HashMap<>();
        for (String theme : themes) {
            for (boolean customFont : new boolean[]{false, true}) {
                configureAppearance(theme, customFont, 0);
                launchHost();
                await("Volume cards did not populate", () -> {
                    try {
                        return ((ViewGroup) activityField("volumeBox").get(host)).getChildCount() > 0;
                    } catch (ReflectiveOperationException e) {
                        throw new AssertionError(e);
                    }
                });
                assertPageChrome(theme, customFont, defaultStyles);
                finishHost();
            }
        }
    }

    @Test public void clearModeSelectionRestoresAndRowsKeepContracts() throws Exception {
        configureAppearance(BuiltInThemes.LIGHT_ID, false, 0);
        launchHost();

        MaterialAutoCompleteTextView modeInput = modeInput();
        assertEquals("Initial clear mode is the root entry",
                context.getString(R.string.storage_mode_root), modeInput.getText().toString());
        assertEquals("Initial persisted clear mode", 0, prefs.getInt("cache_clear_mode", -1));

        choose(modeInput, 1);
        assertEquals("Selecting accessibility persists mode 1", 1, prefs.getInt("cache_clear_mode", -1));
        assertEquals("Displayed mode follows selection",
                context.getString(R.string.storage_mode_accessibility), modeInput.getText().toString());

        finishHost();
        launchHost();
        modeInput = modeInput();
        assertEquals("Clear mode restores from the persisted pref after recreation",
                context.getString(R.string.storage_mode_accessibility), modeInput.getText().toString());
        choose(modeInput, 0);
        assertEquals("Selecting root persists mode 0", 0, prefs.getInt("cache_clear_mode", -1));

        assertBucketRows();
        List<Object> cacheRows = installCacheRows();
        assertCacheRow(cacheRows.get(0), true);
        assertCacheRow(cacheRows.get(1), false);
        assertFileRow();
    }

    @Test public void cacheDialogChainCancelsWithoutSideEffects() throws Exception {
        configureAppearance(BuiltInThemes.LIGHT_ID, false, 0);
        launchHost();

        // Empty selection: the real Clear-selected button only reports through a
        // toast; no confirmation dialog opens.
        View clearSelected = awaitButton(context.getString(R.string.storage_clear_selected));
        clickOnMain(clearSelected);
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> assertNull("Empty cache selection opens no dialog",
                findAnyOwnedDialog()));

        List<Object> cacheRows = installCacheRows();
        boolean rootReady = PrivilegeManager.Permissions.isRootShellReady(host);
        clickOnMain(clearSelected);
        if (rootReady) {
            View dialog = requireDialog(context.getString(R.string.storage_clear_sel));
            assertDialogTexts(dialog, context.getString(R.string.storage_clear_sel),
                    context.getString(R.string.storage_apps_n, 1),
                    context.getString(R.string.clear));
            clickButton(dialog, android.R.id.button2);
        } else {
            View rootNeeded = requireDialog(context.getString(R.string.storage_root_needed));
            assertDialogTexts(rootNeeded, context.getString(R.string.storage_root_needed),
                    context.getString(R.string.storage_root_need_msg),
                    context.getString(R.string.storage_use_autoclear));
            clickButton(rootNeeded, android.R.id.button1);

            boolean elevated = PrivilegeManager.Permissions.hasElevatedShell(host);
            View enable = requireDialog(context.getString(R.string.storage_enable_autoclear));
            assertDialogTexts(enable, context.getString(R.string.storage_enable_autoclear),
                    context.getString(elevated ? R.string.storage_autoclear_need_elevated
                            : R.string.storage_autoclear_need),
                    context.getString(elevated ? R.string.storage_enable_auto
                            : R.string.storage_open_settings));
            // Never click the positive action: it would change accessibility settings.
            clickButton(enable, android.R.id.button2);
        }
        assertEquals("Clear-mode pref untouched by cancelled dialogs", 0,
                prefs.getInt("cache_clear_mode", -1));
        instrumentation.runOnMainSync(() -> {
            try {
                List<?> rows = (List<?>) activityField("cacheRows").get(host);
                assertEquals("Cache rows preserved after cancel", cacheRows, rows);
                Field checkedField = rows.get(0).getClass().getDeclaredField("checked");
                checkedField.setAccessible(true);
                assertTrue("Checked cache row preserved after cancel", checkedField.getBoolean(rows.get(0)));
                assertFalse("Unchecked cache row preserved after cancel", checkedField.getBoolean(rows.get(1)));
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    @Test public void autoClearProgressDialogContractAndNotStartedPath() throws Exception {
        String[] themes = {BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID};
        Map<String, Integer> defaultStyles = new HashMap<>();
        for (String theme : themes) {
            for (boolean customFont : new boolean[]{false, true}) {
                configureAppearance(theme, customFont, 0);
                launchHost();
                AlertDialog dialog = createProgressDialog(2);
                await("Progress bar did not lay out", () -> {
                    try {
                        ProgressBar bar = (ProgressBar) activityField("autoClearBar").get(host);
                        View cancel = dialog.findViewById(android.R.id.button2);
                        return dialog.isShowing() && bar.isLaidOut() && !bar.isLayoutRequested()
                                && bar.getWidth() > 0
                                && cancel != null && cancel.isLaidOut() && cancel.getHeight() >= dp(48);
                    } catch (ReflectiveOperationException e) {
                        throw new AssertionError(e);
                    }
                });
                instrumentation.runOnMainSync(() -> {
                    try {
                        assertEquals("Requested built-in theme applied", theme, ThemeRegistry.appliedBaseId(host));
                        if (BuiltInThemes.BLACK_ID.equals(theme)) {
                            assertEquals("Black theme retains a black progress surface", Color.BLACK,
                                    MaterialColors.getColor(dialog.getWindow().getDecorView(),
                                            com.google.android.material.R.attr.colorSurface, Color.WHITE));
                        }
                        // Cancelable contract is exercised behaviorally below (BACK).
                        TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
                        TextView cancel = dialog.findViewById(android.R.id.button2);
                        ProgressBar bar = (ProgressBar) activityField("autoClearBar").get(host);
                        TextView message = (TextView) activityField("autoClearMessage").get(host);
                        assertNotNull("Progress title present", title);
                        assertNotNull("Progress cancel present", cancel);
                        assertEquals("Exact progress title", context.getString(R.string.storage_autoclearing),
                                title.getText().toString());
                        assertEquals("Cancel action text", host.getString(android.R.string.cancel),
                                cancel.getText().toString());
                        assertTrue("Cancel is at least 48dp wide", cancel.getWidth() >= dp(48));
                        assertTrue("Cancel is at least 48dp high", cancel.getHeight() >= dp(48));
                        assertEquals("Progress bar max", 2, bar.getMax());
                        assertEquals("Progress bar starts at zero", 0, bar.getProgress());
                        assertEquals("Progress message starts empty", "", message.getText().toString());
                        assertEquals("Progress message uses the on-surface color",
                                MaterialColors.getColor(message,
                                        com.google.android.material.R.attr.colorOnSurface, Color.BLACK),
                                message.getCurrentTextColor());
                        Typeface selectedFont = AppFont.typeface(host);
                        if (customFont) {
                            assertNotNull("Bundled app font loaded", selectedFont);
                        } else {
                            assertNull("Default app font has no custom override", selectedFont);
                        }
                        assertFont(title, theme + "/progress/title", customFont, selectedFont, defaultStyles);
                        assertFont(message, theme + "/progress/message", customFont, selectedFont, defaultStyles);
                        assertFont(cancel, theme + "/progress/cancel", customFont, selectedFont, defaultStyles);
                        assertSameDialog(dialog);
                    } catch (ReflectiveOperationException e) {
                        throw new AssertionError(e);
                    }
                });
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
                instrumentation.waitForIdleSync();
                assertTrue("BACK does not cancel the progress dialog", dialog.isShowing());
                clickButton(dialog.getWindow().getDecorView(), android.R.id.button2);
                AtomicBoolean running = new AtomicBoolean(true);
                instrumentation.runOnMainSync(() -> running.set(CacheCleaner.isRunning()));
                assertFalse("Cancel leaves no cleaner session behind", running.get());

                // Not-started path: with the accessibility service disabled for
                // this package the progress dialog must dismiss immediately.
                AtomicBoolean serviceEnabled = new AtomicBoolean(true);
                instrumentation.runOnMainSync(() -> serviceEnabled.set(CacheCleaner.isServiceEnabled(context)));
                Assume.assumeFalse("Do not drive a real auto-clear session", serviceEnabled.get());
                instrumentation.runOnMainSync(() -> {
                    try {
                        Method startAutoClear = StorageManagerActivity.class.getDeclaredMethod(
                                "startAutoClear", java.util.List.class);
                        startAutoClear.setAccessible(true);
                        startAutoClear.invoke(host,
                                List.of(new CacheCleaner.QueueItem("com.example.alpha", "Alpha App")));
                    } catch (ReflectiveOperationException e) {
                        throw new AssertionError(e);
                    }
                });
                instrumentation.waitForIdleSync();
                instrumentation.runOnMainSync(() -> {
                    assertNull("Not-started progress dialog does not leak", findAnyOwnedDialog());
                    assertFalse("Cleaner did not start", CacheCleaner.isRunning());
                });
                finishHost();
            }
        }
    }

    private AlertDialog createProgressDialog(int total) throws Exception {
        AtomicReference<AlertDialog> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                Method method = StorageManagerActivity.class.getDeclaredMethod(
                        "createAutoClearProgressDialog", int.class);
                method.setAccessible(true);
                ref.set((AlertDialog) method.invoke(host, total));
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        assertNotNull("Progress dialog created", ref.get());
        return ref.get();
    }

    private void assertSameDialog(AlertDialog dialog) {
        assertTrue("Progress dialog showing", dialog.isShowing());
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

    // ---------- page chrome ----------

    private void assertPageChrome(String theme, boolean customFont,
                                  Map<String, Integer> defaultStyles) throws Exception {
        instrumentation.runOnMainSync(() -> {
            try {
                assertEquals("Requested built-in theme applied", theme, ThemeRegistry.appliedBaseId(host));
                assertEquals("Requested light/dark configuration applied",
                        BuiltInThemes.LIGHT_ID.equals(theme) ? Configuration.UI_MODE_NIGHT_NO
                                : Configuration.UI_MODE_NIGHT_YES,
                        host.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK);
                int onSurface = MaterialColors.getColor(host,
                        com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
                int onVariant = MaterialColors.getColor(host,
                        com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY);
                if (BuiltInThemes.BLACK_ID.equals(theme)) {
                    View toolbar = findAncestor(host.getWindow().getDecorView().findViewById(
                            android.R.id.content), "androidx.appcompat.widget.Toolbar");
                    if (toolbar != null) {
                        assertEquals("Black theme retains a black toolbar surface", Color.BLACK,
                                MaterialColors.getColor(toolbar,
                                        com.google.android.material.R.attr.colorSurface, Color.WHITE));
                    }
                }

                Typeface selectedFont = AppFont.typeface(host);
                if (customFont) {
                    assertNotNull("Bundled app font loaded", selectedFont);
                    assertFalse("Bundled app font differs from default", Typeface.DEFAULT.equals(selectedFont));
                } else {
                    assertNull("Default app font has no custom override", selectedFont);
                }
                String prefix = theme + "/";

                TextView title = findTextView(context.getString(R.string.storage_manager));
                assertNotNull("Toolbar title present", title);
                assertChromeText(title, prefix + "toolbar-title", customFont, selectedFont, defaultStyles);
                TextView subtitle = findTextView(context.getString(R.string.storage_free_up));
                assertNotNull("Toolbar subtitle present", subtitle);
                assertChromeText(subtitle, prefix + "toolbar-subtitle", customFont, selectedFont, defaultStyles);

                assertSection(context.getString(R.string.storage_volumes), prefix, customFont, selectedFont, defaultStyles);
                assertSection(context.getString(R.string.storage_space_by_type), prefix, customFont, selectedFont, defaultStyles);
                assertSection(context.getString(R.string.storage_app_caches), prefix, customFont, selectedFont, defaultStyles);

                TextView scanStatus = (TextView) activityField("scanStatus").get(host);
                assertEquals("Scan status text", context.getString(R.string.storage_not_scanned),
                        scanStatus.getText().toString());
                assertEquals("Scan status uses the theme on-surface color", onSurface, scanStatus.getCurrentTextColor());
                assertChromeText(scanStatus, prefix + "scan-status", customFont, selectedFont, defaultStyles);

                TextView typeHint = findTextView(context.getString(R.string.storage_tap_type_hint));
                assertNotNull("Type hint present", typeHint);
                assertEquals("Type hint uses the theme variant color", onVariant, typeHint.getCurrentTextColor());
                assertChromeText(typeHint, prefix + "type-hint", customFont, selectedFont, defaultStyles);

                TextView cacheStatus = (TextView) activityField("cacheStatus").get(host);
                assertEquals("Cache status uses the theme on-surface color", onSurface, cacheStatus.getCurrentTextColor());
                assertChromeText(cacheStatus, prefix + "cache-status", customFont, selectedFont, defaultStyles);

                TextInputLayout clearMode = (TextInputLayout) activityField("clearModeField").get(host);
                assertNotNull("Clear-mode exposed select present", clearMode);
                assertEquals("Clear-mode label preserved", context.getString(R.string.storage_clear_mode),
                        String.valueOf(clearMode.getHint()));
                assertTrue("Clear-mode field meets the 48dp target height",
                        clearMode.getHeight() >= dp(48));
                TextView modeText = (TextView) clearMode.getEditText();
                assertNotNull("Clear-mode input present", modeText);
                assertEquals("Clear-mode initial entry", context.getString(R.string.storage_mode_root),
                        modeText.getText().toString());
                assertChromeText(modeText, prefix + "clear-mode", customFont, selectedFont, defaultStyles);

                MaterialButton scanBtn = (MaterialButton) activityField("scanBtn").get(host);
                assertChromeText(scanBtn, prefix + "scan-button", customFont, selectedFont, defaultStyles);

                // First real volume card populated by refreshVolumes().
                ViewGroup volumeBox = (ViewGroup) activityField("volumeBox").get(host);
                assertTrue("At least one volume card exists", volumeBox.getChildCount() > 0);
                View card = volumeBox.getChildAt(0);
                assertTrue("Volume card is focusable for keyboard/talkback navigation", card.isFocusable());
                assertNotNull("Volume card carries an accessible description", card.getContentDescription());
                LinearLayout inner = (LinearLayout) ((ViewGroup) card).getChildAt(0);
                TextView volumeName = (TextView) inner.getChildAt(0);
                TextView volumeDetail = (TextView) inner.getChildAt(2);
                assertEquals("Volume name uses the theme on-surface color", onSurface, volumeName.getCurrentTextColor());
                assertEquals("Volume detail uses the theme variant color", onVariant, volumeDetail.getCurrentTextColor());
                assertChromeText(volumeName, prefix + "volume-name", customFont, selectedFont, defaultStyles);
                assertChromeText(volumeDetail, prefix + "volume-detail", customFont, selectedFont, defaultStyles);
                assertEquals("Volume card description combines name and detail",
                        volumeName.getText() + " " + volumeDetail.getText(),
                        String.valueOf(card.getContentDescription()));
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    private void assertSection(String text, String prefix, boolean customFont,
                               Typeface selectedFont, Map<String, Integer> defaultStyles) {
        TextView section = findTextView(text);
        assertNotNull("Section present: " + text, section);
        assertEquals("Section uses the theme on-surface color",
                MaterialColors.getColor(host, com.google.android.material.R.attr.colorOnSurface, Color.BLACK),
                section.getCurrentTextColor());
        assertChromeText(section, prefix + "section-" + text, customFont, selectedFont, defaultStyles);
        assertEquals("Section emphasis is bold: " + text, Typeface.BOLD, section.getTypeface().getStyle());
    }

    private void assertChromeText(TextView text, String role, boolean customFont,
                                  Typeface selectedFont, Map<String, Integer> defaultStyles) {
        assertNotNull("Typeface present: " + role, text.getTypeface());
        if (customFont) {
            Integer originalStyle = defaultStyles.get(role);
            assertNotNull("Default-font emphasis captured: " + role, originalStyle);
            assertEquals("Bundled font preserves original emphasis: " + role,
                    originalStyle.intValue(), text.getTypeface().getStyle());
            assertEquals("Page chrome uses bundled app font: " + role,
                    Typeface.create(selectedFont, originalStyle), text.getTypeface());
        } else {
            defaultStyles.put(role, text.getTypeface().getStyle());
        }
        if (text.isLaidOut()) {
            assertNotNull("Text layout exists: " + role, text.getLayout());
            for (int line = 0; line < text.getLineCount(); line++) {
                assertEquals("Text is not ellipsized: " + role, 0, text.getLayout().getEllipsisCount(line));
            }
        }
    }

    @Test public void checkedRowsRestoredAcrossRecreation() throws Exception {
        launchHost();
        File fixture = new File(fixtureDirectory, "checked-fixture.bin");
        ownedFiles.add(fixture);
        java.nio.file.Files.write(fixture.toPath(), new byte[2048]);
        Class<?> fileRowClass = Class.forName(StorageManagerActivity.class.getName() + "$FileRow");
        Constructor<?> fileCtor = fileRowClass.getDeclaredConstructor(File.class, long.class, String.class);
        fileCtor.setAccessible(true);
        Field fileChecked = fileRowClass.getDeclaredField("checked");
        fileChecked.setAccessible(true);
        Object fileRow = fileCtor.newInstance(fixture, 2048L, "Other");
        fileChecked.setBoolean(fileRow, true);
        installCacheRows();
        instrumentation.runOnMainSync(() -> {
            try {
                @SuppressWarnings("unchecked") List<Object> files =
                        (List<Object>) activityField("largeFiles").get(host);
                files.clear();
                files.add(fileRow);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });

        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                StorageManagerActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(host::recreate);
            StorageManagerActivity restored = (StorageManagerActivity)
                    instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            assertNotNull("Storage manager recreated", restored);
            host = restored;
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        instrumentation.waitForIdleSync();

        Class<?> cacheRowClass = Class.forName(StorageManagerActivity.class.getName() + "$CacheRow");
        Constructor<?> cacheCtor = cacheRowClass.getDeclaredConstructor(
                String.class, String.class, long.class);
        cacheCtor.setAccessible(true);
        Field cacheChecked = cacheRowClass.getDeclaredField("checked");
        cacheChecked.setAccessible(true);
        Object fileRow2 = fileCtor.newInstance(fixture, 2048L, "Other");
        Object cache1 = cacheCtor.newInstance("com.example.alpha", "Alpha App", 2048L);
        Object cache2 = cacheCtor.newInstance("com.example.beta", "Beta App", 1024L);
        instrumentation.runOnMainSync(() -> {
            try {
                @SuppressWarnings("unchecked") List<Object> files =
                        (List<Object>) activityField("largeFiles").get(host);
                @SuppressWarnings("unchecked") List<Object> visible =
                        (List<Object>) activityField("largeVisible").get(host);
                @SuppressWarnings("unchecked") List<Object> caches =
                        (List<Object>) activityField("cacheRows").get(host);
                files.clear();
                files.add(fileRow2);
                visible.clear();
                visible.add(fileRow2);
                caches.clear();
                caches.add(cache1);
                caches.add(cache2);
                invokePrivate("applyPendingChecked");
                invokePrivate("applyTypeFilter");
                ((BaseAdapter) activityField("largeAdapter").get(host)).notifyDataSetChanged();
                ((BaseAdapter) activityField("cacheAdapter").get(host)).notifyDataSetChanged();
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        assertTrue("Large-file check restored", fileChecked.getBoolean(fileRow2));
        assertTrue("Cache check restored for alpha", cacheChecked.getBoolean(cache1));
        assertFalse("Cache check stays off for beta", cacheChecked.getBoolean(cache2));
    }

    @Test public void typeFilterRestoredAcrossRecreation() throws Exception {
        launchHost();
        instrumentation.runOnMainSync(() -> {
            try {
                @SuppressWarnings("unchecked") Map<String, Long> buckets =
                        (Map<String, Long>) activityField("lastBuckets").get(host);
                buckets.clear();
                buckets.put("Images", 3000L);
                buckets.put("Videos", 3000L);
                activityField("lastGrand").setLong(host, 6000L);
                activityField("typeFilter").set(host, "Images");
                invokePrivate("rebuildTypeRows");
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        ViewGroup typeBox = getFieldViewGroup("typeBox");
        await("Bucket rows built", () -> typeBox.getChildCount() == 7);
        assertTrue("Images bucket selected before recreation",
                typeBox.getChildAt(0).isSelected());

        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                StorageManagerActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(host::recreate);
            StorageManagerActivity restored = (StorageManagerActivity)
                    instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            assertNotNull("Storage manager recreated", restored);
            host = restored;
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        instrumentation.waitForIdleSync();
        assertEquals("Type filter restored from bundle", "Images",
                activityField("typeFilter").get(host));

        instrumentation.runOnMainSync(() -> {
            try {
                @SuppressWarnings("unchecked") Map<String, Long> buckets =
                        (Map<String, Long>) activityField("lastBuckets").get(host);
                buckets.clear();
                buckets.put("Images", 3000L);
                buckets.put("Videos", 3000L);
                activityField("lastGrand").setLong(host, 6000L);
                invokePrivate("rebuildTypeRows");
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        ViewGroup restoredBox = getFieldViewGroup("typeBox");
        await("Bucket rows rebuilt", () -> restoredBox.getChildCount() == 7);
        assertTrue("Images bucket selected after recreation",
                restoredBox.getChildAt(0).isSelected());
    }

    // ---------- bucket / cache / file rows ----------

    private void assertBucketRows() throws Exception {
        instrumentation.runOnMainSync(() -> {
            try {
                @SuppressWarnings("unchecked") Map<String, Long> buckets =
                        (Map<String, Long>) activityField("lastBuckets").get(host);
                buckets.clear();
                buckets.put("Images", 3000L);
                buckets.put("Videos", 3000L);
                activityField("lastGrand").setLong(host, 6000L);
                activityField("typeFilter").set(host, "Images");
                invokePrivate("rebuildTypeRows");
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        ViewGroup typeBox = getFieldViewGroup("typeBox");
        await("Bucket rows did not rebuild", () -> typeBox.getChildCount() == 7);
        View imagesRow = typeBox.getChildAt(0);
        scrollIntoView(imagesRow);
        awaitDisplayed(imagesRow);
        instrumentation.runOnMainSync(() -> {
            TextView label = (TextView) ((ViewGroup) imagesRow).getChildAt(0);
            String expected = context.getString(R.string.storage_type_images) + "  "
                    + FileSize.getHumanReadableFileSize(3000L) + "  50%";
            assertEquals("Selected bucket label text", expected, label.getText().toString());
            assertEquals("Selected bucket label is bold", Typeface.BOLD, label.getTypeface().getStyle());
            assertEquals("Selected bucket label uses the primary color",
                    MaterialColors.getColor(host, android.R.attr.colorPrimary, Color.BLUE),
                    label.getCurrentTextColor());
            assertTrue("Selected bucket row reports selected state", imagesRow.isSelected());
            assertTrue("Bucket row meets the 48dp target height", imagesRow.getHeight() >= dp(48));
            assertTrue("Bucket row minimum height is 48dp", imagesRow.getMinimumHeight() >= dp(48));
            assertEquals("Bucket row accessible description is its label", expected,
                    String.valueOf(imagesRow.getContentDescription()));
        });
        clickOnMain(imagesRow);
        await("Bucket rows did not rebuild after toggle", () -> typeBox.getChildCount() == 7);
        instrumentation.runOnMainSync(() -> {
            try {
                assertNull("Toggling the selected bucket clears the filter",
                        activityField("typeFilter").get(host));
                View row = typeBox.getChildAt(0);
                TextView label = (TextView) ((ViewGroup) row).getChildAt(0);
                assertFalse("Cleared bucket row is not selected", row.isSelected());
                assertEquals("Cleared bucket label is not bold", Typeface.NORMAL, label.getTypeface().getStyle());
                assertEquals("Cleared bucket label uses the on-surface color",
                        MaterialColors.getColor(host, com.google.android.material.R.attr.colorOnSurface, Color.BLACK),
                        label.getCurrentTextColor());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    private List<Object> installCacheRows() throws Exception {
        Class<?> rowClass = Class.forName(StorageManagerActivity.class.getName() + "$CacheRow");
        Constructor<?> constructor = rowClass.getDeclaredConstructor(String.class, String.class, long.class);
        constructor.setAccessible(true);
        Field checkedField = rowClass.getDeclaredField("checked");
        checkedField.setAccessible(true);
        Object first = constructor.newInstance("com.example.alpha", "Alpha App", 2048L);
        Object second = constructor.newInstance("com.example.beta", "Beta App", 1024L);
        checkedField.setBoolean(first, true);
        checkedField.setBoolean(second, false);
        instrumentation.runOnMainSync(() -> {
            try {
                @SuppressWarnings("unchecked") List<Object> rows =
                        (List<Object>) activityField("cacheRows").get(host);
                rows.clear();
                rows.add(first);
                rows.add(second);
                ((BaseAdapter) activityField("cacheAdapter").get(host)).notifyDataSetChanged();
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        return List.of(first, second);
    }

    private void assertCacheRow(Object rowObject, boolean expectedChecked) throws Exception {
        ListView cacheList = getFieldListView("cacheList");
        int position = expectedChecked ? 0 : 1;
        scrollIntoView(cacheList);
        await("Cache row did not lay out", () -> {
            View row = cacheList.getChildAt(position - cacheList.getFirstVisiblePosition());
            return row != null && row.isLaidOut() && !row.isLayoutRequested();
        });
        instrumentation.runOnMainSync(() -> {
            View row = cacheList.getChildAt(position - cacheList.getFirstVisiblePosition());
            assertNotNull("Cache row view present", row);
            assertTrue("Cache row meets the 48dp target height", row.getHeight() >= dp(48));
            assertTrue("Cache row minimum height is 48dp", row.getMinimumHeight() >= dp(48));
            MaterialCheckBox box = (MaterialCheckBox) ((ViewGroup) row).getChildAt(0);
            assertEquals("Cache checkbox reflects row selection", expectedChecked, box.isChecked());
            assertTrue("Cache checkbox meets the 48dp target height", box.getMinimumHeight() >= dp(48));
            LinearLayout text = (LinearLayout) ((ViewGroup) row).getChildAt(1);
            TextView name = (TextView) text.getChildAt(0);
            TextView sub = (TextView) text.getChildAt(1);
            assertEquals("Cache checkbox accessible label is the app label",
                    expectedChecked ? "Alpha App" : "Beta App", String.valueOf(box.getContentDescription()));
            assertEquals("Cache name color is on-surface",
                    MaterialColors.getColor(host, com.google.android.material.R.attr.colorOnSurface, Color.BLACK),
                    name.getCurrentTextColor());
            assertEquals("Cache sub color is the variant color",
                    MaterialColors.getColor(host, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY),
                    sub.getCurrentTextColor());
            assertEquals("Cache name text", expectedChecked ? "Alpha App" : "Beta App", name.getText().toString());
            assertEquals("Cache sub text",
                    (expectedChecked ? "com.example.alpha" : "com.example.beta") + "  "
                            + FileSize.getHumanReadableFileSize(expectedChecked ? 2048L : 1024L),
                    sub.getText().toString());
        });
        if (expectedChecked) {
            // Real item click toggles selection without any clearing action.
            instrumentation.runOnMainSync(() -> {
                View row = cacheList.getChildAt(0);
                assertTrue("Cache item click handled",
                        cacheList.performItemClick(row, 0, cacheList.getAdapter().getItemId(0)));
            });
            instrumentation.waitForIdleSync();
            instrumentation.runOnMainSync(() -> {
                try {
                    Field checkedField = rowObject.getClass().getDeclaredField("checked");
                    checkedField.setAccessible(true);
                    assertFalse("Item click unchecks the cache row", checkedField.getBoolean(rowObject));
                    checkedField.setBoolean(rowObject, true);
                    ((BaseAdapter) activityField("cacheAdapter").get(host)).notifyDataSetChanged();
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            });
            instrumentation.waitForIdleSync();
        }
    }

    private void assertFileRow() throws Exception {
        File fixture = new File(fixtureDirectory, "page-fixture.bin");
        ownedFiles.add(fixture);
        byte[] contents = new byte[2048];
        try (FileOutputStream output = new FileOutputStream(fixture)) {
            output.write(contents);
        }
        Class<?> rowClass = Class.forName(StorageManagerActivity.class.getName() + "$FileRow");
        Constructor<?> constructor = rowClass.getDeclaredConstructor(File.class, long.class, String.class);
        constructor.setAccessible(true);
        Object rowObject = constructor.newInstance(fixture, 2048L, "Other");
        Field checkedField = rowClass.getDeclaredField("checked");
        checkedField.setAccessible(true);
        checkedField.setBoolean(rowObject, true);
        instrumentation.runOnMainSync(() -> {
            try {
                @SuppressWarnings("unchecked") List<Object> files =
                        (List<Object>) activityField("largeFiles").get(host);
                @SuppressWarnings("unchecked") List<Object> visible =
                        (List<Object>) activityField("largeVisible").get(host);
                files.clear();
                files.add(rowObject);
                visible.clear();
                visible.add(rowObject);
                ListView list = (ListView) activityField("largeList").get(host);
                list.setVisibility(View.VISIBLE);
                ((BaseAdapter) list.getAdapter()).notifyDataSetChanged();
                View deleteButton = (View) activityField("deleteSelectedBtn").get(host);
                deleteButton.setVisibility(View.VISIBLE);
                invokePrivate("updateDeleteSelectedBtn");
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        ListView largeList = getFieldListView("largeList");
        scrollIntoView(largeList);
        await("File row did not lay out", () -> {
            View row = largeList.getChildAt(0);
            return row != null && row.isLaidOut() && !row.isLayoutRequested() && row.isShown();
        });
        instrumentation.runOnMainSync(() -> {
            try {
                View card = largeList.getChildAt(0);
                LinearLayout line = (LinearLayout) ((ViewGroup) card).getChildAt(0);
                ImageView thumb = (ImageView) line.getChildAt(0);
                LinearLayout text = (LinearLayout) line.getChildAt(1);
                TextView name = (TextView) text.getChildAt(0);
                TextView path = (TextView) text.getChildAt(1);
                MaterialCheckBox box = (MaterialCheckBox) line.getChildAt(2);
                assertEquals("Thumbnail accessible description is the file name", "page-fixture.bin",
                        String.valueOf(thumb.getContentDescription()));
                assertEquals("File row name text", "page-fixture.bin  "
                        + FileSize.getHumanReadableFileSize(2048L), name.getText().toString());
                assertEquals("File row name is bold", Typeface.BOLD, name.getTypeface().getStyle());
                assertEquals("File row path text", fixture.getAbsolutePath(), path.getText().toString());
                assertEquals("File row name color is on-surface",
                        MaterialColors.getColor(host, com.google.android.material.R.attr.colorOnSurface, Color.BLACK),
                        name.getCurrentTextColor());
                assertEquals("File row path color is the variant color",
                        MaterialColors.getColor(host, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY),
                        path.getCurrentTextColor());
                assertTrue("File checkbox reflects selection", box.isChecked());
                assertEquals("File checkbox accessible label is the file name", "page-fixture.bin",
                        String.valueOf(box.getContentDescription()));
                assertTrue("File checkbox meets the 48dp target height", box.getMinimumHeight() >= dp(48));

                box.performClick();
                assertFalse("Unchecking the file row clears its checked state",
                        checkedField.getBoolean(rowObject));
                assertFalse("File checkbox itself reflects the toggle", box.isChecked());
                View deleteButton = (View) activityField("deleteSelectedBtn").get(host);
                assertFalse("Delete Selected disables at zero visible selection", deleteButton.isEnabled());
                box.performClick();
                assertTrue("Re-checking the file row restores its checked state",
                        checkedField.getBoolean(rowObject));
                assertTrue("Delete Selected re-enables", deleteButton.isEnabled());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    // ---------- dialogs ----------

    private void assertDialogTexts(View dialog, String expectedTitle, String expectedMessage,
                                   String expectedPositive) {
        instrumentation.runOnMainSync(() -> {
            TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            TextView message = dialog.findViewById(android.R.id.message);
            TextView positive = dialog.findViewById(android.R.id.button1);
            TextView negative = dialog.findViewById(android.R.id.button2);
            assertNotNull("Dialog title present", title);
            assertNotNull("Dialog message present", message);
            assertNotNull("Dialog positive action present", positive);
            assertNotNull("Dialog negative action present", negative);
            assertEquals("Exact dialog title", expectedTitle, title.getText().toString());
            assertEquals("Exact dialog message", expectedMessage, message.getText().toString());
            assertEquals("Exact positive action", expectedPositive, positive.getText().toString());
            assertEquals("Negative action remains Cancel",
                    host.getString(android.R.string.cancel), negative.getText().toString());
            assertTrue("Actions share a button bar", positive.getParent() instanceof LinearLayout);
            assertEquals("Actions share the same button bar", positive.getParent(), negative.getParent());
            assertEquals("Dialog helper keeps actions horizontal", LinearLayout.HORIZONTAL,
                    ((LinearLayout) positive.getParent()).getOrientation());
            assertTargetFits(positive, "positive");
            assertTargetFits(negative, "negative");
            for (TextView text : new TextView[]{title, message, positive, negative}) {
                assertNotNull("Dialog text typeface present", text.getTypeface());
                assertNotNull("Dialog text layout present", text.getLayout());
                for (int line = 0; line < text.getLineCount(); line++) {
                    assertEquals("Dialog text is not ellipsized", 0, text.getLayout().getEllipsisCount(line));
                }
            }
        });
    }

    private void assertTargetFits(View target, String name) {
        assertTrue("Action target is at least 48dp wide: " + name, target.getWidth() >= dp(48));
        assertTrue("Action target is at least 48dp high: " + name, target.getHeight() >= dp(48));
        assertTrue("Action is visible: " + name, target.getVisibility() == View.VISIBLE && target.isShown());
    }

    private void clickButton(View dialog, int id) throws InterruptedException {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Dialog button present", button);
            assertTrue("Dialog button handled", button.performClick());
        });
        await("Dialog did not dismiss", () -> !dialog.isAttachedToWindow() || !dialog.isShown());
    }

    // ---------- exposed select ----------

    private MaterialAutoCompleteTextView modeInput() throws Exception {
        AtomicReference<MaterialAutoCompleteTextView> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                TextInputLayout field = (TextInputLayout) activityField("clearModeField").get(host);
                ref.set((MaterialAutoCompleteTextView) field.getEditText());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        assertNotNull("Clear-mode input present", ref.get());
        return ref.get();
    }

    /** Uses the real exposed-dropdown window and a laid-out option, including on reopen. */
    private void choose(MaterialAutoCompleteTextView input, int position) throws Exception {
        String[] entries = {context.getString(R.string.storage_mode_root),
                context.getString(R.string.storage_mode_accessibility)};
        instrumentation.runOnMainSync(() -> {
            input.requestFocus();
            input.requestRectangleOnScreen(new Rect(0, 0, input.getWidth(), input.getHeight()), true);
        });
        scrollIntoView(input);
        instrumentation.runOnMainSync(() -> {
            input.requestFocus();
            input.requestRectangleOnScreen(new Rect(0, 0, input.getWidth(), input.getHeight()), true);
            assertTrue("Clear-mode dropdown opens", input.performClick());
        });
        AtomicReference<ListView> found = new AtomicReference<>();
        await("Clear-mode dropdown did not appear", () -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                for (ListView list : all(root, ListView.class)) {
                    if (!list.isShown() || list.getAdapter() == null || list.getAdapter().getCount() != entries.length) continue;
                    boolean matches = true;
                    for (int i = 0; i < entries.length; i++) matches &= entries[i].equals(list.getAdapter().getItem(i).toString());
                    if (matches) {
                        found.set(list);
                        return true;
                    }
                }
            }
            return false;
        });
        instrumentation.runOnMainSync(() -> found.get().setSelection(position));
        await("Clear-mode option did not lay out", () -> {
            ListView list = found.get();
            View row = list.getChildAt(position - list.getFirstVisiblePosition());
            return row != null && row.isLaidOut() && !row.isLayoutRequested();
        });
        instrumentation.runOnMainSync(() -> {
            ListView list = found.get();
            View row = list.getChildAt(position - list.getFirstVisiblePosition());
            assertTrue("Clear-mode option selected",
                    list.performItemClick(row, position, list.getAdapter().getItemId(position)));
            assertEquals("Displayed selection follows choice", entries[position], input.getText().toString());
        });
        instrumentation.waitForIdleSync();
    }

    // ---------- harness ----------

    private void configureAppearance(String theme, boolean customFont, int clearMode) throws InterruptedException {
        finishHost();
        SharedPreferences.Editor edit = prefs.edit()
                .putString(ThemeRegistry.PREF_KEY, theme)
                .remove(ThemeRegistry.ACCENT_PREF_KEY)
                .remove(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY)
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .putString("working_mode", "non_root")
                .putInt("cache_clear_mode", clearMode);
        if (customFont) edit.putString(AppFont.PREF_KEY, fontFile.getAbsolutePath());
        else edit.remove(AppFont.PREF_KEY);
        assertTrue("Appearance and non-root startup preferences saved", edit.commit());
        instrumentation.runOnMainSync(() -> {
            AppFont.invalidate();
            ThemeRegistry.reload(context);
        });
    }

    private void launchHost() throws InterruptedException {
        assertTrue("Only the isolated regression package is used",
                context.getPackageName().endsWith(".editorregression"));
        host = (StorageManagerActivity) instrumentation.startActivitySync(new Intent(context,
                        StorageManagerActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        await("StorageManager host did not become foreground", () -> !host.isDestroyed() && host.hasWindowFocus());
    }

    private void finishHost() throws InterruptedException {
        StorageManagerActivity closing = host;
        if (closing == null) return;
        if (!closing.isDestroyed()) {
            instrumentation.runOnMainSync(() -> {
                dismissOwnedDialogs(closing);
                closing.finishAndRemoveTask();
            });
            await("StorageManager host did not finish", closing::isDestroyed);
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private void dismissOwnedDialogs(StorageManagerActivity closing) {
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

    private View requireDialog(String title) throws InterruptedException {
        AtomicReference<View> found = new AtomicReference<>();
        AtomicReference<List<Rect>> previousBounds = new AtomicReference<>();
        long[] stableSince = {0};
        await("Dialog did not settle: " + title, () -> {
            View root = findDialog(title);
            if (root == null || !root.hasWindowFocus() || !root.isLaidOut() || root.isLayoutRequested()) {
                previousBounds.set(null);
                stableSince[0] = 0;
                return false;
            }
            List<Rect> bounds = new ArrayList<>();
            for (View target : new View[]{
                    root.findViewById(androidx.appcompat.R.id.alertTitle),
                    root.findViewById(android.R.id.message),
                    root.findViewById(android.R.id.button1),
                    root.findViewById(android.R.id.button2)}) {
                Rect visible = new Rect();
                if (target == null || !target.isShown() || !target.isLaidOut() || target.isLayoutRequested()
                        || target.getWidth() <= 0 || target.getHeight() <= 0
                        || !target.getGlobalVisibleRect(visible)
                        || visible.width() != target.getWidth() || visible.height() != target.getHeight()) {
                    previousBounds.set(null);
                    stableSince[0] = 0;
                    return false;
                }
                bounds.add(visible);
            }
            if (!bounds.equals(previousBounds.get())) {
                previousBounds.set(bounds);
                stableSince[0] = SystemClock.uptimeMillis();
                return false;
            }
            if (SystemClock.uptimeMillis() - stableSince[0] < 150) return false;
            found.set(root);
            return true;
        });
        return found.get();
    }

    private View findDialog(String title) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || !root.isShown()) continue;
            TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
            if (candidate != null && title.contentEquals(candidate.getText())) return root;
        }
        return null;
    }

    private View findAnyOwnedDialog() {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || root == host.getWindow().peekDecorView() || !root.isShown()) continue;
            if (root.findViewById(androidx.appcompat.R.id.alertTitle) != null) return root;
        }
        return null;
    }

    private View awaitButton(String text) throws InterruptedException {
        AtomicReference<View> found = new AtomicReference<>();
        await("Button did not appear: " + text, () -> {
            View button = findButtonByText(text);
            if (button == null) return false;
            found.set(button);
            return true;
        });
        return found.get();
    }

    private View findButtonByText(String text) {
        for (MaterialButton button : all(host.getWindow().getDecorView(), MaterialButton.class)) {
            if (text.contentEquals(button.getText())) return button;
        }
        return null;
    }

    private TextView findTextView(String text) {
        for (TextView candidate : all(host.getWindow().getDecorView(), TextView.class)) {
            if (text.contentEquals(candidate.getText())) return candidate;
        }
        return null;
    }

    private static View findAncestor(View view, String className) {
        View current = view;
        while (current != null) {
            if (className.equals(current.getClass().getName())) return current;
            if (current.getParent() instanceof View parent) current = parent;
            else return null;
        }
        return null;
    }

    private void scrollIntoView(View target) throws InterruptedException {
        instrumentation.runOnMainSync(() -> {
            ScrollView scroll = null;
            View current = target;
            int top = 0;
            while (current != null && !(current instanceof ScrollView)) {
                top += current.getTop();
                if (current.getParent() instanceof ScrollView parentScroll) {
                    scroll = parentScroll;
                    break;
                }
                current = current.getParent() instanceof View parent ? parent : null;
            }
            if (scroll != null) scroll.scrollTo(0, Math.max(0, top - dp(8)));
        });
        instrumentation.waitForIdleSync();
    }

    private void awaitDisplayed(View target) throws InterruptedException {
        await("View did not become fully visible", () -> {
            Rect visible = new Rect();
            return target.isShown() && target.isLaidOut() && !target.isLayoutRequested()
                    && target.getGlobalVisibleRect(visible)
                    && visible.width() == target.getWidth() && visible.height() == target.getHeight();
        });
    }

    private void clickOnMain(View view) {
        instrumentation.runOnMainSync(() -> assertTrue("Click handled", view.performClick()));
        instrumentation.waitForIdleSync();
    }

    private int dp(int value) {
        return Math.round(value * host.getResources().getDisplayMetrics().density);
    }

    private void await(String description, BooleanSupplier condition) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + 15_000;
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

    private static Field activityField(String name) throws NoSuchFieldException {
        Field field = StorageManagerActivity.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private ViewGroup getFieldViewGroup(String name) throws Exception {
        AtomicReference<ViewGroup> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                ref.set((ViewGroup) activityField(name).get(host));
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        return ref.get();
    }

    private ListView getFieldListView(String name) throws Exception {
        AtomicReference<ListView> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                ref.set((ListView) activityField(name).get(host));
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        return ref.get();
    }

    private void invokePrivate(String name) {
        try {
            java.lang.reflect.Method method = StorageManagerActivity.class.getDeclaredMethod(name);
            method.setAccessible(true);
            method.invoke(host);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Cannot invoke " + name, e);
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

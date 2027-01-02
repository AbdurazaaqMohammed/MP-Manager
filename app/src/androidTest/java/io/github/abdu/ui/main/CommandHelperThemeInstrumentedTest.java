package io.github.abdu.ui.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleCallback;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.divider.MaterialDivider;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.files.BottomBarButtonCatalog;
import io.github.abdu.feature.text.ProfileManager;
import io.github.abdu.feature.text.ProfileManager.Profile;
import io.github.abdu.plugins.themes.ThemePacks;
import io.github.abdu.ui.common.theme.BuiltInThemes;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdu.ui.main.CommandHelper;
import io.github.abdu.ui.main.CommandHelperSettingsDialog;

/** Real MainActivity dialogs and displayed dropdown rows; never starts a Termux command. */
@SdkSuppress(minSdkVersion = 30)
public class CommandHelperThemeInstrumentedTest {
    private static final List<String> PATHS = List.of(
            "/sdcard/Download/A' sample.apk", "/sdcard/Download/notes.txt");
    // Duplicate display names deliberately verify that selection remains index based.
    private static final List<Profile> PROFILES = List.of(
            new Profile("Inspect", "inspect %FPATH% --name %NAME% --ext %EXT%"),
            new Profile("Raw path", "raw %FILE% | %FNAME%"),
            new Profile("Inspect", "archive %NAME%.%EXT% <- %FPATH%"));
    private static final String[][] OUTPUTS = {
            {"inspect '/sdcard/Download/A'\\'' sample.apk' --name A' sample --ext apk",
                    "inspect '/sdcard/Download/notes.txt' --name notes --ext txt"},
            {"raw /sdcard/Download/A' sample.apk | A' sample.apk",
                    "raw /sdcard/Download/notes.txt | notes.txt"},
            {"archive A' sample.apk <- '/sdcard/Download/A'\\'' sample.apk'",
                    "archive notes.txt <- '/sdcard/Download/notes.txt'"}
    };
    private static final String SENTINEL = "command helper clipboard sentinel";
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity activity;
    private File hostDirectory;
    private Map<String, ?> defaultsBefore;
    private Map<String, ?> packsBefore;
    private Map<String, ?> profilesBefore;
    private ClipData clipboardBefore;
    private boolean clipboardCaptured;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        defaultsBefore = new HashMap<>(defaults().getAll());
        packsBefore = new HashMap<>(packPrefs().getAll());
        profilesBefore = new HashMap<>(profilePrefs().getAll());
        hostDirectory = new File(context.getCacheDir(), "command_helper_host");
        assertTrue(hostDirectory.isDirectory() || hostDirectory.mkdirs());
        // Keep MainActivity's storage permission screen from obscuring this isolated host.
        try (ParcelFileDescriptor.AutoCloseInputStream stream = new ParcelFileDescriptor.AutoCloseInputStream(
                instrumentation.getUiAutomation().executeShellCommand("appops set "
                        + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow"))) {
            byte[] buffer = new byte[256];
            while (stream.read(buffer) != -1) { /* wait for the permission command */ }
        }
        instrumentation.runOnMainSync(() -> {
            ThemePacks.deactivate(context);
            assertTrue(defaults().edit().remove(ThemeRegistry.ACCENT_PREF_KEY)
                    .remove(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY).remove(AppFont.PREF_KEY)
                    .putString("working_mode", "non_root").putString("su_command", "")
                    .putString("home1", hostDirectory.getAbsolutePath())
                    .putString("home2", hostDirectory.getAbsolutePath())
                    .putBoolean("auto_copy", false).putInt("last_profile_idx", 0).commit());
            AppFont.invalidate();
            new ProfileManager(context).saveProfiles(PROFILES);
            BottomBarButtonCatalog.markLegacyResetPromptHandled(context);
        });
    }

    @After public void tearDown() throws Exception {
        try {
            closeHost();
        } finally {
            if (defaultsBefore != null) {
                restore(defaults(), defaultsBefore);
                restore(packPrefs(), packsBefore);
                restore(profilePrefs(), profilesBefore);
                ThemePacks.invalidateCachedSnapshot();
                instrumentation.runOnMainSync(() -> {
                    AppFont.invalidate();
                    ThemeRegistry.reload(context);
                    if (clipboardCaptured) {
                        if (clipboardBefore != null) clipboard().setPrimaryClip(clipboardBefore);
                        else clipboard().clearPrimaryClip();
                    }
                });
            }
        }
    }

    @Test public void singleSelectionPersistsClampedIndexAndPreservesCopyContracts() throws Exception {
        assertTrue(defaults().edit().putInt("last_profile_idx", 99).commit());
        openHost(BuiltInThemes.LIGHT_ID);
        showSingle();
        assertCommands(OUTPUTS[2][0]);
        assertEquals("Initial clamped selection is persisted", 2, savedIndex());
        assertClipboard(SENTINEL);
        choose(0, 0);
        assertCommands(OUTPUTS[0][0]);
        assertEquals(0, savedIndex());
        choose(0, 2);
        assertCommands(OUTPUTS[2][0]);
        assertEquals("Duplicate names still identify distinct indices", 2, savedIndex());
        click(button(mainRoot(), context.getString(android.R.string.copy)));
        assertClipboard(OUTPUTS[2][0]);
        cancelMain(false);

        assertTrue(defaults().edit().putInt("last_profile_idx", -5)
                .putBoolean("auto_copy", true).commit());
        seedClipboard();
        showSingle();
        assertCommands(OUTPUTS[0][0]);
        assertEquals("Negative saved indices clamp and persist", 0, savedIndex());
        assertClipboard(OUTPUTS[0][0]);
        choose(0, 1);
        assertCommands(OUTPUTS[1][0]);
        assertClipboard(OUTPUTS[0][0]);
        cancelMain(true);
        showSingle();
        assertCommands(OUTPUTS[1][0]);
        assertClipboard(OUTPUTS[1][0]);
        cancelMain(false);
    }

    @Test public void multipleFilesKeepSharedIndividualOutputsAndCopyAllOrder() throws Exception {
        openHost(BuiltInThemes.LIGHT_ID);
        for (boolean shared : new boolean[]{true, false}) {
            assertTrue(defaults().edit().putBoolean("auto_copy", true)
                    .putInt("last_profile_idx", 0).commit());
            seedClipboard();
            showMultiple(shared);
            assertCommands(OUTPUTS[0][0], OUTPUTS[0][1]);
            assertClipboard(OUTPUTS[0][0]);
            instrumentation.runOnMainSync(() -> {
                assertEquals(shared ? 1 : 2, selects().size());
                assertNotNull(text(mainRoot(), "1. A' sample.apk"));
                assertNotNull(text(mainRoot(), "2. notes.txt"));
            });
            choose(0, 1);
            if (shared) assertCommands(OUTPUTS[1][0], OUTPUTS[1][1]);
            else assertCommands(OUTPUTS[1][0], OUTPUTS[0][1]);
            choose(shared ? 0 : 1, 2);
            String first = shared ? OUTPUTS[2][0] : OUTPUTS[1][0];
            assertCommands(first, OUTPUTS[2][1]);
            assertEquals(2, savedIndex());
            assertClipboard(OUTPUTS[0][0]);
            click(button(mainRoot(), context.getString(android.R.string.copy) + " #2"));
            assertClipboard(OUTPUTS[2][1]);
            click(button(mainRoot(), context.getString(R.string.copy_all)));
            assertClipboard(first + "\n" + OUTPUTS[2][1]);
            cancelMain(false);
            showSingle();
            assertCommands(OUTPUTS[2][0]);
            cancelMain(false);
        }
    }

    @Test public void manageDismissRefreshesEditedDeletedEmptyAndRestoredProfiles() throws Exception {
        openHost(BuiltInThemes.LIGHT_ID);
        for (boolean shared : new boolean[]{true, false}) {
            instrumentation.runOnMainSync(() -> new ProfileManager(context).saveProfiles(PROFILES));
            assertTrue(defaults().edit().putInt("last_profile_idx", 2).commit());
            showMultiple(shared);
            if (!shared) {
                choose(0, 0);
                choose(1, 2);
            }
            openManager();
            editProfile(2, "Updated", "updated %FPATH%");
            assertCommands(shared ? OUTPUTS[2][0] : OUTPUTS[0][0], OUTPUTS[2][1]);
            closeManager();
            String updatedFirst = "updated '/sdcard/Download/A'\\'' sample.apk'";
            String updatedSecond = "updated '/sdcard/Download/notes.txt'";
            assertCommands(shared ? updatedFirst : OUTPUTS[0][0], updatedSecond);
            // Reopen the refreshed dropdown: it must expose all edited entries.
            choose(shared ? 0 : 1, 2);
            instrumentation.runOnMainSync(() -> assertEquals("Updated",
                    selects().get(shared ? 0 : 1).getText().toString()));

            openManager();
            deleteProfile(2);
            closeManager();
            assertCommands(shared ? OUTPUTS[1][0] : OUTPUTS[0][0], OUTPUTS[1][1]);
            assertEquals("Deletion clamps the persisted index", 1, savedIndex());
            openManager();
            deleteProfile(0);
            closeManager();
            assertCommands(OUTPUTS[1][0], OUTPUTS[1][1]);
            assertEquals(0, savedIndex());

            seedClipboard();
            openManager();
            deleteProfile(0);
            closeManager();
            assertCommands("", "");
            assertEquals(0, savedIndex());
            instrumentation.runOnMainSync(() -> {
                for (MaterialAutoCompleteTextView input : selects()) {
                    assertFalse("Empty-profile selectors are disabled", input.isEnabled());
                    assertEquals(context.getString(R.string.no_profiles), input.getText().toString());
                    assertEquals(0, input.getAdapter().getCount());
                }
                View root = mainRoot();
                for (int i = 0; i < PATHS.size(); i++) {
                    TextView copy = button(root, context.getString(android.R.string.copy) + " #" + (i + 1));
                    assertFalse("Empty-profile output action is disabled: " + describe(copy), copy.isEnabled());
                }
                int termuxActions = 0;
                for (MaterialButton action : all(root, MaterialButton.class)) {
                    if (context.getString(R.string.termux).contentEquals(action.getText())) {
                        termuxActions++;
                        assertFalse("Empty-profile Termux action #" + termuxActions + " is disabled",
                                action.isEnabled());
                    }
                }
                assertEquals("One Termux action per file", PATHS.size(), termuxActions);
                for (int label : new int[]{R.string.copy_all, R.string.run_all_in_termux}) {
                    TextView action = button(root, context.getString(label));
                    assertFalse("Empty-profile output action is disabled: " + describe(action), action.isEnabled());
                }
                assertTrue("Management remains available",
                        button(root, context.getString(R.string.manage_profiles)).isEnabled());
                TextView close = root.findViewById(android.R.id.button2);
                assertNotNull("Close action is present", close);
                assertTrue("Close remains shown", close.isShown());
                assertTrue("Close remains enabled", close.isEnabled());
            });
            assertClipboard(SENTINEL);

            openManager();
            click(button(managerRoot(), context.getString(R.string.add_profile)));
            fillProfile(window(R.string.add_profile), "Restored", "restored %FNAME%");
            assertCommands("", "");
            closeManager();
            assertCommands("restored A' sample.apk", "restored notes.txt");
            assertEquals(0, savedIndex());
            choose(0, 0);
            click(button(mainRoot(), context.getString(R.string.copy_all)));
            assertClipboard("restored A' sample.apk\nrestored notes.txt");
            cancelMain(false);
        }
    }

    @Test public void cancellationEmptyEntryAndMissingTermuxPromptPreserveState() throws Exception {
        openHost(BuiltInThemes.LIGHT_ID);
        assertTrue(defaults().edit().putInt("last_profile_idx", 1).commit());
        String profiles = profilePrefs().getString("profiles_cache", "");
        for (boolean back : new boolean[]{false, true}) {
            instrumentation.runOnMainSync(() -> new CommandHelper(activity)
                    .showCommandHelperDialog(new ArrayList<>(PATHS)));
            settle();
            if (back) instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            else click(window(R.string.multiple_files).findViewById(android.R.id.button2));
            settle();
            instrumentation.runOnMainSync(() -> assertNull(findWindow(R.string.command_helper)));
            assertEquals(1, savedIndex());
            assertClipboard(SENTINEL);
        }
        showSingle();
        if (!termuxInstalled()) {
            click(button(mainRoot(), context.getString(R.string.termux)));
            AtomicReference<View> prompt = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                for (View root : WindowInspector.getGlobalWindowViews()) {
                    if (root.isShown() && text(root, context.getString(R.string.termux_no)) != null) {
                        prompt.set(root);
                    }
                }
                assertNotNull("Missing-Termux prompt is displayed", prompt.get());
                assertNotNull(button(prompt.get(), context.getString(R.string.get_termux)));
            });
            click(prompt.get().findViewById(android.R.id.button2));
            assertCommands(OUTPUTS[1][0]);
            assertClipboard(SENTINEL);
        }
        cancelMain(true);
        assertEquals(profiles, profilePrefs().getString("profiles_cache", ""));
        instrumentation.runOnMainSync(() -> {
            new ProfileManager(context).saveProfiles(List.of());
            new CommandHelper(activity).showCommandHelperDialog(new ArrayList<>(PATHS));
        });
        settle();
        instrumentation.runOnMainSync(() -> assertNotNull(text(window(R.string.no_profiles),
                context.getString(R.string.no_profiles_msg))));
        click(window(R.string.no_profiles).findViewById(android.R.id.button2));
        instrumentation.runOnMainSync(() -> {
            new CommandHelper(activity).showCommandHelperDialog(null);
            new CommandHelper(activity).showCommandHelperDialog(new ArrayList<>());
            assertNull(findWindow(R.string.command_helper));
            assertNull(findWindow(R.string.no_profiles));
        });
        assertEquals(1, savedIndex());
        assertClipboard(SENTINEL);
    }

    @Test public void renderedDialogsAndDropdownAcrossLightDarkBlack() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            openHost(theme);
            assertTrue(defaults().edit().putInt("last_profile_idx", 0).commit());
            showSingle();
            captureAndCheck(theme, "single", mainRoot());
            ListView popup = openDropdown(0);
            captureDropdown(theme, popup);
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            settle();
            assertCommands(OUTPUTS[0][0]);
            assertEquals("Cancelling a dropdown retains the saved selection", 0, savedIndex());
            cancelMain(false);

            instrumentation.runOnMainSync(() -> new CommandHelper(activity)
                    .showCommandHelperDialog(new ArrayList<>(PATHS)));
            settle();
            captureAndCheck(theme, "mode", window(R.string.multiple_files));
            click(window(R.string.multiple_files).findViewById(android.R.id.button1));
            captureAndCheck(theme, "shared", mainRoot());
            cancelMain(false);
            showMultiple(false);
            choose(1, 1);
            captureAndCheck(theme, "individual", mainRoot());
            cancelMain(false);
            closeHost();
        }
    }

    private void openHost(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        activity = (MainActivity) instrumentation.startActivitySync(new Intent(context, MainActivity.class)
                .putExtra("locatePath", hostDirectory.getAbsolutePath())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        settle();
        instrumentation.runOnMainSync(() -> {
            if (!clipboardCaptured) {
                clipboardBefore = clipboard().getPrimaryClip();
                clipboardCaptured = true;
            }
        });
        seedClipboard();
    }

    private void showSingle() throws Exception {
        instrumentation.runOnMainSync(() -> new CommandHelper(activity)
                .showCommandHelperDialog(new ArrayList<>(PATHS.subList(0, 1))));
        settle();
        instrumentation.runOnMainSync(() -> assertNotNull(mainRoot()));
    }

    private void showMultiple(boolean shared) throws Exception {
        instrumentation.runOnMainSync(() -> new CommandHelper(activity)
                .showCommandHelperDialog(new ArrayList<>(PATHS)));
        settle();
        instrumentation.runOnMainSync(() -> {
            View root = window(R.string.multiple_files);
            MaterialCheckBox box = all(root, MaterialCheckBox.class).get(0);
            assertTrue("Each new mode chooser defaults to shared", box.isChecked());
            if (!shared) {
                box.performClick();
                assertFalse(box.isChecked());
            }
        });
        click(window(R.string.multiple_files).findViewById(android.R.id.button1));
        instrumentation.runOnMainSync(() -> assertNotNull(mainRoot()));
    }

    /** Opens the real popup and selects an attached, laid-out row, never a synthetic adapter row. */
    private void choose(int selector, int position) throws Exception {
        ListView popup = openDropdown(selector);
        instrumentation.runOnMainSync(() -> popup.setSelection(position));
        settle();
        instrumentation.runOnMainSync(() -> {
            MaterialAutoCompleteTextView input = selects().get(selector);
            View row = popup.getChildAt(position - popup.getFirstVisiblePosition());
            assertNotNull("Requested dropdown row is laid out", row);
            assertFullyVisible(row);
            assertTrue(popup.performItemClick(row, position, popup.getAdapter().getItemId(position)));
            assertEquals(input.getAdapter().getItem(position).toString(), input.getText().toString());
        });
        settle();
    }

    private ListView openDropdown(int selector) throws Exception {
        AtomicReference<MaterialAutoCompleteTextView> input = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> input.set(selects().get(selector)));
        scrollIntoView((View) input.get().getParent().getParent());
        instrumentation.runOnMainSync(() -> {
            assertTrue(input.get().isEnabled());
            input.get().requestFocus();
            assertTrue(input.get().performClick());
        });
        settle();
        AtomicReference<ListView> popup = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (root == mainRoot()) continue;
                for (ListView list : all(root, ListView.class)) {
                    if (list.isShown() && list.getAdapter() != null
                            && list.getAdapter().getCount() == input.get().getAdapter().getCount()) {
                        popup.set(list);
                    }
                }
            }
            assertNotNull("Displayed profile dropdown is present", popup.get());
            assertEquals("All choices survive reopening", new ProfileManager(context).getProfiles().size(),
                    popup.get().getAdapter().getCount());
        });
        return popup.get();
    }

    private void openManager() throws Exception {
        click(button(mainRoot(), context.getString(R.string.manage_profiles)));
        instrumentation.runOnMainSync(() -> {
            assertNotNull(activity.getSupportFragmentManager().findFragmentByTag("CommandHelperSettings"));
            assertNotNull(managerRoot());
        });
    }

    private void closeManager() throws Exception {
        click(managerRoot().findViewById(android.R.id.button1));
        instrumentation.runOnMainSync(() -> assertNull("Dismissal removes the manager fragment",
                activity.getSupportFragmentManager().findFragmentByTag("CommandHelperSettings")));
    }

    private void editProfile(int index, String name, String command) throws Exception {
        openProfileEditor(index);
        fillProfile(window(R.string.edit_profile), name, command);
    }

    private void openProfileEditor(int index) throws Exception {
        AtomicReference<ListView> list = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            list.set(all(managerRoot(), ListView.class).get(0));
            list.get().setSelection(index);
        });
        settle();
        instrumentation.runOnMainSync(() -> {
            View row = list.get().getChildAt(index - list.get().getFirstVisiblePosition());
            assertNotNull("Manager profile row is laid out", row);
            assertTrue(row.isShown());
            assertTrue(list.get().performItemClick(row, index, list.get().getAdapter().getItemId(index)));
        });
        settle();
    }

    private void fillProfile(View root, String name, String command) throws Exception {
        instrumentation.runOnMainSync(() -> {
            List<EditText> inputs = all(root, EditText.class);
            assertEquals(2, inputs.size());
            inputs.get(0).setText(name);
            inputs.get(1).setText(command);
        });
        click(root.findViewById(android.R.id.button1));
    }

    private void deleteProfile(int index) throws Exception {
        openProfileEditor(index);
        click(window(R.string.edit_profile).findViewById(android.R.id.button3));
        click(window(R.string.delete_profile).findViewById(android.R.id.button1));
    }

    private void cancelMain(boolean back) throws Exception {
        if (back) instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        else click(mainRoot().findViewById(android.R.id.button2));
        settle();
        instrumentation.runOnMainSync(() -> assertNull("Close/Back dismisses the helper",
                findWindow(R.string.command_helper)));
    }

    private void click(View target) throws Exception {
        assertNotNull(target);
        scrollIntoView(target);
        instrumentation.runOnMainSync(() -> assertTrue("Displayed action is clicked: " + describe(target),
                target.performClick()));
        settle();
    }

    private void scrollIntoView(View target) throws Exception {
        instrumentation.runOnMainSync(() -> {
            assertTrue("Control is shown: " + describe(target), target.isShown());
            assertTrue("Control is enabled: " + describe(target), target.isEnabled());
            target.requestRectangleOnScreen(new Rect(0, 0, target.getWidth(), target.getHeight()), true);
        });
        settle();
        instrumentation.runOnMainSync(() -> assertFullyVisible(target));
    }

    private void assertCommands(String... expected) {
        instrumentation.runOnMainSync(() -> {
            List<TextView> commands = commands();
            assertEquals(expected.length, commands.size());
            for (int i = 0; i < expected.length; i++) {
                assertEquals("Generated command for file " + i, expected[i], commands.get(i).getText().toString());
                assertTrue("Commands remain selectable", commands.get(i).isTextSelectable());
                assertEquals("Commands retain monospace", Typeface.MONOSPACE, commands.get(i).getTypeface());
            }
        });
    }

    private void captureAndCheck(String theme, String state, View root) throws Exception {
        instrumentation.runOnMainSync(() -> {
            List<ScrollView> scrolls = all(root, ScrollView.class);
            if (!scrolls.isEmpty()) scrolls.get(0).fullScroll(View.FOCUS_UP);
        });
        settle();
        Bitmap image = capture(theme + "_" + state);
        AtomicReference<Integer> surfaceColor = new AtomicReference<>();
        AtomicReference<List<View>> controls = new AtomicReference<>();
        try {
            instrumentation.runOnMainSync(() -> {
                List<ScrollView> scrolls = all(root, ScrollView.class);
                View content = scrolls.isEmpty() ? all(root, MaterialCheckBox.class).get(0) : scrolls.get(0);
                Rect area = bounds(content);
                int surface = image.getPixel(area.left + 1, area.top + area.height() / 2);
                surfaceColor.set(surface);
                double luminance = ColorUtils.calculateLuminance(surface);
                assertTrue("Dialog surface follows " + theme, BuiltInThemes.LIGHT_ID.equals(theme)
                        ? luminance > 0.5 : luminance < 0.2);
                assertTrue("Platform spinners have been replaced", all(root, Spinner.class).isEmpty());
                if (commandsIn(root).size() > 1) {
                    assertEquals("Files retain their themed separator", 1,
                            all(root, MaterialDivider.class).size());
                }
                List<View> found = new ArrayList<>(all(root, TextInputLayout.class));
                found.addAll(commandsIn(root));
                found.addAll(all(root, MaterialCheckBox.class));
                found.addAll(all(root, MaterialDivider.class));
                controls.set(found);
            });
        } finally {
            image.recycle();
        }
        // Dialog content may legitimately scroll; check each complete field/control
        // in its visible position instead of requiring the whole form in one viewport.
        for (View control : controls.get()) {
            scrollIntoView(control);
            instrumentation.runOnMainSync(() -> {
                TextView label = null;
                if (control instanceof TextInputLayout field) {
                    assertEquals(TextInputLayout.BOX_BACKGROUND_OUTLINE, field.getBoxBackgroundMode());
                    label = field.getEditText();
                } else if (control instanceof TextView text) label = text;
                if (label != null) {
                    assertNoEllipsis(label);
                    assertTrue("Control text contrasts in " + theme + "/" + state,
                            ColorUtils.calculateContrast(label.getCurrentTextColor(), surfaceColor.get()) >= 4.5);
                }
                if (control instanceof MaterialCheckBox) assertTrue(control.getHeight() >= dp(48));
                if (control instanceof MaterialDivider) assertTrue(control.getHeight() > 0);
            });
        }
        // Scroll each content action into view before checking it, so overflow is usable too.
        AtomicReference<List<TextView>> actions = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            List<TextView> found = new ArrayList<>();
            for (MaterialButton action : all(root, MaterialButton.class)) {
                // isShown excludes hidden dialog buttons, while retaining content
                // actions that need to be scrolled into the viewport.
                if (action.isShown()) found.add(action);
            }
            for (int id : new int[]{android.R.id.button1, android.R.id.button2, android.R.id.button3}) {
                TextView action = root.findViewById(id);
                if (action != null && action.isShown() && !found.contains(action)) found.add(action);
            }
            actions.set(found);
        });
        for (TextView action : actions.get()) {
            scrollIntoView(action);
            instrumentation.runOnMainSync(() -> {
                assertTrue("Action retains a 48dp target: " + describe(action), action.getHeight() >= dp(48));
                assertNoEllipsis(action);
            });
        }
        if ("shared".equals(state) || "individual".equals(state)) {
            Bitmap footer = capture(theme + "_" + state + "_actions");
            footer.recycle();
        }
    }

    private void captureDropdown(String theme, ListView popup) throws Exception {
        Bitmap image = capture(theme + "_dropdown");
        try {
            instrumentation.runOnMainSync(() -> {
                assertEquals(PROFILES.size(), popup.getAdapter().getCount());
                for (int i = 0; i < popup.getChildCount(); i++) {
                    View row = popup.getChildAt(i);
                    TextView label = all(row, TextView.class).get(0);
                    assertFullyVisible(row);
                    assertNoEllipsis(label);
                    assertTrue("Dropdown rows have usable targets", row.getHeight() >= dp(48));
                    Rect area = bounds(row);
                    int surface = image.getPixel(area.right - 2, area.top + area.height() / 2);
                    assertTrue("Dropdown labels contrast with their rendered surface",
                            ColorUtils.calculateContrast(label.getCurrentTextColor(), surface) >= 4.5);
                }
            });
        } finally {
            image.recycle();
        }
    }

    private Bitmap capture(String name) throws Exception {
        settle();
        float windowScale = android.provider.Settings.Global.getFloat(context.getContentResolver(),
                android.provider.Settings.Global.WINDOW_ANIMATION_SCALE, 1f);
        float transitionScale = android.provider.Settings.Global.getFloat(context.getContentResolver(),
                android.provider.Settings.Global.TRANSITION_ANIMATION_SCALE, 1f);
        android.os.SystemClock.sleep(Math.min(2000,
                Math.max(0, Math.round(400 * Math.max(windowScale, transitionScale)))));
        Bitmap image = instrumentation.getUiAutomation().takeScreenshot();
        assertNotNull(image);
        File directory = new File(context.getExternalFilesDir(null), "command_helper");
        assertTrue(directory.isDirectory() || directory.mkdirs());
        try (FileOutputStream output = new FileOutputStream(new File(directory, name + ".png"))) {
            assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, output));
        }
        return image;
    }

    private View mainRoot() { return window(R.string.command_helper); }
    private View managerRoot() { return window(R.string.settings); }

    private View window(int title) {
        AtomicReference<View> found = new AtomicReference<>();
        if (Looper.myLooper() == Looper.getMainLooper()) found.set(findWindow(title));
        else instrumentation.runOnMainSync(() -> found.set(findWindow(title)));
        assertNotNull("Dialog window for " + context.getString(title), found.get());
        return found.get();
    }

    private View findWindow(int title) {
        View found = null;
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (activity != null && root == activity.getWindow().getDecorView()) continue;
            if (root.isShown() && root.isAttachedToWindow()
                    && root.findViewById(android.R.id.button1) != null
                    && text(root, context.getString(title)) != null) found = root;
        }
        return found;
    }

    private List<MaterialAutoCompleteTextView> selects() {
        return all(mainRoot(), MaterialAutoCompleteTextView.class);
    }

    private List<TextView> commands() { return commandsIn(mainRoot()); }

    private static List<TextView> commandsIn(View root) {
        List<TextView> found = new ArrayList<>();
        for (TextView view : all(root, TextView.class)) {
            if (!(view instanceof EditText) && view.isTextSelectable()) found.add(view);
        }
        return found;
    }

    private boolean termuxInstalled() {
        try {
            context.getPackageManager().getPackageInfo("com.termux", PackageManager.GET_ACTIVITIES);
            return true;
        } catch (PackageManager.NameNotFoundException ignored) {
            return false;
        }
    }

    private int savedIndex() { return defaults().getInt("last_profile_idx", -1); }
    private int dp(int value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }
    private SharedPreferences defaults() { return PreferenceManager.getDefaultSharedPreferences(context); }
    private SharedPreferences packPrefs() { return context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE); }
    private SharedPreferences profilePrefs() { return context.getSharedPreferences("command_helper", Context.MODE_PRIVATE); }
    private ClipboardManager clipboard() { return (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE); }

    private void seedClipboard() {
        instrumentation.runOnMainSync(() -> clipboard().setPrimaryClip(ClipData.newPlainText("test", SENTINEL)));
    }

    private void assertClipboard(String expected) {
        instrumentation.runOnMainSync(() -> {
            assertNotNull(clipboard().getPrimaryClip());
            assertEquals(expected, clipboard().getPrimaryClip().getItemAt(0).coerceToText(context).toString());
        });
    }

    private void settle() throws Exception {
        instrumentation.waitForIdleSync();
        if (activity == null) return;
        CountDownLatch frames = new CountDownLatch(1);
        instrumentation.runOnMainSync(() -> activity.getWindow().getDecorView()
                .postOnAnimation(() -> activity.getWindow().getDecorView().postOnAnimation(frames::countDown)));
        assertTrue("Host frames settle", frames.await(5, TimeUnit.SECONDS));
        instrumentation.getUiAutomation().waitForIdle(300, 5000);
    }

    private void closeHost() throws Exception {
        if (activity == null) return;
        Activity closing = activity;
        CountDownLatch destroyed = new CountDownLatch(1);
        ActivityLifecycleCallback callback = (changed, stage) -> {
            if (changed == closing && stage == Stage.DESTROYED) destroyed.countDown();
        };
        instrumentation.runOnMainSync(() -> {
            ActivityLifecycleMonitorRegistry.getInstance().addLifecycleCallback(callback);
            CommandHelperSettingsDialog manager = (CommandHelperSettingsDialog) activity
                    .getSupportFragmentManager().findFragmentByTag("CommandHelperSettings");
            if (manager != null) {
                manager.dismissAllowingStateLoss();
                activity.getSupportFragmentManager().executePendingTransactions();
            }
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (root == closing.getWindow().getDecorView()) continue;
                View cancel = root.findViewById(android.R.id.button2);
                if (cancel != null && cancel.isShown()) cancel.performClick();
            }
            if (closing.isDestroyed()) destroyed.countDown();
            else if (!closing.isFinishing()) closing.finish();
        });
        try {
            assertTrue("Host is destroyed before restoring preferences", destroyed.await(10, TimeUnit.SECONDS));
            instrumentation.waitForIdleSync();
            activity = null;
        } finally {
            instrumentation.runOnMainSync(() -> ActivityLifecycleMonitorRegistry.getInstance()
                    .removeLifecycleCallback(callback));
        }
    }

    private static void assertFullyVisible(View view) {
        Rect visible = new Rect();
        assertTrue("Control is on screen: " + describe(view), view.getGlobalVisibleRect(visible));
        assertEquals("Control fits horizontally: " + describe(view), view.getWidth(), visible.width());
        assertEquals("Control fits vertically: " + describe(view), view.getHeight(), visible.height());
    }

    private static void assertNoEllipsis(TextView view) {
        assertNotNull("Text is laid out", view.getLayout());
        for (int i = 0; i < view.getLineCount(); i++) {
            assertEquals("Control text fits: " + describe(view), 0, view.getLayout().getEllipsisCount(i));
        }
    }

    private static String describe(View view) {
        CharSequence label = view instanceof TextView text ? text.getText()
                : view instanceof TextInputLayout field ? field.getHint() : view.getContentDescription();
        return view.getClass().getSimpleName() + " [" + label + ", id=" + view.getId() + "]";
    }

    private static Rect bounds(View view) {
        int[] location = new int[2];
        view.getLocationOnScreen(location);
        return new Rect(location[0], location[1], location[0] + view.getWidth(), location[1] + view.getHeight());
    }

    private static TextView button(View root, String value) {
        TextView result = text(root, value);
        assertNotNull("Action " + value, result);
        return result;
    }

    private static TextView text(View root, String value) {
        for (TextView candidate : all(root, TextView.class)) {
            if (value.contentEquals(candidate.getText())) return candidate;
        }
        return null;
    }

    private static <T extends View> List<T> all(View view, Class<T> type) {
        List<T> matches = new ArrayList<>();
        if (type.isInstance(view)) matches.add(type.cast(view));
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) matches.addAll(all(group.getChildAt(i), type));
        }
        return matches;
    }

    @SuppressWarnings("unchecked")
    private static void restore(SharedPreferences preferences, Map<String, ?> values) {
        SharedPreferences.Editor editor = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : values.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if (value instanceof String) editor.putString(key, (String) value);
            else if (value instanceof Integer) editor.putInt(key, (Integer) value);
            else if (value instanceof Long) editor.putLong(key, (Long) value);
            else if (value instanceof Float) editor.putFloat(key, (Float) value);
            else if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
            else if (value instanceof Set) editor.putStringSet(key, new HashSet<>((Set<String>) value));
        }
        assertTrue("Preferences restored", editor.commit());
    }
}

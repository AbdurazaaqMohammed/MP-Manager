package io.github.abdurazaaqmohammed.ui.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.ListView;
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
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.files.BottomBarButtonCatalog;
import io.github.abdurazaaqmohammed.feature.text.ProfileManager;
import io.github.abdurazaaqmohammed.feature.text.ProfileManager.Profile;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/** Profile manager forms, preferences, token copying and rendered built-in themes. */
@SdkSuppress(minSdkVersion = 30)
public class CommandHelperSettingsThemeInstrumentedTest {
    private static final List<Profile> STARTING_PROFILES = List.of(
            new Profile("Inspect", "inspect %FPATH%"),
            new Profile("Raw path", "raw %FILE%"));
    private static final String SENTINEL = "command profile clipboard sentinel";
    private static final String[] TOKENS = {"%FPATH%", "%FILE%", "%FNAME%", "%NAME%", "%EXT%"};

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
        hostDirectory = new File(context.getCacheDir(), "command_profiles_host");
        assertTrue(hostDirectory.isDirectory() || hostDirectory.mkdirs());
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
            new ProfileManager(context).saveProfiles(STARTING_PROFILES);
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

    @Test public void profileCrudCancellationAndAutoCopyPreferenceRemainFunctional() throws Exception {
        openHost(BuiltInThemes.LIGHT_ID);
        AtomicInteger dismissCallbacks = new AtomicInteger();
        openManager(dismissCallbacks::incrementAndGet);

        MaterialCheckBox autoCopy = findCheckBox(managerRoot(), context.getString(R.string.auto_copy));
        assertNotNull(autoCopy);
        AtomicReference<Boolean> autoCopyBefore = new AtomicReference<>();
        AtomicReference<Boolean> autoCopyAfter = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            autoCopyBefore.set(autoCopy.isChecked());
            autoCopy.performClick();
            autoCopyAfter.set(autoCopy.isChecked());
        });
        settle();
        assertEquals("Auto-copy control changes state when tapped", !autoCopyBefore.get(), autoCopyAfter.get());
        assertTrue("Auto-copy is stored under its existing preference key", defaults().getBoolean("auto_copy", false));
        click(button(managerRoot(), context.getString(R.string.add_profile)));
        fillProfile(window(R.string.add_profile), "Cancelled", "cancelled %FILE%", android.R.id.button2);
        assertProfiles(STARTING_PROFILES);

        click(button(managerRoot(), context.getString(R.string.add_profile)));
        fillProfile(window(R.string.add_profile), "New profile", "run %FPATH%", android.R.id.button1);
        assertEquals(3, new ProfileManager(context).getProfiles().size());

        openProfileEditor(0);
        fillProfile(window(R.string.edit_profile), "Discarded edit", "discarded", android.R.id.button2);
        assertEquals("Cancelled edit leaves the stored profile unchanged",
                "Inspect", new ProfileManager(context).getProfiles().get(0).name);
        openProfileEditor(0);
        fillProfile(window(R.string.edit_profile), "Updated", "updated %NAME%", android.R.id.button1);
        assertEquals("Updated", new ProfileManager(context).getProfiles().get(0).name);
        assertEquals("updated %NAME%", new ProfileManager(context).getProfiles().get(0).command);

        openProfileEditor(1);
        click(window(R.string.edit_profile).findViewById(android.R.id.button3));
        click(window(R.string.delete_profile).findViewById(android.R.id.button2));
        assertEquals("Cancel keeps the selected profile", 3, new ProfileManager(context).getProfiles().size());
        openProfileEditor(1);
        click(window(R.string.edit_profile).findViewById(android.R.id.button3));
        click(window(R.string.delete_profile).findViewById(android.R.id.button1));
        List<Profile> remaining = new ProfileManager(context).getProfiles();
        assertEquals(2, remaining.size());
        assertEquals("Updated", remaining.get(0).name);
        assertEquals("New profile", remaining.get(1).name);

        click(managerRoot().findViewById(android.R.id.button1));
        assertEquals("Manager dismissal still invokes the caller callback", 1, dismissCallbacks.get());
        openManager(null);
        assertTrue("Auto-copy choice survives reopening the manager",
                findCheckBox(managerRoot(), context.getString(R.string.auto_copy)).isChecked());
        click(managerRoot().findViewById(android.R.id.button1));
    }

    @Test public void placeholderHelpCopiesEachTokenToTheClipboard() throws Exception {
        openHost(BuiltInThemes.LIGHT_ID);
        openManager(null);
        openProfileEditor(0);
        click(button(window(R.string.edit_profile), context.getString(R.string.placeholder_help)));
        View help = window(R.string.command_template_placeholders);
        assertEquals("Help presents one copy action per placeholder", 5,
                all(help, MaterialButton.class).stream()
                        .filter(action -> context.getString(android.R.string.copy).contentEquals(action.getText()))
                        .count());
        assertTrue("Help separators use the Material divider", all(help, MaterialDivider.class).size() >= 4);
        for (int i = 0; i < TOKENS.length; i++) {
            TextView copy = text(help, context.getString(android.R.string.copy), i);
            click(copy);
            assertClipboard(TOKENS[i]);
            help = window(R.string.command_template_placeholders);
        }
        click(help.findViewById(android.R.id.button1));
        click(window(R.string.edit_profile).findViewById(android.R.id.button2));
        click(managerRoot().findViewById(android.R.id.button1));
    }

    @Test public void renderedManagerEditorHelpAndDeleteDialogsFollowLightDarkAndBlack() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            openHost(theme);
            openManager(null);
            captureAndCheck(theme, "manager", managerRoot());

            openProfileEditor(0);
            View editor = window(R.string.edit_profile);
            captureAndCheck(theme, "editor", editor);

            click(button(editor, context.getString(R.string.placeholder_help)));
            View help = window(R.string.command_template_placeholders);
            captureAndCheck(theme, "help", help);
            click(help.findViewById(android.R.id.button1));

            click(window(R.string.edit_profile).findViewById(android.R.id.button3));
            View delete = window(R.string.delete_profile);
            captureAndCheck(theme, "delete", delete);
            click(delete.findViewById(android.R.id.button2));
            // The editor's neutral Delete action dismisses it before opening the
            // confirmation. Cancelling that confirmation does not restore the editor.
            openProfileEditor(0);
            click(window(R.string.edit_profile).findViewById(android.R.id.button2));
            click(managerRoot().findViewById(android.R.id.button1));
            closeHost();
        }
    }

    private void openHost(String theme) throws Exception {
        if (activity != null) closeHost();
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

    private void openManager(Runnable onDismiss) throws Exception {
        instrumentation.runOnMainSync(() -> {
            CommandHelperSettingsDialog manager = new CommandHelperSettingsDialog();
            manager.onProfilesChanged = onDismiss;
            manager.show(activity.getSupportFragmentManager(), "CommandHelperSettings");
        });
        settle();
        instrumentation.runOnMainSync(() -> assertNotNull(managerRoot()));
    }

    private void openProfileEditor(int index) throws Exception {
        AtomicReference<ListView> listRef = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> listRef.set(all(managerRoot(), ListView.class).get(0)));
        ListView list = listRef.get();
        instrumentation.runOnMainSync(() -> list.setSelection(index));
        settle();
        instrumentation.runOnMainSync(() -> {
            View row = list.getChildAt(index - list.getFirstVisiblePosition());
            assertNotNull("Profile row is visible", row);
            assertTrue(list.performItemClick(row, index, list.getAdapter().getItemId(index)));
        });
        settle();
        instrumentation.runOnMainSync(() -> assertNotNull(window(R.string.edit_profile)));
    }

    private void fillProfile(View root, String name, String command, int actionId) throws Exception {
        instrumentation.runOnMainSync(() -> {
            List<EditText> inputs = all(root, EditText.class);
            assertEquals("Editor contains the shared name and command fields", 2, inputs.size());
            inputs.get(0).setText(name);
            inputs.get(1).setText(command);
        });
        click(root.findViewById(actionId));
    }

    private void captureAndCheck(String theme, String state, View root) throws Exception {
        Bitmap image = capture(theme + "_" + state);
        try {
            instrumentation.runOnMainSync(() -> {
                View surfaceContent = "delete".equals(state)
                        ? text(root, context.getString(R.string.delete_confirm, "Inspect"))
                        : all(root, android.widget.ScrollView.class).get(0);
                assertNotNull("Dialog content is available for surface sampling", surfaceContent);
                Rect area = bounds(surfaceContent);
                int sampleX = Math.min(image.getWidth() - 1, area.left + dp(8));
                int sampleY = Math.min(image.getHeight() - 1, area.top + dp(2));
                int surface = image.getPixel(sampleX, sampleY);
                double luminance = ColorUtils.calculateLuminance(surface);
                assertTrue("Rendered " + state + " surface follows " + theme,
                        BuiltInThemes.LIGHT_ID.equals(theme) ? luminance > 0.5 : luminance < 0.2);

                if ("manager".equals(state)) {
                    assertNotNull("Auto-copy control is present", findCheckBox(root,
                            context.getString(R.string.auto_copy)));
                    assertTrue("Profile list stays bounded and scrollable",
                            all(root, ListView.class).get(0).getHeight() <= dp(280));
                    assertTrue("Manager divider is rendered", !all(root, MaterialDivider.class).isEmpty());
                } else if ("editor".equals(state)) {
                    List<TextInputLayout> fields = all(root, TextInputLayout.class);
                    assertEquals(2, fields.size());
                    for (TextInputLayout field : fields) {
                        assertEquals(TextInputLayout.BOX_BACKGROUND_OUTLINE, field.getBoxBackgroundMode());
                        assertFullyVisible(field);
                    }
                } else if ("help".equals(state)) {
                    assertEquals(4, all(root, MaterialDivider.class).size());
                    for (String token : TOKENS) assertTrue("Placeholder is described: " + token,
                            text(root, token + " - ") != null || textContaining(root, token) != null);
                } else {
                    assertNotNull("Delete confirmation message is visible",
                            textContaining(root, context.getString(R.string.delete_confirm, "Inspect")));
                }
            });
        } finally {
            image.recycle();
        }
    }

    private Bitmap capture(String name) throws Exception {
        settle();
        Bitmap image = instrumentation.getUiAutomation().takeScreenshot();
        assertNotNull(image);
        File directory = new File(context.getExternalFilesDir(null), "command_profiles");
        assertTrue(directory.isDirectory() || directory.mkdirs());
        try (FileOutputStream output = new FileOutputStream(new File(directory, name + ".png"))) {
            assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, output));
        }
        return image;
    }

    private void click(View target) throws Exception {
        assertNotNull("Action is present", target);
        scrollIntoView(target);
        instrumentation.runOnMainSync(() -> {
            if (target instanceof MaterialCheckBox checkBox) {
                boolean before = checkBox.isChecked();
                checkBox.performClick();
                assertEquals("Displayed checkbox toggles: " + describe(target), !before,
                        checkBox.isChecked());
            } else {
                assertTrue("Displayed action can be clicked: " + describe(target), target.performClick());
            }
        });
        settle();
    }

    private void scrollIntoView(View target) throws Exception {
        instrumentation.runOnMainSync(() -> {
            assertTrue("Control is shown: " + describe(target), target.isShown());
            target.requestRectangleOnScreen(new Rect(0, 0, target.getWidth(), target.getHeight()), true);
        });
        settle();
        instrumentation.runOnMainSync(() -> assertFullyVisible(target));
    }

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

    private MaterialCheckBox findCheckBox(View root, String label) {
        for (MaterialCheckBox checkBox : all(root, MaterialCheckBox.class)) {
            if (label.contentEquals(checkBox.getText())) return checkBox;
        }
        return null;
    }

    private TextView text(View root, String value, int occurrence) {
        int index = 0;
        for (TextView candidate : all(root, TextView.class)) {
            if (value.contentEquals(candidate.getText()) && index++ == occurrence) return candidate;
        }
        return null;
    }

    private static TextView text(View root, String value) {
        for (TextView candidate : all(root, TextView.class)) {
            if (value.contentEquals(candidate.getText())) return candidate;
        }
        return null;
    }

    private static TextView textContaining(View root, String value) {
        for (TextView candidate : all(root, TextView.class)) {
            if (candidate.getText() != null && candidate.getText().toString().contains(value)) return candidate;
        }
        return null;
    }

    private TextView button(View root, String value) {
        TextView result = text(root, value);
        assertNotNull("Action " + value + " exists", result);
        return result;
    }

    private void assertProfiles(List<Profile> expected) {
        List<Profile> actual = new ProfileManager(context).getProfiles();
        assertEquals(expected.size(), actual.size());
        for (int i = 0; i < expected.size(); i++) {
            assertEquals(expected.get(i).name, actual.get(i).name);
            assertEquals(expected.get(i).command, actual.get(i).command);
        }
    }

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

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private SharedPreferences defaults() { return PreferenceManager.getDefaultSharedPreferences(context); }
    private SharedPreferences packPrefs() { return context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE); }
    private SharedPreferences profilePrefs() { return context.getSharedPreferences("command_helper", Context.MODE_PRIVATE); }
    private ClipboardManager clipboard() { return (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE); }

    private static Rect bounds(View view) {
        int[] location = new int[2];
        view.getLocationOnScreen(location);
        return new Rect(location[0], location[1], location[0] + view.getWidth(), location[1] + view.getHeight());
    }

    private static void assertFullyVisible(View view) {
        Rect visible = new Rect();
        assertTrue("Control is on screen: " + describe(view), view.getGlobalVisibleRect(visible));
        assertEquals("Control fits horizontally: " + describe(view), view.getWidth(), visible.width());
        assertEquals("Control fits vertically: " + describe(view), view.getHeight(), visible.height());
    }

    private static String describe(View view) {
        CharSequence label = view instanceof TextView text ? text.getText()
                : view instanceof TextInputLayout field ? field.getHint() : view.getContentDescription();
        return view.getClass().getSimpleName() + " [" + label + ", id=" + view.getId() + "]";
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

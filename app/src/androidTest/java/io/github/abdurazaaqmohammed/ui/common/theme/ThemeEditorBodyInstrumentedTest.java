package io.github.abdurazaaqmohammed.ui.common.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.plugins.themes.LocalThemes;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePackContracts;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.LauncherIcons;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * ThemeEditorDialog editor body (Wave B): the {@code EditorState.show}
 * construction on `BaseDialog` with a bounded scroll body, the `MpFields`
 * name field, and app-font/48dp chip and row chrome. Reached reflectively
 * through the private showEditor entry, mirroring the manager's Edit action
 * (same pattern as {@link ThemeEditorDialogInstrumentedTest}). The
 * file-type-icons/wallpaper-scope/launcher subdialogs keep their existing
 * gates and are not covered here.
 */
@SdkSuppress(minSdkVersion = 29)
public class ThemeEditorBodyInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
    private MainActivity host;
    private String savedId;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // Non-root startup so MainActivity never blocks on a su grant dialog.
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .commit()));
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new File(context.getFilesDir(), "theme-editor-body-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            java.nio.file.Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() throws Exception {
        if (savedId != null) {
            LocalThemes.delete(context, savedId);
            savedId = null;
        }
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
    }

    @Test public void editorChromeNameToggleAndSave() throws Exception {
        LocalThemes.Draft draft = LocalThemes.newDraft("BodyProbe", false);
        View dialog = showEditor(draft);

        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle), "editor title");
            assertAppFont(dialog.findViewById(android.R.id.button1), "save button");
            assertAppFont(dialog.findViewById(android.R.id.button2), "cancel button");
            assertAppFont(dialog.findViewById(android.R.id.button3), "apply button");
        });
        pollUntil(() -> {
            Button save = dialog.findViewById(android.R.id.button1);
            Button cancel = dialog.findViewById(android.R.id.button2);
            Button apply = dialog.findViewById(android.R.id.button3);
            return save != null && cancel != null && apply != null
                    && save.isLaidOut() && cancel.isLaidOut() && apply.isLaidOut()
                    && save.getHeight() >= dp48() && cancel.getHeight() >= dp48()
                    && apply.getHeight() >= dp48();
        }, "Editor action buttons at least 48dp");

        pollUntil(() -> findEditText(dialog) != null, "Name field rendered");
        EditText nameField = findEditText(dialog);
        instrumentation.runOnMainSync(() -> {
            assertEquals("Name field seeded from the draft", "BodyProbe",
                    nameField.getText().toString());
            assertAppFont(nameField, "name field");
            assertTrue("Name field is an MpFields outlined field",
                    hasAncestorOfType(nameField, TextInputLayout.class));
        });

        TextView section = findTextExact(dialog,
                context.getString(R.string.theme_editor_section_colors));
        assertNotNull("Colors section header rendered", section);
        assertAppFontOnMain(section, "section header");
        NestedScrollView scroll = climbScroll(section);
        assertNotNull("Bounded editor body present", scroll);
        NestedScrollView boundedScroll = scroll;
        pollUntil(() -> boundedScroll.getHeight() > 0 && boundedScroll.isLaidOut(),
                "Editor body laid out");
        int cap55 = Math.round(context.getResources().getDisplayMetrics().heightPixels * 0.55f);
        instrumentation.runOnMainSync(() ->
                assertTrue("Editor body respects the 55% cap (height="
                                + boundedScroll.getHeight() + ", cap=" + cap55 + ")",
                        boundedScroll.getHeight() <= cap55 + 2));

        TextView chipCaption = findTextExact(dialog, "Primary");
        assertNotNull("colorPrimary chip caption rendered", chipCaption);
        assertAppFontOnMain(chipCaption, "chip caption");
        pollUntil(() -> {
            View chip = clickableAncestor(chipCaption);
            return chip != null && chip.isLaidOut() && chip.getHeight() >= dp48();
        }, "Color chips at least 48dp");

        MaterialButton dark = findButton(dialog, context.getString(R.string.theme_editor_dark));
        MaterialButton light = findButton(dialog, context.getString(R.string.theme_editor_light));
        assertNotNull("Dark toggle button present", dark);
        assertNotNull("Light toggle button present", light);
        assertAppFontOnMain(dark, "dark toggle");
        pollUntil(() -> dark.isLaidOut() && dark.getHeight() >= dp48()
                        && light.isLaidOut() && light.getHeight() >= dp48(),
                "Mode toggle buttons at least 48dp");
        instrumentation.runOnMainSync(() -> {
            ViewGroup group = (ViewGroup) dark.getParent();
            assertTrue("Dark toggle hosted by its toggle group",
                    group instanceof com.google.android.material.button.MaterialButtonToggleGroup);
            ((com.google.android.material.button.MaterialButtonToggleGroup) group)
                    .check(dark.getId());
        });
        pollUntil(() -> dark.isChecked() && draft.dark,
                "Dark toggle checks and flips the draft");

        instrumentation.runOnMainSync(() -> nameField.setText("BodyProbe2"));
        pollUntil(() -> "BodyProbe2".equals(draft.name), "Name watcher updates the draft");

        // Blank name: Save keeps the editor open and buttons stay enabled.
        instrumentation.runOnMainSync(() -> nameField.setText("  "));
        clickButton(dialog, android.R.id.button1);
        Thread.sleep(800);
        assertNotNull("Blank-name Save keeps the editor open",
                pollByTitle(context.getString(R.string.theme_editor_title), 1));
        instrumentation.runOnMainSync(() -> {
            Button save = dialog.findViewById(android.R.id.button1);
            assertNotNull("Save button still present", save);
            assertTrue("Save button stays enabled after blank-name rejection",
                    save.isEnabled());
        });

        // Valid save persists, dismisses, and reopens the editor on the saved draft.
        instrumentation.runOnMainSync(() -> nameField.setText("BodyProbe2"));
        clickButton(dialog, android.R.id.button1);
        pollUntil(() -> LocalThemes.list(context).stream()
                        .anyMatch(theme -> "BodyProbe2".equals(theme.name)),
                "Saved theme persisted under the edited name");
        for (LocalThemes.LocalTheme theme : LocalThemes.list(context)) {
            if ("BodyProbe2".equals(theme.name)) savedId = theme.id;
        }
        assertNotNull("Saved theme id captured", savedId);
        View reopened = pollByTitle(context.getString(R.string.theme_editor_title), 30_000);
        assertNotNull("Editor reopened on the saved draft", reopened);
        pollUntil(() -> {
            EditText reopenedName = findEditText(reopened);
            return reopenedName != null && "BodyProbe2".contentEquals(reopenedName.getText());
        }, "Reopened editor shows the saved name");
        clickButton(reopened, android.R.id.button2);
        awaitDetached(reopened);
    }

    @Test public void cancelDiscardsDraft() throws Exception {
        LocalThemes.Draft draft = LocalThemes.newDraft("DiscardProbe", false);
        View dialog = showEditor(draft);
        EditText nameField = findEditText(dialog);
        assertNotNull("Name field rendered", nameField);
        instrumentation.runOnMainSync(() -> nameField.setText("DiscardProbe2"));
        pollUntil(() -> "DiscardProbe2".equals(draft.name), "Name watcher updates the draft");

        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
        pollUntil(() -> LocalThemes.list(context).stream()
                        .noneMatch(theme -> "DiscardProbe2".equals(theme.name)),
                "Cancelled draft was not persisted");
    }

    @Test public void subdialogsChromeAndDraftContracts() throws Exception {
        LocalThemes.Draft draft = LocalThemes.newDraft("SubProbe", false);
        View dialog = showEditor(draft);
        List<MaterialButton> chooseButtons = findButtons(dialog,
                context.getString(R.string.theme_editor_choose));
        assertTrue("Three Choose rows rendered (icons/scope/launcher)",
                chooseButtons.size() >= 3);

        // File-type icons subdialog: bounded body, header toggle + rows chrome.
        instrumentation.runOnMainSync(() -> assertTrue("Icons Choose click handled",
                chooseButtons.get(0).performClick()));
        View icons = pollByTitle(
                context.getString(R.string.theme_editor_file_type_icons), 30_000);
        assertNotNull("File-type icons dialog shown", icons);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(icons.findViewById(androidx.appcompat.R.id.alertTitle),
                    "icons dialog title");
            assertAppFont(icons.findViewById(android.R.id.button1), "icons Done button");
        });
        pollUntil(() -> {
            Button done = icons.findViewById(android.R.id.button1);
            return done != null && done.isLaidOut() && done.getHeight() >= dp48();
        }, "Icons Done button at least 48dp");
        MaterialButton variantLight = findButton(icons,
                context.getString(R.string.theme_editor_icon_variant_light));
        assertNotNull("Variant toggle rendered", variantLight);
        assertAppFontOnMain(variantLight, "variant toggle");
        pollUntil(() -> variantLight.isLaidOut() && variantLight.getHeight() >= dp48(),
                "Variant toggle at least 48dp");
        TextView hint = findTextExact(icons,
                context.getString(R.string.theme_editor_icon_variants_hint));
        assertNotNull("Variant hint rendered", hint);
        assertAppFontOnMain(hint, "variant hint");
        pollUntil(() -> findTextExact(icons, context.getString(R.string.folder)) != null,
                "First icon kind row rendered");
        TextView folderLabel = findTextExact(icons, context.getString(R.string.folder));
        assertAppFontOnMain(folderLabel, "icon row label");
        pollUntil(() -> {
            View row = folderLabel;
            for (int i = 0; i < 2 && row.getParent() instanceof View; i++) {
                row = (View) row.getParent();
            }
            return row.isLaidOut() && row.getHeight() >= dp48();
        }, "Icon rows at least 48dp");
        ListView iconsList = all(icons, ListView.class).stream().findFirst().orElse(null);
        assertNotNull("Icons list present", iconsList);
        pollUntil(() -> iconsList.getHeight() > 0 && iconsList.isLaidOut(),
                "Icons list laid out");
        int cap55 = Math.round(context.getResources().getDisplayMetrics().heightPixels * 0.55f);
        instrumentation.runOnMainSync(() ->
                assertTrue("Icons list respects the 55% cap (height="
                                + iconsList.getHeight() + ", cap=" + cap55 + ")",
                        iconsList.getHeight() <= cap55 + 2));
        instrumentation.runOnMainSync(() -> {
            ViewGroup group = (ViewGroup) variantLight.getParent();
            assertTrue("Variant toggle hosted by its toggle group",
                    group instanceof com.google.android.material.button.MaterialButtonToggleGroup);
            ((com.google.android.material.button.MaterialButtonToggleGroup) group)
                    .check(variantLight.getId());
        });
        pollUntil(() -> variantLight.isChecked(), "Light variant selected");
        clickButton(icons, android.R.id.button1);
        awaitDetached(icons);
        pollUntil(() -> dialog.isAttachedToWindow(), "Editor survives icons Done");

        // Wallpaper-scope single-choice: choosing writes the draft + dismisses.
        List<MaterialButton> chooseAgain = findButtons(dialog,
                context.getString(R.string.theme_editor_choose));
        instrumentation.runOnMainSync(() -> assertTrue("Scope Choose click handled",
                chooseAgain.get(1).performClick()));
        View scope = pollByTitle(
                context.getString(R.string.theme_editor_wallpaper_scope), 30_000);
        assertNotNull("Wallpaper scope dialog shown", scope);
        pollUntil(() -> findTextExact(scope,
                        context.getString(R.string.theme_editor_scope_all)) != null,
                "Scope options rendered");
        instrumentation.runOnMainSync(() -> {
            assertAppFont(scope.findViewById(androidx.appcompat.R.id.alertTitle), "scope title");
            assertAppFont(scope.findViewById(android.R.id.button2), "scope cancel");
        });
        clickListItem(scope, 1);
        pollUntil(() -> ThemePackContracts.WALLPAPER_SCOPE_ALL.equals(draft.wallpaperScope),
                "Scope choice lands on the draft");
        awaitDetached(scope);

        // Launcher chooser: seeded choice, None + OK clears the draft id.
        String firstChoiceId = LauncherIcons.choices()[0].id;
        instrumentation.runOnMainSync(() -> draft.launcherId = firstChoiceId);
        List<MaterialButton> chooseThird = findButtons(dialog,
                context.getString(R.string.theme_editor_choose));
        instrumentation.runOnMainSync(() -> assertTrue("Launcher Choose click handled",
                chooseThird.get(2).performClick()));
        View launcher = pollByTitle(context.getString(R.string.theme_editor_launcher), 30_000);
        assertNotNull("Launcher chooser shown", launcher);
        pollUntil(() -> findTextExact(launcher,
                        context.getString(R.string.theme_editor_launcher_none)) != null,
                "Launcher options rendered");
        instrumentation.runOnMainSync(() -> {
            assertAppFont(launcher.findViewById(androidx.appcompat.R.id.alertTitle),
                    "launcher title");
            assertAppFont(launcher.findViewById(android.R.id.button1), "launcher OK");
            assertAppFont(launcher.findViewById(android.R.id.button2), "launcher cancel");
        });
        clickListItem(launcher, 0);
        clickButton(launcher, android.R.id.button1);
        pollUntil(() -> draft.launcherId == null, "None choice clears the draft launcher id");
        awaitDetached(launcher);

        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
    }

    private void clickListItem(View dialog, int index) throws Exception {
        instrumentation.runOnMainSync(() -> {
            ListView list = all(dialog, ListView.class).stream().findFirst().orElse(null);
            assertNotNull("Dialog list present", list);
            assertTrue("List has item " + index, list.getChildCount() > index);
            View child = list.getChildAt(index);
            assertTrue("List item click handled", list.performItemClick(child, index, index));
        });
        instrumentation.waitForIdleSync();
    }

    private List<MaterialButton> findButtons(View root, String text) {
        List<MaterialButton> found = new ArrayList<>();
        for (MaterialButton button : all(root, MaterialButton.class)) {
            if (button.getText() != null && text.contentEquals(button.getText())) {
                found.add(button);
            }
        }
        return found;
    }

    private View showEditor(LocalThemes.Draft draft) throws Exception {
        java.lang.reflect.Method show = ThemeEditorDialog.class.getDeclaredMethod(
                "showEditor", AppCompatActivity.class,
                ExternalSettingLauncher.class, LauncherIconChoices.class, Runnable.class,
                LocalThemes.Draft.class);
        show.setAccessible(true);
        // Real launcher choices: this suite drives the launcher chooser row.
        LauncherIconChoices iconChoices = () -> {
            java.util.List<LauncherIconChoices.Entry> entries = new java.util.ArrayList<>();
            for (LauncherIcons.Choice choice : LauncherIcons.choices()) {
                entries.add(new LauncherIconChoices.Entry(choice.id, choice.labelRes));
            }
            return entries;
        };
        instrumentation.runOnMainSync(() -> {
            try {
                show.invoke(null, host, null, iconChoices, null, draft);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollByTitle(context.getString(R.string.theme_editor_title), 30_000);
        assertNotNull("Theme editor shown", dialog);
        pollUntil(() -> findTextExact(dialog,
                        context.getString(R.string.theme_editor_section_colors)) != null,
                "Editor sections rendered");
        return dialog;
    }

    private MaterialButton findButton(View root, String text) {
        for (MaterialButton button : all(root, MaterialButton.class)) {
            if (button.getText() != null && text.contentEquals(button.getText())) {
                return button;
            }
        }
        return null;
    }

    private EditText findEditText(View root) {
        List<EditText> edits = all(root, EditText.class);
        return edits.isEmpty() ? null : edits.get(0);
    }

    private View clickableAncestor(View from) {
        View cursor = from;
        while (cursor != null) {
            if (cursor.isClickable()) return cursor;
            cursor = cursor.getParent() instanceof View parent ? parent : null;
        }
        return null;
    }

    private boolean hasAncestorOfType(View from, Class<?> type) {
        View cursor = from;
        while (cursor != null) {
            if (type.isInstance(cursor)) return true;
            cursor = cursor.getParent() instanceof View parent ? parent : null;
        }
        return false;
    }

    private int dp48() {
        return Math.round(48 * context.getResources().getDisplayMetrics().density);
    }

    private NestedScrollView climbScroll(View from) {
        View cursor = from;
        while (cursor != null) {
            if (cursor instanceof NestedScrollView found) return found;
            cursor = (View) cursor.getParent();
        }
        return null;
    }

    private void assertAppFontOnMain(TextView view, String role) throws Exception {
        instrumentation.runOnMainSync(() -> assertAppFont(view, role));
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        do {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate == null || candidate.getText() == null) continue;
                if (title.contentEquals(candidate.getText())) return root;
            }
            if (timeoutMs <= 1) return null;
            Thread.sleep(200);
        } while (SystemClock.uptimeMillis() < deadline);
        return null;
    }

    private void pollUntil(java.util.function.BooleanSupplier condition, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] ok = {false};
            instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
            if (ok[0]) return;
            Thread.sleep(200);
        }
        boolean[] ok = {false};
        instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
        assertTrue(what, ok[0]);
    }

    private void awaitDetached(View root) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] attached = {true};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return;
            Thread.sleep(50);
        }
        throw new AssertionError("Dialog dismissed");
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            assertTrue("Button click handled: " + id, button.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private void assertAppFont(TextView view, String role) {
        assertNotNull("View present for " + role, view);
        android.graphics.Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Custom app font loaded for " + role, font);
        android.graphics.Typeface actual = view.getTypeface();
        int style = actual == null ? android.graphics.Typeface.NORMAL : actual.getStyle();
        assertEquals("App font applied to " + role,
                android.graphics.Typeface.create(font, style), actual);
    }

    private TextView findTextExact(View root, String text) {
        if (text == null) return null;
        for (TextView view : all(root, TextView.class)) {
            if (view.getText() != null && text.contentEquals(view.getText())) {
                return view;
            }
        }
        return null;
    }

    private static Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof Activity act) return act;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof Activity act ? act : null;
    }

    private static <T extends View> List<T> all(View root, Class<T> type) {
        List<T> result = new ArrayList<>();
        if (root == null) return result;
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
            while ((read = input.read(buffer)) != -1) {
                out.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
            }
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
            else if (value instanceof Set<?> set) {
                Set<String> strings = new HashSet<>();
                for (Object item : set) strings.add(String.valueOf(item));
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        assertTrue("Preferences restored", edit.commit());
    }
}

package io.github.abdurazaaqmohammed.feature.apk;
import io.github.abdurazaaqmohammed.ui.apk.ApkOptimizeDialog;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.CheckBox;
import android.widget.ImageButton;
import android.widget.ListView;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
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
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;

/**
 * Optimize APK dialog (Wave C/E, #257 intake): BaseDialog construction
 * with builder-context inflation, bounded scroll body, app-font chrome,
 * 48dp checkbox/button targets, and the preference write-backs behind
 * every toggle (including the max-passes clamp). The nested
 * files-to-delete editor covers its pinned reset action, bounded list
 * body, MpFields add-entry field, delete/reset semantics and the save
 * write-back; the deep-optimize warning confirm covers title/message/
 * button chrome and cancel. Starting an actual optimize run is out of
 * scope here (the deep-warning cancel leg proves no run starts).
 */
@SdkSuppress(minSdkVersion = 29)
public class ApkOptimizeDialogInstrumentedTest {

    private static final int[] CHECKBOX_IDS = {
            R.id.files_to_delete, R.id.deep_optimize, R.id.deep_optimize_remove_resources,
            R.id.deep_optimize_safe_mode, R.id.deep_optimize_preserve_debug,
            R.id.deep_optimize_remove_classes, R.id.deep_optimize_remove_methods,
            R.id.deep_optimize_remove_fields, R.id.autosign};

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private MainActivity host;
    private File fontFile;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        fontFile = new File(context.getFilesDir(), "apk-optimize-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        // MainActivity redirects to the All-files-access settings page
        // without this grant, detaching any dialog shown from it.
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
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
        if (fontFile != null) fontFile.delete();
    }

    @Test public void mainDialogChromeAndPreferenceTogglesAcrossThemes() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            presetMainPrefs();
            openHost(theme);
            View dialog = showOptimize();
            pollMainReady(dialog);
            instrumentation.runOnMainSync(() -> {
                assertEquals("Requested theme applied", theme,
                        ThemeRegistry.appliedBaseId(host));
                List<NestedScrollView> scrolls = all(dialog, NestedScrollView.class);
                assertFalse("Body is a bounded scroll view (" + theme + ")",
                        scrolls.isEmpty());
                int cap55 = Math.round(
                        host.getResources().getDisplayMetrics().heightPixels * 0.55f);
                assertTrue("Body scroll stays within the 55% cap",
                        scrolls.get(0).getHeight() <= cap55);
                assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle),
                        "opt title");

                CheckBox deleteFiles = check(dialog, R.id.files_to_delete);
                assertTrue("Delete-files preset checked", deleteFiles.isChecked());
                MaterialButton choose = dialog.findViewById(R.id.choose_files_delete);
                assertTrue("Choose-files enabled with delete-files on", choose.isEnabled());
                assertTrue("Choose-files keeps a 48dp target", choose.getHeight() >= dp(48));
                assertAppFont(choose, "choose-files button");

                CheckBox deep = check(dialog, R.id.deep_optimize);
                assertFalse("Deep optimize preset unchecked", deep.isChecked());
                assertEquals("Deep options hidden while unchecked", View.GONE,
                        dialog.findViewById(R.id.deep_optimize_options_container)
                                .getVisibility());
                CheckBox removeResources = check(dialog, R.id.deep_optimize_remove_resources);
                CheckBox safeMode = check(dialog, R.id.deep_optimize_safe_mode);
                assertFalse("Safe mode disabled while remove-resources off",
                        safeMode.isEnabled());

                TextView passesLabel = textByValue(dialog,
                        host.getString(R.string.deep_optimize_max_passes));
                assertAppFont(passesLabel, "max passes label");
                TextView passes = dialog.findViewById(R.id.deep_optimize_passes);
                assertEquals("Passes preset", "2", String.valueOf(passes.getText()));
                assertAppFont(passes, "passes input");

                MaterialButton signSettings = dialog.findViewById(R.id.sign_settings);
                assertTrue("Sign settings keeps a 48dp target",
                        signSettings.getHeight() >= dp(48));
                assertAppFont(signSettings, "sign settings button");
                for (int id : CHECKBOX_IDS) {
                    CheckBox box = check(dialog, id);
                    assertAppFont(box, "checkbox " + id);
                    if (box.isShown()) {
                        assertTrue("Checkbox " + id + " keeps a 48dp target",
                                box.getHeight() >= dp(48));
                    }
                }
            });
            assertButton48(dialog, android.R.id.button1);
            assertButton48(dialog, android.R.id.button2);

            // Toggle legs write their existing preference keys immediately.
            instrumentation.runOnMainSync(() -> {
                // CompoundButton.performClick() may report unhandled even
                // when it toggles; assert the resulting state/pref instead.
                check(dialog, R.id.files_to_delete).performClick();
                assertFalse("delFiles pref written",
                        prefs.getBoolean("delFiles", true));
                assertFalse("Choose-files disabled with delete-files off",
                        dialog.<MaterialButton>findViewById(R.id.choose_files_delete)
                                .isEnabled());

                check(dialog, R.id.deep_optimize).performClick();
                assertTrue("deep_optimize pref written",
                        prefs.getBoolean("deep_optimize", false));
                assertEquals("Deep options shown while checked", View.VISIBLE,
                        dialog.findViewById(R.id.deep_optimize_options_container)
                                .getVisibility());

                check(dialog, R.id.deep_optimize_remove_resources).performClick();
                assertTrue("deep_opt_remove_resources pref written",
                        prefs.getBoolean("deep_opt_remove_resources", false));
                assertTrue("Safe mode enabled with remove-resources on",
                        check(dialog, R.id.deep_optimize_safe_mode).isEnabled());

                TextView passes = dialog.findViewById(R.id.deep_optimize_passes);
                passes.setText("9");
                assertEquals("Passes clamped to the limit", "5",
                        String.valueOf(passes.getText()));
                assertEquals("Clamped passes pref written", 5,
                        prefs.getInt("deep_opt_max_passes", 0));
                passes.setText("3");
                assertEquals("Passes pref written", 3,
                        prefs.getInt("deep_opt_max_passes", 0));
            });
            instrumentation.waitForIdleSync();
            instrumentation.runOnMainSync(() -> {
                for (int id : new int[]{R.id.deep_optimize_remove_resources,
                        R.id.deep_optimize_safe_mode, R.id.deep_optimize_preserve_debug,
                        R.id.deep_optimize_remove_classes, R.id.deep_optimize_remove_methods,
                        R.id.deep_optimize_remove_fields}) {
                    assertTrue("Deep checkbox " + id + " keeps a 48dp target",
                            check(dialog, id).getHeight() >= dp(48));
                }
            });

            clickButton(dialog, android.R.id.button2);
            awaitDetached(dialog);
            closeHost();
        }
    }

    @Test public void filesToDeleteEditorLifecycle() throws Exception {
        presetMainPrefs();
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putStringSet("filesToDelete",
                        new HashSet<>(List.of("b_entry.txt", "a_entry.txt"))).commit()));
        openHost(BuiltInThemes.LIGHT_ID);
        View dialog = showOptimize();
        pollMainReady(dialog);

        instrumentation.runOnMainSync(() -> assertTrue("Choose-files click handled",
                dialog.<MaterialButton>findViewById(R.id.choose_files_delete)
                        .performClick()));
        View editor = pollByTitle(host.getString(R.string.files_to_delete), 30_000);
        assertNotNull("Files-to-delete editor shown", editor);
        pollEditorReady(editor);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(editor.findViewById(androidx.appcompat.R.id.alertTitle),
                    "editor title");
            MaterialButton reset = buttonByText(editor, host.getString(R.string.reset));
            assertAppFont(reset, "reset button");
            assertTrue("Reset button keeps a 48dp target", reset.getHeight() >= dp(48));
            ListView editorList = firstList(editor);
            assertTrue("Editor list height is explicitly bounded",
                    editorList.getHeight() > dp(48)
                            && editorList.getHeight() <= Math.round(
                                    host.getResources().getDisplayMetrics().heightPixels * 0.55f));
            assertEquals("Seeded entries sorted",
                    List.of("a_entry.txt", "b_entry.txt"), rowTexts(editor));
            for (View row : rowViews(editor)) {
                TextView entryLabel = row.findViewById(R.id.text_label);
                assertAppFont(entryLabel, "entry label");
                assertEquals("Entry label uses colorOnSurface token",
                        MaterialColors.getColor(entryLabel.getContext(),
                                com.google.android.material.R.attr.colorOnSurface, Color.BLACK),
                        entryLabel.getCurrentTextColor());
                TextView entryAction = row.findViewById(R.id.text_action);
                assertNotNull("Entry action present", entryAction);
                assertEquals("Entry action uses colorOnSurfaceVariant token",
                        MaterialColors.getColor(entryAction.getContext(),
                                com.google.android.material.R.attr.colorOnSurfaceVariant,
                                Color.GRAY),
                        entryAction.getCurrentTextColor());
                ImageButton delete = row.findViewById(R.id.btn_delete);
                assertTrue("Row delete keeps a 48dp target",
                        delete.getHeight() >= dp(48));
            }
        });
        assertButton48(editor, android.R.id.button1);
        assertButton48(editor, android.R.id.button2);
        assertButton48(editor, android.R.id.button3);

        // Add leg: MpFields field, appends and sorts; duplicates ignored.
        clickButton(editor, android.R.id.button3);
        View add = pollByTitle(host.getString(R.string.add), 30_000);
        assertNotNull("Add-entry dialog shown", add);
        instrumentation.runOnMainSync(() -> {
            assertFalse("Add body is a bounded scroll view",
                    all(add, NestedScrollView.class).isEmpty());
            assertAppFont(add.findViewById(androidx.appcompat.R.id.alertTitle), "add title");
            List<TextInputLayout> fields = all(add, TextInputLayout.class);
            assertEquals("One outlined add field", 1, fields.size());
            assertEquals("Add field outlined", TextInputLayout.BOX_BACKGROUND_OUTLINE,
                    fields.get(0).getBoxBackgroundMode());
            assertAppFont(fields.get(0).getEditText(), "add input");
            fields.get(0).getEditText().setText("  zzz_new_entry.txt  ");
        });
        assertButton48(add, android.R.id.button1);
        clickButton(add, android.R.id.button1);
        awaitDetached(add);
        pollUntil(() -> rowTexts(editor).contains("zzz_new_entry.txt"),
                "Added entry appears, trimmed and sorted last");
        instrumentation.runOnMainSync(() ->
                assertEquals("Entry count after add", 3, rowTexts(editor).size()));

        // Adding the same entry again is a no-op.
        clickButton(editor, android.R.id.button3);
        View addAgain = pollByTitle(host.getString(R.string.add), 30_000);
        assertNotNull("Add-entry dialog shown again", addAgain);
        instrumentation.runOnMainSync(() ->
                all(addAgain, TextInputLayout.class).get(0).getEditText()
                        .setText("zzz_new_entry.txt"));
        clickButton(addAgain, android.R.id.button1);
        awaitDetached(addAgain);
        instrumentation.runOnMainSync(() -> {
            List<String> rows = rowTexts(editor);
            assertEquals("Duplicate add ignored", 3, rows.size());
            assertEquals("Single copy of the added entry", 1,
                    (int) rows.stream().filter("zzz_new_entry.txt"::equals).count());
        });

        // Reset-cancel leg leaves the list untouched.
        clickReset(editor);
        View resetConfirm = pollByMessage(
                host.getString(R.string.files_to_delete_reset_confirm), 30_000);
        assertNotNull("Reset confirm shown", resetConfirm);
        assertConfirmChrome(resetConfirm, "reset confirm");
        clickButton(resetConfirm, android.R.id.button2);
        awaitDetached(resetConfirm);
        instrumentation.runOnMainSync(() -> assertEquals(
                "Cancel leaves entries untouched",
                List.of("a_entry.txt", "b_entry.txt", "zzz_new_entry.txt"),
                rowTexts(editor)));

        // Delete leg removes exactly the tapped row.
        instrumentation.runOnMainSync(() -> {
            View row = rowByText(editor, "zzz_new_entry.txt");
            ImageButton delete = row.findViewById(R.id.btn_delete);
            assertTrue("Row delete click handled", delete.performClick());
        });
        pollUntil(() -> !rowTexts(editor).contains("zzz_new_entry.txt"),
                "Deleted entry disappears");
        instrumentation.runOnMainSync(() ->
                assertEquals("Entry count after delete", 2, rowTexts(editor).size()));

        // Reset-confirm leg restores the defaults; Save writes them back.
        clickReset(editor);
        resetConfirm = pollByMessage(
                host.getString(R.string.files_to_delete_reset_confirm), 30_000);
        assertNotNull("Reset confirm shown again", resetConfirm);
        clickButton(resetConfirm, android.R.id.button1);
        awaitDetached(resetConfirm);
        Set<String> defaults = new HashSet<>(Arrays.asList(
                ApkOptimizer.DEFAULT_FILES_TO_DELETE));
        List<String> sortedDefaults = new ArrayList<>(defaults);
        Collections.sort(sortedDefaults);
        // Only the first viewport of rows is laid out; the adapter count
        // plus the sorted first row prove the reset contents on screen.
        pollUntil(() -> firstList(editor).getAdapter().getCount() == defaults.size()
                        && !rowTexts(editor).isEmpty()
                        && sortedDefaults.get(0).equals(rowTexts(editor).get(0)),
                "Reset restores the default entries");
        instrumentation.runOnMainSync(() -> assertTrue(
                "Reset list scrolls internally beyond its bounded height",
                firstList(editor).canScrollVertically(1)));
        clickButton(editor, android.R.id.button1);
        awaitDetached(editor);
        assertEquals("Save writes the reset set",
                defaults, prefs.getStringSet("filesToDelete", Set.of()));
        closeHost();
    }

    @Test public void deepOptimizeWarningChromeAndCancel() throws Exception {
        presetMainPrefs();
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putBoolean("autosign", false).commit()));
        openHost(BuiltInThemes.LIGHT_ID);
        View dialog = showOptimize();
        pollMainReady(dialog);

        instrumentation.runOnMainSync(() ->
                check(dialog, R.id.deep_optimize).performClick());
        clickButton(dialog, android.R.id.button1);
        awaitDetached(dialog);

        View confirm = pollByTitle(host.getString(R.string.deep_optimize), 30_000);
        assertNotNull("Deep warning confirm shown", confirm);
        instrumentation.runOnMainSync(() -> {
            TextView message = confirm.findViewById(android.R.id.message);
            assertEquals("Warning message",
                    host.getString(R.string.deep_optimize_warning),
                    String.valueOf(message.getText()));
        });
        assertConfirmChrome(confirm, "deep warning");
        clickButton(confirm, android.R.id.button2);
        awaitDetached(confirm);
        assertTrue("Optimize dialog stays closed after cancel",
                pollByTitle(host.getString(R.string.opt), 2_000) == null);
        closeHost();
    }

    private void presetMainPrefs() {
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putBoolean("autosign", true)
                .putBoolean("delFiles", true)
                .putBoolean("deep_optimize", false)
                .putBoolean("deep_opt_remove_resources", false)
                .putBoolean("deep_opt_safe_mode", true)
                .putBoolean("deep_opt_preserve_debug", true)
                .putBoolean("deep_opt_remove_classes", true)
                .putBoolean("deep_opt_remove_methods", true)
                .putBoolean("deep_opt_remove_fields", true)
                .putInt("deep_opt_max_passes", 2)
                .remove("filesToDelete")
                .commit()));
    }

    private View showOptimize() throws Exception {
        instrumentation.runOnMainSync(() -> ApkOptimizeDialog.show(host,
                new DialogUtil(host), new UIHelper(host),
                List.of(new File("/nonexistent/target.apk"))));
        View dialog = pollByTitle(host.getString(R.string.opt), 30_000);
        assertNotNull("Optimize dialog shown", dialog);
        return dialog;
    }

    private void pollMainReady(View dialog) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] ready = {false};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                // Deep-option children are GONE until expanded (height 0);
                // only the always-visible rows gate readiness here.
                boolean all = true;
                for (int id : new int[]{R.id.files_to_delete, R.id.deep_optimize,
                        R.id.autosign}) {
                    CheckBox box = dialog.findViewById(id);
                    if (box == null || box.getHeight() < dp(48)) all = false;
                }
                ready[0] = all;
            });
            if (ready[0]) return;
            Thread.sleep(100);
        }
        assertTrue("Main checkboxes laid out at 48dp", ready[0]);
    }

    private void pollEditorReady(View editor) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] ready = {false};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                ListView list = firstList(editor);
                ready[0] = list != null && list.getChildCount() >= 2;
            });
            if (ready[0]) return;
            Thread.sleep(100);
        }
        assertTrue("Editor rows laid out", ready[0]);
    }

    private void assertConfirmChrome(View confirm, String role) throws Exception {
        instrumentation.runOnMainSync(() -> assertAppFont(
                confirm.findViewById(android.R.id.message), role + " message"));
        TextView title = confirm.findViewById(androidx.appcompat.R.id.alertTitle);
        if (title != null) {
            instrumentation.runOnMainSync(
                    () -> assertAppFont(title, role + " title"));
        }
        assertButton48(confirm, android.R.id.button1);
        assertButton48(confirm, android.R.id.button2);
    }

    private void clickReset(View editor) throws Exception {
        instrumentation.runOnMainSync(() -> assertTrue("Reset click handled",
                buttonByText(editor, host.getString(R.string.reset)).performClick()));
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        return pollDialog(title, true, timeoutMs);
    }

    private View pollByMessage(String message, long timeoutMs) throws InterruptedException {
        return pollDialog(message, false, timeoutMs);
    }

    private View pollDialog(String text, boolean byTitle, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = byTitle
                        ? root.findViewById(androidx.appcompat.R.id.alertTitle)
                        : root.findViewById(android.R.id.message);
                if (candidate != null && text.contentEquals(candidate.getText())) return root;
            }
            Thread.sleep(200);
        }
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
        assertFalse("Dialog dismissed", attached[0]);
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
        boolean[] ready = {false};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                TextView button = dialog.findViewById(id);
                ready[0] = button != null && button.getHeight() >= dp(48)
                        && isAppFont(button);
            });
            if (ready[0]) return;
            Thread.sleep(100);
        }
        assertTrue("Action keeps a 48dp target with app font: " + id, ready[0]);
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

    private CheckBox check(View root, int id) {
        CheckBox box = root.findViewById(id);
        assertNotNull("Checkbox present: " + id, box);
        return box;
    }

    private ListView firstList(View root) {
        List<ListView> lists = all(root, ListView.class);
        return lists.isEmpty() ? null : lists.get(0);
    }

    private List<String> rowTexts(View editor) {
        List<String> texts = new ArrayList<>();
        for (View row : rowViews(editor)) {
            TextView label = row.findViewById(R.id.text_label);
            texts.add(label == null ? null : String.valueOf(label.getText()));
        }
        return texts;
    }

    private List<View> rowViews(View editor) {
        ListView list = firstList(editor);
        assertNotNull("Editor list present", list);
        List<View> rows = new ArrayList<>();
        for (int i = 0; i < list.getChildCount(); i++) rows.add(list.getChildAt(i));
        return rows;
    }

    private View rowByText(View editor, String text) {
        for (View row : rowViews(editor)) {
            TextView label = row.findViewById(R.id.text_label);
            if (label != null && text.contentEquals(label.getText())) return row;
        }
        throw new AssertionError("Row missing: " + text);
    }

    private MaterialButton buttonByText(View root, String text) {
        for (MaterialButton button : all(root, MaterialButton.class)) {
            if (text.contentEquals(button.getText())) return button;
        }
        throw new AssertionError("Button missing: " + text);
    }

    private TextView textByValue(View root, String text) {
        for (TextView view : all(root, TextView.class)) {
            if (text.contentEquals(view.getText())) return view;
        }
        throw new AssertionError("Text missing: " + text);
    }

    private boolean isAppFont(TextView view) {
        Typeface font = AppFont.typeface(view.getContext());
        if (font == null) return false;
        Typeface actual = view.getTypeface();
        int style = actual == null ? android.graphics.Typeface.NORMAL : actual.getStyle();
        return android.graphics.Typeface.create(font, style).equals(actual);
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

    private static boolean hasAncestorOfType(View view, Class<? extends View> type) {
        View current = view;
        while (current != null) {
            if (type.isInstance(current.getParent())) return true;
            if (current.getParent() instanceof View parent) current = parent;
            else return false;
        }
        return false;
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
            else if (value instanceof java.util.Set<?> set) {
                java.util.Set<String> strings = new HashSet<>();
                for (Object item : set) strings.add(String.valueOf(item));
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        assertTrue("Preferences restored", edit.commit());
    }
}

package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.editor.dex.adapter.StringAdapter;
import io.github.abdurazaaqmohammed.ui.editor.dex.model.TreeNode;

/**
 * Sibling DexEditorActivity dialogs (§8.60 residue, §8.94): string edit,
 * string filter, replace-all and add-class now use MpFields builder-context
 * construction with localized labels. Regex keep-open and edit-apply flows
 * are exercised; the replace/add execution paths are not run. The
 * three-arg adapter's default hint now resolves the
 * `colorOnSurfaceVariant` token at bind instead of a gray literal.
 */
@SdkSuppress(minSdkVersion = 29)
public class DexStringsDialogsInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity main;
    private DexEditorActivity activity;
    private File dexFile;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private int min48Px;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        min48Px = (int) (48 * context.getResources().getDisplayMetrics().density + 0.5f);

        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false).commit();
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation().executeShellCommand(
                "appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            while (input.read(buffer) != -1) { /* wait for appops */ }
        }

        dexFile = File.createTempFile("dex-strings-dialogs-", ".dex", context.getCacheDir());
        FileDataStore store = new FileDataStore(dexFile);
        try {
            new DexPool(Opcodes.getDefault()).writeTo(store);
        } finally {
            store.close();
        }

        main = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                DexEditorActivity.class.getName(), null, false);
        instrumentation.runOnMainSync(() -> main.startActivity(
                new Intent(main, DexEditorActivity.class)
                        .putExtra("path", dexFile.getPath())
                        .putStringArrayListExtra("SelectedDexFiles",
                                new ArrayList<>(List.of(dexFile.getPath())))));
        Activity opened = instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
        instrumentation.removeMonitor(monitor);
        assertNotNull("DexEditorActivity launched", opened);
        activity = (DexEditorActivity) opened;

        long deadline = SystemClock.uptimeMillis() + 20_000;
        while ((activity.classTree == null
                || !activity.getLifecycle().getCurrentState()
                        .isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))
                && SystemClock.uptimeMillis() < deadline) {
            Thread.sleep(100);
        }
        assertNotNull("Class tree loaded", activity.classTree);
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() {
        instrumentation.runOnMainSync(() -> {
            if (activity != null && !activity.isDestroyed()) activity.finish();
            if (main != null && !main.isDestroyed()) main.finish();
        });
        instrumentation.waitForIdleSync();
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> restore(prefs, prefsBefore));
            instrumentation.waitForIdleSync();
        }
        if (dexFile != null && dexFile.exists()) dexFile.delete();
    }

    @Test public void addClassDialogFieldsAndBrowseTarget() throws Exception {
        TreeNode pkg = new TreeNode("example", "com/example", true);
        instrumentation.runOnMainSync(() -> activity.showAddClassDialog(pkg));

        View dialog = pollDialog(context.getString(R.string.add), 30_000);
        assertNotNull("Add-class dialog shown", dialog);

        List<TextInputLayout> boxes = findAll(dialog, TextInputLayout.class);
        assertEquals("Package and class fields present", 2, boxes.size());
        for (TextInputLayout box : boxes) {
            assertEquals(TextInputLayout.BOX_BACKGROUND_OUTLINE, box.getBoxBackgroundMode());
        }
        assertEquals(context.getString(R.string.dex_add_package_name),
                boxes.get(0).getHint().toString());
        assertEquals("com.example", boxes.get(0).getEditText().getText().toString());
        assertEquals(context.getString(R.string.dex_add_class_name),
                boxes.get(1).getHint().toString());

        ImageView browse = findImageByContentDescription(dialog,
                context.getString(R.string.dex_browse_smali));
        assertNotNull("Browse button present", browse);
        pollMeasured(browse, 10_000);
        assertTrue("Browse target >= 48dp: " + browse.getWidth() + "x" + browse.getHeight(),
                browse.getWidth() >= min48Px && browse.getHeight() >= min48Px);

        // Empty class name: feedback fires and the standard positive action
        // dismisses (pre-existing semantics); no class is created.
        clickButton(dialog, android.R.id.button1);
        assertNull("Add-class dialog dismissed", pollDialog(context.getString(R.string.add), 10_000));
    }

    @Test public void replaceAllDialogFieldsAndSwitch() throws Exception {
        boolean prefMatch = prefs.getBoolean("strings_replace_all_match_case", true);
        SharedPreferences searchPrefs = context.getSharedPreferences("search_prefs", Context.MODE_PRIVATE);
        boolean expected = searchPrefs.getBoolean("strings_replace_all_match_case", true);
        assertEquals(prefMatch, expected);

        instrumentation.runOnMainSync(activity::showStringReplaceAllDialog);
        View dialog = pollDialog(context.getString(R.string.replace_in_all_strings), 30_000);
        assertNotNull("Replace-all dialog shown", dialog);

        List<TextInputLayout> boxes = findAll(dialog, TextInputLayout.class);
        assertEquals(2, boxes.size());
        assertEquals(context.getString(R.string.find), boxes.get(0).getHint().toString());
        assertEquals(context.getString(R.string.replace_with), boxes.get(1).getHint().toString());
        assertNotNull("Find field keeps its history end icon",
                boxes.get(0).getEndIconDrawable());

        MaterialSwitch switchControl = findMaterialSwitch(dialog,
                context.getString(R.string.match_case));
        assertNotNull("Match-case MaterialSwitch present", switchControl);
        assertEquals(expected, switchControl.isChecked());

        clickButton(dialog, android.R.id.button2);
        assertNull("Replace-all dialog dismissed by Cancel",
                pollDialog(context.getString(R.string.replace_in_all_strings), 10_000));
    }

    @Test public void defaultHintColorResolvesVariantToken() throws Exception {
        StringAdapter adapter = new StringAdapter(
                new ArrayList<>(List.of("hello world")), query -> { }, Color.BLACK);
        TextView[] translationHolder = {null};
        instrumentation.runOnMainSync(() -> {
            RecyclerView parent = new RecyclerView(activity);
            parent.setLayoutManager(new LinearLayoutManager(activity));
            RecyclerView.ViewHolder holder = adapter.onCreateViewHolder(parent, 0);
            try {
                for (java.lang.reflect.Method candidate : StringAdapter.class.getMethods()) {
                    if (candidate.getName().equals("onBindViewHolder")
                            && candidate.getParameterCount() == 2
                            && candidate.getParameterTypes()[0] == RecyclerView.ViewHolder.class) {
                        candidate.invoke(adapter, holder, 0);
                        break;
                    }
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            translationHolder[0] =
                    holder.itemView.findViewById(R.id.string_translation);
        });
        TextView translation = translationHolder[0];
        assertNotNull("Translation text present", translation);
        instrumentation.runOnMainSync(() -> {
            assertEquals("Untranslated row shows dash", "\u2014",
                    translation.getText().toString());
            assertEquals("Default hint uses colorOnSurfaceVariant token",
                    MaterialColors.getColor(activity,
                            com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF9E9E9E),
                    translation.getCurrentTextColor());
        });
    }

    @Test public void filterRegexKeepsOpenAndEditApplies() throws Exception {
        StringAdapter adapter = new StringAdapter(
                new ArrayList<>(List.of("hello world", "foo bar")), query -> { }, Color.BLACK);

        // Filter dialog: preserved input id, Material option checkboxes,
        // invalid regex keeps the dialog open.
        instrumentation.runOnMainSync(() -> activity.showStringFilterDialog(adapter));
        View filterDialog = pollDialog(context.getString(R.string.filter_strings), 30_000);
        assertNotNull("Filter dialog shown", filterDialog);
        View filterInput = filterDialog.findViewById(R.id.dex_strings_filter_input);
        assertNotNull("Filter input keeps its stable id", filterInput);
        assertNotNull("Match-case checkbox", findCheckBox(filterDialog,
                context.getString(R.string.match_case)));
        assertNotNull("Regex checkbox", findCheckBox(filterDialog,
                context.getString(R.string.regex)));
        assertNotNull("Exactly-match checkbox", findCheckBox(filterDialog,
                context.getString(R.string.exactly_match)));

        MaterialCheckBox regexBox = findCheckBox(filterDialog, context.getString(R.string.regex));
        instrumentation.runOnMainSync(() -> {
            ((android.widget.EditText) filterInput).setText("[");
            regexBox.setChecked(true);
        });
        clickButton(filterDialog, android.R.id.button1);
        assertNotNull("Dialog stays open on invalid regex",
                pollDialog(context.getString(R.string.filter_strings), 2_000));
        clickButton(filterDialog, android.R.id.button3);
        assertNull("Filter dialog dismissed by Cancel",
                pollDialog(context.getString(R.string.filter_strings), 10_000));

        // Edit dialog (upstream a79d5b767): opens straight into one editable field
        // prefilled with the pending value, OK applies.
        Button btnApply = new Button(activity);
        instrumentation.runOnMainSync(
                () -> activity.showStringEditDialog(adapter, btnApply, "hello world"));
        View editDialog = pollDialog(context.getString(R.string.edit_string), 30_000);
        assertNotNull("Edit-string dialog shown", editDialog);
        List<TextInputLayout> editBoxes = findAll(editDialog, TextInputLayout.class);
        assertEquals(1, editBoxes.size());
        android.widget.EditText pendingInput = editBoxes.get(0).getEditText();
        assertNotNull("Editable input present", pendingInput);
        assertEquals("Input prefilled with original text", "hello world", pendingInput.getText().toString());
        assertEquals(context.getString(R.string.edit_string),
                editBoxes.get(0).getHint().toString());
        instrumentation.runOnMainSync(
                () -> editBoxes.get(0).getEditText().setText("hola mundo"));
        clickButton(editDialog, android.R.id.button1);
        instrumentation.waitForIdleSync();
        assertEquals("hola mundo", adapter.getPendingValue("hello world"));
        assertNull("Edit dialog dismissed after OK",
                pollDialog(context.getString(R.string.edit_string), 10_000));
    }

    private void pollMeasured(View view, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (view.getWidth() == 0 && SystemClock.uptimeMillis() < deadline) {
            Thread.sleep(100);
            instrumentation.waitForIdleSync();
        }
    }

    private View pollDialog(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != activity) continue;
                if (root.findViewById(androidx.appcompat.R.id.alertTitle) != null
                        && findText(root, title) != null) {
                    return root;
                }
            }
            if (timeoutMs <= 0 || SystemClock.uptimeMillis() >= deadline) return null;
            Thread.sleep(200);
        }
    }

    private void clickButton(View dialog, int buttonId) {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(buttonId);
            assertNotNull("Dialog button present: " + buttonId, button);
            button.performClick();
        });
        instrumentation.waitForIdleSync();
    }

    private static MaterialCheckBox findCheckBox(View view, String text) {
        if (view instanceof MaterialCheckBox checkBox && text.contentEquals(checkBox.getText())) {
            return checkBox;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                MaterialCheckBox found = findCheckBox(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static MaterialSwitch findMaterialSwitch(View view, String text) {
        if (view instanceof MaterialSwitch switchControl
                && text.contentEquals(switchControl.getText())) {
            return switchControl;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                MaterialSwitch found = findMaterialSwitch(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static ImageView findImageByContentDescription(View view, String description) {
        if (view instanceof ImageView image && image.getContentDescription() != null
                && description.contentEquals(image.getContentDescription())) {
            return image;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                ImageView found = findImageByContentDescription(group.getChildAt(i), description);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static TextView findText(View view, String text) {
        if (view instanceof TextView textView && text.equals(textView.getText().toString())) {
            return textView;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static <T extends View> T find(View view, Class<T> type) {
        if (type.isInstance(view)) return type.cast(view);
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = find(group.getChildAt(i), type);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static <T extends View> List<T> findAll(View view, Class<T> type) {
        List<T> out = new ArrayList<>();
        collect(view, type, out);
        return out;
    }

    private static <T extends View> void collect(View view, Class<T> type, List<T> out) {
        if (type.isInstance(view)) out.add(type.cast(view));
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                collect(group.getChildAt(i), type, out);
            }
        }
    }

    private static Activity ownerActivity(View root) {
        Context c = root.getContext();
        while (c instanceof android.content.ContextWrapper wrapper) {
            if (c instanceof Activity activity) return activity;
            c = wrapper.getBaseContext();
        }
        return c instanceof Activity activity ? activity : null;
    }

    private static void restore(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Boolean) edit.putBoolean(entry.getKey(), (Boolean) value);
            else if (value instanceof Integer) edit.putInt(entry.getKey(), (Integer) value);
            else if (value instanceof Long) edit.putLong(entry.getKey(), (Long) value);
            else if (value instanceof Float) edit.putFloat(entry.getKey(), (Float) value);
            else if (value instanceof String) edit.putString(entry.getKey(), (String) value);
            else if (value instanceof Set) {
                @SuppressWarnings("unchecked")
                Set<String> strings = (Set<String>) value;
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        edit.commit();
    }
}

package io.github.abdurazaaqmohammed.feature.system;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Dialog;
import android.app.Instrumentation;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.InputMethodManager;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.ListView;
import androidx.core.widget.NestedScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.view.WindowCallbackWrapper;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.system.SetEditActivity;
import io.github.abdurazaaqmohammed.ui.system.SetEditActivity.SettingEntry;
import io.github.abdurazaaqmohammed.ui.system.SetEditActivity.SettingType;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/**
 * Real SetEdit dialogs, using synthetic entries. Opening the page only reads
 * settings/properties. Every write/delete confirmation is canceled; no settings
 * put/delete, setprop, permission grants or other shell writes are executed.
 * Captures edit/add PNGs under external files/setedit-dialogs for parent review.
 */
@SdkSuppress(minSdkVersion = 29)
public class SetEditDialogsInstrumentedTest {

    private static final String WARNED = "pref_warned_setedit_danger";
    private static final String[] TYPES = {"Global", "Secure", "System", "Prop (setprop)"};
    private static final String ORIGINAL = "original value";
    private static final String DRAFT = "  draft 'quoted'\nsecond line  ";
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final Map<String, Integer> defaultStyles = new HashMap<>();
    private Context context;
    private SetEditActivity host;
    private SharedPreferences prefs;
    private SharedPreferences packPrefs;
    private Map<String, ?> defaultsBefore;
    private Map<String, ?> packsBefore;
    private File fontFile;
    private String themeId;
    private boolean customFont;
    private Typeface appTypeface;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        packPrefs = context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE);
        defaultsBefore = new HashMap<>(prefs.getAll());
        packsBefore = new HashMap<>(packPrefs.getAll());
        instrumentation.runOnMainSync(() -> ThemePacks.deactivate(context));
        fontFile = new File(context.getCacheDir(), "setedit-dialog-font.ttf");
        try (InputStream in = context.getAssets().open("fonts/mono.ttf");
             FileOutputStream out = new FileOutputStream(fontFile)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
        }
    }

    @After public void tearDown() {
        finishHost();
        if (defaultsBefore != null) restore(prefs, defaultsBefore);
        if (packsBefore != null) restore(packPrefs, packsBefore);
        if (context != null) {
            ThemePacks.invalidateCachedSnapshot();
            instrumentation.runOnMainSync(() -> {
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (fontFile != null) {
            // Keep external screenshots; only remove the temporary font fixture.
            //noinspection ResultOfMethodCallIgnored
            fontFile.delete();
        }
    }

    @Test public void themesFontsTargetsCopyAndCanceledEditAddConfirmations() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            for (boolean custom : new boolean[]{false, true}) {
                configureAppearance(theme, custom);
                launchHost();
                View warning = requireDialog(context.getString(R.string.safety_warning_title));
                instrumentation.runOnMainSync(() -> {
                    assertEquals("Requested theme applied", theme, ThemeRegistry.appliedBaseId(host));
                    assertEquals("Requested night mode applied",
                            BuiltInThemes.LIGHT_ID.equals(theme) ? Configuration.UI_MODE_NIGHT_NO
                                    : Configuration.UI_MODE_NIGHT_YES,
                            host.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK);
                    assertDialogChrome(warning, "warning");
                    TextView message = warning.findViewById(R.id.tvWarningMessage);
                    assertEquals(context.getString(R.string.setedit_open_warning), message.getText());
                    assertFont("warning/body", message);
                    MaterialCheckBox checkbox = warning.findViewById(R.id.cbDontShowAgain);
                    assertNotNull("Shared warning checkbox and ID retained", checkbox);
                    assertEquals(context.getString(R.string.warning_dont_show_again), checkbox.getText());
                    assertFalse("Warning suppression defaults off", checkbox.isChecked());
                    assertFont("warning/checkbox", checkbox);
                    checkbox.requestRectangleOnScreen(new Rect(0, 0,
                            checkbox.getWidth(), checkbox.getHeight()), true);
                    assertTargetFits(checkbox);
                });
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
                instrumentation.waitForIdleSync();
                instrumentation.runOnMainSync(() -> assertTrue("Opening warning cannot be canceled", warning.isShown()));
                clickButton(warning, android.R.id.button1);
                waitForPageRead();
                assertFalse("Unchecked Proceed keeps the warning preference off", prefs.getBoolean(WARNED, false));
                int entryCount = entryCount();
                SettingEntry entry = new SettingEntry(SettingType.GLOBAL, "mp_dialog_sample", ORIGINAL);

                // Capture both forms before exercising copy (and its Toast overlay).
                View edit = openEdit(entry);
                assertEditForm(edit, entry);
                capture(edit, screenshotName(theme, custom, "edit"));
                clickButton(edit, android.R.id.button2);
                assertClosed(edit);

                View add = openAdd();
                assertAddForm(add);
                setAddDraft(add, "  mp_dialog_added  ", DRAFT);
                capture(add, screenshotName(theme, custom, "add"));
                clickButton(add, android.R.id.button1);
                View addWrite = requireWriteConfirmation("Global", "mp_dialog_added", DRAFT);
                assertClosed(add);
                instrumentation.runOnMainSync(() -> assertDialogChrome(addWrite, "write"));
                clickButton(addWrite, android.R.id.button2);
                assertClosed(addWrite);
                assertUnchanged(entry, entryCount);

                edit = openEdit(entry);
                TextInputEditText input = all(edit, TextInputEditText.class).get(0);
                instrumentation.runOnMainSync(() -> input.setText(DRAFT));
                hideIme(edit);
                MaterialButton copyKey = (MaterialButton) text(edit, copyLabel(true));
                MaterialButton copyValue = (MaterialButton) text(edit, copyLabel(false));
                tapBottom(copyKey);
                assertClipboard(entry.key);
                tapBottom(copyValue);
                assertClipboard(ORIGINAL);
                View copiedEdit = edit;
                instrumentation.runOnMainSync(() -> {
                    assertTrue("Copy keeps the edit dialog open", copiedEdit.isShown());
                    assertEquals("Copy preserves the unsaved draft", DRAFT, input.getText().toString());
                    assertSame("Draft keeps intentional monospace", Typeface.MONOSPACE, input.getTypeface());
                });
                clickButton(edit, android.R.id.button1);
                View editWrite = requireWriteConfirmation("Global", entry.key, DRAFT);
                assertClosed(edit);
                instrumentation.runOnMainSync(() -> assertDialogChrome(editWrite, "write"));
                clickButton(editWrite, android.R.id.button2);
                assertClosed(editWrite);
                assertUnchanged(entry, entryCount);

                edit = openEdit(entry);
                clickButton(edit, android.R.id.button3);
                View delete = requireDialog(context.getString(R.string.delete));
                assertClosed(edit);
                instrumentation.runOnMainSync(() -> {
                    assertDialogChrome(delete, "delete");
                    assertEquals(ar() ? "هل أنت متأكد من حذف الإعداد " + entry.key + "؟"
                                    : "Delete setting " + entry.key + "?",
                            ((TextView) delete.findViewById(android.R.id.message)).getText().toString());
                    assertEquals(context.getString(R.string.yes),
                            ((TextView) delete.findViewById(android.R.id.button1)).getText().toString());
                    assertEquals(context.getString(android.R.string.no),
                            ((TextView) delete.findViewById(android.R.id.button2)).getText().toString());
                });
                clickButton(delete, android.R.id.button2);
                assertClosed(delete);
                assertUnchanged(entry, entryCount);
                finishHost();
            }
        }
    }

    @Test public void addTypeMappingEmptyKeyAndCancelKeepExistingSemantics() throws Exception {
        configureAppearance(BuiltInThemes.LIGHT_ID, false);
        launchHost();
        clickButton(requireDialog(context.getString(R.string.safety_warning_title)), android.R.id.button1);
        waitForPageRead();
        int before = entryCount();
        SettingType[] types = SettingType.values();
        for (int index = 0; index < types.length; index++) {
            View add = openAdd();
            MaterialAutoCompleteTextView select = all(add, MaterialAutoCompleteTextView.class).get(0);
            assertEquals("Global remains the default independent of earlier choices", "Global", select.getText().toString());
            choose(select, (index + 1) % types.length);
            choose(select, index); // Reopening must still offer all four entries.
            String key = "mp_dialog_" + types[index].alias;
            String value = index == 3 ? "" : DRAFT;
            setAddDraft(add, "  " + key + "  ", value);
            clickButton(add, android.R.id.button1);
            View write = requireWriteConfirmation(TYPES[index], key, value);
            assertClosed(add);
            clickButton(write, android.R.id.button2);
            assertClosed(write);
            assertEquals("Canceled add does not create an entry", before, entryCount());
        }

        View empty = openAdd();
        setAddDraft(empty, " \t ", "ignored");
        clickButton(empty, android.R.id.button1);
        assertClosed(empty); // Existing builder callback dismisses even on empty-key Toast.
        instrumentation.runOnMainSync(() -> assertTrue("Empty key never opens a write confirmation",
                findDialog(context.getString(R.string.setedit_write_confirm_title)) == null));
        assertEquals("Empty key does not create an entry", before, entryCount());

        View canceled = openAdd();
        setAddDraft(canceled, "mp_dialog_canceled", DRAFT);
        clickButton(canceled, android.R.id.button2);
        assertClosed(canceled);
        View back = openAdd();
        instrumentation.runOnMainSync(() -> {
            assertEquals("Canceled key draft is discarded", "", keyField(back).getEditText().getText().toString());
            assertEquals("Canceled value draft is discarded", "", valueField(back).getEditText().getText().toString());
        });
        hideIme(back);
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        assertClosed(back);

        SettingEntry prop = new SettingEntry(SettingType.PROP, "debug.mp_dialog_fixture", ORIGINAL);
        View editProp = openEdit(prop);
        instrumentation.runOnMainSync(() -> {
            View delete = editProp.findViewById(android.R.id.button3);
            assertTrue("Properties still have no Delete action", delete == null || delete.getVisibility() != View.VISIBLE);
            all(editProp, TextInputEditText.class).get(0).setText("");
        });
        clickButton(editProp, android.R.id.button1);
        View writeProp = requireWriteConfirmation("Prop (setprop)", prop.key, "");
        assertClosed(editProp);
        clickButton(writeProp, android.R.id.button2);
        assertClosed(writeProp);
        assertUnchanged(prop, before);

        View canceledEdit = openEdit(prop);
        instrumentation.runOnMainSync(() -> all(canceledEdit, TextInputEditText.class).get(0).setText(DRAFT));
        clickButton(canceledEdit, android.R.id.button2);
        assertClosed(canceledEdit);
        View reopened = openEdit(prop);
        instrumentation.runOnMainSync(() -> assertEquals("Cancel discards the edit draft", ORIGINAL,
                all(reopened, TextInputEditText.class).get(0).getText().toString()));
        clickButton(reopened, android.R.id.button2);
        assertUnchanged(prop, before);
    }

    @Test public void longEditValueScrollsInsideConstrainedDialog() throws Exception {
        configureAppearance(BuiltInThemes.LIGHT_ID, false);
        launchHost();
        clickButton(requireDialog(context.getString(R.string.safety_warning_title)), android.R.id.button1);
        waitForPageRead();
        StringBuilder value = new StringBuilder();
        for (int line = 0; line < 30; line++) value.append("value line ").append(line).append('\n');
        SettingEntry entry = new SettingEntry(SettingType.GLOBAL, "mp_long_value", value.toString());
        View edit = openEdit(entry);
        EditText input = all(edit, TextInputEditText.class).get(0);
        View ancestor = input;
        while (!(ancestor instanceof NestedScrollView)) ancestor = (View) ancestor.getParent();
        NestedScrollView body = (NestedScrollView) ancestor;
        instrumentation.runOnMainSync(() -> {
            ViewGroup.LayoutParams params = body.getLayoutParams();
            params.height = dp(200);
            body.setLayoutParams(params);
            input.setSelection(0);
            input.scrollTo(0, 0);
        });
        await("Constrained body laid out", () -> !body.isLayoutRequested() && body.getHeight() == dp(200));
        instrumentation.runOnMainSync(() -> body.fullScroll(View.FOCUS_DOWN));
        instrumentation.waitForIdleSync();
        int[] before = new int[2];
        float[] points = new float[3];
        instrumentation.runOnMainSync(() -> {
            assertTrue("Outer body overflows", body.getScrollY() > 0);
            assertTrue("Value has further lines", input.canScrollVertically(1));
            assertTargetFits(input);
            before[0] = input.getScrollY();
            before[1] = body.getScrollY();
            int[] at = new int[2];
            input.getLocationOnScreen(at);
            points[0] = at[0] + input.getWidth() / 2f;
            points[1] = at[1] + input.getHeight() - dp(16);
            points[2] = at[1] + dp(16);
        });
        long down = SystemClock.uptimeMillis();
        for (int step = 0; step <= 12; step++) {
            int action = step == 0 ? MotionEvent.ACTION_DOWN
                    : step == 12 ? MotionEvent.ACTION_UP : MotionEvent.ACTION_MOVE;
            float y = points[1] + (points[2] - points[1]) * step / 12f;
            MotionEvent event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, points[0], y, 0);
            try { instrumentation.sendPointerSync(event); }
            finally { event.recycle(); }
            SystemClock.sleep(16);
        }
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> {
            assertTrue("Swipe scrolls the six-line value editor", input.getScrollY() > before[0]);
            assertTrue("Outer body remains effectively fixed during editor swipe",
                    Math.abs(body.getScrollY() - before[1]) <= 1);
            assertEquals("Scrolling preserves value", value.toString(), input.getText().toString());
            assertEquals("Scrolling preserves six-line cap", 6, input.getMaxLines());
        });
        clickButton(edit, android.R.id.button2);
        assertEquals("Canceled long edit preserves original", value.toString(), entry.value);
    }

    @Test public void checkedOpeningWarningPreferenceSkipsNextLaunch() throws Exception {
        configureAppearance(BuiltInThemes.LIGHT_ID, false);
        launchHost();
        View warning = requireDialog(context.getString(R.string.safety_warning_title));
        MaterialCheckBox checkbox = warning.findViewById(R.id.cbDontShowAgain);
        instrumentation.runOnMainSync(() -> {
            checkbox.requestRectangleOnScreen(new Rect(0, 0, checkbox.getWidth(), checkbox.getHeight()), true);
            assertTargetFits(checkbox);
            checkbox.performClick();
            assertTrue("Suppression checked", checkbox.isChecked());
        });
        assertFalse("Checking alone does not save suppression", prefs.getBoolean(WARNED, false));
        clickButton(warning, android.R.id.button1);
        assertClosed(warning);
        waitForPageRead();
        assertTrue("Proceed persists the existing preference key", prefs.getBoolean(WARNED, false));
        finishHost();
        launchHost();
        waitForPageRead();
        instrumentation.runOnMainSync(() -> assertTrue("Suppressed warning bypassed on next onCreate",
                findDialog(context.getString(R.string.safety_warning_title)) == null));
        View add = openAdd();
        clickButton(add, android.R.id.button2);
        assertClosed(add);
    }

    private void configureAppearance(String theme, boolean custom) {
        finishHost();
        themeId = theme;
        customFont = custom;
        SharedPreferences.Editor edit = prefs.edit().putString(ThemeRegistry.PREF_KEY, theme)
                .remove(ThemeRegistry.ACCENT_PREF_KEY).remove(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY)
                .remove(WARNED).putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false).putString("working_mode", "non_root");
        if (custom) edit.putString(AppFont.PREF_KEY, fontFile.getAbsolutePath());
        else edit.remove(AppFont.PREF_KEY);
        assertTrue("Appearance preferences saved", edit.commit());
        instrumentation.runOnMainSync(() -> {
            AppFont.invalidate();
            ThemeRegistry.reload(context);
        });
        appTypeface = custom ? AppFont.typeface(context) : Typeface.DEFAULT;
        assertNotNull("Requested font loads", appTypeface);
        if (custom) {
            assertFalse("Fixture differs from default font", Typeface.DEFAULT.equals(appTypeface));
            assertFalse("Fixture differs from intentional data font", Typeface.MONOSPACE.equals(appTypeface));
        }
    }

    private void launchHost() {
        host = (SetEditActivity) instrumentation.startActivitySync(new Intent(context, SetEditActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    private void finishHost() {
        SetEditActivity closing = host;
        if (closing != null && !closing.isDestroyed()) {
            instrumentation.runOnMainSync(() -> {
                dismissHostDialogs(closing);
                closing.finishAndRemoveTask();
            });
            try {
                await("SetEdit host did not finish destroying", closing::isDestroyed);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError("Interrupted while closing SetEdit host", e);
            }
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private void waitForPageRead() throws InterruptedException {
        try {
            // The two existing su reads can each wait for a Magisk denial prompt.
            await("Read-only page load did not finish", 45_000,
                    () -> host.findViewById(R.id.progressBar).getVisibility() != View.VISIBLE
                            && host.hasWindowFocus());
        } catch (AssertionError timeout) {
            AtomicReference<String> state = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> state.set("progress="
                    + host.findViewById(R.id.progressBar).getVisibility()
                    + ", focus=" + host.hasWindowFocus()
                    + ", lifecycle=" + host.getLifecycle().getCurrentState()
                    + ", finishing=" + host.isFinishing()
                    + ", destroyed=" + host.isDestroyed()));
            throw new AssertionError("Read-only page load timed out after 45s: " + state.get(), timeout);
        }
    }

    /** Best-effort cleanup of owned dialog windows, including after a failed assertion. */
    private void dismissHostDialogs(SetEditActivity closing) {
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
                // Some platform builds hide the DecorView owner; destruction still follows.
            }
        }
    }

    private View openEdit(SettingEntry entry) throws Exception {
        instrumentation.runOnMainSync(() -> {
            try {
                Method method = SetEditActivity.class.getDeclaredMethod("showEditDialog", SettingEntry.class);
                method.setAccessible(true);
                method.invoke(host, entry);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError("Cannot show the real edit dialog", e);
            }
        });
        View root = requireDialog(ar() ? "تعديل الإعداد" : "Edit Setting");
        hideIme(root);
        return root;
    }

    private View openAdd() throws Exception {
        instrumentation.runOnMainSync(() -> assertTrue("Real Add action handled",
                host.findViewById(R.id.fabAdd).performClick()));
        View root = requireDialog(context.getString(R.string.add_setting));
        hideIme(root);
        return root;
    }

    private void assertEditForm(View root, SettingEntry entry) {
        instrumentation.runOnMainSync(() -> {
            assertDialogChrome(root, "edit");
            assertEquals("One outlined value editor", 1, all(root, TextInputLayout.class).size());
            TextInputLayout value = all(root, TextInputLayout.class).get(0);
            assertEquals(ar() ? "أدخل القيمة…" : "Enter value…", value.getHint().toString());
            assertOutlined(value);
            assertSame("Value keeps intentional monospace", Typeface.MONOSPACE, value.getEditText().getTypeface());
            assertEquals("Original value seeded", entry.value, value.getEditText().getText().toString());
            assertEquals("Existing six-line cap retained", 6, value.getEditText().getMaxLines());
            TextView key = text(root, " " + entry.key);
            assertNotNull("Exact key shown", key);
            assertEquals("Key keeps bold monospace", Typeface.create(Typeface.MONOSPACE, Typeface.BOLD), key.getTypeface());
            TextView badge = text(root, entry.type.displayName);
            assertNotNull("Table name retained", badge);
            assertEquals("Table name stays bold", Typeface.BOLD, badge.getTypeface().getStyle());
            assertFont("edit/badge", badge);
            assertEquals("Dialog badge inherits theme token", MaterialColors.getColor(host,
                    com.google.android.material.R.attr.colorOnSecondaryContainer, 0), badge.getCurrentTextColor());
            for (boolean keyAction : new boolean[]{true, false}) {
                TextView action = text(root, copyLabel(keyAction));
                assertTrue("Copy uses a Material action", action instanceof MaterialButton);
                assertTargetFits(action);
                assertFont("edit/copy-" + keyAction, action);
            }
        });
    }

    private void assertAddForm(View root) {
        instrumentation.runOnMainSync(() -> {
            assertDialogChrome(root, "add");
            assertEquals("Type/key/value outlined controls", 3, all(root, TextInputLayout.class).size());
            assertTrue("Platform spinner replaced", all(root, Spinner.class).isEmpty());
            for (TextInputLayout field : all(root, TextInputLayout.class)) assertOutlined(field);
            MaterialAutoCompleteTextView select = all(root, MaterialAutoCompleteTextView.class).get(0);
            assertEquals("Existing default type retained", "Global", select.getText().toString());
            assertTrue("Type is select-only", select.getKeyListener() == null);
            assertEquals("All choices retained", TYPES.length, select.getAdapter().getCount());
            for (int i = 0; i < TYPES.length; i++) assertEquals(TYPES[i], select.getAdapter().getItem(i).toString());
            assertFont("add/type", select);
            for (TextInputEditText input : all(root, TextInputEditText.class)) {
                assertSame("Key/value retain intentional monospace", Typeface.MONOSPACE, input.getTypeface());
            }
            assertEquals("Key placeholder retained", ar() ? "اسم الإعداد" : "Setting name",
                    keyField(root).getPlaceholderText().toString());
            assertEquals("Value placeholder retained", ar() ? "أدخل القيمة…" : "Enter value…",
                    valueField(root).getPlaceholderText().toString());
        });
    }

    private void assertOutlined(TextInputLayout field) {
        assertEquals("Field is outlined", TextInputLayout.BOX_BACKGROUND_OUTLINE, field.getBoxBackgroundMode());
        EditText input = field.getEditText();
        assertNotNull("Field has an editor", input);
        assertTargetFits(input);
        assertEquals("Field inherits the applied surface text token", MaterialColors.getColor(host,
                com.google.android.material.R.attr.colorOnSurface, 0), input.getCurrentTextColor());
        AccessibilityNodeInfo node = input.createAccessibilityNodeInfo();
        try {
            assertTrue("Editor is focusable", node.isFocusable());
            assertTrue("Editor is enabled", node.isEnabled());
            assertEquals("Outlined label is exposed to accessibility", field.getHint().toString(),
                    node.getHintText() == null ? null : node.getHintText().toString());
        } finally {
            node.recycle();
        }
    }

    private void assertDialogChrome(View root, String name) {
        assertFont(name + "/title", root.findViewById(androidx.appcompat.R.id.alertTitle));
        TextView message = root.findViewById(android.R.id.message);
        if (message != null && message.getVisibility() == View.VISIBLE) assertFont(name + "/message", message);
        for (int id : new int[]{android.R.id.button1, android.R.id.button2, android.R.id.button3}) {
            TextView button = root.findViewById(id);
            if (button == null || button.getVisibility() != View.VISIBLE) continue;
            assertTargetFits(button);
            assertFont(name + "/" + id, button);
        }
    }

    private void assertFont(String name, TextView text) {
        assertNotNull("Text present: " + name, text);
        assertNotNull("Typeface present: " + name, text.getTypeface());
        String key = themeId + "/" + name;
        if (customFont) {
            assertNotNull("Default-theme emphasis captured: " + key, defaultStyles.get(key));
            int style = defaultStyles.get(key);
            assertEquals("Emphasis retained: " + key, style, text.getTypeface().getStyle());
            assertEquals("Selected font used: " + key, Typeface.create(appTypeface, style), text.getTypeface());
        } else {
            defaultStyles.put(key, text.getTypeface().getStyle());
        }
    }

    private void setAddDraft(View root, String key, String value) {
        instrumentation.runOnMainSync(() -> {
            keyField(root).getEditText().setText(key);
            valueField(root).getEditText().setText(value);
        });
        instrumentation.waitForIdleSync();
    }

    private static TextInputLayout keyField(View root) {
        return field(root, ar() ? "المفتاح (Key):" : "Key:");
    }

    private static TextInputLayout valueField(View root) {
        return field(root, ar() ? "القيمة (Value):" : "Value:");
    }

    private static TextInputLayout field(View root, String label) {
        for (TextInputLayout field : all(root, TextInputLayout.class)) {
            if (label.contentEquals(field.getHint())) return field;
        }
        throw new AssertionError("Missing field " + label);
    }

    private View requireWriteConfirmation(String table, String key, String value) throws Exception {
        View root = requireDialog(context.getString(R.string.setedit_write_confirm_title));
        instrumentation.runOnMainSync(() -> {
            assertEquals("Confirmation names exact table, trimmed key and unchanged value",
                    context.getString(R.string.setedit_write_confirm_msg, table, key, value),
                    ((TextView) root.findViewById(android.R.id.message)).getText().toString());
            assertEquals("Write confirmation keeps Yes", context.getString(R.string.yes),
                    ((TextView) root.findViewById(android.R.id.button1)).getText().toString());
            assertEquals("Write confirmation keeps Cancel", context.getString(android.R.string.cancel),
                    ((TextView) root.findViewById(android.R.id.button2)).getText().toString());
        });
        return root;
    }

    /** Safety guard: this test helper never clicks Yes on a write/delete confirmation. */
    private void clickButton(View root, int id) {
        instrumentation.runOnMainSync(() -> {
            TextView title = root.findViewById(androidx.appcompat.R.id.alertTitle);
            String name = title.getText().toString();
            if (id == android.R.id.button1) {
                assertFalse("Never confirm a system write", context.getString(R.string.setedit_write_confirm_title).equals(name));
                assertFalse("Never confirm a system delete", context.getString(R.string.delete).equals(name));
            }
            View button = root.findViewById(id);
            assertNotNull("Dialog button present", button);
            assertTargetFits(button);
            assertTrue("Dialog button handled", button.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    /** Uses the real exposed-dropdown window and a laid-out option, including on reopen. */
    private void choose(MaterialAutoCompleteTextView input, int position) throws Exception {
        instrumentation.runOnMainSync(() -> {
            input.requestFocus();
            input.requestRectangleOnScreen(new Rect(0, 0, input.getWidth(), input.getHeight()), true);
            assertTrue("Type dropdown opens", input.performClick());
        });
        AtomicReference<ListView> found = new AtomicReference<>();
        await("Type dropdown did not appear", () -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                for (ListView list : all(root, ListView.class)) {
                    if (!list.isShown() || list.getAdapter() == null || list.getAdapter().getCount() != TYPES.length) continue;
                    boolean matches = true;
                    for (int i = 0; i < TYPES.length; i++) matches &= TYPES[i].equals(list.getAdapter().getItem(i).toString());
                    if (matches) {
                        found.set(list);
                        return true;
                    }
                }
            }
            return false;
        });
        instrumentation.runOnMainSync(() -> found.get().setSelection(position));
        await("Type option did not lay out", () -> {
            ListView list = found.get();
            View row = list.getChildAt(position - list.getFirstVisiblePosition());
            return row != null && row.isLaidOut() && !row.isLayoutRequested();
        });
        instrumentation.runOnMainSync(() -> {
            ListView list = found.get();
            View row = list.getChildAt(position - list.getFirstVisiblePosition());
            assertTrue("Type option selected", list.performItemClick(row, position, list.getAdapter().getItemId(position)));
            assertEquals("Displayed selection follows choice", TYPES[position], input.getText().toString());
        });
        instrumentation.waitForIdleSync();
    }

    private void assertClipboard(String expected) {
        instrumentation.runOnMainSync(() -> {
            ClipboardManager clipboard = (ClipboardManager) host.getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData clip = clipboard.getPrimaryClip();
            assertNotNull("Copy populated clipboard", clip);
             assertEquals("Exact original data copied", expected, clip.getItemAt(0).getText().toString());
        });
    }

    private void assertUnchanged(SettingEntry entry, int count) {
        instrumentation.runOnMainSync(() -> {
            assertEquals("Canceled operation keeps the entry value", ORIGINAL, entry.value);
            assertEquals("Canceled operation leaves the page idle", View.GONE,
                    host.findViewById(R.id.progressBar).getVisibility());
        });
        assertEquals("Canceled operation keeps the loaded entry count", count, entryCount());
    }

    private int entryCount() {
        AtomicReference<Integer> count = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                Field field = SetEditActivity.class.getDeclaredField("allEntries");
                field.setAccessible(true);
                count.set(((List<?>) field.get(host)).size());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        return count.get();
    }

    private View requireDialog(String title) throws InterruptedException {
        AtomicReference<View> found = new AtomicReference<>();
        await("Dialog did not become ready: " + title, () -> {
            View root = findDialog(title);
            if (root == null || !root.hasWindowFocus() || !root.isLaidOut() || root.isLayoutRequested()) return false;
            View button = root.findViewById(android.R.id.button1);
            if (button == null || button.getHeight() < dp(48) || button.isLayoutRequested()) return false;
            found.set(root);
            return true;
        });
        View root = found.get();
        awaitStableGeometry(root, false);
        return root;
    }

    private View findDialog(String title) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || !root.isShown()) continue;
            TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
            if (candidate != null && title.contentEquals(candidate.getText())) return root;
        }
        return null;
    }

    private void assertClosed(View root) throws InterruptedException {
        await("Dialog was not dismissed", () -> !root.isAttachedToWindow() || !root.isShown());
    }

    private void await(String failure, BooleanSupplier ready) throws InterruptedException {
        await(failure, 15_000, ready);
    }

    private void await(String failure, long timeoutMs, BooleanSupplier ready) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> result = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> result.set(ready.getAsBoolean()));
            if (result.get()) return;
            Thread.sleep(100);
        }
        throw new AssertionError(failure);
    }

    /** Layout-idle alone does not settle window enter/IME transforms. Keep exact bounds checks. */
    private void awaitStableGeometry(View root, boolean includeFields) throws InterruptedException {
        AtomicReference<List<Rect>> previous = new AtomicReference<>();
        AtomicReference<String> unsettled = new AtomicReference<>("bounds keep moving");
        long[] stableSince = {0};
        try {
        await("Dialog geometry did not settle to untransformed bounds", () -> {
            List<View> targets = new ArrayList<>();
            targets.add(root.findViewById(androidx.appcompat.R.id.alertTitle));
            for (int id : new int[]{android.R.id.button1, android.R.id.button2, android.R.id.button3}) {
                View button = root.findViewById(id);
                if (button != null && button.getVisibility() == View.VISIBLE) targets.add(button);
            }
            if (includeFields) {
                targets.addAll(all(root, EditText.class));
                for (MaterialButton button : all(root, MaterialButton.class)) {
                    if (button.getVisibility() == View.VISIBLE) targets.add(button);
                }
            }
            List<Rect> bounds = new ArrayList<>();
            for (View target : targets) {
                Rect visible = new Rect();
                if (target == null || !target.isShown() || !target.isLaidOut()
                        || target.isLayoutRequested() || target.getWidth() <= 0 || target.getHeight() <= 0
                        || !intrinsicVisibleRect(target, visible)
                        || visible.width() != target.getWidth() || visible.height() != target.getHeight()) {
                    previous.set(null);
                    stableSince[0] = 0;
                    unsettled.set(target == null ? "missing target" : target.getClass().getSimpleName()
                            + " text=" + (target instanceof TextView text ? text.getText() : "")
                            + " measured=" + target.getWidth() + "x" + target.getHeight()
                            + " visible=" + visible + " shown=" + target.isShown()
                            + " layoutRequested=" + target.isLayoutRequested());
                    return false;
                }
                bounds.add(visible);
            }
            if (!bounds.equals(previous.get())) {
                previous.set(bounds);
                stableSince[0] = SystemClock.uptimeMillis();
                return false;
            }
            return SystemClock.uptimeMillis() - stableSince[0] >= 200;
        });
        } catch (AssertionError failure) {
            throw new AssertionError("Dialog geometry: " + unsettled.get(), failure);
        }
    }

    private void assertTargetFits(View view) {
        assertNotNull("Target present", view);
        assertTrue("Measured target width is at least 48dp", view.getWidth() >= dp(48));
        assertTrue("Measured target height is at least 48dp", view.getHeight() >= dp(48));
        Rect visible = new Rect();
        assertTrue("Target is visible", intrinsicVisibleRect(view, visible));
        assertEquals("Target fits horizontally", view.getWidth(), visible.width());
        assertEquals("Target fits vertically", view.getHeight(), visible.height());
        if (view instanceof TextView text && !(view instanceof EditText)) {
            assertNotNull("Action text laid out", text.getLayout());
            for (int line = 0; line < text.getLineCount(); line++) {
                assertEquals("Action text not ellipsized", 0, text.getLayout().getEllipsisCount(line));
            }
            assertTrue("Action text fits vertically", text.getLayout().getHeight()
                    <= text.getHeight() - text.getCompoundPaddingTop() - text.getCompoundPaddingBottom());
        }
    }

    private static boolean intrinsicVisibleRect(View target, Rect visible) {
        // Material's TextInputEditText reports its TextInputLayout's global bounds.
        // Start with the child viewport and retain ancestor clipping/transforms.
        visible.set(0, 0, target.getWidth(), target.getHeight());
        return target.isShown() && target.getParent() != null
                && target.getParent().getChildVisibleRect(target, visible, null);
    }

    private void tapBottom(View view) {
        float[] point = new float[2];
        instrumentation.runOnMainSync(() -> {
            assertTargetFits(view);
            int[] at = new int[2];
            view.getLocationOnScreen(at);
            point[0] = at[0] + view.getWidth() / 2f;
            point[1] = at[1] + view.getHeight() - dp(2);
        });
        long down = SystemClock.uptimeMillis();
        for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
            MotionEvent event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, point[0], point[1], 0);
            try { instrumentation.sendPointerSync(event); }
            finally { event.recycle(); }
        }
        instrumentation.waitForIdleSync();
    }

    private void hideIme(View root) throws InterruptedException {
        instrumentation.runOnMainSync(() -> {
            InputMethodManager ime = (InputMethodManager) host.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (ime != null) ime.hideSoftInputFromWindow(root.getWindowToken(), 0);
        });
        await("Keyboard did not hide for dialog checks", () -> {
            WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(root);
            return (insets == null || !insets.isVisible(WindowInsetsCompat.Type.ime()))
                    && !root.isLayoutRequested();
        });
        awaitStableGeometry(root, true);
    }

    private void capture(View root, String filename) throws Exception {
        hideIme(root);
        instrumentation.runOnMainSync(() -> {
            NestedScrollView scroll = all(root, NestedScrollView.class).get(0);
            scroll.fullScroll(View.FOCUS_UP);
        });
        instrumentation.waitForIdleSync();
        float scale = android.provider.Settings.Global.getFloat(context.getContentResolver(),
                android.provider.Settings.Global.WINDOW_ANIMATION_SCALE, 1f);
        SystemClock.sleep(Math.min(2000, Math.max(0, Math.round(400 * scale))));
        Bitmap screenshot = instrumentation.getUiAutomation().takeScreenshot();
        assertNotNull("Screenshot available: " + filename, screenshot);
        try {
            File external = context.getExternalFilesDir(null);
            assertNotNull("App external files directory available", external);
            File directory = new File(external, "setedit-dialogs");
            assertTrue("Screenshot directory available", directory.isDirectory() || directory.mkdirs());
            try (FileOutputStream output = new FileOutputStream(new File(directory, filename))) {
                assertTrue("PNG saved: " + filename, screenshot.compress(Bitmap.CompressFormat.PNG, 100, output));
            }
        } finally {
            screenshot.recycle();
        }
    }

    private static String screenshotName(String theme, boolean custom, String dialog) {
        String name = BuiltInThemes.LIGHT_ID.equals(theme) ? "light"
                : BuiltInThemes.DARK_ID.equals(theme) ? "dark" : "black";
        return name + "-" + (custom ? "custom" : "default") + "-" + dialog + ".png";
    }

    private int dp(int value) {
        return Math.round(value * host.getResources().getDisplayMetrics().density);
    }

    private static boolean ar() {
        return "ar".equals(Locale.getDefault().getLanguage());
    }

    private static String copyLabel(boolean key) {
        return "📋 " + (key ? (ar() ? "نسخ المفتاح" : "Copy Key") : (ar() ? "نسخ القيمة" : "Copy Value"));
    }

    private static TextView text(View view, String expected) {
        for (TextView candidate : all(view, TextView.class)) {
            if (expected.contentEquals(candidate.getText())) return candidate;
        }
        return null;
    }

    private static <T extends View> List<T> all(View root, Class<T> type) {
        List<T> found = new ArrayList<>();
        if (type.isInstance(root)) found.add(type.cast(root));
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) found.addAll(all(group.getChildAt(i), type));
        }
        return found;
    }

    private static Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof ContextWrapper wrapper) {
            if (owner instanceof Activity activity) return activity;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof Activity activity ? activity : null;
    }

    private static void restore(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            String key = entry.getKey();
            if (value instanceof Boolean flag) edit.putBoolean(key, flag);
            else if (value instanceof Integer number) edit.putInt(key, number);
            else if (value instanceof Long number) edit.putLong(key, number);
            else if (value instanceof Float number) edit.putFloat(key, number);
            else if (value instanceof String string) edit.putString(key, string);
            else if (value instanceof Set<?> set) {
                Set<String> strings = new HashSet<>();
                for (Object item : set) strings.add((String) item);
                edit.putStringSet(key, strings);
            }
        }
        assertTrue("Preferences restored", edit.commit());
    }
}

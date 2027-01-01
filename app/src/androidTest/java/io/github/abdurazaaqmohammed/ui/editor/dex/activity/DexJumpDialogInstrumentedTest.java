package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityEvent;
import android.view.inspector.WindowInspector;
import android.widget.CompoundButton;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.widget.SwitchCompat;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

import io.github.abdurazaaqmohammed.ui.editor.dex.adapter.TreeAdapter;
import io.github.abdurazaaqmohammed.ui.editor.dex.model.TreeNode;

/**
 * DexEditorActivity jump-to-line dialog (Wave E): shared
 * {@code BaseDialog}/{@code MpFields.outlinedText} construction with the
 * enter-line label, a dynamic {@code 1<midline-ellipsis>N} placeholder,
 * numeric input and keep-open {@code TextInputLayout} errors. A valid line
 * dismisses the dialog and moves the smali editor cursor.
 */
@SdkSuppress(minSdkVersion = 29)
public class DexJumpDialogInstrumentedTest {

    private static final String TYPE = "Lcom/example/Foo;";
    // ClassTree strips the L...; decoration (initClassMap keys) and tree
    // clicks call openClass(node.getFullName()), so the editor only finds
    // the class by its internal name; the descriptor stays empty-loaded.
    private static final String OPEN_NAME = "com/example/Foo";
    private static final String BAR_TYPE = "Lcom/example/Bar;";
    private static final String BAR_NAME = "com/example/Bar";

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity main;
    private DexEditorActivity activity;
    private File dexFile;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));

        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // Same non-root fixture posture as DexRenameDialogInstrumentedTest.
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

        dexFile = File.createTempFile("dex-jump-dialog-", ".dex", context.getFilesDir());
        FileDataStore store = new FileDataStore(dexFile);
        try {
            DexPool pool = new DexPool(Opcodes.getDefault());
            pool.internClass(new ImmutableClassDef(
                    TYPE,
                    AccessFlags.PUBLIC.getValue(),
                    "Ljava/lang/Object;",
                    null,
                    null,
                    null,
                    null,
                    List.of(fooMethod())));
            pool.writeTo(store);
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
        assertTrue("Dex editor resumed", activity.getLifecycle().getCurrentState()
                .isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED));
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

    @Test public void jumpToLineDialogValidationAndDismiss() throws Exception {
        instrumentation.runOnMainSync(() -> activity.openClass(OPEN_NAME));

        AtomicReference<UnifiedEditorFragment> fragmentRef = new AtomicReference<>();
        AtomicReference<Integer> lineCountRef = new AtomicReference<>();
        AtomicReference<String> stateRef = new AtomicReference<>("not-polled");
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> ready = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> {
                try {
                    StringBuilder sb = new StringBuilder();
                    sb.append("tabs=").append(activity.tabs.size());
                    UnifiedEditorFragment current = null;
                    try {
                        current = activity.getCurrentFragment();
                    } catch (Throwable t) {
                        sb.append(" currentEx=").append(t.getClass().getSimpleName())
                                .append(":").append(t.getMessage());
                    }
                    UnifiedEditorFragment fragment = current;
                    String which = "current";
                    if (fragment == null && !activity.tabs.isEmpty()) {
                        try {
                            fragment = activity.getFragmentAtIndex(activity.tabs.size() - 1);
                            which = "lastIndex";
                        } catch (Throwable t) {
                            sb.append(" altEx=").append(t.getClass().getSimpleName())
                                    .append(":").append(t.getMessage());
                        }
                    }
                    sb.append(" which=").append(which);
                    if (fragment == null) {
                        sb.append(" fragment=null");
                    } else if (fragment.getEditor() == null) {
                        sb.append(" fragment editor=null");
                    } else {
                        sb.append(" lines=").append(fragment.getEditor().getLineCount())
                                .append(" textNull=").append(fragment.getEditor().getText() == null)
                                .append(" textLen=").append(fragment.getEditor().getText() == null
                                        ? -1 : fragment.getEditor().getText().length());
                        if (fragment.getEditor().getText() != null
                                && fragment.getEditor().getLineCount() >= 5) {
                            fragmentRef.set(fragment);
                            lineCountRef.set(fragment.getEditor().getLineCount());
                            ready.set(true);
                        }
                    }
                    stateRef.set(sb.toString());
                } catch (Throwable t) {
                    stateRef.set("exception " + t.getClass().getName() + ": " + t.getMessage());
                }
            });
            if (Boolean.TRUE.equals(ready.get())) break;
            Thread.sleep(200);
        }
        assertTrue("Editor fragment ready; last state: " + stateRef.get(),
                fragmentRef.get() != null);
        assertNotNull("Editor line count captured; last state: " + stateRef.get(),
                lineCountRef.get());
        int lineCount = lineCountRef.get();
        UnifiedEditorFragment fragment = fragmentRef.get();

        Method showJump = DexEditorActivity.class.getDeclaredMethod(
                "showJumpToLineDialog", UnifiedEditorFragment.class);
        showJump.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                showJump.invoke(activity, fragment);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        instrumentation.waitForIdleSync();

        String title = context.getString(R.string.jump_to_line);
        View dialog = pollDialog(title, 30_000);
        assertNotNull("Jump-to-line dialog shown", dialog);

        List<TextInputLayout> fields = findAll(dialog, TextInputLayout.class);
        assertEquals("Exactly one outlined jump field", 1, fields.size());
        TextInputLayout field = fields.get(0);

        AtomicReference<TextInputEditText> inputRef = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            assertEquals(TextInputLayout.BOX_BACKGROUND_OUTLINE, field.getBoxBackgroundMode());
            assertEquals(context.getString(R.string.enter_line_to_jump_to),
                    field.getHint().toString());
            assertEquals("1\u22EF" + lineCount, field.getPlaceholderText().toString());
            assertNotNull("Jump field has an edit text", field.getEditText());
            TextInputEditText input = (TextInputEditText) field.getEditText();
            inputRef.set(input);
            assertEquals(InputType.TYPE_CLASS_NUMBER,
                    input.getInputType() & InputType.TYPE_MASK_CLASS);
            View ok = dialog.findViewById(android.R.id.button1);
            assertNotNull("Positive button present", ok);
            assertEquals(context.getString(android.R.string.ok),
                    ((TextView) ok).getText().toString());
        });
        TextInputEditText input = inputRef.get();
        assertNotNull("Jump input captured", input);

        // Empty input: keep-open inline error.
        clickButton(dialog, android.R.id.button1);
        assertNotNull("Dialog stays open on empty input", pollDialog(title, 2_000));
        assertEquals(context.getString(R.string.enter_line_to_jump_to), fieldError(field));

        // Out-of-range input: keep-open inline error.
        instrumentation.runOnMainSync(() -> input.setText("999999"));
        clickButton(dialog, android.R.id.button1);
        assertNotNull("Dialog stays open on out-of-range input", pollDialog(title, 2_000));
        assertEquals(context.getString(R.string.value_is_out_of_range), fieldError(field));

        // Valid line: dismisses and moves the cursor to line index 2.
        instrumentation.runOnMainSync(() -> input.setText("3"));
        clickButton(dialog, android.R.id.button1);
        instrumentation.waitForIdleSync();
        assertNull("Jump dialog dismissed after valid line", pollDialog(title, 0));

        int cursorLine = -1;
        long cursorDeadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < cursorDeadline) {
            AtomicReference<Integer> line = new AtomicReference<>(-1);
            instrumentation.runOnMainSync(() -> {
                if (fragment.getEditor() != null && fragment.getEditor().getCursor() != null) {
                    line.set(fragment.getEditor().getCursor().getLeftLine());
                }
            });
            cursorLine = line.get();
            if (cursorLine == 2) break;
            Thread.sleep(200);
        }
        assertEquals("Cursor moved to line index 2", 2, cursorLine);
    }

    /**
     * Reload discard prompt + tab-close prompt (Wave E): both title/message-only
     * dialogs now go through BaseDialog + DialogUtil.showStyled with the
     * AppFont chrome applied after show. App-font asserts run on the reload
     * dialog only; the close leg asserts the message and both dismissals
     * (Cancel keeps the tab, Don't-save removes it).
     */
    @Test public void reloadAndClosePromptsDispatch() throws Exception {
        // Seed the bundled app font like DexSmaliInstructionsDialogInstrumentedTest:
        // copy fonts/mono.ttf into filesDir, point AppFont.PREF_KEY at it (the
        // setUp snapshot predates this, so tearDown's restore covers it) and
        // invalidate the cached typeface.
        File fontFile = File.createTempFile("dex-jump-reload-font-", ".ttf",
                context.getFilesDir());
        try (InputStream input = context.getAssets().open("fonts/mono.ttf");
             FileOutputStream output = new FileOutputStream(fontFile)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
        }
        assertTrue("App font preference saved", prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit());
        instrumentation.runOnMainSync(() -> AppFont.invalidate());
        try {
            instrumentation.runOnMainSync(() -> activity.openClass(OPEN_NAME));
            UnifiedEditorFragment fragment = awaitEditorFragment();
            assertNotNull("Editor fragment ready for reload/close prompts", fragment);

            String original = editorTextOnMain(fragment);
            assertNotNull("Original smali captured", original);
            assertTrue("Original smali non-empty", !original.isEmpty());

            // Modify the tab so both prompts arm (isModified via ContentChangeEvent).
            instrumentation.runOnMainSync(() -> {
                fragment.getEditor().setSelection(0, 0);
                fragment.getEditor().commitText("x", false, false);
            });
            instrumentation.waitForIdleSync();
            String edited = editorTextOnMain(fragment);
            assertTrue("Edited text contains inserted x marker; text was: " + edited,
                    edited != null && edited.contains("x"));
            awaitTabModified();

            // Reload leg: Cancel keeps the edit, Reload restores the original smali.
            String reloadTitle = context.getString(R.string.unsaved_changes);
            instrumentation.runOnMainSync(() -> activity.reloadCurrentTab());
            View reloadDialog = pollDialog(reloadTitle, 30_000);
            assertNotNull("Reload discard dialog shown", reloadDialog);
            awaitButtonsAtLeast48(reloadDialog, android.R.id.button1, android.R.id.button2);
            instrumentation.runOnMainSync(() -> {
                Typeface appFont = AppFont.typeface(activity);
                assertNotNull("Seeded app font loaded", appFont);
                TextView titleView =
                        reloadDialog.findViewById(androidx.appcompat.R.id.alertTitle);
                assertNotNull("Reload dialog title present", titleView);
                assertEquals(reloadTitle, titleView.getText().toString());
                assertAppFont(titleView, "reload dialog title", appFont);
                TextView message = reloadDialog.findViewById(android.R.id.message);
                assertNotNull("Reload dialog message present", message);
                assertEquals(context.getString(R.string.hex_discard_unsaved),
                        message.getText().toString());
                assertAppFont(message, "reload dialog message", appFont);
                TextView positive = reloadDialog.findViewById(android.R.id.button1);
                assertNotNull("Reload positive button present", positive);
                assertEquals(context.getString(R.string.reload_file),
                        positive.getText().toString());
                assertAppFont(positive, "reload positive button", appFont);
                TextView negative = reloadDialog.findViewById(android.R.id.button2);
                assertNotNull("Reload negative button present", negative);
                assertEquals(context.getString(android.R.string.cancel),
                        negative.getText().toString());
                assertAppFont(negative, "reload negative button", appFont);
            });

            clickButton(reloadDialog, android.R.id.button2);
            awaitDialogGone(reloadTitle, 10_000);
            String afterCancel = editorTextOnMain(fragment);
            assertTrue("Edited text still contains x after cancelling reload; text was: "
                            + afterCancel,
                    afterCancel != null && afterCancel.contains("x"));

            instrumentation.runOnMainSync(() -> activity.reloadCurrentTab());
            View reloadAgain = pollDialog(reloadTitle, 30_000);
            assertNotNull("Reload discard dialog re-shown", reloadAgain);
            clickButton(reloadAgain, android.R.id.button1);
            awaitDialogGone(reloadTitle, 10_000);
            // Async reload behind its own progress dialog: poll the editor text
            // on the main thread until it is back to the captured original.
            String current = null;
            long reloadDeadline = SystemClock.uptimeMillis() + 30_000;
            while (SystemClock.uptimeMillis() < reloadDeadline) {
                current = editorTextOnMain(fragment);
                if (original.equals(current)) break;
                Thread.sleep(200);
            }
            assertEquals("Reload restored original smali; last text: " + current,
                    original, current);

            // Close leg: edit again, Cancel keeps the tab, Don't-save removes it.
            instrumentation.runOnMainSync(() -> {
                fragment.getEditor().setSelection(0, 0);
                fragment.getEditor().commitText("y", false, false);
            });
            instrumentation.waitForIdleSync();
            awaitTabModified();
            int tabsBefore = tabCountOnMain();
            assertTrue("Tab present before close prompt", tabsBefore >= 1);
            AtomicReference<String> tabTitleRef = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> tabTitleRef.set(activity.tabs.get(0).title));
            String tabTitle = tabTitleRef.get();
            assertNotNull("Tab title captured", tabTitle);

            String warningTitle = context.getString(R.string.warning);
            instrumentation.runOnMainSync(() -> activity.closeCurrentTab());
            View closeDialog = pollDialog(warningTitle, 30_000);
            assertNotNull("Close prompt shown", closeDialog);
            instrumentation.runOnMainSync(() -> {
                TextView message = closeDialog.findViewById(android.R.id.message);
                assertNotNull("Close dialog message present", message);
                assertTrue("Close message contains tab title '" + tabTitle
                                + "'; message was: " + message.getText(),
                        message.getText().toString().contains(tabTitle));
            });
            clickButton(closeDialog, android.R.id.button2);
            awaitDialogGone(warningTitle, 10_000);
            assertEquals("Tab count unchanged after cancelling close",
                    tabsBefore, tabCountOnMain());

            instrumentation.runOnMainSync(() -> activity.closeCurrentTab());
            View closeAgain = pollDialog(warningTitle, 30_000);
            assertNotNull("Close prompt re-shown", closeAgain);
            clickButton(closeAgain, android.R.id.button3);
            awaitDialogGone(warningTitle, 10_000);
            long closeDeadline = SystemClock.uptimeMillis() + 15_000;
            while (SystemClock.uptimeMillis() < closeDeadline) {
                if (tabCountOnMain() == tabsBefore - 1) break;
                Thread.sleep(200);
            }
            assertEquals("Tab removed after Don't-save",
                    tabsBefore - 1, tabCountOnMain());
        } finally {
            instrumentation.runOnMainSync(() -> AppFont.invalidate());
            if (fontFile.exists()) fontFile.delete();
        }
    }

    /**
     * Compilation-options dialog (Wave E): shared
     * {@code BaseDialog}/{@code DialogUtil.showStyled} construction with
     * the builder-context inflation and spinner adapter; the platform
     * spinner and the eight switches keep their wiring verbatim, with the
     * app font applied to the in-layout title, every switch and both
     * buttons. Cancel leaves the persisted {@code compile_*} values and
     * {@code sessionOptions} untouched; OK with "remember" on persists them
     * and the next open reloads them.
     */
    @Test public void compilationOptionsDialogPersistAndCancel() throws Exception {
        // dexPref is a separate prefs file ("dexPref", MODE_PRIVATE), outside
        // the default-prefs snapshot harness: snapshot it here and restore
        // the whole file in finally so the compile_* writes below cannot
        // pollute other tests.
        SharedPreferences dexPref = context.getSharedPreferences("dexPref", Context.MODE_PRIVATE);
        Map<String, ?> dexPrefBefore = new HashMap<>(dexPref.getAll());
        File fontFile = seedBundledAppFont();
        try {
            // Normalize to the out-of-the-box defaults so the initial-state
            // asserts are deterministic regardless of earlier runs: removing
            // the compile_* keys restores the dialog defaults (e.g.
            // remember=true), and sessionOptions (loaded from those prefs at
            // launch) is reset to the CompilationOptions defaults.
            instrumentation.runOnMainSync(() -> {
                dexPref.edit()
                        .remove("compile_remember_options")
                        .remove("compile_autosave_background")
                        .remove("compile_dex_version")
                        .remove("compile_remove_all_debug")
                        .remove("compile_remove_debug_source")
                        .remove("compile_remove_debug_line")
                        .remove("compile_remove_debug_param")
                        .remove("compile_remove_debug_prologue")
                        .remove("compile_remove_debug_local")
                        .commit();
                resetSessionOptionsOnMain();
            });
            boolean priorRemoveDebugLine = dexPref.getBoolean("compile_remove_debug_line", false);
            assertFalse("compile_remove_debug_line absent after normalization",
                    dexPref.contains("compile_remove_debug_line"));

            String title = context.getString(R.string.compilation_options);
            driveCompilationOptionsMenu();
            View dialog = pollCompilationDialog(title, 30_000);
            assertNotNull("Compilation options dialog shown", dialog);
            awaitButtonsAtLeast48(dialog, android.R.id.button1, android.R.id.button2);
            instrumentation.runOnMainSync(() -> {
                Typeface appFont = AppFont.typeface(activity);
                assertNotNull("Seeded app font loaded", appFont);
                TextView titleView = findText(dialog, title);
                assertNotNull("In-layout compilation title present", titleView);
                assertAppFont(titleView, "compilation dialog title", appFont);
                Spinner spinner = dialog.findViewById(R.id.spinner_dex_version);
                assertNotNull("Dex version spinner present", spinner);
                assertNotNull("Spinner adapter present", spinner.getAdapter());
                assertEquals("Initial spinner selection",
                        "Keep the same",
                        spinner.getAdapter().getItem(spinner.getSelectedItemPosition()));
                SwitchCompat remember = dialog.findViewById(R.id.sw_remember_options);
                assertNotNull("Remember switch present", remember);
                assertTrue("Remember defaults on", remember.isChecked());
                SwitchCompat removeAll = dialog.findViewById(R.id.sw_remove_all_debug);
                assertNotNull("Remove-all switch present", removeAll);
                assertFalse("Remove-all defaults off", removeAll.isChecked());
                SwitchCompat line = dialog.findViewById(R.id.sw_remove_debug_line);
                assertNotNull("Remove-debug-line switch present", line);
                assertAppFont(line, "remove-debug-line switch", appFont);
                TextView ok = dialog.findViewById(android.R.id.button1);
                assertNotNull("OK button present", ok);
                assertEquals(context.getString(android.R.string.ok), ok.getText().toString());
                assertAppFont(ok, "OK button", appFont);
                TextView cancel = dialog.findViewById(android.R.id.button2);
                assertNotNull("Cancel button present", cancel);
                assertEquals(context.getString(android.R.string.cancel),
                        cancel.getText().toString());
                assertAppFont(cancel, "Cancel button", appFont);
            });

            // Remove-all interaction: sub-switches disabled + checked, then
            // re-enabled when remove-all goes off (checked state retained).
            int[] subIds = {R.id.sw_remove_debug_source, R.id.sw_remove_debug_line,
                    R.id.sw_remove_debug_param, R.id.sw_remove_debug_prologue,
                    R.id.sw_remove_debug_local};
            instrumentation.runOnMainSync(() -> {
                SwitchCompat removeAll = dialog.findViewById(R.id.sw_remove_all_debug);
                assertNotNull("Remove-all switch present for interaction", removeAll);
                removeAll.setChecked(true);
                for (int id : subIds) {
                    SwitchCompat sub = dialog.findViewById(id);
                    assertNotNull("Sub-switch present: " + id, sub);
                    assertFalse("Sub-switch disabled while remove-all on: " + id,
                            sub.isEnabled());
                    assertTrue("Sub-switch checked while remove-all on: " + id,
                            sub.isChecked());
                }
                removeAll.setChecked(false);
                for (int id : subIds) {
                    SwitchCompat sub = dialog.findViewById(id);
                    assertNotNull("Sub-switch present after remove-all off: " + id, sub);
                    assertTrue("Sub-switch re-enabled: " + id, sub.isEnabled());
                }
                SwitchCompat line = dialog.findViewById(R.id.sw_remove_debug_line);
                assertNotNull("Remove-debug-line switch for interaction", line);
                line.setChecked(true);
                Spinner spinner = dialog.findViewById(R.id.spinner_dex_version);
                assertNotNull("Spinner for interaction", spinner);
                spinner.setSelection(1);
            });
            instrumentation.waitForIdleSync();

            boolean sessionRemoveAllBefore = sessionOptionBooleanOnMain("removeAllDebug");
            clickButton(dialog, android.R.id.button2);
            awaitCompilationDialogGone(title, 10_000);
            assertEquals("Cancel leaves compile_remove_debug_line untouched",
                    priorRemoveDebugLine,
                    dexPref.getBoolean("compile_remove_debug_line", false));
            assertFalse("compile_remove_debug_line still absent after Cancel",
                    dexPref.contains("compile_remove_debug_line"));
            assertEquals("Cancel leaves session removeAllDebug unchanged",
                    sessionRemoveAllBefore, sessionOptionBooleanOnMain("removeAllDebug"));
            assertFalse("Cancel leaves session removeDebugLine unchanged",
                    sessionOptionBooleanOnMain("removeDebugLine"));

            // Reopen, choose line-strip + dex 35, OK persists (remember on).
            driveCompilationOptionsMenu();
            View dialog2 = pollCompilationDialog(title, 30_000);
            assertNotNull("Compilation options dialog re-shown", dialog2);
            instrumentation.runOnMainSync(() -> {
                SwitchCompat line = dialog2.findViewById(R.id.sw_remove_debug_line);
                assertNotNull("Remove-debug-line switch on reopen", line);
                line.setChecked(true);
                Spinner spinner = dialog2.findViewById(R.id.spinner_dex_version);
                assertNotNull("Spinner on reopen", spinner);
                spinner.setSelection(1);
            });
            clickButton(dialog2, android.R.id.button1);
            awaitCompilationDialogGone(title, 10_000);

            long persistDeadline = SystemClock.uptimeMillis() + 10_000;
            while (SystemClock.uptimeMillis() < persistDeadline) {
                if (dexPref.getBoolean("compile_remove_debug_line", false)
                        && "35".equals(dexPref.getString("compile_dex_version", null))) {
                    break;
                }
                Thread.sleep(200);
            }
            assertTrue("compile_remove_debug_line persisted on OK",
                    dexPref.getBoolean("compile_remove_debug_line", false));
            assertEquals("compile_dex_version persisted on OK",
                    "35", dexPref.getString("compile_dex_version", null));

            // Reopen: sessionOptions (also persisted) restores both choices.
            driveCompilationOptionsMenu();
            View dialog3 = pollCompilationDialog(title, 30_000);
            assertNotNull("Compilation options dialog shown after persist", dialog3);
            instrumentation.runOnMainSync(() -> {
                SwitchCompat line = dialog3.findViewById(R.id.sw_remove_debug_line);
                assertNotNull("Remove-debug-line switch after persist", line);
                assertTrue("Persisted line-strip restored on open", line.isChecked());
                Spinner spinner = dialog3.findViewById(R.id.spinner_dex_version);
                assertNotNull("Spinner after persist", spinner);
                assertEquals("Persisted dex version restored on open",
                        "35", spinner.getAdapter().getItem(spinner.getSelectedItemPosition()));
            });
            clickButton(dialog3, android.R.id.button2);
            awaitCompilationDialogGone(title, 10_000);
        } finally {
            instrumentation.runOnMainSync(() -> {
                AppFont.invalidate();
                restore(dexPref, dexPrefBefore);
            });
            instrumentation.waitForIdleSync();
            if (fontFile.exists()) fontFile.delete();
        }
    }

    /**
     * Exit-confirmation dialog, Minimize leg (Wave E): the modified-tabs
     * multi-choice panel is built in the builder context and shown via
     * {@code DialogUtil.showStyled} (no manual
     * {@code keepButtonsHorizontal}), with app fonts on the title and all
     * three buttons. Driven through the real {@code onBackPressed} path.
     * In this harness Minimize always finishes/parks the editor
     * ({@code finishMinimizedToParent}); the destroyed instance's tabs
     * remain readable and must be unchanged. The save-and-exit leg is not
     * driven (async save machinery; its handler is unchanged). Split from
     * the exit-directly leg so each method gets the fresh
     * {@code @Before}-launched activity (a parked instance cannot relaunch
     * cleanly — it restores parked state instead of loading a class tree).
     */
    @Test public void exitConfirmationMinimizeParksWithTabsRetained() throws Exception {
        File fontFile = seedBundledAppFont();
        try {
            String exitTitle = context.getString(R.string.unsaved_changes);
            openClassAndModifyTab();
            int tabsBefore = tabCountOnMain();
            assertTrue("Tab present before exit confirmation", tabsBefore >= 1);
            AtomicReference<String> tabTitleRef = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> tabTitleRef.set(activity.tabs.get(0).title));
            String tabTitle = tabTitleRef.get();
            assertNotNull("Tab title captured", tabTitle);

            View dialog = triggerExitConfirmation(exitTitle);
            assertNotNull("Exit confirmation dialog shown", dialog);
            awaitButtonsAtLeast48(dialog, android.R.id.button1, android.R.id.button2,
                    android.R.id.button3);
            instrumentation.runOnMainSync(() -> {
                Typeface appFont = AppFont.typeface(activity);
                assertNotNull("Seeded app font loaded", appFont);
                TextView titleView =
                        dialog.findViewById(androidx.appcompat.R.id.alertTitle);
                assertNotNull("Exit dialog title present", titleView);
                assertEquals(exitTitle, titleView.getText().toString());
                assertAppFont(titleView, "exit dialog title", appFont);
                TextView positive = dialog.findViewById(android.R.id.button1);
                assertNotNull("Save-and-exit button present", positive);
                assertEquals(context.getString(R.string.save_and_exit),
                        positive.getText().toString());
                assertAppFont(positive, "save-and-exit button", appFont);
                TextView negative = dialog.findViewById(android.R.id.button2);
                assertNotNull("Minimize button present", negative);
                assertEquals(context.getString(R.string.minimize),
                        negative.getText().toString());
                assertAppFont(negative, "minimize button", appFont);
                TextView neutral = dialog.findViewById(android.R.id.button3);
                assertNotNull("Exit-directly button present", neutral);
                assertEquals(context.getString(R.string.exit_directly),
                        neutral.getText().toString());
                assertAppFont(neutral, "exit-directly button", appFont);

                // Multi-choice panel: the row labelled with the modified
                // tab's title carries a checkbox, initially checked.
                TextView label = findText(dialog, tabTitle);
                assertNotNull("Modified tab row label present: " + tabTitle, label);
                CompoundButton check = null;
                if (label.getParent() instanceof ViewGroup row) {
                    for (int i = 0; i < row.getChildCount(); i++) {
                        if (row.getChildAt(i) instanceof CompoundButton compound) {
                            check = compound;
                        }
                    }
                }
                assertNotNull("Modified tab row checkbox present", check);
                assertTrue("Modified tab initially checked", check.isChecked());
            });

            // Minimize leg: capture the tab count on main before the click,
            // then assert the destroyed instance still reports it.
            int tabsBeforeClick = tabsSizeViaReflectionOnMain();
            clickButton(dialog, android.R.id.button2);
            awaitDialogGone(exitTitle, 10_000);
            instrumentation.waitForIdleSync();
            boolean parked = pollFinishingOrDestroyed(10_000);
            AtomicReference<String> minimizeState =
                    new AtomicReference<>("polled-finishing");
            if (!parked) {
                instrumentation.runOnMainSync(() -> minimizeState.set(
                        "isFinishing=" + activity.isFinishing()
                                + " isDestroyed=" + activity.isDestroyed()
                                + " lifecycle=" + activity.getLifecycle().getCurrentState()
                                + " tabs=" + activity.tabs.size()));
            }
            assertTrue("Minimize finishes/parks the editor within 10s; last state: "
                    + minimizeState.get(), parked);
            assertEquals("Tab count unchanged after Minimize (destroyed instance)",
                    tabsBeforeClick, tabsSizeViaReflectionOnMain());
        } finally {
            instrumentation.runOnMainSync(() -> AppFont.invalidate());
            if (fontFile.exists()) fontFile.delete();
        }
    }

    /**
     * Exit-confirmation dialog, Exit-directly leg (Wave E): fresh
     * {@code @Before}-launched activity, modified tab, real
     * {@code onBackPressed} path, then the neutral button finishes the
     * editor and dismisses the dialog. The save-and-exit leg remains
     * undriven by design (async save machinery; handler unchanged).
     */
    @Test public void exitConfirmationExitDirectlyFinishes() throws Exception {
        File fontFile = seedBundledAppFont();
        try {
            String exitTitle = context.getString(R.string.unsaved_changes);
            openClassAndModifyTab();
            assertTrue("Tab present before exit confirmation", tabCountOnMain() >= 1);

            View dialog = triggerExitConfirmation(exitTitle);
            assertNotNull("Exit confirmation dialog shown", dialog);
            clickButton(dialog, android.R.id.button3);
            assertTrue("Exit directly finishes the editor within 10s",
                    pollFinishingOrDestroyed(10_000));
            awaitDialogGone(exitTitle, 10_000);
        } finally {
            instrumentation.runOnMainSync(() -> AppFont.invalidate());
            if (fontFile.exists()) fontFile.delete();
        }
    }

    /**
     * Load-error dialog, corrupt-dex leg (Wave E): a garbage fixture launched
     * in a second {@code DexEditorActivity} (NEW_TASK|CLEAR_TASK replaces the
     * setUp instance, assigned to {@code activity} so {@code @After} finishes
     * it) fails {@code LoadDexTask}, which posts the non-cancelable go-back
     * error dialog through {@code BaseDialog} +
     * {@code DialogUtil.showStyled} with the {@code BadTokenException}
     * swallow preserved around the show and app-font chrome after it.
     */
    @Test public void loadErrorDialogForCorruptDex() throws Exception {
        File fontFile = seedBundledAppFont();
        File corrupt = File.createTempFile("dex-corrupt-", ".dex", context.getFilesDir());
        try {
            try (FileOutputStream out = new FileOutputStream(corrupt)) {
                byte[] chunk = "not a dex file, definitely not a dex\n"
                        .getBytes(StandardCharsets.UTF_8);
                for (int i = 0; i < 64; i++) out.write(chunk);
            }
            Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                    DexEditorActivity.class.getName(), null, false);
            instrumentation.runOnMainSync(() -> main.startActivity(
                    new Intent(main, DexEditorActivity.class)
                            .putExtra("path", corrupt.getPath())
                            .putStringArrayListExtra("SelectedDexFiles",
                                    new ArrayList<>(List.of(corrupt.getPath())))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                    | Intent.FLAG_ACTIVITY_CLEAR_TASK)));
            Activity opened = instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            instrumentation.removeMonitor(monitor);
            assertNotNull("Second DexEditorActivity launched for corrupt dex", opened);
            activity = (DexEditorActivity) opened;

            String errorTitle = context.getString(R.string.error);
            View dialog = pollDialog(errorTitle, 30_000);
            assertNotNull("Load-error dialog shown for corrupt dex", dialog);
            awaitButtonsAtLeast48(dialog, android.R.id.button1);
            instrumentation.runOnMainSync(() -> {
                Typeface appFont = AppFont.typeface(activity);
                assertNotNull("Seeded app font loaded", appFont);
                TextView titleView =
                        dialog.findViewById(androidx.appcompat.R.id.alertTitle);
                assertNotNull("Load-error dialog title present", titleView);
                assertEquals(errorTitle, titleView.getText().toString());
                assertAppFont(titleView, "load-error dialog title", appFont);
                TextView message = dialog.findViewById(android.R.id.message);
                assertNotNull("Load-error dialog message present", message);
                String template = context.getString(R.string.failed_to_process_dex_files);
                int placeholder = template.indexOf("%1$s");
                String prefix = placeholder >= 0
                        ? template.substring(0, placeholder) : template;
                assertTrue("Load-error message starts with failed template prefix '"
                                + prefix + "'; message was: " + message.getText(),
                        message.getText().toString().startsWith(prefix));
                assertAppFont(message, "load-error dialog message", appFont);
                TextView positive = dialog.findViewById(android.R.id.button1);
                assertNotNull("Load-error positive button present", positive);
                assertEquals(context.getString(R.string.go_back),
                        positive.getText().toString());
                assertAppFont(positive, "load-error positive button", appFont);
            });

            // Non-cancelable probe: BACK key events dispatched to the dialog
            // decor root (the poll root) on main must leave it present.
            instrumentation.runOnMainSync(() -> {
                dialog.dispatchKeyEvent(
                        new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK));
                dialog.dispatchKeyEvent(
                        new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK));
            });
            instrumentation.waitForIdleSync();
            assertNotNull("Non-cancelable load-error dialog survives BACK",
                    pollDialog(errorTitle, 2_000));

            clickButton(dialog, android.R.id.button1);
            assertTrue("Go Back finishes the corrupt-dex editor within 10s",
                    pollFinishingOrDestroyed(10_000));
        } finally {
            instrumentation.runOnMainSync(() -> AppFont.invalidate());
            if (fontFile.exists()) fontFile.delete();
            if (corrupt.exists()) corrupt.delete();
        }
    }

    /**
     * Compile-error Fix dialog (Wave E): deterministic breakage is a garbage
     * instruction committed inside the method, seeded into
     * {@code ClassTree}'s pending map through the public {@code saveSmali}
     * API (editor edits alone never reach {@code saveAllDexFiles}, which only
     * assembles pending smali for dexes whose generation advanced), then
     * compiled through the real {@code action_compile} dispatch
     * ({@code SaveAndExitClickListener}). Fix opens the faulty class at the
     * parsed {@code [line,column]}; the cursor is asserted against the parsed
     * line when a bracket is present, otherwise a changed selection.
     */
    @Test public void compileErrorDialogFixJumpsToFaultyLine() throws Exception {
        File fontFile = seedBundledAppFont();
        try {
            instrumentation.runOnMainSync(() -> activity.openClass(OPEN_NAME));
            UnifiedEditorFragment fragment = awaitEditorFragment();
            assertNotNull("Editor fragment ready for compile-error dialog", fragment);

            String original = editorTextOnMain(fragment);
            assertNotNull("Original smali captured", original);
            assertTrue("Original smali non-empty", !original.isEmpty());

            int methodLine = -1;
            String[] lines = original.split("\n", -1);
            for (int i = 0; i < lines.length; i++) {
                if (lines[i].trim().startsWith(".method")) {
                    methodLine = i;
                    break;
                }
            }
            assertTrue("Method line found in smali; text was:\n" + original,
                    methodLine >= 0);
            final int insertLine = methodLine;
            instrumentation.runOnMainSync(() -> {
                fragment.getEditor().setSelection(insertLine, 0);
                fragment.getEditor().commitText(
                        "    definitely_not_a_smali_instruction v0\n", false, false);
            });
            instrumentation.waitForIdleSync();
            awaitTabModified();
            String broken = editorTextOnMain(fragment);
            assertTrue("Broken smali contains garbage instruction; text was: " + broken,
                    broken != null && broken.contains("definitely_not_a_smali_instruction"));
            instrumentation.runOnMainSync(() ->
                    {
                        activity.classTree.saveSmali(OPEN_NAME, broken);
                        fragment.editorSession().markSaved(fragment.editorSession().document().revision());
                    });

            // Park the cursor at the top so the Fix jump is observable.
            instrumentation.runOnMainSync(() -> fragment.getEditor().setSelection(0, 0));
            instrumentation.waitForIdleSync();
            int cursorBeforeClick = cursorLineOnMain(fragment);

            // action_compile lives only in dex_editor_main_menu, which
            // onCreateOptionsMenu inflates only when the editor pager is
            // hidden; with a class open it inflates editor_menu instead.
            // Hide the editor via the production path and await GONE.
            hideEditorAwaitGone();
            driveCompileMenu();
            String compileTitle = context.getString(R.string.compile_error);
            View dialog = pollDialog(compileTitle, 60_000);
            assertNotNull("Compile-error dialog shown", dialog);
            awaitButtonsAtLeast48(dialog, android.R.id.button1, android.R.id.button2);
            AtomicReference<String> messageRef = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                Typeface appFont = AppFont.typeface(activity);
                assertNotNull("Seeded app font loaded", appFont);
                TextView titleView =
                        dialog.findViewById(androidx.appcompat.R.id.alertTitle);
                assertNotNull("Compile-error dialog title present", titleView);
                assertEquals(compileTitle, titleView.getText().toString());
                assertAppFont(titleView, "compile-error dialog title", appFont);
                TextView message = dialog.findViewById(android.R.id.message);
                assertNotNull("Compile-error dialog message present", message);
                String text = message.getText().toString();
                messageRef.set(text);
                assertTrue("Compile-error message starts with 'Class: '; was: " + text,
                        text.startsWith("Class: "));
                assertTrue("Compile-error message names the faulty class; was: " + text,
                        text.contains(OPEN_NAME));
                assertAppFont(message, "compile-error dialog message", appFont);
                TextView positive = dialog.findViewById(android.R.id.button1);
                assertNotNull("Fix button present", positive);
                assertEquals(context.getString(R.string.fix),
                        positive.getText().toString());
                assertAppFont(positive, "Fix button", appFont);
                TextView negative = dialog.findViewById(android.R.id.button2);
                assertNotNull("Cancel button present", negative);
                assertEquals(context.getString(android.R.string.cancel),
                        negative.getText().toString());
                assertAppFont(negative, "Cancel button", appFont);
            });
            String message = messageRef.get();
            assertNotNull("Compile-error message captured", message);

            Matcher bracket = Pattern.compile("\\[(\\d+),(\\d+)]").matcher(message);
            int expectedLine = -1;
            if (bracket.find()) {
                expectedLine = Integer.parseInt(bracket.group(1)) - 1;
            }

            clickButton(dialog, android.R.id.button1);
            awaitDialogGone(compileTitle, 10_000);

            if (expectedLine >= 0) {
                int cursor = cursorLineOnMain(fragment);
                long cursorDeadline = SystemClock.uptimeMillis() + 15_000;
                while (cursor != expectedLine
                        && SystemClock.uptimeMillis() < cursorDeadline) {
                    Thread.sleep(200);
                    cursor = cursorLineOnMain(fragment);
                }
                assertEquals("Fix jumps cursor to parsed 0-based line "
                        + expectedLine + "; message was: " + message,
                        expectedLine, cursor);
            } else {
                int cursor = cursorLineOnMain(fragment);
                long cursorDeadline = SystemClock.uptimeMillis() + 15_000;
                while (cursor == cursorBeforeClick
                        && SystemClock.uptimeMillis() < cursorDeadline) {
                    Thread.sleep(200);
                    cursor = cursorLineOnMain(fragment);
                }
                assertTrue("Fix changes editor selection from pre-click line "
                        + cursorBeforeClick + "; message was: " + message,
                        cursor != cursorBeforeClick);
            }
        } finally {
            instrumentation.runOnMainSync(() -> AppFont.invalidate());
            if (fontFile.exists()) fontFile.delete();
        }
    }

    /**
     * Batch-export format dialog (Wave E): {@code showBatchExportDialog} now
     * builds through {@code BaseDialog} + {@code DialogUtil.showStyled}
     * with app-font chrome on the title and Cancel button (the
     * {@code setItems} rows stay framework-rendered). The empty-selection
     * leg runs first (before any class is opened, tree still visible):
     * {@code fab_export} lives in a container that is GONE outside
     * selection mode, but {@code performClick} on main still fires its
     * listener, which takes the empty-selection toast path and shows no
     * dialog. Selection is then seeded through the production
     * {@code currentTreeAdapter()} entry (reflectively) +
     * {@code invertSelection()}. The format leg clicks the first row,
     * which hands off to {@code openExportFolderPicker} (its
     * {@code FilePickerDialog} window is polled by its
     * {@code dex_export_choose_folder} title) and the picker is dismissed
     * by BACK dispatch first, then its Cancel button; if it were still
     * showing at test end its window belongs to this activity, which
     * {@code @After} finishes (dismissing it on destroy).
     */
    @Test public void batchExportDialogFormatsAndPickerHandoff() throws Exception {
        File fontFile = seedBundledAppFont();
        try {
            String title = context.getString(R.string.dex_export_title);
            String pickerTitle = context.getString(R.string.dex_export_choose_folder);

            Runnable clickFabExport = () -> instrumentation.runOnMainSync(() -> {
                View decor = activity.getWindow().getDecorView();
                View fab = decor == null ? null : decor.findViewById(R.id.fab_export);
                assertNotNull("fab_export present in decor", fab);
                fab.performClick();
            });

            // Empty-selection leg: no dialog within the poll window.
            clickFabExport.run();
            instrumentation.waitForIdleSync();
            assertNull("No batch-export dialog on empty selection",
                    pollDialog(title, 2_500));

            // Seed selection via the production currentTreeAdapter() entry.
            final Method currentTreeAdapterMethod =
                    DexEditorActivity.class.getDeclaredMethod("currentTreeAdapter");
            currentTreeAdapterMethod.setAccessible(true);
            AtomicReference<Object> adapterRef = new AtomicReference<>();
            AtomicReference<String> adapterState = new AtomicReference<>("not-polled");
            long adapterDeadline = SystemClock.uptimeMillis() + 30_000;
            while (SystemClock.uptimeMillis() < adapterDeadline) {
                instrumentation.runOnMainSync(() -> {
                    try {
                        Object adapter = currentTreeAdapterMethod.invoke(activity);
                        adapterRef.set(adapter);
                        adapterState.set(adapter == null ? "adapter=null"
                                : adapter.getClass().getName());
                    } catch (Throwable t) {
                        adapterRef.set(null);
                        adapterState.set("exception " + t.getClass().getSimpleName()
                                + ": " + t.getMessage());
                    }
                });
                if (adapterRef.get() != null) break;
                Thread.sleep(200);
            }
            assertNotNull("Current tree adapter available; last state: " + adapterState.get(),
                    adapterRef.get());
            assertTrue("Current tree adapter is TreeAdapter; last state: " + adapterState.get(),
                    adapterRef.get() instanceof TreeAdapter);

            instrumentation.runOnMainSync(
                    () -> ((TreeAdapter) adapterRef.get()).invertSelection());
            instrumentation.waitForIdleSync();
            AtomicReference<Integer> selectedCount = new AtomicReference<>(0);
            long selectionDeadline = SystemClock.uptimeMillis() + 10_000;
            while (SystemClock.uptimeMillis() < selectionDeadline) {
                instrumentation.runOnMainSync(() -> selectedCount.set(
                        ((TreeAdapter) adapterRef.get()).getSelectedNodes().size()));
                if (selectedCount.get() != null && selectedCount.get() > 0) break;
                Thread.sleep(200);
            }
            assertTrue("Selection seeded via invertSelection (count="
                            + selectedCount.get() + ")",
                    selectedCount.get() != null && selectedCount.get() > 0);

            // Format leg: dialog chrome, list items and Cancel target.
            clickFabExport.run();
            instrumentation.waitForIdleSync();
            View dialog = pollDialog(title, 30_000);
            assertNotNull("Batch-export dialog shown", dialog);
            awaitButtonsAtLeast48(dialog, android.R.id.button2);
            instrumentation.runOnMainSync(() -> {
                Typeface appFont = AppFont.typeface(activity);
                assertNotNull("Seeded app font loaded", appFont);
                TextView titleView =
                        dialog.findViewById(androidx.appcompat.R.id.alertTitle);
                assertNotNull("Batch-export dialog title present", titleView);
                assertEquals(title, titleView.getText().toString());
                assertAppFont(titleView, "batch-export dialog title", appFont);
                TextView cancel = dialog.findViewById(android.R.id.button2);
                assertNotNull("Batch-export Cancel button present", cancel);
                assertEquals(context.getString(android.R.string.cancel),
                        cancel.getText().toString());
                assertAppFont(cancel, "batch-export Cancel button", appFont);

                List<ListView> lists = findAll(dialog, ListView.class);
                assertEquals("Exactly one format list", 1, lists.size());
                ListView list = lists.get(0);
                assertNotNull("Format list adapter present", list.getAdapter());
                assertEquals("Format count", 3, list.getAdapter().getCount());
                assertEquals(context.getString(R.string.dex_export_smali),
                        String.valueOf(list.getAdapter().getItem(0)));
                assertEquals(context.getString(R.string.dex_export_dex),
                        String.valueOf(list.getAdapter().getItem(1)));
                assertEquals(context.getString(R.string.dex_export_jar),
                        String.valueOf(list.getAdapter().getItem(2)));
            });

            // Cancel leg.
            clickButton(dialog, android.R.id.button2);
            awaitDialogGone(title, 10_000);

            // Picker handoff leg: first format row opens the folder picker.
            clickFabExport.run();
            instrumentation.waitForIdleSync();
            View dialogAgain = pollDialog(title, 30_000);
            assertNotNull("Batch-export dialog re-shown for picker handoff", dialogAgain);
            awaitButtonsAtLeast48(dialogAgain, android.R.id.button2);
            instrumentation.runOnMainSync(() -> {
                List<ListView> lists = findAll(dialogAgain, ListView.class);
                assertEquals("Exactly one format list for picker handoff", 1, lists.size());
                ListView list = lists.get(0);
                assertNotNull("Format list adapter present for picker handoff",
                        list.getAdapter());
                assertEquals("Format count for picker handoff", 3, list.getAdapter().getCount());
                View row = list.getChildCount() > 0 ? list.getChildAt(0) : null;
                long id = list.getAdapter().getItemId(0);
                list.performItemClick(row, 0, id);
            });
            instrumentation.waitForIdleSync();
            awaitDialogGone(title, 10_000);

            View picker = pollDialog(pickerTitle, 15_000);
            assertNotNull("Export folder picker shown after choosing first format", picker);

            // Dismiss the picker: BACK dispatch to its decor root first
            // (FilePickerDialog's dialog is cancelable by default), then its
            // Cancel button (button2, null listener -> framework dismiss).
            String dismissVia = "none";
            boolean pickerGone = false;
            instrumentation.runOnMainSync(() -> {
                picker.dispatchKeyEvent(
                        new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK));
                picker.dispatchKeyEvent(
                        new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK));
            });
            instrumentation.waitForIdleSync();
            long backDeadline = SystemClock.uptimeMillis() + 2_500;
            while (SystemClock.uptimeMillis() < backDeadline) {
                if (pollDialog(pickerTitle, 0) == null) {
                    pickerGone = true;
                    break;
                }
                Thread.sleep(200);
            }
            if (pickerGone) {
                dismissVia = "BACK";
            } else {
                View pickerAgain = pollDialog(pickerTitle, 2_000);
                if (pickerAgain == null) {
                    pickerGone = true;
                    dismissVia = "disappeared-between-polls";
                } else {
                    clickButton(pickerAgain, android.R.id.button2);
                    dismissVia = "cancel-button";
                    long cancelDeadline = SystemClock.uptimeMillis() + 10_000;
                    while (SystemClock.uptimeMillis() < cancelDeadline) {
                        if (pollDialog(pickerTitle, 0) == null) {
                            pickerGone = true;
                            break;
                        }
                        Thread.sleep(200);
                    }
                }
            }
            assertTrue("Export picker dismissed via " + dismissVia
                    + " (BACK first, then Cancel button)", pickerGone);
        } finally {
            instrumentation.runOnMainSync(() -> AppFont.invalidate());
            if (fontFile.exists()) fontFile.delete();
        }
    }

    /**
     * String-batch failure dialog (Wave E): {@code StringBatchTask}'s
     * completion now shows the capped failure list through
     * {@code BaseDialog} + {@code DialogUtil.showStyled} with app-font
     * chrome, after the literal {@code Notify_MT} "Info" dialog.
     * Deterministic breakage: the open Foo tab's editor text is replaced
     * (production open-tabs-content path) with smali whose
     * {@code const-string "hello"} literal matches the batch rule but
     * whose body carries an unknown instruction, so the assemble step
     * fails into {@code failedClasses} tagged "(Saved as raw)".
     * {@code SmaliSearchText.replaceLiterals} only visits quoted literals
     * on {@code const-string} lines, which is exactly the seeded form.
     * The task itself is constructed/started reflectively (private static
     * nested class); everything after that is the real async flow.
     */
    @Test public void stringBatchFailureDialogListsFailedClass() throws Exception {
        File fontFile = seedBundledAppFont();
        try {
            instrumentation.runOnMainSync(() -> activity.openClass(OPEN_NAME));
            UnifiedEditorFragment fragment = awaitEditorFragment();
            assertNotNull("Editor fragment ready for string-batch failure dialog", fragment);

            AtomicReference<String> tabClassRef = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                if (!activity.tabs.isEmpty()) tabClassRef.set(activity.tabs.get(0).className);
            });
            assertEquals("Open tab className is the internal name StringBatchTask keys on",
                    OPEN_NAME, tabClassRef.get());

            String broken =
                    ".class public Lcom/example/Foo;\n"
                            + ".super Ljava/lang/Object;\n\n"
                            + ".method public static foo()V\n"
                            + "    .locals 1\n"
                            + "    const-string v0, \"hello\"\n"
                            + "    return-void\n"
                            + "    INVALID_INSTRUCTION_xyz\n"
                            + ".end method\n";
            instrumentation.runOnMainSync(() -> fragment.replaceTextUndoable(broken));
            instrumentation.waitForIdleSync();
            String seeded = editorTextOnMain(fragment);
            assertTrue("Editor text replaced with broken smali; text was: " + seeded,
                    seeded != null && seeded.contains("INVALID_INSTRUCTION_xyz")
                            && seeded.contains("\"hello\""));

            Class<?> taskClass = Class.forName(
                    "io.github.abdurazaaqmohammed.ui.editor.dex.activity.DexEditorActivity$StringBatchTask");
            Constructor<?> ctor = taskClass.getDeclaredConstructor(
                    DexEditorActivity.class, Map.class, String.class, String.class,
                    boolean.class, Runnable.class);
            ctor.setAccessible(true);
            Method start = taskClass.getDeclaredMethod("start");
            start.setAccessible(true);
            instrumentation.runOnMainSync(() -> {
                try {
                    Object task = ctor.newInstance(activity, null, "hello", "bye", true, null);
                    start.invoke(task);
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
            });
            instrumentation.waitForIdleSync();

            String title = context.getString(R.string.replacement_errors);
            View dialog = pollDialog(title, 60_000);
            assertNotNull("Replacement-errors dialog shown after string batch", dialog);
            assertReplacementErrorsChrome(dialog, OPEN_NAME, "(Left in open tab)");

            clickButton(dialog, android.R.id.button1);
            awaitDialogGone(title, 10_000);

            // The Notify_MT "Info" dialog (literal "Close" button at the
            // production call site) sits underneath; dismiss it if still
            // present, otherwise poll-confirm its absence.
            dismissUnderlyingNotifyInfoDialog("Close");
        } finally {
            instrumentation.runOnMainSync(() -> AppFont.invalidate());
            if (fontFile.exists()) fontFile.delete();
        }
    }

    /**
     * Rename failure dialog (Wave E): {@code executeRename}'s completion
     * now shows the capped failure list through {@code BaseDialog} +
     * {@code DialogUtil.showStyled} with app-font chrome, after the
     * {@code Notify_MT} info dialog. This relaunches a fresh 2-class dex
     * (Foo + Bar whose {@code bar(Lcom/example/Foo;)V} references Foo),
     * seeds broken pending smali for Bar through the public
     * {@code ClassTree.saveSmali} API, then drives the real rename dialog
     * for Foo. {@code processRenameCandidate} reads the pending smali via
     * {@code getSmaliByType}, rewrites the Foo parameter descriptor
     * (replacements > 0, so Bar is not skipped), and its assemble fails
     * on the unknown instruction: Bar is not the rename target, so the
     * failure lands in {@code failedRefClasses} tagged "(Saved as raw)"
     * while Foo itself renames cleanly (no target-error dialog).
     */
    @Test public void renameFailureDialogListsFailedReference() throws Exception {
        File fontFile = seedBundledAppFont();
        File twoClassDex = File.createTempFile("dex-rename-failure-", ".dex",
                context.getFilesDir());
        try {
            FileDataStore store = new FileDataStore(twoClassDex);
            try {
                DexPool pool = new DexPool(Opcodes.getDefault());
                pool.internClass(new ImmutableClassDef(
                        TYPE,
                        AccessFlags.PUBLIC.getValue(),
                        "Ljava/lang/Object;",
                        null,
                        null,
                        null,
                        null,
                        List.of(fooMethod())));
                pool.internClass(new ImmutableClassDef(
                        BAR_TYPE,
                        AccessFlags.PUBLIC.getValue(),
                        "Ljava/lang/Object;",
                        null,
                        null,
                        null,
                        null,
                        List.of(barMethod())));
                pool.writeTo(store);
            } finally {
                store.close();
            }

            Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                    DexEditorActivity.class.getName(), null, false);
            instrumentation.runOnMainSync(() -> main.startActivity(
                    new Intent(main, DexEditorActivity.class)
                            .putExtra("path", twoClassDex.getPath())
                            .putStringArrayListExtra("SelectedDexFiles",
                                    new ArrayList<>(List.of(twoClassDex.getPath())))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                    | Intent.FLAG_ACTIVITY_CLEAR_TASK)));
            Activity opened = instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            instrumentation.removeMonitor(monitor);
            assertNotNull("Second DexEditorActivity launched for rename-failure dex", opened);
            activity = (DexEditorActivity) opened;

            long deadline = SystemClock.uptimeMillis() + 20_000;
            while ((activity.classTree == null
                    || !activity.getLifecycle().getCurrentState()
                            .isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))
                    && SystemClock.uptimeMillis() < deadline) {
                Thread.sleep(100);
            }
            assertNotNull("Class tree loaded for rename-failure dex", activity.classTree);
            assertTrue("Dex editor resumed for rename-failure dex",
                    activity.getLifecycle().getCurrentState()
                            .isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED));
            instrumentation.waitForIdleSync();

            String brokenBar =
                    ".class public Lcom/example/Bar;\n"
                            + ".super Ljava/lang/Object;\n\n"
                            + ".method public static bar(Lcom/example/Foo;)V\n"
                            + "    .locals 1\n"
                            + "    INVALID_INSTRUCTION_xyz\n"
                            + "    return-void\n"
                            + ".end method\n";
            instrumentation.runOnMainSync(() ->
                    activity.classTree.saveSmali(BAR_NAME, brokenBar));
            AtomicReference<String> pendingRef = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> pendingRef.set(
                    activity.classTree.getPendingSmaliMap().get(BAR_NAME)));
            assertTrue("Broken Bar pending smali seeded; pending was: " + pendingRef.get(),
                    pendingRef.get() != null
                            && pendingRef.get().contains("INVALID_INSTRUCTION_xyz")
                            && pendingRef.get().contains("Lcom/example/Foo;"));

            TreeNode node = new TreeNode("Foo;", "com/example/Foo", false);
            instrumentation.runOnMainSync(() -> activity.showRenameDialog(node));
            instrumentation.waitForIdleSync();
            View renameDialog = pollRenameDialog(30_000);
            assertNotNull("Rename dialog shown", renameDialog);

            AtomicReference<TextInputEditText> nameInputRef = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                List<TextInputLayout> fields =
                        findAll(renameDialog, TextInputLayout.class);
                assertEquals("Exactly one rename name field", 1, fields.size());
                TextInputEditText nameInput =
                        (TextInputEditText) fields.get(0).getEditText();
                assertNotNull("Rename name input present", nameInput);
                assertEquals("com/example/Foo", nameInput.getText().toString());
                nameInputRef.set(nameInput);
                nameInput.setText("com.example.Baz");
            });
            assertNotNull("Rename name input captured", nameInputRef.get());

            clickButton(renameDialog, android.R.id.button1);

            String title = context.getString(R.string.replacement_errors);
            View dialog = pollDialog(title, 60_000);
            assertNotNull("Replacement-errors dialog shown after rename", dialog);
            assertReplacementErrorsChrome(dialog, BAR_NAME, "(Saved as raw)");

            clickButton(dialog, android.R.id.button1);
            awaitDialogGone(title, 10_000);

            // The Notify_MT info dialog (dex_rename_result_fmt message,
            // R.string.close button) sits underneath; dismiss it if still
            // present, otherwise poll-confirm its absence.
            dismissUnderlyingNotifyInfoDialog(context.getString(R.string.close));
        } finally {
            instrumentation.runOnMainSync(() -> AppFont.invalidate());
            if (fontFile.exists()) fontFile.delete();
            if (twoClassDex.exists()) twoClassDex.delete();
        }
    }

    /**
     * Smali-flow feedback routing (Wave E): DexEditorActivity feedback and
     * UnifiedEditorFragment smali transforms now go through
     * {@code MpFeedback.show} (Toast when no IME/bottom-bar, Snackbar above
     * the IME otherwise) instead of {@code Extensions.showMessage}. Capture
     * accepts either path: TYPE_NOTIFICATION_STATE_CHANGED accessibility
     * texts (Toast, retained in the queue) or a decor-tree TextView with the
     * exact text (Snackbar). Leg 1 drives {@code action_toggle_java_mode}
     * through the real menu before any class is opened (pager GONE ->
     * dex_editor_main_menu, toggle in the action_more submenu); toggling
     * twice restores smali mode. Leg 2 drives the public fragment transforms
     * on the opened tiny smali (cleaned == original, so
     * clean_control_flow_none); the format leg shares
     * transformCurrentDocument's shape, so the compress leg suffices.
     */
    @Test public void smaliFeedbackRoutesThroughMpFeedback() throws Exception {
        ConcurrentLinkedQueue<String> feedbackTexts = new ConcurrentLinkedQueue<>();
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(event -> {
            if (event.getEventType() == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
                for (CharSequence text : event.getText()) {
                    if (text != null) feedbackTexts.add(text.toString());
                }
            }
        });
        try {
            // Leg 1: Dex mode toggle (java_mode / smali_mode).
            String javaMode = context.getString(R.string.java_mode);
            String smaliMode = context.getString(R.string.smali_mode);
            driveToggleJavaModeMenu();
            String javaPath = awaitFeedbackText(feedbackTexts, javaMode, 10_000);
            assertNotNull("java_mode feedback captured via MpFeedback "
                    + "(accessibility queue or snackbar decor); queue=" + feedbackTexts,
                    javaPath);
            driveToggleJavaModeMenu();
            String smaliPath = awaitFeedbackText(feedbackTexts, smaliMode, 10_000);
            assertNotNull("smali_mode feedback captured via MpFeedback "
                    + "(accessibility queue or snackbar decor); queue=" + feedbackTexts,
                    smaliPath);

            // Leg 2: Unified smali transforms via the public fragment APIs.
            instrumentation.runOnMainSync(() -> activity.openClass(OPEN_NAME));
            UnifiedEditorFragment fragment = awaitEditorFragment();
            assertNotNull("Editor fragment ready for smali transforms", fragment);

            String cleanNone = context.getString(R.string.clean_control_flow_none);
            instrumentation.runOnMainSync(() -> fragment.cleanControlFlow());
            String cleanPath = awaitFeedbackText(feedbackTexts, cleanNone, 30_000);
            assertNotNull("clean_control_flow_none feedback captured via MpFeedback "
                    + "(accessibility queue or snackbar decor); queue=" + feedbackTexts,
                    cleanPath);

            String compressing = context.getString(R.string.compressing_code);
            String compressed = context.getString(R.string.code_compressed);
            instrumentation.runOnMainSync(() -> fragment.compressCurrentDocument());
            String[] first = awaitAnyFeedbackText(feedbackTexts,
                    new String[]{compressing, compressed}, 30_000);
            assertNotNull("compressing_code/code_compressed feedback captured via "
                    + "MpFeedback (accessibility queue or snackbar decor); queue="
                    + feedbackTexts, first);
            boolean compressingObserved = compressing.equals(first[0])
                    || feedbackTexts.contains(compressing);
            // The accessibility queue retains the (Toast) compressing text even
            // if code_compressed already superseded it; on the Snackbar path
            // code_compressed may supersede compressing before a decor poll.
            assertTrue("compressing_code observed (first capture "
                    + first[0] + " via " + first[1] + ", queue=" + feedbackTexts + ")",
                    compressingObserved || compressed.equals(first[0]));
            if (!compressed.equals(first[0]) && !feedbackTexts.contains(compressed)) {
                String compressedPath = awaitFeedbackText(feedbackTexts, compressed, 30_000);
                assertNotNull("code_compressed feedback captured via MpFeedback "
                        + "(accessibility queue or snackbar decor); queue=" + feedbackTexts,
                        compressedPath);
            }
        } finally {
            instrumentation.getUiAutomation().setOnAccessibilityEventListener(null);
        }
    }

    // Combined MpFeedback capture poll: Toast texts are retained in the
    // accessibility queue; Snackbar texts are visible only in the decor
    // subtree. Returns the capture path ("accessibility-queue" or
    // "snackbar-decor"), or null on timeout.
    private String awaitFeedbackText(ConcurrentLinkedQueue<String> queue, String expected,
                                     long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            if (queue.contains(expected)) return "accessibility-queue";
            if (decorContainsText(expected)) return "snackbar-decor";
            if (SystemClock.uptimeMillis() >= deadline) return null;
            Thread.sleep(150);
        }
    }

    private String[] awaitAnyFeedbackText(ConcurrentLinkedQueue<String> queue,
                                          String[] expected, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            for (String text : expected) {
                if (queue.contains(text)) return new String[]{text, "accessibility-queue"};
            }
            for (String text : expected) {
                if (decorContainsText(text)) return new String[]{text, "snackbar-decor"};
            }
            if (SystemClock.uptimeMillis() >= deadline) return null;
            Thread.sleep(150);
        }
    }

    private boolean decorContainsText(String expected) {
        AtomicBoolean found = new AtomicBoolean(false);
        instrumentation.runOnMainSync(() -> {
            View decor = activity == null ? null : activity.getWindow().getDecorView();
            found.set(decor != null && findText(decor, expected) != null);
        });
        return found.get();
    }

    // Real menu path for the Java/smali mode toggle: a fresh PopupMenu menu
    // is built by onCreateOptionsMenu and the action_toggle_java_mode item
    // (in the action_more submenu of dex_editor_main_menu, inflated while
    // the editor pager is hidden) is dispatched through
    // onOptionsItemSelected. Same pattern as driveCompilationOptionsMenu.
    private void driveToggleJavaModeMenu() {
        instrumentation.runOnMainSync(() -> {
            View toolbar = activity.findViewById(R.id._toolbar);
            assertNotNull("Dex editor toolbar present", toolbar);
            Menu menu = new PopupMenu(activity, toolbar).getMenu();
            assertTrue("Options menu created", activity.onCreateOptionsMenu(menu));
            MenuItem item = menu.findItem(R.id.action_toggle_java_mode);
            if (item == null) {
                MenuItem more = menu.findItem(R.id.action_more);
                assertNotNull("More menu item present", more);
                assertNotNull("More submenu present", more.getSubMenu());
                item = more.getSubMenu().findItem(R.id.action_toggle_java_mode);
            }
            assertNotNull("Toggle Java-mode menu item present", item);
            assertTrue("Toggle Java-mode handled", activity.onOptionsItemSelected(item));
        });
        instrumentation.waitForIdleSync();
    }

    private void assertReplacementErrorsChrome(View dialog, String expectedClass, String expectedDisposition)
            throws InterruptedException {
        awaitButtonsAtLeast48(dialog, android.R.id.button1);
        instrumentation.runOnMainSync(() -> {
            Typeface appFont = AppFont.typeface(activity);
            assertNotNull("Seeded app font loaded", appFont);
            String title = context.getString(R.string.replacement_errors);
            TextView titleView =
                    dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            assertNotNull("Replacement-errors dialog title present", titleView);
            assertEquals(title, titleView.getText().toString());
            assertAppFont(titleView, "replacement-errors dialog title", appFont);
            TextView message = dialog.findViewById(android.R.id.message);
            assertNotNull("Replacement-errors dialog message present", message);
            String text = message.getText().toString();
            assertTrue("Failure list names the failed class '" + expectedClass
                            + "'; message was: " + text,
                    text.contains(expectedClass));
            assertTrue("Failure list reports " + expectedDisposition + "; message was: " + text,
                    text.contains(expectedDisposition));
            assertAppFont(message, "replacement-errors dialog message", appFont);
            TextView positive = dialog.findViewById(android.R.id.button1);
            assertNotNull("Replacement-errors OK button present", positive);
            assertEquals(context.getString(android.R.string.ok),
                    positive.getText().toString());
            assertAppFont(positive, "replacement-errors OK button", appFont);
        });
    }

    // Polls for the Notify_MT info dialog underneath the
    // replacement-errors dialog by its positive-button text ("Close"
    // literal on the string-batch path, R.string.close on the rename
    // path). Clicks it and awaits its disappearance; if it is already
    // gone, poll-confirms the absence instead.
    private void dismissUnderlyingNotifyInfoDialog(String closeButtonText)
            throws InterruptedException {
        View info = pollDialogWithButtonText(closeButtonText, 10_000);
        if (info == null) {
            assertNull("Notify info dialog already gone after replacement-errors "
                            + "dismissal (button text '" + closeButtonText + "')",
                    pollDialogWithButtonText(closeButtonText, 2_500));
            return;
        }
        clickButton(info, android.R.id.button1);
        long deadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < deadline) {
            if (pollDialogWithButtonText(closeButtonText, 0) == null) return;
            Thread.sleep(200);
        }
        assertNull("Notify info dialog dismissed via its '" + closeButtonText + "' button",
                pollDialogWithButtonText(closeButtonText, 0));
    }

    private View pollDialogWithButtonText(String buttonText, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != activity) continue;
                View button = root.findViewById(android.R.id.button1);
                if (button instanceof TextView textView
                        && buttonText.equals(textView.getText().toString())) {
                    return root;
                }
            }
            if (timeoutMs <= 0 || SystemClock.uptimeMillis() >= deadline) return null;
            Thread.sleep(200);
        }
    }

    // Same identification as DexRenameDialogInstrumentedTest.pollRenameDialog:
    // rename title plus an outlined field in the same window.
    private View pollRenameDialog(long timeoutMs) throws InterruptedException {
        String title = context.getString(R.string.rename);
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != activity) continue;
                if (root.findViewById(androidx.appcompat.R.id.alertTitle) != null
                        && findText(root, title) != null
                        && !findAll(root, TextInputLayout.class).isEmpty()) {
                    return root;
                }
            }
            if (timeoutMs <= 0 || SystemClock.uptimeMillis() >= deadline) return null;
            Thread.sleep(200);
        }
    }

    private static ImmutableMethod barMethod() {
        return new ImmutableMethod(BAR_TYPE, "bar",
                List.of(new ImmutableMethodParameter(TYPE, null, null)), "V",
                AccessFlags.PUBLIC.getValue() | AccessFlags.STATIC.getValue(),
                Collections.emptySet(), Collections.emptySet(),
                new ImmutableMethodImplementation(1,
                        List.of(new ImmutableInstruction10x(Opcode.RETURN_VOID)), null, null));
    }

    private static ImmutableMethod fooMethod() {
        return new ImmutableMethod(TYPE, "foo", Collections.emptyList(), "V",
                AccessFlags.PUBLIC.getValue() | AccessFlags.STATIC.getValue(),
                Collections.emptySet(), Collections.emptySet(),
                new ImmutableMethodImplementation(1,
                        List.of(new ImmutableInstruction10x(Opcode.RETURN_VOID)), null, null));
    }

    private String fieldError(TextInputLayout field) {
        AtomicReference<String> error = new AtomicReference<>();
        instrumentation.runOnMainSync(() ->
                error.set(field.getError() == null ? null : field.getError().toString()));
        return error.get();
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

    private UnifiedEditorFragment awaitEditorFragment() throws InterruptedException {
        AtomicReference<UnifiedEditorFragment> fragmentRef = new AtomicReference<>();
        AtomicReference<String> stateRef = new AtomicReference<>("not-polled");
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> ready = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> {
                try {
                    StringBuilder sb = new StringBuilder();
                    sb.append("tabs=").append(activity.tabs.size());
                    UnifiedEditorFragment current = null;
                    try {
                        current = activity.getCurrentFragment();
                    } catch (Throwable t) {
                        sb.append(" currentEx=").append(t.getClass().getSimpleName())
                                .append(":").append(t.getMessage());
                    }
                    UnifiedEditorFragment fragment = current;
                    if (fragment == null && !activity.tabs.isEmpty()) {
                        try {
                            fragment = activity.getFragmentAtIndex(activity.tabs.size() - 1);
                        } catch (Throwable t) {
                            sb.append(" altEx=").append(t.getClass().getSimpleName())
                                    .append(":").append(t.getMessage());
                        }
                    }
                    if (fragment == null) {
                        sb.append(" fragment=null");
                    } else if (fragment.getEditor() == null) {
                        sb.append(" fragment editor=null");
                    } else {
                        sb.append(" lines=").append(fragment.getEditor().getLineCount());
                        if (fragment.getEditor().getText() != null
                                && fragment.getEditor().getLineCount() >= 5) {
                            fragmentRef.set(fragment);
                            ready.set(true);
                        }
                    }
                    stateRef.set(sb.toString());
                } catch (Throwable t) {
                    stateRef.set("exception " + t.getClass().getName() + ": " + t.getMessage());
                }
            });
            if (Boolean.TRUE.equals(ready.get())) break;
            Thread.sleep(200);
        }
        assertNotNull("Editor fragment ready; last state: " + stateRef.get(), fragmentRef.get());
        return fragmentRef.get();
    }

    private int cursorLineOnMain(UnifiedEditorFragment fragment) {
        AtomicReference<Integer> line = new AtomicReference<>(-1);
        instrumentation.runOnMainSync(() -> {
            if (fragment.getEditor() != null && fragment.getEditor().getCursor() != null) {
                line.set(fragment.getEditor().getCursor().getLeftLine());
            }
        });
        return line.get() == null ? -1 : line.get();
    }

    private String editorTextOnMain(UnifiedEditorFragment fragment) {
        AtomicReference<String> text = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            if (fragment.getEditor() != null && fragment.getEditor().getText() != null) {
                text.set(fragment.getEditor().getText().toString());
            }
        });
        return text.get();
    }

    private boolean tab0ModifiedOnMain() {
        AtomicReference<Boolean> modified = new AtomicReference<>(false);
        instrumentation.runOnMainSync(() -> {
            if (!activity.tabs.isEmpty()) modified.set(activity.tabs.get(0).isModified);
        });
        return Boolean.TRUE.equals(modified.get());
    }

    private void awaitTabModified() throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline) {
            if (tab0ModifiedOnMain()) return;
            Thread.sleep(200);
        }
        assertTrue("Tab marked modified after edit", tab0ModifiedOnMain());
    }

    private int tabCountOnMain() {
        AtomicReference<Integer> count = new AtomicReference<>(-1);
        instrumentation.runOnMainSync(() -> count.set(activity.tabs.size()));
        return count.get() == null ? -1 : count.get();
    }

    private void awaitDialogGone(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            if (pollDialog(title, 0) == null) return;
            Thread.sleep(200);
        }
        assertNull("Dialog dismissed: " + title, pollDialog(title, 0));
    }

    private void awaitButtonsAtLeast48(View dialog, int... buttonIds)
            throws InterruptedException {
        int min48Px = (int) (48 * context.getResources().getDisplayMetrics().density + 0.5f);
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean measured = false;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> ok = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> {
                boolean all = true;
                for (int id : buttonIds) {
                    View button = dialog.findViewById(id);
                    if (button == null || button.getWidth() <= 0
                            || button.getHeight() < min48Px) {
                        all = false;
                        break;
                    }
                }
                ok.set(all);
            });
            if (Boolean.TRUE.equals(ok.get())) {
                measured = true;
                break;
            }
            Thread.sleep(200);
        }
        assertTrue("Dialog buttons measured >=48dp high", measured);
    }

    /**
     * Same comparison as the other app-font dialog tests: {@code applyTo}
     * wraps the loaded font via {@code Typeface.create(font, style)}, and
     * the platform caches created typefaces, so equality holds per style.
     */
    private static void assertAppFont(TextView view, String role, Typeface font) {
        assertNotNull(role + " present", view);
        Typeface actual = view.getTypeface();
        assertNotNull(role + " typeface", actual);
        int style = actual.getStyle();
        assertEquals("App font applied to " + role,
                Typeface.create(font, style), actual);
    }

    // Bundled-font seeding shared by the reload/close sibling pattern:
    // copy fonts/mono.ttf into filesDir, point AppFont.PREF_KEY at it (the
    // setUp snapshot predates this, so tearDown's restore covers it) and
    // invalidate the cached typeface. Callers invalidate + delete in finally.
    private File seedBundledAppFont() throws Exception {
        File fontFile = File.createTempFile("dex-jump-dialog-font-", ".ttf",
                context.getFilesDir());
        try (InputStream input = context.getAssets().open("fonts/mono.ttf");
             FileOutputStream output = new FileOutputStream(fontFile)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
        }
        assertTrue("App font preference saved", prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit());
        instrumentation.runOnMainSync(() -> AppFont.invalidate());
        return fontFile;
    }

    // Real menu path for the compilation-options dialog: a fresh PopupMenu
    // menu is built by onCreateOptionsMenu and the action_preferences item
    // (in the action_more submenu of dex_editor_main_menu, inflated while
    // the editor pager is hidden) is dispatched through
    // onOptionsItemSelected. Pattern from DexSmaliInstructionsDialogInstrumentedTest.
    private void driveCompilationOptionsMenu() {
        instrumentation.runOnMainSync(() -> {
            View toolbar = activity.findViewById(R.id._toolbar);
            assertNotNull("Dex editor toolbar present", toolbar);
            Menu menu = new PopupMenu(activity, toolbar).getMenu();
            assertTrue("Options menu created", activity.onCreateOptionsMenu(menu));
            MenuItem item = menu.findItem(R.id.action_preferences);
            if (item == null) {
                MenuItem more = menu.findItem(R.id.action_more);
                assertNotNull("More menu item present", more);
                assertNotNull("More submenu present", more.getSubMenu());
                item = more.getSubMenu().findItem(R.id.action_preferences);
            }
            assertNotNull("Preferences menu item present", item);
            assertTrue("Preferences handled", activity.onOptionsItemSelected(item));
        });
        instrumentation.waitForIdleSync();
    }

    // Hide the editor pager through the production hideEditor path
    // (reflective, like showJumpToLineDialog above) and await GONE, so the
    // next onCreateOptionsMenu inflates dex_editor_main_menu.
    private void hideEditorAwaitGone() throws Exception {
        Method hideEditor = DexEditorActivity.class.getDeclaredMethod("hideEditor");
        hideEditor.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                hideEditor.invoke(activity);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        instrumentation.waitForIdleSync();
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean gone = false;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> hidden = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> {
                try {
                    Field field = DexEditorActivity.class.getDeclaredField("viewPager");
                    field.setAccessible(true);
                    Object pager = field.get(activity);
                    hidden.set(pager instanceof View
                            && ((View) pager).getVisibility() == View.GONE);
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            });
            if (Boolean.TRUE.equals(hidden.get())) {
                gone = true;
                break;
            }
            Thread.sleep(200);
        }
        assertTrue("Editor pager hidden so dex_editor_main_menu "
                + "(action_compile) is inflated", gone);
    }

    // Real menu path for the compile action: a fresh PopupMenu menu is built
    // by onCreateOptionsMenu and the top-level action_compile item is
    // dispatched through onOptionsItemSelected (SaveAndExitClickListener).
    private void driveCompileMenu() {
        instrumentation.runOnMainSync(() -> {
            View toolbar = activity.findViewById(R.id._toolbar);
            assertNotNull("Dex editor toolbar present", toolbar);
            Menu menu = new PopupMenu(activity, toolbar).getMenu();
            assertTrue("Options menu created", activity.onCreateOptionsMenu(menu));
            MenuItem item = menu.findItem(R.id.action_compile);
            if (item == null) {
                MenuItem more = menu.findItem(R.id.action_more);
                assertNotNull("More menu item present", more);
                assertNotNull("More submenu present", more.getSubMenu());
                item = more.getSubMenu().findItem(R.id.action_compile);
            }
            assertNotNull("Compile menu item present", item);
            assertTrue("Compile handled", activity.onOptionsItemSelected(item));
        });
        instrumentation.waitForIdleSync();
    }

    // The compilation dialog has no builder title/alertTitle: poll by the
    // in-layout title text plus the dex-version spinner id.
    private View pollCompilationDialog(String title, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != activity) continue;
                if (root.findViewById(R.id.spinner_dex_version) != null
                        && findText(root, title) != null) {
                    return root;
                }
            }
            if (timeoutMs <= 0 || SystemClock.uptimeMillis() >= deadline) return null;
            Thread.sleep(200);
        }
    }

    private void awaitCompilationDialogGone(String title, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            if (pollCompilationDialog(title, 0) == null) return;
            Thread.sleep(200);
        }
        assertNull("Compilation dialog dismissed: " + title,
                pollCompilationDialog(title, 0));
    }

    private void resetSessionOptionsOnMain() {
        try {
            Field field = DexEditorActivity.class.getDeclaredField("sessionOptions");
            field.setAccessible(true);
            Object options = field.get(activity);
            options.getClass().getField("dexVersion").set(options, io.github.abdurazaaqmohammed.domain.editor.dex.DexVersionOption.KEEP);
            options.getClass().getField("removeAllDebug").setBoolean(options, false);
            options.getClass().getField("removeDebugSource").setBoolean(options, false);
            options.getClass().getField("removeDebugLine").setBoolean(options, false);
            options.getClass().getField("removeDebugParam").setBoolean(options, false);
            options.getClass().getField("removeDebugPrologue").setBoolean(options, false);
            options.getClass().getField("removeDebugLocal").setBoolean(options, false);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private boolean sessionOptionBooleanOnMain(String fieldName) {
        AtomicReference<Boolean> value = new AtomicReference<>(false);
        instrumentation.runOnMainSync(() -> {
            try {
                Field field = DexEditorActivity.class.getDeclaredField("sessionOptions");
                field.setAccessible(true);
                Object options = field.get(activity);
                value.set(options.getClass().getField(fieldName).getBoolean(options));
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        return Boolean.TRUE.equals(value.get());
    }

    private void openClassAndModifyTab() throws Exception {
        instrumentation.runOnMainSync(() -> activity.openClass(OPEN_NAME));
        UnifiedEditorFragment fragment = awaitEditorFragment();
        assertNotNull("Editor fragment ready", fragment);
        instrumentation.runOnMainSync(() -> {
            fragment.getEditor().setSelection(0, 0);
            fragment.getEditor().commitText("x", false, false);
        });
        instrumentation.waitForIdleSync();
        awaitTabModified();
    }

    // Real onBackPressed path: with the editor pager visible the first
    // presses navigate back / hide the editor (animated, so presses are
    // spaced by the poll window); a later press reaches the modified-tabs
    // branch and shows the exit confirmation.
    private View triggerExitConfirmation(String exitTitle) throws InterruptedException {
        View dialog = null;
        for (int attempt = 0; attempt < 5 && dialog == null; attempt++) {
            instrumentation.runOnMainSync(() -> activity.onBackPressed());
            instrumentation.waitForIdleSync();
            dialog = pollDialog(exitTitle, 3_000);
        }
        return dialog;
    }

    private boolean pollFinishingOrDestroyed(long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            AtomicReference<Boolean> done = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() ->
                    done.set(activity.isFinishing() || activity.isDestroyed()));
            if (Boolean.TRUE.equals(done.get())) return true;
            if (SystemClock.uptimeMillis() >= deadline) return false;
            Thread.sleep(200);
        }
    }

    // Tabs size read reflectively on main; destroyed-instance fields remain
    // readable after the Minimize park-finish, which is what the minimize
    // leg asserts (tabs retained, unchanged).
    private int tabsSizeViaReflectionOnMain() {
        AtomicReference<Integer> size = new AtomicReference<>(-1);
        instrumentation.runOnMainSync(() -> {
            try {
                Field field = DexEditorActivity.class.getDeclaredField("tabs");
                field.setAccessible(true);
                Object tabs = field.get(activity);
                size.set(tabs instanceof List ? ((List<?>) tabs).size() : -1);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        return size.get() == null ? -1 : size.get();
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

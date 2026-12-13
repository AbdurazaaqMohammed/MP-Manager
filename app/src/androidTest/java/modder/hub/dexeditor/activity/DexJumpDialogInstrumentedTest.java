package modder.hub.dexeditor.activity;

import static org.junit.Assert.assertEquals;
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
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation;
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
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.editor.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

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

        dexFile = File.createTempFile("dex-jump-dialog-", ".dex", context.getCacheDir());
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
     * dialogs now go through BaseDialog + DialogUtil.showHorizontal with the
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

package io.github.abdurazaaqmohammed.ui.viewer.compare;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.text.InputType;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11x;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction21c;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.github.difflib.text.DiffRow;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.re.dex.DexCompareEngine;
import io.github.abdurazaaqmohammed.ui.viewer.compare.CompareDexActivity;

/**
 * CompareDexActivity jump-to-line dialog (Wave E): two one-class DEX
 * fixtures differing only in a returned const-string; after opening the
 * class diff, the shared outlined jump field keeps the dialog open with
 * inline {@code TextInputLayout} errors for empty/out-of-range input and
 * dismisses on a valid line.
 */
@SdkSuppress(minSdkVersion = 29)
public class CompareDexJumpInstrumentedTest {

    private static final String TYPE = "Lcom/example/Foo;";

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private CompareDexActivity activity;
    private File dex1;
    private File dex2;
    private Menu menu;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private SharedPreferences comparePrefs;
    private Map<String, ?> comparePrefsBefore;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));

        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        comparePrefs = context.getSharedPreferences("compare_dex_prefs", Context.MODE_PRIVATE);
        comparePrefsBefore = new HashMap<>(comparePrefs.getAll());
        // These legs exercise RecyclerView rows and scroll state, which are shown in unified mode.
        assertTrue(comparePrefs.edit().putString("view_mode", "UNIFIED").commit());
        // BaseActivity may redirect without the all-files grant; the fixture
        // files live in cacheDir, so this is a safety grant only.
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation().executeShellCommand(
                "appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            while (input.read(buffer) != -1) { /* wait for appops */ }
        }

        dex1 = writeLiteralDex("compare-dex-jump-left-", "one");
        dex2 = writeLiteralDex("compare-dex-jump-right-", "two");

        activity = (CompareDexActivity) instrumentation.startActivitySync(
                CompareDexActivity.intent(context, List.of(dex1), List.of(dex2))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() {
        instrumentation.runOnMainSync(() -> {
            if (activity != null && !activity.isDestroyed()) activity.finish();
        });
        instrumentation.waitForIdleSync();
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> restore(prefs, prefsBefore));
            instrumentation.waitForIdleSync();
        }
        if (comparePrefsBefore != null) {
            instrumentation.runOnMainSync(() -> restore(comparePrefs, comparePrefsBefore));
            instrumentation.waitForIdleSync();
        }
        if (dex1 != null && dex1.exists()) dex1.delete();
        if (dex2 != null && dex2.exists()) dex2.delete();
    }

    @Test public void jumpDialogValidationAndDismiss() throws Exception {
        pollClassesLoaded();
        openFirstDiff();
        pollDiffLinesLoaded();

        String title = context.getString(R.string.jump_to_line);
        instrumentation.runOnMainSync(() -> {
            View toolbar = activity.findViewById(R.id.compare_dex_toolbar);
            assertNotNull("CompareDex toolbar present", toolbar);
            menu = new PopupMenu(activity, toolbar).getMenu();
            assertTrue("Options menu created", activity.onCreateOptionsMenu(menu));
            assertNotNull("Jump menu item present", menu.findItem(R.id.action_diff_jump));
            assertTrue("Jump menu item handled", activity.onOptionsItemSelected(
                    menu.findItem(R.id.action_diff_jump)));
        });
        instrumentation.waitForIdleSync();

        View dialog = pollDialogByTitle(title, 30_000);
        assertNotNull("Jump-to-line dialog shown", dialog);

        List<TextInputLayout> fields = findAll(dialog, TextInputLayout.class);
        assertEquals("Exactly one outlined jump field", 1, fields.size());
        TextInputLayout field = fields.get(0);

        AtomicReference<TextInputEditText> inputRef = new AtomicReference<>();
        AtomicReference<String> placeholderRef = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            assertEquals(TextInputLayout.BOX_BACKGROUND_OUTLINE, field.getBoxBackgroundMode());
            assertEquals(context.getString(R.string.enter_line_to_jump_to),
                    field.getHint().toString());
            assertNotNull("Jump field has an edit text", field.getEditText());
            TextInputEditText input = (TextInputEditText) field.getEditText();
            inputRef.set(input);
            assertEquals(InputType.TYPE_CLASS_NUMBER,
                    input.getInputType() & InputType.TYPE_MASK_CLASS);
            placeholderRef.set(field.getPlaceholderText() == null ? null
                    : field.getPlaceholderText().toString());
        });
        assertNotNull("Jump input captured", inputRef.get());
        TextInputEditText input = inputRef.get();
        String placeholder = placeholderRef.get();
        assertNotNull("Range placeholder present", placeholder);
        assertTrue("Placeholder is a range hint: " + placeholder,
                placeholder.startsWith("1\u2026"));
        int lines = Integer.parseInt(placeholder.substring(placeholder.indexOf('\u2026') + 1));
        assertTrue("Placeholder line count >= 1: " + placeholder, lines >= 1);

        // Empty input: keep-open inline error.
        clickButton(dialog, android.R.id.button1);
        assertNotNull("Dialog stays open on empty input", pollDialogByTitle(title, 2_000));
        assertEquals(context.getString(R.string.enter_line_to_jump_to), fieldError(field));

        // Out-of-range input: keep-open inline error.
        instrumentation.runOnMainSync(() -> input.setText("999999"));
        clickButton(dialog, android.R.id.button1);
        assertNotNull("Dialog stays open on out-of-range input", pollDialogByTitle(title, 2_000));
        assertEquals(context.getString(R.string.value_is_out_of_range), fieldError(field));

        // Valid line within the advertised range: dismisses.
        String valid = lines >= 2 ? "2" : "1";
        instrumentation.runOnMainSync(() -> input.setText(valid));
        clickButton(dialog, android.R.id.button1);
        instrumentation.waitForIdleSync();
        assertNull("Jump dialog dismissed after valid line", pollDialogByTitle(title, 0));
    }

    @Test public void recreationRestoresDiffScreenAndScroll() throws Exception {
        pollClassesLoaded();
        openFirstDiff();
        pollDiffLinesLoaded();

        AtomicInteger preCount = new AtomicInteger(-1);
        instrumentation.runOnMainSync(() -> {
            RecyclerView list = (RecyclerView) reflectiveFieldValue("diffListView");
            assertNotNull("Diff adapter present", list.getAdapter());
            preCount.set(list.getAdapter().getItemCount());
        });
        assertTrue("Diff adapter populated", preCount.get() > 0);
        int chosen = preCount.get() > 1 ? preCount.get() - 1 : 0;

        AtomicReference<String> capturedType = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                Field hideChanged = CompareDexActivity.class.getDeclaredField("hideChanged");
                hideChanged.setAccessible(true);
                hideChanged.setBoolean(activity, true);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
            capturedType.set((String) reflectiveFieldValue("currentType"));
        });
        assertNotNull("Current type captured", capturedType.get());

        instrumentation.runOnMainSync(() ->
                dexDiffLayoutManagerOnMain().scrollToPositionWithOffset(chosen, -10));
        instrumentation.waitForIdleSync();
        // The last-row target may clamp when the short fixture fits the
        // viewport, so capture the settled position (equal to the target
        // whenever it is reachable) and assert restore against that.
        AtomicInteger settledPos = new AtomicInteger(-1);
        long settleDeadline = SystemClock.uptimeMillis() + 5_000;
        while (SystemClock.uptimeMillis() < settleDeadline) {
            instrumentation.runOnMainSync(() ->
                    settledPos.set(dexDiffLayoutManagerOnMain().findFirstVisibleItemPosition()));
            if (settledPos.get() == chosen) break;
            Thread.sleep(100);
        }
        instrumentation.waitForIdleSync();

        Bundle bundle = new Bundle();
        int[] expectedPos = {-1};
        int[] expectedOffset = {0};
        instrumentation.runOnMainSync(() -> {
            LinearLayoutManager lm = dexDiffLayoutManagerOnMain();
            RecyclerView list = (RecyclerView) reflectiveFieldValue("diffListView");
            expectedPos[0] = lm.findFirstVisibleItemPosition();
            View firstChild = lm.getChildAt(0);
            expectedOffset[0] = firstChild == null ? 0
                    : firstChild.getTop() - list.getPaddingTop();
            activity.onSaveInstanceState(bundle);
        });
        assertTrue("saved bundle lost the diff-screen flag",
                bundle.getBoolean("dexcmp_diff_screen", false));
        assertEquals("saved bundle lost the current type",
                capturedType.get(), bundle.getString("dexcmp_current_type"));
        assertTrue("saved bundle lost the hide-changed toggle",
                bundle.getBoolean("dexcmp_hide_changed", false));
        assertEquals("saved bundle lost the scroll position",
                expectedPos[0], bundle.getInt("dexcmp_scroll_pos", -1));
        assertEquals("saved bundle scroll offset",
                expectedOffset[0], bundle.getInt("dexcmp_scroll_offset", Integer.MIN_VALUE));
        int chosenPos = expectedPos[0];
        assertTrue("settled scroll position captured", chosenPos >= 0);

        recreateDexActivity();

        boolean[] matched = {false};
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (!matched[0] && SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                Boolean diffScreen = (Boolean) reflectiveFieldValue("diffScreen");
                String type = (String) reflectiveFieldValue("currentType");
                Boolean hideChanged = (Boolean) reflectiveFieldValue("hideChanged");
                RecyclerView list = (RecyclerView) reflectiveFieldValue("diffListView");
                int count = list.getAdapter() == null ? -1 : list.getAdapter().getItemCount();
                int first = list.getLayoutManager() instanceof LinearLayoutManager lm
                        ? lm.findFirstVisibleItemPosition() : -1;
                matched[0] = Boolean.TRUE.equals(diffScreen)
                        && capturedType.get().equals(type)
                        && Boolean.TRUE.equals(hideChanged)
                        && count == preCount.get()
                        && first == chosenPos;
            });
            if (!matched[0]) Thread.sleep(200);
        }
        assertTrue("recreated activity did not restore diff screen, type, "
                + "hide-changed toggle and scroll position", matched[0]);
    }

    @Test public void diffStatusNameColorsResolveThemeTokens() throws Exception {
        File emptyDex = writeEmptyDex("compare-dex-empty-");
        try {
            // REMOVED leg: Foo exists only on the left, so its class-list
            // name resolves through the Material colorError token.
            finishAndAwaitDestroyed();
            relaunchCompareDex(dex1, emptyDex);
            pollClassesLoaded();
            int expectedRemoved = resolveThemeColorOnMain(
                    com.google.android.material.R.attr.colorError, 0xFFF44336);
            int actualRemoved = pollClassNameColor("Foo");
            assertEquals("REMOVED class name uses the colorError token",
                    expectedRemoved, actualRemoved);

            // ADDED leg: Foo exists only on the right, so its class-list
            // name resolves through the diffAdded token.
            finishAndAwaitDestroyed();
            relaunchCompareDex(emptyDex, dex1);
            pollClassesLoaded();
            int expectedAdded = resolveThemeColorOnMain(R.attr.diffAdded, 0xFF4CAF50);
            int actualAdded = pollClassNameColor("Foo");
            assertEquals("ADDED class name uses the diffAdded token",
                    expectedAdded, actualAdded);
        } finally {
            if (emptyDex.exists()) emptyDex.delete();
        }
    }

    @Test public void diffRowBackgroundsResolveThemeTokens() throws Exception {
        pollClassesLoaded();
        openFirstDiff();
        pollDiffLinesLoaded();

        int[] expected = new int[2];
        instrumentation.runOnMainSync(() -> {
            int removed = MaterialColors.getColor(activity,
                    com.google.android.material.R.attr.colorError, 0xFFF44336);
            int added = MaterialColors.getColor(activity, R.attr.diffAdded, 0xFF4CAF50);
            expected[0] = ColorUtils.setAlphaComponent(removed, 0x33);
            expected[1] = ColorUtils.setAlphaComponent(added, 0x33);
        });

        // The literal differs between the fixtures, so the first CHANGE line
        // carries the deleted (old) and inserted (new) backgrounds.
        AtomicInteger changePosition = new AtomicInteger(-1);
        instrumentation.runOnMainSync(() -> {
            try {
                Field diffLinesField = CompareDexActivity.class.getDeclaredField("diffLines");
                diffLinesField.setAccessible(true);
                List<?> lines = (List<?>) diffLinesField.get(activity);
                assertNotNull("Diff lines present", lines);
                for (int i = 0; i < lines.size(); i++) {
                    Field tagField = lines.get(i).getClass().getDeclaredField("tag");
                    tagField.setAccessible(true);
                    if (DiffRow.Tag.CHANGE.equals(tagField.get(lines.get(i)))) {
                        changePosition.set(i);
                        break;
                    }
                }
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        assertTrue("Fixture produced a CHANGE diff line", changePosition.get() >= 0);
        instrumentation.runOnMainSync(() -> dexDiffLayoutManagerOnMain()
                .scrollToPositionWithOffset(changePosition.get(), 0));
        instrumentation.waitForIdleSync();

        int[] actual = {Integer.MIN_VALUE, Integer.MIN_VALUE};
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline
                && actual[0] == Integer.MIN_VALUE) {
            instrumentation.runOnMainSync(() -> {
                RecyclerView diffList = (RecyclerView) reflectiveFieldValue("diffListView");
                if (diffList == null) return;
                for (int i = 0; i < diffList.getChildCount(); i++) {
                    View row = diffList.getChildAt(i);
                    View oldSide = row.findViewById(R.id.side_old);
                    View newSide = row.findViewById(R.id.side_new);
                    if (oldSide == null || newSide == null) {
                        oldSide = row.findViewById(R.id.unified_row_old);
                        newSide = row.findViewById(R.id.unified_row_new);
                    }
                    if (oldSide == null || newSide == null) continue;
                    int oldColor = backgroundColorOf(oldSide);
                    int newColor = backgroundColorOf(newSide);
                    if (oldColor == expected[0] && newColor == expected[1]) {
                        actual[0] = oldColor;
                        actual[1] = newColor;
                        return;
                    }
                }
            });
            if (actual[0] == Integer.MIN_VALUE) Thread.sleep(200);
        }
        assertTrue("CHANGE diff row laid out with token backgrounds (old="
                + Integer.toHexString(actual[0]) + ", new="
                + Integer.toHexString(actual[1]) + ")", actual[0] != Integer.MIN_VALUE);
        assertEquals("Old/deleted side background alpha-blends the colorError token",
                expected[0], actual[0]);
        assertEquals("New/inserted side background alpha-blends the diffAdded token",
                expected[1], actual[1]);
    }

    private Object reflectiveFieldValue(String name) {
        try {
            Field field = CompareDexActivity.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(activity);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    // Must run on the main thread.
    private LinearLayoutManager dexDiffLayoutManagerOnMain() {
        RecyclerView list = (RecyclerView) reflectiveFieldValue("diffListView");
        return (LinearLayoutManager) list.getLayoutManager();
    }

    private void recreateDexActivity() {
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                CompareDexActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(() -> activity.recreate());
            Activity restored = monitor.waitForActivityWithTimeout(15000);
            instrumentation.removeMonitor(monitor);
            assertNotNull("recreated activity was not launched", restored);
            activity = (CompareDexActivity) restored;
            instrumentation.waitForIdleSync();
        } finally {
            instrumentation.removeMonitor(monitor);
        }
    }

    private void relaunchCompareDex(File left, File right) {
        activity = (CompareDexActivity) instrumentation.startActivitySync(
                CompareDexActivity.intent(context, List.of(left), List.of(right))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrumentation.waitForIdleSync();
    }

    private void finishAndAwaitDestroyed() throws Exception {
        CompareDexActivity finishing = activity;
        instrumentation.runOnMainSync(() -> {
            if (finishing != null && !finishing.isDestroyed()) finishing.finish();
        });
        instrumentation.waitForIdleSync();
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while ((finishing == null || !finishing.isDestroyed())
                && SystemClock.uptimeMillis() < deadline) {
            Thread.sleep(100);
        }
        assertTrue("Previous CompareDexActivity destroyed",
                finishing != null && finishing.isDestroyed());
    }

    private int resolveThemeColorOnMain(int attrId, int fallback) {
        AtomicInteger color = new AtomicInteger(Integer.MIN_VALUE);
        instrumentation.runOnMainSync(() ->
                color.set(MaterialColors.getColor(activity, attrId, fallback)));
        return color.get();
    }

    private int pollClassNameColor(String needle) throws Exception {
        AtomicInteger color = new AtomicInteger(Integer.MIN_VALUE);
        AtomicBoolean expandedDir = new AtomicBoolean(false);
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                RecyclerView classList = activity.findViewById(R.id.dex_class_list);
                if (classList == null) return;
                for (int i = 0; i < classList.getChildCount(); i++) {
                    View row = classList.getChildAt(i);
                    TextView name = row.findViewById(R.id.node_name);
                    if (name == null || name.getText() == null) continue;
                    if (name.getText().toString().contains(needle)) {
                        color.set(name.getCurrentTextColor());
                        return;
                    }
                }
                // Folder rows start collapsed, so the class row is not laid
                // out until its package row is expanded once.
                if (!expandedDir.get()) {
                    for (int i = 0; i < classList.getChildCount(); i++) {
                        View row = classList.getChildAt(i);
                        View arrow = row.findViewById(R.id.node_arrow);
                        if (arrow != null && arrow.getVisibility() == View.VISIBLE) {
                            row.performClick();
                            expandedDir.set(true);
                            break;
                        }
                    }
                }
            });
            if (color.get() != Integer.MIN_VALUE) return color.get();
            Thread.sleep(200);
        }
        assertTrue("Class row containing '" + needle + "' laid out in class list", false);
        return color.get();
    }

    private static int backgroundColorOf(View view) {
        Drawable background = view.getBackground();
        return background instanceof ColorDrawable colorDrawable
                ? colorDrawable.getColor() : Integer.MIN_VALUE;
    }

    private File writeEmptyDex(String prefix) throws Exception {
        File file = File.createTempFile(prefix, ".dex", context.getCacheDir());
        FileDataStore store = new FileDataStore(file);
        try {
            new DexPool(Opcodes.getDefault()).writeTo(store);
        } finally {
            store.close();
        }
        return file;
    }

    private void pollClassesLoaded() throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        int classes = -1;
        boolean progressHidden = false;
        while (SystemClock.uptimeMillis() < deadline) {
            classes = reflectiveListSizeOnMain("allClasses");
            progressHidden = progressHiddenOnMain();
            if (progressHidden && classes > 0) return;
            Thread.sleep(200);
        }
        assertTrue("CompareDex classes loaded (progressHidden=" + progressHidden
                + ", allClasses=" + classes + ")", false);
    }

    private void openFirstDiff() throws Exception {
        instrumentation.runOnMainSync(() -> {
            try {
                Field allClasses = CompareDexActivity.class.getDeclaredField("allClasses");
                allClasses.setAccessible(true);
                List<?> classes = (List<?>) allClasses.get(activity);
                assertNotNull("Compared classes present", classes);
                assertTrue("At least one compared class", !classes.isEmpty());
                Method openDiff = CompareDexActivity.class.getDeclaredMethod(
                        "openDiff", io.github.abdurazaaqmohammed.domain.compare.dex.ComparedClass.class);
                openDiff.setAccessible(true);
                openDiff.invoke(activity, classes.get(0));
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        instrumentation.waitForIdleSync();
    }

    private void pollDiffLinesLoaded() throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        int lines = -1;
        boolean progressHidden = false;
        while (SystemClock.uptimeMillis() < deadline) {
            lines = reflectiveListSizeOnMain("diffLines");
            progressHidden = progressHiddenOnMain();
            if (progressHidden && lines > 0) return;
            Thread.sleep(200);
        }
        assertTrue("CompareDex diff lines loaded (progressHidden=" + progressHidden
                + ", diffLines=" + lines + ")", false);
    }

    private int reflectiveListSizeOnMain(String fieldName) {
        AtomicInteger size = new AtomicInteger(-1);
        instrumentation.runOnMainSync(() -> {
            try {
                Field field = CompareDexActivity.class.getDeclaredField(fieldName);
                field.setAccessible(true);
                Object value = field.get(activity);
                if (value instanceof List) size.set(((List<?>) value).size());
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        return size.get();
    }

    private boolean progressHiddenOnMain() {
        AtomicReference<Boolean> hidden = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            View progress = activity.findViewById(R.id.dex_compare_progress);
            hidden.set(progress == null || progress.getVisibility() != View.VISIBLE);
        });
        return Boolean.TRUE.equals(hidden.get());
    }

    private File writeLiteralDex(String prefix, String value) throws Exception {
        File file = File.createTempFile(prefix, ".dex", context.getCacheDir());
        FileDataStore store = new FileDataStore(file);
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
                    List.of(literalMethod(value))));
            pool.writeTo(store);
        } finally {
            store.close();
        }
        return file;
    }

    private static ImmutableMethod literalMethod(String value) {
        // RETURN_OBJECT is an 11x instruction (return-object v0), unlike the
        // 10x RETURN_VOID used by the Dex editor fixture.
        return new ImmutableMethod(TYPE, "value", Collections.emptyList(),
                "Ljava/lang/String;",
                AccessFlags.PUBLIC.getValue() | AccessFlags.STATIC.getValue(),
                Collections.emptySet(), Collections.emptySet(),
                new ImmutableMethodImplementation(1, List.of(
                        new ImmutableInstruction21c(Opcode.CONST_STRING, 0,
                                new ImmutableStringReference(value)),
                        new ImmutableInstruction11x(Opcode.RETURN_OBJECT, 0)), null, null));
    }

    private String fieldError(TextInputLayout field) {
        AtomicReference<String> error = new AtomicReference<>();
        instrumentation.runOnMainSync(() ->
                error.set(field.getError() == null ? null : field.getError().toString()));
        return error.get();
    }

    private View pollDialogByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != activity) continue;
                View titleView = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (titleView instanceof TextView textView
                        && title.equals(textView.getText().toString())) {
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
        while (c instanceof ContextWrapper wrapper) {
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

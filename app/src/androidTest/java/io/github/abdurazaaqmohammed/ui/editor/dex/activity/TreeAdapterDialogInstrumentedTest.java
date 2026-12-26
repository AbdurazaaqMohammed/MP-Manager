package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.viewpager2.widget.ViewPager2;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.editor.dex.fragment.SearchFragment;

/**
 * TreeAdapter tail (Wave E): search-result popup and copy submenu via
 * PopupMenus, and the class-tree delete confirmation on shared dialog
 * construction. Snippet/modified/history popup variants share the
 * PopupMenus construction but need snippet/history result states.
 */
@SdkSuppress(minSdkVersion = 29)
public class TreeAdapterDialogInstrumentedTest {

    private static final String TYPE = "Lcom/example/Foo;";
    private static final String SLASH = "com/example/Foo";

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity main;
    private DexEditorActivity activity;
    private File dexFile;
    private File fontFile;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false).commit();
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");

        fontFile = new File(context.getCacheDir(), "tree-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();

        dexFile = File.createTempFile("tree-dialog-", ".dex", context.getCacheDir());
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
                    List.of(new ImmutableMethod(TYPE, "foo", Collections.emptyList(), "V",
                            AccessFlags.PUBLIC.getValue() | AccessFlags.STATIC.getValue(),
                            Collections.emptySet(), Collections.emptySet(),
                            new ImmutableMethodImplementation(1,
                                    List.of(new ImmutableInstruction10x(
                                            com.android.tools.smali.dexlib2.Opcode.RETURN_VOID)),
                                    null, null)))));
            // Bar references Foo as a parameter type so the class-usage
            // search for Foo has a real snippet hit to long-press.
            pool.internClass(new ImmutableClassDef(
                    "Lcom/example/Bar;",
                    AccessFlags.PUBLIC.getValue(),
                    "Ljava/lang/Object;",
                    null,
                    null,
                    null,
                    null,
                    List.of(new ImmutableMethod("Lcom/example/Bar;", "bar",
                            List.of(new com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter(
                                    TYPE, null, null)), "V",
                            AccessFlags.PUBLIC.getValue() | AccessFlags.STATIC.getValue(),
                            Collections.emptySet(), Collections.emptySet(),
                            new ImmutableMethodImplementation(1,
                                    List.of(new ImmutableInstruction10x(
                                            com.android.tools.smali.dexlib2.Opcode.RETURN_VOID)),
                                    null, null)))));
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
        android.app.Activity opened = instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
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

    @After public void tearDown() throws Exception {
        instrumentation.runOnMainSync(() -> {
            if (activity != null && !activity.isDestroyed()) activity.finish();
            if (main != null && !main.isDestroyed()) main.finish();
        });
        instrumentation.waitForIdleSync();
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (dexFile != null && dexFile.exists()) dexFile.delete();
        if (fontFile != null) fontFile.delete();
    }

    @Test public void searchSnippetPopup() throws Exception {
        gotoTab(2);
        View searchView = searchFragmentView();
        instrumentation.runOnMainSync(() -> activity.searchClassUsages(SLASH));
        pollUntil(() -> recyclerRowHasText(searchView, "Bar"),
                "Search results contain the Bar row; rows=" + visibleRowTexts(searchView));

        // Expand the Bar class node with a real tap, then long-press the
        // usage snippet row (Bar.bar's Foo-typed parameter line).
        tapRowGesture(searchView, "Bar");
        pollUntil(() -> recyclerRowHasText(searchView, "bar("),
                "Usage snippet row visible after expanding; rows="
                        + visibleRowTexts(searchView));
        View popup = longPressRowGesture(searchView, "bar(",
                activity.getString(android.R.string.copy), 30_000);
        assertNotNull("Snippet popup shown; windows=" + dumpWindowTexts(), popup);
        instrumentation.runOnMainSync(() -> {
            List<String> texts = popupTexts(popup);
            assertTrue("Copy row present: " + texts,
                    texts.contains(activity.getString(android.R.string.copy)));
        });
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        instrumentation.waitForIdleSync();
    }

    @Test public void classTreeDeleteDialogCancelKeepsRow() throws Exception {
        gotoTab(0);
        View treeRoot = activity.getWindow().getDecorView();
        expandToFoo(treeRoot);

        // The Foo class node carries method children and is built as a
        // directory-type node, so its popup is the Search/Add/Delete
        // variant (no Copy item); the copy submenu shares the migrated
        // PopupMenus construction verified via the snippet popup.
        View popup = longPressRow(treeRoot, "Foo",
                activity.getString(R.string.delete), 30_000);
        assertNotNull("Class-tree popup shown", popup);
        clickPopupItem(popup, activity.getString(R.string.delete));

        View dialog = pollByTitle(activity.getString(R.string.delete), 30_000);
        assertNotNull("Delete confirmation shown", dialog);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle), "delete title");
            TextView message = dialog.findViewById(android.R.id.message);
            assertNotNull("Delete message", message);
            assertTrue("Message names the class: " + message.getText(),
                    message.getText().toString().contains("Foo")
                            || message.getText().toString().contains("example"));
            assertAppFont(message, "delete message");
            TextView delete = dialog.findViewById(android.R.id.button1);
            assertEquals(activity.getString(R.string.delete), delete.getText().toString());
            assertAppFont(delete, "delete action");
            TextView cancel = dialog.findViewById(android.R.id.button2);
            assertAppFont(cancel, "delete cancel");
        });
        assertButton48(dialog, android.R.id.button1);
        assertButton48(dialog, android.R.id.button2);
        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
        assertTrue("Cancel keeps the Foo row", recyclerRowHasText(treeRoot, "Foo"));
    }

    private View searchFragmentView() throws Exception {
        AtomicReference<View> found = new AtomicReference<>();
        pollUntil(() -> {
            for (androidx.fragment.app.Fragment fragment
                    : activity.getSupportFragmentManager().getFragments()) {
                if (fragment instanceof SearchFragment search && search.isAdded()
                        && search.getView() != null) {
                    found.set(search.getView());
                    return true;
                }
            }
            return false;
        }, "Search fragment added");
        return found.get();
    }

    private void gotoTab(int position) throws Exception {
        instrumentation.runOnMainSync(() -> {
            ViewPager2 pager = activity.findViewById(R.id.explorer_view_pager);
            assertNotNull("Explorer pager present", pager);
            pager.setCurrentItem(position, false);
        });
        instrumentation.waitForIdleSync();
        Thread.sleep(300);
    }

    private void expandToFoo(View treeRoot) throws Exception {
        pollUntil(() -> anyRecyclerRowText(treeRoot), "Class tree rows loaded");
        for (int attempt = 0; attempt < 8; attempt++) {
            if (recyclerRowHasText(treeRoot, "Foo")) return;
            final boolean[] clicked = {false};
            instrumentation.runOnMainSync(() -> {
                for (RecyclerView recycler : all(treeRoot, RecyclerView.class)) {
                    for (int i = 0; i < recycler.getChildCount() && !clicked[0]; i++) {
                        View row = recycler.getChildAt(i);
                        if (rowTextContains(row, "com") || rowTextContains(row, "example")) {
                            for (View candidate : all(row, View.class)) {
                                if (candidate.hasOnClickListeners()
                                        && candidate.performClick()) {
                                    clicked[0] = true;
                                    break;
                                }
                            }
                        }
                    }
                    if (clicked[0]) break;
                }
            });
            instrumentation.waitForIdleSync();
            Thread.sleep(500);
            if (!clicked[0]) break;
        }
        assertTrue("Foo row reachable in class tree; rows=" + visibleRowTexts(treeRoot),
                recyclerRowHasText(treeRoot, "Foo"));
    }

    private boolean anyRecyclerRowText(View root) {
        return !visibleRowTexts(root).isEmpty();
    }

    private List<String> visibleRowTexts(View root) {
        List<String> texts = new ArrayList<>();
        for (RecyclerView recycler : all(root, RecyclerView.class)) {
            for (int i = 0; i < recycler.getChildCount(); i++) {
                for (TextView text : all(recycler.getChildAt(i), TextView.class)) {
                    if (text.getText() != null && !text.getText().toString().isEmpty()) {
                        texts.add(text.getText().toString());
                    }
                }
            }
        }
        return texts;
    }

    // The first tree long-press is intercepted by the long-press hints
    // dialog; dismiss it (OK) so the real popup can appear.
    private boolean dismissLongPressHint() {
        boolean[] dismissed = {false};
        instrumentation.runOnMainSync(() -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != activity || !root.isShown()
                        || root == activity.getWindow().peekDecorView()) continue;
                boolean hint = false;
                for (TextView text : all(root, TextView.class)) {
                    if (text.getText() != null
                            && text.getText().toString().contains("Long-press actions")) {
                        hint = true;
                    }
                }
                if (hint) {
                    View ok = root.findViewById(android.R.id.button1);
                    if (ok != null) dismissed[0] = ok.performClick();
                }
            }
        });
        return dismissed[0];
    }

    private View longPressRow(View root, String needle, String popupText, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            if (dismissLongPressHint()) {
                instrumentation.waitForIdleSync();
                Thread.sleep(300);
            }
            final boolean[] clicked = {false};
            instrumentation.runOnMainSync(() -> {
                for (RecyclerView recycler : all(root, RecyclerView.class)) {
                    for (int i = 0; i < recycler.getChildCount() && !clicked[0]; i++) {
                        View row = recycler.getChildAt(i);
                        if (rowTextContains(row, needle)) {
                            for (View candidate : all(row, View.class)) {
                                if (candidate.hasOnLongClickListeners()
                                        && candidate.performLongClick()) {
                                    clicked[0] = true;
                                    break;
                                }
                            }
                        }
                    }
                }
            });
            instrumentation.waitForIdleSync();
            if (clicked[0]) {
                View popup = pollPopupText(popupText, 5_000);
                if (popup != null) return popup;
            }
            Thread.sleep(300);
        }
        return null;
    }

    private void tapRowGesture(View root, String needle) throws Exception {
        int[] center = rowCenter(root, needle);
        assertNotNull("Row found for tap: " + needle, center);
        injectTap(center[0], center[1], 60);
        instrumentation.waitForIdleSync();
        Thread.sleep(500);
    }

    private View longPressRowGesture(View root, String needle, String popupText,
                                       long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            if (dismissLongPressHint()) {
                instrumentation.waitForIdleSync();
                Thread.sleep(300);
            }
            int[] center = rowCenter(root, needle);
            if (center != null) {
                injectTap(center[0], center[1], 900);
                instrumentation.waitForIdleSync();
                View popup = pollPopupText(popupText, 5_000);
                if (popup != null) return popup;
            }
            Thread.sleep(300);
        }
        return null;
    }

    private void injectTap(float x, float y, long holdMs) throws Exception {
        long now = SystemClock.uptimeMillis();
        android.view.MotionEvent down = android.view.MotionEvent.obtain(
                now, now, android.view.MotionEvent.ACTION_DOWN, x, y, 0);
        instrumentation.sendPointerSync(down);
        down.recycle();
        Thread.sleep(holdMs);
        long upAt = SystemClock.uptimeMillis();
        android.view.MotionEvent up = android.view.MotionEvent.obtain(
                now, upAt, android.view.MotionEvent.ACTION_UP, x, y, 0);
        instrumentation.sendPointerSync(up);
        up.recycle();
        instrumentation.waitForIdleSync();
    }

    private int[] rowCenter(View root, String needle) throws Exception {
        int[][] holder = new int[1][];
        instrumentation.runOnMainSync(() -> {
            for (RecyclerView recycler : all(root, RecyclerView.class)) {
                for (int i = 0; i < recycler.getChildCount(); i++) {
                    View row = recycler.getChildAt(i);
                    if (rowTextContains(row, needle) && row.getWidth() > 0) {
                        int[] location = new int[2];
                        row.getLocationOnScreen(location);
                        holder[0] = new int[]{location[0] + row.getWidth() / 2,
                                location[1] + row.getHeight() / 2};
                        return;
                    }
                }
            }
        });
        return holder[0];
    }

    private void clickPopupItem(View popup, String text) throws Exception {
        instrumentation.runOnMainSync(() -> {
            for (TextView candidate : all(popup, TextView.class)) {
                if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                    View row = candidate;
                    while (row.getParent() instanceof View parent
                            && !(parent instanceof android.widget.ListView)) {
                        row = parent;
                    }
                    android.widget.ListView list =
                            (android.widget.ListView) row.getParent();
                    int index = list.indexOfChild(row);
                    assertTrue("Popup item click handled: " + text,
                            list.performItemClick(row, index,
                                    list.getAdapter().getItemId(index)));
                    return;
                }
            }
            throw new AssertionError("Popup item not found: " + text
                    + "; popup texts=" + popupTexts(popup));
        });
        instrumentation.waitForIdleSync();
    }

    private void clickRow(View root, String needle) throws Exception {
        instrumentation.runOnMainSync(() -> {
            for (RecyclerView recycler : all(root, RecyclerView.class)) {
                for (int i = 0; i < recycler.getChildCount(); i++) {
                    View row = recycler.getChildAt(i);
                    if (rowTextContains(row, needle)) {
                        // itemContent carries both click and long-click
                        // listeners; the checkbox only carries a click.
                        for (View candidate : all(row, View.class)) {
                            if (candidate.hasOnClickListeners()
                                    && candidate.hasOnLongClickListeners()
                                    && candidate.performClick()) {
                                return;
                            }
                        }
                    }
                }
            }
            throw new AssertionError("Clickable row not found containing: " + needle);
        });
        instrumentation.waitForIdleSync();
    }

    private String dumpWindowTexts() {
        List<String> dumps = new ArrayList<>();
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != activity
                    || root == activity.getWindow().peekDecorView()) continue;
            dumps.add(root.getClass().getSimpleName() + popupTexts(root));
        }
        return dumps.toString();
    }

    private List<String> popupTexts(View popup) {
        List<String> texts = new ArrayList<>();
        for (TextView text : all(popup, TextView.class)) {
            if (text.getText() != null) texts.add(text.getText().toString());
        }
        return texts;
    }

    private boolean recyclerRowHasText(View root, String needle) {
        for (RecyclerView recycler : all(root, RecyclerView.class)) {
            for (int i = 0; i < recycler.getChildCount(); i++) {
                if (rowTextContains(recycler.getChildAt(i), needle)) return true;
            }
        }
        return false;
    }

    private boolean rowTextContains(View row, String needle) {
        for (TextView text : all(row, TextView.class)) {
            if (text.getText() != null && text.getText().toString().contains(needle)) return true;
        }
        return false;
    }

    private View pollPopupText(String text, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != activity || !root.isShown() || !root.isLaidOut()
                        || root == activity.getWindow().peekDecorView()) continue;
                for (TextView candidate : all(root, TextView.class)) {
                    if (candidate.getText() != null
                            && candidate.getText().toString().contains(text)) return root;
                }
            }
            Thread.sleep(200);
        }
        return null;
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != activity || !root.isShown() || !root.isLaidOut()
                        || root == activity.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate != null && title.contentEquals(candidate.getText())) return root;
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
        pollUntil(() -> {
            View button = dialog.findViewById(id);
            return button != null && button.getHeight() >= dp(48) && isAppFont((TextView) button);
        }, "Button keeps 48dp + app font: " + id);
    }

    private boolean isAppFont(TextView view) {
        android.graphics.Typeface font = AppFont.typeface(view.getContext());
        if (font == null || view == null) return false;
        android.graphics.Typeface actual = view.getTypeface();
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
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private static android.app.Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof android.app.Activity act) return act;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof android.app.Activity act ? act : null;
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

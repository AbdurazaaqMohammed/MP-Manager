package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.ui.editor.dex.fragment.SmaliMethodFieldListFragment;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliCursorUtils;

/**
 * Device acceptance for matrix item 5 (device side) and the clear-method
 * undo chain: clearing a method body must be one undoable step, undo must
 * bring the exact body back with no data loss, and the method navigation
 * list must follow the restored content.
 * Compiled only; device execution is lane V1 after the wiring slice lands.
 */
public class DexEditorClearMethodUndoDeviceTest {

    private static final String MARKER = "lane-d1-marker";

    private final DexEditorDeviceTestSupport support = new DexEditorDeviceTestSupport();
    private android.content.SharedPreferences navPrefs;

    @Before public void setUp() throws Exception {
        support.setUp();
        navPrefs = support.context.getSharedPreferences("smali_nav_menu_prefs", Context.MODE_PRIVATE);
        navPrefs.edit().clear().commit();
    }

    @After public void tearDown() throws Exception {
        navPrefs.edit().clear().commit();
        support.tearDown();
    }

    @Test public void clearMethodUndoRestoresBodyAndNavigationFollows() throws Exception {
        UnifiedEditorFragment fragment = support.openFooClass();
        String original = support.editorText(fragment);
        assertTrue("Fixture body present", original.contains(MARKER));

        // Clear method foo() from the method-list popup.
        SmaliMethodFieldListFragment list = openMethodList();
        View popup = longPressFooRowAndPollPopup(list);
        assertNotNull("Method popup shown", popup);
        clickPopupItem(popup, support.activity.getString(R.string.clear_method));

        // The cleared body loses the marker line entirely.
        support.pollUntil(() -> !textOf(fragment).contains(MARKER),
                "Method body cleared");
        String cleared = support.editorText(fragment);
        assertTrue("Cleared body keeps the method shell",
                cleared.contains(".method") && cleared.contains("foo"));

        // Undo brings the exact body back: no data loss.
        support.performToolbarAction(R.id.undo);
        support.pollUntil(() -> original.equals(textOf(fragment)),
                "Undo restores the original method body");

        // Navigation follows the restored content: jumping to foo() lands on
        // the method whose body again contains the marker.
        SmaliMethodFieldListFragment restoredList = openMethodList();
        clickFooRow(restoredList);
        support.pollUntil(() -> {
            if (support.activity.smaliMethodsFieldsStringsFragment == null) return true;
            return !support.activity.smaliMethodsFieldsStringsFragment.isAdded();
        }, "Navigation list dismissed after jump");
        support.pollUntil(() -> {
            int line = fragment.getEditor().getCursor().getLeftLine();
            CharSequence text = fragment.getEditor().getText();
            SmaliCursorUtils.MethodInfo info = SmaliCursorUtils.getMethodInfo(text, line);
            return info != null && "foo".equals(info.name) && textOf(fragment).contains(MARKER);
        }, "Navigation lands on the restored method body");
    }

    private String textOf(UnifiedEditorFragment fragment) {
        try {
            return support.editorText(fragment);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private SmaliMethodFieldListFragment openMethodList() throws Exception {
        support.instrumentation.runOnMainSync(
                () -> support.activity.getCurrentFragment().showMethodFieldList());
        support.pollUntil(() -> support.activity.smaliMethodsFieldsStringsFragment != null
                && support.activity.smaliMethodsFieldsStringsFragment.isAdded()
                && support.activity.smaliMethodsFieldsStringsFragment.getView() != null
                && !recyclers(support.activity.smaliMethodsFieldsStringsFragment.getView())
                        .isEmpty()
                && recyclers(support.activity.smaliMethodsFieldsStringsFragment.getView())
                        .get(0).getAdapter() != null
                && recyclers(support.activity.smaliMethodsFieldsStringsFragment.getView())
                        .get(0).getAdapter().getItemCount() > 0,
                "Method list fragment loaded with rows");
        return support.activity.smaliMethodsFieldsStringsFragment;
    }

    private View longPressFooRowAndPollPopup(SmaliMethodFieldListFragment fragment)
            throws Exception {
        long deadline = android.os.SystemClock.uptimeMillis() + 30_000;
        while (android.os.SystemClock.uptimeMillis() < deadline) {
            final View[] longClicked = {null};
            support.instrumentation.runOnMainSync(() -> {
                for (RecyclerView recycler : recyclers(fragment.getView())) {
                    for (int i = 0; i < recycler.getChildCount(); i++) {
                        View row = recycler.getChildAt(i);
                        if (!rowTextContains(row, "foo")) continue;
                        for (View candidate : all(row, View.class)) {
                            if (candidate.hasOnLongClickListeners() && candidate.performLongClick()) {
                                longClicked[0] = candidate;
                                break;
                            }
                        }
                        if (longClicked[0] != null) break;
                    }
                    if (longClicked[0] != null) break;
                }
            });
            if (longClicked[0] != null) {
                View found = pollPopupWithText(support.activity.getString(R.string.clear_method), 10_000);
                if (found != null) return found;
            }
            Thread.sleep(300);
        }
        return null;
    }

    private void clickFooRow(SmaliMethodFieldListFragment fragment) throws Exception {
        support.instrumentation.runOnMainSync(() -> {
            boolean clicked = false;
            for (RecyclerView recycler : recyclers(fragment.getView())) {
                for (int i = 0; i < recycler.getChildCount(); i++) {
                    View row = recycler.getChildAt(i);
                    if (rowTextContains(row, "foo")) {
                        assertTrue("Foo row click handled", row.performClick());
                        clicked = true;
                        break;
                    }
                }
                if (clicked) break;
            }
            assertTrue("Foo row found and clicked", clicked);
        });
        support.instrumentation.waitForIdleSync();
    }

    private View pollPopupWithText(String text, long timeoutMs) throws InterruptedException {
        long deadline = android.os.SystemClock.uptimeMillis() + timeoutMs;
        while (android.os.SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != support.activity || !root.isShown()
                        || !root.isLaidOut()
                        || root == support.activity.getWindow().peekDecorView()) continue;
                for (TextView candidate : all(root, TextView.class)) {
                    if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                        return root;
                    }
                }
            }
            Thread.sleep(200);
        }
        return null;
    }

    private void clickPopupItem(View popup, String text) throws Exception {
        support.instrumentation.runOnMainSync(() -> {
            for (TextView candidate : all(popup, TextView.class)) {
                if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                    View row = candidate;
                    while (row.getParent() instanceof View parent
                            && !(parent instanceof android.widget.ListView)) {
                        row = parent;
                    }
                    android.widget.ListView list = (android.widget.ListView) row.getParent();
                    int index = list.indexOfChild(row);
                    assertTrue("Popup item click handled: " + text,
                            list.performItemClick(row, index, list.getAdapter().getItemId(index)));
                    return;
                }
            }
            throw new AssertionError("Popup item not found: " + text);
        });
        support.instrumentation.waitForIdleSync();
    }

    private boolean rowTextContains(View row, String needle) {
        for (TextView text : all(row, TextView.class)) {
            if (text.getText() != null && text.getText().toString().contains(needle)) return true;
        }
        return false;
    }

    private List<RecyclerView> recyclers(View root) {
        return all(root, RecyclerView.class);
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
}

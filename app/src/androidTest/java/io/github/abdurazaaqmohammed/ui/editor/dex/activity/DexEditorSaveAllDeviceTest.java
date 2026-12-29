package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.Fragment;

import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.StringReference;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.util.misc.EditorTasks;

/**
 * Tests save-all through action_compile (SaveAndExitClickListener).
 * Checks activity state, FragmentManager state, committed DEX bytes, dialog views, and the tracked EditorTasks result.
 */
public class DexEditorSaveAllDeviceTest {

    private static final String FOO = "com/example/Foo";
    private static final String FOO_TYPE = "Lcom/example/Foo;";
    private static final String COMPILE_MARKER = "lane-t-compile-marker";
    private static final String DETACHED_MARKER = "lane-t-detached-marker";
    private static final String RESULT_MARKER = "lane-t-result-marker";

    private final DexEditorDeviceTestSupport support = new DexEditorDeviceTestSupport();

    @Before public void setUp() throws Exception {
        support.setUp();
    }

    @After public void tearDown() throws Exception {
        support.tearDown();
    }

    @Test public void compileMenuSavesDirtyTabBeforeCompiling() throws Exception {
        UnifiedEditorFragment fragment = support.openFooClass();
        byte[] before = readBytes(support.dexFile);
        assertFalse("Image lacks marker before compile", dexHasConstString(COMPILE_MARKER));

        insertInstruction(fragment, COMPILE_MARKER);
        support.pollUntil(this::fooBusinessDirty, "Business document dirty after edit");
        assertTrue("Tab is dirty in editor session", fooBusinessDirty());

        triggerCompileMenu();

        assertCommittedImageContains(COMPILE_MARKER, before);
        support.pollUntil(() -> !fooBusinessDirty(), "Business dirty cleared after successful save");
    }

    @Test public void saveAllUsesBusinessSnapshotIncludingDetached() throws Exception {
        UnifiedEditorFragment fragment = support.openFooClass();
        byte[] before = readBytes(support.dexFile);
        insertInstruction(fragment, DETACHED_MARKER);
        support.pollUntil(this::fooBusinessDirty, "Business document dirty after edit");

        // Detach the fragment through public FragmentManager APIs only. The
        // tab stays in activity.tabs and its session stays in DexEditorSession.
        support.onMain(() -> {
            DexEditorActivity.EditorTab tab = support.activity.getTabForClassName(FOO);
            assertNotNull("Foo tab open", tab);
            Fragment live = support.activity.getSupportFragmentManager()
                    .findFragmentByTag("f" + tab.id);
            assertNotNull("Foo fragment live before detach", live);
            support.activity.getSupportFragmentManager().beginTransaction()
                    .remove(live).commitNow();
            assertNull("Foo fragment detached from FragmentManager",
                    support.activity.getSupportFragmentManager()
                            .findFragmentByTag("f" + tab.id));
            assertTrue("Tab still open without a fragment", support.activity.tabs.contains(tab));
            return null;
        });
        support.pollUntil(this::fooBusinessDirty, "Detached tab stays business dirty");

        triggerCompileMenu();

        assertCommittedImageContains(DETACHED_MARKER, before);
        support.pollUntil(() -> !fooBusinessDirty(), "Detached tab business dirty cleared");
    }

    @Test public void backPromptListsBusinessDirtyTabs() throws Exception {
        UnifiedEditorFragment fragment = support.openFooClass();
        assertTrue("Open clean tab is not in businessDirtyTabs",
                Boolean.TRUE.equals(support.onMain(
                        () -> support.activity.businessDirtyTabs().isEmpty())));

        insertInstruction(fragment, COMPILE_MARKER);
        support.pollUntil(this::fooBusinessDirty, "Business document dirty after edit");

        DexEditorActivity.EditorTab tab =
                support.onMain(() -> support.activity.getTabForClassName(FOO));
        assertNotNull("Foo tab present", tab);
        String tabTitle = tab.title;
        List<DexEditorActivity.EditorTab> dirty =
                support.onMain(() -> support.activity.businessDirtyTabs());
        assertEquals("Only the edited tab is business dirty", 1, dirty.size());
        assertEquals("Business dirty list holds Foo", FOO, dirty.get(0).className);

        // First back hides the editor; second back opens the unsaved prompt.
        support.pollUntil(() -> {
            View pager = support.activity.findViewById(R.id.view_pager);
            return pager != null && pager.getVisibility() == View.VISIBLE
                    && pager.getTranslationX() == 0f;
        }, "Editor pager visible at rest");
        pressBack();
        support.pollUntil(() -> {
            View pager = support.activity.findViewById(R.id.view_pager);
            return pager != null && pager.getVisibility() == View.GONE;
        }, "Editor pager hidden after first back");
        pressBack();

        support.pollUntil(() -> findBackPromptDialog(tabTitle) != null,
                "Back prompt lists business dirty tab title");
        assertNotNull("Back prompt dialog present on main thread",
                support.onMain(() -> findBackPromptDialog(tabTitle)));
    }

    @Test public void saveAllReturnsResult757OnSuccess() throws Exception {
        final DexEditorActivity editor = support.activity;
        final EditorTasks.Result tracked = support.onMain(() -> {
            Intent wrapped = EditorTasks.prepare(
                    editor, new Intent(editor.getIntent()), "unregistered-probe-owner", 757);
            editor.getIntent().putExtras(wrapped);
            Field resultKeyField = EditorTasks.class.getDeclaredField("RESULT");
            resultKeyField.setAccessible(true);
            String resultKey = (String) resultKeyField.get(null);
            Field resultsField = EditorTasks.class.getDeclaredField("results");
            resultsField.setAccessible(true);
            Map<?, ?> results = (Map<?, ?>) resultsField.get(null);
            assertNotNull("EditorTasks tracked results present", results);
            synchronized (results) {
                EditorTasks.Result result = (EditorTasks.Result) results.get(
                        wrapped.getStringExtra(resultKey));
                assertNotNull("EditorTasks tracks this editor result", result);
                return result;
            }
        });

        UnifiedEditorFragment fragment = support.openFooClass();
        byte[] before = readBytes(support.dexFile);
        insertInstruction(fragment, RESULT_MARKER);
        support.pollUntil(this::fooBusinessDirty, "Business document dirty before compile");

        triggerCompileMenu();

        // MainActivity can drain the pending queue before this test observes it.
        // Read the retained result only on the main thread.
        support.pollUntil(() -> tracked.code == 757 && tracked.data != null
                        && (editor.isFinishing() || editor.isDestroyed()),
                "EditorTasks result 757 set and editor finished");
        support.onMain(() -> {
            assertEquals("Save-all returns result code 757", 757, tracked.code);
            Intent data = tracked.data;
            assertNotNull("Result intent present", data);
            assertNotNull("Result data uri present", data.getData());
            assertEquals("Result uri points to committed dex",
                    support.dexFile.getPath(), data.getData().getPath());
            return null;
        });
        assertCommittedImageContains(RESULT_MARKER, before);
        assertTrue("Committed image contains result edit", dexHasConstString(RESULT_MARKER));
        assertTrue("Editor finished after save-all success",
                Boolean.TRUE.equals(support.onMain(() -> editor.isFinishing() || editor.isDestroyed())));
    }

    private void pressBack() throws Exception {
        support.onMain(() -> {
            support.activity.onBackPressed();
            return null;
        });
        support.instrumentation.waitForIdleSync();
    }

    /** Inflates the production compile menu and dispatches its item via onOptionsItemSelected. */
    private void triggerCompileMenu() throws Exception {
        support.onMain(() -> {
            Toolbar toolbar = support.activity.findViewById(R.id._toolbar);
            assertNotNull("Editor toolbar present", toolbar);
            PopupMenu popup = new PopupMenu(support.activity, toolbar);
            try {
                popup.inflate(R.menu.dex_editor_main_menu);
                MenuItem compile = popup.getMenu().findItem(R.id.action_compile);
                assertNotNull("action_compile present in main menu", compile);
                assertEquals(R.id.action_compile, compile.getItemId());
                assertTrue("onOptionsItemSelected handles action_compile",
                        support.activity.onOptionsItemSelected(compile));
            } finally {
                popup.dismiss();
            }
            return null;
        });
        support.instrumentation.waitForIdleSync();
    }

    private void insertInstruction(UnifiedEditorFragment fragment, String marker) throws Exception {
        support.instrumentation.runOnMainSync(() -> {
            io.github.rosemoe.sora.text.Content content = fragment.getEditor().getText();
            int line = content.getLineCount() - 1;
            for (int i = 0; i < content.getLineCount(); i++) {
                if (content.getLineString(i).contains("return-void")) {
                    line = i;
                    break;
                }
            }
            content.insert(line, 0, "    const-string v0, \"" + marker + "\"\n");
        });
        support.pollUntil(() -> {
            try {
                return support.editorText(fragment).contains(marker);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        }, "Edit visible in editor");
    }

    private boolean fooBusinessDirty() {
        try {
            return Boolean.TRUE.equals(support.onMain(() -> {
                List<DexEditorActivity.EditorTab> dirty = support.activity.businessDirtyTabs();
                for (DexEditorActivity.EditorTab tab : dirty) {
                    if (FOO.equals(tab.className)) return true;
                }
                return false;
            }));
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private void assertCommittedImageContains(String marker, byte[] before) throws Exception {
        support.pollUntil(() -> {
            try {
                byte[] b = readBytes(support.dexFile);
                return b.length > 0 && !Arrays.equals(before, b) && dexHasConstString(marker);
            } catch (Exception e) {
                return false;
            }
        }, "Committed dex contains marker " + marker);
        byte[] after = readBytes(support.dexFile);
        assertTrue("Committed dex non-empty", after.length > 0);
        assertFalse("Committed dex image bytes changed from original fixture",
                Arrays.equals(before, after));
        assertTrue("Committed dex image contains the dirty edit in Foo",
                dexHasConstString(marker));
    }

    private boolean dexHasConstString(String marker) {
        try {
            DexBackedDexFile dex = DexFileFactory.loadDexFile(support.dexFile, null);
            for (ClassDef def : dex.getClasses()) {
                if (!FOO_TYPE.equals(def.getType())) continue;
                for (com.android.tools.smali.dexlib2.iface.Method method : def.getMethods()) {
                    if (method.getImplementation() == null) continue;
                    for (Instruction instruction : method.getImplementation().getInstructions()) {
                        if (instruction.getOpcode() != Opcode.CONST_STRING
                                || !(instruction instanceof ReferenceInstruction refInstruction)) {
                            continue;
                        }
                        if (refInstruction.getReference()
                                instanceof StringReference stringRef
                                && marker.equals(stringRef.getString())) {
                            return true;
                        }
                    }
                }
            }
            return false;
        } catch (Exception e) {
            throw new AssertionError("Failed to read committed dex image", e);
        }
    }

    private static byte[] readBytes(File file) throws Exception {
        try (FileInputStream in = new FileInputStream(file);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
            return out.toByteArray();
        }
    }

    private View findBackPromptDialog(String tabTitle) {
        String promptTitle = support.activity.getString(R.string.unsaved_changes);
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != support.activity) continue;
            if (findText(root, promptTitle) != null && findText(root, tabTitle) != null) {
                return root;
            }
        }
        return null;
    }

    private static TextView findText(View view, String text) {
        if (view instanceof TextView tv && text.equals(tv.getText().toString())) return tv;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static Activity ownerActivity(View root) {
        Context context = root.getContext();
        while (context instanceof ContextWrapper wrapper) {
            if (context instanceof Activity activity) return activity;
            context = wrapper.getBaseContext();
        }
        return context instanceof Activity activity ? activity : null;
    }
}

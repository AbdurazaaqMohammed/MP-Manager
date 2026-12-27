package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;

/**
 * Device acceptance for matrix item 8 (device side): typed edits must not
 * persist anywhere until the user triggers the explicit toolbar save, the
 * save clears the dirty state, and an unsaved dirty tab stays dirty across
 * Activity recreation.
 * Compiled only; device execution is lane V1 after the wiring slice lands.
 */
public class DexEditorSaveDirtyDeviceTest {

    private static final String INSERTED = "lane-d1-insert";

    private final DexEditorDeviceTestSupport support = new DexEditorDeviceTestSupport();

    @Before public void setUp() throws Exception {
        support.setUp();
    }

    @After public void tearDown() throws Exception {
        support.tearDown();
    }

    @Test public void editsStayUnsavedUntilToolbarSave() throws Exception {
        UnifiedEditorFragment fragment = support.openFooClass();
        insertInstruction(fragment);

        assertTrue("Tab dirty after edit", tabModified());
        assertTrue("Save action enabled after edit", saveEnabled());
        assertFalse("Edit not persisted before explicit save",
                treeSmali().contains(INSERTED));

        support.performToolbarAction(R.id.save);
        support.pollUntil(() -> !tabModified(), "Save clears the dirty state");
        assertFalse("Save action disabled after save", saveEnabled());
        assertTrue("Explicit save persists the edit", treeSmali().contains(INSERTED));
    }

    @Test public void unsavedDirtyTabStaysDirtyAcrossRecreation() throws Exception {
        UnifiedEditorFragment fragment = support.openFooClass();
        insertInstruction(fragment);
        support.pollUntil(() -> tabModified(), "Tab dirty after edit");

        android.app.Instrumentation.ActivityMonitor monitor = support.instrumentation.addMonitor(
                DexEditorActivity.class.getName(), null, false);
        support.instrumentation.runOnMainSync(() -> support.activity.recreate());
        android.app.Activity recreated =
                support.instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
        support.instrumentation.removeMonitor(monitor);
        assertTrue("Activity recreated", recreated instanceof DexEditorActivity);
        support.activity = (DexEditorActivity) recreated;
        support.waitForClassTree();

        UnifiedEditorFragment restored = support.openFooClass();
        support.pollUntil(() -> textOf(restored).contains(INSERTED),
                "Unsaved edit survives recreation");
        assertTrue("Tab stays dirty without save", tabModified());
        assertTrue("Save stays offered without save", saveEnabled());
    }

    private void insertInstruction(UnifiedEditorFragment fragment) throws Exception {
        support.instrumentation.runOnMainSync(() -> {
            io.github.rosemoe.sora.text.Content content = fragment.getEditor().getText();
            int line = content.getLineCount() - 1;
            for (int i = 0; i < content.getLineCount(); i++) {
                if (content.getLineString(i).contains("return-void")) {
                    line = i;
                    break;
                }
            }
            content.insert(line, 0, "    const-string v0, \"" + INSERTED + "\"\n");
        });
        support.pollUntil(() -> textOf(fragment).contains(INSERTED), "Edit visible in editor");
    }

    private String textOf(UnifiedEditorFragment fragment) {
        try {
            return support.editorText(fragment);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private boolean tabModified() {
        boolean[] value = {false};
        support.instrumentation.runOnMainSync(() -> {
            DexEditorActivity.EditorTab tab = support.activity.getTabForClassName("com/example/Foo");
            value[0] = tab != null && tab.isModified;
        });
        return value[0];
    }

    private boolean saveEnabled() throws Exception {
        boolean[] value = {false};
        support.instrumentation.runOnMainSync(() -> {
            androidx.appcompat.widget.Toolbar toolbar =
                    support.activity.findViewById(R.id._toolbar);
            assertNotNull("Editor toolbar present", toolbar);
            android.view.MenuItem save = toolbar.getMenu().findItem(R.id.save);
            value[0] = save != null && save.isEnabled();
        });
        return value[0];
    }

    private String treeSmali() throws Exception {
        String[] value = {null};
        support.instrumentation.runOnMainSync(() -> {
            try {
                com.android.tools.smali.dexlib2.iface.ClassDef def =
                        support.activity.classTree.classMap.get("com/example/Foo");
                assertNotNull("Fixture class in tree", def);
                value[0] = support.activity.classTree.getSmaliByType(def);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        return value[0];
    }
}

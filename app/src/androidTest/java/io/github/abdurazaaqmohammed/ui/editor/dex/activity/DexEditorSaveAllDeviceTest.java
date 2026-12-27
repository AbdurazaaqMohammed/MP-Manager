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

import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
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
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;

/**
 * Device coverage for save-all driven by action_compile (SaveAndExitClickListener).
 * Asserts only public activity state, FragmentManager state, the committed dex
 * file on disk, dialog view trees, and ActivityResultRegistry results.
 * Compiled only; device execution belongs to lane V1.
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
        final DexEditorActivity first = support.activity;
        support.onMain(() -> {
            first.finish();
            return null;
        });
        support.pollUntil(first::isDestroyed, "Initial editor closed before for-result launch");

        AtomicReference<ActivityResult> resultRef = new AtomicReference<>();
        AtomicReference<ActivityResultLauncher<Intent>> launcherRef = new AtomicReference<>();
        CountDownLatch delivered = new CountDownLatch(1);
        android.app.Instrumentation.ActivityMonitor monitor = support.instrumentation.addMonitor(
                DexEditorActivity.class.getName(), null, false);
        Activity launched;
        try {
            support.onMain(() -> {
                launcherRef.set(support.main.getActivityResultRegistry().register(
                        "lane-t-saveall-757-" + System.nanoTime(),
                        new ActivityResultContracts.StartActivityForResult(),
                        value -> {
                            resultRef.set(value);
                            delivered.countDown();
                        }));
                launcherRef.get().launch(new Intent(support.main, DexEditorActivity.class)
                        .putExtra("path", support.dexFile.getPath())
                        .putStringArrayListExtra("SelectedDexFiles",
                                new java.util.ArrayList<>(List.of(support.dexFile.getPath()))));
                return null;
            });
            launched = support.instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
        } finally {
            support.instrumentation.removeMonitor(monitor);
        }
        assertTrue("Editor launched for result", launched instanceof DexEditorActivity);
        final DexEditorActivity editor = (DexEditorActivity) launched;
        support.activity = editor;
        support.waitForClassTree();

        try {
            UnifiedEditorFragment fragment = support.openFooClass();
            insertInstruction(fragment, RESULT_MARKER);
            support.pollUntil(this::fooBusinessDirty, "Business document dirty before compile");

            triggerCompileMenu();

            assertTrue("Result delivered to ActivityResultLauncher",
                    delivered.await(30, TimeUnit.SECONDS));
            ActivityResult result = resultRef.get();
            assertNotNull("ActivityResult captured", result);
            assertEquals("Save-all returns result code 757", 757, result.getResultCode());
            Intent data = result.getData();
            assertNotNull("Result intent present", data);
            assertNotNull("Result data uri present", data.getData());
            assertEquals("Result uri points to committed dex",
                    support.dexFile.getPath(), data.getData().getPath());
            assertTrue("Editor finished after save-all success",
                    Boolean.TRUE.equals(support.onMain(
                            () -> editor.isFinishing() || editor.isDestroyed())));
            assertTrue("Committed image contains result edit",
                    dexHasConstString(RESULT_MARKER));
        } finally {
            support.onMain(() -> {
                if (launcherRef.get() != null) launcherRef.get().unregister();
                return null;
            });
        }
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

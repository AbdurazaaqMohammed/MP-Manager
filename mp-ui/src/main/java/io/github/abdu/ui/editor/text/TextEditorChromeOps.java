package io.github.abdu.ui.editor.text;

import androidx.appcompat.widget.Toolbar;
import androidx.appcompat.widget.TooltipCompat;
import androidx.core.view.GravityCompat;
import androidx.fragment.app.FragmentManager;
import androidx.recyclerview.widget.LinearLayoutManager;

import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.MPManager.R;

import java.io.File;

/** View wiring, title chrome, and reload/axml-toggle flows extracted from TextEditorActivity. */
final class TextEditorChromeOps {

    private TextEditorChromeOps() {
    }

    static void initViews(TextEditorActivity act) {
        act.drawerLayout = act.findViewById(R.id.drawer_layout);
        act.btnUndo = act.findViewById(R.id.btn_undo);
        act.btnRedo = act.findViewById(R.id.btn_redo);
        act.btnSave = act.findViewById(R.id.btn_save);
        act.btnWebPreview = act.findViewById(R.id.btn_web_preview);
        act.btnEdit = act.findViewById(R.id.btn_edit);
        act.btnFile = act.findViewById(R.id.btn_file);
        if (act.btnWebPreview != null) {
            TooltipCompat.setTooltipText(act.btnWebPreview, act.getString(R.string.wp_action_open_preview));
        }

        act.tabsRecyclerView = act.findViewById(R.id.tabs_recycler_view);
        act.tabsRecyclerView.setLayoutManager(new LinearLayoutManager(act));
        act.tabAdapter = new TextTabAdapter(act);
        act.tabsRecyclerView.setAdapter(act.tabAdapter);

        Toolbar toolbar = act.findViewById(R.id.toolbar);
        toolbar.setNavigationContentDescription(act.getString(R.string.navigation_drawer_open));
        toolbar.setNavigationOnClickListener(v -> act.drawerLayout.openDrawer(GravityCompat.START));
    }

    static void initEditorFragment(TextEditorActivity act) {
        FragmentManager fm = act.getSupportFragmentManager();
        act.editorFragment = (UnifiedEditorFragment) fm.findFragmentById(R.id.editor_container);
        if (act.editorFragment == null) {
            // Pass null (not "") for content: a non-null initialContentText makes the fragment's
            // posted init runnable wipe whatever text we set synchronously (e.g. decoded axml)
            act.editorFragment = UnifiedEditorFragment.newInstance(null, "Editor", null, UnifiedEditorFragment.TYPE_TEXT);
            fm.beginTransaction().replace(R.id.editor_container, act.editorFragment).commit();
            fm.executePendingTransactions();
        }
        act.editorFragment.setCallback(act);
    }

    static void updateTitleBar(TextEditorActivity act) {
        TextEditorActivity.EditorTab t = act.getCurrentTab();
        Toolbar toolbar = act.findViewById(R.id.toolbar);
        toolbar.setSubtitle(t != null ? t.title : null);
    }

    static void onToggleAxmlMode(TextEditorActivity act) {
        TextEditorActivity.EditorTab t = act.getCurrentTab();
        if (t == null || !t.loaded || t.loading || t.loadFailed) return;
        UnifiedEditorFragment f = act.getFragment();
        if (t.axml) {
            if (f == null || f.getEditor() == null) return;
            // Capture the decoded editor buffer now, not the archive temp file
            // or a tab's stale cached content when the picker completes.
            act.pickSaveCopyDir(t, f.getEditor().getText().toString(), true, true);
            return;
        }
        if (f == null || f.getEditor() == null) return;
        // Compile the live editor buffer directly to a new copy. Do not change
        // the tab's source format: Save must continue to preserve the original.
        act.pickSaveCopyDir(t, f.getEditor().getText().toString(), false, false, true);
    }

    static void reloadCurrentTab(TextEditorActivity act) {
        TextEditorActivity.EditorTab t = act.getCurrentTab();
        if (t == null || t.tailLoading || (t.file == null && t.fileUri == null)) return;
        Runnable perform = () -> {
            t.loaded = false;
            t.content = null;
            t.document = null;
            // A restored unsaved snapshot must not short-circuit the reload.
            t.pendingDecoded = null;
            t.loading = false;
            t.modified = false; // reloading discards the in-editor changes
            t.dirtyHold = false;
            act.loadTabContent(t);
            act.persistSession();
        };
        if (t.modified) {
            TextEditorActivity.applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(act)
                    .setTitle(R.string.unsaved_changes)
                    .setMessage(R.string.hex_discard_unsaved)
                    .setPositiveButton(R.string.reload_file, (d, w) -> perform.run())
                    .setNegativeButton(android.R.string.cancel, null)));
        } else {
            perform.run();
        }
    }

    static void saveButtonFlow(TextEditorActivity act) {
        UnifiedEditorFragment f = act.getFragment();
        TextEditorActivity.EditorTab tab = act.getCurrentTab();
        if (f == null || f.getEditor() == null || tab == null) return;
        act.saveFile(() -> {
            try {
                if (act.isFinishing() || act.isDestroyed()) return;
                if (tab.zipFilePath == null || tab.zipFilePath.isEmpty()) return;
                if (tab.file == null || !tab.file.isFile()) return;
                if (!new File(tab.zipFilePath).isFile()) return;
                tab.pendingArchiveUpdate = true;
                act.persistSession();
            } catch (Exception ignored) {}
        });
    }
}

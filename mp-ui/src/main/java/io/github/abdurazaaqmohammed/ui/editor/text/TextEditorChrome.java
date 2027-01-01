package io.github.abdurazaaqmohammed.ui.editor.text;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;

import android.view.View;

import androidx.appcompat.widget.Toolbar;
import androidx.appcompat.widget.TooltipCompat;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.fragment.app.FragmentManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import io.github.abdurazaaqmohammed.ui.common.widget.FastScrollerRecyclerView;

/** Editor chrome init extracted from {@link TextEditorActivity}. */
final class TextEditorChrome {

    private TextEditorChrome() {
    }

    static void initViews(TextEditorActivity host) {
        host.drawerLayout = host.findViewById(R.id.drawer_layout);
        host.btnUndo = host.findViewById(R.id.btn_undo);
        host.btnRedo = host.findViewById(R.id.btn_redo);
        host.btnSave = host.findViewById(R.id.btn_save);
        host.btnWebPreview = host.findViewById(R.id.btn_web_preview);
        host.btnEdit = host.findViewById(R.id.btn_edit);
        host.btnFile = host.findViewById(R.id.btn_file);
        if (host.btnWebPreview != null) {
            TooltipCompat.setTooltipText(host.btnWebPreview, host.getString(R.string.wp_action_open_preview));
        }

        host.tabsRecyclerView = (FastScrollerRecyclerView) host.findViewById(R.id.tabs_recycler_view);
        host.tabsRecyclerView.setLayoutManager(new LinearLayoutManager(host));
        host.tabAdapter = new TextTabAdapter(host);
        host.tabsRecyclerView.setAdapter(host.tabAdapter);

        Toolbar toolbar = host.findViewById(R.id.toolbar);
        toolbar.setNavigationContentDescription(host.getString(R.string.navigation_drawer_open));
        toolbar.setNavigationOnClickListener(v -> host.drawerLayout.openDrawer(GravityCompat.START));
    }

    static void initEditorFragment(TextEditorActivity host) {
        FragmentManager fm = host.getSupportFragmentManager();
        host.editorFragment = (UnifiedEditorFragment) fm.findFragmentById(R.id.editor_container);
        if (host.editorFragment == null) {
            // Pass null (not "") for content: a non-null initialContentText makes the fragment's
            // posted init runnable wipe whatever text we set synchronously (e.g. decoded axml)
            host.editorFragment = UnifiedEditorFragment.newInstance(null, "Editor", null, UnifiedEditorFragment.TYPE_TEXT);
            fm.beginTransaction().replace(R.id.editor_container, host.editorFragment).commit();
            fm.executePendingTransactions();
        }
        host.editorFragment.setCallback(host);
    }

    static void setupListeners(TextEditorActivity host) {
        host.btnUndo.setOnClickListener(v -> {
            UnifiedEditorFragment f = host.getFragment();
            if (f == null) return;
            if (f.editorSession() != null) {
                f.undoFromBusiness();
                host.updateUndoRedo(f.canUndoFromBusiness(), f.canRedoFromBusiness());
            } else if (f.getEditor() != null) {
                if (f.getEditor().canUndo()) f.getEditor().undo();
                host.updateUndoRedo(f.getEditor().canUndo(), f.getEditor().canRedo());
            }
        });

        host.btnRedo.setOnClickListener(v -> {
            UnifiedEditorFragment f = host.getFragment();
            if (f == null) return;
            if (f.editorSession() != null) {
                f.redoFromBusiness();
                host.updateUndoRedo(f.canUndoFromBusiness(), f.canRedoFromBusiness());
            } else if (f.getEditor() != null) {
                if (f.getEditor().canRedo()) f.getEditor().redo();
                host.updateUndoRedo(f.getEditor().canUndo(), f.getEditor().canRedo());
            }
        });

        host.btnSave.setOnClickListener(v -> host.saveButtonFlow());
        host.btnSave.setOnLongClickListener(v -> {
            TextEditorActivity.EditorTab tab = host.getCurrentTab();
            if (tab == null) return true;
            UnifiedEditorFragment f = host.getFragment();
            String text = f != null && f.getEditor() != null ? f.getEditor().getText().toString() : host.tabText(tab);
            host.pickSaveCopyDir(tab, text != null ? text : "", true);
            return true;
        });

        if (host.btnWebPreview != null) {
            host.btnWebPreview.setOnClickListener(v -> TextWebPreviewOps.previewCurrentHtmlTab(host));
        }

        host.btnEdit.setOnClickListener(v -> {
            UnifiedEditorFragment f = host.getFragment();
            if (f != null) f.showEditMenu(host.btnEdit);
        });

        host.btnFile.setOnClickListener(v -> {
            UnifiedEditorFragment f = host.getFragment();
            if (f != null) f.showFileMenu(host.btnFile);
        });

        host.btnFile.setOnLongClickListener(v -> {
            TextEditorActivity.EditorTab t = host.getCurrentTab();
            MinimizedEditors.minimize(host, R.string.text_editor, getTabMinimizeTitle(host, t));
            return true;
        });
    }

    static String getTabMinimizeTitle(TextEditorActivity host, TextEditorActivity.EditorTab t) {
        if (t == null) return null;
        String baseName = t.title != null ? t.title : (t.file != null ? t.file.getName() : null);
        String parentName = null;
        if (t.zipFilePath != null && !t.zipFilePath.isEmpty()) {
            parentName = new java.io.File(t.zipFilePath).getName();
        } else if (t.rootOriginalPath != null && !t.rootOriginalPath.isEmpty()) {
            java.io.File parent = new java.io.File(t.rootOriginalPath).getParentFile();
            if (parent != null && !android.text.TextUtils.isEmpty(parent.getName())) {
                parentName = parent.getName();
            }
        } else if (t.file != null && t.file.getParentFile() != null) {
            String pName = t.file.getParentFile().getName();
            if (!android.text.TextUtils.isEmpty(pName)) parentName = pName;
        }
        return MinimizedEditors.formatTitle(baseName, parentName);
    }

    static void updateTitleBar(TextEditorActivity host) {
        TextEditorActivity.EditorTab t = host.getCurrentTab();
        Toolbar toolbar = host.findViewById(R.id.toolbar);
        toolbar.setSubtitle(t != null ? t.title : null);
    }
}

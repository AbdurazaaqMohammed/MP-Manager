package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.text.TextUtils;
import android.view.View;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;

/** Builds the full DEX editor toolbar title and refreshes the toolbar state. */
final class DexToolbarHelper {

    private DexToolbarHelper() {
    }

    static CharSequence fullToolbarTitleText(DexEditorActivity activity) {
        boolean editorVisible = activity.viewPager != null
                && activity.viewPager.getVisibility() == View.VISIBLE
                && activity.currentTabIndex >= 0 && activity.currentTabIndex < activity.tabs.size();
        if (editorVisible) {
            DexEditorActivity.EditorTab tab = activity.tabs.get(activity.currentTabIndex);
            String full = tab.className != null ? tab.className.replace('/', '.') : "";
            if (full.isEmpty()) full = tab.title != null ? tab.title : "";
            if (!TextUtils.isEmpty(tab.javaMethodName)) {
                full = full.isEmpty() ? tab.javaMethodName : full + "." + tab.javaMethodName;
            } else if (tab.type == 1 && !full.isEmpty() && !full.endsWith(".java")) {
                full = full + ".java";
            }
            return full;
        }
        CharSequence t = activity.toolbar != null ? activity.toolbar.getTitle() : null;
        CharSequence s = activity.toolbar != null ? activity.toolbar.getSubtitle() : null;
        if (TextUtils.isEmpty(t)) return s != null ? s : "";
        if (TextUtils.isEmpty(s)) return t;
        return t + "\n" + s;
    }

    static void updateToolbar(DexEditorActivity activity) {
        if (activity.titlePopup != null) activity.titlePopup.dismiss();
        if (activity.getSupportActionBar() == null) return;

        boolean editorVisible = activity.viewPager.getVisibility() == View.VISIBLE
                && activity.currentTabIndex != -1
                && activity.currentTabIndex < activity.tabs.size();
        boolean isGraphTab = editorVisible && activity.tabs.get(activity.currentTabIndex).type == 2;
        if (isGraphTab) {
            activity.getSupportActionBar().setTitle(activity.tabs.get(activity.currentTabIndex).title);
            activity.getSupportActionBar().setSubtitle(null);
        } else if (editorVisible) {
            activity.getSupportActionBar().setTitle("");
            activity.getSupportActionBar().setSubtitle(null);
            UnifiedEditorFragment current = activity.getCurrentFragment();
            if (current != null) current.refreshStatusStrip();
        } else {
            activity.getSupportActionBar().setTitle(R.string.dex_editor_plus);
            if (activity.explorerViewPager != null
                    && activity.explorerViewPager.getCurrentItem() == 3
                    && activity.translationCounterShown) {
                // Keep the translation counter; it tracks the strings tab.
                return;
            }
            activity.setToolbarSubtitle(null);
        }
        activity.drawerToggle.setDrawerIndicatorEnabled(true);
        activity.getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        activity.drawerToggle.syncState();
        activity.invalidateOptionsMenu();
    }
}

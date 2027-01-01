package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.annotation.SuppressLint;
import android.os.Handler;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import androidx.core.view.GravityCompat;
import androidx.fragment.app.Fragment;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.ui.editor.dex.fragment.SearchFragment;
import io.github.abdurazaaqmohammed.ui.editor.dex.model.TreeNode;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliHelper;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.Notify_MT;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Future;

class DexTabNavigationController {
    private final DexEditorActivity activity;

    DexTabNavigationController(DexEditorActivity activity) {
        this.activity = activity;
    }

    public UnifiedEditorFragment getCurrentFragment() {
        return getFragmentAtIndex(activity.viewPager.getCurrentItem());
    }

    public UnifiedEditorFragment getFragmentAtIndex(int index) {
        if (index < 0 || index >= activity.tabs.size()) return null;
        Fragment fragment = activity.getSupportFragmentManager().findFragmentByTag("f" + activity.tabs.get(index).id);
        if (fragment instanceof UnifiedEditorFragment) {
            return (UnifiedEditorFragment) fragment;
        }
        return null;
    }

    void showTreeView() {
        if (activity.explorerViewPager != null) {
            activity.explorerViewPager.setCurrentItem(0);
        }
    }

    public void refreshExplorerPage(int position) {
        if (position == 1 && activity.classTree != null && activity.needsModifiedTreeRebuild) {
            activity.modifiedNodes.clear();
            activity.modifiedNodes.addAll(activity.classTree.buildEditedFullTree());
            activity.needsModifiedTreeRebuild = false;
        }

        if (position == 0 && !activity.needsExplorerRefresh) {
             // Avoid heavy refresh during swipe if not needed
             return;
        }

        Fragment fragment = activity.getSupportFragmentManager().findFragmentByTag("f" + (2000 + position));
        if (fragment instanceof ExplorerPageFragment explorerFrag) {
            if (explorerFrag.rv != null) {
                explorerFrag.rv.post(() -> {
                    explorerFrag.updateUI();
                    if (position == 0) activity.needsExplorerRefresh = false;
                });
            }
        } else if (fragment instanceof SearchFragment) {
            ((SearchFragment) fragment).refreshUI();
        }
    }

    // locate the class in the main treeview in the EXPLORER Tab
    public void locateClass(final String className) {
        if (activity.viewPager == null || activity.explorerViewPager == null) return;

        // Ensure we are not in editor mode
        if (activity.viewPager.getVisibility() == View.VISIBLE) {
            hideEditor();
        }

        // Close navigation drawer if it's open
        if (activity.drawerLayout != null && activity.drawerLayout.isDrawerOpen(GravityCompat.START)) {
            activity.drawerLayout.closeDrawers();
        }

        // Switch to the first tab (EXPLORER)
        activity.explorerViewPager.setCurrentItem(0, true);

        // Robust locate with retry mechanism to ensure fragment is ready
        final Handler handler = AppExecutors.mainHandler();
        handler.post(new Runnable() {
            private int retryCount = 0;

            @Override
            public void run() {
                Fragment f = activity.getSupportFragmentManager().findFragmentByTag("f2000");
                if (f instanceof ExplorerPageFragment && f.isAdded() && f.getView() != null) {
                    ((ExplorerPageFragment) f).locateNode(className);
                } else if (retryCount < 10) { // Retry for up to 1 second
                    retryCount++;
                    handler.postDelayed(this, 100);
                }
            }
        });
    }

    // open the class from the treenodes
    public void openClass(String className) {
        if (!activity.preserveSearchOrigins) activity.searchOrigins.clear();
        // Add/Update history
        TreeNode existingNode = null;
        for (TreeNode node : activity.historyNodes) {
            if (node.getFullName().equals(className)) {
                existingNode = node;
                break;
            }
        }
        if (existingNode != null) {
            activity.historyNodes.remove(existingNode);
            activity.historyNodes.add(0, existingNode);
        } else {
            activity.historyNodes.add(0, new TreeNode(SmaliHelper.extractSimpleName(className), className, 0, false));
        }

        refreshExplorerPage(1);

        int targetType = activity.isJavaMode ? 1 : 0;
        for (int i = 0; i < activity.tabs.size(); i++) {
            if (activity.tabs.get(i).className.equals(className) && activity.tabs.get(i).type == targetType) {
                showEditor(i);
                return;
            }
        }

        try {
            activity.dexVersion = activity.classTree.getOpenedDexVersion();
        } catch (Exception e) {
            activity.dexVersion = activity.dexPref.getInt("dexVer", 35);
        }

        if (activity.isJavaMode) {
            openClassInJava(className);
            return;
        }

        openSmaliTab(className);
    }

    public void openClassInJava(String className) {
        for (int i = 0; i < activity.tabs.size(); i++) {
            if (activity.tabs.get(i).className.equals(className) && activity.tabs.get(i).type == 1) {
                showEditor(i);
                return;
            }
        }

        final ProgressManager pd = new ProgressManager(activity, true)
                .setOperation(R.string.decompiling)
                .setText(activity.getString(R.string.decompiling))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> task = AppExecutors.io().submit(() -> {
            try {
                String java = activity.decompileClassToJava(className);
                if (pd.isCancelling() || Thread.currentThread().isInterrupted()) return;
                final String finalJava = java;
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (pd.isCancelling()) return;
                    addTab(className, SmaliHelper.extractSimpleName(className) + ".java", finalJava, 1);
                });
            } catch (final Exception e) {
                if (pd.isCancelling() || Thread.currentThread().isInterrupted()
                        || TransferCancelledException.isCancellation(e)) return;
                AppExecutors.runOnUiIfAlive(activity, () ->
                        Notify_MT.Notify(activity, activity.getString(R.string.error), e.toString(), activity.getString(R.string.close)));
            } finally {
                pd.onFinished();
                pd.dismiss();
            }
        });
        pd.bindFuture(task);
    }

    public void openClassInSmali(String className) {
        if (!activity.preserveSearchOrigins) activity.searchOrigins.clear();
        for (int i = 0; i < activity.tabs.size(); i++) {
            if (activity.tabs.get(i).className.equals(className) && activity.tabs.get(i).type == 0) {
                showEditor(i);
                return;
            }
        }
        openSmaliTab(className);
    }
    /** Opens or reuses a smali tab, seeding pending smali content when present. */
    private void openSmaliTab(String className) {
        try {
            activity.dexVersion = activity.classTree.getOpenedDexVersion();
        } catch (Exception e) {
            activity.dexVersion = activity.dexPref.getInt("dexVer", 35);
        }
        String content = null;
        if (activity.classTree != null && activity.classTree.getPendingSmaliMap() != null
                && activity.classTree.getPendingSmaliMap().containsKey(className))
            content = activity.classTree.getPendingSmaliMap().get(className);
        addTab(className, SmaliHelper.extractSimpleName(className), content, 0);
    }

    // method reposnsible for opening the editor tab according to the search reasult , line number and class name
    public void openClassAtLine(String className, int lineNumber, String query) {
        openClassAtLine(className, lineNumber, -1, query);
    }

    public void openClassAtLine(String className, int lineNumber, int column, String query) {
        openClass(className);

        // Find the tab we just opened or that was already open
        DexEditorActivity.EditorTab targetTab = null;
        int tabIndex = -1;
        for (int i = 0; i < activity.tabs.size(); i++) {
            if (activity.tabs.get(i).className.equals(className) && activity.tabs.get(i).type == 0) {
                targetTab = activity.tabs.get(i);
                tabIndex = i;
                break;
            }
        }

        if (targetTab != null) {
            // Set pending navigation info
            targetTab.pendingLine = lineNumber;
            targetTab.pendingColumn = column;
            targetTab.pendingQuery = query;

            // Navigate as soon as the editor is actually able to scroll. When a
            // result is opened from the search list the editor ViewPager is still
            // animating in (or a tab's view was recycled): jumping immediately
            // computed the scroll against a stale layout and the view ended up
            // somewhere else until something forced it back. consumePendingNavigation
            // waits for attach + shown + loaded, so the jump lands right at once.
            UnifiedEditorFragment fragment = getFragmentAtIndex(tabIndex);
            if (fragment != null) retryPendingNavigation(fragment, 0);
        }
    }

    /** Opens a class from search results and keeps the search origin stack. */
    public void openSearchResult(String className) {
        boolean previous = activity.preserveSearchOrigins;
        activity.preserveSearchOrigins = true;
        try {
            openClass(className);
        } finally {
            activity.preserveSearchOrigins = previous;
        }
    }

    /** Opens a search result line and keeps the search origin stack. */
    public void openSearchResultAtLine(String className, int lineNumber, int column, String query) {
        boolean previous = activity.preserveSearchOrigins;
        activity.preserveSearchOrigins = true;
        try {
            openClassAtLine(className, lineNumber, column, query);
        } finally {
            activity.preserveSearchOrigins = previous;
        }
    }

    /** Saves the current class and cursor line before a search starts. */
    void captureSearchOrigin() {
        if (activity.viewPager == null || activity.viewPager.getVisibility() != View.VISIBLE) return;
        if (activity.viewPager.getTranslationX() != 0) return;
        if (activity.currentTabIndex < 0 || activity.currentTabIndex >= activity.tabs.size()) return;
        DexEditorActivity.EditorTab tab = activity.tabs.get(activity.currentTabIndex);
        if (tab == null || tab.className == null) return;
        UnifiedEditorFragment fragment = getCurrentFragment();
        if (fragment == null || fragment.getEditor() == null) return;
        int line;
        int column;
        try {
            line = fragment.getEditor().getCursor().getLeftLine();
            column = fragment.getEditor().getCursor().getLeftColumn();
            int firstVisible = fragment.getEditor().getFirstVisibleLine();
            int lastVisible = fragment.getEditor().getLastVisibleLine();
            if (firstVisible >= 0 && lastVisible >= firstVisible
                    && (line < firstVisible || line > lastVisible)) {
                line = firstVisible;
                column = 0;
            }
        } catch (Exception ignored) {
            return;
        }
        if (line < 0) return;
        activity.searchOrigins.add(new SearchOrigin(tab.className, tab.type, line, column));
    }

    /** Returns to the class and line from before the last search. */
    boolean restoreSearchOrigin() {
        if (activity.searchOrigins.isEmpty()) return false;
        SearchOrigin origin = activity.searchOrigins.remove(activity.searchOrigins.size() - 1);
        if (origin == null) return true;
        int index = findTabIndex(origin.className, origin.type);
        if (index < 0) {
            boolean previousPreserve = activity.preserveSearchOrigins;
            boolean previousSuppress = activity.suppressTabHistoryPush;
            activity.preserveSearchOrigins = true;
            activity.suppressTabHistoryPush = true;
            try {
                openClass(origin.className);
            } finally {
                activity.preserveSearchOrigins = previousPreserve;
                activity.suppressTabHistoryPush = previousSuppress;
            }
            index = findTabIndex(origin.className, origin.type);
            if (index < 0) index = findTabIndex(origin.className, 0);
        } else {
            showEditorInternal(index, false);
        }
        if (index < 0) return true;
        DexEditorActivity.EditorTab tab = activity.tabs.get(index);
        if (origin.type == 0) {
            tab.pendingLine = origin.line;
            tab.pendingColumn = origin.column;
            tab.pendingQuery = null;
            UnifiedEditorFragment fragment = getFragmentAtIndex(index);
            if (fragment != null) retryPendingNavigation(fragment, 0);
        } else {
            UnifiedEditorFragment fragment = getFragmentAtIndex(index);
            if (fragment != null) fragment.navigateToLine(origin.line, origin.column);
        }
        return true;
    }

    int findTabIndex(String className, int type) {
        if (className == null) return -1;
        for (int i = 0; i < activity.tabs.size(); i++) {
            DexEditorActivity.EditorTab tab = activity.tabs.get(i);
            if (className.equals(tab.className) && tab.type == type) return i;
        }
        return -1;
    }

    private void retryPendingNavigation(UnifiedEditorFragment fragment, final int attempt) {
        if (fragment.consumePendingNavigation()) return;
        if (attempt >= 30) return; // ~3s; postInitialize/fragment recreation still consumes it
        AppExecutors.mainHandler().postDelayed(() -> retryPendingNavigation(fragment, attempt + 1), 100);
    }

    @SuppressLint("NotifyDataSetChanged")
    public void addMethodJavaTab(String className, String title, String methodName, String code) {
        addTab(className, title, null, code, 1, methodName);
    }

    @SuppressLint("NotifyDataSetChanged")
    public void addTab(String className, String title, String code, int type) {
        addTab(className, title, null, code, type, null);
    }

    @SuppressLint("NotifyDataSetChanged")
    public void addTab(String className, String title, String subtitle, String code, int type) {
        addTab(className, title, subtitle, code, type, null);
    }

    @SuppressLint("NotifyDataSetChanged")
    private void addTab(String className, String title, String subtitle, String code, int type, String javaMethodName) {
        // Check if tab already exists for this class and title (avoid duplicates)
        for (int i = 0; i < activity.tabs.size(); i++) {
            DexEditorActivity.EditorTab existingTab = activity.tabs.get(i);
            if (existingTab.className.equals(className) && existingTab.title.equals(title) &&
                    (subtitle == null || subtitle.equals(existingTab.subtitle)) && existingTab.type == type &&
                    Objects.equals(existingTab.javaMethodName, javaMethodName)) {
                showEditor(i);
                return;
            }
        }

        DexEditorActivity.EditorTab tab = new DexEditorActivity.EditorTab(className, title, subtitle, code, type);
        tab.javaMethodName = javaMethodName;
        if (type == 1 || type == 2) { // Java or Graph
            tab.isReadOnly = true;
        }
        activity.tabs.add(tab);
        activity.tabAdapter.notifyItemInserted(activity.tabs.size() - 1);
        activity.tabsAdapter.notifyDataSetChanged();
        showEditor(activity.tabs.size() - 1);
    }

    @SuppressLint("NotifyDataSetChanged")
    public void showEditor(int index) {
        showEditorInternal(index, true);
    }

    @SuppressLint("NotifyDataSetChanged")
    private void showEditorInternal(int index, boolean recordHistory) {
        if (index < 0 || index >= activity.tabs.size()) return;

        int oldIndex = activity.currentTabIndex;
        boolean wasHidden = activity.viewPager.getVisibility() != View.VISIBLE;

        if (wasHidden) {
            activity.tabNavigationHistory.clear();
            activity.viewPager.setCurrentItem(index, false);

            float width = (float) activity.getResources().getDisplayMetrics().widthPixels;

            activity.viewPager.animate().cancel();
            activity.classListContainer.animate().cancel();

            activity.viewPager.setTranslationX(width);
            activity.viewPager.setVisibility(View.VISIBLE);
            activity.classListContainer.setVisibility(View.VISIBLE);

            activity.viewPager.animate()
                    .translationX(0)
                    .setDuration(280)
                    .setInterpolator(new DecelerateInterpolator(1.1f))
                    .setListener(new AnimatorListenerAdapter() {
                        @Override
                        public void onAnimationEnd(Animator animation) {
                            activity.classListContainer.setVisibility(View.GONE);
                            activity.classListContainer.setTranslationX(0);
                        }
                    })
                    .start();

            activity.classListContainer.animate()
                    .translationX(-width * 0.2f)
                    .setDuration(280)
                    .setInterpolator(new DecelerateInterpolator(1.1f))
                    .start();

            activity.currentTabIndex = index;
            // Targeted updates instead of notifyDataSetChanged
            activity.updateDrawerHomeState();
            activity.tabsAdapter.notifyItemChanged(index);
            activity.updateToolbar();
        } else if (oldIndex != index) {
            if (recordHistory && !activity.suppressTabHistoryPush) activity.tabNavigationHistory.push(oldIndex);
            activity.viewPager.setCurrentItem(index, true);
        }

        activity.fabDelete.hide();
    }

    @SuppressLint("NotifyDataSetChanged")
    void hideEditor() {
        if (activity.viewPager.getVisibility() != View.VISIBLE || activity.viewPager.getTranslationX() != 0) return;

        int oldIndex = activity.currentTabIndex;
        float width = (float) activity.getResources().getDisplayMetrics().widthPixels;

        activity.viewPager.animate().cancel();
        activity.classListContainer.animate().cancel();

        activity.classListContainer.setVisibility(View.VISIBLE);
        activity.classListContainer.setTranslationX(-width * 0.2f);

        activity.viewPager.animate()
                .translationX(width)
                .setDuration(280)
                .setInterpolator(new DecelerateInterpolator(1.1f))
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        activity.viewPager.setVisibility(View.GONE);
                        activity.viewPager.setTranslationX(0);
                        activity.updateToolbar();

                        // Notify adapter AFTER visibility changes to GONE
                        activity.updateDrawerHomeState();
                        if (oldIndex >= 0 && oldIndex < activity.tabs.size()) {
                            activity.tabsAdapter.notifyItemChanged(oldIndex);
                        }
                    }
                })
                .start();

        activity.classListContainer.animate()
                .translationX(0)
                .setDuration(280)
                .setInterpolator(new DecelerateInterpolator(1.1f))
                .start();
    }

    public DexEditorActivity.EditorTab getTabForClassName(String className) {
        return getTabForClassName(className, 0);
    }

    public DexEditorActivity.EditorTab getTabForClassName(String className, int tabType) {
        for (DexEditorActivity.EditorTab tab : activity.tabs) {
            if (tab.type == tabType && tab.className.equals(className)) return tab;
        }
        return null;
    }

    public void onContentModified(String className) {
        activity.needsModifiedTreeRebuild = true;
        for (int i = 0; i < activity.tabs.size(); i++) {
            DexEditorActivity.EditorTab tab = activity.tabs.get(i);
            if (tab.type == 0 && tab.className.equals(className)) {
                UnifiedEditorFragment fragment = getFragmentAtIndex(i);
                if (fragment != null && fragment.getEditor() != null) {
                    String currentText = fragment.getEditor().getText().toString();
                    tab.content = currentText; // Update current content to preserve it on recreation
                    
                    boolean actuallyModified = !currentText.equals(tab.originalContent);

                    if (tab.isModified != actuallyModified) {
                        tab.isModified = actuallyModified;
                        activity.tabsAdapter.notifyItemChanged(i);
                        activity.invalidateOptionsMenu();
                    }
                }
                break;
            }
        }
    }

    /** One class and cursor position to restore after a search. */
    static final class SearchOrigin {
        final String className;
        final int type;
        final int line;
        final int column;

        SearchOrigin(String className, int type, int line, int column) {
            this.className = className;
            this.type = type;
            this.line = line;
            this.column = column;
        }
    }
}

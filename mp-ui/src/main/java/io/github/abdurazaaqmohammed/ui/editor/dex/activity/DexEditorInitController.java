package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.LightingColorFilter;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.ui.apk.ApkEditorSwitcher;
import io.github.abdurazaaqmohammed.feature.apk.ApkEditorSwitchTargets;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBarDrawerToggle;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.adapter.FragmentStateAdapter;
import androidx.viewpager2.widget.ViewPager2;

import com.android.tools.smali.smali2.Smali;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;


import java.util.List;

import io.github.abdurazaaqmohammed.ui.editor.dex.fragment.SearchFragment;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliInstructionHelper;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.EditorPositionManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;

class DexEditorInitController {
    private final DexEditorActivity activity;
    DexEditorInitController(DexEditorActivity activity) { this.activity = activity; }

    void initialize(Bundle ignoredSavedInstanceState) {
        activity.drawerLayout = activity.findViewById(R.id.drawer_layout);
        activity.classListContainer = activity.findViewById(R.id.class_list_container);
        activity.viewPager = activity.findViewById(R.id.view_pager);
        activity.tabsRecyclerView = activity.findViewById(R.id.tabs_recycler_view);
        activity.toolbar = activity.findViewById(R.id._toolbar);
        activity.setSupportActionBar(activity.toolbar);

        activity.drawerToolbar = activity.findViewById(R.id.drawer_toolbar);
        activity.drawerToolbar.setOverflowIcon(ContextCompat.getDrawable(activity, R.drawable.baseline_more_vert_24));
        if (activity.drawerToolbar.getOverflowIcon() != null) {
            DrawableCompat.setTint(activity.drawerToolbar.getOverflowIcon(), activity.onSurfaceColor());
        }
        new DexFabDrawerOps(activity).setupDrawerToolbar();

        if (activity.tabsRecyclerView != null && activity.tabsRecyclerView.getParent() instanceof ViewGroup drawerParent) {
            int rvIndex = drawerParent.indexOfChild(activity.tabsRecyclerView);
            ApkEditorSwitcher.DrawerSwitchRow homeRow = ApkEditorSwitcher.buildDrawerSwitchRow(
                    activity, R.string.dex_editor_plus, activity.onSurfaceColor(), activity.surfaceColor());
            ApkEditorSwitcher.DrawerSwitchRow arscRow = ApkEditorSwitcher.buildDrawerSwitchRow(
                    activity, R.string.arsc_editor_plus, activity.onSurfaceColor(), activity.surfaceColor());
            arscRow.root.setVisibility(View.GONE);
            View divider = new View(activity);
            divider.setBackgroundColor(activity.themeColor(com.google.android.material.R.attr.colorOutlineVariant, 0x44888888));
            divider.setAlpha(0.4f);
            int dividerH = Math.max(1, (int) TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, 1, activity.getResources().getDisplayMetrics()));
            drawerParent.addView(homeRow.root, rvIndex, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            drawerParent.addView(arscRow.root, rvIndex + 1, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            drawerParent.addView(divider, rvIndex + 2, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dividerH));
            activity.tabsRecyclerView.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            activity.drawerDexHome = homeRow.root;
            activity.drawerDexHomeIcon = homeRow.icon;
            activity.drawerDexHomeTitle = homeRow.title;
            activity.drawerArscSwitch = arscRow.root;
            activity.drawerArscSwitchIcon = arscRow.icon;
            activity.drawerArscSwitchTitle = arscRow.title;
        }
        if (activity.drawerDexHome != null) {
            activity.drawerDexHome.setOnClickListener(v -> {
                activity.hideEditor();
                if (activity.drawerLayout != null) activity.drawerLayout.closeDrawer(GravityCompat.START);
            });
        }
        if (activity.drawerArscSwitch != null) {
            activity.drawerArscSwitch.setOnClickListener(v -> {
                if (activity.arscSwitchTarget == null) return;
                if (activity.session == null || activity.classTree == null) {
                    MpFeedback.show(activity, activity.getString(R.string.loading), null);
                    return;
                }
                if (activity.drawerLayout != null) activity.drawerLayout.closeDrawer(GravityCompat.START);
                ApkEditorSwitcher.switchDexToArsc(activity, activity.arscSwitchTarget);
            });
        }
        activity.updateDrawerHomeState();
        final Intent launchIntentForSwitch = activity.getIntent();
        AppExecutors.io().execute(() -> {
            ApkEditorSwitchTargets.Target resolvedArsc = ApkEditorSwitcher.resolveArscFromDex(launchIntentForSwitch);
            if (resolvedArsc != null) {
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    activity.arscSwitchTarget = resolvedArsc;
                    if (activity.drawerToolbar != null) {
                        activity.drawerToolbar.setSubtitle(resolvedArsc.displayName);
                    }
                    if (activity.drawerArscSwitch != null) {
                        activity.drawerArscSwitch.setVisibility(View.VISIBLE);
                        activity.updateDrawerHomeState();
                    }
                });
            }
        });

        activity.drawerToggle = new ActionBarDrawerToggle(activity, activity.drawerLayout, activity.toolbar, R.string.navigation_drawer_open, R.string.navigation_drawer_close);
        activity.drawerLayout.addDrawerListener(activity.drawerToggle);
        activity.drawerLayout.addDrawerListener(new DrawerLayout.SimpleDrawerListener() {
            @Override
            public void onDrawerOpened(View drawerView) {
                activity.updateDrawerHomeState();
                new DexFabDrawerOps(activity).updateDrawerMenuState();

                if (activity.viewPager.getVisibility() == View.VISIBLE && activity.currentTabIndex >= 0 && activity.currentTabIndex < activity.tabs.size()) {
                    activity.tabsRecyclerView.scrollToPosition(activity.currentTabIndex);
                }
            }
        });
        activity.drawerToggle.syncState();

        activity.tabAdapter = new TabAdapter(activity);
        activity.viewPager.setAdapter(activity.tabAdapter);
        activity.viewPager.setOffscreenPageLimit(10);
        activity.viewPager.setUserInputEnabled(false);
        activity.viewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                int previousIndex = activity.currentTabIndex;
                activity.currentTabIndex = position;

                // Targeted updates to reduce lag
                if (previousIndex >= 0 && previousIndex < activity.tabs.size()) {
                    activity.tabsAdapter.notifyItemChanged(previousIndex);
                }
                if (position >= 0 && position < activity.tabs.size()) {
                    activity.tabsAdapter.notifyItemChanged(position);
                }
                activity.updateDrawerHomeState();

                activity.updateToolbar();
                if (activity.drawerLayout.isDrawerOpen(GravityCompat.START) && position >= 0 && position < activity.tabs.size()) {
                    activity.tabsRecyclerView.scrollToPosition(position);
                }
            }
        });

        activity.tabsRecyclerView.setTrackVisible(false);
        activity.tabsRecyclerView.setLayoutManager(new LinearLayoutManager(activity));
        activity.tabsAdapter = new DexTabsAdapter(activity);
        activity.tabsRecyclerView.setAdapter(activity.tabsAdapter);
        setupTabsTouchHelper();

        activity.fabDelete = activity.findViewById(R.id.fab_delete);
        activity.fabDelete.setOnClickListener(new DexBatchExportController(activity).deleteButtonClickListener());

        initializeExplorerTabs();
        new DexFabDrawerOps(activity).initializeFab();
        activity.dexPref = UiPortsPrefs.uiStore().open("activity.dexPref");
    }
    void initializeExplorerTabs() {
        TabLayout explorerTabLayout = activity.findViewById(R.id.explorer_tab_layout);
        activity.explorerViewPager = activity.findViewById(R.id.explorer_view_pager);

        ExplorerTabAdapter explorerTabAdapter = new ExplorerTabAdapter(activity);
        activity.explorerViewPager.setAdapter(explorerTabAdapter);
        activity.explorerViewPager.setOffscreenPageLimit(1);

        // Optimize drag sensitivity for smoother tab switching
        new DexFabDrawerOps(activity).reduceDragSensitivity(activity.explorerViewPager);

        new TabLayoutMediator(explorerTabLayout, activity.explorerViewPager, (tab, position) -> {
            String[] titles = {activity.getString(R.string.explorer), activity.getString(R.string.history_tab), activity.getString(R.string.search_tab), activity.getString(R.string.strings_tab)};
            tab.setText(titles[position]);
        }).attach();

        explorerTabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                // Default behavior handled by ViewPager2
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
                int position = tab.getPosition();
                Fragment fragment = activity.getSupportFragmentManager().findFragmentByTag("f" + (2000 + position));
                if (fragment != null && fragment.getView() != null) {
                    RecyclerView rv = null;
                    if (fragment instanceof ExplorerPageFragment) {
                        rv = ((ExplorerPageFragment) fragment).rv;
                    } else if (fragment instanceof SearchFragment) {
                        rv = fragment.getView().findViewById(R.id.search_results_rv);
                    }

                    if (rv != null) {
                        rv.scrollToPosition(0);
                    }
                }
            }
        });

        activity.explorerViewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                if (position == 3 && activity.stringList.isEmpty()) loadStrings();
                activity.refreshExplorerPage(position);
                if (position != 3 && activity.getSupportActionBar() != null && activity.translationCounterShown) {
                    // Leaving the translation tab: restore the project subtitle.
                    activity.translationCounterShown = false;
                    activity.setToolbarSubtitle(activity.projectSubtitle);
                }
            }
        });
        int openTab = activity.getIntent().getIntExtra("openTab", -1);
        activity.openTabRequested = openTab;
        io.github.abdurazaaqmohammed.domain.editor.core.EditorTab tab = io.github.abdurazaaqmohammed.domain.editor.core.EditorTab.fromCode(openTab);
        if (tab != io.github.abdurazaaqmohammed.domain.editor.core.EditorTab.UNSET && activity.explorerViewPager != null) activity.explorerViewPager.setCurrentItem(tab.wireCode(), false);
    }
    void initializeLogic() {
        // Pre-initialize Smali instructions in background; built-in syntax uses fast specs.
        AppExecutors.io().execute(() -> SmaliInstructionHelper.init(activity.getApplicationContext()));

        activity.tabs.clear();
        activity.tabNavigationHistory.clear();
        activity.searchOrigins.clear();
        activity.currentTabIndex = -1;
        activity.isChanged = false;
        activity.isSaved = false;

        EditorPositionManager.getInstance(activity).clear();

        if (activity.retainedView.initialized) {
            activity.tabs.addAll(activity.retainedView.tabs);
            activity.historyNodes.addAll(activity.retainedView.history);
            activity.searchOrigins.addAll(activity.retainedView.searchOrigins);
            activity.isChanged = activity.retainedView.changed;
            activity.isSaved = activity.retainedView.saved;
            activity.explorerViewPager.setCurrentItem(activity.retainedView.explorerTab, false);
        }
        activity.tabAdapter.notifyDataSetChanged();
        activity.tabsAdapter.notifyDataSetChanged();

        List<String> dexPaths = activity.getIntent().getStringArrayListExtra("SelectedDexFiles");
        activity.isJavaMode = activity.getIntent().getBooleanExtra("java_mode", false);
        if (activity.isJavaMode) {
            activity.setTitle(activity.getString(R.string.dex_editor_plus) + " [" + activity.getString(R.string.java_mode) + "]");
        } else {
            activity.setTitle(R.string.dex_editor_plus);
        }
        new DexFabDrawerOps(activity).showProcessingProgress(true);
        // Destructive action color from the applied theme, not a literal.
        activity.fabDelete.setBackgroundTintList(ColorStateList.valueOf(
                activity.themeColor(com.google.android.material.R.attr.colorError, 0xFFF44336)));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            activity.fabDelete.setImageTintList(ColorStateList.valueOf(0xFFFFFFFF));
        } else activity.fabDelete.setColorFilter(new LightingColorFilter(Color.BLACK, 0xFFFFFFFF));
        activity.fabDelete.hide();

        if (dexPaths != null && !dexPaths.isEmpty()) {
            activity.coreTaskFuture = AppExecutors.io().submit(new DexLoadDexTask(activity));
        } else {
            activity.showErrorDialog("No DEX files provided");
            activity.finish();
        }
    }
    public void loadStrings() {
        if (activity.classTree == null) return;
        if (activity.stringsLoading) return;
        activity.stringsLoading = true;
        final Object loadToken = new Object();
        activity.stringsLoadToken = loadToken;
        new DexFabDrawerOps(activity).showProcessingProgress(true);
        activity.coreTaskFuture = AppExecutors.io().submit(() -> {
            try {
                if (activity.coreLoadCancelled || Thread.currentThread().isInterrupted()) {
                    finishCancelledStringsLoad(loadToken);
                    return;
                }
                final List<String> strings = activity.classTree.getAllStrings();
                if (activity.coreLoadCancelled || Thread.currentThread().isInterrupted()) {
                    finishCancelledStringsLoad(loadToken);
                    return;
                }
                // ClassTree.getAllStrings() already returns a sorted list.
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    activity.stringsLoading = false;
                    activity.stringList.clear();
                    activity.stringList.addAll(strings);
                    activity.stringsVersion++;
                    activity.refreshExplorerPage(3);
                    // Refresh the activity.toolbar counter from the source of truth —
                    // an adapter built before the data landed would report 0/0.
                    activity.updateTranslationCounter(0, activity.stringList.size());
                    new DexFabDrawerOps(activity).showProcessingProgress(false);
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    activity.stringsLoading = false;
                    new DexFabDrawerOps(activity).showProcessingProgress(false);
                    if (!activity.coreLoadCancelled && !TransferCancelledException.isCancellation(e)) {
                        activity.showErrorDialog("Failed to load strings: " + e.getMessage());
                    }
                });
            }
        });
    }
    void finishCancelledStringsLoad(Object token) {
        // Clear the pooled thread's interrupt flag so the next task on it
        // does not see a stale interrupt.
        Thread.interrupted();
        AppExecutors.runOnUiIfAlive(activity, () -> {
            if (activity.stringsLoadToken == token) {
                activity.stringsLoadToken = null;
                activity.stringsLoading = false;
                new DexFabDrawerOps(activity).showProcessingProgress(false);
            }
        });
    }
    void setupTabsTouchHelper() {
        ItemTouchHelper.Callback callback = new ItemTouchHelper.SimpleCallback(
                ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0) {
            @Override
            public boolean onMove(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder, @NonNull RecyclerView.ViewHolder target) {
                int fromPos = viewHolder.getBindingAdapterPosition();
                int toPos = target.getBindingAdapterPosition();
                if (fromPos < 0 || toPos < 0 || fromPos >= activity.tabs.size() || toPos >= activity.tabs.size()) return false;

                int fromTab = fromPos;
                int toTab = toPos;

                DexEditorActivity.EditorTab movedTab = activity.tabs.remove(fromTab);
                activity.tabs.add(toTab, movedTab);

                if (activity.currentTabIndex == fromTab) activity.currentTabIndex = toTab;
                else if (fromTab < activity.currentTabIndex && toTab >= activity.currentTabIndex) activity.currentTabIndex--;
                else if (fromTab > activity.currentTabIndex && toTab <= activity.currentTabIndex) activity.currentTabIndex++;

                activity.tabAdapter.notifyItemMoved(fromTab, toTab);
                activity.tabsAdapter.notifyItemMoved(fromPos, toPos);
                return true;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
            }

            @Override
            public int getSwipeDirs(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
                return 0;
            }

            @Override
            public int interpolateOutOfBoundsScroll(@NonNull RecyclerView recyclerView, int viewSize, int viewSizeOutOfBounds, int totalSize, long msSinceStartScroll) {
                return io.github.abdurazaaqmohammed.ui.common.util.ProgressiveEdgeScroller.interpolateOutOfBoundsScroll(viewSize, viewSizeOutOfBounds, totalSize, msSinceStartScroll);
            }
        };
        new ItemTouchHelper(callback).attachToRecyclerView(activity.tabsRecyclerView);
    }
    private static class ExplorerTabAdapter extends FragmentStateAdapter {
        public ExplorerTabAdapter(@NonNull BaseActivity activity) {
            super(activity);
        }

        @NonNull
        @Override
        public Fragment createFragment(int position) {
            if (position == 2) return new SearchFragment();
            return ExplorerPageFragment.newInstance(position);
        }

        @Override
        public int getItemCount() {
            return 4;
        }

        @Override
        public long getItemId(int position) {
            return 2000 + position;
        }

        @Override
        public boolean containsItem(long itemId) {
            return itemId >= 2000 && itemId <= 2003;
        }
    }
}

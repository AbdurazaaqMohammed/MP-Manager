package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.annotation.SuppressLint;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.LightingColorFilter;
import android.os.Build;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.editor.dex.adapter.TreeAdapter;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import java.io.File;
import java.lang.reflect.Field;
import java.util.concurrent.Future;

class DexFabDrawerOps {
    private final DexEditorActivity activity;
    DexFabDrawerOps(DexEditorActivity activity) { this.activity = activity; }

    boolean isSelectionModeActive() {
        Fragment currentFragment = activity.getSupportFragmentManager().findFragmentByTag("f" + (2000 + activity.explorerViewPager.getCurrentItem()));
        if (currentFragment instanceof ExplorerPageFragment) {
            RecyclerView rv = ((ExplorerPageFragment) currentFragment).rv;
            if (rv != null && rv.getAdapter() instanceof TreeAdapter) {
                return ((TreeAdapter) rv.getAdapter()).isSelectionMode();
            }
        }
        return false;
    }
    void cancelSelectionMode() {
        Fragment currentFragment = activity.getSupportFragmentManager().findFragmentByTag("f" + (2000 + activity.explorerViewPager.getCurrentItem()));
        if (currentFragment instanceof ExplorerPageFragment) {
            RecyclerView rv = ((ExplorerPageFragment) currentFragment).rv;
            if (rv != null && rv.getAdapter() instanceof TreeAdapter adapter) {
                adapter.setSelectionMode(false);
                showMultipleFabs(false);
                activity.fabDelete.hide();
            }
        }
    }
    private void deleteRecursive(File fileOrDirectory) {
        if (fileOrDirectory.isDirectory()) {
            File[] children = fileOrDirectory.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursive(child);
                }
            }
        }
        fileOrDirectory.delete();
    }
    void showProcessingProgress(boolean show) {
        if (show) {
            activity.coreLoadCancelled = false;
            if (activity.coreProgressDialog != null) {
                activity.coreProgressDialog.onFinished();
                activity.coreProgressDialog.dismiss();
            }
            activity.coreProgressDialog = new ProgressManager(activity, true)
                    .setText(activity.getString(R.string.loading))
                    .setCancellable(true)
                    .onCancel(() -> {
                        activity.coreLoadCancelled = true;
                        Future<?> f = activity.coreTaskFuture;
                        if (f != null) f.cancel(true);
                        if (!activity.stringsLoading) {
                            activity.finish();
                        } else {
                            activity.stringsLoading = false;
                        }
                    })
                    .setHideable(false)
                    .show();
        } else if (activity.coreProgressDialog != null) {
            ProgressManager pm = activity.coreProgressDialog;
            activity.coreProgressDialog = null;
            pm.onFinished();
            pm.dismiss();
        }
    }
    void showMultipleFabs(boolean show) {
        if (show) {
            activity.fabBackground.setVisibility(View.VISIBLE);
            activity.fabBackground.setTranslationY(getDip(50));
            activity.fabBackground.setAlpha(0.0f);
            activity.fabBackground.animate().setDuration(200L).alpha(1.0f).translationY(0.0f);
        } else {
            activity.fabBackground.setVisibility(View.GONE);
        }
    }
    void initializeFab() {
        @SuppressLint("InflateParams") View root = activity.getLayoutInflater().inflate(R.layout.multiple_fabs, null);
        LinearLayout fabLayout = root.findViewById(R.id.linear_bg);
        activity.fabBackground = fabLayout;
        FloatingActionButton fabInvertSelect = fabLayout.findViewById(R.id.fab_select_rest);
        FloatingActionButton fabClear = fabLayout.findViewById(R.id.fab_clear);
        FloatingActionButton fabExport = fabLayout.findViewById(R.id.fab_export);

        // Remove fabLayout from its parent (the root of multiple_fabs.xml) before adding to activity.fabDelete's parent
        ((ViewGroup) fabLayout.getParent()).removeView(fabLayout);
        ((ViewGroup) activity.fabDelete.getParent()).addView(fabLayout);
        fabClear.setBackgroundTintList(ColorStateList.valueOf(
                activity.themeColor(com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFFBEBEC3)));
        fabInvertSelect.setBackgroundTintList(ColorStateList.valueOf(
                activity.themeColor(com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFFBEBEC3)));
        if (fabExport != null) fabExport.setBackgroundTintList(ColorStateList.valueOf(
                activity.themeColor(com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFFBEBEC3)));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            fabClear.setImageTintList(ColorStateList.valueOf(0xFFFFFFFF));
            fabInvertSelect.setImageTintList(ColorStateList.valueOf(0XFFFFFFFF));
            if (fabExport != null) fabExport.setImageTintList(ColorStateList.valueOf(0xFFFFFFFF));
        } else {
            LightingColorFilter cf = new LightingColorFilter(Color.BLACK, 0xFFFFFFFF);
            fabClear.setColorFilter(cf);
            fabInvertSelect.setColorFilter(cf);
            if (fabExport != null) fabExport.setColorFilter(cf);
        }
        if (fabExport != null) {
            fabExport.setOnClickListener(v -> activity.showBatchExportDialog());
        }
        fabInvertSelect.setOnClickListener(v -> {
            Fragment currentFragment = activity.getSupportFragmentManager().findFragmentByTag("f" + (2000 + activity.explorerViewPager.getCurrentItem()));
            if (currentFragment instanceof ExplorerPageFragment) {
                RecyclerView rv = ((ExplorerPageFragment) currentFragment).rv;
                if (rv != null && rv.getAdapter() instanceof TreeAdapter) {
                    ((TreeAdapter) rv.getAdapter()).invertSelection();
                }
            }
        });
        fabClear.setOnClickListener(v -> {
            Fragment currentFragment = activity.getSupportFragmentManager().findFragmentByTag("f" + (2000 + activity.explorerViewPager.getCurrentItem()));
            if (currentFragment instanceof ExplorerPageFragment) {
                RecyclerView rv = ((ExplorerPageFragment) currentFragment).rv;
                if (rv != null && rv.getAdapter() instanceof TreeAdapter) {
                    ((TreeAdapter) rv.getAdapter()).clearAllSelection();
                    showMultipleFabs(false);
                    activity.fabDelete.hide();
                    ((TreeAdapter) rv.getAdapter()).setSelectionMode(false);
                }
            }
        });
        showMultipleFabs(false);
    }
    public float getDip(int dip) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dip, activity.getResources().getDisplayMetrics());
    }
    void removeTab(int index) {
        DexEditorActivity.EditorTab removedTab = activity.tabs.get(index);
        if (removedTab.type == 0) {
            activity.session.closeEditorSession(removedTab.className);
        }
        activity.tabs.remove(index);
        activity.tabAdapter.notifyItemRemoved(index);
        activity.tabsAdapter.notifyDataSetChanged();
        if (activity.tabs.isEmpty()) {
            activity.hideEditor();
        } else {
            int nextIndex = Math.max(0, index - 1);
            activity.viewPager.setCurrentItem(nextIndex, true);
        }
    }
    void removeTab(DexEditorActivity.EditorTab tab) {
        int index = activity.tabs.indexOf(tab);
        if (index != -1) {
            removeTab(index);
        }
    }
    void reduceDragSensitivity(ViewPager2 viewPager) {
        try {
            Field recyclerViewField = ViewPager2.class.getDeclaredField("mRecyclerView");
            recyclerViewField.setAccessible(true);
            RecyclerView recyclerView = (RecyclerView) recyclerViewField.get(viewPager);

            Field touchSlopField = RecyclerView.class.getDeclaredField("mTouchSlop");
            touchSlopField.setAccessible(true);
            int touchSlop = (int) touchSlopField.get(recyclerView);
            touchSlopField.set(recyclerView, touchSlop * 2);
        } catch (Exception ignored) {
        }
    }
    void setupDrawerToolbar() {
        activity.drawerToolbar.getMenu().add(0, 0, 0, "Close other");
        activity.drawerToolbar.getMenu().add(0, 1, 0, "Close all");
        activity.drawerToolbar.getMenu().add(0, 2, 0, "Close unmodified");
        activity.drawerToolbar.getMenu().add(0, 3, 0, "Close above");
        activity.drawerToolbar.getMenu().add(0, 4, 0, "Close below");

        activity.drawerToolbar.setOnMenuItemClickListener(item -> {
            int index = activity.currentTabIndex;
            switch (item.getItemId()) {
                case 0: // Close other
                    if (index != -1) activity.tabsAdapter.closeOtherTabs(index);
                    break;
                case 1: // Close all
                    activity.tabsAdapter.closeAllTabs();
                    break;
                case 2: // Close unmodified
                    activity.tabsAdapter.closeUnmodifiedTabs();
                    break;
                case 3: // Close above
                    if (index != -1) activity.tabsAdapter.closeTabsAbove(index);
                    break;
                case 4: // Close below
                    if (index != -1) activity.tabsAdapter.closeTabsBelow(index);
                    break;
            }
            return true;
        });
    }
    void updateDrawerMenuState() {
        new DexDrawerStateController(activity).updateDrawerMenuState();
    }
}

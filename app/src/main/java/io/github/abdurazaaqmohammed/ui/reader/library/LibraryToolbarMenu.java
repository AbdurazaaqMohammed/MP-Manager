package io.github.abdurazaaqmohammed.ui.reader.library;

import android.app.Activity;
import android.view.Menu;
import android.view.MenuItem;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryGroupBy;
import io.github.abdurazaaqmohammed.domain.reader.library.LibrarySort;
import io.github.abdurazaaqmohammed.ui.common.components.ListPageScaffold;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;

/** Toolbar overflow menu for rescan, folder choice, sort and grouping plus toolbar chrome. */
final class LibraryToolbarMenu {

    private static final int MENU_RESCAN = 1;
    private static final int MENU_CHOOSE_FOLDER = 2;
    private static final int GROUP_SORT = 10;
    private static final int GROUP_GROUP = 20;
    private static final int MENU_SORT_BASE = 100;
    private static final int MENU_GROUP_BASE = 200;

    interface Listener {
        void onRescan();

        void onChooseFolder();

        void onSortSelected(LibrarySort sort);

        void onGroupSelected(LibraryGroupBy groupBy);
    }

    LibraryToolbarMenu(Activity activity, ListPageScaffold scaffold,
                       LibrarySort sort, LibraryGroupBy groupBy, Listener listener) {
        Menu menu = scaffold.toolbar().getMenu();
        menu.add(Menu.NONE, MENU_RESCAN, Menu.NONE, R.string.library_rescan)
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER);
        menu.add(Menu.NONE, MENU_CHOOSE_FOLDER, Menu.NONE, R.string.http_server_choose_root)
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER);
        int[] sortLabels = {R.string.library_sort_title, R.string.library_sort_author,
                R.string.library_sort_recent, R.string.library_sort_format, R.string.library_sort_size};
        LibrarySort[] sorts = LibrarySort.values();
        for (int i = 0; i < sorts.length; i++) {
            MenuItem item = menu.add(GROUP_SORT, MENU_SORT_BASE + i, Menu.NONE, sortLabels[i]);
            item.setCheckable(true);
            item.setChecked(sorts[i] == sort);
            item.setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER);
        }
        int[] groupLabels = {R.string.library_group_none, R.string.library_group_author,
                R.string.library_group_series, R.string.library_group_format};
        LibraryGroupBy[] groups = LibraryGroupBy.values();
        for (int i = 0; i < groups.length; i++) {
            MenuItem item = menu.add(GROUP_GROUP, MENU_GROUP_BASE + i, Menu.NONE, groupLabels[i]);
            item.setCheckable(true);
            item.setChecked(groups[i] == groupBy);
            item.setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER);
        }
        scaffold.toolbar().setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == MENU_RESCAN) {
                listener.onRescan();
                return true;
            }
            if (id == MENU_CHOOSE_FOLDER) {
                listener.onChooseFolder();
                return true;
            }
            if (id >= MENU_SORT_BASE && id < MENU_SORT_BASE + sorts.length) {
                LibrarySort selected = sorts[id - MENU_SORT_BASE];
                checkOnly(menu, GROUP_SORT, id);
                listener.onSortSelected(selected);
                return true;
            }
            if (id >= MENU_GROUP_BASE && id < MENU_GROUP_BASE + groups.length) {
                LibraryGroupBy selected = groups[id - MENU_GROUP_BASE];
                checkOnly(menu, GROUP_GROUP, id);
                listener.onGroupSelected(selected);
                return true;
            }
            return false;
        });
        applyThemeChrome(activity, scaffold);
    }

    private static void applyThemeChrome(Activity activity, ListPageScaffold scaffold) {
        Integer packSurface = ThemeRegistry.packColorOrNull(activity, "colorSurface");
        if (packSurface != null) scaffold.toolbar().setBackgroundColor(packSurface);
        Integer packOnSurface = ThemeRegistry.packColorOrNull(activity, "colorOnSurface");
        if (packOnSurface != null) {
            scaffold.toolbar().setTitleTextColor(packOnSurface);
            tintDrawable(scaffold.toolbar().getNavigationIcon(), packOnSurface);
            tintDrawable(scaffold.toolbar().getOverflowIcon(), packOnSurface);
        }
        Integer packOnSurfaceVariant = ThemeRegistry.packColorOrNull(activity, "colorOnSurfaceVariant");
        if (packOnSurfaceVariant != null) scaffold.emptyView().setTextColor(packOnSurfaceVariant);
        ThemeRegistry.tintMenuIcons(activity, scaffold.toolbar().getMenu());
    }

    private static void tintDrawable(@androidx.annotation.Nullable android.graphics.drawable.Drawable drawable,
                                     int color) {
        if (drawable == null) return;
        drawable.mutate().setTint(color);
    }

    private static void checkOnly(Menu menu, int groupId, int checkedId) {
        for (int i = 0; i < menu.size(); i++) {
            MenuItem item = menu.getItem(i);
            if (item.getGroupId() == groupId) item.setChecked(item.getItemId() == checkedId);
        }
    }
}

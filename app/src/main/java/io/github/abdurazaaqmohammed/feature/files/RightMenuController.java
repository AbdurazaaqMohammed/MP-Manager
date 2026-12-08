package io.github.abdurazaaqmohammed.feature.files;

import io.github.abdurazaaqmohammed.data.prefs.DirSizeCache;

import io.github.abdurazaaqmohammed.ui.common.util.Haptics;
import io.github.abdurazaaqmohammed.data.prefs.MinimizedEditors;
import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;


import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.InputMethodManager;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.view.GravityCompat;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter;
import io.github.codehasan.colorpicker.extensions.Extensions;

import io.github.abdurazaaqmohammed.ui.viewer.PlayerManager;
import io.github.abdurazaaqmohammed.ui.viewer.MediaItem;

import java.io.File;
import java.util.List;
import java.util.Set;

/**
 * Builds the right (more-options) drawer: filter, search, sort, pane and
 * settings shortcuts. Extracted from {@link MainActivity} so the drawer is a
 * self-contained concern like {@link SidebarController}.
 */
public class RightMenuController {

    private final MainActivity activity;
    private final FileSearchController fileSearch;
    private final SortFilterController sortFilter;

    public RightMenuController(MainActivity activity,
                               FileSearchController fileSearch,
                               SortFilterController sortFilter) {
        this.activity = activity;
        this.fileSearch = fileSearch;
        this.sortFilter = sortFilter;
    }

    /** (Re)builds every drawer row; called on open and once after startup. */
    public void build() {
        View refreshBtn = activity.findViewById(R.id.rightMenuRefreshButton);
        if (refreshBtn != null) {
            refreshBtn.setOnClickListener(v -> {
                if (activity.drawerLayout != null && activity.drawerLayout.isDrawerOpen(GravityCompat.END)) {
                    activity.drawerLayout.closeDrawer(GravityCompat.END);
                }
                activity.reloadPane(true, true);
                activity.reloadPane(false, true);
            });
            refreshBtn.setOnLongClickListener(v -> {
                File currentFolder = activity.lastPaneSelected == 1 ? activity.pane1Folder : activity.pane2Folder;
                if (currentFolder != null) {
                    DirSizeCache.invalidatePrefix(currentFolder);
                    Extensions.showMessage(activity, activity.getString(R.string.folder_sizes_cache_reset));
                    activity.reloadCurrentFolder();
                }
                return true;
            });
        }

        View editBtn = activity.findViewById(R.id.rightMenuEditButton);
        if (editBtn != null) {
            editBtn.setOnClickListener(v -> RightMenuCustomizer.show(activity, this::build));
        }

        LinearLayout container = activity.findViewById(R.id.rightMenuContainer);
        if (container == null) return;
        container.removeAllViews();

        PlayerManager pm = PlayerManager.getInstance(activity);
        PlayerManager.PlayState state = pm.getState();
        if (state == PlayerManager.PlayState.PLAYING || state == PlayerManager.PlayState.PAUSED) {
            MediaItem item = pm.getCurrentItem();
            String title = (item != null && item.title != null && !item.title.isEmpty()) ? item.title : activity.getString(R.string.media_player);
            addRightDrawerItem(container, R.drawable.music_24px, title, v -> activity.showMiniPlayer());
        }

        List<String> order = RightMenuOrder.load(activity);
        Set<String> hidden = RightMenuOrder.getHiddenIds(activity);
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);

        RecyclerView.Adapter curAdapter = activity.getCurrentPane().getAdapter();
        boolean inSearchMode = curAdapter instanceof MainFilesArrayAdapter && ((MainFilesArrayAdapter) curAdapter).isSearchResultsMode();

        for (String id : order) {
            if (hidden.contains(id)) continue;
            switch (id) {
                case RightMenuOrder.SEARCH_RESULTS:
                    if (fileSearch.hasSearchResults()) {
                        addRightDrawerItem(container, R.drawable.ic_eye_mt, activity.getString(R.string.search_results), v -> executeAction(id));
                    }
                    break;
                case RightMenuOrder.CLEAR_SEARCH:
                    if (inSearchMode) {
                        addRightDrawerItem(container, R.drawable.close_24px, activity.getString(R.string.clear_search_results), v -> executeAction(id));
                    }
                    break;
                case RightMenuOrder.MINIMIZED_PROCESSES:
                    if (!UiPrefs.isMinimizedProcessesInLeftMenu(activity)) {
                        List<MinimizedEditors.Item> minimized = MinimizedEditors.getItems();
                        if (!minimized.isEmpty()) {
                            if (!UiPrefs.isMinimizedProcessesIndividual(activity)) {
                                addRightDrawerItem(container, R.drawable.ic_arrow_up_mt,
                                        activity.getString(R.string.minimized_processes) + " (" + minimized.size() + ")",
                                        v -> executeAction(id));
                            } else {
                                for (MinimizedEditors.Item minItem : minimized) {
                                    addRightDrawerMinimizedItem(container, minItem);
                                }
                            }
                        }
                    }
                    break;
                case RightMenuOrder.SHOW_SYSTEM_HIDDEN:
                    addRightDrawerCheckbox(container, R.drawable.visibility_off_24px,
                            activity.getString(R.string.menu_show_system_hidden),
                            prefs.getBoolean("show_system_hidden", false),
                            (buttonView, isChecked) -> setHiddenPref(prefs, "show_system_hidden", isChecked));
                    break;
                case RightMenuOrder.SHOW_MANUAL_HIDDEN:
                    addRightDrawerCheckbox(container, R.drawable.visibility_off_24px,
                            activity.getString(R.string.menu_show_manual_hidden),
                            prefs.getBoolean("show_manually_hidden", false),
                            (buttonView, isChecked) -> setHiddenPref(prefs, "show_manually_hidden", isChecked));
                    break;
                default:
                    addRightDrawerItem(container, RightMenuOrder.iconFor(id),
                            RightMenuOrder.labelFor(activity, id), v -> executeAction(id));
                    break;
            }
        }
    }

    /** Executes any {@link RightMenuOrder} action directly (used by drawer rows and shortcuts). */
    public boolean executeAction(String id) {
        if (id == null) return false;
        if (io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts.RIGHT_EXPAND_PAYLOAD.equals(id)) {
            activity.openRightMenuDrawer();
            return true;
        }
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
        RecyclerView.Adapter curAdapter = activity.getCurrentPane().getAdapter();
        boolean inSearchMode = curAdapter instanceof MainFilesArrayAdapter
                && ((MainFilesArrayAdapter) curAdapter).isSearchResultsMode();
        switch (id) {
            case RightMenuOrder.FILTER: {
                LinearLayout topBar = activity.findViewById(R.id.topBar);
                LinearLayout pathLayout = (LinearLayout) topBar.getChildAt(1);
                TextInputLayout filterBox = sortFilter.filterBarBox();
                EditText filterBar = filterBox.getEditText();
                if (pathLayout.getVisibility() == View.VISIBLE) {
                    pathLayout.setVisibility(View.GONE);
                    filterBox.setVisibility(View.VISIBLE);
                    if (filterBar != null) {
                        filterBar.requestFocus();
                        filterBar.post(() -> {
                            try {
                                InputMethodManager imm = (InputMethodManager) activity.getSystemService(MainActivity.INPUT_METHOD_SERVICE);
                                if (imm != null) imm.showSoftInput(filterBar, InputMethodManager.SHOW_IMPLICIT);
                            } catch (Exception ignored) {}
                        });
                    }
                } else {
                    pathLayout.setVisibility(View.VISIBLE);
                    filterBox.setVisibility(View.GONE);
                    if (filterBar != null) filterBar.setText("");
                    try {
                        InputMethodManager imm = (InputMethodManager) activity.getSystemService(MainActivity.INPUT_METHOD_SERVICE);
                        if (imm != null) imm.hideSoftInputFromWindow(topBar.getWindowToken(), 0);
                    } catch (Exception ignored) {}
                }
                return true;
            }
            case RightMenuOrder.SEARCH:
                activity.showSearchDialog();
                return true;
            case RightMenuOrder.XML_SEARCH:
                fileSearch.showXmlSearchDialog();
                return true;
            case RightMenuOrder.SEARCH_RESULTS:
                if (fileSearch.hasSearchResults()) {
                    fileSearch.showLastSearchResultsDialog();
                } else {
                    Extensions.showMessage(activity, R.string.shortcut_action_unavailable);
                }
                return true;
            case RightMenuOrder.CLEAR_SEARCH:
                if (inSearchMode) {
                    activity.clearSearchResults(activity.lastPaneSelected == 1);
                } else {
                    Extensions.showMessage(activity, R.string.shortcut_action_unavailable);
                }
                return true;
            case RightMenuOrder.MINIMIZED_PROCESSES:
                if (!MinimizedEditors.isEmpty()) {
                    MinimizedEditors.showListDialog(activity);
                } else {
                    Extensions.showMessage(activity, R.string.shortcut_action_unavailable);
                }
                return true;
            case RightMenuOrder.TASKS:
                OperationTasksDialog.show(activity);
                return true;
            case RightMenuOrder.SELECT_ALL:
                if (curAdapter instanceof MainFilesArrayAdapter) {
                    ((MainFilesArrayAdapter) curAdapter).selectAll();
                }
                return true;
            case RightMenuOrder.SORT:
                activity.showSortDialog();
                return true;
            case RightMenuOrder.COMPARE_FOLDERS:
                activity.performFolderCompare();
                return true;
            case RightMenuOrder.SHOW_SYSTEM_HIDDEN:
                toggleHiddenPref(prefs, "show_system_hidden", R.string.menu_show_system_hidden);
                return true;
            case RightMenuOrder.SHOW_MANUAL_HIDDEN:
                toggleHiddenPref(prefs, "show_manually_hidden", R.string.menu_show_manual_hidden);
                return true;
            case RightMenuOrder.SHOW_FOLDER_SIZE: {
                String[] folderSizeLabels = {
                        activity.getString(R.string.folder_size_user_space),
                        activity.getString(R.string.folder_size_all),
                        activity.getString(R.string.folder_size_none)
                };
                int currentMode = UiPrefs.folderSizeMode(activity);
                if (currentMode < 0 || currentMode > 2) currentMode = UiPrefs.FOLDER_SIZE_USER;
                AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                        .setTitle(R.string.show_folder_size)
                        .setSingleChoiceItems(folderSizeLabels, currentMode, (d, which) -> {
                            prefs.edit().putInt(UiPrefs.FOLDER_SIZE_KEY, which).apply();
                            d.dismiss();
                            activity.reloadCurrentFolder();
                        })
                        .create();
                dialog.setCanceledOnTouchOutside(true);
                dialog.show();
                Window win = dialog.getWindow();
                if (win != null) {
                    DisplayMetrics dm = activity.getResources().getDisplayMetrics();
                    int width = (int) (280 * dm.density);
                    win.setLayout(Math.min((int) (dm.widthPixels * 0.75f), width), ViewGroup.LayoutParams.WRAP_CONTENT);
                }
                return true;
            }
            case RightMenuOrder.ADD_BOOKMARK: {
                boolean isPane1 = activity.lastPaneSelected == 1;
                File toBookmark = isPane1 ? activity.pane1Folder : activity.pane2Folder;
                if (toBookmark != null) {
                    activity.addBookmark(toBookmark);
                    Extensions.showMessage(activity, activity.rss.getString(R.string.added_to_bookmarks, toBookmark.getName()));
                }
                return true;
            }
            case RightMenuOrder.SET_AS_HOME: {
                boolean isPane1 = activity.lastPaneSelected == 1;
                File homeFolder = isPane1 ? activity.pane1Folder : activity.pane2Folder;
                if (homeFolder != null) {
                    PreferenceManager.getDefaultSharedPreferences(activity).edit()
                            .putString(isPane1 ? "home1" : "home2", homeFolder.getPath())
                            .apply();
                    Extensions.showMessage(activity, activity.rss.getString(R.string.set_as_home));
                }
                return true;
            }
            case RightMenuOrder.SWAP_PANES: {
                File temp = activity.pane1Folder;
                activity.pane1Folder = activity.pane2Folder;
                activity.pane2Folder = temp;
                activity.loadFolderInPane(activity.pane1Folder, true);
                activity.loadFolderInPane(activity.pane2Folder, false);
                return true;
            }
            case RightMenuOrder.PREFERENCES:
                activity.showSettingsDialog();
                return true;
            case RightMenuOrder.EXIT:
                activity.exitApp();
                return true;
            default:
                return false;
        }
    }

    private void setHiddenPref(SharedPreferences prefs, String key, boolean isChecked) {
        prefs.edit().putBoolean(key, isChecked).apply();
        activity.reloadCurrentFolder();
        if (activity.isSameLocationInPanes()) {
            activity.reloadPane(activity.lastPaneSelected != 1, true);
        }
    }

    private void toggleHiddenPref(SharedPreferences prefs, String key, int labelRes) {
        boolean next = !prefs.getBoolean(key, false);
        setHiddenPref(prefs, key, next);
        Extensions.showMessage(activity, activity.getString(
                next ? R.string.shortcut_toggle_on : R.string.shortcut_toggle_off,
                activity.getString(labelRes)));
        build();
    }

    private void addRightDrawerCheckbox(LinearLayout container, int iconRes, String title, boolean initialValue, CompoundButton.OnCheckedChangeListener onChecked) {
        LinearLayout itemLayout = new LinearLayout(activity);
        itemLayout.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (int) (48 * activity.getResources().getDisplayMetrics().density)));
        itemLayout.setOrientation(LinearLayout.HORIZONTAL);
        itemLayout.setGravity(Gravity.CENTER_VERTICAL);
        int padH = (int) (14 * activity.getResources().getDisplayMetrics().density);
        itemLayout.setPadding(padH, 0, padH, 0);
        TypedValue outValue = new TypedValue();
        activity.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, outValue, true);
        itemLayout.setBackgroundResource(outValue.resourceId);

        ImageView icon = new ImageView(activity);
        int iconSize = (int) (22 * activity.getResources().getDisplayMetrics().density);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSize, iconSize);
        iconLp.setMarginEnd((int) (12 * activity.getResources().getDisplayMetrics().density));
        icon.setLayoutParams(iconLp);
        icon.setImageResource(iconRes);
        TypedValue colorOnSurface = new TypedValue();
        activity.getTheme().resolveAttribute(com.google.android.material.R.attr.colorOnSurface, colorOnSurface, true);
        icon.setColorFilter(colorOnSurface.data);
        itemLayout.addView(icon);

        TextView text = new TextView(activity);
        text.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        text.setText(title);
        text.setMaxLines(1);
        text.setEllipsize(TextUtils.TruncateAt.END);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        text.setTextColor(colorOnSurface.data);
        itemLayout.addView(text);

        MaterialCheckBox checkBox = new MaterialCheckBox(activity);
        LinearLayout.LayoutParams checkLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        checkLp.setMarginStart((int) (6 * activity.getResources().getDisplayMetrics().density));
        checkBox.setLayoutParams(checkLp);
        checkBox.setChecked(initialValue);
        checkBox.setOnCheckedChangeListener(onChecked);
        itemLayout.addView(checkBox);

        itemLayout.setOnClickListener(v -> checkBox.toggle());

        container.addView(itemLayout);
    }

    private void addRightDrawerItem(LinearLayout container, int iconRes, String title, View.OnClickListener onClick) {
        addRightDrawerItem(container, iconRes, title, onClick, null);
    }

    private void addRightDrawerItem(LinearLayout container, int iconRes, String title, View.OnClickListener onClick, View.OnLongClickListener onLongClick) {
        LinearLayout itemLayout = new LinearLayout(activity);
        itemLayout.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (int) (48 * activity.getResources().getDisplayMetrics().density)));
        itemLayout.setOrientation(LinearLayout.HORIZONTAL);
        itemLayout.setGravity(Gravity.CENTER_VERTICAL);
        int padH = (int) (14 * activity.getResources().getDisplayMetrics().density);
        itemLayout.setPadding(padH, 0, padH, 0);
        TypedValue outValue = new TypedValue();
        activity.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, outValue, true);
        itemLayout.setBackgroundResource(outValue.resourceId);

        ImageView icon = new ImageView(activity);
        int iconSize = (int) (22 * activity.getResources().getDisplayMetrics().density);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSize, iconSize);
        iconLp.setMarginEnd((int) (12 * activity.getResources().getDisplayMetrics().density));
        icon.setLayoutParams(iconLp);
        icon.setImageResource(iconRes);
        TypedValue colorOnSurface = new TypedValue();
        activity.getTheme().resolveAttribute(com.google.android.material.R.attr.colorOnSurface, colorOnSurface, true);
        icon.setColorFilter(colorOnSurface.data);
        itemLayout.addView(icon);

        TextView text = new TextView(activity);
        text.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        text.setText(title);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        text.setTextColor(colorOnSurface.data);
        itemLayout.addView(text);

        itemLayout.setOnClickListener(v ->
                activity.runFromDrawer(GravityCompat.END, () -> onClick.onClick(v)));

        if (onLongClick != null) {
            itemLayout.setOnLongClickListener(v -> {
                Haptics.perform(v, Haptics.Event.LONG_PRESS);
                activity.runFromDrawer(GravityCompat.END, () -> onLongClick.onLongClick(v));
                return true;
            });
        }

        container.addView(itemLayout);
    }

    private void addRightDrawerMinimizedItem(LinearLayout container, MinimizedEditors.Item item) {
        float density = activity.getResources().getDisplayMetrics().density;
        LinearLayout itemLayout = new LinearLayout(activity);
        itemLayout.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) (48 * density)));
        itemLayout.setOrientation(LinearLayout.HORIZONTAL);
        itemLayout.setGravity(Gravity.CENTER_VERTICAL);
        itemLayout.setPadding((int) (14 * density), 0, (int) (4 * density), 0);

        TypedValue outValue = new TypedValue();
        activity.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, outValue, true);
        if (outValue.resourceId != 0) itemLayout.setBackgroundResource(outValue.resourceId);

        TypedValue colorOnSurface = new TypedValue();
        activity.getTheme().resolveAttribute(com.google.android.material.R.attr.colorOnSurface, colorOnSurface, true);
        TypedValue colorOnSurfaceVariant = new TypedValue();
        activity.getTheme().resolveAttribute(com.google.android.material.R.attr.colorOnSurfaceVariant, colorOnSurfaceVariant, true);

        ImageView icon = new ImageView(activity);
        int iconSize = (int) (20 * density);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSize, iconSize);
        iconLp.setMarginEnd((int) (10 * density));
        icon.setLayoutParams(iconLp);
        icon.setImageResource(R.drawable.ic_arrow_up_mt);
        icon.setColorFilter(colorOnSurface.data);
        itemLayout.addView(icon);

        TextView text = new TextView(activity);
        text.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        text.setText(item.title);
        text.setMaxLines(1);
        text.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        text.setTextColor(colorOnSurface.data);
        itemLayout.addView(text);

        ImageButton closeBtn = new ImageButton(activity);
        int btnSize = (int) (36 * density);
        closeBtn.setLayoutParams(new LinearLayout.LayoutParams(btnSize, btnSize));
        closeBtn.setImageResource(R.drawable.close_24px);
        closeBtn.setImageTintList(ColorStateList.valueOf(colorOnSurfaceVariant.data));
        closeBtn.setContentDescription(activity.getString(R.string.close));
        TypedValue borderlessBg = new TypedValue();
        activity.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, borderlessBg, true);
        if (borderlessBg.resourceId != 0) closeBtn.setBackgroundResource(borderlessBg.resourceId);
        closeBtn.setOnClickListener(v -> {
            MinimizedEditors.closeItem(item);
            activity.refreshMinimizedProcessesUi();
        });
        itemLayout.addView(closeBtn);

        itemLayout.setOnClickListener(v ->
                activity.runFromDrawer(GravityCompat.END, () -> {
                    MinimizedEditors.restore(activity, item);
                    activity.refreshMinimizedProcessesUi();
                }));

        container.addView(itemLayout);
    }
}

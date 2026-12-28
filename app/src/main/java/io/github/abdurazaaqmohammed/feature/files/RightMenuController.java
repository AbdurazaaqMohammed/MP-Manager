package io.github.abdurazaaqmohammed.feature.files;

import io.github.abdurazaaqmohammed.data.prefs.DirSizeCache;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.settings.main.UiPrefsPort;


import android.content.SharedPreferences;
import android.graphics.Rect;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.view.GravityCompat;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.ui.common.util.MarqueeTextHelper;
import io.github.abdurazaaqmohammed.ui.common.util.MenuEditTipDialog;
import io.github.abdurazaaqmohammed.ui.common.util.ProgressiveEdgeScroller;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.main.RightMenuAdapter;

import io.github.abdurazaaqmohammed.ui.viewer.PlayerManager;
import io.github.abdurazaaqmohammed.ui.viewer.MediaItem;

import java.io.File;
import java.util.List;
import java.util.Set;

/**
 * Builds the right (more-options) drawer: Material 3 card capsules, collapsible sections,
 * inline organize mode with drag-and-drop, and drawer-scoped marquee matching {@link SidebarController}.
 */
public class RightMenuController {

    private final MainActivity activity;
    private final FileSearchController fileSearch;
    private final SortFilterController sortFilter;

    private RecyclerView rightMenuList;
    private RightMenuAdapter adapter;
    private ItemTouchHelper touchHelper;
    private boolean organizeMode;
    private boolean drawerVisible;
    private RightMenuAdapter.EntryType activeDragType;

    public RightMenuController(MainActivity activity,
                               FileSearchController fileSearch,
                               SortFilterController sortFilter) {
        this.activity = activity;
        this.fileSearch = fileSearch;
        this.sortFilter = sortFilter;
    }

    private void feedback(CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(activity.getString(resId));
    }

    private boolean ensureListSetup() {
        if (adapter != null && rightMenuList != null) return true;
        rightMenuList = activity.findViewById(R.id.rightMenuList);
        if (rightMenuList == null) return false;

        adapter = new RightMenuAdapter(activity, new RightMenuAdapter.Callbacks() {
            @Override
            public void onItemClicked(RightMenuAdapter.RightEntry entry, View view) {
                if (organizeMode || entry == null) return;
                if (entry.type() == RightMenuAdapter.EntryType.MEDIA) {
                    activity.runFromDrawer(GravityCompat.END, activity::showMiniPlayer);
                } else {
                    activity.runFromDrawer(GravityCompat.END, () -> executeAction(entry.id()));
                }
            }

            @Override
            public void onCheckboxChanged(RightMenuAdapter.RightEntry entry, boolean checked) {
                if (organizeMode || entry == null) return;
                SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
                if (RightMenuOrder.SHOW_SYSTEM_HIDDEN.equals(entry.id())) {
                    adapter.updateCheckboxValue(entry.id(), checked);
                    setHiddenPref(prefs, "show_system_hidden", checked);
                } else if (RightMenuOrder.SHOW_MANUAL_HIDDEN.equals(entry.id())) {
                    adapter.updateCheckboxValue(entry.id(), checked);
                    setHiddenPref(prefs, "show_manually_hidden", checked);
                }
            }

            @Override
            public void onMinimizedClicked(MinimizedEditors.Item item) {
                if (organizeMode || item == null) return;
                activity.runFromDrawer(GravityCompat.END, () -> {
                    MinimizedEditors.restore(activity, item);
                    activity.refreshMinimizedProcessesUi();
                });
            }

            @Override
            public void onMinimizedClosed(MinimizedEditors.Item item) {
                if (item == null) return;
                MinimizedEditors.closeItem(item);
                activity.refreshMinimizedProcessesUi();
            }

            @Override
            public void onHeaderToggle(RightMenuAdapter.RightEntry entry) {
                if (entry == null) return;
                if (organizeMode) {
                    onHideRequested(entry);
                    return;
                }
                boolean collapsed = !adapter.isCollapsed(entry.section());
                adapter.setCollapsed(entry.section(), collapsed);
                RightMenuOrder.setCollapsedSections(activity, adapter.getCollapsedSections());
            }

            @Override
            public void onDragHandleTouched(RightMenuAdapter.RightEntry entry, RecyclerView.ViewHolder holder) {
                if (organizeMode && touchHelper != null && holder != null) {
                    touchHelper.startDrag(holder);
                }
            }

            @Override
            public void onHideRequested(RightMenuAdapter.RightEntry entry) {
                if (!organizeMode || entry == null
                        || (entry.type() != RightMenuAdapter.EntryType.ITEM
                            && entry.type() != RightMenuAdapter.EntryType.HEADER)) return;
                adapter.toggleHidden(entry.id());
                RightMenuOrder.setHiddenIds(activity, adapter.getHiddenIds());
            }
        });

        rightMenuList.setLayoutManager(new LinearLayoutManager(activity));
        final int sectionGapPx = Math.round(2f * activity.getResources().getDisplayMetrics().density);
        rightMenuList.addItemDecoration(new RecyclerView.ItemDecoration() {
            @Override
            public void getItemOffsets(@NonNull Rect outRect, @NonNull View view,
                                       @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
                int pos = parent.getChildAdapterPosition(view);
                if (pos > 0 && adapter != null && pos < adapter.getItemCount()
                        && adapter.getItemViewType(pos) == 0) {
                    outRect.top = sectionGapPx;
                }
            }
        });
        rightMenuList.setAdapter(adapter);
        attachTouchHelper();

        ImageButton editBtn = activity.findViewById(R.id.rightMenuEditButton);
        if (editBtn != null) {
            editBtn.setOnClickListener(v -> setOrganizeMode(!organizeMode));
        }

        View preferencesFooter = activity.findViewById(R.id.rightMenuPreferencesFooter);
        if (preferencesFooter != null) {
            preferencesFooter.setOnClickListener(v -> {
                if (organizeMode) {
                    if (adapter == null) return;
                    adapter.toggleHidden(RightMenuOrder.PREFERENCES);
                    RightMenuOrder.setHiddenIds(activity, adapter.getHiddenIds());
                    updatePreferencesFooterVisibility(true);
                } else {
                    activity.runFromDrawer(GravityCompat.END, activity::showSettingsDialog);
                }
            });
        }
        MarqueeTextHelper.configure(activity.findViewById(R.id.rightMenuPreferencesText));

        ImageButton preferencesHideBtn = activity.findViewById(R.id.rightMenuPreferencesHideButton);
        if (preferencesHideBtn != null) {
            preferencesHideBtn.setOnClickListener(v -> {
                if (!organizeMode || adapter == null) return;
                adapter.toggleHidden(RightMenuOrder.PREFERENCES);
                RightMenuOrder.setHiddenIds(activity, adapter.getHiddenIds());
                updatePreferencesFooterVisibility(organizeMode);
            });
        }
        updatePreferencesFooterVisibility(organizeMode);
        updateHeaderButtons();
        return true;
    }

    private void attachTouchHelper() {
        final float density = activity.getResources().getDisplayMetrics().density;
        touchHelper = new ItemTouchHelper(new ItemTouchHelper.Callback() {
            @Override
            public int getMovementFlags(@NonNull RecyclerView recyclerView,
                                        @NonNull RecyclerView.ViewHolder viewHolder) {
                if (!organizeMode || adapter == null) return 0;
                RightMenuAdapter.RightEntry entry = adapter.getEntry(viewHolder.getBindingAdapterPosition());
                if (entry == null || entry.type() == RightMenuAdapter.EntryType.MEDIA
                        || entry.type() == RightMenuAdapter.EntryType.MINIMIZED_ITEM) {
                    return 0;
                }
                return makeMovementFlags(ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0);
            }

            @Override
            public boolean canDropOver(@NonNull RecyclerView recyclerView,
                                       @NonNull RecyclerView.ViewHolder current,
                                       @NonNull RecyclerView.ViewHolder target) {
                if (adapter == null) return false;
                return adapter.canDragMove(
                        adapter.getEntry(current.getBindingAdapterPosition()),
                        adapter.getEntry(target.getBindingAdapterPosition()));
            }

            @Override
            public boolean onMove(@NonNull RecyclerView recyclerView,
                                  @NonNull RecyclerView.ViewHolder viewHolder,
                                  @NonNull RecyclerView.ViewHolder target) {
                if (adapter == null) return false;
                return adapter.dragMoveEntry(
                        viewHolder.getBindingAdapterPosition(),
                        target.getBindingAdapterPosition());
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
            }

            @Override
            public boolean isLongPressDragEnabled() {
                return organizeMode;
            }

            @Override
            public int interpolateOutOfBoundsScroll(@NonNull RecyclerView recyclerView,
                                                    int viewSize, int viewSizeOutOfBounds,
                                                    int totalSize, long msSinceStartScroll) {
                return ProgressiveEdgeScroller.interpolateOutOfBoundsScroll(
                        viewSize, viewSizeOutOfBounds, totalSize, msSinceStartScroll);
            }

            @Override
            public void onSelectedChanged(RecyclerView.ViewHolder viewHolder, int actionState) {
                super.onSelectedChanged(viewHolder, actionState);
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && viewHolder != null) {
                    RightMenuAdapter.RightEntry entry = adapter != null
                            ? adapter.getEntry(viewHolder.getBindingAdapterPosition()) : null;
                    activeDragType = entry != null ? entry.type() : null;
                    Haptics.perform(viewHolder.itemView, Haptics.Event.LONG_PRESS);
                    viewHolder.itemView.setElevation(8f * density);
                }
            }

            @Override
            public void clearView(@NonNull RecyclerView recyclerView,
                                  @NonNull RecyclerView.ViewHolder viewHolder) {
                super.clearView(recyclerView, viewHolder);
                viewHolder.itemView.setElevation(0f);
                RightMenuAdapter.EntryType type = activeDragType;
                activeDragType = null;
                if (adapter == null || type == null) return;
                if (type == RightMenuAdapter.EntryType.HEADER) {
                    RightMenuOrder.saveSectionOrder(activity, adapter.getSectionOrder());
                } else if (type == RightMenuAdapter.EntryType.ITEM) {
                    RightMenuOrder.save(activity, adapter.getItemOrder());
                }
            }
        });
        touchHelper.attachToRecyclerView(rightMenuList);
    }

    private void setOrganizeMode(boolean enabled) {
        if (!ensureListSetup()) return;
        organizeMode = enabled;
        if (!enabled) {
            activeDragType = null;
        }
        adapter.setOrganizeMode(enabled);
        updateHeaderButtons();
        updatePreferencesFooterVisibility(enabled);
        if (drawerVisible) {
            adapter.setMarqueeActive(true, rightMenuList);
            MarqueeTextHelper.setActive(activity.findViewById(R.id.rightMenuPreferencesText), true);
        }
        if (enabled) {
            MenuEditTipDialog.show(activity, MenuEditTipDialog.SURFACE_RIGHT_DRAWER);
        }
    }

    public void exitOrganizeModeIfActive() {
        if (organizeMode) {
            setOrganizeMode(false);
        }
    }

    public void setDrawerVisible(boolean visible) {
        drawerVisible = visible;
        if (adapter != null) {
            adapter.setMarqueeActive(visible, rightMenuList);
        }
        MarqueeTextHelper.setActive(activity.findViewById(R.id.rightMenuPreferencesText), visible);
    }

    private void updatePreferencesFooterVisibility(boolean organize) {
        View card = activity.findViewById(R.id.rightMenuPreferencesCard);
        View divider = activity.findViewById(R.id.rightMenuPreferencesDivider);
        if (card == null) return;
        Set<String> hidden = RightMenuOrder.getHiddenIds(activity);
        boolean isHidden = hidden.contains(RightMenuOrder.PREFERENCES);
        ImageButton hideBtn = activity.findViewById(R.id.rightMenuPreferencesHideButton);
        TextView text = activity.findViewById(R.id.rightMenuPreferencesText);
        ImageView icon = activity.findViewById(R.id.rightMenuPreferencesIcon);

        if (organize) {
            card.setVisibility(View.VISIBLE);
            if (divider != null) divider.setVisibility(View.VISIBLE);
            card.setAlpha(isHidden ? 0.7f : 1.0f);
            if (hideBtn != null) {
                hideBtn.setVisibility(View.GONE);
            }
            if (text != null) {
                text.setEnabled(!isHidden);
                text.setAlpha(isHidden ? 0.55f : 1.0f);
            }
            if (icon != null) {
                icon.setImageResource(isHidden ? R.drawable.visibility_off_24px : R.drawable.baseline_settings_24);
                icon.setEnabled(!isHidden);
                icon.setAlpha(isHidden ? 0.55f : 1.0f);
            }
        } else {
            int visibility = isHidden ? View.GONE : View.VISIBLE;
            card.setVisibility(visibility);
            if (divider != null) divider.setVisibility(visibility);
            card.setAlpha(1.0f);
            if (hideBtn != null) hideBtn.setVisibility(View.GONE);
            if (text != null) {
                text.setEnabled(true);
                text.setAlpha(1.0f);
            }
            if (icon != null) {
                icon.setImageResource(R.drawable.baseline_settings_24);
                icon.setEnabled(true);
                icon.setAlpha(1.0f);
            }
        }
    }

    private void updateHeaderButtons() {
        ImageButton editBtn = activity.findViewById(R.id.rightMenuEditButton);
        if (editBtn != null) {
            editBtn.setImageResource(organizeMode ? R.drawable.baseline_check_circle_24 : R.drawable.edit_24px);
            editBtn.setContentDescription(activity.getString(
                    organizeMode ? R.string.done_organizing_sidebar : R.string.edit));
        }
        ImageButton refreshBtn = activity.findViewById(R.id.rightMenuRefreshButton);
        if (refreshBtn == null) return;
        if (organizeMode) {
            refreshBtn.setImageResource(R.drawable.undo_24px);
            refreshBtn.setContentDescription(activity.getString(R.string.reset));
            refreshBtn.setOnLongClickListener(null);
            refreshBtn.setOnClickListener(v -> showResetConfirmDialog());
        } else {
            refreshBtn.setImageResource(R.drawable.baseline_refresh_24);
            refreshBtn.setContentDescription(activity.getString(R.string.menu_refresh));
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
                    feedback( activity.getString(R.string.folder_sizes_cache_reset));
                    activity.reloadCurrentFolder();
                }
                return true;
            });
        }
    }

    private void showResetConfirmDialog() {
        DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.customize_right_menu)
                .setMessage(R.string.right_menu_reset_confirm)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.reset, (d, w) -> {
                    RightMenuOrder.resetAll(activity);
                    build();
                    feedback(R.string.menu_order_reset);
                }));
    }

    /** (Re)builds every drawer row via DiffUtil; called on open and once after startup. */
    public void build() {
        if (!ensureListSetup()) return;
        updateHeaderButtons();

        PlayerManager pm = PlayerManager.getInstance(activity);
        PlayerManager.PlayState state = pm.getState();
        boolean hasMedia = state == PlayerManager.PlayState.PLAYING || state == PlayerManager.PlayState.PAUSED;
        String mediaTitle = null;
        if (hasMedia) {
            MediaItem item = pm.getCurrentItem();
            mediaTitle = (item != null && item.title != null && !item.title.isEmpty())
                    ? item.title
                    : activity.getString(R.string.media_player);
        }

        List<String> sections = RightMenuOrder.loadSectionOrder(activity);
        List<String> order = RightMenuOrder.load(activity);
        Set<String> hidden = RightMenuOrder.getHiddenIds(activity);
        Set<String> collapsedSections = RightMenuOrder.getCollapsedSections(activity);
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);

        RecyclerView.Adapter curAdapter = activity.getCurrentPane().getAdapter();
        boolean inSearchMode = curAdapter instanceof MainFilesArrayAdapter
                && ((MainFilesArrayAdapter) curAdapter).isSearchResultsMode();
        boolean showMinimizedInRight = !uiPrefs().isMinimizedProcessesInLeftMenu();
        boolean individualMinimized = uiPrefs().isMinimizedProcessesIndividual();
        List<MinimizedEditors.Item> minimized = showMinimizedInRight
                ? MinimizedEditors.getItems()
                : java.util.Collections.emptyList();

        adapter.setData(
                sections,
                order,
                hidden,
                collapsedSections,
                hasMedia,
                mediaTitle,
                fileSearch.hasSearchResults(),
                inSearchMode,
                showMinimizedInRight,
                individualMinimized,
                minimized,
                prefs.getBoolean("show_system_hidden", false),
                prefs.getBoolean("show_manually_hidden", false),
                prefs.getBoolean("right_menu_hide_section_headers", false));
        updatePreferencesFooterVisibility(organizeMode);
        adapter.setMarqueeActive(drawerVisible, rightMenuList);
        MarqueeTextHelper.setActive(activity.findViewById(R.id.rightMenuPreferencesText), drawerVisible);
    }

    /** Executes any {@link RightMenuOrder} action directly (used by drawer rows and shortcuts). */
    public boolean executeAction(String id) {
        if (id == null) return false;
        if (io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutsPort.RIGHT_EXPAND_PAYLOAD.equals(id)) {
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
            case RightMenuOrder.BATCH_REPLACE:
                BatchTextReplaceDialog.show(activity);
                return true;
            case RightMenuOrder.AXML_REPLACE:
                AxmlBulkReplaceDialog.show(activity);
                return true;
            case RightMenuOrder.SEARCH_RESULTS:
                if (fileSearch.hasSearchResults()) {
                    fileSearch.showLastSearchResultsDialog();
                } else {
                    feedback( R.string.shortcut_action_unavailable);
                }
                return true;
            case RightMenuOrder.CLEAR_SEARCH:
                if (inSearchMode) {
                    activity.clearSearchResults(activity.lastPaneSelected == 1);
                } else {
                    feedback( R.string.shortcut_action_unavailable);
                }
                return true;
            case RightMenuOrder.MINIMIZED_PROCESSES:
                if (!MinimizedEditors.isEmpty()) {
                    MinimizedEditors.showListDialog(activity);
                } else {
                    feedback( R.string.shortcut_action_unavailable);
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
                int currentMode = uiPrefs().folderSizeMode();
                if (currentMode < 0 || currentMode > 2) currentMode = UiPrefsPort.FOLDER_SIZE_NONE;
                AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                        .setTitle(R.string.show_folder_size)
                        .setSingleChoiceItems(folderSizeLabels, currentMode, (d, which) -> {
                            prefs.edit().putInt(UiPrefsPort.FOLDER_SIZE_KEY, which).apply();
                            d.dismiss();
                            activity.reloadCurrentFolder();
                        }));
                dialog.setCanceledOnTouchOutside(true);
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
                    feedback( activity.rss.getString(R.string.added_to_bookmarks, toBookmark.getName()));
                }
                return true;
            }
            case RightMenuOrder.SET_AS_HOME: {
                boolean isPane1 = activity.lastPaneSelected == 1;
                File homeFolder = isPane1 ? activity.pane1Folder : activity.pane2Folder;
                if (homeFolder != null) {
                    String homePath = homeFolder.getPath();
                    PreferenceManager.getDefaultSharedPreferences(activity).edit()
                            .putString(isPane1 ? "home1" : "home2", homePath)
                            .apply();
                    // Keep the runtime fields in sync so the settings-page
                    // startup dropdowns (homeDirPath) see the new home now.
                    if (isPane1) activity.setHomeDir1(new File(homePath));
                    else activity.setHomeDir2(new File(homePath));
                    feedback( activity.rss.getString(R.string.set_as_home));
                }
                return true;
            }
            case RightMenuOrder.RESIZE_PANES:
                activity.setPaneResizeMode(true);
                return true;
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
        feedback( activity.getString(
                next ? R.string.shortcut_toggle_on : R.string.shortcut_toggle_off,
                activity.getString(labelRes)));
        build();
    }

    private static UiPrefsPort uiPrefs() {
        return ServiceLocator.get().uiPrefs();
    }
}

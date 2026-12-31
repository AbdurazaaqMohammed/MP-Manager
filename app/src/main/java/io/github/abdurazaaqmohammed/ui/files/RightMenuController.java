package io.github.abdurazaaqmohammed.ui.files;
import io.github.abdurazaaqmohammed.ui.files.SidebarController;
import io.github.abdurazaaqmohammed.ui.files.RightMenuOrder;
import io.github.abdurazaaqmohammed.ui.files.RightMenuHost;
import io.github.abdurazaaqmohammed.ui.files.OperationTasksDialog;
import io.github.abdurazaaqmohammed.ui.files.SortFilterController;
import io.github.abdurazaaqmohammed.ui.files.FileSearchController;
import io.github.abdurazaaqmohammed.app.UiPortsFiles;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.domain.settings.main.UiPrefsPort;


import android.content.Context;
import android.content.res.Resources;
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
import androidx.core.view.GravityCompat;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.ui.common.util.MarqueeTextHelper;
import io.github.abdurazaaqmohammed.ui.common.util.MenuEditTipDialog;
import io.github.abdurazaaqmohammed.ui.common.util.ProgressiveEdgeScroller;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;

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

    /** RightMenuHost adapter surface for the owning activity. */

    private final RightMenuHost host;
    private final FileSearchController fileSearch;
    private final SortFilterController sortFilter;

    private RecyclerView rightMenuList;
    private RightMenuAdapter adapter;
    private ItemTouchHelper touchHelper;
    private boolean organizeMode;
    private boolean drawerVisible;
    private RightMenuAdapter.EntryType activeDragType;

    public RightMenuController(RightMenuHost host,
                               FileSearchController fileSearch,
                               SortFilterController sortFilter) {
        this.host = host;
        this.fileSearch = fileSearch;
        this.sortFilter = sortFilter;
    }

    private void feedback(CharSequence message) {
        if (host == null || !host.uiAlive()) return;
        host.feedback(message);
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(hostContext().getString(resId));
    }

    private Context hostContext() {
        return host.hostContext();
    }

    private boolean ensureListSetup() {
        if (adapter != null && rightMenuList != null) return true;
        rightMenuList = host.findViewById(R.id.rightMenuList);
        if (rightMenuList == null) return false;

        adapter = new RightMenuAdapter(host.hostContext(), new RightMenuAdapter.Callbacks() {
            @Override
            public void onItemClicked(RightMenuAdapter.RightEntry entry, View view) {
                if (organizeMode || entry == null) return;
                if (entry.type() == RightMenuAdapter.EntryType.MEDIA) {
                    host.runFromDrawer(GravityCompat.END, host::showMiniPlayer);
                } else {
                    host.runFromDrawer(GravityCompat.END, () -> executeAction(entry.id()));
                }
            }

            @Override
            public void onCheckboxChanged(RightMenuAdapter.RightEntry entry, boolean checked) {
                if (organizeMode || entry == null) return;
                if (RightMenuOrder.SHOW_SYSTEM_HIDDEN.equals(entry.id())) {
                    adapter.updateCheckboxValue(entry.id(), checked);
                    setHiddenPref("show_system_hidden", checked);
                } else if (RightMenuOrder.SHOW_MANUAL_HIDDEN.equals(entry.id())) {
                    adapter.updateCheckboxValue(entry.id(), checked);
                    setHiddenPref("show_manually_hidden", checked);
                }
            }

            @Override
            public void onMinimizedClicked(MinimizedEditors.Item item) {
                if (organizeMode || item == null) return;
                host.runFromDrawer(GravityCompat.END, () -> {
                    MinimizedEditors.restore(host.hostContext(), item);
                    host.refreshMinimizedProcessesUi();
                });
            }

            @Override
            public void onMinimizedClosed(MinimizedEditors.Item item) {
                if (item == null) return;
                MinimizedEditors.closeItem(item);
                host.refreshMinimizedProcessesUi();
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
                RightMenuOrder.setCollapsedSections(host.hostContext(), adapter.getCollapsedSections());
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
                RightMenuOrder.setHiddenIds(host.hostContext(), adapter.getHiddenIds());
            }
        });

        rightMenuList.setLayoutManager(new LinearLayoutManager(host.hostContext()));
        final int sectionGapPx = Math.round(2f * hostContext().getResources().getDisplayMetrics().density);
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

        ImageButton editBtn = host.findViewById(R.id.rightMenuEditButton);
        if (editBtn != null) {
            editBtn.setOnClickListener(v -> setOrganizeMode(!organizeMode));
        }

        View preferencesFooter = host.findViewById(R.id.rightMenuPreferencesFooter);
        if (preferencesFooter != null) {
            preferencesFooter.setOnClickListener(v -> {
                if (organizeMode) {
                    if (adapter == null) return;
                    adapter.toggleHidden(RightMenuOrder.PREFERENCES);
                    RightMenuOrder.setHiddenIds(host.hostContext(), adapter.getHiddenIds());
                    updatePreferencesFooterVisibility(true);
                } else {
                    host.runFromDrawer(GravityCompat.END, host::showSettingsDialog);
                }
            });
        }
        MarqueeTextHelper.configure(host.findViewById(R.id.rightMenuPreferencesText));

        ImageButton preferencesHideBtn = host.findViewById(R.id.rightMenuPreferencesHideButton);
        if (preferencesHideBtn != null) {
            preferencesHideBtn.setOnClickListener(v -> {
                if (!organizeMode || adapter == null) return;
                adapter.toggleHidden(RightMenuOrder.PREFERENCES);
                RightMenuOrder.setHiddenIds(host.hostContext(), adapter.getHiddenIds());
                updatePreferencesFooterVisibility(organizeMode);
            });
        }
        updatePreferencesFooterVisibility(organizeMode);
        updateHeaderButtons();
        return true;
    }

    private void attachTouchHelper() {
        final float density = hostContext().getResources().getDisplayMetrics().density;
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
                    RightMenuOrder.saveSectionOrder(host.hostContext(), adapter.getSectionOrder());
                } else if (type == RightMenuAdapter.EntryType.ITEM) {
                    RightMenuOrder.save(host.hostContext(), adapter.getItemOrder());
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
            MarqueeTextHelper.setActive(host.findViewById(R.id.rightMenuPreferencesText), true);
        }
        if (enabled) {
            MenuEditTipDialog.show((android.app.Activity) hostContext(), MenuEditTipDialog.SURFACE_RIGHT_DRAWER);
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
        MarqueeTextHelper.setActive(host.findViewById(R.id.rightMenuPreferencesText), visible);
    }

    private void updatePreferencesFooterVisibility(boolean organize) {
        View card = host.findViewById(R.id.rightMenuPreferencesCard);
        View divider = host.findViewById(R.id.rightMenuPreferencesDivider);
        if (card == null) return;
        Set<String> hidden = RightMenuOrder.getHiddenIds(host.hostContext());
        boolean isHidden = hidden.contains(RightMenuOrder.PREFERENCES);
        ImageButton hideBtn = host.findViewById(R.id.rightMenuPreferencesHideButton);
        TextView text = host.findViewById(R.id.rightMenuPreferencesText);
        ImageView icon = host.findViewById(R.id.rightMenuPreferencesIcon);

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
        ImageButton editBtn = host.findViewById(R.id.rightMenuEditButton);
        if (editBtn != null) {
            editBtn.setImageResource(organizeMode ? R.drawable.baseline_check_circle_24 : R.drawable.edit_24px);
            editBtn.setContentDescription(hostContext().getString(
                    organizeMode ? R.string.done_organizing_sidebar : R.string.edit));
        }
        ImageButton refreshBtn = host.findViewById(R.id.rightMenuRefreshButton);
        if (refreshBtn == null) return;
        if (organizeMode) {
            refreshBtn.setImageResource(R.drawable.undo_24px);
            refreshBtn.setContentDescription(hostContext().getString(R.string.reset));
            refreshBtn.setOnLongClickListener(null);
            refreshBtn.setOnClickListener(v -> showResetConfirmDialog());
        } else {
            refreshBtn.setImageResource(R.drawable.baseline_refresh_24);
            refreshBtn.setContentDescription(hostContext().getString(R.string.menu_refresh));
            refreshBtn.setOnClickListener(v -> {
                host.closeRightMenuDrawer();
                host.reloadPane(true, true);
                host.reloadPane(false, true);
            });
            refreshBtn.setOnLongClickListener(v -> {
                File currentFolder = host.paneFolder(host.shownPane() == 1);
                if (currentFolder != null) {
                    UiPortsFiles.dirSizeStore().invalidatePrefix(currentFolder);
                    feedback( hostContext().getString(R.string.folder_sizes_cache_reset));
                    host.reloadCurrentFolder();
                }
                return true;
            });
        }
    }

    private void showResetConfirmDialog() {
        DialogUtil.showStyled(BaseDialog.builder(host.hostContext())
                .setTitle(R.string.customize_right_menu)
                .setMessage(R.string.right_menu_reset_confirm)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.reset, (d, w) -> {
                    RightMenuOrder.resetAll(host.hostContext());
                    build();
                    feedback(R.string.menu_order_reset);
                }));
    }

    /** (Re)builds every drawer row via DiffUtil; called on open and once after startup. */
    public void build() {
        if (!ensureListSetup()) return;
        updateHeaderButtons();

        PlayerManager pm = PlayerManager.getInstance(host.hostContext());
        PlayerManager.PlayState state = pm.getState();
        boolean hasMedia = state == PlayerManager.PlayState.PLAYING || state == PlayerManager.PlayState.PAUSED;
        String mediaTitle = null;
        if (hasMedia) {
            MediaItem item = pm.getCurrentItem();
            mediaTitle = (item != null && item.title != null && !item.title.isEmpty())
                    ? item.title
                    : hostContext().getString(R.string.media_player);
        }

        List<String> sections = RightMenuOrder.loadSectionOrder(host.hostContext());
        List<String> order = RightMenuOrder.load(host.hostContext());
        Set<String> hidden = RightMenuOrder.getHiddenIds(host.hostContext());
        Set<String> collapsedSections = RightMenuOrder.getCollapsedSections(host.hostContext());

        RecyclerView.Adapter curAdapter = host.getCurrentPane().getAdapter();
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
                appSettings().getBoolean("show_system_hidden", false),
                appSettings().getBoolean("show_manually_hidden", false),
                appSettings().getBoolean("right_menu_hide_section_headers", false));
        updatePreferencesFooterVisibility(organizeMode);
        adapter.setMarqueeActive(drawerVisible, rightMenuList);
        MarqueeTextHelper.setActive(host.findViewById(R.id.rightMenuPreferencesText), drawerVisible);
    }

    /** Executes any {@link RightMenuOrder} action directly (used by drawer rows and shortcuts). */
    public boolean executeAction(String id) {
        if (id == null) return false;
        if (io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutsPort.RIGHT_EXPAND_PAYLOAD.equals(id)) {
            host.openRightMenuDrawer();
            return true;
        }
        RecyclerView.Adapter curAdapter = host.getCurrentPane().getAdapter();
        boolean inSearchMode = curAdapter instanceof MainFilesArrayAdapter
                && ((MainFilesArrayAdapter) curAdapter).isSearchResultsMode();
        switch (id) {
            case RightMenuOrder.FILTER: {
                LinearLayout topBar = host.findViewById(R.id.topBar);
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
                                InputMethodManager imm = (InputMethodManager) hostContext().getSystemService(Context.INPUT_METHOD_SERVICE);
                                if (imm != null) imm.showSoftInput(filterBar, InputMethodManager.SHOW_IMPLICIT);
                            } catch (Exception ignored) {}
                        });
                    }
                } else {
                    pathLayout.setVisibility(View.VISIBLE);
                    filterBox.setVisibility(View.GONE);
                    if (filterBar != null) filterBar.setText("");
                    try {
                        InputMethodManager imm = (InputMethodManager) hostContext().getSystemService(Context.INPUT_METHOD_SERVICE);
                        if (imm != null) imm.hideSoftInputFromWindow(topBar.getWindowToken(), 0);
                    } catch (Exception ignored) {}
                }
                return true;
            }
            case RightMenuOrder.SEARCH:
                host.showSearchDialog();
                return true;
            case RightMenuOrder.XML_SEARCH:
                fileSearch.showXmlSearchDialog();
                return true;
            case RightMenuOrder.BATCH_REPLACE:
                host.showBatchReplaceDialog();
                return true;
            case RightMenuOrder.AXML_REPLACE:
                host.showAxmlBulkReplaceDialog();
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
                    host.clearSearchResults(host.shownPane() == 1);
                } else {
                    feedback( R.string.shortcut_action_unavailable);
                }
                return true;
            case RightMenuOrder.MINIMIZED_PROCESSES:
                if (!MinimizedEditors.isEmpty()) {
                    MinimizedEditors.showListDialog((android.app.Activity) hostContext());
                } else {
                    feedback( R.string.shortcut_action_unavailable);
                }
                return true;
            case RightMenuOrder.TASKS:
                OperationTasksDialog.show((android.app.Activity) hostContext());
                return true;
            case RightMenuOrder.SELECT_ALL:
                if (curAdapter instanceof MainFilesArrayAdapter) {
                    ((MainFilesArrayAdapter) curAdapter).selectAll();
                }
                return true;
            case RightMenuOrder.SORT:
                host.showSortDialog();
                return true;
            case RightMenuOrder.COMPARE_FOLDERS:
                host.performFolderCompare();
                return true;
            case RightMenuOrder.SHOW_SYSTEM_HIDDEN:
                toggleHiddenPref("show_system_hidden", R.string.menu_show_system_hidden);
                return true;
            case RightMenuOrder.SHOW_MANUAL_HIDDEN:
                toggleHiddenPref("show_manually_hidden", R.string.menu_show_manual_hidden);
                return true;
            case RightMenuOrder.SHOW_FOLDER_SIZE: {
                String[] folderSizeLabels = {
                        hostContext().getString(R.string.folder_size_user_space),
                        hostContext().getString(R.string.folder_size_all),
                        hostContext().getString(R.string.folder_size_none)
                };
                int currentMode = uiPrefs().folderSizeMode();
                if (currentMode < 0 || currentMode > 2) currentMode = UiPrefsPort.FOLDER_SIZE_NONE;
                var dialog = DialogUtil.showStyled(BaseDialog.builder(host.hostContext())
                        .setTitle(R.string.show_folder_size)
                        .setSingleChoiceItems(folderSizeLabels, currentMode, (d, which) -> {
                            appSettings().setFolderSizeMode(which);
                            d.dismiss();
                            host.reloadCurrentFolder();
                        }));
                dialog.setCanceledOnTouchOutside(true);
                Window win = dialog.getWindow();
                if (win != null) {
                    DisplayMetrics dm = hostContext().getResources().getDisplayMetrics();
                    int width = (int) (280 * dm.density);
                    win.setLayout(Math.min((int) (dm.widthPixels * 0.75f), width), ViewGroup.LayoutParams.WRAP_CONTENT);
                }
                return true;
            }
            case RightMenuOrder.ADD_BOOKMARK: {
                boolean isPane1 = host.shownPane() == 1;
                File toBookmark = host.paneFolder(isPane1);
                if (toBookmark != null) {
                    host.addBookmark(toBookmark);
                    feedback( host.rss().getString(R.string.added_to_bookmarks, toBookmark.getName()));
                }
                return true;
            }
            case RightMenuOrder.SET_AS_HOME: {
                boolean isPane1 = host.shownPane() == 1;
                File homeFolder = host.paneFolder(isPane1);
                if (homeFolder != null) {
                    String homePath = homeFolder.getPath();
                    appSettings().setHomeDir(isPane1, homePath);
                    // Keep the runtime fields in sync so the settings-page
                    // startup dropdowns (homeDirPath) see the new home now.
                    if (isPane1) host.setHomeDir1(new File(homePath));
                    else host.setHomeDir2(new File(homePath));
                    feedback( host.rss().getString(R.string.set_as_home));
                }
                return true;
            }
            case RightMenuOrder.RESIZE_PANES:
                host.setPaneResizeMode(true);
                return true;
            case RightMenuOrder.SWAP_PANES: {
                host.swapPaneFolders();
                host.loadFolderInPane(host.paneFolder(true), true);
                host.loadFolderInPane(host.paneFolder(false), false);
                return true;
            }
            case RightMenuOrder.PREFERENCES:
                host.showSettingsDialog();
                return true;
            case RightMenuOrder.EXIT:
                host.exitApp();
                return true;
            default:
                return false;
        }
    }

    private void setHiddenPref(String key, boolean isChecked) {
        appSettings().putBoolean(key, isChecked);
        host.reloadCurrentFolder();
        if (host.isSameLocationInPanes()) {
            host.reloadPane(host.shownPane() != 1, true);
        }
    }

    private void toggleHiddenPref(String key, int labelRes) {
        boolean next = !appSettings().getBoolean(key, false);
        setHiddenPref(key, next);
        feedback( hostContext().getString(
                next ? R.string.shortcut_toggle_on : R.string.shortcut_toggle_off,
                hostContext().getString(labelRes)));
        build();
    }

    private static UiPrefsPort uiPrefs() {
        return UiPortsPrefs.uiPrefs();
    }

    private static AppSettingsPrefsPort appSettings() {
        return UiPortsPrefs.appSettingsPrefs();
    }
}

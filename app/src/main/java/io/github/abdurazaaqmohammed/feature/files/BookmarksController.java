package io.github.abdurazaaqmohammed.feature.files;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.files.FolderPinsPort;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;

import android.content.Context;
import android.content.DialogInterface;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.SeekBar;

import androidx.annotation.NonNull;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.files.BookmarksAdapter;
import io.github.abdurazaaqmohammed.ui.main.HistoryAdapter;
import io.github.abdurazaaqmohammed.ui.common.util.ViewPagers;
import io.github.abdurazaaqmohammed.ui.common.views.DirectionLockSwipeLayout;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BookmarkPrefsPort;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.io.PathCaseResolver;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Bookmarks drawer UI: lists, groups, pager, labels, batch ops, drag reorder.
 * Extracted from MainActivity. Persistence lives behind BookmarkPrefsPort.
 */
public class BookmarksController {
    private static final String TAB_BOOKMARKS = "builtin:bookmarks";
    private static final String TAB_HISTORY = "builtin:history";
    private static final String TAB_GROUP_PREFIX = "group:";

    /** UI surface the bookmarks drawer needs from the host activity. */
    public interface Host {
        Context hostContext();
        android.content.res.Resources rss();
        <T extends View> T findViewById(int id);
        int shownPane();
        PaneNavigationController getNavigation();
        void loadFolderInPane(File folder, boolean pane1);
        void closeBookmarksDrawer();
        void setBookmarksDrawerDraggable(boolean draggable);
        void refreshAllPanes();
        List<String> getSidebarSectionOrder();
        void refreshSidebarAsync(List<String> sectionOrder);
        BookmarksAdapter createBookmarksAdapter(ArrayList<File> values, BookmarksAdapter.Callbacks callbacks);
        void showBookmarkShortcutDialog(File file, String label);

        int theme();
    }
    private final Host host;
    private final BookmarkPrefsPort store;
    private ArrayList<File> bookmarks;
    private final List<String> bookmarkGroups = new ArrayList<>();
    private final List<String> tabOrder = new ArrayList<>();
    private final Map<String, String> bookmarkLabels = new HashMap<>();
    private BookmarkListController mainBookmarkController;
    private final Map<String, BookmarkListController> groupControllers = new LinkedHashMap<>();
    private BookmarkListController batchController;
    private final Set<Integer> batchSelected = new HashSet<>();
    private boolean historyBatchMode;
    private final Set<Integer> historySelected = new HashSet<>();
    private BookmarksAdapter bookmarksAdapter;
    private TabLayout bookmarksTabs;
    private ViewPager2 bookmarksPager;
    private TabLayoutMediator bookmarksMediator;
    private RecyclerView bookmarksList;
    private final List<View> pagerPages = new ArrayList<>();
    private ListView historyList;
    private boolean organizeMode;
    private BookmarkListController activeOrganizeController;
    private boolean drawerVisible;
    /** True once group/label metadata is loaded (views not required). */
    private boolean metaLoaded;
    public BookmarksController(Host host) {
        this.host = host;
        this.store = bookmarkPrefs();
    }
    private static BookmarkPrefsPort bookmarkPrefs() {
        return io.github.abdurazaaqmohammed.app.ServiceLocator.get().bookmarkPrefs();
    }
    private static AppSettingsPrefsPort appSettings() {
        return io.github.abdurazaaqmohammed.app.ServiceLocator.get().appSettingsPrefs();
    }
    /**
     * Opens the default preference store by name. The name matches the
     * default settings file, so reads and writes stay byte-identical.
     */
    private UiStorePort.Store defaultStore() {
        return io.github.abdurazaaqmohammed.app.ServiceLocator.get()
                .uiStore().open(host.hostContext().getPackageName() + "_preferences");
    }
    public class BookmarkListController implements BookmarksAdapter.Callbacks {
        final String key; // "bookmarks" or a group name
        final RecyclerView recyclerView;
        final ArrayList<File> items;
        final BookmarksAdapter adapter;
        ItemTouchHelper touchHelper;

        @Override public int theme() { return host.theme(); }

        BookmarkListController(String key, RecyclerView recyclerView, ArrayList<File> items) {
            this.key = key;
            this.recyclerView = recyclerView;
            this.items = items;
            this.adapter = host.createBookmarksAdapter(items, this);
        }

        @Override
        public String labelOf(File file) {
            File resolved = SafFs.wrap(file);
            String label = bookmarkLabels.get(resolved.getPath());
            if (!TextUtils.isEmpty(label)) return label;
            String name = resolved.getName();
            return !TextUtils.isEmpty(name) ? name : SafFile.displayPathOf(resolved);
        }

        @Override
        public boolean isBatchMode() {
            return batchController == this;
        }

        @Override
        public boolean isBatchSelected(int position) {
            return batchSelected.contains(position);
        }

        @Override
        public boolean isOrganizeMode() {
            return organizeMode && activeOrganizeController == this;
        }

        @Override
        public void onBookmarkClicked(int position) {
            if (position < 0 || position >= items.size()) return;
            if (handleBookmarkListClick(this, position)) return;
            // The saved path text can be stale after a folder rename that only
            // changed letter case; resolve it against the disk first.
            File bookmarked = PathCaseResolver.resolve(items.get(position));
            host.loadFolderInPane(bookmarked.isFile() ? bookmarked.getParentFile() : bookmarked, host.shownPane() == 1);
            host.closeBookmarksDrawer();
        }

        @Override
        public void onBookmarkLongClicked(int position, View anchor) {
            showBookmarkItemMenu(this, position, anchor);
        }

        @Override
        public void onEditClicked(int position) {
            if (position < 0 || position >= items.size()) return;
            showEditBookmarkDialog(this, position);
        }

        @Override
        public void onDeleteClicked(int position) {
            if (position < 0 || position >= items.size()) return;
            confirmDeleteBookmark(this, position);
        }

        @Override
        public void onDragHandleTouched(RecyclerView.ViewHolder holder) {
            if (isOrganizeMode() && touchHelper != null && holder != null) {
                touchHelper.startDrag(holder);
            }
        }
    }
    private RecyclerView createBookmarkRecyclerView() {
        RecyclerView rv = new RecyclerView(host.hostContext());
        rv.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        rv.setLayoutManager(new LinearLayoutManager(host.hostContext()));
        rv.setNestedScrollingEnabled(true);
        int padV = Math.round(6f * host.hostContext().getResources().getDisplayMetrics().density);
        rv.setClipToPadding(false);
        rv.setPaddingRelative(0, padV, 0, padV);
        return rv;
    }
    private void attachBookmarkTouchHelper(BookmarkListController controller) {
        final float density = host.hostContext().getResources().getDisplayMetrics().density;
        ItemTouchHelper helper = new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(
                ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0) {
            @Override
            public int getMovementFlags(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
                if (!controller.isOrganizeMode()) return 0;
                return makeMovementFlags(ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0);
            }

            @Override
            public boolean onMove(@NonNull RecyclerView rv,
                                  @NonNull RecyclerView.ViewHolder viewHolder,
                                  @NonNull RecyclerView.ViewHolder target) {
                if (!controller.isOrganizeMode()) return false;
                return controller.adapter.dragMove(
                        viewHolder.getBindingAdapterPosition(),
                        target.getBindingAdapterPosition());
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
            }

            @Override
            public boolean isLongPressDragEnabled() {
                return controller.isOrganizeMode();
            }

            @Override
            public int interpolateOutOfBoundsScroll(@NonNull RecyclerView recyclerView, int viewSize, int viewSizeOutOfBounds, int totalSize, long msSinceStartScroll) {
                return io.github.abdurazaaqmohammed.ui.common.util.ProgressiveEdgeScroller
                        .interpolateOutOfBoundsScroll(viewSize, viewSizeOutOfBounds, totalSize, msSinceStartScroll);
            }

            @Override
            public void onSelectedChanged(RecyclerView.ViewHolder viewHolder, int actionState) {
                super.onSelectedChanged(viewHolder, actionState);
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && viewHolder != null) {
                    Haptics.perform(viewHolder.itemView, Haptics.Event.LONG_PRESS);
                    viewHolder.itemView.setElevation(8f * density);
                }
            }

            @Override
            public void clearView(@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder viewHolder) {
                super.clearView(rv, viewHolder);
                viewHolder.itemView.setElevation(0f);
                persistBookmarkOrder(controller);
                if ("bookmarks".equals(controller.key)) {
                    BookmarksController.this.bookmarks = controller.items;
                }
                host.refreshSidebarAsync(host.getSidebarSectionOrder());
            }
        });
        helper.attachToRecyclerView(controller.recyclerView);
        controller.touchHelper = helper;
    }
    /**
     * Builds lists, tabs, pager and batch-bar wiring. Called from onCreate
     * with the history page (owned by MainActivity for navigation refresh).
     */
    public void setup(ListView historyList) {
        this.historyList = historyList;
        RecyclerView list = this.bookmarksList = createBookmarkRecyclerView();
        mainBookmarkController = new BookmarkListController("bookmarks", list, getBookmarks());
        bookmarksAdapter = mainBookmarkController.adapter;
        list.setAdapter(bookmarksAdapter);
        attachBookmarkTouchHelper(mainBookmarkController);

        ensureBookmarkMeta();
        bookmarksTabs = host.findViewById(R.id.bookmarksTabs);
        bookmarksPager = host.findViewById(R.id.bookmarksPager);
        View pagerHost = host.findViewById(R.id.bookmarksPagerHost);
        if (pagerHost instanceof DirectionLockSwipeLayout lock) lock.bindPager(bookmarksPager);
        View pagerInternal = bookmarksPager.getChildAt(0);
        if (pagerInternal != null) {
            pagerInternal.setNestedScrollingEnabled(false);
        }
        bookmarksPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                updateActivePageNestedScrolling(position);
            }
        });
        rebuildBookmarksPager();
        if (bookmarksTabs instanceof io.github.abdurazaaqmohammed.ui.common.views.DraggableTabLayout draggableTabs) {
            draggableTabs.setMinDragIndex(0);
            draggableTabs.setOnTabMoveListener(this::moveBookmarkTab);
        }
        bookmarksTabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                appSettings().putInt("bookmarks_last_tab", tab.getPosition());
                if (batchController != null) exitBookmarkBatchMode();
                exitHistoryBatchModeIfActive();
                exitOrganizeModeIfActive();
                updateReorderButtonForTab(tab.getPosition());
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });

        host.findViewById(R.id.bookmarksReorderButton).setOnClickListener(v -> toggleOrganizeMode());
        host.findViewById(R.id.bookmarksMenuButton).setOnClickListener(this::showBookmarksBarMenu);
        host.findViewById(R.id.bookmarksCloseButton).setOnClickListener(v -> host.closeBookmarksDrawer());
        host.findViewById(R.id.batchCopy).setOnClickListener(v -> batchCopyOrMove(true));
        host.findViewById(R.id.batchMove).setOnClickListener(v -> batchCopyOrMove(false));
        host.findViewById(R.id.batchDelete).setOnClickListener(v -> batchDeleteSelected());
        host.findViewById(R.id.batchCancel).setOnClickListener(v -> exitBookmarkBatchMode());
        applyBookmarksBarHeight(appSettings().getInt("bookmarks_bar_pct", 35));
        updateReorderButtonForTab(bookmarksTabs != null ? bookmarksTabs.getSelectedTabPosition() : 0);
    }
    public void setDrawerVisible(boolean visible) {
        drawerVisible = visible;
        if (mainBookmarkController != null) {
            mainBookmarkController.adapter.setMarqueeActive(visible, mainBookmarkController.recyclerView);
        }
        for (BookmarkListController ctrl : groupControllers.values()) {
            ctrl.adapter.setMarqueeActive(visible, ctrl.recyclerView);
        }
    }
    public ArrayList<File> getBookmarks() {
        if (bookmarks == null) {
            bookmarks = store.loadBookmarks();
        }
        return bookmarks;
    }
    public List<String> bookmarkGroups() {
        return bookmarkGroups;
    }
    public Map<String, String> bookmarkLabels() {
        return bookmarkLabels;
    }
    public ArrayList<File> groupBookmarks(String group) {
        return store.loadGroup(group);
    }
    public void addBookmark(File toBookmark) {
        ensureBookmarkMeta();
        if (appSettings().getBoolean("ask_bookmark_tab", false)) {
            showBookmarkTargetDialog(toBookmark);
            return;
        }
        addBookmarkToTab(lastBookmarkTargetTab(), toBookmark);
    }
    private int lastBookmarkTargetTab() {
        int saved = store.lastTabIndex(bookmarkGroups.size());
        String token = tabTokenAt(saved);
        if (token == null || TAB_HISTORY.equals(token)) {
            int bookmarksTab = tabIndexOf(TAB_BOOKMARKS);
            return bookmarksTab >= 0 ? bookmarksTab : 0;
        }
        return saved;
    }
    private void addBookmarkToTab(int tabIndex, File file) {
        File resolved = SafFs.wrap(file);
        String group = groupForTab(tabIndex);
        if (group != null) {
            List<File> items = store.loadGroup(group);
            items.add(resolved);
            store.saveGroup(group, items);
            refreshGroupList(group);
        } else {
            getBookmarks().add(resolved);
            store.saveBookmarks(getBookmarks());
            if (bookmarksAdapter != null) bookmarksAdapter.notifyDataSetChanged();
        }
        host.refreshSidebarAsync(host.getSidebarSectionOrder());
        MpFeedback.show(host.hostContext(), host.rss().getString(R.string.added_to_bookmarks, SafFile.displayPathOf(resolved)), host.findViewById(R.id.bottomBar));
    }

    private void showBookmarkTargetDialog(File file) {
        List<String> targets = new ArrayList<>();
        List<Integer> indices = new ArrayList<>();
        for (int i = 0; i < tabOrder.size(); i++) {
            String token = tabOrder.get(i);
            if (TAB_BOOKMARKS.equals(token)) {
                targets.add(host.rss().getString(R.string.bookmarks));
                indices.add(i);
            } else if (token.startsWith(TAB_GROUP_PREFIX)) {
                targets.add(token.substring(TAB_GROUP_PREFIX.length()));
                indices.add(i);
            }
        }
        int[] selected = {0};
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host.hostContext());
        builder
                .setTitle(host.rss().getString(R.string.bookmarks))
                .setSingleChoiceItems(targets.toArray(new String[0]), 0, (d, w) -> selected[0] = w)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    if (selected[0] >= 0 && selected[0] < indices.size()) {
                        addBookmarkToTab(indices.get(selected[0]), file);
                    }
                });
        DialogUtil.showStyled(builder);
    }

    private void refreshGroupList(String group) {
        BookmarkListController controller = groupControllers.get(group);
        if (controller != null) {
            controller.items.clear();
            controller.items.addAll(store.loadGroup(group));
            controller.adapter.notifyDataSetChanged();
        }
        host.refreshSidebarAsync(host.getSidebarSectionOrder());
    }

    private void rebuildBookmarksPager() {
        exitOrganizeModeIfActive();
        groupControllers.clear();
        pagerPages.clear();
        List<String> titles = new ArrayList<>();
        for (String token : tabOrder) {
            if (TAB_BOOKMARKS.equals(token)) {
                pagerPages.add(bookmarksList);
                titles.add(host.rss().getString(R.string.bookmarks));
            } else if (TAB_HISTORY.equals(token)) {
                pagerPages.add(historyList);
                titles.add(host.rss().getString(R.string.history));
            } else if (token.startsWith(TAB_GROUP_PREFIX)) {
                String group = token.substring(TAB_GROUP_PREFIX.length());
                pagerPages.add(createGroupListView(group));
                titles.add(group);
            }
        }

        bookmarksPager.setAdapter(new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View page = pagerPages.get(viewType);
                if (page.getParent() instanceof ViewGroup oldParent) {
                    oldParent.removeView(page);
                }
                return new RecyclerView.ViewHolder(page) {
                };
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            }

            @Override
            public int getItemCount() {
                return pagerPages.size();
            }

            @Override
            public int getItemViewType(int position) {
                return position;
            }
        });
        bookmarksPager.setOffscreenPageLimit(pagerPages.size());
        ViewPagers.reduceDragSensitivity(bookmarksPager);

        bookmarksTabs.removeAllTabs();
        if (bookmarksMediator != null) bookmarksMediator.detach();
        bookmarksMediator = new TabLayoutMediator(bookmarksTabs, bookmarksPager,
                (tab, position) -> tab.setText(titles.get(position)));
        bookmarksMediator.attach();

        int lastTab = appSettings().getInt("bookmarks_last_tab", 0);
        if (bookmarksTabs.getTabAt(lastTab) != null) bookmarksTabs.getTabAt(lastTab).select();
        int selectedTab = bookmarksTabs != null ? bookmarksTabs.getSelectedTabPosition() : 0;
        updateReorderButtonForTab(selectedTab);
        updateActivePageNestedScrolling(selectedTab);
        bookmarksPager.post(() -> updateActivePageNestedScrolling(bookmarksPager.getCurrentItem()));
    }

    public void refreshActivePageNestedScrolling() {
        if (bookmarksPager != null) {
            updateActivePageNestedScrolling(bookmarksPager.getCurrentItem());
        }
    }

    private void updateActivePageNestedScrolling(int activePosition) {
        for (int i = 0; i < pagerPages.size(); i++) {
            View page = pagerPages.get(i);
            if (page != null) {
                page.setNestedScrollingEnabled(i == activePosition);
            }
        }
        View drawer = host.findViewById(R.id.bookmarks_drawer);
        if (drawer != null) {
            drawer.requestLayout();
        }
    }

    private RecyclerView createGroupListView(String group) {
        RecyclerView rv = createBookmarkRecyclerView();
        BookmarkListController controller = new BookmarkListController(group, rv, store.loadGroup(group));
        controller.adapter.setMarqueeActive(drawerVisible, rv);
        groupControllers.put(group, controller);
        rv.setAdapter(controller.adapter);
        attachBookmarkTouchHelper(controller);
        return rv;
    }

    public boolean handleHistoryItemClick(int position) {
        if (!historyBatchMode) return false;
        Haptics.perform(historyList, Haptics.Event.SELECTION);
        if (!historySelected.remove(position)) historySelected.add(position);
        refreshHistorySelection();
        return true;
    }

    public boolean handleHistoryItemLongClick(int position, View anchor) {
        if (historyBatchMode) return handleHistoryItemClick(position);
        showHistoryItemMenu(position, anchor);
        return true;
    }

    /** Shows the long-press menu for one history item. */
    public void showHistoryItemMenu(int position, View anchor) {
        HistoryAdapter adapter = historyAdapter();
        if (adapter == null) return;
        NavigationHistoryEntry entry = adapter.getItem(position);
        if (entry == null) return;
        Haptics.perform(anchor, Haptics.Event.LONG_PRESS);
        PopupMenus.show(anchor, menu -> {
            menu.add(0, 1, 0, R.string.delete).setIcon(R.drawable.baseline_delete_24);
            menu.add(0, 2, 1, R.string.history_batch_delete).setIcon(R.drawable.baseline_select_all_24);
            menu.add(0, 3, 2, R.string.menu_add_bookmark).setIcon(R.drawable.baseline_bookmark_24);
            menu.add(0, 4, 3, R.string.plugin_create_shortcut).setIcon(R.drawable.baseline_open_in_new_24);
        }, item -> {
            if (position >= adapter.getCount()) return false;
            Haptics.perform(anchor, Haptics.Event.ACTION);
            switch (item.getItemId()) {
                case 1 -> deleteHistoryItem(position);
                case 2 -> enterHistoryBatchMode();
                case 3 -> addBookmark(entry.file());
                case 4 -> createHistoryShortcut(entry);
                default -> { return false; }
            }
            return true;
        });
    }

    private HistoryAdapter historyAdapter() {
        if (historyList == null) return null;
        return historyList.getAdapter() instanceof HistoryAdapter adapter ? adapter : null;
    }

    private void refreshHistorySelection() {
        HistoryAdapter adapter = historyAdapter();
        if (adapter == null) return;
        adapter.setBatchSelection(historyBatchMode, historySelected);
        adapter.notifyDataSetChanged();
    }

    private void deleteHistoryItem(int position) {
        PaneNavigationController navigation = host.getNavigation();
        if (navigation == null) return;
        boolean pane1 = host.shownPane() == 1;
        if (!navigation.removeHistoryEntry(pane1, position)) return;
        if (historyBatchMode) exitHistoryBatchMode();
        else refreshHistorySelection();
        MpFeedback.show(host.hostContext(), host.hostContext().getString(R.string.history_item_deleted),
                host.findViewById(R.id.bottomBar));
    }

    private void createHistoryShortcut(NavigationHistoryEntry entry) {
        File file = entry.file();
        if (file == null) return;
        host.showBookmarkShortcutDialog(file, historyEntryLabel(entry));
    }

    private static String historyEntryLabel(NavigationHistoryEntry entry) {
        File file = entry.file();
        String name = file == null ? "" : file.getName();
        if (entry.isZip() && !TextUtils.isEmpty(entry.zipPath())) {
            String inner = new File(entry.zipPath()).getName();
            if (!TextUtils.isEmpty(inner)) return inner + " (" + name + ")";
        }
        return name;
    }

    public boolean isHistoryBatchMode() {
        return historyBatchMode;
    }

    private void enterHistoryBatchMode() {
        if (batchController != null) exitBookmarkBatchMode();
        exitOrganizeModeIfActive();
        historyBatchMode = true;
        historySelected.clear();
        refreshHistorySelection();
        View bar = host.findViewById(R.id.bookmarksBatchBar);
        if (bar != null) bar.setVisibility(View.VISIBLE);
        host.findViewById(R.id.batchCopy).setVisibility(View.GONE);
        host.findViewById(R.id.batchMove).setVisibility(View.GONE);
    }

    private void exitHistoryBatchMode() {
        if (!historyBatchMode) return;
        historyBatchMode = false;
        historySelected.clear();
        refreshHistorySelection();
        View bar = host.findViewById(R.id.bookmarksBatchBar);
        if (bar != null) bar.setVisibility(View.GONE);
        showBookmarkBatchActions();
    }

    public void exitHistoryBatchModeIfActive() {
        exitHistoryBatchMode();
    }

    private void showBookmarkBatchActions() {
        host.findViewById(R.id.batchCopy).setVisibility(View.VISIBLE);
        host.findViewById(R.id.batchMove).setVisibility(View.VISIBLE);
    }

    private void showBookmarksBarMenu(View anchor) {
        int tabIndex = selectedTabIndex();
        if (isHistoryTab(tabIndex)) {
            PopupMenus.show(anchor, menu -> {
                menu.add(0, 1, 0, R.string.clear_history)
                        .setIcon(R.drawable.baseline_delete_24);
                menu.add(0, 2, 1, R.string.history_settings)
                        .setIcon(R.drawable.baseline_settings_24);
            }, item -> {
                switch (item.getItemId()) {
                    case 1 -> showClearHistoryDialog();
                    case 2 -> showHistorySettingsDialog();
                    default -> { return false; }
                }
                return true;
            });
            return;
        }
        String currentGroup = groupForTab(tabIndex);
        PopupMenus.show(anchor, menu -> {
            menu.add(0, 1, 0, R.string.add_group).setIcon(R.drawable.add_24px);
            menu.add(0, 2, 1, R.string.adjust_height);
            if (currentGroup != null) {
                menu.add(0, 3, 2, R.string.delete_group).setIcon(R.drawable.baseline_delete_24);
            }
        }, item -> {
            switch (item.getItemId()) {
                case 1 -> showAddGroupDialog();
                case 2 -> showAdjustHeightDialog();
                case 3 -> {
                    if (currentGroup != null) confirmDeleteGroup(currentGroup);
                }
                default -> { return false; }
            }
            return true;
        });
    }

    private int selectedTabIndex() {
        TabLayout tabs = bookmarksTabs != null ? bookmarksTabs
                : host.findViewById(R.id.bookmarksTabs);
        if (tabs == null) return 0;
        return tabs.getSelectedTabPosition();
    }

    private boolean isHistoryTab(int tabIndex) {
        return TAB_HISTORY.equals(tabTokenAt(tabIndex));
    }

    private String tabTokenAt(int index) {
        return index >= 0 && index < tabOrder.size() ? tabOrder.get(index) : null;
    }

    private int tabIndexOf(String token) {
        return tabOrder.indexOf(token);
    }

    private String groupForTab(int tabIndex) {
        String token = tabTokenAt(tabIndex);
        if (token != null && token.startsWith(TAB_GROUP_PREFIX)) {
            return token.substring(TAB_GROUP_PREFIX.length());
        }
        return null;
    }

    private BookmarkListController controllerForTab(int tabIndex) {
        String token = tabTokenAt(tabIndex);
        if (TAB_BOOKMARKS.equals(token)) return mainBookmarkController;
        String group = groupForTab(tabIndex);
        return group != null ? groupControllers.get(group) : null;
    }

    private void moveBookmarkTab(int fromTab, int toTab) {
        if (fromTab < 0 || toTab < 0 || fromTab >= tabOrder.size()
                || toTab >= tabOrder.size() || fromTab == toTab) {
            return;
        }
        if (batchController != null) exitBookmarkBatchMode();
        String moved = tabOrder.remove(fromTab);
        tabOrder.add(toTab, moved);
        store.saveTabOrder(tabOrder);
        syncGroupOrderFromTabs();
        appSettings().putInt("bookmarks_last_tab", toTab);
        BottomBarShortcutCatalog.invalidateCache();
        rebuildBookmarksPager();
        bookmarksPager.post(() -> {
            if (bookmarksTabs.getTabAt(toTab) != null) bookmarksTabs.getTabAt(toTab).select();
        });
        host.refreshSidebarAsync(host.getSidebarSectionOrder());
    }

    private void showAddGroupDialog() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host.hostContext());
        Context dialogContext = builder.getContext();
        TextInputLayout inputField = MpFields.outlinedText(
                dialogContext, host.rss().getString(R.string.group_name), null, false);
        EditText input = inputField.getEditText();
        builder
            .setTitle(host.rss().getString(R.string.add_group))
            .setView(inputField)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                CharSequence nameCs = input.getText();
                String name = nameCs == null ? "" : nameCs.toString().trim();
                if (name.isEmpty()) {
                    MpFeedback.show(host.hostContext(), host.hostContext().getString(R.string.group_name_e), host.findViewById(R.id.bottomBar));
                    return;
                }
                if (bookmarkGroups.contains(name)) {
                    MpFeedback.show(host.hostContext(), host.hostContext().getString(R.string.group_already_exists), host.findViewById(R.id.bottomBar));
                    return;
                }
                bookmarkGroups.add(name);
                store.saveGroups(bookmarkGroups);
                tabOrder.add(TAB_GROUP_PREFIX + name);
                store.saveTabOrder(tabOrder);
                rebuildBookmarksPager();
                host.refreshSidebarAsync(host.getSidebarSectionOrder());

                bookmarksPager.post(() -> {
                    int tab = tabIndexOf(TAB_GROUP_PREFIX + name);
                    if (tab >= 0 && bookmarksTabs.getTabAt(tab) != null) {
                        bookmarksTabs.getTabAt(tab).select();
                    }
                });
            });
        DialogUtil.applyAppFont(DialogUtil.showStyled(builder));
    }

    private void confirmDeleteGroup(String group) {
        if (TextUtils.isEmpty(group) || !bookmarkGroups.contains(group)) return;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host.hostContext())
                .setTitle(R.string.delete_group)
                .setMessage(host.hostContext().getString(R.string.confirm_delete_group, group))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.delete, (d, w) -> deleteBookmarkGroup(group));
        DialogUtil.applyAppFont(DialogUtil.showStyled(builder));
    }

    private void deleteBookmarkGroup(String group) {
        if (TextUtils.isEmpty(group) || !bookmarkGroups.contains(group)) return;
        if (batchController != null) exitBookmarkBatchMode();
        exitOrganizeModeIfActive();

        List<File> removedItems = store.loadGroup(group);
        bookmarkGroups.remove(group);
        store.saveGroups(bookmarkGroups);
        tabOrder.remove(TAB_GROUP_PREFIX + group);
        store.saveTabOrder(tabOrder);
        store.deleteGroup(group);

        if (!removedItems.isEmpty() && !bookmarkLabels.isEmpty()) {
            Set<String> retainedPaths = new HashSet<>();
            for (File f : getBookmarks()) {
                if (f != null) retainedPaths.add(SafFs.wrap(f).getPath());
            }
            for (String other : bookmarkGroups) {
                for (File f : store.loadGroup(other)) {
                    if (f != null) retainedPaths.add(SafFs.wrap(f).getPath());
                }
            }
            boolean labelsChanged = false;
            for (File f : removedItems) {
                if (f == null) continue;
                String path = SafFs.wrap(f).getPath();
                if (!retainedPaths.contains(path) && bookmarkLabels.remove(path) != null) {
                    labelsChanged = true;
                }
            }
            if (labelsChanged) store.saveLabels(bookmarkLabels);
        }

        int targetTab = Math.max(0, tabIndexOf(TAB_BOOKMARKS));
        appSettings().putInt("bookmarks_last_tab", targetTab);
        BottomBarShortcutCatalog.invalidateCache();
        rebuildBookmarksPager();
        bookmarksPager.post(() -> {
            if (bookmarksTabs != null && bookmarksTabs.getTabAt(targetTab) != null) {
                bookmarksTabs.getTabAt(targetTab).select();
            }
        });
        host.refreshSidebarAsync(host.getSidebarSectionOrder());
        MpFeedback.show(host.hostContext(), host.hostContext().getString(R.string.group_deleted, group),
                host.findViewById(R.id.bottomBar));
    }


    private void showAdjustHeightDialog() {
        AppSettingsPrefsPort settings = appSettings();
        int currentPct = settings.getInt("bookmarks_bar_pct", 35);
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host.hostContext());
        Context dialogContext = builder.getContext();
        View view = BaseDialog.inflate(dialogContext, R.layout.dialog_adjust_height);
        TextInputEditText input = view.findViewById(R.id.heightInput);
        SeekBar seekBar = view.findViewById(R.id.heightSeekBar);
        input.setText(String.valueOf(currentPct));
        seekBar.setProgress(currentPct - 15);

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int pct = progress + 15;
                input.setText(String.valueOf(pct));
                input.setSelection(input.length());
                applyBookmarksBarHeight(pct); // live preview while scrolling
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });

        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                try {
                    int pct = Integer.parseInt(s.toString());
                    if (pct >= 15 && pct <= 90) {
                        seekBar.setProgress(pct - 15);
                        applyBookmarksBarHeight(pct);
                    }
                } catch (NumberFormatException ignored) {
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        builder
                .setTitle(host.hostContext().getString(R.string.adjust_height))
                .setView(KeyboardUtil.boundedScroll(dialogContext, view))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, which) -> {
                    try {
                        int pct = Math.max(15, Math.min(90, Integer.parseInt(input.getText().toString().trim())));
                        settings.putInt("bookmarks_bar_pct", pct);
                        applyBookmarksBarHeight(pct);
                    } catch (NumberFormatException ignored) {
                    }
                });
        // Cancel restores the saved height after any live preview
        builder.setOnDismissListener(d -> applyBookmarksBarHeight(settings.getInt("bookmarks_bar_pct", 35)));
        KeyboardUtil.resizeForIme(DialogUtil.showStyled(builder));
    }

    private boolean handleBookmarkListClick(BookmarkListController controller, int position) {
        if (batchController == controller) {
            Haptics.perform(controller.recyclerView, Haptics.Event.SELECTION);
            if (batchSelected.contains(position)) batchSelected.remove(position);
            else batchSelected.add(position);
            controller.adapter.notifyDataSetChanged();
            return true;
        }
        return false;
    }

    private void showBookmarkItemMenu(BookmarkListController controller, int position) {
        showBookmarkItemMenu(controller, position, controller.recyclerView);
    }

    public void showBookmarkMenu(String key, int index, View anchor) {
        BookmarkListController controller = key.equals("bookmarks")
                ? mainBookmarkController : groupControllers.get(key);
        if (controller == null) return;
        showBookmarkItemMenu(controller, index, anchor);
    }

    private void showBookmarkItemMenu(BookmarkListController controller, int position, View anchor) {
        if (position < 0 || position >= controller.items.size()) return;
        Haptics.perform(anchor, Haptics.Event.LONG_PRESS);
        File bookmark = controller.items.get(position);
        PopupMenus.show(anchor, menu -> {
            menu.add(0, 1, 0, R.string.edit_bookmark).setIcon(R.drawable.edit_24px);
            menu.add(0, 2, 1, R.string.move).setIcon(R.drawable.baseline_content_cut_24);
            menu.add(0, 3, 2, R.string.move_to_top).setIcon(R.drawable.ic_arrow_up_mt);
            menu.add(0, 4, 3, R.string.plugin_create_shortcut).setIcon(R.drawable.baseline_open_in_new_24);
            menu.add(0, 5, 4, R.string.delete).setIcon(R.drawable.baseline_delete_24);
            menu.add(0, 6, 5, R.string.batch_operations).setIcon(R.drawable.baseline_select_all_24);
            if (bookmark.isDirectory()) menu.add(0, 7, 6,
                    ServiceLocator.get().folderPins().isPinned(bookmark) ? R.string.unpin_folder : R.string.pin_folder).setIcon(R.drawable.keep_24px);
        }, item -> {
            if (position >= controller.items.size()) return false;
            Haptics.perform(anchor, Haptics.Event.ACTION);
            switch (item.getItemId()) {
                case 1 -> showEditBookmarkDialog(controller, position);
                case 2 -> showMoveBookmarkDialog(controller, position);
                case 3 -> moveBookmarkToTop(controller, position);
                case 4 -> host.showBookmarkShortcutDialog(bookmark, controller.labelOf(bookmark));
                case 5 -> confirmDeleteBookmark(controller, position);
                case 6 -> enterBookmarkBatchMode(controller);
                case 7 -> {
                    FolderPinsPort pins = ServiceLocator.get().folderPins();
                    pins.set(List.of(bookmark), !pins.isPinned(bookmark));
                    host.refreshAllPanes(); }                default -> { return false; }
            }
            return true;
        });
    }

    private void moveBookmarkToTop(BookmarkListController controller, int position) {
        if (position <= 0 || position >= controller.items.size()) return;
        controller.items.add(0, controller.items.remove(position));
        persistBookmarkOrder(controller);
        controller.adapter.notifyDataSetChanged();
        controller.recyclerView.scrollToPosition(0);
        host.refreshSidebarAsync(host.getSidebarSectionOrder());
    }

    private void showEditBookmarkDialog(BookmarkListController controller, int position) {
        File file = SafFs.wrap(controller.items.get(position));
        String initialDisplayPath = SafFile.displayPathOf(file);
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host.hostContext());
        View view = BaseDialog.inflate(builder.getContext(), R.layout.dialog_edit_bookmark);
        TextInputEditText nameInput = view.findViewById(R.id.bookmarkNameInput);
        TextInputEditText pathInput = view.findViewById(R.id.bookmarkPathInput);
        nameInput.setText(controller.labelOf(file));
        pathInput.setText(initialDisplayPath);
        builder
                .setTitle(host.rss().getString(R.string.edit_bookmark))
                .setView(KeyboardUtil.boundedScroll(builder.getContext(), view))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String newName = nameInput.getText().toString().trim();
                    String enteredPath = pathInput.getText().toString().trim();
                    File finalFile = (enteredPath.isEmpty()
                            || enteredPath.equals(initialDisplayPath)
                            || enteredPath.equals(file.getPath()))
                            ? file : SafFs.wrap(PathCaseResolver.resolve(enteredPath));
                    if (!finalFile.getPath().equals(file.getPath())) {
                        bookmarkLabels.remove(file.getPath());
                    }
                    controller.items.set(position, finalFile);
                    if (!newName.isEmpty() && !newName.equals(finalFile.getName()))
                        bookmarkLabels.put(finalFile.getPath(), newName);
                    else
                        bookmarkLabels.remove(finalFile.getPath());
                    store.saveLabels(bookmarkLabels);
                    persistBookmarkOrder(controller);
                    controller.adapter.notifyDataSetChanged();
                    host.refreshSidebarAsync(host.getSidebarSectionOrder());
                });
        KeyboardUtil.resizeForIme(DialogUtil.showStyled(builder));
    }

    private void showMoveBookmarkDialog(BookmarkListController controller, int position) {
        List<String> targets = bookmarkTargetTabs(controller);
        if (targets.isEmpty()) {
            MpFeedback.show(host.hostContext(), host.hostContext().getString(R.string.no_other_groups), host.findViewById(R.id.bottomBar));
            return;
        }
        List<Integer> indices = bookmarkTargetIndices(controller);
        int[] selected = {0};
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host.hostContext());
        builder
                .setTitle(host.rss().getString(R.string.move))
                .setSingleChoiceItems(targets.toArray(new String[0]), 0, (d, w) -> selected[0] = w)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    File file = controller.items.remove(position);
                    addBookmarkToTab(indices.get(selected[0]), file);
                    persistBookmarkOrder(controller);
                    controller.adapter.notifyDataSetChanged();
                });
        DialogUtil.showStyled(builder);
    }

    private List<String> bookmarkTargetTabs(BookmarkListController source) {
        List<String> targets = new ArrayList<>();
        for (String token : tabOrder) {
            if (TAB_BOOKMARKS.equals(token)) {
                if (!"bookmarks".equals(source.key)) {
                    targets.add(host.rss().getString(R.string.bookmarks));
                }
            } else if (token.startsWith(TAB_GROUP_PREFIX)) {
                String group = token.substring(TAB_GROUP_PREFIX.length());
                if (!group.equals(source.key)) targets.add(group);
            }
        }
        return targets;
    }

    private List<Integer> bookmarkTargetIndices(BookmarkListController source) {
        List<Integer> indices = new ArrayList<>();
        for (int i = 0; i < tabOrder.size(); i++) {
            String token = tabOrder.get(i);
            if (TAB_BOOKMARKS.equals(token)) {
                if (!"bookmarks".equals(source.key)) indices.add(i);
            } else if (token.startsWith(TAB_GROUP_PREFIX)) {
                String group = token.substring(TAB_GROUP_PREFIX.length());
                if (!group.equals(source.key)) indices.add(i);
            }
        }
        return indices;
    }

    private void confirmDeleteBookmark(BookmarkListController controller, int position) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host.hostContext());
        builder
                .setMessage(host.rss().getString(R.string.confirm_delete_bookmark, controller.items.get(position)))
                .setTitle(R.string.warning)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(host.rss().getString(R.string.delete), (dialog, which) -> {
                    File removed = controller.items.remove(position);
                    bookmarkLabels.remove(removed.getPath());
                    store.saveLabels(bookmarkLabels);
                    persistBookmarkOrder(controller);
                    controller.adapter.notifyDataSetChanged();
                    if (controller.items.isEmpty() && controller.isOrganizeMode()) {
                        exitOrganizeModeIfActive();
                    }
                    host.refreshSidebarAsync(host.getSidebarSectionOrder());
                });
        DialogUtil.showStyled(builder);
    }

    private void showClearHistoryDialog() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host.hostContext());
        builder
                .setMessage(host.hostContext().getString(R.string.clear_history_confirm))
                .setTitle(R.string.history)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(host.hostContext().getString(R.string.clear_history), (dialog, which) -> {
                    if (clearNavigationHistory()) {
                        MpFeedback.show(host.hostContext(), host.hostContext().getString(R.string.history_cleared),
                                host.findViewById(R.id.bottomBar));
                    }
                });
        DialogUtil.applyAppFont(DialogUtil.showStyled(builder));
    }

    private boolean clearNavigationHistory() {
        PaneNavigationController navigation = host.getNavigation();
        if (navigation == null) return false;
        navigation.clearAllHistory();
        return true;
    }

    private void showHistorySettingsDialog() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host.hostContext());
        Context dialogContext = builder.getContext();
        LinearLayout content = new LinearLayout(dialogContext);
        content.setOrientation(LinearLayout.VERTICAL);
        float density = dialogContext.getResources().getDisplayMetrics().density;
        int padH = Math.round(16 * density);
        int padV = Math.round(8 * density);
        content.setPadding(padH, padV, padH, padV);

        TextInputLayout maxField = MpFields.outlinedText(dialogContext,
                host.hostContext().getString(R.string.history_max_items), null, false);
        EditText maxInput = maxField.getEditText();
        TextInputLayout daysField = MpFields.outlinedText(dialogContext,
                host.hostContext().getString(R.string.history_retention_days), null, false);
        EditText daysInput = daysField.getEditText();
        if (maxInput != null) {
            maxInput.setInputType(InputType.TYPE_CLASS_NUMBER);
            maxInput.setText(String.valueOf(NavigationHistoryStore.getMaxItems(host.hostContext())));
            maxInput.setSelection(maxInput.length());
        }
        if (daysInput != null) {
            daysInput.setInputType(InputType.TYPE_CLASS_NUMBER);
            daysInput.setText(String.valueOf(NavigationHistoryStore.getRetentionDays(host.hostContext())));
            daysInput.setSelection(daysInput.length());
        }
        content.addView(maxField);
        content.addView(daysField);

        builder
                .setTitle(host.hostContext().getString(R.string.history_settings))
                .setView(KeyboardUtil.boundedScroll(dialogContext, content))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, null);
        var dialog = builder.create();
        KeyboardUtil.resizeForIme(dialog);
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        DialogUtil.applyAppFont(dialog);
        // Keep the dialog open on invalid input.
        // The field error then stays visible to the user.
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
            MpFields.setError(maxField, null);
            MpFields.setError(daysField, null);
            Integer maxItems = parseHistoryInt(maxInput, maxField);
            Integer retentionDays = parseHistoryInt(daysInput, daysField);
            if (maxItems == null || retentionDays == null) return;
            defaultStore().edit()
                    .putInt(NavigationHistoryStore.PREF_KEY_MAX_ITEMS,
                            NavigationHistoryStore.clampMaxItems(maxItems))
                    .putInt(NavigationHistoryStore.PREF_KEY_RETENTION_DAYS,
                            NavigationHistoryStore.clampRetentionDays(retentionDays))
                    .apply();
            PaneNavigationController navigation = host.getNavigation();
            if (navigation != null) navigation.applyHistoryLimits();
            MpFeedback.show(host.hostContext(), host.hostContext().getString(R.string.saved),
                    host.findViewById(R.id.bottomBar));
            dialog.dismiss();
        });
    }

    private Integer parseHistoryInt(EditText input, TextInputLayout field) {
        try {
            String text = input == null || input.getText() == null ? "" : input.getText().toString().trim();
            return Integer.valueOf(text);
        } catch (NumberFormatException e) {
            MpFields.setError(field, host.hostContext().getString(R.string.invalid_values));
            return null;
        }
    }

    private void enterBookmarkBatchMode(BookmarkListController controller) {
        if (historyBatchMode) exitHistoryBatchMode();
        batchController = controller;
        batchSelected.clear();
        controller.adapter.notifyDataSetChanged();
        showBookmarkBatchActions();
        host.findViewById(R.id.bookmarksBatchBar).setVisibility(View.VISIBLE);
    }

    private void exitBookmarkBatchMode() {
        BookmarkListController controller = batchController;
        batchController = null;
        batchSelected.clear();
        if (controller != null) controller.adapter.notifyDataSetChanged();
        host.findViewById(R.id.bookmarksBatchBar).setVisibility(View.GONE);
        showBookmarkBatchActions();
    }

    private void batchDeleteSelected() {
        if (historyBatchMode) {
            confirmDeleteSelectedHistory();
            return;
        }
        BookmarkListController source = batchController;
        if (source == null || batchSelected.isEmpty()) return;
        List<Integer> positions = new ArrayList<>(batchSelected);
        positions.sort(Collections.reverseOrder());
        for (int position : positions) {
            File removed = source.items.remove(position);
            bookmarkLabels.remove(removed.getPath());
        }
         store.saveLabels(bookmarkLabels);
         persistBookmarkOrder(source);
         source.adapter.notifyDataSetChanged();
         host.refreshSidebarAsync(host.getSidebarSectionOrder());
         exitBookmarkBatchMode();
    }

    private void confirmDeleteSelectedHistory() {
        if (historySelected.isEmpty()) return;
        int count = historySelected.size();
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host.hostContext())
                .setTitle(R.string.delete)
                .setMessage(host.hostContext().getString(R.string.confirm_delete_history_items, count))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, which) -> {
                    PaneNavigationController navigation = host.getNavigation();
                    Set<Integer> selected = new HashSet<>(historySelected);
                    int removed = navigation == null ? 0
                            : navigation.removeHistoryEntries(host.shownPane() == 1, selected);
                    exitHistoryBatchMode();
                    if (removed > 0) {
                        MpFeedback.show(host.hostContext(), host.hostContext().getString(R.string.history_items_deleted, removed),
                                host.findViewById(R.id.bottomBar));
                    }
                });
        DialogUtil.applyAppFont(DialogUtil.showStyled(builder));
    }

    private void batchCopyOrMove(boolean copy) {
        BookmarkListController source = batchController;
        if (source == null || batchSelected.isEmpty()) return;
        List<String> targets = bookmarkTargetTabs(source);
        List<Integer> indices = bookmarkTargetIndices(source);
        if (targets.isEmpty()) {
            MpFeedback.show(host.hostContext(), host.hostContext().getString(R.string.no_other_groups), host.findViewById(R.id.bottomBar));
            return;
        }
        List<Integer> positions = new ArrayList<>(batchSelected);
        Collections.sort(positions);
        int[] selected = {0};
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host.hostContext());
        builder
                .setTitle(copy ? host.rss().getString(android.R.string.copy) : host.rss().getString(R.string.move))
                .setSingleChoiceItems(targets.toArray(new String[0]), 0, (d, w) -> selected[0] = w)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    int targetIndex = indices.get(selected[0]);
                    for (int position : positions) {
                        File file = source.items.get(position);
                        addBookmarkToTab(targetIndex, file); // labels are path-keyed, so they follow automatically
                    }
                    if (!copy) {
                        for (int p = positions.size() - 1; p >= 0; p--) source.items.remove((int) positions.get(p));
                        persistBookmarkOrder(source);
                    }
                    source.adapter.notifyDataSetChanged();
                    exitBookmarkBatchMode();
                });
        DialogUtil.showStyled(builder);
    }

    private void toggleOrganizeMode() {
        if (organizeMode) {
            exitOrganizeModeIfActive();
            return;
        }
        int currentTab = bookmarksTabs != null ? bookmarksTabs.getSelectedTabPosition() : 0;
        BookmarkListController controller = controllerForTab(currentTab);
        if (controller == null || controller.items.isEmpty()) {
            MpFeedback.show(host.hostContext(), host.rss().getString(R.string.cannot_open_item), host.findViewById(R.id.bottomBar));
            return;
        }
        if (batchController != null) exitBookmarkBatchMode();
        organizeMode = true;
        activeOrganizeController = controller;
        if (bookmarksPager != null) bookmarksPager.setUserInputEnabled(false);
        host.setBookmarksDrawerDraggable(false);
        updateReorderButtonUi();
        controller.adapter.notifyDataSetChanged();
    }

    public void exitOrganizeModeIfActive() {
        if (!organizeMode) return;
        BookmarkListController prev = activeOrganizeController;
        organizeMode = false;
        activeOrganizeController = null;
        if (bookmarksPager != null) bookmarksPager.setUserInputEnabled(true);
        host.setBookmarksDrawerDraggable(true);
        updateReorderButtonUi();
        if (prev != null) prev.adapter.notifyDataSetChanged();
    }

    private void updateReorderButtonForTab(int tabPosition) {
        ImageButton btn = host.findViewById(R.id.bookmarksReorderButton);
        if (btn != null) {
            btn.setVisibility(isHistoryTab(tabPosition) ? View.GONE : View.VISIBLE);
        }
        updateReorderButtonUi();
    }

    private void updateReorderButtonUi() {
        ImageButton btn = host.findViewById(R.id.bookmarksReorderButton);
        if (btn == null) return;
        btn.setImageResource(organizeMode ? R.drawable.baseline_check_circle_24 : R.drawable.edit_24px);
        btn.setContentDescription(host.hostContext().getString(
                organizeMode ? R.string.done_organizing_sidebar : R.string.reorder_bookmarks));
    }

    private void persistBookmarkOrder(BookmarkListController controller) {
        if (controller.key.equals("bookmarks")) {
            store.saveBookmarks(controller.items);
        } else {
            store.saveGroup(controller.key, controller.items);
        }
        BottomBarShortcutCatalog.invalidateCache();
    }

    private void loadBookmarkLabels() {
        bookmarkLabels.clear();
        bookmarkLabels.putAll(store.loadLabels());
    }

    /**
     * Loads group/label metadata without building drawer views. Idempotent
     * and cheap (two tiny Gson reads): used by the post-paint sidebar preload
     * so labels/groups are correct even if no drawer was ever opened.
     */
    public void ensureBookmarkMeta() {
        if (metaLoaded) return;
        metaLoaded = true;
        try {
            loadBookmarkGroups();
        } catch (Exception ignored) {
        }
        try {
            loadBookmarkLabels();
        } catch (Exception ignored) {
        }
    }

    private void applyBookmarksBarHeight(int percent) {
        View drawer = host.findViewById(R.id.bookmarks_drawer);
        drawer.getLayoutParams().height = (int) (host.hostContext().getResources().getDisplayMetrics().heightPixels * (percent / 100.0));
        drawer.requestLayout();
    }

    private void loadBookmarkGroups() {
        bookmarkGroups.clear();
        bookmarkGroups.addAll(store.loadGroups());
        loadTabOrder();
        syncGroupOrderFromTabs();
    }

    private void loadTabOrder() {
        tabOrder.clear();
        List<String> saved = store.loadTabOrder();
        Set<String> valid = new HashSet<>();
        valid.add(TAB_BOOKMARKS);
        valid.add(TAB_HISTORY);
        for (String group : bookmarkGroups) valid.add(TAB_GROUP_PREFIX + group);
        for (String token : saved) {
            if (token != null && valid.remove(token)) tabOrder.add(token);
        }
        List<String> defaults = new ArrayList<>();
        defaults.add(TAB_BOOKMARKS);
        defaults.add(TAB_HISTORY);
        for (String group : bookmarkGroups) defaults.add(TAB_GROUP_PREFIX + group);
        for (String token : defaults) {
            if (!tabOrder.contains(token)) tabOrder.add(token);
        }
        if (!tabOrder.equals(saved)) store.saveTabOrder(tabOrder);
    }

    private void syncGroupOrderFromTabs() {
        List<String> ordered = new ArrayList<>();
        for (String token : tabOrder) {
            if (token.startsWith(TAB_GROUP_PREFIX)) {
                String group = token.substring(TAB_GROUP_PREFIX.length());
                if (bookmarkGroups.contains(group)) ordered.add(group);
            }
        }
        for (String group : bookmarkGroups) {
            if (!ordered.contains(group)) ordered.add(group);
        }
        if (ordered.equals(bookmarkGroups)) return;
        bookmarkGroups.clear();
        bookmarkGroups.addAll(ordered);
        store.saveGroups(bookmarkGroups);
    }

    public int findBookmarkIndex(String key, String path) {
        BookmarkListController controller = key.equals("bookmarks")
                ? mainBookmarkController : groupControllers.get(key);
        if (controller == null) return -1;
        for (int i = 0; i < controller.items.size(); i++) {
            if (path.equals(controller.items.get(i).getPath())) return i;
        }
        return -1;
    }

    public void moveBookmark(String key, String fromPath, String toPath) {
        BookmarkListController controller = key.equals("bookmarks")
                ? mainBookmarkController : groupControllers.get(key);
        if (controller == null) return;
        int from = -1;
        int to = -1;
        for (int i = 0; i < controller.items.size(); i++) {
            if (fromPath.equals(controller.items.get(i).getPath())) from = i;
            if (toPath.equals(controller.items.get(i).getPath())) to = i;
        }
        if (from < 0 || to < 0 || from == to) return;
        File file = controller.items.remove(from);
        if (to > from) to--;
        controller.items.add(to, file);
        persistBookmarkOrder(controller);
        controller.adapter.notifyDataSetChanged();
    }

    /** Persists a full reordered bookmark list (for in-place sidebar drag). */
    public void saveBookmarkOrder(String key, List<File> ordered) {
        if (ordered == null) return;
        BookmarkListController controller = key.equals("bookmarks")
                ? mainBookmarkController : groupControllers.get(key);
        if (controller != null) {
            controller.items.clear();
            controller.items.addAll(ordered);
            persistBookmarkOrder(controller);
            if ("bookmarks".equals(key)) this.bookmarks = controller.items;
            controller.adapter.notifyDataSetChanged();
        } else if ("bookmarks".equals(key)) {
            this.bookmarks = new ArrayList<>(ordered);
            store.saveBookmarks(ordered);
        } else {
            store.saveGroup(key, ordered);
        }
    }
}

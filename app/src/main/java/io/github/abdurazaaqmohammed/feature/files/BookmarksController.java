package io.github.abdurazaaqmohammed.feature.files;


import io.github.abdurazaaqmohammed.data.prefs.FolderPins;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.PopupMenu;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.main.BookmarksAdapter;
import io.github.abdurazaaqmohammed.ui.main.FileIconSpec;
import io.github.abdurazaaqmohammed.ui.common.util.ViewPagers;
import io.github.abdurazaaqmohammed.data.prefs.BookmarkStore;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.codehasan.colorpicker.extensions.Extensions;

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
 * Extracted from MainActivity. Persistence lives in data.prefs.BookmarkStore.
 */
public class BookmarksController {

    private final MainActivity activity;
    private final BookmarkStore store;

    private ArrayList<File> bookmarks;
    private final List<String> bookmarkGroups = new ArrayList<>();
    private View.OnTouchListener bookmarksSwipeDownCloseListener;
    private final Map<String, String> bookmarkLabels = new HashMap<>();
    private BookmarkListController mainBookmarkController;
    private final Map<String, BookmarkListController> groupControllers = new LinkedHashMap<>();
    private BookmarkListController batchController;
    private final Set<Integer> batchSelected = new HashSet<>();

    private BookmarksAdapter bookmarksAdapter;
    private TabLayout bookmarksTabs;
    private ViewPager2 bookmarksPager;
    private TabLayoutMediator bookmarksMediator;
    private ListView bookmarksList;
    private ListView historyList;
    /** True once group/label metadata is loaded (views not required). */
    private boolean metaLoaded;

    public BookmarksController(MainActivity activity) {
        this.activity = activity;
        this.store = new BookmarkStore(activity);
    }

    public class BookmarkListController implements BookmarksAdapter.Callbacks {
        final String key; // "bookmarks" or a group name
        final ListView listView;
        final ArrayList<File> items;
        final BookmarksAdapter adapter;

        BookmarkListController(String key, ListView listView, ArrayList<File> items) {
            this.key = key;
            this.listView = listView;
            this.items = items;
            this.adapter = new BookmarksAdapter(activity, items, this);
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
    }

    /**
     * Builds lists, tabs, pager and batch-bar wiring. Called from onCreate
     * with the history page (owned by MainActivity for navigation refresh).
     */
    public void setup(ListView historyList) {
        this.historyList = historyList;
        ListView list = this.bookmarksList = new ListView(activity);
        list.setDivider(null);
        list.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        list.setOnTouchListener(getSwipeDownCloseListener());
        mainBookmarkController = new BookmarkListController("bookmarks", list, getBookmarks());
        bookmarksAdapter = mainBookmarkController.adapter;
        list.setAdapter(bookmarksAdapter);
        list.setOnItemClickListener((parent, view, position, id) -> {
            if (handleBookmarkListClick(mainBookmarkController, position)) return;
            File bookmarked = mainBookmarkController.items.get(position);
            activity.loadFolderInPane(bookmarked.isFile() ? bookmarked.getParentFile() : bookmarked, activity.lastPaneSelected == 1);
            activity.closeBookmarksDrawer();
        });
        list.setOnItemLongClickListener((parent, view, position, id) -> {
            showBookmarkItemMenu(mainBookmarkController, position, view);
            return true;
        });

        ensureBookmarkMeta();
        bookmarksTabs = activity.findViewById(R.id.bookmarksTabs);
        bookmarksPager = activity.findViewById(R.id.bookmarksPager);
        rebuildBookmarksPager();
        bookmarksTabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                PreferenceManager.getDefaultSharedPreferences(activity)
                        .edit().putInt("bookmarks_last_tab", tab.getPosition()).apply();
                if (batchController != null) exitBookmarkBatchMode();
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });

        activity.findViewById(R.id.bookmarksReorderButton).setOnClickListener(v -> showCurrentTabReorderDialog());
        activity.findViewById(R.id.bookmarksMenuButton).setOnClickListener(this::showBookmarksBarMenu);
        activity.findViewById(R.id.bookmarksCloseButton).setOnClickListener(v -> activity.closeBookmarksDrawer());
        activity.findViewById(R.id.batchCopy).setOnClickListener(v -> batchCopyOrMove(true));
        activity.findViewById(R.id.batchMove).setOnClickListener(v -> batchCopyOrMove(false));
        activity.findViewById(R.id.batchDelete).setOnClickListener(v -> batchDeleteSelected());
        activity.findViewById(R.id.batchCancel).setOnClickListener(v -> exitBookmarkBatchMode());
        applyBookmarksBarHeight(PreferenceManager.getDefaultSharedPreferences(activity).getInt("bookmarks_bar_pct", 35));
    }

    public View.OnTouchListener getSwipeDownCloseListener() {
        if (bookmarksSwipeDownCloseListener != null) return bookmarksSwipeDownCloseListener;
        bookmarksSwipeDownCloseListener = (v, event) -> {
            if (!(v instanceof ListView listView)) return false;
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.setTag(listView.getFirstVisiblePosition() == 0
                            && (listView.getChildCount() == 0 || listView.getChildAt(0).getTop() >= 0)
                            ? event.getRawY() : null);
                    break;
                case MotionEvent.ACTION_MOVE: {
                    Object start = v.getTag();
                    if (start instanceof Float && event.getRawY() - (Float) start
                            > 80 * activity.getResources().getDisplayMetrics().density) {
                        v.setTag(null);
                        activity.closeBookmarksDrawer();
                    }
                    break;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.setTag(null);
                    break;
            }
            return false;
        };
        return bookmarksSwipeDownCloseListener;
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
        if (PreferenceManager.getDefaultSharedPreferences(activity).getBoolean("ask_bookmark_tab", false)) {
            showBookmarkTargetDialog(toBookmark);
            return;
        }
        addBookmarkToTab(store.lastTabIndex(bookmarkGroups.size()), toBookmark);
    }

    private int getLastBookmarkTabIndex() {
        return store.lastTabIndex(bookmarkGroups.size());
    }

    private void addBookmarkToTab(int tabIndex, File file) {
        File resolved = SafFs.wrap(file);
        if (tabIndex >= 2 && tabIndex - 2 < bookmarkGroups.size()) {
            String group = bookmarkGroups.get(tabIndex - 2);
            List<File> items = store.loadGroup(group);
            items.add(resolved);
            store.saveGroup(group, items);
            refreshGroupList(group);
        } else {
            getBookmarks().add(resolved);
            store.saveBookmarks(getBookmarks());
            if (bookmarksAdapter != null) bookmarksAdapter.notifyDataSetChanged();
        }
        activity.refreshSidebarAsync(activity.getSidebarSectionOrder());
        Extensions.showMessage(activity, activity.rss.getString(R.string.added_to_bookmarks, SafFile.displayPathOf(resolved)));
    }

    private void showBookmarkTargetDialog(File file) {
        List<String> targets = new ArrayList<>();
        targets.add(activity.rss.getString(R.string.bookmarks));
        targets.addAll(bookmarkGroups);
        int[] selected = {0};
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        builder
                .setTitle(activity.rss.getString(R.string.bookmarks))
                .setSingleChoiceItems(targets.toArray(new String[0]), 0, (d, w) -> selected[0] = w)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> addBookmarkToTab(selected[0], file));
        DialogUtil.showHorizontal(builder);
    }

    private void refreshGroupList(String group) {
        BookmarkListController controller = groupControllers.get(group);
        if (controller != null) {
            controller.items.clear();
            controller.items.addAll(store.loadGroup(group));
            controller.adapter.notifyDataSetChanged();
        }
        activity.refreshSidebarAsync(activity.getSidebarSectionOrder());
    }

    private void rebuildBookmarksPager() {
        groupControllers.clear();
        List<ListView> pages = new ArrayList<>();
        List<String> titles = new ArrayList<>();
        pages.add(bookmarksList);
        titles.add(activity.rss.getString(R.string.bookmarks));
        pages.add(historyList);
        titles.add(activity.rss.getString(R.string.history));
        for (String group : bookmarkGroups) {
            pages.add(createGroupListView(group));
            titles.add(group);
        }

        bookmarksPager.setAdapter(new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                return new RecyclerView.ViewHolder(pages.get(viewType)) {
                };
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            }

            @Override
            public int getItemCount() {
                return pages.size();
            }

            @Override
            public int getItemViewType(int position) {
                return position;
            }
        });
        bookmarksPager.setOffscreenPageLimit(pages.size());
        ViewPagers.reduceDragSensitivity(bookmarksPager);

        bookmarksTabs.removeAllTabs();
        if (bookmarksMediator != null) bookmarksMediator.detach();
        bookmarksMediator = new TabLayoutMediator(bookmarksTabs, bookmarksPager,
                (tab, position) -> tab.setText(titles.get(position)));
        bookmarksMediator.attach();

        int lastTab = PreferenceManager.getDefaultSharedPreferences(activity).getInt("bookmarks_last_tab", 0);
        if (bookmarksTabs.getTabAt(lastTab) != null) bookmarksTabs.getTabAt(lastTab).select();
    }

    private ListView createGroupListView(String group) {
        ListView listView = new ListView(activity);
        listView.setDivider(null);
        listView.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        listView.setOnTouchListener(getSwipeDownCloseListener());
        BookmarkListController controller = new BookmarkListController(group, listView, store.loadGroup(group));
        groupControllers.put(group, controller);
        listView.setAdapter(controller.adapter);
        listView.setOnItemClickListener((parent, view, position, id) -> {
            if (handleBookmarkListClick(controller, position)) return;
            File bookmarked = controller.items.get(position);
            activity.loadFolderInPane(bookmarked.isFile() ? bookmarked.getParentFile() : bookmarked, activity.lastPaneSelected == 1);
            activity.closeBookmarksDrawer();
        });
        listView.setOnItemLongClickListener((parent, view, position, id) -> {
            showBookmarkItemMenu(controller, position, view);
            return true;
        });
        return listView;
    }

    private void showBookmarksBarMenu(View anchor) {
        PopupMenu popup = new PopupMenu(activity, anchor);
        String ag = activity.rss.getString(R.string.add_group);
        String ah = activity.rss.getString(R.string.adjust_height);
        popup.getMenu().add(ag);
        popup.getMenu().add(ah);
        popup.setOnMenuItemClickListener(item -> {
            CharSequence title = item.getTitle();
            if (TextUtils.isEmpty(title)) ;
            else if (ag.contentEquals(title)) showAddGroupDialog();
            else showAdjustHeightDialog();
            return true;
        });
        popup.show();
    }

    private void showAddGroupDialog() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        TextInputLayout inputField = MpFields.outlinedText(
                dialogContext, activity.rss.getString(R.string.group_name), null, false);
        EditText input = inputField.getEditText();
        builder
            .setTitle(activity.rss.getString(R.string.add_group))
            .setView(inputField)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                CharSequence nameCs = input.getText();
                String name = nameCs == null ? "" : nameCs.toString().trim();
                if (name.isEmpty()) {
                    Extensions.showMessage(activity, R.string.group_name_e);
                    return;
                }
                if (bookmarkGroups.contains(name)) {
                    Extensions.showMessage(activity, R.string.group_already_exists);
                    return;
                }
                 bookmarkGroups.add(name);
                 store.saveGroups(bookmarkGroups);
                 rebuildBookmarksPager();
                 activity.refreshSidebarAsync(activity.getSidebarSectionOrder());

                bookmarksPager.post(() -> {
                    int tab = bookmarkGroups.size() + 1;
                    if (bookmarksTabs.getTabAt(tab) != null) bookmarksTabs.getTabAt(tab).select();
                });
            });
        DialogUtil.showHorizontal(builder);
    }

    private void showAdjustHeightDialog() {
        SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(activity);
        int currentPct = settings.getInt("bookmarks_bar_pct", 35);
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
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
                .setTitle(activity.getString(R.string.adjust_height))
                .setView(view)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, which) -> {
                    try {
                        int pct = Math.max(15, Math.min(90, Integer.parseInt(input.getText().toString().trim())));
                        settings.edit().putInt("bookmarks_bar_pct", pct).apply();
                        applyBookmarksBarHeight(pct);
                    } catch (NumberFormatException ignored) {
                    }
                });
        // Cancel restores the saved height after any live preview
        builder.setOnDismissListener(d -> applyBookmarksBarHeight(settings.getInt("bookmarks_bar_pct", 35)));
        DialogUtil.showHorizontal(builder);
    }

    private boolean handleBookmarkListClick(BookmarkListController controller, int position) {
        if (batchController == controller) {
            Haptics.perform(controller.listView, Haptics.Event.SELECTION);
            if (batchSelected.contains(position)) batchSelected.remove(position);
            else batchSelected.add(position);
            controller.adapter.notifyDataSetChanged();
            return true;
        }
        return false;
    }

    private void showBookmarkItemMenu(BookmarkListController controller, int position) {
        showBookmarkItemMenu(controller, position, controller.listView);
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
        PopupMenu popup = new PopupMenu(activity, anchor);
        popup.setForceShowIcon(true);
        popup.getMenu().add(0, 1, 0, R.string.edit_bookmark).setIcon(R.drawable.edit_24px);
        popup.getMenu().add(0, 2, 1, R.string.move).setIcon(R.drawable.baseline_content_cut_24);
        popup.getMenu().add(0, 3, 2, R.string.move_to_top).setIcon(R.drawable.ic_arrow_up_mt);
        popup.getMenu().add(0, 4, 3, R.string.plugin_create_shortcut).setIcon(R.drawable.baseline_open_in_new_24);
        popup.getMenu().add(0, 5, 4, R.string.delete).setIcon(R.drawable.baseline_delete_24);
        popup.getMenu().add(0, 6, 5, R.string.batch_operations).setIcon(R.drawable.baseline_select_all_24);
        File bookmark = controller.items.get(position);
        if (bookmark.isDirectory()) popup.getMenu().add(0, 7, 6,
                FolderPins.isPinned(activity, bookmark) ? R.string.unpin_folder : R.string.pin_folder).setIcon(R.drawable.keep_24px);
        popup.setOnMenuItemClickListener(item -> {
            if (position >= controller.items.size()) return false;
            Haptics.perform(anchor, Haptics.Event.ACTION);
            switch (item.getItemId()) {
                case 1 -> showEditBookmarkDialog(controller, position);
                case 2 -> showMoveBookmarkDialog(controller, position);
                case 3 -> moveBookmarkToTop(controller, position);
                case 4 -> new BookmarkShortcutDialog(activity, bookmark, controller.labelOf(bookmark)).show();
                case 5 -> confirmDeleteBookmark(controller, position);
                case 6 -> enterBookmarkBatchMode(controller);
                case 7 -> {
                    FolderPins.set(activity, List.of(bookmark), !FolderPins.isPinned(activity, bookmark));
                    activity.refreshAllPanes();
                }
                default -> { return false; }
            }
            return true;
        });
        popup.show();
    }

    private void moveBookmarkToTop(BookmarkListController controller, int position) {
        if (position <= 0 || position >= controller.items.size()) return;
        controller.items.add(0, controller.items.remove(position));
        persistBookmarkOrder(controller);
        controller.adapter.notifyDataSetChanged();
        controller.listView.setSelection(0);
        activity.refreshSidebarAsync(activity.getSidebarSectionOrder());
    }

    private void showEditBookmarkDialog(BookmarkListController controller, int position) {
        File file = SafFs.wrap(controller.items.get(position));
        String initialDisplayPath = SafFile.displayPathOf(file);
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        View view = BaseDialog.inflate(builder.getContext(), R.layout.dialog_edit_bookmark);
        TextInputEditText nameInput = view.findViewById(R.id.bookmarkNameInput);
        TextInputEditText pathInput = view.findViewById(R.id.bookmarkPathInput);
        nameInput.setText(controller.labelOf(file));
        pathInput.setText(initialDisplayPath);
        builder
                .setTitle(activity.rss.getString(R.string.edit_bookmark))
                .setView(view)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String newName = nameInput.getText().toString().trim();
                    String enteredPath = pathInput.getText().toString().trim();
                    File finalFile = (enteredPath.isEmpty()
                            || enteredPath.equals(initialDisplayPath)
                            || enteredPath.equals(file.getPath()))
                            ? file : SafFs.wrap(new File(enteredPath));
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
                    activity.refreshSidebarAsync(activity.getSidebarSectionOrder());
                });
        DialogUtil.showHorizontal(builder);
    }

    private void showMoveBookmarkDialog(BookmarkListController controller, int position) {
        List<String> targets = bookmarkTargetTabs(controller);
        if (targets.isEmpty()) {
            Extensions.showMessage(activity, R.string.no_other_groups);
            return;
        }
        List<Integer> indices = bookmarkTargetIndices(controller);
        int[] selected = {0};
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        builder
                .setTitle(activity.rss.getString(R.string.move))
                .setSingleChoiceItems(targets.toArray(new String[0]), 0, (d, w) -> selected[0] = w)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    File file = controller.items.remove(position);
                    addBookmarkToTab(indices.get(selected[0]), file);
                    persistBookmarkOrder(controller);
                    controller.adapter.notifyDataSetChanged();
                });
        DialogUtil.showHorizontal(builder);
    }

    private List<String> bookmarkTargetTabs(BookmarkListController source) {
        List<String> targets = new ArrayList<>();
        if (!source.key.equals("bookmarks")) targets.add(activity.rss.getString(R.string.bookmarks));
        for (String group : bookmarkGroups)
            if (!group.equals(source.key)) targets.add(group);
        return targets;
    }

    private List<Integer> bookmarkTargetIndices(BookmarkListController source) {
        List<Integer> indices = new ArrayList<>();
        if (!source.key.equals("bookmarks")) indices.add(0);
        for (int i = 0; i < bookmarkGroups.size(); i++)
            if (!bookmarkGroups.get(i).equals(source.key)) indices.add(2 + i);
        return indices;
    }

    private void confirmDeleteBookmark(BookmarkListController controller, int position) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        builder
                .setMessage(activity.rss.getString(R.string.confirm_delete_bookmark, controller.items.get(position)))
                .setTitle(R.string.warning)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(activity.rss.getString(R.string.delete), (dialog, which) -> {
                    File removed = controller.items.remove(position);
                    bookmarkLabels.remove(removed.getPath());
                    store.saveLabels(bookmarkLabels);
                    persistBookmarkOrder(controller);
                    controller.adapter.notifyDataSetChanged();
                    activity.refreshSidebarAsync(activity.getSidebarSectionOrder());
                });
        DialogUtil.showHorizontal(builder);
    }

    private void enterBookmarkBatchMode(BookmarkListController controller) {
        batchController = controller;
        batchSelected.clear();
        controller.adapter.notifyDataSetChanged();
        activity.findViewById(R.id.bookmarksBatchBar).setVisibility(View.VISIBLE);
    }

    private void exitBookmarkBatchMode() {
        BookmarkListController controller = batchController;
        batchController = null;
        batchSelected.clear();
        if (controller != null) controller.adapter.notifyDataSetChanged();
        activity.findViewById(R.id.bookmarksBatchBar).setVisibility(View.GONE);
    }

    private void batchDeleteSelected() {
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
         activity.refreshSidebarAsync(activity.getSidebarSectionOrder());
         exitBookmarkBatchMode();
    }

    private void batchCopyOrMove(boolean copy) {
        BookmarkListController source = batchController;
        if (source == null || batchSelected.isEmpty()) return;
        List<String> targets = bookmarkTargetTabs(source);
        List<Integer> indices = bookmarkTargetIndices(source);
        if (targets.isEmpty()) {
            Extensions.showMessage(activity, R.string.no_other_groups);
            return;
        }
        List<Integer> positions = new ArrayList<>(batchSelected);
        Collections.sort(positions);
        int[] selected = {0};
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        builder
                .setTitle(copy ? activity.rss.getString(android.R.string.copy) : activity.rss.getString(R.string.move))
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
        DialogUtil.showHorizontal(builder);
    }

    private void showCurrentTabReorderDialog() {
        int currentTab = bookmarksTabs != null ? bookmarksTabs.getSelectedTabPosition() : 0;
        BookmarkListController controller = null;
        if (currentTab == 0) {
            controller = mainBookmarkController;
        } else if (currentTab >= 2 && currentTab - 2 < bookmarkGroups.size()) {
            String group = bookmarkGroups.get(currentTab - 2);
            controller = groupControllers.get(group);
        }
        if (controller == null || controller.items.isEmpty()) {
            Extensions.showMessage(activity, activity.rss.getString(R.string.cannot_open_item));
            return;
        }

        final BookmarkListController activeController = controller;
        final ArrayList<File> reorderItems = new ArrayList<>(controller.items);
        final float density = activity.getResources().getDisplayMetrics().density;

        RecyclerView recyclerView = new RecyclerView(activity);
        recyclerView.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        recyclerView.setLayoutManager(new LinearLayoutManager(activity));
        recyclerView.setClipToPadding(false);
        int pad = (int) (12 * density);
        recyclerView.setPadding(pad, pad, pad, pad);

        class ReorderViewHolder extends RecyclerView.ViewHolder {
            final ImageView icon;
            final TextView name;
            final TextView path;
            final ImageView dragHandle;

            ReorderViewHolder(View itemView) {
                super(itemView);
                icon = itemView.findViewById(R.id.bookmarkIcon);
                name = itemView.findViewById(R.id.bookmarkName);
                path = itemView.findViewById(R.id.bookmarkPath);
                dragHandle = itemView.findViewById(R.id.bookmarkDragHandle);
            }
        }

        class ReorderAdapter extends RecyclerView.Adapter<ReorderViewHolder> {
            @NonNull
            @Override
            public ReorderViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View view = LayoutInflater.from(activity).inflate(R.layout.item_bookmark, parent, false);
                return new ReorderViewHolder(view);
            }

            @Override
            public void onBindViewHolder(@NonNull ReorderViewHolder holder, int position) {
                File file = reorderItems.get(position);
                String label = bookmarkLabels.get(file.getPath());
                BookmarksAdapter.bindBookmarkItem(activity, file, label, holder.icon, holder.name, holder.path);
                holder.dragHandle.setVisibility(View.VISIBLE);
            }

            @Override
            public int getItemCount() {
                return reorderItems.size();
            }
        }

        ReorderAdapter reorderAdapter = new ReorderAdapter();
        recyclerView.setAdapter(reorderAdapter);

        ItemTouchHelper touchHelper = new ItemTouchHelper(
                new ItemTouchHelper.SimpleCallback(
                        ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0) {
                    @Override
                    public boolean onMove(@NonNull RecyclerView rv,
                                          @NonNull RecyclerView.ViewHolder viewHolder,
                                          @NonNull RecyclerView.ViewHolder target) {
                        int fromPos = viewHolder.getBindingAdapterPosition();
                        int toPos = target.getBindingAdapterPosition();
                        if (fromPos < 0 || toPos < 0 || fromPos == toPos) return false;
                        Collections.swap(reorderItems, fromPos, toPos);
                        reorderAdapter.notifyItemMoved(fromPos, toPos);
                        return true;
                    }

                    @Override
                    public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
                    }

                    @Override
                    public boolean isLongPressDragEnabled() {
                        return true;
                    }

                    @Override
                    public int interpolateOutOfBoundsScroll(@NonNull RecyclerView recyclerView, int viewSize, int viewSizeOutOfBounds, int totalSize, long msSinceStartScroll) {
                        return io.github.abdurazaaqmohammed.ui.common.util.ProgressiveEdgeScroller.interpolateOutOfBoundsScroll(viewSize, viewSizeOutOfBounds, totalSize, msSinceStartScroll);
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
                        activeController.items.clear();
                        activeController.items.addAll(reorderItems);
                        persistBookmarkOrder(activeController);
                        if (activeController.key.equals("bookmarks")) BookmarksController.this.bookmarks = activeController.items;
                        activeController.adapter.notifyDataSetChanged();
                        activity.refreshSidebarAsync(activity.getSidebarSectionOrder());
                    }
                });
        touchHelper.attachToRecyclerView(recyclerView);

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(activity.rss.getString(R.string.reorder_bookmarks))
                .setMessage(activity.rss.getString(R.string.drag_to_reorder))
                .setView(recyclerView)
                .setPositiveButton(R.string.close, null)
                .setOnDismissListener(d -> {
                    activeController.items.clear();
                    activeController.items.addAll(reorderItems);
                    persistBookmarkOrder(activeController);
                    if (activeController.key.equals("bookmarks")) this.bookmarks = activeController.items;
                    activeController.adapter.notifyDataSetChanged();
                    activity.refreshSidebarAsync(activity.getSidebarSectionOrder());
                })
                .create();
        dialog.show();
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
        View drawer = activity.findViewById(R.id.bookmarks_drawer);
        drawer.getLayoutParams().height = (int) (activity.getResources().getDisplayMetrics().heightPixels * (percent / 100.0));
        drawer.requestLayout();
    }

    private void loadBookmarkGroups() {
        bookmarkGroups.clear();
        bookmarkGroups.addAll(store.loadGroups());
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

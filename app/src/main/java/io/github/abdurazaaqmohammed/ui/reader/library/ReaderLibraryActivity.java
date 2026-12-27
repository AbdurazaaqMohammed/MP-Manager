package io.github.abdurazaaqmohammed.ui.reader.library;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.reader.ReaderLibraryScanner;
import io.github.abdurazaaqmohammed.feature.reader.ReaderLibraryStore;
import io.github.abdurazaaqmohammed.feature.reader.ReaderStore;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.ListPageScaffold;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;
import io.github.abdurazaaqmohammed.ui.reader.book.UnifiedReaderActivity;

/**
 * ReadEra-style book library: scans Downloads plus a user-chosen folder,
 * lists books with metadata, sort/filter/group controls and collections
 * (favorites, to-read, read). Tapping a book opens the unified reader.
 * The scaffold owns the page chrome; this screen supplies its own row
 * adapter through {@code scaffold.list()} because rows need long-press
 * collection menus the scaffold row model does not provide.
 */
public class ReaderLibraryActivity extends BaseActivity {

    /** Test/deep-link hook: scan only this folder instead of the defaults. */
    public static final String EXTRA_SCAN_ROOT = "library_scan_root";

    private static final String PREF_TREE = "reader_library_tree";
    private static final String PREF_SORT = "reader_library_sort";
    private static final String PREF_GROUP = "reader_library_group";
    private static final String PREF_SHELF = "reader_library_shelf";
    private static final String PREF_FORMAT = "reader_library_format";
    private static final String KEY_SCROLL = "library_scroll";
    private static final String KEY_QUERY = "library_query";

    private static final int MENU_RESCAN = 1;
    private static final int MENU_CHOOSE_FOLDER = 2;
    private static final int GROUP_SORT = 10;
    private static final int GROUP_GROUP = 20;
    private static final int MENU_SORT_BASE = 100;
    private static final int MENU_GROUP_BASE = 200;

    private static final int ENTRY_OPEN = 1;
    private static final int ENTRY_FAVORITE = 2;
    private static final int ENTRY_TO_READ = 3;
    private static final int ENTRY_MARK_READ = 4;
    private static final int ENTRY_CLEAR_SHELF = 5;
    private static final int ENTRY_REMOVE = 6;
    private static final int ENTRY_UNMERGE = 7;
    private static final int ENTRY_REMOVE_DUPLICATES = 8;

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_BOOK = 1;

    private ActivityResultLauncher<Intent> folderLauncher;

    private ActivityResultLauncher<Intent> createFolderLauncher() {
        return registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() != RESULT_OK || result.getData() == null
                        || result.getData().getData() == null) {
                    return;
                }
                Uri uri = result.getData().getData();
                try {
                    getContentResolver().takePersistableUriPermission(uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (Exception ignored) {
                }
                File folder = treeUriToFile(uri);
                if (folder == null || !folder.isDirectory()) {
                    feedback(getString(R.string.library_folder_failed));
                    return;
                }
                prefs.edit().putString(PREF_TREE, uri.toString()).apply();
                scan(true);
            });
    }

    private ListPageScaffold scaffold;
    private SharedPreferences prefs;
    private ReaderStore states;
    private ReaderLibraryStore libraryStore;
    private LibraryAdapter adapter;
    private TextInputLayout searchField;
    private ChipGroup shelfChips;

    private final List<ReaderLibraryStore.Entry> entries = new ArrayList<>();
    private ReaderLibraryScanner.Sort sort = ReaderLibraryScanner.Sort.TITLE;
    private ReaderLibraryScanner.GroupBy groupBy = ReaderLibraryScanner.GroupBy.NONE;
    private ReaderLibraryScanner.ShelfFilter shelfFilter = ReaderLibraryScanner.ShelfFilter.ALL;
    private ReaderFormat formatFilter;
    private String query = "";
    private boolean entriesLoaded;
    private long scanGeneration;
    private boolean destroyed;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        folderLauncher = createFolderLauncher();
        prefs = PreferenceManager.getDefaultSharedPreferences(this);
        states = new ReaderStore(new File(getFilesDir(), "reader-store"));
        libraryStore = new ReaderLibraryStore(new File(getFilesDir(), "reader-library"));
        loadSelections();

        scaffold = ListPageScaffold.bind(this, getString(R.string.library_title));
        buildHeader();
        buildToolbarMenu();
        applyLibraryThemeChrome();
        adapter = new LibraryAdapter();
        scaffold.list().setAdapter(adapter);
        scaffold.setEmptyText(getString(R.string.library_scanning));
        if (savedInstanceState != null) {
            query = savedInstanceState.getString(KEY_QUERY, query);
            if (searchField != null && searchField.getEditText() != null) {
                searchField.getEditText().setText(query);
            }
            scaffold.restoreScrollState(savedInstanceState.getParcelable(KEY_SCROLL));
        }
        scan(false);
    }

    private void loadSelections() {
        sort = enumPref(PREF_SORT, ReaderLibraryScanner.Sort.TITLE);
        groupBy = enumPref(PREF_GROUP, ReaderLibraryScanner.GroupBy.NONE);
        shelfFilter = enumPref(PREF_SHELF, ReaderLibraryScanner.ShelfFilter.ALL);
        String formatName = prefs.getString(PREF_FORMAT, "");
        formatFilter = null;
        if (formatName != null && !formatName.isEmpty()) {
            try {
                formatFilter = ReaderFormat.valueOf(formatName);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private <E extends Enum<E>> E enumPref(String key, E fallback) {
        String raw = prefs.getString(key, null);
        if (raw == null) return fallback;
        try {
            @SuppressWarnings("unchecked")
            E value = (E) Enum.valueOf((Class<E>) fallback.getDeclaringClass(), raw);
            return value;
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    private void buildHeader() {
        LinearLayout header = scaffold.header();
        searchField = MpFields.outlinedText(this, getString(R.string.library_search_hint), "", false);
        if (searchField.getEditText() != null) {
            searchField.getEditText().setSingleLine(true);
            searchField.getEditText().addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    query = s == null ? "" : s.toString();
                    refreshPresent();
                }
                @Override public void afterTextChanged(Editable s) { }
            });
        }
        header.addView(searchField, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        shelfChips = new ChipGroup(this);
        shelfChips.setSingleSelection(true);
        shelfChips.setSelectionRequired(true);
        ReaderLibraryScanner.ShelfFilter[] filters = ReaderLibraryScanner.ShelfFilter.values();
        int[] labels = {R.string.library_shelf_all, R.string.library_shelf_favorites,
                R.string.library_shelf_to_read, R.string.library_shelf_read};
        int checkedId = View.NO_ID;
        for (int i = 0; i < filters.length; i++) {
            Chip chip = new Chip(this);
            chip.setId(View.generateViewId());
            chip.setText(labels[i]);
            chip.setCheckable(true);
            chip.setMinimumHeight(UiButtons.dp(this, 48));
            AppFont.applyTo(chip);
            shelfChips.addView(chip);
            if (filters[i] == shelfFilter) checkedId = chip.getId();
        }
        if (checkedId != View.NO_ID) shelfChips.check(checkedId);
        shelfChips.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int index = group.indexOfChild(group.findViewById(checkedIds.get(0)));
            if (index >= 0 && index < filters.length) {
                shelfFilter = filters[index];
                prefs.edit().putString(PREF_SHELF, shelfFilter.name()).apply();
                refreshPresent();
            }
        });
        LinearLayout.LayoutParams chipsParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chipsParams.topMargin = UiButtons.dp(this, 8);
        header.addView(shelfChips, chipsParams);

        ReaderFormat[] formats = ReaderFormat.values();
        String[] formatEntries = new String[formats.length + 1];
        formatEntries[0] = getString(R.string.library_all_formats);
        int formatIndex = 0;
        for (int i = 0; i < formats.length; i++) formatEntries[i + 1] = formats[i].name();
        TextInputLayout formatSelect = MpFields.exposedSelect(this,
                getString(R.string.library_format_label),
                formatEntries, formatFilter == null ? 0 : formatFilter.ordinal() + 1, index -> {
                    formatFilter = index <= 0 ? null : formats[index - 1];
                    prefs.edit().putString(PREF_FORMAT,
                            formatFilter == null ? "" : formatFilter.name()).apply();
                    refreshPresent();
                });
        LinearLayout.LayoutParams selectParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        selectParams.topMargin = UiButtons.dp(this, 8);
        header.addView(formatSelect, selectParams);
        header.setVisibility(View.VISIBLE);
    }

    private void buildToolbarMenu() {
        Menu menu = scaffold.toolbar().getMenu();
        menu.add(Menu.NONE, MENU_RESCAN, Menu.NONE, R.string.library_rescan)
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER);
        menu.add(Menu.NONE, MENU_CHOOSE_FOLDER, Menu.NONE, R.string.http_server_choose_root)
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER);
        int[] sortLabels = {R.string.library_sort_title, R.string.library_sort_author,
                R.string.library_sort_recent, R.string.library_sort_format, R.string.library_sort_size};
        ReaderLibraryScanner.Sort[] sorts = ReaderLibraryScanner.Sort.values();
        for (int i = 0; i < sorts.length; i++) {
            MenuItem item = menu.add(GROUP_SORT, MENU_SORT_BASE + i, Menu.NONE, sortLabels[i]);
            item.setCheckable(true);
            item.setChecked(sorts[i] == sort);
            item.setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER);
        }
        int[] groupLabels = {R.string.library_group_none, R.string.library_group_author,
                R.string.library_group_series, R.string.library_group_format};
        ReaderLibraryScanner.GroupBy[] groups = ReaderLibraryScanner.GroupBy.values();
        for (int i = 0; i < groups.length; i++) {
            MenuItem item = menu.add(GROUP_GROUP, MENU_GROUP_BASE + i, Menu.NONE, groupLabels[i]);
            item.setCheckable(true);
            item.setChecked(groups[i] == groupBy);
            item.setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER);
        }
        scaffold.toolbar().setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == MENU_RESCAN) {
                scan(true);
                return true;
            }
            if (id == MENU_CHOOSE_FOLDER) {
                chooseFolder();
                return true;
            }
            if (id >= MENU_SORT_BASE && id < MENU_SORT_BASE + sorts.length) {
                sort = sorts[id - MENU_SORT_BASE];
                prefs.edit().putString(PREF_SORT, sort.name()).apply();
                checkOnly(menu, GROUP_SORT, id);
                refreshPresent();
                return true;
            }
            if (id >= MENU_GROUP_BASE && id < MENU_GROUP_BASE + groups.length) {
                groupBy = groups[id - MENU_GROUP_BASE];
                prefs.edit().putString(PREF_GROUP, groupBy.name()).apply();
                checkOnly(menu, GROUP_GROUP, id);
                refreshPresent();
                return true;
            }
            return false;
        });
    }

    private void applyLibraryThemeChrome() {
        Integer packSurface = ThemeRegistry.packColorOrNull(this, "colorSurface");
        if (packSurface != null) scaffold.toolbar().setBackgroundColor(packSurface);
        Integer packOnSurface = ThemeRegistry.packColorOrNull(this, "colorOnSurface");
        if (packOnSurface != null) {
            scaffold.toolbar().setTitleTextColor(packOnSurface);
            tintDrawable(scaffold.toolbar().getNavigationIcon(), packOnSurface);
            tintDrawable(scaffold.toolbar().getOverflowIcon(), packOnSurface);
        }
        Integer packOnSurfaceVariant = ThemeRegistry.packColorOrNull(this, "colorOnSurfaceVariant");
        if (packOnSurfaceVariant != null) scaffold.emptyView().setTextColor(packOnSurfaceVariant);
        ThemeRegistry.tintMenuIcons(this, scaffold.toolbar().getMenu());
    }

    private static void tintDrawable(@Nullable android.graphics.drawable.Drawable drawable, int color) {
        if (drawable == null) return;
        drawable.mutate().setTint(color);
    }

    private static void checkOnly(Menu menu, int groupId, int checkedId) {
        for (int i = 0; i < menu.size(); i++) {
            MenuItem item = menu.getItem(i);
            if (item.getGroupId() == groupId) item.setChecked(item.getItemId() == checkedId);
        }
    }

    private void chooseFolder() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        folderLauncher.launch(intent);
    }

    // ---------- scanning ----------

    private List<File> resolveRoots() {
        List<File> roots = new ArrayList<>();
        String extra = getIntent().getStringExtra(EXTRA_SCAN_ROOT);
        if (extra != null && !extra.isEmpty()) {
            roots.add(new File(extra));
            return roots;
        }
        File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        if (downloads != null && downloads.isDirectory()) roots.add(downloads);
        String tree = prefs.getString(PREF_TREE, null);
        if (tree != null && !tree.isEmpty()) {
            File chosen = treeUriToFile(Uri.parse(tree));
            if (chosen != null && chosen.isDirectory()) roots.add(chosen);
        }
        return roots;
    }

    /** Same volume mapping the crypto tool uses for SAF tree URIs. */
    private static File treeUriToFile(Uri uri) {
        try {
            String docId = DocumentsContract.getTreeDocumentId(uri);
            String[] parts = docId.split(":", 2);
            if (parts.length == 2) {
                if ("primary".equalsIgnoreCase(parts[0])) {
                    return new File(Environment.getExternalStorageDirectory(), parts[1]);
                }
                return new File("/storage/" + parts[0], parts[1]);
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private void scan(boolean announce) {
        long generation = ++scanGeneration;
        scaffold.emptyView().setText(R.string.library_scanning);
        scaffold.emptyView().setVisibility(View.VISIBLE);
        scaffold.list().setVisibility(View.GONE);
        List<File> roots = resolveRoots();
        AppExecutors.io().execute(() -> {
            ReaderLibraryScanner.ScanOutcome outcome;
            try {
                outcome = ReaderLibraryScanner.scan(roots, states, libraryStore, states);
            } catch (Exception e) {
                outcome = new ReaderLibraryScanner.ScanOutcome();
            }
            ReaderLibraryScanner.ScanOutcome result = outcome;
            AppExecutors.mainHandler().post(() -> {
                if (destroyed || generation != scanGeneration || !AppExecutors.isActivityAlive(this)) return;
                entries.clear();
                entries.addAll(result.entries);
                entriesLoaded = true;
                libraryStore.save();
                refreshPresent();
                if (announce) {
                    feedback(getString(R.string.library_scan_done, entries.size()));
                }
            });
        });
    }

    private void refreshPresent() {
        if (adapter == null) return;
        List<ReaderLibraryScanner.Row> rows = ReaderLibraryScanner.present(
                entries, sort, groupBy, shelfFilter, formatFilter, query);
        adapter.setRows(rows);
        boolean empty = rows.isEmpty();
        scaffold.emptyView().setText(R.string.library_empty);
        scaffold.emptyView().setVisibility(empty ? View.VISIBLE : View.GONE);
        scaffold.list().setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    // ---------- rows ----------

    private final class LibraryAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private final List<ReaderLibraryScanner.Row> rows = new ArrayList<>();

        void setRows(List<ReaderLibraryScanner.Row> newRows) {
            rows.clear();
            rows.addAll(newRows);
            notifyDataSetChanged();
        }

        @Override
        public int getItemViewType(int position) {
            return rows.get(position).isHeader() ? TYPE_HEADER : TYPE_BOOK;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            if (viewType == TYPE_HEADER) {
                TextView header = new TextView(parent.getContext());
                header.setTextSize(13f);
                header.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                header.setMinHeight(UiButtons.dp(parent.getContext(), 40));
                header.setPaddingRelative(UiButtons.dp(parent.getContext(), 16), 0, 0, 0);
                header.setTextColor(ThemeRegistry.packColor(header.getContext(), "colorPrimary",
                        MaterialColors.getColor(header.getContext(),
                                com.google.android.material.R.attr.colorPrimary,
                                scaffold.onSurfaceColor())));
                AppFont.applyTo(header);
                header.setLayoutParams(new RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                return new RecyclerView.ViewHolder(header) { };
            }
            LinearLayout column = new LinearLayout(parent.getContext());
            column.setOrientation(LinearLayout.VERTICAL);
            column.setMinimumHeight(UiButtons.dp(parent.getContext(), 64));
            column.setPaddingRelative(
                    UiButtons.dp(parent.getContext(), 16), UiButtons.dp(parent.getContext(), 10),
                    UiButtons.dp(parent.getContext(), 16), UiButtons.dp(parent.getContext(), 10));
            column.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            TextView title = new TextView(parent.getContext());
            title.setTextSize(16f);
            title.setTextColor(ThemeRegistry.packColor(title.getContext(), "colorOnSurface",
                    MaterialColors.getColor(title.getContext(),
                            com.google.android.material.R.attr.colorOnSurface, scaffold.onSurfaceColor())));
            AppFont.applyTo(title);
            int variantColor = ThemeRegistry.packColor(parent.getContext(), "colorOnSurfaceVariant",
                    MaterialColors.getColor(parent.getContext(),
                            com.google.android.material.R.attr.colorOnSurfaceVariant,
                            scaffold.onSurfaceColor()));
            TextView subtitle = new TextView(parent.getContext());
            subtitle.setTextSize(12f);
            subtitle.setTextColor(variantColor);
            AppFont.applyTo(subtitle);
            TextView status = new TextView(parent.getContext());
            status.setTextSize(12f);
            status.setTextColor(variantColor);
            AppFont.applyTo(status);
            column.addView(title);
            column.addView(subtitle);
            column.addView(status);
            return new BookHolder(column, title, subtitle, status);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            ReaderLibraryScanner.Row row = rows.get(position);
            if (row.isHeader()) {
                ((TextView) holder.itemView).setText(headerText(row.header));
                return;
            }
            BookHolder book = (BookHolder) holder;
            ReaderLibraryStore.Entry entry = row.entry;
            book.title.setText(entry.info.title);
            book.subtitle.setText(subtitleText(entry));
            String status = statusText(entry);
            book.status.setText(status);
            book.status.setVisibility(status.isEmpty() ? View.GONE : View.VISIBLE);
            book.itemView.setOnClickListener(v -> openBook(entry));
            book.itemView.setOnLongClickListener(v -> {
                showEntryMenu(v, entry);
                return true;
            });
        }

        @Override
        public int getItemCount() {
            return rows.size();
        }
    }

    private static final class BookHolder extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView subtitle;
        final TextView status;

        BookHolder(View itemView, TextView title, TextView subtitle, TextView status) {
            super(itemView);
            this.title = title;
            this.subtitle = subtitle;
            this.status = status;
        }
    }

    private String headerText(String key) {
        if (key == null || key.isEmpty()) {
            return groupBy == ReaderLibraryScanner.GroupBy.SERIES
                    ? getString(R.string.library_no_series)
                    : getString(R.string.library_unknown_author);
        }
        return key;
    }

    private String subtitleText(ReaderLibraryStore.Entry entry) {
        List<String> parts = new ArrayList<>();
        String author = entry.info.author == null ? "" : entry.info.author.trim();
        parts.add(author.isEmpty() ? getString(R.string.library_unknown_author) : author);
        if (entry.info.series != null && !entry.info.series.trim().isEmpty()) {
            parts.add(getString(R.string.library_series_part,
                    entry.info.series.trim(), formatIndex(entry.info.seriesIndex)));
        }
        if (!entry.duplicateBookIds.isEmpty()) {
            parts.add(getString(R.string.library_copies_count,
                    entry.duplicateBookIds.size() + 1));
        }
        if (entry.info.format != null) parts.add(entry.info.format.name());
        parts.add(android.text.format.Formatter.formatFileSize(this, entry.info.size));
        return String.join(" · ", parts);
    }

    private static String formatIndex(float index) {
        if (index == Math.floor(index) && !Float.isInfinite(index)) {
            return Integer.toString((int) index);
        }
        return Float.toString(index);
    }

    private String statusText(ReaderLibraryStore.Entry entry) {
        List<String> parts = new ArrayList<>();
        if (entry.lastOpenedAt <= 0) {
            parts.add(getString(R.string.library_not_started));
        } else if (entry.info.unitCount > 0) {
            int percent = (int) Math.round(
                    (entry.readUnit + entry.readFraction) * 100.0 / entry.info.unitCount);
            percent = Math.max(0, Math.min(100, percent));
            parts.add(getString(R.string.reader_progress_percent, percent));
        } else {
            parts.add(android.text.format.DateFormat.getDateFormat(this)
                    .format(new Date(entry.lastOpenedAt)));
        }
        if (entry.favorite) parts.add(getString(R.string.library_shelf_favorites));
        if (entry.shelf == ReaderLibraryStore.SHELF_TO_READ) {
            parts.add(getString(R.string.library_shelf_to_read));
        } else if (entry.shelf == ReaderLibraryStore.SHELF_READ) {
            parts.add(getString(R.string.library_shelf_read));
        }
        return String.join(" · ", parts);
    }

    private void openBook(ReaderLibraryStore.Entry entry) {
        if (entry.info == null) return;
        File file = new File(entry.info.path);
        if (!file.isFile()) {
            feedback(getString(R.string.cannot_open_item));
            return;
        }
        Intent intent = new Intent(this, UnifiedReaderActivity.class)
                .putExtra(UnifiedReaderActivity.EXTRA_FILE_PATH, file.getAbsolutePath())
                .putExtra(UnifiedReaderActivity.EXTRA_FILE_NAME, entry.info.title);
        startActivity(intent);
    }

    private void showEntryMenu(View anchor, ReaderLibraryStore.Entry entry) {
        PopupMenus.show(anchor, menu -> {
            menu.add(Menu.NONE, ENTRY_OPEN, Menu.NONE, R.string.library_open_book);
            menu.add(Menu.NONE, ENTRY_FAVORITE, Menu.NONE,
                    entry.favorite ? R.string.library_unfavorite : R.string.library_favorite);
            menu.add(Menu.NONE, ENTRY_TO_READ, Menu.NONE, R.string.library_mark_to_read);
            menu.add(Menu.NONE, ENTRY_MARK_READ, Menu.NONE, R.string.library_mark_read);
            menu.add(Menu.NONE, ENTRY_CLEAR_SHELF, Menu.NONE, R.string.library_clear_shelf);
            menu.add(Menu.NONE, ENTRY_REMOVE, Menu.NONE, R.string.library_remove);
            if (!entry.duplicateBookIds.isEmpty()) {
                menu.add(Menu.NONE, ENTRY_UNMERGE, Menu.NONE, R.string.library_show_copies);
                menu.add(Menu.NONE, ENTRY_REMOVE_DUPLICATES, Menu.NONE,
                        R.string.library_remove_duplicates);
            }
        }, item -> {
            switch (item.getItemId()) {
                case ENTRY_OPEN:
                    openBook(entry);
                    break;
                case ENTRY_FAVORITE:
                    entry.favorite = !entry.favorite;
                    libraryStore.setFavorite(entry.bookId, entry.favorite);
                    libraryStore.save();
                    refreshPresent();
                    break;
                case ENTRY_TO_READ:
                    entry.shelf = ReaderLibraryStore.SHELF_TO_READ;
                    libraryStore.setShelf(entry.bookId, entry.shelf);
                    libraryStore.save();
                    refreshPresent();
                    break;
                case ENTRY_MARK_READ:
                    entry.shelf = ReaderLibraryStore.SHELF_READ;
                    libraryStore.setShelf(entry.bookId, entry.shelf);
                    libraryStore.save();
                    refreshPresent();
                    break;
                case ENTRY_CLEAR_SHELF:
                    entry.shelf = ReaderLibraryStore.SHELF_NONE;
                    libraryStore.setShelf(entry.bookId, entry.shelf);
                    libraryStore.save();
                    refreshPresent();
                    break;
                case ENTRY_REMOVE:
                    entry.removed = true;
                    libraryStore.setRemoved(entry.bookId, true);
                    libraryStore.save();
                    entries.remove(entry);
                    refreshPresent();
                    break;
                case ENTRY_UNMERGE:
                    libraryStore.setUnmerged(entry.bookId, true);
                    entry.unmerged = true;
                    for (String duplicateId : entry.duplicateBookIds) {
                        libraryStore.setUnmerged(duplicateId, true);
                    }
                    libraryStore.save();
                    scan(false);
                    break;
                case ENTRY_REMOVE_DUPLICATES:
                    for (String duplicateId : entry.duplicateBookIds) {
                        libraryStore.setRemoved(duplicateId, true);
                    }
                    libraryStore.save();
                    scan(false);
                    break;
                default:
                    break;
            }
            return true;
        });
    }

    // ---------- lifecycle ----------

    @Override
    protected void onResume() {
        super.onResume();
        if (!entriesLoaded || destroyed) return;
        long generation = scanGeneration;
        AppExecutors.io().execute(() -> {
            ReaderLibraryScanner.attachStates(entries, states);
            AppExecutors.mainHandler().post(() -> {
                if (!destroyed && generation == scanGeneration) refreshPresent();
            });
        });
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (scaffold != null) {
            outState.putParcelable(KEY_SCROLL, scaffold.saveScrollState());
        }
        outState.putString(KEY_QUERY, query);
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        ++scanGeneration;
        super.onDestroy();
    }

    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, scaffold != null ? scaffold.root() : null);
    }
}

package io.github.abdurazaaqmohammed.ui.reader.library;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryEntry;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryGroupBy;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryRow;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryScanResult;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryShelfFilter;
import io.github.abdurazaaqmohammed.domain.reader.library.LibrarySort;
import io.github.abdurazaaqmohammed.domain.reader.library.ReaderLibraryRepository;
import io.github.abdurazaaqmohammed.domain.reader.settings.KeyValuePrefs;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.ListPageScaffold;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.reader.book.UnifiedReaderActivity;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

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

    private ActivityResultLauncher<Intent> folderLauncher;
    private ListPageScaffold scaffold;
    private KeyValuePrefs kv;
    private ReaderLibraryRepository libraryRepository;
    private LibraryAdapter adapter;
    private LibraryEntryMenu entryMenu;

    private final List<LibraryEntry> entries = new ArrayList<>();
    private LibrarySort sort = LibrarySort.TITLE;
    private LibraryGroupBy groupBy = LibraryGroupBy.NONE;
    private LibraryShelfFilter shelfFilter = LibraryShelfFilter.ALL;
    private ReaderFormat formatFilter;
    private String query = "";
    private boolean entriesLoaded;
    private long scanGeneration;
    private boolean destroyed;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        kv = ServiceLocator.get().readerKeyValuePrefs();
        libraryRepository = ServiceLocator.get().readerLibraryRepository();
        folderLauncher = createFolderLauncher();
        loadSelections();

        scaffold = ListPageScaffold.bind(this, getString(R.string.library_title));
        LibraryHeader header = new LibraryHeader(this, scaffold, shelfFilter, formatFilter,
                new LibraryHeader.Listener() {
                    @Override public void onQueryChanged(String newQuery) {
                        query = newQuery;
                        refreshPresent();
                    }

                    @Override public void onShelfChanged(LibraryShelfFilter shelf) {
                        shelfFilter = shelf;
                        kv.putString(PREF_SHELF, shelfFilter.name());
                        refreshPresent();
                    }

                    @Override public void onFormatChanged(ReaderFormat format) {
                        formatFilter = format;
                        kv.putString(PREF_FORMAT,
                                formatFilter == null ? "" : formatFilter.name());
                        refreshPresent();
                    }
                });
        new LibraryToolbarMenu(this, scaffold, sort, groupBy, new LibraryToolbarMenu.Listener() {
            @Override public void onRescan() {
                scan(true);
            }

            @Override public void onChooseFolder() {
                chooseFolder();
            }

            @Override public void onSortSelected(LibrarySort newSort) {
                sort = newSort;
                kv.putString(PREF_SORT, sort.name());
                refreshPresent();
            }

            @Override public void onGroupSelected(LibraryGroupBy newGroupBy) {
                groupBy = newGroupBy;
                kv.putString(PREF_GROUP, groupBy.name());
                refreshPresent();
            }
        });
        adapter = new LibraryAdapter(this, new LibraryAdapter.Listener() {
            @Override public int surfaceColor() {
                return scaffold.onSurfaceColor();
            }

            @Override public void onOpenBook(LibraryEntry entry) {
                openBook(entry);
            }

            @Override public void onEntryMenu(View anchor, LibraryEntry entry) {
                entryMenu.show(anchor, entry);
            }
        });
        entryMenu = new LibraryEntryMenu(libraryRepository, new LibraryEntryMenu.Listener() {
            @Override public void onOpen(LibraryEntry entry) {
                openBook(entry);
            }

            @Override public void onRefresh() {
                refreshPresent();
            }

            @Override public void onRemoveFromList(LibraryEntry entry) {
                entries.remove(entry);
            }

            @Override public void onRescan() {
                scan(false);
            }
        });
        scaffold.list().setAdapter(adapter);
        scaffold.setEmptyText(getString(R.string.library_scanning));
        if (savedInstanceState != null) {
            query = savedInstanceState.getString(KEY_QUERY, query);
            TextInputLayout searchField = header.searchField();
            if (searchField != null && searchField.getEditText() != null) {
                searchField.getEditText().setText(query);
            }
            scaffold.restoreScrollState(savedInstanceState.getParcelable(KEY_SCROLL));
        }
        scan(false);
    }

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
                kv.putString(PREF_TREE, uri.toString());
                scan(true);
            });
    }

    private void loadSelections() {
        sort = enumPref(PREF_SORT, LibrarySort.TITLE);
        groupBy = enumPref(PREF_GROUP, LibraryGroupBy.NONE);
        shelfFilter = enumPref(PREF_SHELF, LibraryShelfFilter.ALL);
        String formatName = kv.getString(PREF_FORMAT, "");
        formatFilter = null;
        if (formatName != null && !formatName.isEmpty()) {
            try {
                formatFilter = ReaderFormat.valueOf(formatName);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private <E extends Enum<E>> E enumPref(String key, E fallback) {
        String raw = kv.getString(key, null);
        if (raw == null) return fallback;
        try {
            @SuppressWarnings("unchecked")
            E value = (E) Enum.valueOf((Class<E>) fallback.getDeclaringClass(), raw);
            return value;
        } catch (IllegalArgumentException e) {
            return fallback;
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
        String tree = kv.getString(PREF_TREE, null);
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
            LibraryScanResult outcome;
            try {
                outcome = libraryRepository.scan(roots);
            } catch (Exception e) {
                outcome = new LibraryScanResult();
            }
            LibraryScanResult result = outcome;
            AppExecutors.mainHandler().post(() -> {
                if (destroyed || generation != scanGeneration || !AppExecutors.isActivityAlive(this)) return;
                entries.clear();
                entries.addAll(result.entries);
                entriesLoaded = true;
                libraryRepository.save();
                refreshPresent();
                if (announce) {
                    feedback(getString(R.string.library_scan_done, entries.size()));
                }
            });
        });
    }

    private void refreshPresent() {
        if (adapter == null) return;
        List<LibraryRow> rows = libraryRepository.present(
                entries, sort, groupBy, shelfFilter,
                formatFilter == null ? null : formatFilter.name(), query);
        adapter.setRows(rows, groupBy);
        boolean empty = rows.isEmpty();
        scaffold.emptyView().setText(R.string.library_empty);
        scaffold.emptyView().setVisibility(empty ? View.VISIBLE : View.GONE);
        scaffold.list().setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    private void openBook(LibraryEntry entry) {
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

    // ---------- lifecycle ----------

    @Override
    protected void onResume() {
        super.onResume();
        if (!entriesLoaded || destroyed) return;
        long generation = scanGeneration;
        AppExecutors.io().execute(() -> {
            libraryRepository.attachStates(entries);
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

package io.github.abdurazaaqmohammed.ui.reader.library;

import android.view.Menu;
import android.view.View;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryEntry;
import io.github.abdurazaaqmohammed.domain.reader.library.ReaderLibraryRepository;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;

/** Long-press popup menu for a library entry and its collection actions. */
final class LibraryEntryMenu {

    private static final int ENTRY_OPEN = 1;
    private static final int ENTRY_FAVORITE = 2;
    private static final int ENTRY_TO_READ = 3;
    private static final int ENTRY_MARK_READ = 4;
    private static final int ENTRY_CLEAR_SHELF = 5;
    private static final int ENTRY_REMOVE = 6;
    private static final int ENTRY_UNMERGE = 7;
    private static final int ENTRY_REMOVE_DUPLICATES = 8;

    interface Listener {
        void onOpen(LibraryEntry entry);

        void onRefresh();

        void onRemoveFromList(LibraryEntry entry);

        void onRescan();
    }

    private final ReaderLibraryRepository libraryRepository;
    private final Listener listener;

    LibraryEntryMenu(ReaderLibraryRepository libraryRepository, Listener listener) {
        this.libraryRepository = libraryRepository;
        this.listener = listener;
    }

    void show(View anchor, LibraryEntry entry) {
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
                    listener.onOpen(entry);
                    break;
                case ENTRY_FAVORITE:
                    entry.favorite = !entry.favorite;
                    libraryRepository.setFavorite(entry.bookId, entry.favorite);
                    libraryRepository.save();
                    listener.onRefresh();
                    break;
                case ENTRY_TO_READ:
                    entry.shelf = ReaderLibraryRepository.SHELF_TO_READ;
                    libraryRepository.setShelf(entry.bookId, entry.shelf);
                    libraryRepository.save();
                    listener.onRefresh();
                    break;
                case ENTRY_MARK_READ:
                    entry.shelf = ReaderLibraryRepository.SHELF_READ;
                    libraryRepository.setShelf(entry.bookId, entry.shelf);
                    libraryRepository.save();
                    listener.onRefresh();
                    break;
                case ENTRY_CLEAR_SHELF:
                    entry.shelf = ReaderLibraryRepository.SHELF_NONE;
                    libraryRepository.setShelf(entry.bookId, entry.shelf);
                    libraryRepository.save();
                    listener.onRefresh();
                    break;
                case ENTRY_REMOVE:
                    entry.removed = true;
                    libraryRepository.setRemoved(entry.bookId, true);
                    libraryRepository.save();
                    listener.onRemoveFromList(entry);
                    listener.onRefresh();
                    break;
                case ENTRY_UNMERGE:
                    libraryRepository.setUnmerged(entry.bookId, true);
                    entry.unmerged = true;
                    for (String duplicateId : entry.duplicateBookIds) {
                        libraryRepository.setUnmerged(duplicateId, true);
                    }
                    libraryRepository.save();
                    listener.onRescan();
                    break;
                case ENTRY_REMOVE_DUPLICATES:
                    for (String duplicateId : entry.duplicateBookIds) {
                        libraryRepository.setRemoved(duplicateId, true);
                    }
                    libraryRepository.save();
                    listener.onRescan();
                    break;
                default:
                    break;
            }
            return true;
        });
    }
}

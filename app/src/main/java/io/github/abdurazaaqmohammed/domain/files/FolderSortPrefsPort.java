package io.github.abdurazaaqmohammed.domain.files;

/** Read-only access to saved per-folder and global listing sort preferences. */
public interface FolderSortPrefsPort {
    boolean hasFolderSort(String folderPath);

    int sortBy(String folderPath);

    boolean sortReverse(String folderPath);
}

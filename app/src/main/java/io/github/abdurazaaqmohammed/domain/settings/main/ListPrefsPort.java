package io.github.abdurazaaqmohammed.domain.settings.main;

import java.util.Set;

/** Listing preferences port: per-folder/global sort mode and hidden-file rules. */
public interface ListPrefsPort {

    int sortBy(String folderPath);

    boolean sortReverse(String folderPath);

    boolean hasFolderSort(String folderPath);

    void removeFolderSort(String folderPath);

    /** Save sort mode globally, or only for one folder when folderPath != null. */
    void saveSort(String folderPath, int sortBy, boolean reverse);

    boolean showSystemHidden();

    boolean showManualHidden();

    Set<String> manuallyHidden();

    void hide(String path);

    void unhide(String path);
}
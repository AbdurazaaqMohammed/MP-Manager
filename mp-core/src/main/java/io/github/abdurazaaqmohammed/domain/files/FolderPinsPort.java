package io.github.abdurazaaqmohammed.domain.files;

import java.io.File;
import java.util.Set;

/**
 * Pane folder pins shown at the top of the file list. Independent of
 * bookmark lists; pins survive app restarts. Implementations live in
 * the data layer.
 */
public interface FolderPinsPort {
    /** Stable pin key for a folder, SAF-aware; remote entries use their display path. */
    String key(File file);

    /** Pinned keys in no guaranteed order; safe on any thread. */
    Set<String> load();

    boolean isPinned(File file);

    /** Pins or unpins every directory in {@code folders}. */
    void set(Iterable<? extends File> folders, boolean pinned);

    /** Stable partition: pinned directories sort first, chosen sort stays within each group. */
    void sort(File[] files, Set<String> pins);
}

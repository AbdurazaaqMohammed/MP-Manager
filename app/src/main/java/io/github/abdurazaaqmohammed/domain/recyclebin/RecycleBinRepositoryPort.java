package io.github.abdurazaaqmohammed.domain.recyclebin;

import java.io.File;
import java.util.Collection;
import java.util.List;

/** Repository port for loading, restoring, deleting and sizing recycle bin items. */
public interface RecycleBinRepositoryPort {

    /** Fast listing: plain file sizes are filled, directory sizes are -1. */
    List<RecycleBinItem> listItems();

    /** Lists items and optionally measures directory byte sizes as well. */
    List<RecycleBinItem> listItems(boolean withDirectorySizes);

    RecycleBinItem itemByKey(String key);

    /** Measures byte size of a single item, or -1 when unavailable. */
    long sizeOf(RecycleBinItem item);

    RecycleBinSizeStats measureStats(List<RecycleBinItem> items);

    default RecycleBinSizeStats measureStats(List<RecycleBinItem> items, io.github.abdurazaaqmohammed.util.io.TransferControl control) {
        return measureStats(items);
    }

    boolean supportsEntryProgress();

    /** Returns the restore outcome, or null when unsuccessful. */
    RecycleBinRestoreResult restore(RecycleBinItem item);

    int restoreAll(List<RecycleBinItem> items);

    int restoreByOrigins(Collection<String> originPaths, long minDeletedAt);

    boolean delete(RecycleBinItem item);

    int deleteAll(List<RecycleBinItem> items);

    int deleteAll(List<RecycleBinItem> items, RecycleBinDeleteProgress progress);

    default int deleteAll(List<RecycleBinItem> items, RecycleBinDeleteProgress progress, io.github.abdurazaaqmohammed.util.io.TransferControl control) {
        return deleteAll(items, progress);
    }

    void emptyBin();

    int purgeExpired();

    boolean rename(RecycleBinItem item, String newName);

    boolean moveToBin(File file);

    boolean moveToBin(File file, String reason);

    boolean isInsideBin(File file);

    boolean containsBin(File file);

    boolean cannotMoveToBin(File file);

    File binDir();

    File binDirPath();

    void setBinDir(String path);

    /** Returns {@code ask}, {@code never} or {@code always}. */
    String mode();

    void setMode(String mode);

    boolean lastChoiceEnabled();

    void setLastChoice(boolean enabled);

    int retentionDays();

    void setRetentionDays(int days);

    boolean isFloating();

    void setFloating(boolean floating);
}

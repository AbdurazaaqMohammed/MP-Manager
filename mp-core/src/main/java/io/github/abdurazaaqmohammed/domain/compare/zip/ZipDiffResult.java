package io.github.abdurazaaqmohammed.domain.compare.zip;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Sorted archive comparison result with status counts. */
public final class ZipDiffResult {
    public final List<ZipDiffItem> items;
    public final int modifiedCount;
    public final int addedCount;
    public final int removedCount;

    public ZipDiffResult(List<ZipDiffItem> items, int modifiedCount, int addedCount, int removedCount) {
        this.items = Collections.unmodifiableList(items == null
                ? new ArrayList<>() : new ArrayList<>(items));
        this.modifiedCount = modifiedCount;
        this.addedCount = addedCount;
        this.removedCount = removedCount;
    }

    public boolean hasChanges() {
        return modifiedCount + addedCount + removedCount > 0;
    }
}

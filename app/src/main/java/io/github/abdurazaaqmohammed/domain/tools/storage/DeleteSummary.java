package io.github.abdurazaaqmohammed.domain.tools.storage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Summary of a batch file deletion. */
public final class DeleteSummary {
    public final int deletedCount;
    public final int totalCount;
    public final List<String> failedPaths;

    public DeleteSummary(int deletedCount, int totalCount, List<String> failedPaths) {
        this.deletedCount = deletedCount;
        this.totalCount = totalCount;
        List<String> copy = failedPaths == null ? new ArrayList<String>() : new ArrayList<>(failedPaths);
        this.failedPaths = Collections.unmodifiableList(copy);
    }

    public boolean allDeleted() {
        return failedPaths.isEmpty();
    }
}

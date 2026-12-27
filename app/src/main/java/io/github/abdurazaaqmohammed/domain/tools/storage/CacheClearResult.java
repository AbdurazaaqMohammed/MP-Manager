package io.github.abdurazaaqmohammed.domain.tools.storage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Outcome of a root shell cache cleanup batch. */
public final class CacheClearResult {
    public final int clearedCount;
    public final int totalCount;
    public final List<String> failedPackages;
    public final String firstError;

    public CacheClearResult(int clearedCount, int totalCount, List<String> failedPackages, String firstError) {
        this.clearedCount = clearedCount;
        this.totalCount = totalCount;
        List<String> copy = failedPackages == null
                ? new ArrayList<String>() : new ArrayList<>(failedPackages);
        this.failedPackages = Collections.unmodifiableList(copy);
        this.firstError = firstError == null ? "" : firstError;
    }

    public boolean allSucceeded() {
        return failedPackages.isEmpty();
    }
}

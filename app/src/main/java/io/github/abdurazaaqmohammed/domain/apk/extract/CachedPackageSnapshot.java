package io.github.abdurazaaqmohammed.domain.apk.extract;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Pure snapshot of cached installed packages for instant list painting. */
public final class CachedPackageSnapshot {

    public final int sortMode;
    public final List<PackageDetails> apps;

    public CachedPackageSnapshot(int sortMode, List<PackageDetails> apps) {
        this.sortMode = sortMode;
        this.apps = apps == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(apps));
    }
}

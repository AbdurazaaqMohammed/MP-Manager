package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** One required GNU symbol version dependency of an imported library. */
public final class ElfVersionNeedInfo {
    public final String library;
    public final List<String> versionNames;
    private final String summary;

    public ElfVersionNeedInfo(String library, List<String> versionNames, String summary) {
        this.library = library;
        this.versionNames = versionNames == null
                ? Collections.<String>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(versionNames));
        this.summary = summary == null ? "" : summary;
    }

    @Override
    public String toString() {
        return summary;
    }
}

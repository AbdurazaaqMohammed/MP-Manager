package io.github.abdurazaaqmohammed.domain.reader.library;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Result of scanning library root folders. */
public final class LibraryScanResult {
    public final List<LibraryEntry> entries;
    public final int skippedFiles;

    public LibraryScanResult() {
        this(Collections.<LibraryEntry>emptyList(), 0);
    }

    public LibraryScanResult(List<LibraryEntry> entries, int skippedFiles) {
        this.entries = entries == null
                ? new ArrayList<LibraryEntry>()
                : new ArrayList<>(entries);
        this.skippedFiles = skippedFiles;
    }
}

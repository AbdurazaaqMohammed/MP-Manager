package io.github.abdurazaaqmohammed.domain.editor.dex;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Immutable snapshot of classes removed in one batch. */
public class RemovalSnapshot {
    private final List<RemovedClassState> entries;

    public RemovalSnapshot(List<RemovedClassState> entries) {
        this.entries = Collections.unmodifiableList(new ArrayList<>(entries));
    }

    public int size() {
        return entries.size();
    }

    public List<RemovedClassState> entries() {
        return entries;
    }
}

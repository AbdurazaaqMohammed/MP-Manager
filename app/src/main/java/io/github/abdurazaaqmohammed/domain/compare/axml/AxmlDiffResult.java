package io.github.abdurazaaqmohammed.domain.compare.axml;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Element-level XML diff result. */
public final class AxmlDiffResult {
    public final List<AxmlElementChange> changes;
    public final int added;
    public final int removed;
    public final int modified;

    private final Object sourceHandle;

    public AxmlDiffResult(List<AxmlElementChange> changes, int added, int removed, int modified) {
        this(changes, added, removed, modified, null);
    }

    public AxmlDiffResult(List<AxmlElementChange> changes, int added, int removed,
                          int modified, Object sourceHandle) {
        this.changes = Collections.unmodifiableList(changes == null
                ? new ArrayList<>() : new ArrayList<>(changes));
        this.added = added;
        this.removed = removed;
        this.modified = modified;
        this.sourceHandle = sourceHandle;
    }

    public boolean hasChanges() {
        return added + removed + modified > 0;
    }

    /** Opaque token used by the bridge to reach the underlying engine result. */
    public Object sourceHandle() {
        return sourceHandle;
    }
}

package io.github.abdurazaaqmohammed.domain.compare.axml;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Archive XML entry listing result and counts. */
public final class AxmlArchiveResult {
    public final List<AxmlFileChange> files;
    public final int added;
    public final int removed;
    public final int modified;
    public final int unchanged;

    private final Object sourceHandle;

    public AxmlArchiveResult(List<AxmlFileChange> files, int added, int removed,
                             int modified, int unchanged) {
        this(files, added, removed, modified, unchanged, null);
    }

    public AxmlArchiveResult(List<AxmlFileChange> files, int added, int removed,
                             int modified, int unchanged, Object sourceHandle) {
        this.files = Collections.unmodifiableList(files == null
                ? new ArrayList<>() : new ArrayList<>(files));
        this.added = added;
        this.removed = removed;
        this.modified = modified;
        this.unchanged = unchanged;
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

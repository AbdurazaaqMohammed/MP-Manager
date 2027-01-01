package io.github.abdurazaaqmohammed.domain.editor;

import java.util.Collections;
import java.util.List;

/**
 * One atomic unit of edits. One batch produces one history entry.
 * Pure data. Edits must be in ascending order and must not overlap.
 */
public final class EditBatch {

    /** The empty batch. Applying it is a no-op with reason EMPTY_BATCH. */
    public static final EditBatch EMPTY =
            new EditBatch(0L, Collections.<TextEdit>emptyList());

    private final long baseRevision;
    private final List<TextEdit> edits;

    private EditBatch(long baseRevision, List<TextEdit> edits) {
        this.baseRevision = baseRevision;
        this.edits = Collections.unmodifiableList(edits);
    }

    /**
     * Validates order and non-overlap. Throws IllegalArgumentException when
     * edits are out of order, overlap, or carry an invalid range.
     */
    public static EditBatch of(long baseRevision, List<TextEdit> edits) {
        if (edits == null) {
            throw new IllegalArgumentException("edits must not be null");
        }
        long previousEnd = -1L;
        long previousStart = -1L;
        for (TextEdit edit : edits) {
            boolean samePointInsert = edit.start() == previousEnd
                    && edit.start() == edit.end()
                    && previousStart == previousEnd;
            if (edit.start() < previousEnd || samePointInsert) {
                throw new IllegalArgumentException(
                        "Edits must not overlap and must be in order: edit at "
                                + edit.start() + " follows end " + previousEnd);
            }
            previousEnd = edit.end();
            previousStart = edit.start();
        }
        return new EditBatch(baseRevision, List.copyOf(edits));
    }

    public long baseRevision() {
        return baseRevision;
    }

    public List<TextEdit> edits() {
        return edits;
    }

    public boolean isEmpty() {
        return edits.isEmpty();
    }

    @Override
    public String toString() {
        return "EditBatch[base=" + baseRevision + ", edits=" + edits.size() + "]";
    }
}

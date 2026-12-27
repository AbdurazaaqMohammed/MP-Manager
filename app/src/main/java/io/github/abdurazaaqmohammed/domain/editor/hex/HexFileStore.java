package io.github.abdurazaaqmohammed.domain.editor.hex;

import java.io.File;
import java.io.IOException;
import java.util.List;

/**
 * Storage boundary for hex editor saves.
 * Callers run these methods on a background thread.
 */
public interface HexFileStore {

    /** Returns true when a write to this root target needs user confirmation. */
    boolean needsWriteConfirm(String rootOriginalPath);

    /** Creates a one-time backup when the backup policy enables backups. Backup failures do not block saves. */
    void backupForSave(File file, String rootOriginalPath);

    /** Writes one byte from values at each matching position in offsets. */
    void writeBytes(File file, List<Long> offsets, byte[] values) throws IOException;

    /**
     * Rebuilds the target from ordered chunks and atomically renames the temp file over it.
     * A null entry in memoryBlocks copies length bytes from sourceOffsets in the original target.
     * Otherwise the method writes length bytes from memoryBlocks at memoryOffsets.
     * Failure or cancellation deletes the temp file and keeps the original target unchanged.
     */
    void rebuildFile(File file, List<Long> sourceOffsets, List<Long> lengths,
                     List<byte[]> memoryBlocks, List<Integer> memoryOffsets) throws IOException;

    /** Writes a staged local file back to its root original path. */
    void writeBack(File staged, String rootOriginalPath) throws IOException;
}

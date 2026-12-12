package io.github.abdurazaaqmohammed.feature.jasm;

/**
 * Tracks whether a class opened out of an archive was edited, so the caller
 * can hand the staged file back for the archive update prompt.
 *
 * <p>Only a save from one of the class editors marks the session modified.
 * A plain file path (no archive) never returns a write-back request even when
 * it was edited: the save already changed the real file.</p>
 */
public final class ClassArchiveEditSession {

    private final String zipPath;
    private final String entryPath;
    private boolean modified;

    public ClassArchiveEditSession(String zipPath, String entryPath) {
        this.zipPath = zipPath == null || zipPath.isEmpty() ? null : zipPath;
        this.entryPath = entryPath == null || entryPath.isEmpty() ? null : entryPath;
    }

    /** True when both archive halves are present and usable. */
    public boolean hasArchiveContext() {
        return zipPath != null && entryPath != null;
    }

    /** Records one successful save from a class editor. */
    public void markModified() {
        modified = true;
    }

    /** True once any class editor reported a successful save. */
    public boolean isModified() {
        return modified;
    }

    /**
     * True when finishing the viewer should return the staged file so the
     * opener can offer to replace the archive entry.
     */
    public boolean shouldReturnWriteBack() {
        return modified && hasArchiveContext();
    }

    public String zipPath() {
        return zipPath;
    }

    public String entryPath() {
        return entryPath;
    }
}

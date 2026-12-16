package io.github.abdurazaaqmohammed.feature.files;

import java.io.File;
import java.util.Objects;

/**
 * One history slot per pane (visited folder, archive path, or opened file).
 * Moved out of MainActivity so adapters and controllers share it without
 * depending on the activity.
 * The visit time records when the user visited the slot.
 * Equality ignores the visit time.
 * A zero visit time marks a legacy entry.
 */
public record NavigationHistoryEntry(File file, boolean isZip, String zipPath,
                                     boolean isOpenedFile, long visitedAtMillis) {

    public NavigationHistoryEntry(File file, boolean isZip, String zipPath) {
        this(file, isZip, zipPath, false, 0L);
    }

    public NavigationHistoryEntry(File file, boolean isZip, String zipPath, boolean isOpenedFile) {
        this(file, isZip, zipPath, isOpenedFile, 0L);
    }

    public static NavigationHistoryEntry openedFile(File file) {
        return new NavigationHistoryEntry(file, false, null, true, 0L);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof NavigationHistoryEntry that)) return false;
        return isZip == that.isZip
                && isOpenedFile == that.isOpenedFile
                && Objects.equals(file, that.file)
                && Objects.equals(zipPath, that.zipPath);
    }

    @Override
    public int hashCode() {
        return Objects.hash(file, isZip, zipPath, isOpenedFile);
    }
}

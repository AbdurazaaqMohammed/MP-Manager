package io.github.abdurazaaqmohammed.feature.files;

import java.io.File;

/**
 * One history slot per pane (visited folder, archive path, or opened file).
 * Moved out of MainActivity so adapters and controllers share it without
 * depending on the activity.
 */
public record NavigationHistoryEntry(File file, boolean isZip, String zipPath, boolean isOpenedFile) {

    public NavigationHistoryEntry(File file, boolean isZip, String zipPath) {
        this(file, isZip, zipPath, false);
    }

    public static NavigationHistoryEntry openedFile(File file) {
        return new NavigationHistoryEntry(file, false, null, true);
    }
}

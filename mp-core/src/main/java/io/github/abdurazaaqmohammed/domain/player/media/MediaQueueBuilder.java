package io.github.abdurazaaqmohammed.domain.player.media;

import io.github.abdurazaaqmohammed.domain.files.DirSizeStore;
import io.github.abdurazaaqmohammed.domain.files.ElevatedDirSizer;
import io.github.abdurazaaqmohammed.domain.files.FileSorting;
import io.github.abdurazaaqmohammed.util.io.FileUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Builds the media playback queue for one folder.
 * Extracted from MainActivity.playMediaFile with unchanged behavior.
 * This class is pure domain code. It holds no Context. It never calls
 * ServiceLocator. It imports no ui or feature package. The caller passes
 * sort preferences and service instances as parameters.
 */
public final class MediaQueueBuilder {

    private MediaQueueBuilder() {
    }

    /**
     * Builds the playback queue from the siblings of the current file.
     *
     * Keeps only audio and video files. Sorts them through FileSorting.
     * Builds one queue item per file. The item that matches the current
     * file receives full metadata through PlayerSessionPort.buildItem.
     * All other items use PlayerSessionPort.buildItemFast. A file matches
     * when its absolute path equals the current absolute path, or when its
     * name equals the current name ignoring case. When several files match,
     * the last match becomes the start index, same as the original code.
     *
     * @param current  the file that the user selected; must not be null
     * @param siblings every entry of the parent folder, or null
     * @param sortBy   one of the FileSorting.SORT_* constants
     * @param reverse  true reverses the sort order
     * @param store    folder size cache; only SORT_SIZE consults it
     * @param sizer    privileged folder measurement; only SORT_SIZE consults it
     * @param session  builds the queue items; stays owned by the caller
     * @return the queue and the start index; an empty result when the
     *         folder holds no media files
     */
    public static QueueResult build(File current, File[] siblings, int sortBy, boolean reverse,
                                    DirSizeStore store, ElevatedDirSizer sizer,
                                    PlayerSessionPort session) {
        List<File> media = new ArrayList<>();
        if (siblings != null) {
            for (File f : siblings) {
                if (f == null || !f.isFile()) continue;
                String n = f.getName().toLowerCase(Locale.ROOT);
                String ext = fileExtension(n);
                if (FileUtils.matchExt(ext, FileUtils.AUDIO_EXTS)
                        || FileUtils.matchExt(ext, FileUtils.VIDEO_EXTS)) media.add(f);
            }
        }
        File[] arr = media.toArray(new File[0]);
        FileSorting.sortFiles(arr, sortBy, reverse, store, sizer);
        if (arr.length == 0) return new QueueResult(new ArrayList<>(), 0);
        List<PlayerQueueItem> items = new ArrayList<>();
        int start = 0;
        String currentPath = current.getAbsolutePath();
        String currentName = current.getName();
        for (int i = 0; i < arr.length; i++) {
            String path = arr[i].getAbsolutePath();
            if (path.equals(currentPath) || arr[i].getName().equalsIgnoreCase(currentName)) {
                start = i;
                items.add(session.buildItem(path));
            } else {
                items.add(session.buildItemFast(path));
            }
        }
        return new QueueResult(items, start);
    }

    /**
     * Returns the extension with the leading dot in lower case.
     * Returns an empty string when the name has no dot.
     * Mirrors the fileExtension helper of MainActivity.
     */
    private static String fileExtension(String name) {
        if (name == null) return "";
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot).toLowerCase(Locale.ROOT);
    }

    /** The playback queue and the index where playback must start. */
    public static final class QueueResult {

        /** Queue items in play order. Never null. */
        public final List<PlayerQueueItem> items;

        /** Index inside items where playback must start. */
        public final int startIndex;

        QueueResult(List<PlayerQueueItem> items, int startIndex) {
            this.items = items;
            this.startIndex = startIndex;
        }

        /** True when the folder holds no media files. */
        public boolean isEmpty() {
            return items.isEmpty();
        }
    }
}
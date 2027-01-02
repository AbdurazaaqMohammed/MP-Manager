package io.github.abdu.ui.viewer.image;

import io.github.abdu.domain.files.DirSizeStore;
import io.github.abdu.domain.files.ElevatedDirSizer;
import io.github.abdu.domain.files.FileSorting;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import io.github.abdu.ui.viewer.image.ImageViewerActivity;

/**
 * Verifies that the image viewer swipe queue follows the same per-folder sort
 * mode as the file list. Pure JVM test: FileSorting.sortFiles and
 * ImageViewerActivity.buildScannedPaths are plain Java logic.
 * No Robolectric: no Android framework method runs in this test.
 */
public class ImageQueueOrderTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    // Image folders hold files only, so the size lookups never run. The stubs
    // keep the test honest if a folder ever sneaks into the listing.
    private static final DirSizeStore NOOP_STORE = new DirSizeStore() {
            @Override public void preload() { }
        @Override public boolean isReady() { return true; }
        @Override public boolean isInCooldown(File dir) { return false; }
        @Override public boolean isInCooldown(String path) { return false; }
        @Override public void recordCooldown(String path, long durationMs) { }
        @Override public boolean isInFlight(String path) { return false; }
        @Override public boolean tryClaimScan(String path) { return false; }
        @Override public void releaseScan(String path) { }
        @Override public void releaseScans(java.util.Collection<String> paths) { }
        @Override public void invalidate(File dir) { }
        @Override public void invalidatePrefix(File root) { }
            @Override
        public Long peek(File dir) {
            return null;
        }

        @Override
        public void record(File dir, long size) {
        }

        @Override
        public void recordBatch(Map<String, Long> batch) {
        }

        @Override
        public void scheduleSave() {
        }
    };

    private static final ElevatedDirSizer NOOP_SIZER = new ElevatedDirSizer() {
        @Override
        public boolean hasNativeBinary() {
            return false;
        }

        @Override
        public Map<String, Long> sizes(List<String> paths, int timeoutMs) {
            return Collections.emptyMap();
        }

        @Override
        public Map<String, Long> dirSizeTree(String parentPath) {
            return Collections.emptyMap();
        }

        @Override
        public long dirSize(String path) {
            return 0;
        }
    };

    private File png(String name, long lastModified) throws IOException {
        File f = folder.newFile(name);
        assertTrue(f.setLastModified(lastModified));
        return f;
    }

    @Test
    public void nameSortAscendingPlacesFirstImageAtIndexZero() throws Exception {
        File c = png("c.png", 3000L);
        File a = png("a.png", 1000L);
        File b = png("b.png", 2000L);
        File[] files = {c, a, b}; // raw listFiles order, not sorted
        FileSorting.sortFiles(files, FileSorting.SORT_NAME, false, NOOP_STORE, NOOP_SIZER);
        List<String> queue = ImageViewerActivity.buildScannedPaths(files, a.getAbsolutePath());
        assertEquals(3, queue.size());
        assertEquals(Arrays.asList(a.getAbsolutePath(), b.getAbsolutePath(), c.getAbsolutePath()), queue);
        assertEquals(0, queue.indexOf(a.getAbsolutePath()));
    }

    @Test
    public void nameSortReversePlacesFirstImageAtLastIndex() throws Exception {
        File a = png("a.png", 1000L);
        File b = png("b.png", 2000L);
        File c = png("c.png", 3000L);
        File[] files = {a, b, c};
        FileSorting.sortFiles(files, FileSorting.SORT_NAME, true, NOOP_STORE, NOOP_SIZER);
        List<String> queue = ImageViewerActivity.buildScannedPaths(files, a.getAbsolutePath());
        assertEquals(3, queue.size());
        assertEquals(Arrays.asList(c.getAbsolutePath(), b.getAbsolutePath(), a.getAbsolutePath()), queue);
        assertEquals(queue.size() - 1, queue.indexOf(a.getAbsolutePath()));
    }

    @Test
    public void nonImageStartPathIsForceIncludedInQueue() throws Exception {
        File a = png("a.png", 1000L);
        File note = folder.newFile("notes.txt");
        assertTrue(note.setLastModified(500L));
        File[] files = {note, a};
        FileSorting.sortFiles(files, FileSorting.SORT_NAME, false, NOOP_STORE, NOOP_SIZER);
        List<String> queue = ImageViewerActivity.buildScannedPaths(files, note.getAbsolutePath());
        assertEquals(2, queue.size());
        assertTrue(queue.contains(note.getAbsolutePath()));
        assertTrue(queue.contains(a.getAbsolutePath()));
    }

    @Test
    public void dateSortUsesControlledModificationTimes() throws Exception {
        File newest = png("newest.png", 3000L);
        File oldest = png("oldest.png", 1000L);
        File middle = png("middle.png", 2000L);
        File[] files = {newest, oldest, middle};
        FileSorting.sortFiles(files, FileSorting.SORT_DATE, false, NOOP_STORE, NOOP_SIZER);
        List<String> queue = ImageViewerActivity.buildScannedPaths(files, oldest.getAbsolutePath());
        assertEquals(Arrays.asList(oldest.getAbsolutePath(), middle.getAbsolutePath(), newest.getAbsolutePath()), queue);
        assertEquals(0, queue.indexOf(oldest.getAbsolutePath()));
    }
}
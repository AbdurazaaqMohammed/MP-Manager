package io.github.abdu.ui.files;

import org.junit.Test;

import java.io.File;
import java.util.List;

import io.github.abdu.util.archive.ArchiveBrowseUtil;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import io.github.abdu.ui.files.PaneNavigationController;

/**
 * Tests nested-archive history synchronization and archive parent path helpers.
 */
public class PaneNavigationControllerTest {

    private static final class RecordingHost implements PaneNavigationController.Host {
        File lastFolder;
        File lastZip;
        String lastZipPath;
        boolean lastAddToHistory;
        int shownPane = 1;

        @Override
        public void loadFolder(File folder, boolean pane1, boolean addToHistory) {
            this.lastFolder = folder;
            this.lastZip = null;
            this.lastZipPath = null;
            this.lastAddToHistory = addToHistory;
        }

        @Override
        public void loadZip(File zipFile, String path, boolean pane1, boolean addToHistory) {
            this.lastZip = zipFile;
            this.lastZipPath = path;
            this.lastFolder = null;
            this.lastAddToHistory = addToHistory;
        }

        @Override
        public void applyNavButtons(boolean canGoBack, boolean canGoForward) {
        }

        @Override
        public void showHistory(List<NavigationHistoryEntry> history) {
        }

        @Override
        public String shownPath() {
            return "";
        }

        @Override
        public int shownPane() {
            return shownPane;
        }
    }

    @Test
    public void nestedArchiveRestoresParentSubfolderInsteadOfRoot() {
        RecordingHost host = new RecordingHost();
        PaneNavigationController nav = new PaneNavigationController(host);

        File dir = new File("/storage/emulated/0/Download");
        File outerZip = new File(dir, "outer.zip");
        File innerZip = new File("/cache/tmp/inner.zip");

        nav.push(true, new NavigationHistoryEntry(dir, false, ""));
        nav.push(true, new NavigationHistoryEntry(outerZip, true, ""));

        // Simulate browsing into folder1/folder2/ inside outer.zip (addToHistory=false)
        // and opening inner.zip, which updates outerZip's history path before pushing innerZip.
        nav.updateCurrentZipPath(true, outerZip, ArchiveBrowseUtil.parentDirOf("folder1/folder2/inner.zip"));
        nav.push(true, new NavigationHistoryEntry(innerZip, true, ""));
        nav.push(true, new NavigationHistoryEntry(innerZip, true, "nestedSub/"));

        assertTrue(nav.syncBackToArchive(true, innerZip, outerZip, "folder1/folder2/"));
        List<NavigationHistoryEntry> history = nav.historyFor(true);
        assertEquals(new NavigationHistoryEntry(outerZip, true, "folder1/folder2/"), history.get(1));

        // Navigating back from (outerZip, "folder1/folder2/") exits outerZip to Download.
        assertTrue(nav.navigateBack(true));
        assertEquals(dir, host.lastFolder);
    }

    @Test
    public void backButtonInsideNestedArchiveLandsOnParentSubfolder() {
        RecordingHost host = new RecordingHost();
        PaneNavigationController nav = new PaneNavigationController(host);

        File dir = new File("/storage/emulated/0/Download");
        File outerZip = new File(dir, "outer.zip");
        File midZip = new File("/cache/1/mid.zip");
        File innerZip = new File("/cache/2/inner.zip");

        nav.push(true, new NavigationHistoryEntry(dir, false, ""));
        nav.push(true, new NavigationHistoryEntry(outerZip, true, ""));
        nav.updateCurrentZipPath(true, outerZip, ArchiveBrowseUtil.parentDirOf("a/mid.zip"));
        nav.push(true, new NavigationHistoryEntry(midZip, true, ""));
        nav.updateCurrentZipPath(true, midZip, ArchiveBrowseUtil.parentDirOf("b/c/inner.zip"));
        nav.push(true, new NavigationHistoryEntry(innerZip, true, ""));

        assertTrue(nav.navigateBack(true));
        assertEquals(midZip, host.lastZip);
        assertEquals("b/c/", host.lastZipPath);

        assertTrue(nav.navigateBack(true));
        assertEquals(outerZip, host.lastZip);
        assertEquals("a/", host.lastZipPath);

        assertTrue(nav.navigateBack(true));
        assertEquals(dir, host.lastFolder);
    }

    @Test
    public void updateCurrentZipPathIgnoresNonMatchingTopEntry() {
        RecordingHost host = new RecordingHost();
        PaneNavigationController nav = new PaneNavigationController(host);

        File outerZip = new File("/storage/emulated/0/outer.zip");
        File innerZip = new File("/cache/1/inner.zip");

        nav.push(true, new NavigationHistoryEntry(outerZip, true, "folder1/"));
        nav.push(true, new NavigationHistoryEntry(innerZip, true, "sub/"));

        // Stepping inside innerZip updates/pushes innerZip slots; must not touch outerZip.
        nav.updateCurrentZipPath(true, outerZip, "");
        assertEquals("folder1/", nav.historyFor(true).get(0).zipPath());
        assertFalse(nav.syncBackToArchive(true, new File("/cache/other.zip"), outerZip, "folder1/"));
    }

    @Test
    public void archiveParentPathHelpersNormalizeSeparators() {
        assertEquals("", ArchiveBrowseUtil.parentDirOf(null));
        assertEquals("", ArchiveBrowseUtil.parentDirOf(""));
        assertEquals("", ArchiveBrowseUtil.parentDirOf("inner.zip"));
        assertEquals("a/b/", ArchiveBrowseUtil.parentDirOf("a/b/inner.zip"));
        assertEquals("a/b/", ArchiveBrowseUtil.parentDirOf("/a\\b/inner.zip"));
        assertEquals("inner.zip", ArchiveBrowseUtil.entryNameOf("a/b/inner.zip"));
        assertEquals("folder", ArchiveBrowseUtil.entryNameOf("a/folder/"));
        assertEquals("inner.zip", ArchiveBrowseUtil.entryNameOf("inner.zip"));
    }
}

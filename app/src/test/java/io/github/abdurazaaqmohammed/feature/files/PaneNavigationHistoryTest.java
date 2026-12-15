package io.github.abdurazaaqmohammed.feature.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Verifies that opened files are recorded in the swipe-up history list
 * without disrupting back/forward folder navigation, and that history entries
 * round-trip through {@link NavigationHistoryStore}.
 */
public class PaneNavigationHistoryTest {

    private static final class RecordingHost implements PaneNavigationController.Host {
        final List<File> loadedFolders = new ArrayList<>();
        final List<File> openedFiles = new ArrayList<>();
        boolean canBack;
        boolean canForward;

        @Override public void loadFolder(File folder, boolean pane1, boolean addToHistory) { loadedFolders.add(folder); }
        @Override public void loadZip(File zipFile, String path, boolean pane1, boolean addToHistory) {}
        @Override public void openFile(File file, boolean pane1) { openedFiles.add(file); }
        @Override public void applyNavButtons(boolean canGoBack, boolean canGoForward) { canBack = canGoBack; canForward = canGoForward; }
        @Override public void showHistory(List<NavigationHistoryEntry> history) {}
        @Override public String shownPath() { return ""; }
        @Override public int shownPane() { return 1; }
    }

    @Test
    public void openedFilesAppearInHistoryWithoutBreakingFolderBackForward() {
        RecordingHost host = new RecordingHost();
        PaneNavigationController nav = new PaneNavigationController(host);

        File root = new File("/storage/emulated/0");
        File docs = new File("/storage/emulated/0/Documents");
        File note = new File("/storage/emulated/0/Documents/notes.txt");

        nav.push(true, new NavigationHistoryEntry(root, false, null));
        nav.push(true, new NavigationHistoryEntry(docs, false, null));
        nav.push(true, NavigationHistoryEntry.openedFile(note));

        List<NavigationHistoryEntry> list = nav.historyFor(true);
        assertEquals(3, list.size());
        assertTrue(list.get(2).isOpenedFile());
        assertEquals(note, list.get(2).file());

        nav.refreshButtons();
        assertTrue(host.canBack);
        assertFalse(host.canForward);

        assertTrue(nav.navigateBack(true));
        assertEquals(root, host.loadedFolders.get(0));
        assertTrue(host.canForward);

        nav.navigateForward(true);
        assertEquals(docs, host.loadedFolders.get(1));

        nav.jumpTo(list.get(2), true);
        assertEquals(1, host.openedFiles.size());
        assertEquals(note, host.openedFiles.get(0));
    }

    @Test
    public void storeRoundTripsFoldersZipsAndOpenedFiles() {
        List<NavigationHistoryEntry> p1 = List.of(
                new NavigationHistoryEntry(new File("/sdcard"), false, null),
                NavigationHistoryEntry.openedFile(new File("/sdcard/readme.md")),
                new NavigationHistoryEntry(new File("/sdcard/app.zip"), true, "res/")
        );
        List<NavigationHistoryEntry> p2 = List.of(
                new NavigationHistoryEntry(new File("/sdcard/Download"), false, null)
        );

        String json = NavigationHistoryStore.toJson(p1, 2, p2, 0);
        NavigationHistoryStore.Snapshot snap = NavigationHistoryStore.fromJson(json);

        assertNotNull(snap);
        assertEquals(3, snap.pane1.size());
        assertEquals(2, snap.pane1Index);
        assertFalse(snap.pane1.get(0).isOpenedFile());
        assertTrue(snap.pane1.get(1).isOpenedFile());
        assertEquals("/sdcard/readme.md", snap.pane1.get(1).file().getPath());
        assertTrue(snap.pane1.get(2).isZip());
        assertEquals("res/", snap.pane1.get(2).zipPath());
        assertEquals(1, snap.pane2.size());
        assertEquals(0, snap.pane2Index);
    }
}

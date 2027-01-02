package io.github.abdu.ui.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import io.github.abdu.ui.files.NavigationHistoryStore;
import io.github.abdu.ui.files.PaneNavigationController;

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

        String raw = NavigationHistoryStore.encode(p1, 2, p2, 0);
        NavigationHistoryStore.Snapshot snap = NavigationHistoryStore.decode(raw);

        assertNotNull(snap);
        assertEquals(3, snap.pane1.size());
        assertEquals(2, snap.pane1Index);
        assertFalse(snap.pane1.get(0).isOpenedFile());
        assertTrue(snap.pane1.get(1).isOpenedFile());
        assertEquals(new File("/sdcard/readme.md").getPath(),
                snap.pane1.get(1).file().getPath());
        assertTrue(snap.pane1.get(2).isZip());
        assertEquals("res/", snap.pane1.get(2).zipPath());
        assertEquals(1, snap.pane2.size());
        assertEquals(0, snap.pane2Index);
    }

    @Test
    public void storeRoundTripsSpecialCharactersInPaths() {
        String weirdPath = "/sdcard/a b\"c\td\\e\u2603.txt";
        List<NavigationHistoryEntry> p1 = List.of(
                new NavigationHistoryEntry(new File("/sdcard/app.zip"), true, "res folder/")
        );
        List<NavigationHistoryEntry> p2 = List.of(
                NavigationHistoryEntry.openedFile(new File(weirdPath))
        );

        String raw = NavigationHistoryStore.encode(p1, 0, p2, 0);
        NavigationHistoryStore.Snapshot snap = NavigationHistoryStore.decode(raw);

        assertNotNull(snap);
        assertEquals("res folder/", snap.pane1.get(0).zipPath());
        assertEquals(new File(weirdPath).getPath(), snap.pane2.get(0).file().getPath());
        assertTrue(snap.pane2.get(0).isOpenedFile());
    }

    @Test
    public void openedFileInsertPreservesForwardFolders() {
        RecordingHost host = new RecordingHost();
        PaneNavigationController nav = new PaneNavigationController(host);
        File root = new File("/storage/emulated/0");
        File docs = new File("/storage/emulated/0/Documents");
        File pics = new File("/storage/emulated/0/Pictures");
        File note = new File("/storage/emulated/0/Documents/notes.txt");

        nav.push(true, new NavigationHistoryEntry(root, false, null));
        nav.push(true, new NavigationHistoryEntry(docs, false, null));
        nav.push(true, new NavigationHistoryEntry(pics, false, null));
        assertTrue(nav.navigateBack(true));
        assertEquals(docs, host.loadedFolders.get(host.loadedFolders.size() - 1));

        nav.push(true, NavigationHistoryEntry.openedFile(note));
        List<NavigationHistoryEntry> list = nav.historyFor(true);
        assertEquals(4, list.size());
        assertEquals(note, list.get(2).file());
        assertEquals(pics, list.get(3).file());

        nav.navigateForward(true);
        assertEquals(pics, host.loadedFolders.get(host.loadedFolders.size() - 1));
    }

    @Test
    public void folderReloadDedupsAndKeepsForwardEntries() {
        RecordingHost host = new RecordingHost();
        PaneNavigationController nav = new PaneNavigationController(host);
        File root = new File("/storage/emulated/0");
        File docs = new File("/storage/emulated/0/Documents");
        File pics = new File("/storage/emulated/0/Pictures");

        nav.push(true, new NavigationHistoryEntry(root, false, null));
        nav.push(true, new NavigationHistoryEntry(docs, false, null));
        nav.push(true, new NavigationHistoryEntry(pics, false, null));
        assertTrue(nav.navigateBack(true));

        // Startup restore reloads the current folder with addToHistory.
        nav.push(true, new NavigationHistoryEntry(docs, false, null));
        assertEquals(3, nav.historyFor(true).size());

        nav.navigateForward(true);
        assertEquals(pics, host.loadedFolders.get(host.loadedFolders.size() - 1));
    }

    private static NavigationHistoryEntry entryAt(String path, long visitedAtMillis) {
        return new NavigationHistoryEntry(new File(path), false, null, false, visitedAtMillis);
    }

    @Test
    public void storeRoundTripsVisitTimestamp() {
        long visitedAt = 1_700_000_000_000L;
        List<NavigationHistoryEntry> p1 = List.of(entryAt("/sdcard", visitedAt));
        List<NavigationHistoryEntry> p2 = List.of(entryAt("/sdcard/Download", 0L));

        String raw = NavigationHistoryStore.encode(p1, 0, p2, 0);
        NavigationHistoryStore.Snapshot snap = NavigationHistoryStore.decode(raw);

        assertNotNull(snap);
        assertEquals(visitedAt, snap.pane1.get(0).visitedAtMillis());
        assertEquals(0L, snap.pane2.get(0).visitedAtMillis());
    }

    @Test
    public void legacyThreeColumnEntryDecodesWithZeroTimestamp() {
        String raw = "MPNAV1\nP1\t0\n/sdcard\t-\t\nP2\t-1\n";
        NavigationHistoryStore.Snapshot snap = NavigationHistoryStore.decode(raw);

        assertNotNull(snap);
        assertEquals(1, snap.pane1.size());
        assertEquals(0, snap.pane1Index);
        assertEquals(new File("/sdcard").getPath(), snap.pane1.get(0).file().getPath());
        assertEquals(0L, snap.pane1.get(0).visitedAtMillis());
    }

    @Test
    public void equalsIgnoresVisitTimestamp() {
        NavigationHistoryEntry first = entryAt("/sdcard", 111L);
        NavigationHistoryEntry second = entryAt("/sdcard", 222L);

        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
        assertEquals(0, List.of(first).indexOf(second));
    }

    @Test
    public void pruneDropsOldestBeyondMaxItems() {
        List<NavigationHistoryEntry> entries = new ArrayList<>();
        for (int i = 0; i < 15; i++) entries.add(new NavigationHistoryEntry(new File("/sdcard/f" + i), false, null));

        NavigationHistoryStore.PruneResult result =
                NavigationHistoryStore.prune(entries, 14, 10, 0, 1_000_000L);

        assertEquals(10, result.entries.size());
        assertEquals(new File("/sdcard/f5"), result.entries.get(0).file());
        assertEquals(new File("/sdcard/f14"), result.entries.get(9).file());
        assertEquals(9, result.index);

        NavigationHistoryStore.PruneResult empty =
                NavigationHistoryStore.prune(List.of(), -1, 10, 0, 1_000_000L);
        assertEquals(0, empty.entries.size());
        assertEquals(-1, empty.index);
    }

    @Test
    public void pruneDropsExpiredByRetention() {
        long now = 100L * 86_400_000L;
        List<NavigationHistoryEntry> entries = List.of(
                entryAt("/sdcard/expired", now - 8L * 86_400_000L),
                entryAt("/sdcard/boundary", now - 7L * 86_400_000L),
                entryAt("/sdcard/fresh", now));

        NavigationHistoryStore.PruneResult result =
                NavigationHistoryStore.prune(entries, 2, 500, 7, now);

        assertEquals(2, result.entries.size());
        assertEquals(new File("/sdcard/boundary"), result.entries.get(0).file());
        assertEquals(new File("/sdcard/fresh"), result.entries.get(1).file());
        assertEquals(1, result.index);
    }

    @Test
    public void pruneKeepsLegacyZeroTimeUnderRetention() {
        long now = 100L * 86_400_000L;
        List<NavigationHistoryEntry> entries = List.of(
                entryAt("/sdcard/legacy", 0L),
                entryAt("/sdcard/expired", now - 30L * 86_400_000L));

        NavigationHistoryStore.PruneResult result =
                NavigationHistoryStore.prune(entries, 1, 500, 7, now);

        assertEquals(1, result.entries.size());
        assertEquals(new File("/sdcard/legacy"), result.entries.get(0).file());
        assertEquals(0, result.index);
    }

    @Test
    public void pruneRemapsCursorAfterFrontTrim() {
        List<NavigationHistoryEntry> entries = new ArrayList<>();
        for (int i = 0; i < 12; i++) entries.add(new NavigationHistoryEntry(new File("/sdcard/f" + i), false, null));

        NavigationHistoryStore.PruneResult result =
                NavigationHistoryStore.prune(entries, 3, 10, 0, 1_000_000L);
        assertEquals(10, result.entries.size());
        assertEquals(new File("/sdcard/f3"), result.entries.get(result.index).file());
        assertEquals(1, result.index);

        NavigationHistoryStore.PruneResult dropped =
                NavigationHistoryStore.prune(entries, 0, 10, 0, 1_000_000L);
        assertEquals(0, dropped.index);
        assertEquals(new File("/sdcard/f2"), dropped.entries.get(0).file());
    }

    @Test
    public void pushedEntriesCarryVisitTimeAndClearEmptiesHistory() {
        RecordingHost host = new RecordingHost();
        PaneNavigationController nav = new PaneNavigationController(host);
        File root = new File("/storage/emulated/0");

        nav.push(true, new NavigationHistoryEntry(root, false, null));
        assertTrue(nav.historyFor(true).get(0).visitedAtMillis() > 0L);

        nav.push(false, new NavigationHistoryEntry(root, false, null));
        nav.clearAllHistory();
        assertEquals(0, nav.historyFor(true).size());
        assertEquals(0, nav.historyFor(false).size());
        nav.refreshButtons();
        assertFalse(host.canBack);
        assertFalse(host.canForward);
    }

    @Test
    public void jumpToOpenedFileDoesNotDuplicateOnReopen() {
        RecordingHost host = new RecordingHost();
        PaneNavigationController nav = new PaneNavigationController(host);
        File root = new File("/storage/emulated/0");
        File docs = new File("/storage/emulated/0/Documents");
        File note = new File("/storage/emulated/0/Documents/notes.txt");

        nav.push(true, new NavigationHistoryEntry(root, false, null));
        nav.push(true, new NavigationHistoryEntry(docs, false, null));
        nav.push(true, NavigationHistoryEntry.openedFile(note));

        nav.jumpTo(NavigationHistoryEntry.openedFile(note), true);
        assertEquals(1, host.openedFiles.size());
        // handleFileClick records the open again. It must not duplicate.
        nav.push(true, NavigationHistoryEntry.openedFile(note));
        assertEquals(3, nav.historyFor(true).size());
    }

    @Test
    public void removeHistoryEntryKeepsCursorOnNearestEntry() {
        RecordingHost host = new RecordingHost();
        PaneNavigationController nav = new PaneNavigationController(host);
        File root = new File("/storage/emulated/0");
        File docs = new File("/storage/emulated/0/Documents");
        File downloads = new File("/storage/emulated/0/Download");
        nav.push(true, new NavigationHistoryEntry(root, false, null));
        nav.push(true, new NavigationHistoryEntry(docs, false, null));
        nav.push(true, new NavigationHistoryEntry(downloads, false, null));

        // Remove the newest entry. The cursor stays on the current entry.
        assertTrue(nav.removeHistoryEntry(true, 0));
        assertEquals(2, nav.historyFor(true).size());
        assertEquals(docs, nav.historyFor(true).get(1).file());

        // Remove the older entry. The cursor still points to the same entry.
        assertTrue(nav.removeHistoryEntry(true, 1));
        assertEquals(1, nav.historyFor(true).size());
        assertFalse(nav.navigateBack(true));
        assertEquals(0, host.loadedFolders.size());
    }

    @Test
    public void removeHistoryEntriesDropsSelectionAndClampsCursor() {
        RecordingHost host = new RecordingHost();
        PaneNavigationController nav = new PaneNavigationController(host);
        File root = new File("/storage/emulated/0");
        File docs = new File("/storage/emulated/0/Documents");
        File downloads = new File("/storage/emulated/0/Download");
        nav.push(true, new NavigationHistoryEntry(root, false, null));
        nav.push(true, new NavigationHistoryEntry(docs, false, null));
        nav.push(true, new NavigationHistoryEntry(downloads, false, null));

        // Remove the current newest entry and the oldest entry together.
        assertEquals(2, nav.removeHistoryEntries(true, java.util.Set.of(0, 2)));
        assertEquals(1, nav.historyFor(true).size());
        assertEquals(docs, nav.historyFor(true).get(0).file());
        assertFalse(nav.removeHistoryEntry(true, 5));
    }
}

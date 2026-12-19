package io.github.abdurazaaqmohammed.feature.files;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Owns dual-pane back/forward history. Extracted from MainActivity;
 * the activity implements Host for view/loading access so this class
 * stays free of findViewById and adapter details.
 */
public class PaneNavigationController {

    public interface Host {
        void loadFolder(File folder, boolean pane1, boolean addToHistory);

        void loadZip(File zipFile, String path, boolean pane1, boolean addToHistory);

        void applyNavButtons(boolean canGoBack, boolean canGoForward);

        void showHistory(List<NavigationHistoryEntry> history);

        String shownPath();

        /** 1 or 2, whichever pane is currently selected. */
        int shownPane();

        default void openFile(File file, boolean pane1) {
        }

        default void guardPaneExit(boolean pane1, File destArchiveOrNull, Runnable proceed) {
            proceed.run();
        }
    }

    private final Host host;
    private Context persistenceContext;
    private final List<NavigationHistoryEntry> pane1History = new ArrayList<>();
    private final List<NavigationHistoryEntry> pane2History = new ArrayList<>();
    private int pane1HistoryIndex = -1;
    private int pane2HistoryIndex = -1;

    public PaneNavigationController(Host host) {
        this.host = host;
    }

    public void restore(Context context) {
        if (context == null) return;
        this.persistenceContext = context.getApplicationContext();
        NavigationHistoryStore.Snapshot snap = NavigationHistoryStore.load(this.persistenceContext);
        if (snap == null) return;
        pane1History.clear();
        pane1History.addAll(snap.pane1);
        pane1HistoryIndex = snap.pane1Index;
        pane2History.clear();
        pane2History.addAll(snap.pane2);
        pane2HistoryIndex = snap.pane2Index;
        long now = System.currentTimeMillis();
        boolean changed = prunePane(true, now) | prunePane(false, now);
        if (changed) persist();
        refresh();
        refreshButtons();
    }

    private void persist() {
        if (persistenceContext != null) {
            NavigationHistoryStore.save(persistenceContext, pane1History, pane1HistoryIndex,
                    pane2History, pane2HistoryIndex);
        }
    }

    public List<NavigationHistoryEntry> historyFor(boolean pane1) {
        return pane1 ? pane1History : pane2History;
    }

    public boolean navigateBack(boolean pane1) {
        String suffix = " (Search Results)";
        String s = host.shownPath();
        // We should not add search results on history but look for better way to do this
        if (s.endsWith(suffix)) {
            host.loadFolder(new File(s.replace(suffix, "")), pane1, false);
            return true;
        } else {
            List<NavigationHistoryEntry> history = historyFor(pane1);
            int historyIndex = currentFolderIndex(history, pane1 ? pane1HistoryIndex : pane2HistoryIndex);
            NavigationHistoryEntry current = (historyIndex >= 0 && historyIndex < history.size()) ? history.get(historyIndex) : null;
            while (historyIndex > 0) {
                NavigationHistoryEntry entry = history.get(--historyIndex);
                if (entry.isOpenedFile()) continue;
                if (current != null && current.isZip() && entry.isZip()
                        && current.file() != null && current.file().equals(entry.file())) {
                    continue; // Skip deeper levels in same archive
                }
                int targetIndex = historyIndex;
                host.guardPaneExit(pane1, entry.isZip() ? entry.file() : null, () -> {
                    setIndex(pane1, targetIndex);
                    open(entry, pane1);
                    refreshButtons();
                });
                return true;
            }
            return false;
        }
    }

    public void navigateForward(boolean pane1) {
        List<NavigationHistoryEntry> history = historyFor(pane1);
        int historyIndex = pane1 ? pane1HistoryIndex : pane2HistoryIndex;
        int nextIndex = nextFolderIndex(history, historyIndex);
        if (nextIndex >= 0) {
            NavigationHistoryEntry entry = history.get(nextIndex);
            host.guardPaneExit(pane1, entry.isZip() ? entry.file() : null, () -> {
                setIndex(pane1, nextIndex);
                open(entry, pane1);
                refreshButtons();
            });
        }
    }

    /** History-tab tap: jump to an existing entry without pushing. */
    public void jumpTo(NavigationHistoryEntry entry, boolean pane1) {
        if (entry == null) return;
        if (entry.isOpenedFile()) {
            List<NavigationHistoryEntry> h = historyFor(pane1);
            int idx = h.indexOf(entry);
            if (idx >= 0) setIndex(pane1, idx);
            host.openFile(entry.file(), pane1);
            return;
        }
        List<NavigationHistoryEntry> history = historyFor(pane1);
        int idx = history.indexOf(entry);
        host.guardPaneExit(pane1, entry.isZip() ? entry.file() : null, () -> {
            if (idx >= 0) setIndex(pane1, idx);
            open(entry, pane1);
            refreshButtons();
        });
    }

    public void push(boolean pane1, NavigationHistoryEntry entry) {
        if (entry == null) return;
        List<NavigationHistoryEntry> history = historyFor(pane1);
        int historyIndex = pane1 ? pane1HistoryIndex : pane2HistoryIndex;
        if (historyIndex < -1) historyIndex = -1;
        if (historyIndex > history.size() - 1) historyIndex = history.size() - 1;
        if (entry.isOpenedFile()) {
            // Insert after the current folder. Forward folder entries stay.
            // Append-at-end would orphan the forward stack behind the file.
            int folderIdx = currentFolderIndex(history, historyIndex);
            int insertPos = folderIdx + 1;
            if (insertPos >= 0 && insertPos < history.size()
                    && history.get(insertPos).equals(entry)) {
                setIndex(pane1, insertPos);
                refresh();
                return;
            }
            history.add(insertPos, stamped(entry));
            setIndex(pane1, insertPos);
            if (prunePane(pane1, System.currentTimeMillis())) persist();
            refresh();
            return;
        }
        // Reload of the current folder (startup restore, refresh) must not
        // duplicate it or truncate the restored forward entries.
        int currentFolderIdx = currentFolderIndex(history, historyIndex);
        if (currentFolderIdx >= 0 && history.get(currentFolderIdx).equals(entry)) {
            setIndex(pane1, currentFolderIdx);
            refresh();
            return;
        }
        while (history.size() > historyIndex + 1) {
            if (history.get(history.size() - 1).isOpenedFile()) break;
            history.remove(history.size() - 1);
        }
        if (!history.isEmpty() && history.get(history.size() - 1).equals(entry)) {
            historyIndex = history.size() - 1;
        } else {
            history.add(stamped(entry));
            historyIndex = history.size() - 1;
        }
        setIndex(pane1, historyIndex);
        if (prunePane(pane1, System.currentTimeMillis())) persist();
        refresh();
    }

    /** Returns a copy of the entry with the current visit time. */
    private static NavigationHistoryEntry stamped(NavigationHistoryEntry entry) {
        return new NavigationHistoryEntry(entry.file(), entry.isZip(), entry.zipPath(),
                entry.isOpenedFile(), System.currentTimeMillis());
    }

    /** Applies the configured limits to one pane. Returns true after a change. */
    private boolean prunePane(boolean pane1, long nowMillis) {
        List<NavigationHistoryEntry> history = historyFor(pane1);
        int cursor = pane1 ? pane1HistoryIndex : pane2HistoryIndex;
        int maxItems = persistenceContext != null
                ? NavigationHistoryStore.getMaxItems(persistenceContext)
                : NavigationHistoryStore.DEFAULT_MAX_ITEMS;
        int retentionDays = persistenceContext != null
                ? NavigationHistoryStore.getRetentionDays(persistenceContext)
                : NavigationHistoryStore.DEFAULT_RETENTION_DAYS;
        NavigationHistoryStore.PruneResult result =
                NavigationHistoryStore.prune(history, cursor, maxItems, retentionDays, nowMillis);
        boolean changed = result.entries.size() != history.size() || result.index != cursor;
        if (!changed) return false;
        history.clear();
        history.addAll(result.entries);
        if (pane1) pane1HistoryIndex = result.index;
        else pane2HistoryIndex = result.index;
        return true;
    }

    /**
     * Removes one history entry. Index 0 is the newest entry in the history list.
     * The cursor moves to the nearest surviving entry.
     */
    public boolean removeHistoryEntry(boolean pane1, int indexFromNewest) {
        return removeHistoryEntries(pane1, Collections.singleton(indexFromNewest)) > 0;
    }

    /**
     * Removes history entries. Index 0 is the newest entry in the history list.
     * Returns the number of removed entries.
     */
    public int removeHistoryEntries(boolean pane1, Set<Integer> indicesFromNewest) {
        if (indicesFromNewest == null || indicesFromNewest.isEmpty()) return 0;
        List<NavigationHistoryEntry> history = historyFor(pane1);
        if (history.isEmpty()) return 0;
        int cursor = pane1 ? pane1HistoryIndex : pane2HistoryIndex;
        List<NavigationHistoryEntry> kept = new ArrayList<>();
        int removed = 0;
        int removedBeforeCursor = 0;
        boolean removedCursor = false;
        for (int i = 0; i < history.size(); i++) {
            int indexFromNewest = history.size() - 1 - i;
            if (indicesFromNewest.contains(indexFromNewest)) {
                removed++;
                if (i < cursor) removedBeforeCursor++;
                else if (i == cursor) removedCursor = true;
                continue;
            }
            kept.add(history.get(i));
        }
        if (removed == 0) return 0;
        int newCursor;
        if (kept.isEmpty() || cursor < 0) {
            newCursor = -1;
        } else {
            newCursor = cursor - removedBeforeCursor;
            if (removedCursor && newCursor >= kept.size()) newCursor = kept.size() - 1;
            newCursor = Math.max(0, Math.min(newCursor, kept.size() - 1));
        }
        history.clear();
        history.addAll(kept);
        if (pane1) pane1HistoryIndex = newCursor;
        else pane2HistoryIndex = newCursor;
        persist();
        refresh();
        refreshButtons();
        return removed;
    }

    /** Clears both pane histories. The view keeps the current folder. */
    public void clearAllHistory() {
        pane1History.clear();
        pane2History.clear();
        pane1HistoryIndex = -1;
        pane2HistoryIndex = -1;
        persist();
        refresh();
        refreshButtons();
    }

    /** Prunes both panes with the configured limits and refreshes the views. */
    public void applyHistoryLimits() {
        long nowMillis = System.currentTimeMillis();
        boolean changed = prunePane(true, nowMillis) | prunePane(false, nowMillis);
        if (changed) persist();
        refresh();
        refreshButtons();
    }

    /**
     * Updates the zip subfolder recorded on the current history slot if it matches
     * {@code zipFile}. Called right before pushing a nested archive so stepping back
     * restores the exact subfolder inside the parent archive rather than its root.
     */
    public void updateCurrentZipPath(boolean pane1, File zipFile, String zipPath) {
        if (zipFile == null) return;
        List<NavigationHistoryEntry> history = historyFor(pane1);
        int idx = pane1 ? pane1HistoryIndex : pane2HistoryIndex;
        if (idx < 0 || idx >= history.size()) return;
        NavigationHistoryEntry cur = history.get(idx);
        if (cur.isZip() && zipFile.equals(cur.file())) {
            history.set(idx, new NavigationHistoryEntry(zipFile, true, zipPath == null ? "" : zipPath,
                    false, cur.visitedAtMillis()));
            persist();
        }
    }

    /**
     * Rewinds the history cursor across contiguous slots belonging to {@code leavingZip}
     * back to {@code targetOuterZip} and ensures its recorded path matches {@code targetOuterPath}.
     */
    public boolean syncBackToArchive(boolean pane1, File leavingZip, File targetOuterZip, String targetOuterPath) {
        if (targetOuterZip == null) return false;
        List<NavigationHistoryEntry> history = historyFor(pane1);
        int idx = pane1 ? pane1HistoryIndex : pane2HistoryIndex;
        if (idx <= 0 || idx >= history.size()) return false;
        int scan = idx;
        while (scan > 0) {
            NavigationHistoryEntry cur = history.get(scan);
            if (leavingZip != null && cur.isZip() && leavingZip.equals(cur.file())) {
                scan--;
            } else {
                break;
            }
        }
        NavigationHistoryEntry candidate = history.get(scan);
        if (candidate.isZip() && targetOuterZip.equals(candidate.file())) {
            history.set(scan, new NavigationHistoryEntry(targetOuterZip, true,
                    targetOuterPath == null ? "" : targetOuterPath, false, candidate.visitedAtMillis()));
            setIndex(pane1, scan);
            refresh();
            return true;
        }
        return false;
    }

    public void refresh() {
        host.showHistory(historyFor(host.shownPane() == 1));
    }

    public void refreshButtons() {
        boolean pane1 = host.shownPane() == 1;
        List<NavigationHistoryEntry> history = historyFor(pane1);
        int cursor = pane1 ? pane1HistoryIndex : pane2HistoryIndex;
        int curFolder = currentFolderIndex(history, cursor);
        boolean canGoBack = false;
        for (int i = curFolder - 1; i >= 0; i--) {
            if (!history.get(i).isOpenedFile()) {
                canGoBack = true;
                break;
            }
        }
        boolean canGoForward = nextFolderIndex(history, cursor) >= 0;
        host.applyNavButtons(canGoBack, canGoForward);
    }

    private static int currentFolderIndex(List<NavigationHistoryEntry> history, int cursor) {
        for (int i = Math.min(cursor, history.size() - 1); i >= 0; i--) {
            if (!history.get(i).isOpenedFile()) return i;
        }
        return -1;
    }

    private static int nextFolderIndex(List<NavigationHistoryEntry> history, int cursor) {
        for (int i = Math.max(0, cursor + 1); i < history.size(); i++) {
            if (!history.get(i).isOpenedFile()) return i;
        }
        return -1;
    }

    private void setIndex(boolean pane1, int index) {
        if (pane1) pane1HistoryIndex = index;
        else pane2HistoryIndex = index;
        persist();
    }

    private void open(NavigationHistoryEntry entry, boolean pane1) {
        if (entry.isZip()) {
            host.loadZip(entry.file(), entry.zipPath(), pane1, false);
        } else {
            host.loadFolder(entry.file(), pane1, false);
        }
    }
}

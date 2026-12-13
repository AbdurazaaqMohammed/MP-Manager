package io.github.abdurazaaqmohammed.feature.files;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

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

        default void guardPaneExit(boolean pane1, File destArchiveOrNull, Runnable proceed) {
            proceed.run();
        }
    }

    private final Host host;
    private final List<NavigationHistoryEntry> pane1History = new ArrayList<>();
    private final List<NavigationHistoryEntry> pane2History = new ArrayList<>();
    private int pane1HistoryIndex = -1;
    private int pane2HistoryIndex = -1;

    public PaneNavigationController(Host host) {
        this.host = host;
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
            int historyIndex = pane1 ? pane1HistoryIndex : pane2HistoryIndex;
            NavigationHistoryEntry current = (historyIndex >= 0 && historyIndex < history.size()) ? history.get(historyIndex) : null;
            while (historyIndex > 0) {
                NavigationHistoryEntry entry = history.get(--historyIndex);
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
        if (historyIndex >= -1 && historyIndex < history.size() - 1) {
            int nextIndex = historyIndex + 1;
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
        List<NavigationHistoryEntry> history = historyFor(pane1);
        int idx = history.indexOf(entry);
        host.guardPaneExit(pane1, entry.isZip() ? entry.file() : null, () -> {
            if (idx >= 0) setIndex(pane1, idx);
            open(entry, pane1);
            refreshButtons();
        });
    }

    public void push(boolean pane1, NavigationHistoryEntry entry) {
        List<NavigationHistoryEntry> history = historyFor(pane1);
        int historyIndex = pane1 ? pane1HistoryIndex : pane2HistoryIndex;
        if (historyIndex < -1) historyIndex = -1;
        if (historyIndex > history.size() - 1) historyIndex = history.size() - 1;
        while (history.size() > historyIndex + 1) {
            history.remove(history.size() - 1);
        }
        if (!history.isEmpty() && history.get(history.size() - 1).equals(entry)) {
            historyIndex = history.size() - 1;
        } else {
            history.add(entry);
            historyIndex = history.size() - 1;
        }
        setIndex(pane1, historyIndex);
        refresh();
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
            history.set(idx, new NavigationHistoryEntry(zipFile, true, zipPath == null ? "" : zipPath));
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
                    targetOuterPath == null ? "" : targetOuterPath));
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
        int backIndex = pane1 ? pane1HistoryIndex : pane2HistoryIndex;
        int backSize = pane1 ? pane1History.size() : pane2History.size();
        boolean canGoBack = backIndex > 0 && backIndex <= backSize;
        boolean canGoForward = pane1 ? pane1HistoryIndex < pane1History.size() - 1
                : pane2HistoryIndex < pane2History.size() - 1;
        host.applyNavButtons(canGoBack, canGoForward);
    }

    private void setIndex(boolean pane1, int index) {
        if (pane1) pane1HistoryIndex = index;
        else pane2HistoryIndex = index;
    }

    private void open(NavigationHistoryEntry entry, boolean pane1) {
        if (entry.isZip()) {
            host.loadZip(entry.file(), entry.zipPath(), pane1, false);
        } else {
            host.loadFolder(entry.file(), pane1, false);
        }
    }
}

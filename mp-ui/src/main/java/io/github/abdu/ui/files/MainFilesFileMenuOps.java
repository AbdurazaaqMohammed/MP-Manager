package io.github.abdu.ui.files;

import androidx.recyclerview.widget.RecyclerView;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.domain.files.ZipEntryInfo;
import io.github.abdu.ui.main.FileMenuDialog;
import io.github.abdu.ui.network.lan.QuickTransferDialog;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

// MainFilesArrayAdapter row menu entry points and dispatch guards. Bodies move verbatim from MainFilesArrayAdapter.
public final class MainFilesFileMenuOps {
    private MainFilesFileMenuOps() {}

    /**
     * Runs a file long-press menu action against the current selection. Used by
     * configurable bottom-bar buttons so they share the exact same dispatcher,
     * visibility rules and safety guards as the row menu. Returns true when the
     * action was scheduled (or rejected with its own message).
     */
    public static boolean executeFileMenuAction(MainFilesArrayAdapter host, String actionId) {
        if (actionId == null || host.selectedPositions.isEmpty()) return false;
        // Snapshot on the UI thread before any background menu building. The
        // user can keep selecting or navigate panes while this runs, so the
        // dispatch below only proceeds if the adapter and selection are still
        // the ones this action was started for.
        final Set<Integer> selectionSnapshot =
                MainFilesAdapterSelectionOps.sanitizeSelectionPositions(host.selectedPositions, host.values.length);
        // These two row-menu entries are silently skipped inside archives;
        // surface that instead of leaving a dead bottom-bar button.
        if (host.isInZip && (FileMenuOrder.COMPRESS.equals(actionId)
                || FileMenuOrder.BOOKMARK.equals(actionId))) {
            AppExecutors.runOnUiIfAlive(host.context,
                    () -> MainFilesAdapterFeedbackOps.feedback(host,  R.string.shortcut_action_unavailable));
            return true;
        }
        int menuPosition = -1;
        for (int position : selectionSnapshot) {
            if (position > 0 && position < host.values.length) {
                menuPosition = position;
                break;
            }
        }
        if (menuPosition < 0) return false;

        Object selected = host.values[menuPosition];
        final File file;
        final ZipEntryInfo entry;
        final String fileName;
        if (selected instanceof File selectedFile) {
            file = selectedFile;
            entry = null;
            fileName = selectedFile.getName();
        } else if (selected instanceof ZipEntryInfo selectedEntry) {
            file = null;
            entry = selectedEntry;
            fileName = selectedEntry.getName();
        } else {
            return false;
        }

        final int statePosition = menuPosition;
        final Object stateItem = selected;
        final MainFilesArrayAdapter.MenuSelectionSnapshot menuSnapshot = MainFilesAdapterSelectionOps.captureMenuSelection(host);
        AppExecutors.io().execute(() -> {
            try {
                if (!selectionSnapshot.equals(host.selectedPositions)) return;
                MainFilesArrayAdapter.RowMenuState state = MainFilesRowMenuOps.buildRowMenuState(host, statePosition, file, entry, fileName, stateItem,
                        menuSnapshot);
                if (!state.multi) return;
                AppExecutors.runOnUiIfAlive(host.context, () -> {
                    if (!isCurrentPaneAdapter(host)
                            || !selectionSnapshot.equals(host.selectedPositions)
                            || !state.multi
                            || !selectedTargetPaths(host, selectionSnapshot)
                                    .equals(new HashSet<>(state.targetPaths))) {
                        return;
                    }
                    if (!isVisibleFileMenuAction(host, state, actionId)) {
                        MainFilesAdapterFeedbackOps.feedback(host,  R.string.shortcut_action_unavailable);
                        return;
                    }
                    MainFilesDispatchOps.dispatchRowMenuAction(host, state, actionId);
                });
            } catch (Exception e) {
                boolean stale = !selectionSnapshot.equals(host.selectedPositions);
                try {
                    AppExecutors.runOnUiIfAlive(host.context, () -> {
                        if (!stale) new ErrorUtil(host.context).showError(e);
                    });
                } catch (Exception ignored) {
                }
            }
        });
        return true;
    }

    public static boolean isCurrentPaneAdapter(MainFilesArrayAdapter host) {
        RecyclerView pane = host.context.getCurrentPane();
        return pane != null && pane.getAdapter() == host;
    }

    /** Paths represented by a selection, matching buildRowMenuState's list. */
    public static Set<String> selectedTargetPaths(MainFilesArrayAdapter host, Set<Integer> positions) {
        Set<String> paths = new HashSet<>();
        if (positions == null) return paths;
        for (int position : positions) {
            if (position < 0 || position >= host.values.length) continue;
            Object value = host.values[position];
            if (value instanceof File selectedFile) paths.add(selectedFile.getPath());
            else if (value instanceof ZipEntryInfo selectedEntry) paths.add(selectedEntry.getFullPath());
        }
        return paths;
    }

    public static boolean isVisibleFileMenuAction(MainFilesArrayAdapter host, MainFilesArrayAdapter.RowMenuState state, String actionId) {
        if (state == null || actionId == null) return false;
        if (state.disabledIds.contains(actionId)) return false;
        for (FileMenuOrder.MenuItem item : state.visibleMenu) {
            if (item != null && actionId.equals(item.id())) return true;
        }
        return false;
    }

    /**
     * Builds and shows a row's long-press menu on demand. Previously this ran
     * on a fresh thread for every bound row (menu model, URI staging, dialog
     * inflation) whether or not the user ever long-pressed it. Press-time
     * state (selection etc.) is also fresher than bind-time snapshots.
     */
    public static void showRowMenu(MainFilesArrayAdapter host, int finalPosition, File file, ZipEntryInfo entry, String fileName, Object item) {
        if (finalPosition <= 0 || finalPosition >= host.values.length) return;
        host.context.clearGreen(host.pane1);
        host.context.setSelectedPane(host.pane1 ? 1 : 2);
        if (host.isInZip) {
            host.context.setCurrentArchiveFolder(host.pane1, host.currentZipPath, Arrays.asList(host.values));
        } else if (file != null)
            host.context.setCurrentFolder(file.getParentFile(), MainFilesAdapterNavOps.getOldValues(host));

        final MainFilesArrayAdapter.MenuSelectionSnapshot menuSnapshot = MainFilesAdapterSelectionOps.captureMenuSelection(host);
        AppExecutors.io().execute(() -> {
            try {
                MainFilesArrayAdapter.RowMenuState s = MainFilesRowMenuOps.buildRowMenuState(host, finalPosition, file, entry, fileName, item,
                        menuSnapshot);

                // Long-press Copy/Move: copy or move the selection into the
                // SAME pane — the user navigates folders there and pastes via
                // the floating buttons. Tap keeps the classic opposite-pane flow.
                // Long-press Share opens MT's Quick transfer sheet.
                Consumer<String> longPressAction = longPressId -> {
                    if (host.isInZip) return;
                    if (FileMenuOrder.COPY.equals(longPressId) || FileMenuOrder.MOVE.equals(longPressId)) {
                        List<Object> selection = new ArrayList<>();
                        if (s.multi) {
                            for (Object target : s.targetItems) {
                                if (target instanceof File) selection.add(target);
                            }
                        } else if (file != null) {
                            selection.add(file);
                        }
                        if (!selection.isEmpty()) {
                            host.context.startSamePanePaste(FileMenuOrder.MOVE.equals(longPressId), selection, host.pane1);
                        }
                    } else if (FileMenuOrder.SHARE.equals(longPressId)) {
                        QuickTransferDialog.show(host.context, s.pluginFiles);
                    }
                };
                FileMenuDialog.show(host.context, fileName, s.visibleMenu, host.isInZip, s.disabledIds,
                        actionId -> MainFilesDispatchOps.dispatchRowMenuAction(host, s, actionId), longPressAction, s.longPressIds);
            } catch (Exception e) {
                try {
                    new ErrorUtil(host.context).showError(e);
                } catch (Exception ignored) {
                }
            }
        });
    }
}

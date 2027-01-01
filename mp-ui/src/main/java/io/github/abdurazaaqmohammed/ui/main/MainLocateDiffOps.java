package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;





import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;



import java.io.File;
import java.util.Collection;
import java.util.Map;
import java.util.Set;

/** W-13 pass 3: locate/highlight/green cluster extracted from MainActivity. Collaborator holds back-ref {@code main}. Bodies byte-identical. */
public final class MainLocateDiffOps {
    private final MainActivity main;

    MainLocateDiffOps(MainActivity activity) {
        this.main = activity;
    }

    public void focusAndBlinkItem(boolean pane1, String name) {
        if (name == null || name.isEmpty()) return;
        main.handler.postDelayed(() -> {
            try {
                RecyclerView pane = main.paneView(pane1);
                if (pane == null || !(pane.getLayoutManager() instanceof LinearLayoutManager lm)) return;
                RecyclerView.Adapter<?> adapter = pane.getAdapter();
                if (!(adapter instanceof MainFilesArrayAdapter filesAdapter)) return;
                int pos = filesAdapter.findPositionByName(name);
                if (pos < 0) return;
                int itemHeight = pane.getChildCount() > 0 ? pane.getChildAt(0).getHeight() : (int) (pane.getResources().getDisplayMetrics().density * 56);
                int centerOffset = Math.max(0, (pane.getHeight() - itemHeight) / 2);
                lm.scrollToPositionWithOffset(pos, centerOffset);

                // Single Green Flash: ON
                markGreen(pane1, name);
                filesAdapter.notifyItemChanged(pos);

                // Single Green Flash: OFF after 300ms
                main.handler.postDelayed(() -> {
                    unmarkGreen(pane1, name);
                    filesAdapter.notifyItemChanged(pos);
                }, 300);
            } catch (Exception ignored) {
            }
        }, 120);
    }

    void markGreen(boolean pane1, String name) {
        if (name == null) return;
        try {
            (pane1 ? main.greenNames1 : main.greenNames2).add(name);
        } catch (Exception ignored) {
        }
    }

    void unmarkGreen(boolean pane1, String name) {
        if (name == null) return;
        try {
            (pane1 ? main.greenNames1 : main.greenNames2).remove(name);
        } catch (Exception ignored) {
        }
    }

    public boolean isGreen(boolean pane1, String name) {
        if (name == null) return false;
        try {
            return (pane1 ? main.greenNames1 : main.greenNames2).contains(name);
        } catch (Exception ignored) {
            return false;
        }
    }

    void clearGreen(boolean pane1) {
        try {
            Set<String> set = pane1 ? main.greenNames1 : main.greenNames2;
            if (set.isEmpty()) return;
            set.clear();
            RecyclerView pane = main.paneView(pane1);
            if (pane != null && pane.getAdapter() != null) pane.getAdapter().notifyDataSetChanged();
        } catch (Exception ignored) {
        }
    }

    public Integer getDiffColor(boolean pane1, String name) {
        if (pane1 || name == null) return null;
        return main.diffColors2.get(name);
    }

    void clearDiffColors() {
        if (!main.diffColors2.isEmpty()) {
            main.diffColors2.clear();
            RecyclerView pane2 = main.findViewById(R.id.listViewPane2);
            if (pane2 != null && pane2.getAdapter() != null) pane2.getAdapter().notifyDataSetChanged();
        }
    }

    public void highlightAndFocusItems(boolean pane1, Collection<String> names) {
        if (names == null || names.isEmpty()) return;
        for (String name : names) {
            if (name != null) markGreen(pane1, name);
        }
        boolean syncOther = main.isSameLocationInPanes();
        if (syncOther) {
            for (String name : names) {
                if (name != null) markGreen(!pane1, name);
            }
        }
        main.reloadPane(pane1, true);
        main.handler.postDelayed(() -> focusFirstItem(pane1, names), 120);
        if (syncOther) {
            main.handler.postDelayed(() -> focusFirstItem(!pane1, names), 120);
        }
    }

    void focusFirstItem(boolean pane1, Collection<String> names) {
        try {
            RecyclerView pane = main.paneView(pane1);
            if (pane == null || !(pane.getLayoutManager() instanceof LinearLayoutManager lm)) return;
            RecyclerView.Adapter<?> adapter = pane.getAdapter();
            if (!(adapter instanceof MainFilesArrayAdapter filesAdapter)) return;
            int minPos = Integer.MAX_VALUE;
            for (String name : names) {
                if (name == null) continue;
                int pos = filesAdapter.findPositionByName(name);
                if (pos >= 0 && pos < minPos) {
                    minPos = pos;
                }
            }
            if (minPos != Integer.MAX_VALUE) {
                int itemHeight = pane.getChildCount() > 0 ? pane.getChildAt(0).getHeight() : (int) (pane.getResources().getDisplayMetrics().density * 56);
                int centerOffset = Math.max(0, (pane.getHeight() - itemHeight) / 2);
                lm.scrollToPositionWithOffset(minPos, centerOffset);
            }
        } catch (Exception ignored) {
        }
    }

    void flashPaneItem(boolean pane1, String name) {
        if (name != null) {
            main.highlightAndFocusItem(pane1, name);
        }
    }

    /** Opens {@code target}'s parent folder in {@code targetPane1} and highlights it cleanly. */
    public boolean locateFileInPane(File target, boolean targetPane1, boolean selectTargetPane) {
        if (target == null) {
            MpFeedback.show(main, main.getString(R.string.locate_failed), main.findViewById(R.id.bottomBar));
            return false;
        }
        File parent = target.getParentFile();
        if (parent == null) {
            MpFeedback.show(main, main.getString(R.string.locate_failed), main.findViewById(R.id.bottomBar));
            return false;
        }
        if (selectTargetPane) {
            clearGreen(targetPane1);
            main.paneStateOps.setSelectedPane(targetPane1 ? 1 : 2);
        }
        String itemName = target.getName();
        main.loadFolderInPaneAsync(parent, targetPane1, true,
                () -> highlightLocatedItemAfterBind(targetPane1, itemName));
        return true;
    }

    /** Opens an archive entry's parent folder in {@code targetPane1} and highlights it cleanly. */
    boolean locateZipEntryInPane(File zipFile, String entryFullPath,
                                        boolean targetPane1, boolean selectTargetPane) {
        if (zipFile == null || entryFullPath == null || entryFullPath.isEmpty()) {
            MpFeedback.show(main, main.getString(R.string.locate_failed), main.findViewById(R.id.bottomBar));
            return false;
        }
        String normalized = entryFullPath.replace('\\', '/');
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        if (normalized.isEmpty()) {
            MpFeedback.show(main, main.getString(R.string.locate_failed), main.findViewById(R.id.bottomBar));
            return false;
        }
        int slash = normalized.lastIndexOf('/');
        String parentPath = slash >= 0 ? normalized.substring(0, slash + 1) : "";
        String itemName = slash >= 0 ? normalized.substring(slash + 1) : normalized;
        if (selectTargetPane) {
            clearGreen(targetPane1);
            main.paneStateOps.setSelectedPane(targetPane1 ? 1 : 2);
        }
        main.loadZipFolderInPane(zipFile, parentPath, targetPane1, true,
                () -> highlightLocatedItemAfterBind(targetPane1, itemName));
        return true;
    }

    void highlightLocatedItemAfterBind(boolean pane1, String name) {
        if (name == null || name.isEmpty() || main.isFinishing() || main.isDestroyed()) return;
        clearGreen(pane1);
        markGreen(pane1, name);
        RecyclerView pane = main.paneView(pane1);
        if (pane == null) return;
        pane.post(() -> {
            if (main.isFinishing() || main.isDestroyed()) return;
            if (!(pane.getLayoutManager() instanceof LinearLayoutManager lm)) return;
            RecyclerView.Adapter<?> adapter = pane.getAdapter();
            if (!(adapter instanceof MainFilesArrayAdapter filesAdapter)) return;
            int pos = filesAdapter.findPositionByName(name);
            if (pos < 0) return;
            filesAdapter.notifyItemChanged(pos);
            int itemHeight = pane.getChildCount() > 0 ? pane.getChildAt(0).getHeight()
                    : (int) (pane.getResources().getDisplayMetrics().density * 56);
            int centerOffset = Math.max(0, (pane.getHeight() - itemHeight) / 2);
            lm.scrollToPositionWithOffset(pos, centerOffset);
        });
    }

    public void setDiffColorsPane2(Map<String, Integer> colors) {
        main.diffColors2.clear();
        if (colors != null) main.diffColors2.putAll(colors);
        RecyclerView pane2 = main.findViewById(R.id.listViewPane2);
        if (pane2 != null && pane2.getAdapter() != null) pane2.getAdapter().notifyDataSetChanged();
    }

    public void reloadPaneHighlight() {
        try {
            main.paneHighlight.reload();
        } catch (Exception ignored) {
        }
    }
}
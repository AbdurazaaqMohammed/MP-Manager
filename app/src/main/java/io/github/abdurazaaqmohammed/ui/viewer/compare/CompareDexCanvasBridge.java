package io.github.abdurazaaqmohammed.ui.viewer.compare;

import androidx.appcompat.app.AlertDialog;
import android.view.View;

import androidx.recyclerview.widget.RecyclerView;

import com.github.difflib.text.DiffRow;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.compare.core.LineDiff;
import io.github.abdurazaaqmohammed.domain.compare.text.TextDiffHunk;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.editor.diff.DualDiffCanvasView;
import io.github.abdurazaaqmohammed.util.text.TextDiffEngine;

/** Makes DEX and ARSC side-by-side diffs use the same canvas renderer and features as AXML compare. */
final class CompareDexCanvasBridge {

    private static final List<Integer> diffHunkIndices = new ArrayList<>();
    private static int currentDiffHunkCursor = -1;

    private CompareDexCanvasBridge() {
    }

    static void attach(CompareDexActivity activity) {
        DualDiffCanvasView canvas = activity.findViewById(R.id.dex_diff_canvas);
        if (canvas == null) return;
        io.github.abdurazaaqmohammed.ui.editor.diff.DualDiffCanvasSelectionOverlay.attach(canvas);
        canvas.setWordWrap(activity.wordWrap);
        canvas.setZoomScale(activity.zoomScale);
        canvas.setOnZoomChangeListener((scale, finished) -> {
            activity.zoomScale = scale;
            if (activity.diffScroll != null) activity.diffScroll.setZoomScale(scale);
            if (finished) {
                activity.getSharedPreferences("compare_dex_prefs", CompareDexActivity.MODE_PRIVATE)
                        .edit().putFloat("zoom_scale", scale).apply();
            }
        });
        canvas.setOnLineLongPressListener((leftPane, lineIndex, lineNumber, lineText, hunkIndex) ->
                showLineActions(activity, leftPane, lineText, hunkIndex));
        activity.diffAdapter.registerAdapterDataObserver(new RecyclerView.AdapterDataObserver() {
            @Override
            public void onChanged() {
                refresh(activity);
            }
        });
        refresh(activity);
    }

    /** Syncs canvas options after word wrap, search, or restored state changes. */
    static void syncOptions(CompareDexActivity activity) {
        DualDiffCanvasView canvas = activity.findViewById(R.id.dex_diff_canvas);
        if (canvas != null) {
            canvas.setWordWrap(activity.wordWrap);
            canvas.setZoomScale(activity.zoomScale);
            canvas.setSearchQuery(activity.activeSearchQuery, activity.matchCase);
        }
        if (activity.isUnified()) activity.diffAdapter.notifyDataSetChanged();
    }

    /** Hides the side-by-side canvas while a new diff loads. */
    static void hideCanvas(CompareDexActivity activity) {
        DualDiffCanvasView canvas = activity.findViewById(R.id.dex_diff_canvas);
        if (canvas != null) {
            io.github.abdurazaaqmohammed.ui.editor.diff.DualDiffCanvasSelectionOverlay
                    .setCanvasVisible(canvas, false);
        }
    }

    static void refresh(CompareDexActivity activity) {
        DualDiffCanvasView canvas = activity.findViewById(R.id.dex_diff_canvas);
        View listWrap = activity.findViewById(R.id.dex_diff_list_wrap);
        if (canvas == null) return;
        boolean unified = activity.isUnified();
        boolean empty = activity.diffLines.isEmpty();
        diffHunkIndices.clear();
        currentDiffHunkCursor = -1;
        if (!unified && !empty) {
            List<DualDiffCanvasView.PaneLine> left = new ArrayList<>();
            List<DualDiffCanvasView.PaneLine> right = new ArrayList<>();
            for (LineDiff line : activity.diffLines) {
                if (line.oldNumber > 0) left.add(new DualDiffCanvasView.PaneLine(line.oldLine, line.oldNumber));
                if (line.newNumber > 0) right.add(new DualDiffCanvasView.PaneLine(line.newLine, line.newNumber));
            }
            List<TextDiffEngine.DiffHunk> hunks = canvasHunks(activity.diffLines);
            for (int i = 0; i < hunks.size(); i++) {
                TextDiffEngine.DiffHunk hunk = hunks.get(i);
                if (hunk.tag != DiffRow.Tag.EQUAL) diffHunkIndices.add(i);
            }
            canvas.setData(left, right, hunks);
            canvas.setWordWrap(activity.wordWrap);
            canvas.setZoomScale(activity.zoomScale);
            canvas.setSearchQuery(activity.activeSearchQuery, activity.matchCase);
        }
        io.github.abdurazaaqmohammed.ui.editor.diff.DualDiffCanvasSelectionOverlay
                .setCanvasVisible(canvas, !unified && !empty);
        if (listWrap != null) listWrap.setVisibility(unified && !empty ? View.VISIBLE : View.GONE);
    }

    private static List<TextDiffEngine.DiffHunk> canvasHunks(List<LineDiff> lines) {
        List<TextDiffHunk> hunks = ServiceLocator.get().compareTextDiff().buildHunks(lines);
        List<TextDiffEngine.DiffHunk> out = new ArrayList<>(hunks.size());
        for (TextDiffHunk h : hunks) {
            out.add(new TextDiffEngine.DiffHunk(h.tag, h.leftStart, h.leftEnd,
                    h.rightStart, h.rightEnd, h.firstDiffIndex));
        }
        return out;
    }

    /** Jumps to the next or previous difference when the canvas is active. */
    static boolean gotoDifference(CompareDexActivity activity, boolean next) {
        DualDiffCanvasView canvas = activity.findViewById(R.id.dex_diff_canvas);
        if (canvas == null || canvas.getVisibility() != View.VISIBLE || diffHunkIndices.isEmpty()) return false;
        currentDiffHunkCursor = next
                ? (currentDiffHunkCursor + 1) % diffHunkIndices.size()
                : (currentDiffHunkCursor <= 0 ? diffHunkIndices.size() - 1 : currentDiffHunkCursor - 1);
        canvas.scrollToHunk(diffHunkIndices.get(currentDiffHunkCursor));
        return true;
    }

    /** Returns true when the canvas handled the jump. */
    static boolean scrollToLine(CompareDexActivity activity, int index) {
        DualDiffCanvasView canvas = activity.findViewById(R.id.dex_diff_canvas);
        if (canvas == null || canvas.getVisibility() != View.VISIBLE
                || index < 0 || index >= activity.diffLines.size()) return false;
        canvas.setSearchQuery(activity.activeSearchQuery, activity.matchCase);
        LineDiff row = activity.diffLines.get(index);
        int targetNumber = row.oldNumber > 0 ? row.oldNumber : row.newNumber;
        if (targetNumber > 0) canvas.scrollToLineNumber(targetNumber);
        return true;
    }

    /** Canvas long-press actions: copy line, copy diff block, or open selectable full diff. */
    private static void showLineActions(CompareDexActivity activity, boolean leftPane,
                                        String lineText, int hunkIndex) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        List<TextDiffEngine.DiffHunk> hunks = canvasHunks(activity.diffLines);
        String blockText = "";
        boolean hasBlock = hunkIndex >= 0 && hunkIndex < hunks.size()
                && hunks.get(hunkIndex).tag != DiffRow.Tag.EQUAL;
        if (hasBlock) {
            TextDiffEngine.DiffHunk hunk = hunks.get(hunkIndex);
            int start = leftPane ? hunk.leftStart : hunk.rightStart;
            int end = leftPane ? hunk.leftEnd : hunk.rightEnd;
            StringBuilder sb = new StringBuilder();
            int paneIdx = 0;
            for (LineDiff line : activity.diffLines) {
                int number = leftPane ? line.oldNumber : line.newNumber;
                if (number <= 0) continue;
                String text = leftPane ? line.oldLine : line.newLine;
                if (paneIdx >= start && paneIdx < end && text != null) sb.append(text).append('\n');
                paneIdx++;
            }
            blockText = sb.toString();
        }
        final String finalBlock = blockText;
        List<String> labels = new ArrayList<>(3);
        labels.add(activity.getString(R.string.copy_line));
        if (hasBlock) labels.add(activity.getString(R.string.copy_diff));
        labels.add(activity.getString(R.string.select_copy_text));
        AlertDialog dialog = BaseDialog.builder(activity)
                .setItems(labels.toArray(new CharSequence[0]), (d, which) -> {
                    if (which == 0) {
                        activity.copyTextWithNotice(lineText,
                                activity.getString(R.string.copied_to_clipboard,
                                        activity.getString(R.string.copy_line)));
                    } else if (hasBlock && which == 1) {
                        activity.copyTextWithNotice(finalBlock,
                                activity.getString(R.string.copied_to_clipboard,
                                        activity.getString(R.string.copy_diff)));
                    } else {
                        CompareDexDiffRenderHelper.showSelectableDiffDialog(activity);
                    }
                })
                .show();
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
    }
}

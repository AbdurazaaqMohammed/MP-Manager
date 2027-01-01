package io.github.abdurazaaqmohammed.ui.editor.core;

import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliHelper;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.rosemoe.sora.text.Cursor;

/** Cursor navigation and animated scroll helpers extracted from UnifiedEditorFragment (W-13 pass 2). */
final class UnifiedEditorNavigationOps {

    private UnifiedEditorNavigationOps() {
    }

    static void navigateToLine(UnifiedEditorFragment fragment, int lineNum, int column) {
        navigateTo(fragment, lineNum, column, null);
    }

    static void navigateTo(UnifiedEditorFragment fragment, final int lineNum, final int column, final String query) {
        navigateTo(fragment, lineNum, column, query, 0);
    }

    static void navigateTo(UnifiedEditorFragment fragment, final int lineNum, final int column, final String query, final int attempt) {
        if (fragment.editor == null) return;
        if (fragment.editor.getText().getLineCount() <= lineNum) {
            // Content still loading; retry a bounded number of times (a class
            // that fails to load would otherwise spin forever).
            if (attempt < 50) {
                AppExecutors.mainHandler().postDelayed(() -> navigateTo(fragment, lineNum, column, query, attempt + 1), 100);
            }
            return;
        }
        try {
            if (lineNum >= 0 && lineNum < fragment.editor.getText().getLineCount()) {
                String lineText = fragment.editor.getText().getLineString(lineNum);
                if (column >= 0 && column < fragment.editor.getText().getColumnCount(lineNum))
                    fragment.editor.getCursor().set(lineNum, column);
                else
                    fragment.editor.getCursor().set(lineNum, 0);
                if (query != null && !query.isEmpty() && !query.contains("\n")) {
                    int start = lineText.toLowerCase().indexOf(query.toLowerCase());
                    if (start != -1) {
                        fragment.editor.setSelectionRegion(lineNum, start, lineNum, start + query.length(), false, 0);
                        EditorTextMateOps.dismissEditorWindow(fragment.editor);
                        scrollSelectionIntoView(fragment);
                        return;
                    }
                }
                if (fragment.isSmali && lineText.contains("const-string")) {
                    int[] positions = SmaliHelper.getOuterQuotePositions(lineText);
                    if (positions[0] != -1 && positions[1] != -1) {
                        fragment.editor.setSelectionRegion(lineNum, positions[0] + 1, lineNum, positions[1], false, 0);
                        EditorTextMateOps.dismissEditorWindow(fragment.editor);
                        scrollSelectionIntoView(fragment);
                        return;
                    }
                }
                scrollSelectionIntoView(fragment);
            }
        } catch (Exception ignored) {}
    }

    static void scrollSelectionIntoView(UnifiedEditorFragment fragment) {
        scrollSelectionIntoView(fragment, 0);
    }

    /**
     * Makes sure the selection ends up on screen, with the SAME animated scroll
     * the in-editor search next/previous buttons use.
     *
     * <p>{@link CodeEditor#setSelectionRegion} already starts an animated
     * make-visible scroll itself. Calling {@link CodeEditor#ensureSelectionVisible()}
     * again right after that lands inside the editor's 100ms make-visible
     * debounce, which switches to an instant snap (duration-0 scroll that also
     * aborts the running animation) - that was the "jumps without animation"
     * behavior. So this only OBSERVES while the scroller is animating, and once
     * it settles verifies the line really is visible; only then does it issue
     * one more (animated) make-visible call.</p>
     */
    static void scrollSelectionIntoView(UnifiedEditorFragment fragment, final int attempt) {
        if (fragment.editor == null) return;
        final int targetLine;
        try {
            targetLine = fragment.editor.getCursor().getLeftLine();
        } catch (Exception e) {
            return;
        }
        if (attempt >= 15) return;
        AppExecutors.mainHandler().postDelayed(() -> {
            if (!fragment.isAdded() || fragment.editor == null) return;
            boolean scrollerBusy = false;
            boolean visible;
            try {
                scrollerBusy = !fragment.editor.getScroller().isFinished();
                int first = fragment.editor.getFirstVisibleLine();
                int last = fragment.editor.getLastVisibleLine();
                visible = targetLine >= first && targetLine <= last;
            } catch (Exception e) {
                return;
            }
            if (scrollerBusy) {
                // An animated scroll is already heading to the selection: let it run.
                scrollSelectionIntoView(fragment, attempt + 1);
                return;
            }
            if (!visible) {
                try {
                    if (fragment.editor.isAttachedToWindow()) fragment.editor.ensureSelectionVisible();
                } catch (Exception ignored) {
                }
                scrollSelectionIntoView(fragment, attempt + 1);
            }
        }, 120);
    }

    static void recordPosition(UnifiedEditorFragment fragment, int line, int col) {
        if (fragment.navigationHistory.isEmpty() ||
                Math.abs(fragment.navigationHistory.get(fragment.historyPointer)[0] - line) > 2 ||
                Math.abs(fragment.navigationHistory.get(fragment.historyPointer)[1] - col) > 5) {
            while (fragment.navigationHistory.size() > fragment.historyPointer + 1) {
                fragment.navigationHistory.remove(fragment.navigationHistory.size() - 1);
            }
            fragment.navigationHistory.add(new int[]{line, col});
            fragment.historyPointer++;
            if (fragment.navigationHistory.size() > 50) {
                fragment.navigationHistory.remove(0);
                fragment.historyPointer--;
            }
        }
    }

    static void navigateHistory(UnifiedEditorFragment fragment, boolean forward) {
        if (forward) {
            if (fragment.historyPointer < fragment.navigationHistory.size() - 1) {
                fragment.historyPointer++;
                jumpToRecordedPosition(fragment);
            }
        } else {
            if (fragment.historyPointer > 0) {
                fragment.historyPointer--;
                jumpToRecordedPosition(fragment);
            }
        }
    }

    private static void jumpToRecordedPosition(UnifiedEditorFragment fragment) {
        fragment.isNavigating = true;
        int[] pos = fragment.navigationHistory.get(fragment.historyPointer);
        fragment.editor.setSelection(pos[0], pos[1]);
        fragment.isNavigating = false;
    }

    /** Moves the cursor to the start of the current line, recording the old position. */
    static void jumpToStartOfLine(UnifiedEditorFragment fragment) {
        Cursor c = fragment.editor.getCursor();
        recordPosition(fragment, c.getLeftLine(), c.getLeftColumn());
        fragment.editor.setSelection(c.getLeftLine(), 0);
    }

    /** Moves the cursor to the end of the current line, recording the old position. */
    static void jumpToEndOfLine(UnifiedEditorFragment fragment) {
        Cursor c = fragment.editor.getCursor();
        recordPosition(fragment, c.getLeftLine(), c.getLeftColumn());
        fragment.editor.setSelection(c.getLeftLine(), fragment.editor.getText().getColumnCount(c.getLeftLine()));
    }

}

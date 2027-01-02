package io.github.abdurazaaqmohammed.ui.editor.diff;

/** One character boundary inside a visual row of a canvas diff pane. */
final class DualDiffCanvasSelectionPos implements Comparable<DualDiffCanvasSelectionPos> {
    final int lineIndex;
    final int visualRow;
    final int offset;

    DualDiffCanvasSelectionPos(int lineIndex, int visualRow, int offset) {
        this.lineIndex = lineIndex;
        this.visualRow = visualRow;
        this.offset = Math.max(0, offset);
    }

    @Override
    public int compareTo(DualDiffCanvasSelectionPos other) {
        if (visualRow != other.visualRow) return Integer.compare(visualRow, other.visualRow);
        return Integer.compare(offset, other.offset);
    }
}

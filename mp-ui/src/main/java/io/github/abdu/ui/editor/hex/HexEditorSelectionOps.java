package io.github.abdu.ui.editor.hex;

import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import io.github.abdurazaaqmohammed.MPManager.R;

import java.util.Locale;

// HexEditorActivity Byte selection state, drag gestures, hit-testing, cursor movement, row refresh, status line. Bodies move verbatim from HexEditorActivity.
public final class HexEditorSelectionOps {
    private HexEditorSelectionOps() {}

    static boolean isByteSelected(HexEditorActivity host, long offset) {
        return host.selStart >= 0 && offset >= host.selStart && offset <= host.selEnd;
    }

    public static void setCursor(HexEditorActivity host, long pos, boolean scroll) {
        long old = host.cursorPos;
        host.cursorPos = Math.max(0, Math.min(pos, Math.max(0, host.size - 1)));
        host.nibbleHigh = true;
        boolean windowChanged = host.viewport.ensureVisible(host.cursorPos);
        if (windowChanged) host.adapter.notifyDataSetChanged();
        refreshRows(host, old, host.cursorPos);
        if (scroll || windowChanged) host.layoutManager.scrollToPositionWithOffset(host.viewport.position(host.cursorPos), (int) (host.getResources().getDisplayMetrics().density * 80));
        updateStatus(host);
    }

    static void refreshRows(HexEditorActivity host, long... positions) {
        for (long p : positions) {
            long index = p / 8 - host.viewport.firstRow();
            if (index < 0 || index >= host.adapter.getItemCount()) continue;
            int row = (int) index;
            if (row >= 0 && row < host.adapter.getItemCount()) host.adapter.notifyItemChanged(row);
        }
        updateStatus(host);
    }

    public static void setSelectionRange(HexEditorActivity host, long start, long end) {
        start = Math.max(0, Math.min(start, host.size - 1));
        end = Math.max(0, Math.min(end, host.size - 1));
        if (start > end) {
            long t = start;
            start = end;
            end = t;
        }
        long oldStart = host.selStart, oldEnd = host.selEnd;
        host.selStart = start;
        host.selEnd = end;
        if (host.adapter != null) refreshRange(host, oldStart, oldEnd, start, end);
        updateStatus(host);
    }

    static void clearSelection(HexEditorActivity host) {
        if (host.selStart < 0) return;
        long s = host.selStart, e = host.selEnd;
        host.selStart = host.selEnd = -1;
        if (host.adapter != null) refreshRange(host, s, e, -1, -1);
        updateStatus(host);
    }

    /** Repaints every row covered by either the previous or the new selection. */
    static void refreshRange(HexEditorActivity host, long aStart, long aEnd, long bStart, long bEnd) {
        long lo = -1, hi = -1;
        if (aStart >= 0) {
            lo = Math.min(aStart, aEnd);
            hi = Math.max(aStart, aEnd);
        }
        if (bStart >= 0) {
            lo = lo < 0 ? Math.min(bStart, bEnd) : Math.min(lo, Math.min(bStart, bEnd));
            hi = hi < 0 ? Math.max(bStart, bEnd) : Math.max(hi, Math.max(bStart, bEnd));
        }
        if (hi < 0 || host.adapter == null) return;
        // Off-screen rows bind the current selection when scrolled into view.
        long firstRow = Math.max(host.layoutManager.findFirstVisibleItemPosition(), lo / 8 - host.viewport.firstRow());
        long lastRow = Math.min(host.layoutManager.findLastVisibleItemPosition(), hi / 8 - host.viewport.firstRow());
        if (firstRow >= 0 && lastRow >= firstRow && firstRow < host.adapter.getItemCount())
            host.adapter.notifyItemRangeChanged((int) firstRow, (int) (lastRow - firstRow + 1));
    }

    static void endSelectionDrag(HexEditorActivity host, boolean menuIfNoDrag) {
        host.dragHandler.removeCallbacks(host.dragAutoScroll);
        if (!host.selectionDrag) return;
        host.selectionDrag = false;
        if (menuIfNoDrag && !host.selectionIntercepted) {
            // Long press released without dragging: restore the previous
            // selection state and open the cell menu.
            if (host.selectionWasEmpty) clearSelection(host);
            HexEditorCellMenuOps.showCellMenu(host);
        }
        host.selectionIntercepted = false;
    }

    static void updateDragFocus(HexEditorActivity host) {
        long focus = byteAt(host, host.recycler, host.lastDragX, host.lastDragY);
        if (focus < 0) return;
        setSelectionRange(host, host.selectionAnchor, focus);
    }

    static void startAutoScrollIfNeeded(HexEditorActivity host) {
        int height = host.recycler.getHeight();
        if (height == 0) return;
        int edge = HexEditorInspectorOps.dp(host, 28);
        boolean inEdge = host.lastDragY < edge || host.lastDragY > height - edge;
        if (inEdge) host.dragHandler.removeCallbacks(host.dragAutoScroll);
        if (inEdge) host.dragHandler.postDelayed(host.dragAutoScroll, 40);
    }

    /** Maps recycler-local coordinates to the byte offset under the pointer. */
    static long byteAt(HexEditorActivity host, RecyclerView rv, float x, float y) {
        if (rv == null) return -1;
        View row = rv.findChildViewUnder(x, y);
        if (row == null) return -1;
        int pos = rv.getChildAdapterPosition(row);
        if (pos == RecyclerView.NO_POSITION) return -1;
        long rowStart = host.viewport.offset(pos);
        int[] rvLoc = new int[2];
        rv.getLocationOnScreen(rvLoc);
        int[] rowLoc = new int[2];
        row.getLocationOnScreen(rowLoc);
        float rowX = x + rvLoc[0] - rowLoc[0];

        View ascii = row.findViewById(R.id.asciiCell);
        if (ascii != null && ascii.getWidth() > 0 && rowX >= ascii.getLeft() && rowX < ascii.getRight()) {
            int col = (int) (((rowX - ascii.getLeft()) * 8) / ascii.getWidth());
            col = Math.max(0, Math.min(7, col));
            return Math.min(rowStart + col, host.size - 1);
        }
        long best = -1;
        long bestDist = Long.MAX_VALUE;
        int slop = HexEditorInspectorOps.dp(host, 4);
        if (!(row instanceof ViewGroup rowGroup)) return -1;
        for (int i = 0; i < rowGroup.getChildCount(); i++) {
            View child = rowGroup.getChildAt(i);
            if (!(child instanceof TextView) || !(child.getTag() instanceof Number)) continue;
            long dist = (long) Math.abs(rowX - (child.getLeft() + child.getRight()) / 2);
            if (rowX >= child.getLeft() - slop && rowX < child.getRight() + slop) dist = 0;
            if (dist < bestDist) {
                bestDist = dist;
                best = ((Number) child.getTag()).longValue();
            }
        }
        return best >= 0 ? Math.min(best, host.size - 1) : -1;
    }

    static int getSelectionColor(HexEditorActivity host) {
        return (HexEditorNavigationOps.getPrimaryColor(host) & 0x00FFFFFF) | 0x55000000;
    }

    static void updateStatus(HexEditorActivity host) {
        int val = HexEditorContentModelOps.readByte(host, host.cursorPos);
        String text = String.format(Locale.US, "Val: %02Xh  Pos: %Xh  Size: %Xh [HEX]",
                val == -1 ? 0 : val, host.cursorPos, host.size);
        if (host.selStart >= 0) {
            text += String.format(Locale.US, "  Sel: %Xh-%Xh (%d)", host.selStart, host.selEnd, host.selEnd - host.selStart + 1);
        }
        host.statusText.setText(text);
        if (host.readOnly) host.statusText.append("  " + host.getString(R.string.read_only));
        HexEditorInspectorOps.updateInspector(host);
    }
}

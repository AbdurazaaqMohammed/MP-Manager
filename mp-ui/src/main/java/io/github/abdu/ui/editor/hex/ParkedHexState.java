package io.github.abdu.ui.editor.hex;

import io.github.abdu.domain.editor.hex.HexHistory;
import io.github.abdu.ui.common.util.MinimizedEditors;
import java.util.List;
import java.util.TreeMap;

final class ParkedHexState implements MinimizedEditors.ParkedState {
    final TreeMap<Long, Integer> mods;
    final boolean structural;
    final long size;
    final long originalSize;
    final List<Chunk> chunks;
    final HexHistory.Snapshot history;
    final long cursorPos;
    final boolean nibbleHigh;
    final long selStart;
    final long selEnd;
    final boolean pendingRootWrite;
    final boolean readOnly;

    ParkedHexState(TreeMap<Long, Integer> mods, boolean structural, long size, long originalSize,
                   List<Chunk> chunks, HexHistory.Snapshot history,
                   long cursorPos, boolean nibbleHigh, long selStart, long selEnd,
                   boolean pendingRootWrite, boolean readOnly) {
        this.mods = mods;
        this.structural = structural;
        this.size = size;
        this.originalSize = originalSize;
        this.chunks = chunks;
        this.history = history;
        this.cursorPos = cursorPos;
        this.nibbleHigh = nibbleHigh;
        this.selStart = selStart;
        this.selEnd = selEnd;
        this.pendingRootWrite = pendingRootWrite;
        this.readOnly = readOnly;
    }

    @Override
    public void discard() {
        mods.clear();
        chunks.clear();
        history.discard();
    }
}

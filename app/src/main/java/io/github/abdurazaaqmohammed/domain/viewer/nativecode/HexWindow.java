package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

/** Raw bytes around a function file range for a hex grid preview. */
public final class HexWindow {
    public final long baseOffset;
    /** Valid bytes read; array length equals {@link #length}. */
    public final byte[] data;
    public final int length;
    public final long functionStart;
    public final long functionEnd;

    public HexWindow(long baseOffset, byte[] data, int length,
                     long functionStart, long functionEnd) {
        this.baseOffset = baseOffset;
        this.data = data == null ? new byte[0] : data;
        this.length = Math.max(0, Math.min(length, this.data.length));
        this.functionStart = functionStart;
        this.functionEnd = functionEnd;
    }

    public boolean isEmpty() {
        return length <= 0;
    }
}

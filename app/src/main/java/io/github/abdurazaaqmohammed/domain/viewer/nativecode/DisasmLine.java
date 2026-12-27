package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

/** One decoded instruction row: address, encoded size and printable text. */
public final class DisasmLine {
    public final long address;
    public final int size;
    public final String text;

    public DisasmLine(long address, int size, String text) {
        this.address = address;
        this.size = size;
        this.text = text == null ? "" : text;
    }

    @Override
    public String toString() {
        return Long.toHexString(address) + ": " + text;
    }
}

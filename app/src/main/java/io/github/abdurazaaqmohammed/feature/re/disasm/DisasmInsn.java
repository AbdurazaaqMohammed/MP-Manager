package io.github.abdurazaaqmohammed.feature.re.disasm;

/** One decoded instruction: address, encoded size and printable text. */
public final class DisasmInsn {
    public final long address;
    public final int size;
    public final String text;

    public DisasmInsn(long address, int size, String text) {
        this.address = address;
        this.size = size;
        this.text = text == null ? "" : text;
    }

    @Override
    public String toString() {
        return Long.toHexString(address) + ": " + text;
    }
}

package io.github.abdurazaaqmohammed.re.elf;

import java.util.Arrays;

/** One queued byte patch for an ELF file. */
public final class ElfPatch {
    public long id;
    public long offset;
    public byte[] original;
    public byte[] replacement;
    public String label;
    public boolean enabled = true;

    public ElfPatch() {
    }

    public ElfPatch(long id, long offset, byte[] original, byte[] replacement, String label) {
        this.id = id;
        this.offset = offset;
        this.original = original == null ? new byte[0] : original;
        this.replacement = replacement == null ? new byte[0] : replacement;
        this.label = label == null ? "" : label;
    }

    public long endOffset() {
        return offset + replacement.length;
    }

    public boolean overlaps(ElfPatch other) {
        if (other == null) return false;
        long aStart = offset, aEnd = endOffset();
        long bStart = other.offset, bEnd = other.endOffset();
        if (aEnd <= bStart || bEnd <= aStart) return false;
        return true;
    }

    public boolean matchesOriginal(byte[] current) {
        return original == null || Arrays.equals(original, current);
    }
}

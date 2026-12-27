package io.github.abdurazaaqmohammed.domain.compare.elf;

/** One header or count field row in the ELF summary. */
public final class ElfFieldChange {
    public final String label;
    public final String left;
    public final String right;

    public ElfFieldChange(String label, String left, String right) {
        this.label = label == null ? "" : label;
        this.left = left == null ? "" : left;
        this.right = right == null ? "" : right;
    }

    public boolean changed() {
        return !left.equals(right);
    }
}

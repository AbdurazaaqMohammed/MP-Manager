package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

/** One printable string found in an ELF binary. */
public final class ElfStringInfo {
    public final long vaddr;
    public final long fileOffset;
    public final String value;
    public final int length;

    public ElfStringInfo(long vaddr, long fileOffset, String value, int length) {
        this.vaddr = vaddr;
        this.fileOffset = fileOffset;
        this.value = value;
        this.length = length;
    }
}

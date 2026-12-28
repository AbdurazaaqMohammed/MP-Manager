package io.github.abdurazaaqmohammed.domain.compare.elf;

/** ELF section metadata snapshot. */
public final class ElfSectionInfo {
    public final String name;
    public final int index;
    public final int type;
    public final String flags;
    public final long addr;
    public final long size;

    public ElfSectionInfo(String name, int index, int type, String flags, long addr, long size) {
        this.name = name == null ? "" : name;
        this.index = index;
        this.type = type;
        this.flags = flags == null ? "" : flags;
        this.addr = addr;
        this.size = size;
    }
}

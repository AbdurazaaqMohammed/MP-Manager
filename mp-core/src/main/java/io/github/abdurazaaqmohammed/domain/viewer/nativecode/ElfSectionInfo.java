package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

/** Read-only ELF section header facts. */
public final class ElfSectionInfo {
    public final int index;
    public final String name;
    public final int type;
    public final long flags;
    public final long addr;
    public final long offset;
    public final long size;
    public final long entsize;
    public final String flagsText;

    public ElfSectionInfo(int index, String name, int type, long flags,
                          long addr, long offset, long size, long entsize,
                          String flagsText) {
        this.index = index;
        this.name = name;
        this.type = type;
        this.flags = flags;
        this.addr = addr;
        this.offset = offset;
        this.size = size;
        this.entsize = entsize;
        this.flagsText = flagsText == null ? "" : flagsText;
    }

    public String flagsToString() {
        return flagsText;
    }
}

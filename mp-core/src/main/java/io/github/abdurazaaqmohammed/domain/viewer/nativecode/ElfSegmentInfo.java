package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

/** Read-only ELF program header (segment) facts. */
public final class ElfSegmentInfo {
    public final int type;
    public final String typeName;
    public final int flags;
    public final long offset;
    public final long vaddr;
    public final long paddr;
    public final long filesz;
    public final long memsz;
    public final long align;

    public ElfSegmentInfo(int type, String typeName, int flags, long offset,
                          long vaddr, long paddr, long filesz, long memsz, long align) {
        this.type = type;
        this.typeName = typeName == null ? "" : typeName;
        this.flags = flags;
        this.offset = offset;
        this.vaddr = vaddr;
        this.paddr = paddr;
        this.filesz = filesz;
        this.memsz = memsz;
        this.align = align;
    }

    public String typeName() {
        return typeName;
    }
}

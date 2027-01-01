package io.github.abdurazaaqmohammed.domain.compare.elf;

/** ELF function metadata snapshot. */
public final class ElfFunctionInfo {
    public final String rawName;
    public final String displayName;
    public final long address;
    public final long size;
    public final int blocks;
    public final int instructions;
    public final boolean jni;

    public ElfFunctionInfo(String rawName, String displayName, long address, long size,
                           int blocks, int instructions, boolean jni) {
        this.rawName = rawName == null ? "" : rawName;
        this.displayName = displayName == null ? this.rawName : displayName;
        this.address = address;
        this.size = size;
        this.blocks = blocks;
        this.instructions = instructions;
        this.jni = jni;
    }
}

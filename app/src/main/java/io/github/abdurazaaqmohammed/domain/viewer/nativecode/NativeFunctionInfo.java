package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

/** One discovered function in an ELF executable section analysis. */
public final class NativeFunctionInfo {
    public final long address;
    public final long size;
    public final String rawName;
    public final String displayName;
    public final boolean exported;
    public final boolean jni;
    public final int blockCount;
    public final int instructionCount;

    public NativeFunctionInfo(long address, long size, String rawName,
                              String displayName, boolean exported, boolean jni,
                              int blockCount, int instructionCount) {
        this.address = address;
        this.size = size;
        this.rawName = rawName;
        this.displayName = displayName;
        this.exported = exported;
        this.jni = jni;
        this.blockCount = blockCount;
        this.instructionCount = instructionCount;
    }
}

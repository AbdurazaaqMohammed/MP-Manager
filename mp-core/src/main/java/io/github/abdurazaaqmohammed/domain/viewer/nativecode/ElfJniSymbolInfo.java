package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

/** One exported JNI entry point with its readable Java-side form. */
public final class ElfJniSymbolInfo {
    public final String rawName;
    public final String readable;
    public final String cppDemangled;
    public final long address;
    public final long size;

    public ElfJniSymbolInfo(String rawName, String readable, String cppDemangled,
                            long address, long size) {
        this.rawName = rawName;
        this.readable = readable;
        this.cppDemangled = cppDemangled;
        this.address = address;
        this.size = size;
    }
}

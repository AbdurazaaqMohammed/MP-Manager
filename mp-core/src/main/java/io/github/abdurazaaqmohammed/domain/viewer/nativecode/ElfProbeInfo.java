package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

/** Quick header-level architecture and decoder support facts for an ELF file. */
public final class ElfProbeInfo {
    public final boolean arm64;
    public final boolean supported;
    public final int machine;
    public final boolean is64;
    public final long entry;

    public ElfProbeInfo(boolean arm64, boolean supported, int machine,
                        boolean is64, long entry) {
        this.arm64 = arm64;
        this.supported = supported;
        this.machine = machine;
        this.is64 = is64;
        this.entry = entry;
    }
}

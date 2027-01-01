package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

/** One relocation entry from a SHT_REL/SHT_RELA section. */
public final class ElfRelocationInfo {
    public final String sectionName;
    public final long offset;
    public final long type;
    public final String typeName;
    public final int symbolIndex;
    public final String symbolName;
    public final long addend;
    public final boolean hasAddend;
    public final String targetSection;

    public ElfRelocationInfo(String sectionName, long offset, long type,
                             String typeName, int symbolIndex, String symbolName,
                             long addend, boolean hasAddend, String targetSection) {
        this.sectionName = sectionName;
        this.offset = offset;
        this.type = type;
        this.typeName = typeName;
        this.symbolIndex = symbolIndex;
        this.symbolName = symbolName == null ? "" : symbolName;
        this.addend = addend;
        this.hasAddend = hasAddend;
        this.targetSection = targetSection;
    }
}

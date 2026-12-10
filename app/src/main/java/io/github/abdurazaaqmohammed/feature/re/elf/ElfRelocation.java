package io.github.abdurazaaqmohammed.feature.re.elf;

/**
 * One relocation entry from a SHT_REL/SHT_RELA section (.rela.dyn, .rela.plt,
 * .rel.dyn, .rel.plt, ...). Read-only model; parsing lives in {@link ElfAnalysis}.
 */
public final class ElfRelocation {

    public final String sectionName;
    public final long offset;          // r_offset (virtual address of the patched slot)
    public final long type;            // architecture-specific relocation type
    public final String typeName;      // e.g. R_AARCH64_GLOB_DAT
    public final int symbolIndex;      // index into the linked symbol table
    public final String symbolName;    // resolved name, "" when symbolIndex == 0
    public final long addend;          // valid only when hasAddend
    public final boolean hasAddend;    // true for RELA sections
    public final String targetSection; // section containing the patched address, or null

    ElfRelocation(String sectionName, long offset, long type, String typeName,
                  int symbolIndex, String symbolName, long addend, boolean hasAddend,
                  String targetSection) {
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

    /** JUMP_SLOT-style relocation used by the PLT to resolve an imported function. */
    public boolean isJumpSlot() {
        return typeName.endsWith("_JUMP_SLOT");
    }

    /** GLOB_DAT/GLOB_DAT-style relocation that fills a GOT entry with a symbol address. */
    public boolean isGlobalData() {
        return typeName.endsWith("_GLOB_DAT");
    }

    public boolean isRelative() {
        return typeName.endsWith("_RELATIVE");
    }
}

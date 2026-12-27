package io.github.abdurazaaqmohammed.domain.compare.elf;

import java.util.ArrayList;
import java.util.List;

/** Plain data carrier for one analysed ELF input. */
public final class ElfSnapshot {
    public String label = "";
    public String path = "";
    public String arch = "";
    public String abi = "";
    public String buildId = "";
    public String sha256 = "";
    public boolean is64;
    public long entry;
    public long fileSize;
    public int functionCount;
    public int instructionCount;
    public final List<ElfSectionInfo> sections = new ArrayList<>();
    public final List<ElfSymbolInfo> symbols = new ArrayList<>();
    public final List<ElfFunctionInfo> functions = new ArrayList<>();

    public ElfSnapshot() {
    }
}

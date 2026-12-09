package io.github.abdurazaaqmohammed.feature.re.elf;

import io.github.abdurazaaqmohammed.feature.apk.nativelib.ElfParser;
import io.github.abdurazaaqmohammed.feature.arm64.util.CppDemangler;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Read-only analysis layer over the existing {@link ElfParser}. Adds what the
 * MCP tools never needed: relocations (REL/RELA), PLT/GOT visibility, GNU
 * symbol versioning, JNI export detection and demangled names. The parser
 * itself is left untouched so existing behaviour cannot regress.
 *
 * <p>Static analysis only. Nothing here loads or executes the inspected file.
 */
public final class ElfAnalysis implements AutoCloseable {

    private static final int MAX_SECTION_BYTES = 16 * 1024 * 1024;
    private static final int MAX_ENTRIES = 2_000_000;

    private final ElfParser elf;
    private final boolean ownsParser;

    private List<ElfRelocation> relocations;
    private List<ElfVersionInfo.Need> versionNeeds;
    private List<ElfVersionInfo.Definition> versionDefinitions;
    private List<JniSymbol> jniSymbols;
    private List<String> neededLibraries;

    /** One exported JNI entry point with its readable Java-side form. */
    public static final class JniSymbol {
        public final String rawName;
        public final String readable;
        public final String cppDemangled;
        public final long address;
        public final long size;

        JniSymbol(String rawName, String readable, String cppDemangled, long address, long size) {
            this.rawName = rawName;
            this.readable = readable;
            this.cppDemangled = cppDemangled;
            this.address = address;
            this.size = size;
        }
    }

    public ElfAnalysis(File file) throws IOException {
        this(new ElfParser(new RandomAccessFile(file, "r")), true);
    }

    /** Wraps a caller-owned parser; {@link #close()} will not close it. */
    public ElfAnalysis(ElfParser parser) {
        this(parser, false);
    }

    private ElfAnalysis(ElfParser parser, boolean ownsParser) {
        this.elf = parser;
        this.ownsParser = ownsParser;
    }

    public ElfParser parser() {
        return elf;
    }

    public String archName() {
        return ElfParser.machineName(elf.machine);
    }

    /** Android ABI folder name that matches the binary, or a generic label. */
    public String abiName() {
        switch (elf.machine) {
            case 0xB7: return "arm64-v8a";
            case 0x28: return elf.is64 ? "arm64-v8a" : "armeabi-v7a";
            case 0x03: return "x86";
            case 0x3E: return "x86_64";
            default: return archName();
        }
    }

    public String entryHex() {
        return "0x" + Long.toHexString(elf.entry);
    }

    public String buildId() throws IOException {
        return elf.buildId();
    }

    // ---------------------------------------------------------------- symbols

    public List<ElfParser.Symbol> dynamicSymbols() throws IOException {
        return elf.symbols(".dynsym");
    }

    public List<ElfParser.Symbol> exportedSymbols() throws IOException {
        List<ElfParser.Symbol> out = new ArrayList<>();
        for (ElfParser.Symbol s : dynamicSymbols()) {
            if (s.shndx != 0 && s.name != null && !s.name.isEmpty()
                    && (s.bind == 1 || s.bind == 2)
                    && s.type != 3 && s.type != 4) {
                out.add(s);
            }
        }
        return out;
    }

    public List<ElfParser.Symbol> importedSymbols() throws IOException {
        List<ElfParser.Symbol> out = new ArrayList<>();
        for (ElfParser.Symbol s : dynamicSymbols()) {
            if (s.shndx == 0 && s.name != null && !s.name.isEmpty() && (s.bind == 1 || s.bind == 2)) {
                out.add(s);
            }
        }
        return out;
    }

    /** Defined JNI entry points (Java_*, JNI_OnLoad/OnUnload), with readable forms. */
    public synchronized List<JniSymbol> jniSymbols() throws IOException {
        if (jniSymbols != null) return jniSymbols;
        List<JniSymbol> out = new ArrayList<>();
        collectJni(elf.symbols(".dynsym"), out);
        if (out.isEmpty()) collectJni(elf.symbols(".symtab"), out);
        jniSymbols = out;
        return out;
    }

    private static void collectJni(List<ElfParser.Symbol> symbols, List<JniSymbol> out) {
        for (ElfParser.Symbol s : symbols) {
            if (s.shndx == 0 || s.name == null || s.name.isEmpty()) continue;
            if (!isJniSymbol(s.name)) continue;
            String readable = CppDemangler.demangle(s.name);
            out.add(new JniSymbol(s.name, readable, CppDemangler.demangle(s.name), s.value, s.size));
        }
    }

    /** True for exported JNI entry-point names. */
    public static boolean isJniSymbol(String name) {
        if (name == null || name.isEmpty()) return false;
        return name.startsWith("Java_") || name.equals("JNI_OnLoad") || name.equals("JNI_OnUnload");
    }

    /** DT_NEEDED entries in file order. */
    public synchronized List<String> neededLibraries() throws IOException {
        if (neededLibraries != null) return neededLibraries;
        List<String> out = new ArrayList<>();
        ElfParser.Section dynamic = elf.section(".dynamic");
        ElfParser.Section dynstr = elf.section(".dynstr");
        if (dynamic == null || dynstr == null) {
            neededLibraries = out;
            return out;
        }
        byte[] str = readSection(dynstr, MAX_SECTION_BYTES);
        byte[] data = readSection(dynamic, MAX_SECTION_BYTES);
        int entSize = (int) (dynamic.entsize > 0 ? dynamic.entsize : (elf.is64 ? 16 : 8));
        int count = Math.min(data.length / Math.max(1, entSize), MAX_ENTRIES);
        ByteBuffer bb = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < count; i++) {
            int base = i * entSize;
            long tag = elf.is64 ? bb.getLong(base) : (bb.getInt(base) & 0xFFFFFFFFL);
            long value = elf.is64 ? bb.getLong(base + 8) : (bb.getInt(base + 4) & 0xFFFFFFFFL);
            if (tag == 0) break;
            if (tag == 1) { // DT_NEEDED
                String name = cstringAt(str, value);
                if (!name.isEmpty()) out.add(name);
            }
        }
        neededLibraries = out;
        return out;
    }

    // ------------------------------------------------------------ relocations

    public synchronized List<ElfRelocation> relocations() throws IOException {
        if (relocations != null) return relocations;
        List<ElfRelocation> out = new ArrayList<>();
        ElfParser.Section[] sections = elf.sections();
        Map<Integer, List<ElfParser.Symbol>> symbolCache = new LinkedHashMap<>();
        for (ElfParser.Section s : sections) {
            if (s.type != 4 /* SHT_RELA */ && s.type != 9 /* SHT_REL */) continue;
            boolean rela = s.type == 4;
            int defaultEnt = elf.is64 ? (rela ? 24 : 16) : (rela ? 12 : 8);
            int entSize = (int) (s.entsize > 0 ? s.entsize : defaultEnt);
            if (entSize < defaultEnt) entSize = defaultEnt;
            byte[] data = readSection(s, MAX_SECTION_BYTES);
            int count = Math.min(data.length / entSize, MAX_ENTRIES);
            List<ElfParser.Symbol> linked = linkedSymbols(s, sections, symbolCache);
            ByteBuffer bb = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
            for (int i = 0; i < count; i++) {
                int base = i * entSize;
                long offset;
                long info;
                long addend = 0;
                boolean hasAddend = rela;
                if (elf.is64) {
                    offset = bb.getLong(base);
                    info = bb.getLong(base + 8);
                    if (rela) addend = bb.getLong(base + 16);
                } else {
                    offset = bb.getInt(base) & 0xFFFFFFFFL;
                    info = bb.getInt(base + 4) & 0xFFFFFFFFL;
                    if (rela) addend = bb.getInt(base + 8);
                }
                int symIndex = elf.is64 ? (int) (info >>> 32) : (int) (info >>> 8);
                long type = elf.is64 ? (info & 0xFFFFFFFFL) : (info & 0xFF);
                String symName = "";
                if (symIndex > 0 && linked != null && symIndex < linked.size()) {
                    ElfParser.Symbol sym = linked.get(symIndex);
                    if (sym != null && sym.name != null) symName = sym.name;
                }
                out.add(new ElfRelocation(
                        s.name == null ? ("section " + s.index) : s.name,
                        offset,
                        type,
                        relocationTypeName(elf.machine, type),
                        symIndex,
                        symName,
                        addend,
                        hasAddend,
                        sectionContainingAddress(sections, offset)));
                if (out.size() >= MAX_ENTRIES) break;
            }
        }
        relocations = out;
        return out;
    }

    private List<ElfParser.Symbol> linkedSymbols(ElfParser.Section relocSection,
                                                 ElfParser.Section[] sections,
                                                 Map<Integer, List<ElfParser.Symbol>> cache) throws IOException {
        int link = (int) relocSection.link;
        if (link <= 0 || link >= sections.length) return null;
        if (cache.containsKey(link)) return cache.get(link);
        List<ElfParser.Symbol> parsed = elf.symbols(sections[link].name);
        cache.put(link, parsed);
        return parsed;
    }

    private static String sectionContainingAddress(ElfParser.Section[] sections, long addr) {
        for (ElfParser.Section s : sections) {
            if (s.addr != 0 && addr >= s.addr && addr < s.addr + Math.max(s.size, 1)) {
                return s.name;
            }
        }
        return null;
    }

    /** PLT relocations: imported functions resolved through .plt/.got.plt. */
    public List<ElfRelocation> pltRelocations() throws IOException {
        List<ElfRelocation> out = new ArrayList<>();
        for (ElfRelocation r : relocations()) {
            if (r.isJumpSlot()) out.add(r);
        }
        return out;
    }

    /** GOT data relocations (GLOB_DAT). */
    public List<ElfRelocation> gotRelocations() throws IOException {
        List<ElfRelocation> out = new ArrayList<>();
        for (ElfRelocation r : relocations()) {
            if (r.isGlobalData()) out.add(r);
        }
        return out;
    }

    /** Unique imported function names, in relocation order. */
    public List<String> importedFunctionNames() throws IOException {
        Set<String> seen = new LinkedHashSet<>();
        for (ElfRelocation r : relocations()) {
            if (!r.symbolName.isEmpty() && (r.isJumpSlot() || r.isGlobalData())) {
                seen.add(r.symbolName);
            }
        }
        return new ArrayList<>(seen);
    }

    // ------------------------------------------------------ symbol versioning

    public synchronized List<ElfVersionInfo.Need> versionNeeds() throws IOException {
        if (versionNeeds != null) return versionNeeds;
        ElfParser.Section sec = elf.section(".gnu.version_r");
        ElfParser.Section dynstr = elf.section(".dynstr");
        if (sec == null || dynstr == null) {
            versionNeeds = new ArrayList<>();
            return versionNeeds;
        }
        versionNeeds = parseVersionNeeds(readSection(sec, MAX_SECTION_BYTES),
                readSection(dynstr, MAX_SECTION_BYTES));
        return versionNeeds;
    }

    public synchronized List<ElfVersionInfo.Definition> versionDefinitions() throws IOException {
        if (versionDefinitions != null) return versionDefinitions;
        ElfParser.Section sec = elf.section(".gnu.version_d");
        ElfParser.Section dynstr = elf.section(".dynstr");
        if (sec == null || dynstr == null) {
            versionDefinitions = new ArrayList<>();
            return versionDefinitions;
        }
        versionDefinitions = parseVersionDefinitions(readSection(sec, MAX_SECTION_BYTES),
                readSection(dynstr, MAX_SECTION_BYTES));
        return versionDefinitions;
    }

    /** version index -> version name, merged from needs and definitions. */
    public Map<Integer, String> versionIndexNames() throws IOException {
        Map<Integer, String> out = new LinkedHashMap<>();
        for (ElfVersionInfo.Definition d : versionDefinitions()) out.put(d.index, d.name);
        for (ElfVersionInfo.Need n : versionNeeds()) {
            for (ElfVersionInfo.Need.Aux a : n.versions) out.put(a.index, a.name);
        }
        return out;
    }

    /** Static parser, public for fixture-driven unit tests. */
    public static List<ElfVersionInfo.Need> parseVersionNeeds(byte[] data, byte[] dynstr) {
        List<ElfVersionInfo.Need> out = new ArrayList<>();
        int pos = 0;
        int guard = 0;
        while (pos >= 0 && pos + 16 <= data.length && guard++ < 100_000) {
            int vnCnt = u16(data, pos + 2);
            long vnFile = u32(data, pos + 4);
            long vnAux = u32(data, pos + 8);
            long vnNext = u32(data, pos + 12);
            String library = cstringAt(dynstr, vnFile);
            List<ElfVersionInfo.Need.Aux> auxes = new ArrayList<>();
            int auxPos = pos + (int) vnAux;
            int auxGuard = 0;
            while (vnAux != 0 && auxPos >= 0 && auxPos + 16 <= data.length && auxGuard++ < vnCnt) {
                int flags = u16(data, auxPos + 4);
                int other = u16(data, auxPos + 6);
                long nameOff = u32(data, auxPos + 8);
                long next = u32(data, auxPos + 12);
                auxes.add(new ElfVersionInfo.Need.Aux(other & 0x7FFF,
                        cstringAt(dynstr, nameOff), (flags & 1) != 0, (flags & 2) != 0));
                if (next == 0) break;
                auxPos += (int) next;
            }
            if (!library.isEmpty() || !auxes.isEmpty()) {
                out.add(new ElfVersionInfo.Need(library, auxes));
            }
            if (vnNext == 0) break;
            pos += (int) vnNext;
        }
        return out;
    }

    /** Static parser, public for fixture-driven unit tests. */
    public static List<ElfVersionInfo.Definition> parseVersionDefinitions(byte[] data, byte[] dynstr) {
        List<ElfVersionInfo.Definition> out = new ArrayList<>();
        int pos = 0;
        int guard = 0;
        while (pos >= 0 && pos + 20 <= data.length && guard++ < 100_000) {
            int flags = u16(data, pos + 2);
            int ndx = u16(data, pos + 4);
            long aux = u32(data, pos + 12);
            long next = u32(data, pos + 16);
            String name = "";
            int auxPos = pos + (int) aux;
            if (aux != 0 && auxPos >= 0 && auxPos + 8 <= data.length) {
                name = cstringAt(dynstr, u32(data, auxPos));
            }
            out.add(new ElfVersionInfo.Definition(ndx & 0x7FFF, name, (flags & 1) != 0));
            if (next == 0) break;
            pos += (int) next;
        }
        return out;
    }

    // ------------------------------------------------------------ relocation names

    public static String relocationTypeName(int machine, long type) {
        int t = (int) type;
        switch (machine) {
            case 0xB7: return aarch64Reloc(t);
            case 0x28: return armReloc(t);
            case 0x3E: return x86_64Reloc(t);
            case 0x03: return x86Reloc(t);
            default: return "type 0x" + Long.toHexString(type);
        }
    }

    private static String aarch64Reloc(int t) {
        switch (t) {
            case 0: return "R_AARCH64_NONE";
            case 257: return "R_AARCH64_ABS64";
            case 258: return "R_AARCH64_ABS32";
            case 259: return "R_AARCH64_ABS16";
            case 260: return "R_AARCH64_PREL64";
            case 261: return "R_AARCH64_PREL32";
            case 262: return "R_AARCH64_PREL16";
            case 263: return "R_AARCH64_ADR_PREL_LO21";
            case 264: return "R_AARCH64_ADR_PREL_PG_HI21";
            case 265: return "R_AARCH64_ADR_PREL_PG_HI21_NC";
            case 266: return "R_AARCH64_ADD_ABS_LO12_NC";
            case 267: return "R_AARCH64_LDST8_ABS_LO12_NC";
            case 268: return "R_AARCH64_TSTBR14";
            case 269: return "R_AARCH64_CONDBR19";
            case 270: return "R_AARCH64_JUMP26";
            case 271: return "R_AARCH64_CALL26";
            case 272: return "R_AARCH64_LDST16_ABS_LO12_NC";
            case 273: return "R_AARCH64_LDST32_ABS_LO12_NC";
            case 274: return "R_AARCH64_LDST64_ABS_LO12_NC";
            case 275: return "R_AARCH64_LDST128_ABS_LO12_NC";
            case 1024: return "R_AARCH64_COPY";
            case 1025: return "R_AARCH64_GLOB_DAT";
            case 1026: return "R_AARCH64_JUMP_SLOT";
            case 1027: return "R_AARCH64_RELATIVE";
            case 1028: return "R_AARCH64_TLS_DTPMOD64";
            case 1029: return "R_AARCH64_TLS_DTPREL64";
            case 1030: return "R_AARCH64_TLS_TPREL64";
            case 1031: return "R_AARCH64_TLSDESC";
            case 1032: return "R_AARCH64_IRELATIVE";
            default: return "R_AARCH64_" + t;
        }
    }

    private static String armReloc(int t) {
        switch (t) {
            case 0: return "R_ARM_NONE";
            case 1: return "R_ARM_PC24";
            case 2: return "R_ARM_ABS32";
            case 3: return "R_ARM_REL32";
            case 4: return "R_ARM_PC13";
            case 5: return "R_ARM_ABS16";
            case 6: return "R_ARM_ABS12";
            case 7: return "R_ARM_THM_ABS5";
            case 8: return "R_ARM_ABS8";
            case 9: return "R_ARM_SBREL32";
            case 10: return "R_ARM_THM_PC22";
            case 11: return "R_ARM_THM_PC8";
            case 21: return "R_ARM_GLOB_DAT";
            case 22: return "R_ARM_JUMP_SLOT";
            case 23: return "R_ARM_RELATIVE";
            case 24: return "R_ARM_GOTOFF32";
            case 25: return "R_ARM_BASE_PREL";
            case 26: return "R_ARM_GOT_BREL";
            case 27: return "R_ARM_PLT32";
            case 28: return "R_ARM_CALL";
            case 29: return "R_ARM_JUMP24";
            case 30: return "R_ARM_THM_JUMP24";
            case 32: return "R_ARM_PREL31";
            case 33: return "R_ARM_MOVW_ABS_NC";
            case 34: return "R_ARM_MOVT_ABS";
            case 38: return "R_ARM_THM_CALL";
            case 39: return "R_ARM_THM_JUMP11";
            case 40: return "R_ARM_THM_JUMP8";
            case 41: return "R_ARM_TLS_GD32";
            case 42: return "R_ARM_TLS_LDM32";
            case 43: return "R_ARM_TLS_LDO32";
            case 44: return "R_ARM_TLS_IE32";
            case 45: return "R_ARM_TLS_LE32";
            case 46: return "R_ARM_TLS_LDO12";
            case 47: return "R_ARM_TLS_LE12";
            case 48: return "R_ARM_TLS_IE12GP";
            case 160: return "R_ARM_IRELATIVE";
            default: return "R_ARM_" + t;
        }
    }

    private static String x86_64Reloc(int t) {
        switch (t) {
            case 0: return "R_X86_64_NONE";
            case 1: return "R_X86_64_64";
            case 2: return "R_X86_64_PC32";
            case 3: return "R_X86_64_GOT32";
            case 4: return "R_X86_64_PLT32";
            case 5: return "R_X86_64_COPY";
            case 6: return "R_X86_64_GLOB_DAT";
            case 7: return "R_X86_64_JUMP_SLOT";
            case 8: return "R_X86_64_RELATIVE";
            case 9: return "R_X86_64_GOTPCREL";
            case 10: return "R_X86_64_32";
            case 11: return "R_X86_64_32S";
            case 12: return "R_X86_64_16";
            case 13: return "R_X86_64_PC16";
            case 14: return "R_X86_64_8";
            case 15: return "R_X86_64_PC8";
            case 16: return "R_X86_64_DTPMOD64";
            case 17: return "R_X86_64_DTPOFF64";
            case 18: return "R_X86_64_TPOFF64";
            case 19: return "R_X86_64_TLSGD";
            case 20: return "R_X86_64_TLSLD";
            case 21: return "R_X86_64_DTPOFF32";
            case 22: return "R_X86_64_GOTTPOFF";
            case 23: return "R_X86_64_TPOFF32";
            case 24: return "R_X86_64_PC64";
            case 25: return "R_X86_64_GOTOFF64";
            case 26: return "R_X86_64_GOTPC32";
            case 32: return "R_X86_64_32PLT";
            case 36: return "R_X86_64_GOTPCRELX";
            case 37: return "R_X86_64_REX_GOTPCRELX";
            case 41: return "R_X86_64_GOTPC32_TLSDESC";
            case 42: return "R_X86_64_TLSDESC_CALL";
            case 43: return "R_X86_64_TLSDESC";
            case 44: return "R_X86_64_IRELATIVE";
            default: return "R_X86_64_" + t;
        }
    }

    private static String x86Reloc(int t) {
        switch (t) {
            case 0: return "R_386_NONE";
            case 1: return "R_386_32";
            case 2: return "R_386_PC32";
            case 3: return "R_386_GOT32";
            case 4: return "R_386_PLT32";
            case 5: return "R_386_COPY";
            case 6: return "R_386_GLOB_DAT";
            case 7: return "R_386_JMP_SLOT";
            case 8: return "R_386_RELATIVE";
            case 9: return "R_386_GOTOFF";
            case 10: return "R_386_GOTPC";
            case 11: return "R_386_32PLT";
            case 14: return "R_386_TLS_TPOFF";
            case 15: return "R_386_TLS_IE";
            case 16: return "R_386_TLS_GOTIE";
            case 17: return "R_386_TLS_LE";
            case 18: return "R_386_TLS_GD";
            case 19: return "R_386_TLS_LDM";
            case 20: return "R_386_16";
            case 21: return "R_386_PC16";
            case 22: return "R_386_8";
            case 23: return "R_386_PC8";
            case 24: return "R_386_TLS_GD_32";
            case 25: return "R_386_TLS_GD_PUSH";
            case 26: return "R_386_TLS_GD_CALL";
            case 27: return "R_386_TLS_GD_POP";
            case 28: return "R_386_TLS_LDM_32";
            case 29: return "R_386_TLS_LDM_PUSH";
            case 30: return "R_386_TLS_LDM_CALL";
            case 31: return "R_386_TLS_LDM_POP";
            case 32: return "R_386_TLS_LDO_32";
            case 33: return "R_386_TLS_IE_32";
            case 34: return "R_386_TLS_LE_32";
            case 35: return "R_386_TLS_DTPMOD32";
            case 36: return "R_386_TLS_DTPOFF32";
            case 37: return "R_386_TLS_TPOFF32";
            case 38: return "R_386_SIZE32";
            case 39: return "R_386_TLS_GOTDESC";
            case 40: return "R_386_TLS_DESC_CALL";
            case 41: return "R_386_TLS_DESC";
            case 42: return "R_386_IRELATIVE";
            default: return "R_386_" + t;
        }
    }

    // ---------------------------------------------------------------- helpers

    private byte[] readSection(ElfParser.Section s, int cap) throws IOException {
        int len = (int) Math.min(Math.max(0, s.size), cap);
        if (len <= 0) return new byte[0];
        return elf.readBytes(s.offset, len);
    }

    private static int u16(byte[] d, int off) {
        return (d[off] & 0xFF) | ((d[off + 1] & 0xFF) << 8);
    }

    private static long u32(byte[] d, int off) {
        return (d[off] & 0xFFL)
                | ((d[off + 1] & 0xFFL) << 8)
                | ((d[off + 2] & 0xFFL) << 16)
                | ((d[off + 3] & 0xFFL) << 24);
    }

    private static String cstringAt(byte[] data, long off) {
        if (data == null || off < 0 || off >= data.length) return "";
        int start = (int) off;
        int end = start;
        while (end < data.length && data[end] != 0) end++;
        return new String(data, start, end - start, StandardCharsets.UTF_8);
    }

    @Override
    public void close() throws IOException {
        if (ownsParser) elf.close();
    }
}

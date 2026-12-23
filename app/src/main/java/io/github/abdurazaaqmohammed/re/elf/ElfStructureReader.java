package io.github.abdurazaaqmohammed.re.elf;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.feature.apk.nativelib.ElfParser;

/**
 * Lazy ELF data provider for the SO editor. It reads cheap counts from the
 * ELF header, section headers and dynamic table. It builds full category
 * entry lists only when the caller expands that category.
 */
public final class ElfStructureReader {

    private static final int SHT_NOTE = 7;
    private static final int SHT_NOBITS = 8;
    private static final int SHT_REL = 9;
    private static final int SHT_RELA = 4;
    private static final int PT_LOAD = 1;
    private static final int PT_NOTE = 4;
    private static final int PT_GNU_STACK = 0x6474e551;
    private static final int PT_GNU_RELRO = 0x6474e552;
    private static final int PT_GNU_EH_FRAME = 0x6474e550;

    private final File file;

    public ElfStructureReader(File file) {
        this.file = file;
    }

    public File file() {
        return file;
    }

    public static String cacheKey(File file) {
        return file.getAbsolutePath() + "|" + file.length() + "|" + file.lastModified();
    }

    // ------------------------------------------------------------------ header

    public ElfStructureData.HeaderInfo readHeader() throws IOException {
        ElfStructureData.HeaderInfo h = new ElfStructureData.HeaderInfo();
        h.fileSize = file.length();
        h.fileTime = file.lastModified();
        h.sha256 = sha256(file);
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            byte[] ident = new byte[16];
            raf.readFully(ident);
            if (ident[0] != 0x7F || ident[1] != 'E' || ident[2] != 'L' || ident[3] != 'F') {
                throw new IOException("Not an ELF file");
            }
            h.is64 = ident[4] == 2;
            h.littleEndian = ident[5] == 1;
            h.osAbi = ident[7] & 0xFF;
            raf.seek(16);
            h.elfType = readLe16(raf);
            h.machine = readLe16(raf);
            raf.seek(h.is64 ? 24 : 24);
            h.entry = h.is64 ? readLe64(raf) : (readLe32(raf) & 0xFFFFFFFFL);
        }
        h.className = h.is64 ? "ELF64" : "ELF32";
        h.archName = ElfParser.machineName(h.machine);
        if (h.archName == null || h.archName.equals("?")) {
            h.archName = "0x" + Integer.toHexString(h.machine);
        }
        h.endianName = h.littleEndian ? "Little endian" : "Big endian";
        switch (h.elfType) {
            case 1: h.typeName = "REL"; break;
            case 2: h.typeName = "EXEC"; break;
            case 3: h.typeName = "DYN"; break;
            case 4: h.typeName = "CORE"; break;
            default: h.typeName = "Unknown"; break;
        }
        if (!h.littleEndian) {
            return h;
        }
        try (ElfParser parser = openParser()) {
            ElfParser.Section[] sections = parser.sections();
            ElfParser.ProgramHeader[] segments = parser.segments();
            h.sectionCount = sections.length;
            h.segmentCount = segments.length;
            int ptr = parser.is64 ? 8 : 4;

            List<ElfParser.DynamicEntry> dyn = safeDynamicEntries(parser);
            long initSz = -1, finiSz = -1;
            ElfParser.Section initSec = null, finiSec = null;
            for (ElfParser.DynamicEntry d : dyn) {
                if (d.tag == 1) h.neededCount++;
                else if (d.tag == 27) initSz = d.value;
                else if (d.tag == 28) finiSz = d.value;
            }
            for (ElfParser.Section s : sections) {
                if ("init_array".equals(stripDots(s.name))) initSec = s;
                if ("fini_array".equals(stripDots(s.name))) finiSec = s;
            }
            if (initSz >= 0) h.initCount = (int) Math.min(initSz / ptr, Integer.MAX_VALUE);
            else if (initSec != null) h.initCount = (int) Math.min(initSec.size / ptr, Integer.MAX_VALUE);
            if (finiSz >= 0) h.finiCount = (int) Math.min(finiSz / ptr, Integer.MAX_VALUE);
            else if (finiSec != null) h.finiCount = (int) Math.min(finiSec.size / ptr, Integer.MAX_VALUE);

            ElfParser.Section dynsym = parser.section(".dynsym");
            ElfParser.Section symtab = parser.section(".symtab");
            ElfParser.Section symSec = dynsym != null ? dynsym : symtab;
            if (symSec != null) {
                int ent = (int) (symSec.entsize > 0 ? symSec.entsize : (parser.is64 ? 24 : 16));
                if (ent > 0) h.symbolCount = (int) Math.min(symSec.size / ent, Integer.MAX_VALUE);
            }
            if (dynsym != null) {
                int imported = 0;
                for (ElfParser.Symbol s : parser.symbols(".dynsym")) {
                    if (s.shndx == 0 && s.name != null && !s.name.isEmpty()
                            && (s.bind == 1 || s.bind == 2)) imported++;
                }
                h.importCount = imported;
            }

            long relocs = 0;
            for (ElfParser.Section s : sections) {
                if (s.type != SHT_RELA && s.type != SHT_REL) continue;
                boolean rela = s.type == SHT_RELA;
                int def = parser.is64 ? (rela ? 24 : 16) : (rela ? 12 : 8);
                int ent = (int) (s.entsize > 0 ? s.entsize : def);
                if (ent > 0) relocs += s.size / ent;
            }
            h.relocationCount = (int) Math.min(relocs, Integer.MAX_VALUE);
        }
        return h;
    }

    public static String sha256(File file) {
        try (java.io.FileInputStream in = new java.io.FileInputStream(file)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            byte[] d = md.digest();
            StringBuilder sb = new StringBuilder(d.length * 2);
            for (byte b : d) sb.append(String.format(Locale.US, "%02x", b & 0xFF));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private ElfParser openParser() throws IOException {
        return new ElfParser(new RandomAccessFile(file, "r"));
    }

    private static List<ElfParser.DynamicEntry> safeDynamicEntries(ElfParser parser) {
        try {
            return parser.dynamicEntries();
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    private static String stripDots(String name) {
        if (name == null) return "";
        int i = 0;
        while (i < name.length() && name.charAt(i) == '.') i++;
        return name.substring(i);
    }

    // -------------------------------------------------------------- categories

    public List<ElfStructureData.Entry> loadCategory(int category) throws IOException {
        try (ElfParser parser = openParser()) {
            switch (category) {
                case ElfStructureData.CAT_SECTIONS: return loadSections(parser);
                case ElfStructureData.CAT_SEGMENTS: return loadSegments(parser);
                case ElfStructureData.CAT_LIBRARIES: return loadLibraries(parser);
                case ElfStructureData.CAT_IMPORTS: return loadImports(parser);
                case ElfStructureData.CAT_SYMBOLS: return loadSymbols(parser);
                case ElfStructureData.CAT_RELOCATIONS: return loadRelocations(parser);
                case ElfStructureData.CAT_INIT_ARRAY:
                    return loadPointerArray(parser, ElfStructureData.CAT_INIT_ARRAY, 25, 27, ".init_array");
                case ElfStructureData.CAT_FINI_ARRAY:
                    return loadPointerArray(parser, ElfStructureData.CAT_FINI_ARRAY, 26, 28, ".fini_array");
                default:
                    return new ArrayList<>();
            }
        }
    }

    private List<ElfStructureData.Entry> loadSections(ElfParser parser) throws IOException {
        List<ElfStructureData.Entry> out = new ArrayList<>();
        for (ElfParser.Section s : parser.sections()) {
            ElfStructureData.Entry e = new ElfStructureData.Entry();
            e.category = ElfStructureData.CAT_SECTIONS;
            e.index = s.index;
            e.name = (s.name == null || s.name.isEmpty()) ? "NULL" : s.name;
            e.section = e.name;
            e.va = s.addr;
            e.offset = s.offset;
            e.size = s.size;
            e.hasVa = s.addr != 0;
            e.hasOffset = true;
            String typeName = sectionTypeName(s.type);
            e.subtitle = typeName + " \u00b7 " + s.flagsToString()
                    + (s.addr != 0 ? " \u00b7 VA " + formatHex(s.addr) : "")
                    + " \u00b7 OFF " + formatHex(s.offset) + " \u00b7 " + s.size + " B";
            e.detail("Index", String.valueOf(s.index));
            e.detail("Type", typeName + " (0x" + Integer.toHexString(s.type) + ")");
            e.detail("Flags", s.flagsToString() + " (0x" + Long.toHexString(s.flags) + ")");
            e.detail("Address", "0x" + Long.toHexString(s.addr));
            e.detail("Offset", "0x" + Long.toHexString(s.offset));
            e.detail("Size", s.size + " bytes");
            e.detail("Link", String.valueOf(s.link));
            e.detail("Info", String.valueOf(s.info));
            e.detail("Alignment", String.valueOf(s.addralign));
            e.detail("Entry size", String.valueOf(s.entsize));
            out.add(e);
        }
        return out;
    }

    private List<ElfStructureData.Entry> loadSegments(ElfParser parser) throws IOException {
        List<ElfStructureData.Entry> out = new ArrayList<>();
        int idx = 0;
        for (ElfParser.ProgramHeader ph : parser.segments()) {
            ElfStructureData.Entry e = new ElfStructureData.Entry();
            e.category = ElfStructureData.CAT_SEGMENTS;
            e.index = idx;
            e.name = ph.typeName() + " #" + idx;
            e.section = ph.typeName();
            e.va = ph.vaddr;
            e.offset = ph.offset;
            e.size = ph.filesz;
            e.hasVa = ph.vaddr != 0;
            e.hasOffset = true;
            e.subtitle = ph.flagsToString() + " \u00b7 OFF " + formatHex(ph.offset)
                    + " \u00b7 VA " + formatHex(ph.vaddr) + " \u00b7 filesz " + ph.filesz
                    + " \u00b7 memsz " + ph.memsz;
            e.detail("Index", String.valueOf(idx));
            e.detail("Type", ph.typeName() + " (0x" + Integer.toHexString(ph.type) + ")");
            e.detail("Permissions", ph.flagsToString());
            e.detail("Offset", "0x" + Long.toHexString(ph.offset));
            e.detail("Virtual address", "0x" + Long.toHexString(ph.vaddr));
            e.detail("Physical address", "0x" + Long.toHexString(ph.paddr));
            e.detail("File size", ph.filesz + " bytes");
            e.detail("Memory size", ph.memsz + " bytes");
            e.detail("Alignment", String.valueOf(ph.align));
            out.add(e);
            idx++;
        }
        return out;
    }

    private List<ElfStructureData.Entry> loadLibraries(ElfParser parser) throws IOException {
        List<ElfStructureData.Entry> out = new ArrayList<>();
        ElfParser.Section dynstr = parser.section(".dynstr");
        long dynstrOff = dynstr != null ? dynstr.offset : 0;
        int idx = 0;
        for (ElfParser.DynamicEntry d : safeDynamicEntries(parser)) {
            if (d.tag != 1) continue;
            ElfStructureData.Entry e = new ElfStructureData.Entry();
            e.category = ElfStructureData.CAT_LIBRARIES;
            e.index = idx;
            e.name = d.name != null ? d.name : "";
            e.section = "DYNAMIC";
            e.offset = dynstrOff + d.value;
            e.hasOffset = true;
            e.subtitle = "DT_NEEDED #" + idx + " \u00b7 dynstr+" + formatHex(d.value);
            e.detail("Index", String.valueOf(idx));
            e.detail("Dependency type", "DT_NEEDED");
            e.detail("Dependency order", String.valueOf(idx));
            e.detail("Dynamic string", e.name);
            e.detail("Dynamic string offset", "0x" + Long.toHexString(e.offset));
            out.add(e);
            idx++;
        }
        return out;
    }

    private List<ElfStructureData.Entry> loadImports(ElfParser parser) throws IOException {
        List<ElfStructureData.Entry> out = new ArrayList<>();
        int idx = 0;
        for (ElfParser.Symbol s : parser.symbols(".dynsym")) {
            if (s.shndx != 0 || s.name == null || s.name.isEmpty()) continue;
            if (s.bind != 1 && s.bind != 2) continue;
            out.add(symbolEntry(ElfStructureData.CAT_IMPORTS, idx++, s, parser, true));
        }
        return out;
    }

    private List<ElfStructureData.Entry> loadSymbols(ElfParser parser) throws IOException {
        List<ElfStructureData.Entry> out = new ArrayList<>();
        ElfParser.Section symSec = parser.section(".dynsym");
        if (symSec == null) symSec = parser.section(".symtab");
        if (symSec == null) return out;
        int idx = 0;
        for (ElfParser.Symbol s : parser.symbols(symSec.name)) {
            out.add(symbolEntry(ElfStructureData.CAT_SYMBOLS, idx++, s, parser, false));
        }
        return out;
    }

    private ElfStructureData.Entry symbolEntry(int category, int idx, ElfParser.Symbol s,
                                               ElfParser parser, boolean imported) {
        ElfStructureData.Entry e = new ElfStructureData.Entry();
        e.category = category;
        e.index = idx;
        e.name = (s.name == null || s.name.isEmpty()) ? "(null)" : s.name;
        e.section = imported ? "UND" : sectionNameForIndex(parser, s.shndx);
        e.va = s.value;
        e.size = s.size;
        e.hasVa = s.value != 0;
        e.hasOffset = false;
        boolean undef = s.shndx == 0;
        e.subtitle = "UND \u00b7 " + s.typeName() + " \u00b7 " + s.bindName()
                + (s.value != 0 ? " \u00b7 " + formatHex(s.value) : "")
                + (s.size > 0 ? " \u00b7 " + s.size + " B" : "");
        e.detail("Index", String.valueOf(idx));
        e.detail("Name", e.name);
        e.detail("Binding", s.bindName());
        e.detail("Type", s.typeName());
        e.detail("Section index", String.valueOf(s.shndx) + (undef ? " (UND)" : " (" + e.section + ")"));
        e.detail("Definition status", undef ? "Undefined (provided by another library)" : "Defined");
        e.detail("Value", "0x" + Long.toHexString(s.value));
        e.detail("Size", String.valueOf(s.size));
        return e;
    }

    private static String sectionNameForIndex(ElfParser parser, int shndx) {
        if (shndx == 0) return "UND";
        try {
            for (ElfParser.Section s : parser.sections()) {
                if (s.index == shndx) return (s.name == null || s.name.isEmpty()) ? ("SECTION " + shndx) : s.name;
            }
        } catch (Exception ignored) {
        }
        if (shndx == 0xFFF1) return "ABS";
        if (shndx == 0xFFF2) return "COMMON";
        return "SEC " + shndx;
    }

    private List<ElfStructureData.Entry> loadRelocations(ElfParser parser) throws IOException {
        List<ElfStructureData.Entry> out = new ArrayList<>();
        List<ElfRelocation> relocs = new ElfAnalysis(parser).relocations();
        int idx = 0;
        for (ElfRelocation r : relocs) {
            ElfStructureData.Entry e = new ElfStructureData.Entry();
            e.category = ElfStructureData.CAT_RELOCATIONS;
            e.index = idx++;
            e.section = r.sectionName == null ? "" : r.sectionName;
            e.name = (r.symbolName != null && !r.symbolName.isEmpty()) ? r.symbolName : r.typeName;
            long slotOff = -1;
            try {
                slotOff = parser.addrToOffset(r.offset);
            } catch (Exception ignored) {
            }
            e.offset = slotOff >= 0 ? slotOff : r.offset;
            e.hasOffset = true;
            e.va = r.offset;
            e.hasVa = true;
            e.subtitle = r.typeName + " \u00b7 slot " + formatHex(r.offset)
                    + (r.symbolName != null && !r.symbolName.isEmpty() ? " \u00b7 " + r.symbolName : "")
                    + (r.hasAddend ? " \u00b7 addend " + r.addend : "");
            e.detail("Index", String.valueOf(e.index));
            e.detail("Record source", e.section);
            e.detail("Relocation type", r.typeName + " (" + r.type + ")");
            e.detail("Slot VA", "0x" + Long.toHexString(r.offset));
            e.detail("Slot OFF", slotOff >= 0 ? "0x" + Long.toHexString(slotOff) : "unmapped");
            e.detail("Symbol index", String.valueOf(r.symbolIndex));
            e.detail("Target symbol", r.symbolName == null ? "" : r.symbolName);
            if (r.targetSection != null) e.detail("Target section", r.targetSection);
            if (r.hasAddend) e.detail("Addend", String.valueOf(r.addend));
            out.add(e);
        }
        return out;
    }

    private List<ElfStructureData.Entry> loadPointerArray(ElfParser parser, int category,
                                                          long addrTag, long sizeTag,
                                                          String sectionName) throws IOException {
        List<ElfStructureData.Entry> out = new ArrayList<>();
        int ptr = parser.is64 ? 8 : 4;
        long startVa = -1, byteSize = -1;
        for (ElfParser.DynamicEntry d : safeDynamicEntries(parser)) {
            if (d.tag == addrTag) startVa = d.value;
            else if (d.tag == sizeTag) byteSize = d.value;
        }
        ElfParser.Section sec = parser.section(sectionName);
        if (startVa < 0 && sec != null) startVa = sec.addr;
        if (byteSize < 0) {
            if (sec != null) byteSize = sec.size;
            else return out;
        }
        if (startVa < 0 || byteSize <= 0) return out;
        int count = (int) Math.min(byteSize / ptr, 200000);
        Map<Long, String> symbols = definedSymbolNames(parser);
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            long fileOff = parser.addrToOffset(startVa);
            if (fileOff < 0) return out;
            for (int i = 0; i < count; i++) {
                long slotVa = startVa + (long) i * ptr;
                long slotOff = fileOff + (long) i * ptr;
                if (slotOff + ptr > raf.length()) break;
                raf.seek(slotOff);
                long target = parser.is64 ? readLe64(raf) : (readLe32(raf) & 0xFFFFFFFFL);
                String sym = symbols.get(target);
                ElfStructureData.Entry e = new ElfStructureData.Entry();
                e.category = category;
                e.index = i;
                e.name = sym != null ? sym : (target == 0 ? "(null)" : "sub_" + Long.toHexString(target));
                e.section = sec != null ? sec.name : "";
                e.va = target;
                e.offset = slotOff;
                e.hasVa = true;
                e.hasOffset = true;
                e.size = ptr;
                e.subtitle = "slot " + formatHex(slotVa) + " \u00b7 target " + formatHex(target);
                e.detail("Slot index", String.valueOf(i));
                e.detail("Slot VA", "0x" + Long.toHexString(slotVa));
                e.detail("Slot OFF", "0x" + Long.toHexString(slotOff));
                e.detail("Pointer width", String.valueOf(ptr));
                e.detail("Target VA", "0x" + Long.toHexString(target));
                e.detail("Target function", sym != null ? sym : "(unresolved)");
                out.add(e);
            }
        }
        return out;
    }

    private Map<Long, String> definedSymbolNames(ElfParser parser) {
        Map<Long, String> map = new HashMap<>();
        try {
            for (String table : new String[]{".symtab", ".dynsym"}) {
                for (ElfParser.Symbol s : parser.symbols(table)) {
                    if (s.shndx == 0 || s.value == 0) continue;
                    if (s.name == null || s.name.isEmpty()) continue;
                    if (!map.containsKey(s.value)) map.put(s.value, s.name);
                }
            }
        } catch (Exception ignored) {
        }
        return map;
    }

    // --------------------------------------------------------------- dynamic

    public List<ElfStructureData.DynamicTag> dynamicTags() throws IOException {
        List<ElfStructureData.DynamicTag> out = new ArrayList<>();
        try (ElfParser parser = openParser()) {
            for (ElfParser.DynamicEntry d : safeDynamicEntries(parser)) {
                ElfStructureData.DynamicTag t = new ElfStructureData.DynamicTag();
                t.tag = d.tag;
                t.tagName = dynamicTagName(d.tag);
                t.value = d.value;
                t.resolved = resolveDynamicValue(d, parser);
                out.add(t);
            }
        }
        return out;
    }

    private static String resolveDynamicValue(ElfParser.DynamicEntry d, ElfParser parser) {
        switch ((int) d.tag) {
            case 1:
            case 14:
            case 15:
            case 29:
            case 0x7ffffffd:
            case 0x7fffffff:
                return d.name == null ? "" : d.name;
            case 30:
                return decodeFlags(d.value);
            case 0x6ffffffb:
                return decodeFlags1(d.value);
            case 24:
                return "BIND_NOW";
            case 22:
                return "TEXTREL";
            default:
                return "";
        }
    }

    private static String decodeFlags(long v) {
        List<String> parts = new ArrayList<>();
        if ((v & 0x1) != 0) parts.add("ORIGIN");
        if ((v & 0x2) != 0) parts.add("SYMBOLIC");
        if ((v & 0x4) != 0) parts.add("TEXTREL");
        if ((v & 0x8) != 0) parts.add("BIND_NOW");
        if ((v & 0x10) != 0) parts.add("STATIC_TLS");
        return join(parts);
    }

    private static String decodeFlags1(long v) {
        String[][] bits = {{"NOW", "0x1"}, {"GLOBAL", "0x2"}, {"GROUP", "0x4"}, {"NODELETE", "0x8"},
                {"LOADFLTR", "0x10"}, {"INITFIRST", "0x20"}, {"NOOPEN", "0x40"}, {"ORIGIN", "0x80"},
                {"DIRECT", "0x100"}, {"TRANS", "0x200"}, {"INTERPOSE", "0x400"}, {"NODEFLIB", "0x800"},
                {"NODUMP", "0x1000"}, {"CONFALT", "0x2000"}, {"ENDFILTEE", "0x4000"},
                {"DISPRELDNE", "0x8000"}, {"DISPRELPND", "0x10000"}, {"NODIRECT", "0x20000"},
                {"IGNMULDEF", "0x40000"}, {"NOKSYMS", "0x80000"}, {"NOHDR", "0x100000"},
                {"EDITED", "0x200000"}, {"NORELOC", "0x400000"}, {"SYMINTPOSE", "0x800000"},
                {"GLOBAUDIT", "0x1000000"}, {"SINGLETON", "0x2000000"}, {"STUB", "0x4000000"},
                {"PIE", "0x8000000"}};
        List<String> parts = new ArrayList<>();
        for (String[] b : bits) {
            if ((v & Long.decode(b[1])) != 0) parts.add(b[0]);
        }
        return join(parts);
    }

    private static String join(List<String> parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (sb.length() > 0) sb.append(" | ");
            sb.append(p);
        }
        return sb.toString();
    }

    private static String dynamicTagName(long tag) {
        switch ((int) tag) {
            case 0: return "DT_NULL";
            case 1: return "DT_NEEDED";
            case 2: return "DT_PLTRELSZ";
            case 3: return "DT_PLTGOT";
            case 4: return "DT_HASH";
            case 5: return "DT_STRTAB";
            case 6: return "DT_SYMTAB";
            case 7: return "DT_RELA";
            case 8: return "DT_RELASZ";
            case 9: return "DT_RELAENT";
            case 10: return "DT_STRSZ";
            case 11: return "DT_SYMENT";
            case 12: return "DT_INIT";
            case 13: return "DT_FINI";
            case 14: return "DT_SONAME";
            case 15: return "DT_RPATH";
            case 16: return "DT_SYMBOLIC";
            case 17: return "DT_REL";
            case 18: return "DT_RELSZ";
            case 19: return "DT_RELENT";
            case 20: return "DT_PLTREL";
            case 21: return "DT_DEBUG";
            case 22: return "DT_TEXTREL";
            case 23: return "DT_JMPREL";
            case 24: return "DT_BIND_NOW";
            case 25: return "DT_INIT_ARRAY";
            case 26: return "DT_FINI_ARRAY";
            case 27: return "DT_INIT_ARRAYSZ";
            case 28: return "DT_FINI_ARRAYSZ";
            case 29: return "DT_RUNPATH";
            case 30: return "DT_FLAGS";
            case 32: return "DT_PREINIT_ARRAY";
            case 33: return "DT_PREINIT_ARRAYSZ";
            case 0x6ffffef5: return "DT_GNU_HASH";
            case 0x6ffffff0: return "DT_VERSYM";
            case 0x6ffffff9: return "DT_RELACOUNT";
            case 0x6ffffffa: return "DT_RELCOUNT";
            case 0x6ffffffb: return "DT_FLAGS_1";
            case 0x6ffffffe: return "DT_VERNEED";
            case 0x6fffffff: return "DT_VERNEEDNUM";
            case 0x7ffffffd: return "DT_AUXILIARY";
            case 0x7fffffff: return "DT_FILTER";
            default: return "DT_0x" + Long.toHexString(tag);
        }
    }

    // ------------------------------------------------------------------ notes

    public List<ElfStructureData.NoteEntry> notes() throws IOException {
        List<ElfStructureData.NoteEntry> out = new ArrayList<>();
        Set<String> seenRanges = new LinkedHashSet<>();
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            try (ElfParser parser = openParser()) {
                boolean parsedSectionNotes = false;
                for (ElfParser.Section s : parser.sections()) {
                    if (s.type != SHT_NOTE || s.size <= 0) continue;
                    String rangeKey = s.offset + ":" + s.size;
                    if (!seenRanges.add(rangeKey)) continue;
                    parsedSectionNotes = true;
                    parseNotes(raf, s.offset, s.size, s.name == null ? "" : s.name, out);
                }
                if (!parsedSectionNotes) {
                    for (ElfParser.ProgramHeader ph : parser.segments()) {
                        if (ph.type != PT_NOTE || ph.filesz <= 0) continue;
                        String rangeKey = ph.offset + ":" + ph.filesz;
                        if (seenRanges.contains(rangeKey)) continue;
                        parseNotes(raf, ph.offset, ph.filesz, "PT_NOTE", out);
                    }
                }
                ElfParser.Section comment = parser.section(".comment");
                if (comment != null && comment.size > 0) {
                    int n = (int) Math.min(comment.size, 256 * 1024);
                    byte[] data = parser.readBytes(comment.offset, n);
                    for (String c : splitCStrings(data)) {
                        ElfStructureData.NoteEntry ne = new ElfStructureData.NoteEntry();
                        ne.section = ".comment";
                        ne.owner = "COMPILER";
                        ne.type = 0;
                        ne.typeName = "Compiler / linker comment";
                        ne.description = c;
                        ne.offset = (int) comment.offset;
                        ne.size = data.length;
                        out.add(ne);
                    }
                }
            }
        }
        return out;
    }

    private void parseNotes(RandomAccessFile raf, long start, long size, String section,
                            List<ElfStructureData.NoteEntry> out) throws IOException {
        long end = Math.min(start + size, raf.length());
        long pos = start;
        int guard = 0;
        while (pos + 12 <= end && guard++ < 4096) {
            raf.seek(pos);
            long namesz = readLe32(raf);
            long descsz = readLe32(raf);
            int type = (int) readLe32(raf);
            if (namesz > 4096 || descsz > 1024 * 1024) break;
            long nameOff = pos + 12;
            long descOff = nameOff + align4(namesz);
            if (descOff + descsz > end) break;
            byte[] nameBytes = new byte[(int) namesz];
            if (namesz > 0) {
                raf.seek(nameOff);
                raf.readFully(nameBytes);
            }
            int nl = 0;
            while (nl < nameBytes.length && nameBytes[nl] != 0) nl++;
            String owner = new String(nameBytes, 0, nl, StandardCharsets.US_ASCII);
            byte[] desc = new byte[(int) descsz];
            if (descsz > 0) {
                raf.seek(descOff);
                raf.readFully(desc);
            }
            ElfStructureData.NoteEntry ne = new ElfStructureData.NoteEntry();
            ne.section = section;
            ne.owner = owner;
            ne.type = type;
            ne.typeName = noteTypeName(owner, type);
            ne.description = describeNote(owner, type, desc);
            ne.hex = toHex(desc);
            ne.offset = (int) descOff;
            ne.size = (int) descsz;
            out.add(ne);
            pos = descOff + align4(descsz);
        }
    }

    private static String noteTypeName(String owner, int type) {
        if ("GNU".equals(owner)) {
            switch (type) {
                case 1: return "NT_GNU_ABI_TAG";
                case 3: return "NT_GNU_BUILD_ID";
                case 4: return "NT_GNU_GOLD_VERSION";
                case 5: return "NT_GNU_PROPERTY_TYPE_0";
                default: return "NT_GNU_" + type;
            }
        }
        if ("Android".equals(owner)) {
            if (type == 1) return "NT_ANDROID_TYPE_IDENT";
            return "NT_ANDROID_" + type;
        }
        return "NOTE_" + type + (owner.isEmpty() ? "" : " (" + owner + ")");
    }

    private static String describeNote(String owner, int type, byte[] desc) {
        if ("GNU".equals(owner) && type == 3) {
            return "Build ID " + toHex(desc);
        }
        if ("GNU".equals(owner) && type == 1 && desc.length >= 16) {
            long os = le32(desc, 0);
            long a = le32(desc, 4), b = le32(desc, 8), c = le32(desc, 12);
            String osName = os == 0 ? "Linux" : os == 1 ? "Hurd" : os == 2 ? "Solaris" : os == 3 ? "FreeBSD" : ("OS " + os);
            return "ABI tag: " + osName + " " + a + "." + b + "." + c;
        }
        if ("GNU".equals(owner) && type == 4) {
            return cstring(desc);
        }
        if ("Android".equals(owner) && type == 1 && desc.length >= 4) {
            long api = le32(desc, 0);
            String release = desc.length > 4 ? cstringRange(desc, 4, Math.min(desc.length, 24)) : "";
            String build = desc.length > 68 ? cstringRange(desc, 68, Math.min(desc.length, 132)) : "";
            StringBuilder sb = new StringBuilder("API ").append(api);
            if (!release.isEmpty()) sb.append(" \u00b7 NDK ").append(release);
            if (!build.isEmpty()) sb.append(" \u00b7 ").append(build);
            return sb.toString();
        }
        String s = cstring(desc);
        if (s.length() >= 4 && printableRatio(desc) > 0.85) return s;
        return toHex(desc);
    }

    private static String cstringRange(byte[] b, int from, int to) {
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < to && i < b.length; i++) {
            int c = b[i] & 0xFF;
            if (c == 0) break;
            if (c >= 0x20 && c < 0x7F) sb.append((char) c);
        }
        return sb.toString();
    }

    private static double printableRatio(byte[] b) {
        if (b.length == 0) return 0;
        int ok = 0, total = 0;
        for (byte x : b) {
            int c = x & 0xFF;
            if (c == 0) continue;
            total++;
            if (c >= 0x20 && c < 0x7F) ok++;
        }
        return total == 0 ? 0 : (double) ok / total;
    }

    private static String cstring(byte[] b) {
        int end = 0;
        while (end < b.length && b[end] != 0) end++;
        return new String(b, 0, end, StandardCharsets.UTF_8);
    }

    // ----------------------------------------------------------------- unwind

    public ElfStructureData.UnwindInfo unwind() throws IOException {
        ElfStructureData.UnwindInfo u = new ElfStructureData.UnwindInfo();
        try (ElfParser parser = openParser()) {
            ElfParser.Section eh = parser.section(".eh_frame");
            ElfParser.Section hdr = parser.section(".eh_frame_hdr");
            if (eh != null && eh.size > 0) {
                u.ehFramePresent = true;
                u.ehFrameOffset = eh.offset;
                u.ehFrameSize = eh.size;
                scanEhFrame(parser, eh, u);
            }
            if (hdr == null) {
                for (ElfParser.ProgramHeader ph : parser.segments()) {
                    if (ph.type == PT_GNU_EH_FRAME && ph.filesz > 0) {
                        u.ehFrameHdrPresent = true;
                        u.ehFrameHdrSize = ph.filesz;
                        parseEhFrameHdr(parser, ph.offset, ph.filesz, u);
                        break;
                    }
                }
            } else {
                u.ehFrameHdrPresent = true;
                u.ehFrameHdrSize = hdr.size;
                parseEhFrameHdr(parser, hdr.offset, hdr.size, u);
            }
        }
        return u;
    }

    private static void scanEhFrame(ElfParser parser, ElfParser.Section sec,
                                    ElfStructureData.UnwindInfo u) throws IOException {
        int len = (int) Math.min(sec.size, 32 * 1024 * 1024);
        byte[] data = parser.readBytes(sec.offset, len);
        int pos = 0;
        int guard = 0;
        while (pos + 4 <= data.length && guard++ < 2_000_000) {
            long recLen = le32(data, pos);
            int idOff;
            long total;
            if (recLen == 0) {
                pos += 4;
                continue;
            }
            if (recLen == 0xFFFFFFFFL) {
                if (pos + 12 > data.length) break;
                long len64 = le64(data, pos + 4);
                if (len64 < 0 || len64 > data.length) break;
                idOff = pos + 12;
                total = 12 + len64;
            } else {
                if (recLen > data.length) break;
                idOff = pos + 4;
                total = 4 + recLen;
            }
            if (idOff + 4 > data.length || total < 4) break;
            long id = le32(data, idOff);
            if (id == 0) u.cieCount++;
            else u.fdeCount++;
            if (total <= 0 || pos + total > data.length) break;
            pos += (int) total;
        }
    }

    private static void parseEhFrameHdr(ElfParser parser, long offset, long size,
                                        ElfStructureData.UnwindInfo u) throws IOException {
        byte[] b = parser.readBytes(offset, (int) Math.min(size, 64));
        if (b.length < 4) return;
        u.headerVersion = b[0] & 0xFF;
        int ptrEnc = b[1] & 0xFF;
        int countEnc = b[2] & 0xFF;
        int tableEnc = b[3] & 0xFF;
        u.ehFramePtrEnc = "0x" + Integer.toHexString(ptrEnc);
        u.fdeCountEnc = "0x" + Integer.toHexString(countEnc);
        u.tableEnc = "0x" + Integer.toHexString(tableEnc);
        int pos = 4;
        int ptrSize = encodedSize(ptrEnc);
        if (ptrSize < 0 || pos + ptrSize > b.length) return;
        pos += ptrSize;
        int countSize = encodedSize(countEnc);
        if (countSize <= 0 || pos + countSize > b.length) return;
        long count = decodeEncoded(b, pos, countEnc);
        u.tableFdeCount = count;
    }

    private static int encodedSize(int enc) {
        switch (enc & 0x0F) {
            case 0x00: return 8; // absptr, assume 64-bit target; adjusted below typically unused
            case 0x01: return -1; // uleb128 variable
            case 0x02: return 2;
            case 0x03: return 4;
            case 0x04: return 8;
            case 0x09: return -1;
            case 0x0A: return 2;
            case 0x0B: return 4;
            case 0x0C: return 8;
            default: return -1;
        }
    }

    private static long decodeEncoded(byte[] b, int pos, int enc) {
        int fmt = enc & 0x0F;
        switch (fmt) {
            case 0x00: return le64(b, pos);
            case 0x02: return (short) (le16(b, pos));
            case 0x03: return le32(b, pos);
            case 0x04: return le64(b, pos);
            case 0x0A: return (short) le16(b, pos);
            case 0x0B: return (int) le32(b, pos);
            case 0x0C: return le64(b, pos);
            case 0x01: {
                long v = 0; int shift = 0; int p = pos;
                while (p < b.length && shift < 64) {
                    int x = b[p++] & 0xFF;
                    v |= (long) (x & 0x7F) << shift;
                    if ((x & 0x80) == 0) break;
                    shift += 7;
                }
                return v;
            }
            default: return -1;
        }
    }

    // --------------------------------------------------------------- security

    public ElfStructureData.SecurityAudit securityAudit() throws IOException {
        ElfStructureData.SecurityAudit a = new ElfStructureData.SecurityAudit();
        try (ElfParser parser = openParser()) {
            ElfParser.ProgramHeader[] segments = parser.segments();
            ElfParser.Section[] sections = parser.sections();
            List<ElfParser.DynamicEntry> dyn = safeDynamicEntries(parser);
            Set<String> imports = new LinkedHashSet<>();
            for (ElfParser.Symbol s : parser.symbols(".dynsym")) {
                if (s.shndx == 0 && s.name != null && !s.name.isEmpty()) imports.add(s.name);
            }

            // PIE / DYN
            addCheck(a, "PIE / shared object", parser.elfType == 3 ? "PASS" : "WARN",
                    "ELF type is " + typeName(parser.elfType));

            // NX stack
            boolean stackSeg = false, stackExec = false;
            for (ElfParser.ProgramHeader ph : segments) {
                if (ph.type == PT_GNU_STACK) {
                    stackSeg = true;
                    stackExec = (ph.flags & 1) != 0;
                }
            }
            if (!stackSeg) addCheck(a, "NX stack (GNU_STACK)", "WARN", "No PT_GNU_STACK segment");
            else addCheck(a, "NX stack (GNU_STACK)", stackExec ? "FAIL" : "PASS",
                    stackExec ? "Stack segment is executable" : "Stack segment is not executable");

            // RELRO
            boolean relro = false;
            for (ElfParser.ProgramHeader ph : segments) {
                if (ph.type == PT_GNU_RELRO) relro = true;
            }
            boolean bindNow = false, textRel = false;
            List<String> searchPaths = new ArrayList<>();
            for (ElfParser.DynamicEntry d : dyn) {
                if (d.tag == 24) bindNow = true;
                else if (d.tag == 22) textRel = true;
                else if (d.tag == 15 || d.tag == 29) {
                    if (d.name != null && !d.name.isEmpty()) searchPaths.add(d.tag == 15 ? "RPATH " + d.name : "RUNPATH " + d.name);
                } else if (d.tag == 30) {
                    if ((d.value & 0x8) != 0) bindNow = true;
                    if ((d.value & 0x4) != 0) textRel = true;
                } else if (d.tag == 0x6ffffffb) {
                    if ((d.value & 0x1) != 0) bindNow = true;
                }
            }
            if (relro && bindNow) addCheck(a, "RELRO", "PASS", "Full RELRO (GNU_RELRO + BIND_NOW)");
            else if (relro) addCheck(a, "RELRO", "WARN", "Partial RELRO (GNU_RELRO without BIND_NOW)");
            else addCheck(a, "RELRO", "FAIL", "No GNU_RELRO segment");

            // W^X
            boolean wx = false;
            for (ElfParser.ProgramHeader ph : segments) {
                if (ph.type == PT_LOAD && (ph.flags & 2) != 0 && (ph.flags & 1) != 0) wx = true;
            }
            addCheck(a, "Writable + executable segments", wx ? "FAIL" : "PASS",
                    wx ? "A PT_LOAD segment is both writable and executable" : "No W+X PT_LOAD segment");

            // Stack canary
            boolean canary = imports.contains("__stack_chk_fail") || imports.contains("__stack_chk_guard");
            addCheck(a, "Stack canary", canary ? "PASS" : "WARN",
                    canary ? "Imports __stack_chk_fail / __stack_chk_guard" : "No stack protector imports found");

            // FORTIFY
            int fortified = 0;
            for (String imp : imports) {
                if (imp.endsWith("_chk") && !imp.startsWith("__stack_chk")) fortified++;
            }
            addCheck(a, "FORTIFY_SOURCE", fortified > 0 ? "PASS" : "INFO",
                    fortified > 0 ? (fortified + " fortified libc imports") : "No fortified libc imports found");

            // Text relocations
            addCheck(a, "Text relocations", textRel ? "FAIL" : "PASS",
                    textRel ? "DT_TEXTREL / DF_TEXTREL is set" : "No text relocations");

            // RPATH / RUNPATH
            addCheck(a, "RPATH / RUNPATH", searchPaths.isEmpty() ? "PASS" : "WARN",
                    searchPaths.isEmpty() ? "No hard-coded library search path" : join(searchPaths));

            // Entropy
            a.overallEntropy = fileEntropy(file);
            List<ElfStructureData.EntropyRow> rows = new ArrayList<>();
            for (ElfParser.Section s : sections) {
                if (s.type == SHT_NOBITS || s.size < 32) continue;
                int readLen = (int) Math.min(s.size, 4 * 1024 * 1024);
                if (s.offset < 0 || s.offset >= file.length()) continue;
                byte[] data = parser.readBytes(s.offset, readLen);
                if (data.length < 32) continue;
                ElfStructureData.EntropyRow row = new ElfStructureData.EntropyRow();
                row.name = s.name == null || s.name.isEmpty() ? ("section " + s.index) : s.name;
                row.size = s.size;
                row.entropy = entropy(data);
                row.flags = s.flagsToString();
                rows.add(row);
            }
            Collections.sort(rows, (x, y) -> Double.compare(y.entropy, x.entropy));
            for (int i = 0; i < rows.size() && i < 8; i++) a.entropies.add(rows.get(i));
            boolean packedExec = false;
            for (ElfParser.Section s : sections) {
                if ((s.flags & 4) == 0 || s.name == null) continue;
                for (ElfStructureData.EntropyRow r : rows) {
                    if (s.name.equals(r.name) && r.entropy > 7.2) packedExec = true;
                }
            }
            addCheck(a, "Section entropy", packedExec ? "WARN" : "PASS",
                    packedExec ? "An executable section has entropy above 7.2" :
                            String.format(Locale.US, "Overall file entropy %.3f", a.overallEntropy));

            for (ElfStructureData.SecurityCheck c : a.checks) {
                if ("PASS".equals(c.status)) a.passCount++;
                else if ("WARN".equals(c.status)) a.warnCount++;
                else if ("FAIL".equals(c.status)) a.failCount++;
            }
            int judged = a.passCount + a.warnCount + a.failCount;
            a.score = judged == 0 ? 0 : (int) Math.round(100.0 * a.passCount / judged);
        }
        return a;
    }

    private static void addCheck(ElfStructureData.SecurityAudit a, String name, String status, String detail) {
        ElfStructureData.SecurityCheck c = new ElfStructureData.SecurityCheck();
        c.name = name;
        c.status = status;
        c.detail = detail;
        a.checks.add(c);
    }

    private static String typeName(int t) {
        switch (t) {
            case 1: return "REL";
            case 2: return "EXEC";
            case 3: return "DYN";
            case 4: return "CORE";
            default: return "0x" + Integer.toHexString(t);
        }
    }

    private static double fileEntropy(File file) {
        int[] hist = new int[256];
        long total = 0;
        try (java.io.FileInputStream in = new java.io.FileInputStream(file)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                for (int i = 0; i < n; i++) hist[buf[i] & 0xFF]++;
                total += n;
            }
        } catch (IOException e) {
            return 0;
        }
        if (total == 0) return 0;
        double h = 0;
        for (int c : hist) {
            if (c == 0) continue;
            double p = (double) c / total;
            h -= p * (Math.log(p) / Math.log(2));
        }
        return h;
    }

    public static double entropy(byte[] data) {
        if (data == null || data.length == 0) return 0;
        int[] hist = new int[256];
        for (byte b : data) hist[b & 0xFF]++;
        double h = 0;
        for (int c : hist) {
            if (c == 0) continue;
            double p = (double) c / data.length;
            h -= p * (Math.log(p) / Math.log(2));
        }
        return h;
    }

    // ---------------------------------------------------------------- flutter

    public ElfStructureData.SnapshotInfo flutterSnapshot() throws IOException {
        ElfStructureData.SnapshotInfo info = new ElfStructureData.SnapshotInfo();
        String lowerName = file.getName().toLowerCase(Locale.ROOT);
        if (lowerName.contains("libflutter")) info.evidence.add("File name " + file.getName());
        if (lowerName.contains("libapp")) info.evidence.add("File name " + file.getName());
        boolean aotSnapshotToken = false;
        boolean flutterToken = false;
        boolean dartToken = false;
        try (ElfParser parser = openParser()) {
            ElfParser.Section[] sections = parser.sections();
            for (ElfParser.Section s : sections) {
                String sn = s.name == null ? "" : s.name.toLowerCase(Locale.ROOT);
                if (sn.contains("dart") || sn.contains("snapshot")) {
                    info.evidence.add("Section " + s.name);
                    dartToken = true;
                }
            }
            for (ElfParser.DynamicEntry d : safeDynamicEntries(parser)) {
                if (d.tag == 14 && d.name != null) {
                    info.evidence.add("SONAME " + d.name);
                    if (d.name.toLowerCase(Locale.ROOT).contains("flutter")) flutterToken = true;
                    if (d.name.toLowerCase(Locale.ROOT).contains("libapp")) dartToken = true;
                }
            }
            int dartSymbols = 0, kDartSymbols = 0, flutterSymbols = 0;
            for (String table : new String[]{".dynsym", ".symtab"}) {
                for (ElfParser.Symbol s : parser.symbols(table)) {
                    if (s.name == null || s.name.isEmpty()) continue;
                    if (s.name.startsWith("Dart_") || s.name.startsWith("_Dart_")) dartSymbols++;
                    if (s.name.contains("_kDart")) kDartSymbols++;
                    if (s.name.toLowerCase(Locale.ROOT).contains("flutter")) flutterSymbols++;
                }
            }
            if (dartSymbols > 0) {
                info.evidence.add(dartSymbols + " Dart_* symbols");
                dartToken = true;
            }
            if (kDartSymbols > 0) {
                info.evidence.add(kDartSymbols + " _kDart* symbols");
                aotSnapshotToken = true;
            }
            if (flutterSymbols > 0) {
                info.evidence.add(flutterSymbols + " Flutter symbols");
                flutterToken = true;
            }
            String[] tokens = {
                    "_kDartIsolateSnapshotInstructions", "_kDartIsolateSnapshotData",
                    "_kDartVmSnapshotData", "_kDartVmSnapshotInstructions",
                    "vm_snapshot_data", "isolate_snapshot_data",
                    "Dart VM version", "Dart_Initialize", "flutter::", "Flutter Engine", "libflutter.so"
            };
            for (String sectionName : new String[]{".rodata", ".data", ".data.rel.ro"}) {
                ElfParser.Section sec = parser.section(sectionName);
                if (sec == null || sec.size <= 0) continue;
                int scanLen = (int) Math.min(sec.size, 16 * 1024 * 1024);
                byte[] data = parser.readBytes(sec.offset, scanLen);
                for (String token : tokens) {
                    byte[] tb = token.getBytes(StandardCharsets.US_ASCII);
                    if (indexOf(data, tb, 0) >= 0) {
                        info.evidence.add(sectionName + " token \"" + token + "\"");
                        if (token.startsWith("_kDart") || token.contains("snapshot_data")) aotSnapshotToken = true;
                        if (token.toLowerCase(Locale.ROOT).contains("flutter") || token.contains("Flutter")) flutterToken = true;
                        if (token.startsWith("Dart")) dartToken = true;
                    }
                }
                if (info.sdkVersion.isEmpty()) {
                    info.sdkVersion = findVersionString(data);
                }
            }
        }
        boolean flutterNamed = lowerName.contains("libflutter");
        boolean appNamed = lowerName.contains("libapp");
        if (appNamed) {
            info.detected = true;
            info.kind = "Flutter AOT app library";
        } else if (flutterNamed || (flutterToken && aotSnapshotToken)) {
            info.detected = true;
            info.kind = aotSnapshotToken ? "Flutter engine (snapshot tokens)" : "Flutter engine library";
        } else if (aotSnapshotToken) {
            info.detected = true;
            info.kind = "Dart AOT snapshot";
        } else if (flutterToken) {
            info.detected = true;
            info.kind = "Flutter library";
        } else if (dartToken) {
            info.detected = true;
            info.kind = "Dart runtime / library";
        }
        if (!info.detected) info.kind = "Not detected";
        return info;
    }

    private static String findVersionString(byte[] data) {
        String[] needles = {"Dart VM version", "Dart SDK version", "Flutter "};
        for (String needle : needles) {
            byte[] nb = needle.getBytes(StandardCharsets.US_ASCII);
            int idx = indexOf(data, nb, 0);
            while (idx >= 0) {
                int end = idx;
                while (end < data.length && end - idx < 80) {
                    int c = data[end] & 0xFF;
                    if (c == 0) break;
                    if (c < 0x20 || c >= 0x7F) break;
                    end++;
                }
                String s = new String(data, idx, end - idx, StandardCharsets.US_ASCII).trim();
                int after = idx + needle.length();
                while (after < data.length && (data[after] == ' ' || data[after] == ':')) after++;
                boolean versionLike = after < data.length && data[after] >= '0' && data[after] <= '9';
                if (versionLike && s.length() <= 64) return s;
                idx = indexOf(data, nb, idx + 1);
            }
        }
        return "";
    }

    private static int indexOf(byte[] hay, byte[] needle, int from) {
        if (needle.length == 0 || from < 0 || from > hay.length - needle.length) return -1;
        outer:
        for (int i = from; i <= hay.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (hay[i + j] != needle[j]) continue outer;
            }
            return i;
        }
        return -1;
    }

    // ---------------------------------------------------------------- helpers

    public static String sectionTypeName(int type) {
        switch (type) {
            case 0: return "NULL";
            case 1: return "PROGBITS";
            case 2: return "SYMTAB";
            case 3: return "STRTAB";
            case 4: return "RELA";
            case 5: return "HASH";
            case 6: return "DYNAMIC";
            case 7: return "NOTE";
            case 8: return "NOBITS";
            case 9: return "REL";
            case 10: return "SHLIB";
            case 11: return "DYNSYM";
            case 14: return "INIT_ARRAY";
            case 15: return "FINI_ARRAY";
            case 16: return "PREINIT_ARRAY";
            case 17: return "GROUP";
            case 18: return "SYMTAB_SHNDX";
            case 0x6ffffff6: return "GNU_HASH";
            case 0x6ffffffe: return "VERNEED";
            case 0x6fffffff: return "VERSYM";
            case 0x6ffffffd: return "VERDEF";
            default: return "0x" + Integer.toHexString(type);
        }
    }

    public static String formatHex(long v) {
        if (v < 0) return "0x" + Long.toHexString(v);
        if (v <= 0xFFFFFFFFL) return String.format(Locale.US, "%08X", v);
        return Long.toHexString(v).toUpperCase(Locale.US);
    }

    private static List<String> splitCStrings(byte[] data) {
        List<String> out = new ArrayList<>();
        int start = -1;
        for (int i = 0; i <= data.length; i++) {
            int c = i < data.length ? data[i] & 0xFF : 0;
            boolean printable = c >= 0x20 && c < 0x7F;
            if (printable) {
                if (start < 0) start = i;
            } else {
                if (start >= 0 && i - start >= 3) {
                    out.add(new String(data, start, i - start, StandardCharsets.UTF_8));
                }
                start = -1;
            }
        }
        return out;
    }

    private static long align4(long v) {
        return (v + 3) & ~3L;
    }

    private static String toHex(byte[] b) {
        StringBuilder sb = new StringBuilder(b.length * 2);
        for (byte x : b) sb.append(String.format(Locale.US, "%02x", x & 0xFF));
        return sb.toString();
    }

    private static int readLe16(RandomAccessFile raf) throws IOException {
        return raf.read() | ((raf.read() & 0xFF) << 8);
    }

    private static long readLe32(RandomAccessFile raf) throws IOException {
        return (raf.read() & 0xFFL) | ((raf.read() & 0xFFL) << 8)
                | ((raf.read() & 0xFFL) << 16) | ((raf.read() & 0xFFL) << 24);
    }

    private static long readLe64(RandomAccessFile raf) throws IOException {
        long v = 0;
        for (int i = 0; i < 8; i++) v |= (raf.read() & 0xFFL) << (8 * i);
        return v;
    }

    private static int le16(byte[] b, int off) {
        return (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8);
    }

    private static long le32(byte[] b, int off) {
        return (b[off] & 0xFFL) | ((b[off + 1] & 0xFFL) << 8)
                | ((b[off + 2] & 0xFFL) << 16) | ((b[off + 3] & 0xFFL) << 24);
    }

    private static long le64(byte[] b, int off) {
        long v = 0;
        for (int i = 0; i < 8; i++) v |= (b[off + i] & 0xFFL) << (8 * i);
        return v;
    }
}

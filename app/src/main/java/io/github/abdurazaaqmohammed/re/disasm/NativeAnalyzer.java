package io.github.abdurazaaqmohammed.re.disasm;

import io.github.abdurazaaqmohammed.nativelib.ElfParser;
import io.github.abdurazaaqmohammed.re.api.DisasmInsn;
import io.github.abdurazaaqmohammed.re.arm64.util.CppDemangler;
import io.github.abdurazaaqmohammed.re.elf.ElfAnalysis;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Function/basic-block/cross-reference discovery over executable ELF sections.
 * Uses Capstone through {@link CapstoneBridge} when the native bridge loads,
 * with the app's pure-Java ARM/AArch64 decoders as the fallback. Other
 * machines degrade to raw bytes when no native decoder is present. Analysis is chunked with cancel checks; all
 * buffers are capped so a hostile or huge file cannot exhaust memory.
 *
 * <p>Static only: code bytes are decoded, never executed.
 */
public final class NativeAnalyzer {

    private static final int CHUNK_BYTES = 64 * 1024;
    private static final long MAX_EXEC_BYTES = 32L * 1024 * 1024;
    private static final int MAX_INSTRUCTIONS = 2_000_000;
    private static final int MAX_FUNCTIONS = 50_000;
    private static final int MAX_FUNCTION_BYTES = 1024 * 1024;

    public interface Progress {
        void onProgress(String stage, int percent);
    }

    public static final class CancelToken {
        private volatile boolean cancelled;

        public void cancel() {
            cancelled = true;
        }

        public boolean isCancelled() {
            return cancelled;
        }
    }

    public static final class BasicBlock {
        public final long start;
        public long end;
        public final List<DisasmInsn> instructions = new ArrayList<>();

        public BasicBlock(long start) {
            this.start = start;
            this.end = start;
        }
    }

    public static final class Function {
        public final long address;
        public long size;
        public final String rawName;
        public final String displayName;
        public final boolean exported;
        public final boolean jni;
        public final List<BasicBlock> blocks = new ArrayList<>();
        public int instructionCount;

        public Function(long address, long size, String rawName, String displayName,
                 boolean exported, boolean jni) {
            this.address = address;
            this.size = size;
            this.rawName = rawName;
            this.displayName = displayName;
            this.exported = exported;
            this.jni = jni;
        }
    }

    public static final class Xref {
        public static final int CALL = 0;
        public static final int BRANCH = 1;
        public static final int DATA = 2;

        public final long from;
        public final long to;
        public final int kind;

        Xref(long from, long to, int kind) {
            this.from = from;
            this.to = to;
            this.kind = kind;
        }
    }

    public static final class Result {
        public final List<Function> functions;
        public final List<Xref> xrefs;
        public final Map<Long, Function> byAddress;
        public final int instructionCount;
        public final int executableBytes;
        /** True when any executable bytes or instructions were omitted (global
         * byte cap, instruction cap, undecodable remainder, short read or
         * cancellation). Never reported complete when data was left out. */
        public final boolean truncated;
        /** Honest partial-coverage notes, e.g. ARM/Thumb mode that could not be
         * inferred for a section. Empty when coverage is fully determined. */
        public final List<String> limitations;
        /** True when an ARM section's instruction set mode is uncertain. */
        public final boolean armModeUncertain;

        Result(List<Function> functions, List<Xref> xrefs, Map<Long, Function> byAddress,
               int instructionCount, int executableBytes, boolean truncated,
               List<String> limitations) {
            this.functions = functions;
            this.xrefs = xrefs;
            this.byAddress = byAddress;
            this.instructionCount = instructionCount;
            this.executableBytes = executableBytes;
            this.truncated = truncated;
            this.limitations = limitations == null
                    ? Collections.<String>emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(limitations));
            boolean uncertain = false;
            for (String note : this.limitations) {
                if (note != null && note.contains("ARM/Thumb")) {
                    uncertain = true;
                    break;
                }
            }
            this.armModeUncertain = uncertain;
        }
    }

    /** One contiguous run of a section decoded in a single ARM mode. */
    private static final class Segment {
        final int start;
        final int end;
        final boolean thumb;
        final boolean data;

        Segment(int start, int end, boolean thumb, boolean data) {
            this.start = start;
            this.end = end;
            this.thumb = thumb;
            this.data = data;
        }
    }

    private static final class SectionCode {
        final ElfParser.Section section;
        final int bytesRead;
        final List<Segment> segments;
        final List<DisasmInsn> insns = new ArrayList<>();

        SectionCode(ElfParser.Section section, int bytesRead, List<Segment> segments) {
            this.section = section;
            this.bytesRead = bytesRead;
            this.segments = segments;
        }
    }

    /** ARM mapping symbol ($a/$t/$d) found in a symbol table. */
    private static final class MappingMarker {
        final long address;
        final char kind;

        MappingMarker(long address, char kind) {
            this.address = address;
            this.kind = kind;
        }
    }

    /** Function symbol used as ARM/Thumb evidence (odd value = Thumb). */
    private static final class FuncEvidence {
        final long address;
        final boolean thumb;

        FuncEvidence(long address, boolean thumb) {
            this.address = address;
            this.thumb = thumb;
        }
    }

    private NativeAnalyzer() {
    }

    public static Result analyze(ElfAnalysis analysis, Progress progress, CancelToken cancel)
            throws IOException {
        if (analysis == null) throw new IllegalArgumentException("analysis == null");
        Progress p = progress == null ? (stage, percent) -> { } : progress;
        CancelToken c = cancel == null ? new CancelToken() : cancel;

        final ElfParser elf = analysis.parser();
        final int machine = elf.machine;
        p.onProgress("Scanning sections", 0);

        final List<ElfParser.Symbol> dynSyms = analysis.dynamicSymbols();
        final List<ElfParser.Symbol> symtabSyms = elf.symbols(".symtab");
        final List<MappingMarker> markers = collectMappingMarkers(dynSyms, symtabSyms);
        final List<FuncEvidence> funcEvidence = collectFuncEvidence(dynSyms, symtabSyms);
        final List<String> limitations = new ArrayList<>();

        // Read every executable section up to the single global byte cap.
        // (An earlier version capped each section at 512KB yet reported the
        // result complete; sections are now streamed chunk-by-chunk during
        // decoding below, and any omitted byte flips `truncated`.)
        List<SectionCode> code = new ArrayList<>();
        long totalBytes = 0;
        long declaredExecBytes = 0;
        boolean truncated = false;
        for (ElfParser.Section s : elf.sections()) {
            if (s.type != 1 /* SHT_PROGBITS */ || (s.flags & 4 /* SHF_EXECINSTR */) == 0 || s.size == 0) continue;
            declaredExecBytes += s.size;
            if (c.isCancelled()) {
                truncated = true;
                break;
            }
            long remaining = MAX_EXEC_BYTES - totalBytes;
            if (remaining <= 0) {
                truncated = true;
                break;
            }
            int len = (int) Math.min(s.size, remaining);
            if (s.size > len) truncated = true;
            if (len <= 0) continue;
            List<Segment> segments = buildSegments(s, len, machine, markers, funcEvidence,
                    elf.entry, limitations);
            if (segments.isEmpty()) {
                truncated = true;
                continue;
            }
            code.add(new SectionCode(s, len, segments));
            totalBytes += len;
        }
        if (declaredExecBytes > MAX_EXEC_BYTES) truncated = true;

        // Decode incrementally, streaming 64KB chunks straight from the file:
        // each chunk advances by exactly the bytes the decoder consumed, so
        // 16-bit/32-bit Thumb instructions are never split across a chunk
        // boundary. A chunk never crosses an ARM-mode segment boundary.
        // Cancel is checked between chunks. No whole-section copy is held.
        long decodableBytes = 0;
        for (SectionCode sc : code) {
            for (Segment seg : sc.segments) {
                if (!seg.data) decodableBytes += (seg.end - seg.start);
            }
        }
        long decodedBytes = 0;
        int totalInsns = 0;
        for (SectionCode sc : code) {
            if (c.isCancelled()) {
                truncated = true;
                break;
            }
            for (Segment seg : sc.segments) {
                if (seg.data) continue;
                int off = seg.start;
                while (off < seg.end && !c.isCancelled() && totalInsns < MAX_INSTRUCTIONS) {
                    int len = Math.min(CHUNK_BYTES, seg.end - off);
                    byte[] chunk = elf.readBytes(sc.section.offset + off, len);
                    boolean shortRead = chunk.length < len;
                    if (chunk.length == 0) {
                        truncated = true;
                        break;
                    }
                    long vaddr = sc.section.addr + off;
                    List<DisasmInsn> decoded = NativeDisassembler.decode(machine, chunk, vaddr,
                            seg.thumb, MAX_INSTRUCTIONS - totalInsns);
                    if (decoded.isEmpty()) {
                        // Undecodable remainder of this segment is omitted.
                        truncated = true;
                        break;
                    }
                    sc.insns.addAll(decoded);
                    totalInsns += decoded.size();
                    DisasmInsn last = decoded.get(decoded.size() - 1);
                    long consumed = (last.address + last.size) - vaddr;
                    if (consumed <= 0 || consumed > chunk.length) {
                        truncated = true;
                        break;
                    }
                    off += (int) consumed;
                    decodedBytes += consumed;
                    if (decodableBytes > 0) {
                        p.onProgress("Decoding", 5 + (int) (75L * Math.min(decodedBytes, decodableBytes) / decodableBytes));
                    }
                    if (shortRead) {
                        truncated = true;
                        break;
                    }
                }
                if (c.isCancelled() || totalInsns >= MAX_INSTRUCTIONS) break;
            }
            if (totalInsns >= MAX_INSTRUCTIONS) break;
        }
        if (c.isCancelled()) truncated = true;
        if (totalInsns >= MAX_INSTRUCTIONS) truncated = true;
        if (decodedBytes < decodableBytes) truncated = true;
        p.onProgress("Collecting functions", 82);

        // Address -> instruction for range walking.
        TreeMap<Long, DisasmInsn> insnByAddress = new TreeMap<>();
        for (SectionCode sc : code) {
            for (DisasmInsn insn : sc.insns) {
                insnByAddress.put(insn.address, insn);
            }
        }

        // Seeds from symbol tables, entry point, and direct call targets.
        Map<Long, Function> seeds = new LinkedHashMap<>();
        Set<Long> callTargets = new LinkedHashSet<>();
        Map<Long, List<Xref>> xrefsByTarget = new LinkedHashMap<>();
        List<Xref> xrefs = new ArrayList<>();

        for (ElfParser.Symbol sym : dynSyms) {
            addSymbolSeed(seeds, sym, machine, true);
        }
        for (ElfParser.Symbol sym : symtabSyms) {
            addSymbolSeed(seeds, sym, machine, false);
        }
        long entry = normalize(machine, elf.entry);
        if (insnByAddress.containsKey(entry)) {
            seeds.putIfAbsent(entry, makeFunction(entry, 0, "entry", "entry", false, false));
        }

        int processed = 0;
        for (DisasmInsn insn : insnByAddress.values()) {
            if ((++processed & 0x3FFF) == 0) {
                if (c.isCancelled()) break;
                p.onProgress("Resolving references", 82 + (int) (8f * processed / Math.max(1, insnByAddress.size())));
            }
            String text = insn.text;
            String mnemonic = mnemonic(text);
            if (mnemonic == null) continue;
            if (isCall(mnemonic)) {
                long target = branchTarget(text);
                if (target > 0 && insnByAddress.containsKey(target)) {
                    callTargets.add(target);
                    Xref x = new Xref(insn.address, target, Xref.CALL);
                    xrefs.add(x);
                    xrefsByTarget.computeIfAbsent(target, k -> new ArrayList<>()).add(x);
                }
            } else if (isDirectBranch(mnemonic)) {
                long target = branchTarget(text);
                if (target > 0 && insnByAddress.containsKey(target)) {
                    Xref x = new Xref(insn.address, target, Xref.BRANCH);
                    xrefs.add(x);
                    xrefsByTarget.computeIfAbsent(target, k -> new ArrayList<>()).add(x);
                }
            } else if (mnemonic.equals("adr") || mnemonic.equals("adrp")) {
                long target = branchTarget(text);
                if (target > 0) {
                    Xref x = new Xref(insn.address, target, Xref.DATA);
                    xrefs.add(x);
                    xrefsByTarget.computeIfAbsent(target, k -> new ArrayList<>()).add(x);
                }
            }
        }

        for (Long target : callTargets) {
            if (seeds.size() >= MAX_FUNCTIONS) break;
            seeds.putIfAbsent(target, makeFunction(target, 0, synthName(target),
                    synthName(target), false, false));
        }

        // Build sorted ranges: symbol size when trustworthy, else next seed.
        List<Function> ordered = new ArrayList<>(seeds.values());
        ordered.sort(Comparator.comparingLong(f -> f.address));
        for (int i = 0; i < ordered.size(); i++) {
            Function f = ordered.get(i);
            long limit = i + 1 < ordered.size() ? ordered.get(i + 1).address : f.address + MAX_FUNCTION_BYTES;
            if (f.size <= 0 || f.address + f.size > limit) {
                f.size = Math.max(4, Math.min(limit - f.address, MAX_FUNCTION_BYTES));
            }
        }

        Map<Long, Function> byAddress = new HashMap<>();
        for (Function f : ordered) byAddress.put(f.address, f);

        // Sorted branch/call targets so per-function leader lookup stays cheap.
        TreeMap<Long, Boolean> targetIndex = new TreeMap<>();
        for (Long target : xrefsByTarget.keySet()) targetIndex.put(target, Boolean.TRUE);

        p.onProgress("Building blocks", 92);
        for (Function f : ordered) {
            if (c.isCancelled()) break;
            Set<Long> leaders = new HashSet<>();
            leaders.add(f.address);
            for (Long target : targetIndex.subMap(f.address, true, f.address + f.size, false).keySet()) {
                leaders.add(target);
            }
            buildBlocks(f, insnByAddress, leaders);
        }

        // Remove blocks/functions with no decoded instructions.
        List<Function> functions = new ArrayList<>();
        Map<Long, Function> finalByAddress = new HashMap<>();
        for (Function f : ordered) {
            if (f.instructionCount > 0) {
                functions.add(f);
                finalByAddress.put(f.address, f);
            }
        }

        p.onProgress("Done", 100);
        return new Result(functions, xrefs, finalByAddress, totalInsns,
                (int) Math.min(totalBytes, Integer.MAX_VALUE), truncated, limitations);
    }

    // ------------------------------------------------------- ARM mode segments

    private static List<MappingMarker> collectMappingMarkers(List<ElfParser.Symbol> a,
                                                             List<ElfParser.Symbol> b) {
        List<MappingMarker> out = new ArrayList<>();
        collectMappingMarkersFrom(a, out);
        collectMappingMarkersFrom(b, out);
        out.sort(Comparator.comparingLong((MappingMarker m) -> m.address)
                .thenComparingInt(m -> m.kind));
        List<MappingMarker> deduped = new ArrayList<>();
        for (MappingMarker m : out) {
            if (!deduped.isEmpty()) {
                MappingMarker last = deduped.get(deduped.size() - 1);
                if (last.address == m.address && last.kind == m.kind) continue;
            }
            deduped.add(m);
        }
        return deduped;
    }

    private static void collectMappingMarkersFrom(List<ElfParser.Symbol> symbols,
                                              List<MappingMarker> out) {
        if (symbols == null) return;
        for (ElfParser.Symbol sym : symbols) {
            if (sym == null || sym.name == null || sym.name.length() < 2) continue;
            String name = sym.name;
            if (name.charAt(0) != '$') continue;
            char kind = name.charAt(1);
            if (kind != 'a' && kind != 't' && kind != 'd') continue;
            if (name.length() > 2 && name.charAt(2) != '.') continue;
            out.add(new MappingMarker(sym.value & ~1L, kind));
        }
    }

    private static List<FuncEvidence> collectFuncEvidence(List<ElfParser.Symbol> a,
                                                          List<ElfParser.Symbol> b) {
        TreeMap<Long, Boolean> byAddress = new TreeMap<>();
        collectFuncEvidenceFrom(a, byAddress);
        collectFuncEvidenceFrom(b, byAddress);
        List<FuncEvidence> out = new ArrayList<>();
        for (Map.Entry<Long, Boolean> e : byAddress.entrySet()) {
            out.add(new FuncEvidence(e.getKey(), e.getValue()));
        }
        return out;
    }

    private static void collectFuncEvidenceFrom(List<ElfParser.Symbol> symbols,
                                            TreeMap<Long, Boolean> byAddress) {
        if (symbols == null) return;
        for (ElfParser.Symbol sym : symbols) {
            if (sym == null || sym.type != 2 /* FUNC */ || sym.shndx == 0 || sym.value == 0) continue;
            long masked = sym.value & ~1L;
            if (masked == 0) continue;
            byAddress.putIfAbsent(masked, (sym.value & 1L) != 0);
        }
    }

    /**
     * Splits one executable section into ARM/Thumb segments for EM_ARM.
     * Mapping symbols ($a/$t/$d) are authoritative and may appear mid-section;
     * without them, unanimous function-symbol LSB evidence decides the whole
     * section, mixed function evidence is segmented at function boundaries but
     * flagged, and absent evidence falls back to Thumb with an explicit
     * limitation note. Non-ARM machines get a single segment.
     */
    private static List<Segment> buildSegments(ElfParser.Section s, int bytesRead, int machine,
                                               List<MappingMarker> markers,
                                               List<FuncEvidence> funcs, long entry,
                                               List<String> limitations) {
        List<Segment> out = new ArrayList<>();
        long secStart = s.addr;
        long declaredEnd = s.addr + Math.max(0, s.size);
        long limitEnd = secStart + bytesRead;
        if (machine != 0x28) { // EM_ARM only has the ARM/Thumb split
            addSegment(out, secStart, declaredEnd, secStart, limitEnd, false, false);
            return out;
        }

        List<MappingMarker> inRange = new ArrayList<>();
        for (MappingMarker m : markers) {
            if (m.address >= secStart && m.address < declaredEnd) inRange.add(m);
        }
        List<FuncEvidence> funcsIn = new ArrayList<>();
        for (FuncEvidence f : funcs) {
            if (f.address >= secStart && f.address < declaredEnd) funcsIn.add(f);
        }
        String label = "ARM section " + (s.name != null ? s.name : ("#" + s.index));

        if (!inRange.isEmpty()) {
            long cursor = secStart;
            for (int i = 0; i < inRange.size(); i++) {
                MappingMarker m = inRange.get(i);
                if (m.address < cursor) continue;
                if (m.address > cursor) {
                    Boolean headMode = unanimousThumb(funcsIn, cursor, m.address);
                    if (headMode == null && entry >= cursor && entry < m.address) {
                        headMode = (entry & 1L) != 0;
                    }
                    if (headMode == null) {
                        headMode = m.kind != 'a';
                        addLimitation(limitations, label + ": ARM/Thumb mode before the first "
                                + "mapping symbol could not be determined; decoded as "
                                + (headMode ? "Thumb" : "ARM"));
                    }
                    addSegment(out, cursor, m.address, secStart, limitEnd, headMode, false);
                }
                long segEnd = i + 1 < inRange.size() ? inRange.get(i + 1).address : declaredEnd;
                if (m.kind == 'd') {
                    addSegment(out, m.address, segEnd, secStart, limitEnd, false, true);
                } else {
                    addSegment(out, m.address, segEnd, secStart, limitEnd, m.kind == 't', false);
                }
                cursor = Math.max(cursor, segEnd);
            }
            return out;
        }

        if (!funcsIn.isEmpty()) {
            Boolean all = unanimousThumb(funcsIn, secStart, declaredEnd);
            if (all != null) {
                addSegment(out, secStart, declaredEnd, secStart, limitEnd, all, false);
                return out;
            }
            addLimitation(limitations, label + ": mixed ARM/Thumb code without mapping symbols; "
                    + "ARM/Thumb modes inferred from function symbols only, gaps between "
                    + "functions may be decoded in the wrong mode");
            long cursor = secStart;
            boolean prevThumb = funcsIn.get(0).thumb;
            for (int i = 0; i < funcsIn.size(); i++) {
                FuncEvidence f = funcsIn.get(i);
                if (f.address > cursor) {
                    addSegment(out, cursor, f.address, secStart, limitEnd, prevThumb, false);
                }
                long segEnd = i + 1 < funcsIn.size() ? funcsIn.get(i + 1).address : declaredEnd;
                addSegment(out, f.address, segEnd, secStart, limitEnd, f.thumb, false);
                prevThumb = f.thumb;
                cursor = Math.max(cursor, segEnd);
            }
            return out;
        }

        long entryMasked = entry & ~1L;
        if (entry != 0 && entryMasked >= secStart && entryMasked < declaredEnd) {
            boolean thumb = (entry & 1L) != 0;
            addLimitation(limitations, label + ": ARM/Thumb mode inferred only from the entry "
                    + "point; sections without mapping or function symbols may contain the "
                    + "other mode");
            addSegment(out, secStart, declaredEnd, secStart, limitEnd, thumb, false);
            return out;
        }

        addLimitation(limitations, label + ": ARM/Thumb mode could not be determined (no mapping "
                + "or function symbols); assumed Thumb-2, ARM-mode code would be misdecoded");
        addSegment(out, secStart, declaredEnd, secStart, limitEnd, true, false);
        return out;
    }

    private static Boolean unanimousThumb(List<FuncEvidence> funcs, long from, long to) {
        Boolean value = null;
        for (FuncEvidence f : funcs) {
            if (f.address < from || f.address >= to) continue;
            if (value == null) {
                value = f.thumb;
            } else if (value != f.thumb) {
                return null;
            }
        }
        return value;
    }

    private static void addSegment(List<Segment> out, long from, long to, long secStart,
                                   long limitEnd, boolean thumb, boolean data) {
        long clippedFrom = Math.max(from, secStart);
        long clippedTo = Math.min(to, limitEnd);
        if (clippedTo <= clippedFrom) return;
        int start = (int) (clippedFrom - secStart);
        int end = (int) (clippedTo - secStart);
        if (!out.isEmpty()) {
            Segment last = out.get(out.size() - 1);
            if (last.end == start && last.thumb == thumb && last.data == data) {
                out.set(out.size() - 1, new Segment(last.start, end, thumb, data));
                return;
            }
        }
        out.add(new Segment(start, end, thumb, data));
    }

    private static void addLimitation(List<String> limitations, String note) {
        if (!limitations.contains(note)) limitations.add(note);
    }

    private static void addSymbolSeed(Map<Long, Function> seeds, ElfParser.Symbol sym,
                                      int machine, boolean dynamic) {
        if (sym == null || sym.type != 2 || sym.shndx == 0 || sym.name == null || sym.name.isEmpty()) return;
        long addr = normalize(machine, sym.value);
        if (addr == 0 || seeds.size() >= MAX_FUNCTIONS) return;
        if (seeds.containsKey(addr)) return;
        String display = CppDemangler.demangle(sym.name);
        seeds.put(addr, makeFunction(addr, sym.size, sym.name, display, dynamic,
                ElfAnalysis.isJniSymbol(sym.name)));
    }

    private static Function makeFunction(long address, long size, String raw, String display,
                                         boolean exported, boolean jni) {
        return new Function(address, size, raw, display, exported, jni);
    }

    private static void buildBlocks(Function f, TreeMap<Long, DisasmInsn> insns,
                                    Set<Long> leaders) {
        BasicBlock current = null;
        long end = f.address + f.size;
        for (Map.Entry<Long, DisasmInsn> e : insns.subMap(f.address, true, end, false).entrySet()) {
            DisasmInsn insn = e.getValue();
            if (current == null || (leaders.contains(insn.address) && insn.address != current.start)) {
                current = new BasicBlock(insn.address);
                f.blocks.add(current);
            }
            current.instructions.add(insn);
            current.end = insn.address + insn.size;
            f.instructionCount++;
            String mnemonic = mnemonic(insn.text);
            if (mnemonic != null && endsBlock(mnemonic)) {
                current = null;
            }
        }
        if (f.blocks.isEmpty()) f.size = 0;
    }

    // ------------------------------------------------------------ text helpers

    public static String mnemonic(String text) {
        if (text == null || text.isEmpty()) return null;
        int end = 0;
        while (end < text.length()) {
            char ch = text.charAt(end);
            if (ch == ' ' || ch == '\t') break;
            end++;
        }
        if (end == 0) return null;
        return text.substring(0, end).toLowerCase(java.util.Locale.ROOT);
    }

    /** Direct branch/call target parsed from the decoder's printed "0x..." operand. */
    public static long branchTarget(String text) {
        if (text == null) return -1;
        // Memory operands (x86 "call qword ptr [rip + 0x...]") are indirect.
        if (text.indexOf('[') >= 0) return -1;
        int idx = text.lastIndexOf("0x");
        if (idx < 0) return -1;
        int end = idx + 2;
        while (end < text.length() && isHex(text.charAt(end))) end++;
        if (end == idx + 2) return -1;
        try {
            return Long.parseLong(text.substring(idx + 2, end), 16);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static boolean isHex(char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    }

    public static boolean isCall(String mnemonic) {
        if (mnemonic == null) return false;
        if ("bl".equals(mnemonic) || "blx".equals(mnemonic) || "blr".equals(mnemonic)) return true;
        return mnemonic.startsWith("call"); // x86 call / callq / calll
    }

    static boolean isDirectBranch(String mnemonic) {
        if (mnemonic == null) return false;
        if ("b".equals(mnemonic) || "bl".equals(mnemonic) || "blx".equals(mnemonic)) return true;
        if (mnemonic.startsWith("b.")) return true;
        if (isArmConditionalBranch(mnemonic)) return true;
        if (mnemonic.startsWith("cbz") || mnemonic.startsWith("cbnz")
                || mnemonic.startsWith("tbz") || mnemonic.startsWith("tbnz")) return true;
        return isX86Jump(mnemonic);
    }

    public static boolean endsBlock(String mnemonic) {
        if (mnemonic == null) return false;
        if ("ret".equals(mnemonic) || mnemonic.startsWith("ret")) return true;
        if ("br".equals(mnemonic) || "bx".equals(mnemonic)) return true;
        if ("b".equals(mnemonic) || "b.".equals(mnemonic)) return true;
        if (mnemonic.startsWith("b.")) return true;
        if (isArmConditionalBranch(mnemonic)) return true;
        if (mnemonic.startsWith("cbz") || mnemonic.startsWith("cbnz")
                || mnemonic.startsWith("tbz") || mnemonic.startsWith("tbnz")) return true;
        if ("hlt".equals(mnemonic) || "ud2".equals(mnemonic)) return true;
        return isX86Jump(mnemonic);
    }

    /** ARM/Thumb "b<cond>" forms; explicit so x86 "bts"/"bt" never match. */
    private static boolean isArmConditionalBranch(String mnemonic) {
        switch (mnemonic) {
            case "beq": case "bne": case "bcs": case "bhs": case "bcc": case "blo":
            case "bmi": case "bpl": case "bvs": case "bvc": case "bhi": case "bls":
            case "bge": case "blt": case "bgt": case "ble": case "bal": case "bnv":
                return true;
            default:
                return false;
        }
    }

    /** Every x86 mnemonic starting with j is a jump; loop* are counted jumps. */
    private static boolean isX86Jump(String mnemonic) {
        if (mnemonic.startsWith("j") && mnemonic.length() > 1) return true;
        return mnemonic.startsWith("loop");
    }

    private static long normalize(int machine, long address) {
        return machine == 0x28 ? (address & ~1L) : address;
    }

    private static String synthName(long address) {
        return "sub_" + Long.toHexString(address);
    }

    /** Immutable view helper for callers that want xrefs grouped by source. */
    public static Map<Long, List<Xref>> groupBySource(List<Xref> xrefs) {
        Map<Long, List<Xref>> out = new LinkedHashMap<>();
        for (Xref x : xrefs) out.computeIfAbsent(x.from, k -> new ArrayList<>()).add(x);
        return out;
    }
    /** All functions sorted by address (defensive copy). */
    public static List<Function> sorted(List<Function> functions) {
        List<Function> copy = new ArrayList<>(functions);
        Collections.sort(copy, Comparator.comparingLong(f -> f.address));
        return copy;
    }
}

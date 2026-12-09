package io.github.abdurazaaqmohammed.feature.re.disasm;

import io.github.abdurazaaqmohammed.feature.apk.nativelib.ElfParser;
import io.github.abdurazaaqmohammed.feature.arm64.util.CppDemangler;
import io.github.abdurazaaqmohammed.feature.re.elf.ElfAnalysis;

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
        public final boolean truncated;

        Result(List<Function> functions, List<Xref> xrefs, Map<Long, Function> byAddress,
               int instructionCount, int executableBytes, boolean truncated) {
            this.functions = functions;
            this.xrefs = xrefs;
            this.byAddress = byAddress;
            this.instructionCount = instructionCount;
            this.executableBytes = executableBytes;
            this.truncated = truncated;
        }
    }

    private static final class SectionCode {
        final ElfParser.Section section;
        final byte[] bytes;
        final List<DisasmInsn> insns = new ArrayList<>();

        SectionCode(ElfParser.Section section, byte[] bytes) {
            this.section = section;
            this.bytes = bytes;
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

        List<SectionCode> code = new ArrayList<>();
        long totalBytes = 0;
        for (ElfParser.Section s : elf.sections()) {
            if (c.isCancelled()) break;
            if (s.type != 1 /* SHT_PROGBITS */ || (s.flags & 4 /* SHF_EXECINSTR */) == 0 || s.size == 0) continue;
            long remaining = MAX_EXEC_BYTES - totalBytes;
            if (remaining <= 0) break;
            int len = (int) Math.min(s.size, Math.min(remaining, CHUNK_BYTES * 8L));
            byte[] bytes = elf.readBytes(s.offset, len);
            if (bytes.length == 0) continue;
            code.add(new SectionCode(s, bytes));
            totalBytes += bytes.length;
        }

        // Decode incrementally: each chunk advances by exactly the bytes the
        // decoder consumed, so 16-bit/32-bit Thumb instructions are never split
        // across a chunk boundary. Cancel is checked between chunks.
        long totalExec = 0;
        for (SectionCode sc : code) totalExec += sc.bytes.length;
        long decodedBytes = 0;
        for (SectionCode sc : code) {
            if (c.isCancelled()) break;
            int off = 0;
            while (off < sc.bytes.length && !c.isCancelled()) {
                int len = Math.min(CHUNK_BYTES, sc.bytes.length - off);
                byte[] chunk = new byte[len];
                System.arraycopy(sc.bytes, off, chunk, 0, len);
                long vaddr = sc.section.addr + off;
                List<DisasmInsn> decoded = NativeDisassembler.decode(machine, chunk, vaddr,
                        machine == 0x28, MAX_INSTRUCTIONS - countInsns(code));
                if (decoded.isEmpty()) break;
                sc.insns.addAll(decoded);
                DisasmInsn last = decoded.get(decoded.size() - 1);
                long consumed = (last.address + last.size) - vaddr;
                if (consumed <= 0) break;
                off += (int) consumed;
                decodedBytes += consumed;
                if (totalExec > 0) {
                    p.onProgress("Decoding", 5 + (int) (75L * Math.min(decodedBytes, totalExec) / totalExec));
                }
                if (countInsns(code) >= MAX_INSTRUCTIONS) break;
            }
            if (countInsns(code) >= MAX_INSTRUCTIONS) break;
        }

        boolean truncated = totalBytes >= MAX_EXEC_BYTES || countInsns(code) >= MAX_INSTRUCTIONS;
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

        for (ElfParser.Symbol sym : analysis.dynamicSymbols()) {
            addSymbolSeed(seeds, sym, machine, true);
        }
        for (ElfParser.Symbol sym : elf.symbols(".symtab")) {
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
        return new Result(functions, xrefs, finalByAddress, countInsns(code),
                (int) Math.min(totalBytes, Integer.MAX_VALUE), truncated);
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

    private static int countInsns(List<SectionCode> code) {
        int n = 0;
        for (SectionCode sc : code) n += sc.insns.size();
        return n;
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

    static boolean endsBlock(String mnemonic) {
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

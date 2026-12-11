package io.github.abdurazaaqmohammed.feature.re.compare;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import io.github.abdurazaaqmohammed.feature.apk.nativelib.ElfParser;
import io.github.abdurazaaqmohammed.feature.re.disasm.NativeAnalyzer;
import io.github.abdurazaaqmohammed.feature.re.elf.ElfAnalysis;
import io.github.abdurazaaqmohammed.feature.re.elf.FileFacts;

/**
 * Structural comparison of two analysed ELF files. Matching is by section
 * name, by symbol name + import/export kind, and by function symbol name (or
 * address for synthesized {@code sub_*} functions). Byte-level content is not
 * compared here; the existing hex-diff screen owns that job.
 */
public final class ElfComparer {

    public static final int MAX_STORED_CHANGES = 2000;

    public static final class SectionInfo {
        public final String name;
        public final int index;
        public final int type;
        public final String flags;
        public final long addr;
        public final long size;

        public SectionInfo(String name, int index, int type, String flags, long addr, long size) {
            this.name = name == null ? "" : name;
            this.index = index;
            this.type = type;
            this.flags = flags == null ? "" : flags;
            this.addr = addr;
            this.size = size;
        }
    }

    public static final class SymbolInfo {
        public static final String IMPORT = "IMPORT";
        public static final String EXPORT = "EXPORT";

        public final String name;
        public final String kind;
        public final String type;
        public final String bind;
        public final long value;
        public final long size;

        public SymbolInfo(String name, String kind, String type, String bind, long value, long size) {
            this.name = name == null ? "" : name;
            this.kind = kind == null ? "" : kind;
            this.type = type == null ? "" : type;
            this.bind = bind == null ? "" : bind;
            this.value = value;
            this.size = size;
        }
    }

    public static final class FunctionInfo {
        public final String rawName;
        public final String displayName;
        public final long address;
        public final long size;
        public final int blocks;
        public final int instructions;
        public final boolean jni;

        public FunctionInfo(String rawName, String displayName, long address, long size,
                            int blocks, int instructions, boolean jni) {
            this.rawName = rawName == null ? "" : rawName;
            this.displayName = displayName == null ? this.rawName : displayName;
            this.address = address;
            this.size = size;
            this.blocks = blocks;
            this.instructions = instructions;
            this.jni = jni;
        }
    }

    /** Plain data carrier; the UI fills it from an analysis pass. */
    public static final class Snapshot {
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
        public final List<SectionInfo> sections = new ArrayList<>();
        public final List<SymbolInfo> symbols = new ArrayList<>();
        public final List<FunctionInfo> functions = new ArrayList<>();
    }

    public enum Kind { ADDED, REMOVED, CHANGED }

    public static final class Change {
        public final Kind kind;
        public final String key;
        public final String left;
        public final String right;
        public final String detail;

        Change(Kind kind, String key, String left, String right, String detail) {
            this.kind = kind;
            this.key = key == null ? "" : key;
            this.left = left == null ? "" : left;
            this.right = right == null ? "" : right;
            this.detail = detail == null ? "" : detail;
        }

        public String symbol() {
            return kind == Kind.ADDED ? "+" : kind == Kind.REMOVED ? "-" : "~";
        }
    }

    public static final class FieldChange {
        public final String label;
        public final String left;
        public final String right;

        FieldChange(String label, String left, String right) {
            this.label = label;
            this.left = left == null ? "" : left;
            this.right = right == null ? "" : right;
        }

        public boolean changed() {
            return !left.equals(right);
        }
    }

    public static final class Diff {
        public final Snapshot a;
        public final Snapshot b;
        public final List<FieldChange> summary = new ArrayList<>();
        public final List<Change> sections = new ArrayList<>();
        public final List<Change> symbols = new ArrayList<>();
        public final List<Change> functions = new ArrayList<>();
        public boolean truncated;

        Diff(Snapshot a, Snapshot b) {
            this.a = a;
            this.b = b;
        }

        public int addedCount(List<Change> changes) {
            return count(changes, Kind.ADDED);
        }

        public int removedCount(List<Change> changes) {
            return count(changes, Kind.REMOVED);
        }

        public int changedCount(List<Change> changes) {
            return count(changes, Kind.CHANGED);
        }

        private static int count(List<Change> changes, Kind kind) {
            int n = 0;
            for (Change change : changes) if (change.kind == kind) n++;
            return n;
        }

        /** Full text report suitable for the copy/export action. */
        public String report() {
            StringBuilder sb = new StringBuilder(4096);
            sb.append("ELF comparison report\n");
            sb.append("A: ").append(a.label).append(" (").append(a.path).append(")\n");
            sb.append("B: ").append(b.label).append(" (").append(b.path).append(")\n");
            sb.append('\n');
            sb.append("Summary\n");
            for (FieldChange field : summary) {
                sb.append("  ").append(field.label).append(": ")
                        .append(field.left);
                if (field.changed()) sb.append("  ->  ").append(field.right);
                sb.append(field.changed() ? "  [changed]" : "").append('\n');
            }
            appendSection(sb, "Sections", sections);
            appendSection(sb, "Symbols", symbols);
            appendSection(sb, "Functions", functions);
            if (truncated) {
                sb.append("\nSome change lists were capped at ")
                        .append(MAX_STORED_CHANGES).append(" entries.\n");
            }
            sb.append("\nStatic comparison only. Neither file was executed.\n");
            return sb.toString();
        }

        private static void appendSection(StringBuilder sb, String title, List<Change> changes) {
            sb.append('\n').append(title).append(": ")
                    .append(count(changes, Kind.ADDED)).append(" added, ")
                    .append(count(changes, Kind.REMOVED)).append(" removed, ")
                    .append(count(changes, Kind.CHANGED)).append(" changed\n");
            for (Change change : changes) {
                sb.append("  ").append(change.symbol()).append(' ').append(change.key);
                if (change.kind == Kind.CHANGED) {
                    sb.append(": ").append(change.detail);
                } else if (!change.detail.isEmpty()) {
                    sb.append(" (").append(change.detail).append(')');
                }
                sb.append('\n');
            }
        }
    }

    private ElfComparer() {
    }

    /** Captures everything the comparer needs from one loaded analysis. */
    public static Snapshot snapshot(String label, File file, ElfAnalysis analysis,
                                    NativeAnalyzer.Result result, FileFacts facts)
            throws IOException {
        Snapshot snap = new Snapshot();
        snap.label = label == null ? "" : label;
        snap.path = file == null ? "" : file.getAbsolutePath();
        snap.fileSize = file == null ? 0 : file.length();
        ElfParser parser = analysis.parser();
        snap.arch = analysis.archName();
        snap.abi = analysis.abiName();
        snap.is64 = parser.is64;
        snap.entry = parser.entry;
        snap.buildId = safeBuildId(analysis);
        snap.sha256 = facts == null ? "" : facts.sha256;
        snap.functionCount = result.functions.size();
        snap.instructionCount = result.instructionCount;

        for (ElfParser.Section section : parser.sections()) {
            snap.sections.add(new SectionInfo(section.name, section.index, section.type,
                    section.flagsToString(), section.addr, section.size));
        }
        for (ElfParser.Symbol symbol : analysis.importedSymbols()) {
            addSymbol(snap, symbol, SymbolInfo.IMPORT);
        }
        for (ElfParser.Symbol symbol : analysis.exportedSymbols()) {
            addSymbol(snap, symbol, SymbolInfo.EXPORT);
        }
        for (NativeAnalyzer.Function function : result.functions) {
            snap.functions.add(new FunctionInfo(function.rawName, function.displayName,
                    function.address, function.size, function.blocks.size(),
                    function.instructionCount, function.jni));
        }
        return snap;
    }

    private static void addSymbol(Snapshot snap, ElfParser.Symbol symbol, String kind) {
        if (symbol == null || symbol.name == null || symbol.name.isEmpty()) return;
        snap.symbols.add(new SymbolInfo(symbol.name, kind, symbol.typeName(),
                symbol.bindName(), symbol.value, symbol.size));
    }

    private static String safeBuildId(ElfAnalysis analysis) {
        try {
            String id = analysis.buildId();
            return id == null ? "" : id;
        } catch (IOException e) {
            return "";
        }
    }

    /** Compares two snapshots. Never throws; malformed snapshots simply diff as empty. */
    public static Diff compare(Snapshot a, Snapshot b) {
        Snapshot left = a == null ? new Snapshot() : a;
        Snapshot right = b == null ? new Snapshot() : b;
        Diff diff = new Diff(left, right);

        diff.summary.add(new FieldChange("Architecture", left.arch, right.arch));
        diff.summary.add(new FieldChange("ABI", left.abi, right.abi));
        diff.summary.add(new FieldChange("ELF class", left.is64 ? "ELF64" : "ELF32",
                right.is64 ? "ELF64" : "ELF32"));
        diff.summary.add(new FieldChange("Entry point", hex(left.entry), hex(right.entry)));
        diff.summary.add(new FieldChange("Build ID", emptyDash(left.buildId), emptyDash(right.buildId)));
        diff.summary.add(new FieldChange("File size", size(left.fileSize), size(right.fileSize)));
        diff.summary.add(new FieldChange("SHA-256", emptyDash(left.sha256), emptyDash(right.sha256)));
        diff.summary.add(new FieldChange("Sections", String.valueOf(left.sections.size()),
                String.valueOf(right.sections.size())));
        diff.summary.add(new FieldChange("Symbols", String.valueOf(left.symbols.size()),
                String.valueOf(right.symbols.size())));
        diff.summary.add(new FieldChange("Functions", String.valueOf(left.functionCount),
                String.valueOf(right.functionCount)));
        diff.summary.add(new FieldChange("Instructions", String.valueOf(left.instructionCount),
                String.valueOf(right.instructionCount)));

        diffSections(left, right, diff);
        diffSymbols(left, right, diff);
        diffFunctions(left, right, diff);
        return diff;
    }

    private static void diffSections(Snapshot a, Snapshot b, Diff diff) {
        Map<String, SectionInfo> left = indexSections(a.sections);
        Map<String, SectionInfo> right = indexSections(b.sections);
        for (Map.Entry<String, SectionInfo> entry : left.entrySet()) {
            SectionInfo other = right.get(entry.getKey());
            if (other == null) {
                add(diff, diff.sections, new Change(Kind.REMOVED, entry.getKey(), null, null,
                        "size " + entry.getValue().size));
            } else if (entry.getValue().size != other.size
                    || entry.getValue().addr != other.addr
                    || entry.getValue().type != other.type
                    || !entry.getValue().flags.equals(other.flags)) {
                String detail = "size " + entry.getValue().size + " -> " + other.size
                        + ", addr " + hex(entry.getValue().addr) + " -> " + hex(other.addr)
                        + ", flags " + entry.getValue().flags + " -> " + other.flags;
                add(diff, diff.sections, new Change(Kind.CHANGED, entry.getKey(), null, null, detail));
            }
        }
        for (Map.Entry<String, SectionInfo> entry : right.entrySet()) {
            if (!left.containsKey(entry.getKey())) {
                add(diff, diff.sections, new Change(Kind.ADDED, entry.getKey(), null, null,
                        "size " + entry.getValue().size));
            }
        }
        sortChanges(diff.sections);
    }

    private static Map<String, SectionInfo> indexSections(List<SectionInfo> sections) {
        Map<String, SectionInfo> out = new LinkedHashMap<>();
        if (sections == null) return out;
        for (SectionInfo section : sections) {
            if (section == null) continue;
            String key = section.name == null ? "" : section.name;
            if (out.containsKey(key)) key = key + "#" + section.index;
            out.put(key, section);
        }
        return out;
    }

    private static void diffSymbols(Snapshot a, Snapshot b, Diff diff) {
        Map<String, SymbolInfo> left = indexSymbols(a.symbols);
        Map<String, SymbolInfo> right = indexSymbols(b.symbols);
        for (Map.Entry<String, SymbolInfo> entry : left.entrySet()) {
            SymbolInfo other = right.get(entry.getKey());
            if (other == null) {
                add(diff, diff.symbols, new Change(Kind.REMOVED, entry.getKey(), null, null,
                        entry.getValue().type));
            } else if (entry.getValue().size != other.size
                    || !entry.getValue().type.equals(other.type)
                    || !entry.getValue().bind.equals(other.bind)) {
                add(diff, diff.symbols, new Change(Kind.CHANGED, entry.getKey(), null, null,
                        "size " + entry.getValue().size + " -> " + other.size
                                + ", type " + entry.getValue().type + " -> " + other.type
                                + ", bind " + entry.getValue().bind + " -> " + other.bind));
            }
        }
        for (Map.Entry<String, SymbolInfo> entry : right.entrySet()) {
            if (!left.containsKey(entry.getKey())) {
                add(diff, diff.symbols, new Change(Kind.ADDED, entry.getKey(), null, null,
                        entry.getValue().type));
            }
        }
        sortChanges(diff.symbols);
    }

    private static Map<String, SymbolInfo> indexSymbols(List<SymbolInfo> symbols) {
        Map<String, SymbolInfo> out = new LinkedHashMap<>();
        if (symbols == null) return out;
        for (SymbolInfo symbol : symbols) {
            if (symbol == null || symbol.name.isEmpty()) continue;
            String key = symbol.kind + ":" + symbol.name;
            if (out.containsKey(key)) continue;
            out.put(key, symbol);
        }
        return out;
    }

    private static void diffFunctions(Snapshot a, Snapshot b, Diff diff) {
        Map<String, FunctionInfo> left = indexFunctions(a.functions);
        Map<String, FunctionInfo> right = indexFunctions(b.functions);
        for (Map.Entry<String, FunctionInfo> entry : left.entrySet()) {
            FunctionInfo other = right.get(entry.getKey());
            if (other == null) {
                add(diff, diff.functions, new Change(Kind.REMOVED, entry.getKey(), null, null,
                        hex(entry.getValue().address) + " · " + entry.getValue().size + " B"));
            } else if (entry.getValue().size != other.size
                    || entry.getValue().blocks != other.blocks
                    || entry.getValue().instructions != other.instructions) {
                add(diff, diff.functions, new Change(Kind.CHANGED, entry.getKey(), null, null,
                        "size " + entry.getValue().size + " -> " + other.size
                                + ", blocks " + entry.getValue().blocks + " -> " + other.blocks
                                + ", insns " + entry.getValue().instructions + " -> "
                                + other.instructions));
            }
        }
        for (Map.Entry<String, FunctionInfo> entry : right.entrySet()) {
            if (!left.containsKey(entry.getKey())) {
                add(diff, diff.functions, new Change(Kind.ADDED, entry.getKey(), null, null,
                        hex(entry.getValue().address) + " · " + entry.getValue().size + " B"));
            }
        }
        sortChanges(diff.functions);
    }

    private static Map<String, FunctionInfo> indexFunctions(List<FunctionInfo> functions) {
        Map<String, FunctionInfo> out = new LinkedHashMap<>();
        if (functions == null) return out;
        for (FunctionInfo function : functions) {
            if (function == null) continue;
            String key = FunctionKey.of(function);
            if (out.containsKey(key)) continue;
            out.put(key, function);
        }
        return out;
    }

    private static void add(Diff diff, List<Change> list, Change change) {
        if (list.size() >= MAX_STORED_CHANGES) {
            diff.truncated = true;
            return;
        }
        list.add(change);
    }

    private static void sortChanges(List<Change> changes) {
        changes.sort(Comparator.comparing((Change c) -> c.kind)
                .thenComparing(c -> c.key, String.CASE_INSENSITIVE_ORDER));
    }

    private static String emptyDash(String value) {
        return value == null || value.isEmpty() ? "-" : value;
    }

    private static String hex(long value) {
        return value == 0 ? "0x0" : String.format(Locale.US, "0x%x", value);
    }

    private static String size(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024L * 1024) return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    /** Function identity used for matching across builds. */
    static final class FunctionKey {
        static String of(FunctionInfo function) {
            String raw = function.rawName == null ? "" : function.rawName;
            if (!raw.isEmpty() && !raw.startsWith("sub_") && !"entry".equals(raw)) {
                return "name:" + raw;
            }
            return "addr:" + function.address;
        }

        static boolean sameIdentity(FunctionInfo a, FunctionInfo b) {
            return Objects.equals(of(a), of(b));
        }
    }
}

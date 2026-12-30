package io.github.abdurazaaqmohammed.re.impl.compare;

import android.content.Context;

import java.io.File;
import java.io.IOException;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.compare.elf.ElfChange;
import io.github.abdurazaaqmohammed.domain.compare.elf.ElfComparePort;
import io.github.abdurazaaqmohammed.domain.compare.elf.ElfDiff;
import io.github.abdurazaaqmohammed.domain.compare.elf.ElfFieldChange;
import io.github.abdurazaaqmohammed.domain.compare.elf.ElfFunctionInfo;
import io.github.abdurazaaqmohammed.domain.compare.elf.ElfSectionInfo;
import io.github.abdurazaaqmohammed.domain.compare.elf.ElfSnapshot;
import io.github.abdurazaaqmohammed.domain.compare.elf.ElfSymbolInfo;
import io.github.abdurazaaqmohammed.ui.viewer.compare.ElfComparer;
import io.github.abdurazaaqmohammed.re.disasm.NativeAnalyzer;
import io.github.abdurazaaqmohammed.re.elf.ElfAnalysis;
import io.github.abdurazaaqmohammed.re.elf.FileFacts;
import io.github.abdurazaaqmohammed.nativelib.ElfParser;

/** Bridge from {@link ElfComparePort} to {@link ElfComparer} and ELF analysis engines. */
public class ElfCompareBridge implements ElfComparePort {

    public ElfCompareBridge() {
    }

    public ElfCompareBridge(Context context) {
    }

    @Override
    public ElfSnapshot snapshotFromFile(String label, File file) throws Exception {
        ElfAnalysis analysis = null;
        try {
            analysis = new ElfAnalysis(file);
            FileFacts facts = null;
            try {
                facts = FileFacts.compute(file);
            } catch (Exception ignored) {
                // Hashes are informative; comparison continues without them.
            }
            NativeAnalyzer.Result result = NativeAnalyzer.analyze(analysis, null, null);
            return toDomainSnapshot(snapshot(label, file, analysis, result, facts));
        } finally {
            if (analysis != null) {
                try {
                    analysis.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    @Override
    public ElfDiff compareSnapshots(ElfSnapshot a, ElfSnapshot b) {
        ElfComparer.Snapshot left = toEngineSnapshot(a);
        ElfComparer.Snapshot right = toEngineSnapshot(b);
        return toDomainDiff(ElfComparer.compare(left, right));
    }

    @Override
    public ElfDiff compareFiles(String labelA, File fileA, String labelB, File fileB) throws Exception {
        ElfSnapshot left = snapshotFromFile(labelA, fileA);
        ElfSnapshot right = snapshotFromFile(labelB, fileB);
        return compareSnapshots(left, right);
    }

    @Override
    public String report(ElfDiff diff) {
        if (diff == null) return "";
        if (diff.sourceHandle() instanceof ElfComparer.Diff) {
            return ((ElfComparer.Diff) diff.sourceHandle()).report();
        }
        return diff.report();
    }

    private static ElfSnapshot toDomainSnapshot(ElfComparer.Snapshot snap) {
        ElfSnapshot out = new ElfSnapshot();
        out.label = snap.label;
        out.path = snap.path;
        out.arch = snap.arch;
        out.abi = snap.abi;
        out.buildId = snap.buildId;
        out.sha256 = snap.sha256;
        out.is64 = snap.is64;
        out.entry = snap.entry;
        out.fileSize = snap.fileSize;
        out.functionCount = snap.functionCount;
        out.instructionCount = snap.instructionCount;
        for (ElfComparer.SectionInfo s : snap.sections) {
            out.sections.add(new ElfSectionInfo(s.name, s.index, s.type, s.flags, s.addr, s.size));
        }
        for (ElfComparer.SymbolInfo s : snap.symbols) {
            out.symbols.add(new ElfSymbolInfo(s.name, s.kind, s.type, s.bind, s.value, s.size));
        }
        for (ElfComparer.FunctionInfo f : snap.functions) {
            out.functions.add(new ElfFunctionInfo(f.rawName, f.displayName, f.address, f.size,
                    f.blocks, f.instructions, f.jni));
        }
        return out;
    }

    private static ElfComparer.Snapshot toEngineSnapshot(ElfSnapshot snap) {
        ElfComparer.Snapshot out = new ElfComparer.Snapshot();
        if (snap == null) return out;
        out.label = snap.label;
        out.path = snap.path;
        out.arch = snap.arch;
        out.abi = snap.abi;
        out.buildId = snap.buildId;
        out.sha256 = snap.sha256;
        out.is64 = snap.is64;
        out.entry = snap.entry;
        out.fileSize = snap.fileSize;
        out.functionCount = snap.functionCount;
        out.instructionCount = snap.instructionCount;
        for (ElfSectionInfo s : snap.sections) {
            if (s == null) continue;
            out.sections.add(new ElfComparer.SectionInfo(s.name, s.index, s.type, s.flags, s.addr, s.size));
        }
        for (ElfSymbolInfo s : snap.symbols) {
            if (s == null) continue;
            out.symbols.add(new ElfComparer.SymbolInfo(s.name, s.kind, s.type, s.bind, s.value, s.size));
        }
        for (ElfFunctionInfo f : snap.functions) {
            if (f == null) continue;
            out.functions.add(new ElfComparer.FunctionInfo(f.rawName, f.displayName, f.address, f.size,
                    f.blocks, f.instructions, f.jni));
        }
        return out;
    }

    private static ElfDiff toDomainDiff(ElfComparer.Diff diff) {
        ElfDiff out = new ElfDiff(toDomainSnapshot(diff.a), toDomainSnapshot(diff.b), diff);
        for (ElfComparer.FieldChange field : diff.summary) {
            out.summary.add(new ElfFieldChange(field.label, field.left, field.right));
        }
        copyChanges(diff.sections, out.sections);
        copyChanges(diff.symbols, out.symbols);
        copyChanges(diff.functions, out.functions);
        out.truncated = diff.truncated;
        return out;
    }

    private static void copyChanges(List<ElfComparer.Change> source, List<ElfChange> target) {
        for (ElfComparer.Change change : source) {
            ElfChange.Kind kind = change.kind == ElfComparer.Kind.ADDED
                    ? ElfChange.Kind.ADDED
                    : change.kind == ElfComparer.Kind.REMOVED ? ElfChange.Kind.REMOVED : ElfChange.Kind.CHANGED;
            target.add(new ElfChange(kind, change.key, change.left, change.right, change.detail));
        }
    }

    /** Captures everything the comparer needs from one loaded analysis. */
    private static ElfComparer.Snapshot snapshot(String label, File file, ElfAnalysis analysis,
                                                 NativeAnalyzer.Result result, FileFacts facts)
            throws IOException {
        ElfComparer.Snapshot snap = new ElfComparer.Snapshot();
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
            snap.sections.add(new ElfComparer.SectionInfo(section.name, section.index, section.type,
                    section.flagsToString(), section.addr, section.size));
        }
        for (ElfParser.Symbol symbol : analysis.importedSymbols()) {
            addSymbol(snap, symbol, ElfComparer.SymbolInfo.IMPORT);
        }
        for (ElfParser.Symbol symbol : analysis.exportedSymbols()) {
            addSymbol(snap, symbol, ElfComparer.SymbolInfo.EXPORT);
        }
        for (NativeAnalyzer.Function function : result.functions) {
            snap.functions.add(new ElfComparer.FunctionInfo(function.rawName, function.displayName,
                    function.address, function.size, function.blocks.size(),
                    function.instructionCount, function.jni));
        }
        return snap;
    }

    private static void addSymbol(ElfComparer.Snapshot snap, ElfParser.Symbol symbol, String kind) {
        if (symbol == null || symbol.name == null || symbol.name.isEmpty()) return;
        snap.symbols.add(new ElfComparer.SymbolInfo(symbol.name, kind, symbol.typeName(),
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
}

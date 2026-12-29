package io.github.abdurazaaqmohammed.re.impl.compare;

import android.content.Context;

import java.io.File;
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
            return toDomainSnapshot(ElfComparer.snapshot(label, file, analysis, result, facts));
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
}

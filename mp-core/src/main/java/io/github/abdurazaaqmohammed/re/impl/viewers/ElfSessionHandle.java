package io.github.abdurazaaqmohammed.re.impl.viewers;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ElfJniSymbolInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ElfRelocationInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ElfSectionInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ElfSegmentInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ElfStringInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ElfSymbolInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ElfVersionDefinitionInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ElfVersionNeedInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.NativeAnalysisResult;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.NativeInspectPort;
import io.github.abdurazaaqmohammed.nativelib.ElfParser;
import io.github.abdurazaaqmohammed.re.disasm.NativeAnalyzer;
import io.github.abdurazaaqmohammed.re.elf.ElfAnalysis;
import io.github.abdurazaaqmohammed.re.elf.ElfVersionInfo;

/** Open ELF analysis session backed by one ElfAnalysis and its parser. */
final class ElfSessionHandle implements NativeInspectPort.ElfSession {

    private final ElfAnalysis analysis;
    private final File file;
    private volatile boolean closed;

    ElfSessionHandle(File file) throws IOException {
        this.file = file;
        this.analysis = new ElfAnalysis(file);
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        try {
            analysis.close();
        } catch (Exception ignored) {
        }
    }

    @Override
    public boolean isClosed() {
        return closed;
    }

    @Override
    public File file() {
        return file;
    }

    @Override
    public String archName() {
        return analysis.archName();
    }

    @Override
    public String abiName() {
        return analysis.abiName();
    }

    @Override
    public String entryHex() {
        return analysis.entryHex();
    }

    @Override
    public long entryAddress() {
        return analysis.parser().entry;
    }

    @Override
    public int machine() {
        return analysis.parser().machine;
    }

    @Override
    public boolean is64() {
        return analysis.parser().is64;
    }

    @Override
    public String buildId() {
        try {
            String id = analysis.buildId();
            return id == null || id.isEmpty() ? null : id;
        } catch (Exception e) {
            return null;
        }
    }

    /** Parser call whose checked failure maps to the zero-count fallback. */
    @FunctionalInterface
    private interface ParserArray<T> {
        T[] run() throws Exception;
    }

    /** One parsed-array count, or 0 when the parser fails or is gone. */
    private <T> int countOf(ParserArray<T> array) {
        try {
            return array.run().length;
        } catch (Exception e) {
            return 0;
        }
    }

    @Override
    public int sectionCount() {
        return countOf(() -> analysis.parser().sections());
    }

    @Override
    public int segmentCount() {
        return countOf(() -> analysis.parser().segments());
    }

    @Override
    public int jniCount() {
        try {
            return analysis.jniSymbols().size();
        } catch (Exception e) {
            return 0;
        }
    }

    @Override
    public List<ElfSectionInfo> sections() throws IOException {
        ElfParser.Section[] raw = analysis.parser().sections();
        List<ElfSectionInfo> out = new ArrayList<>(raw.length);
        for (ElfParser.Section s : raw) out.add(NativeInspectMapper.toSectionInfo(s));
        return out;
    }

    @Override
    public List<ElfSegmentInfo> segments() throws IOException {
        ElfParser.ProgramHeader[] raw = analysis.parser().segments();
        List<ElfSegmentInfo> out = new ArrayList<>(raw.length);
        for (ElfParser.ProgramHeader ph : raw) {
            out.add(NativeInspectMapper.toSegmentInfo(ph));
        }
        return out;
    }

    @Override
    public Map<String, String> dynamicInfo() throws IOException {
        return analysis.parser().dynamicInfo();
    }

    @Override
    public List<ElfStringInfo> allStrings(int minLen, int maxResults) throws IOException {
        return NativeInspectMapper.toStringInfoList(
                analysis.parser().allStrings(minLen, maxResults));
    }

    @Override
    public List<ElfSymbolInfo> symbols(String sectionName) throws IOException {
        return NativeInspectMapper.toSymbolInfoList(analysis.parser().symbols(sectionName));
    }

    @Override
    public List<ElfSymbolInfo> dynamicSymbols() throws IOException {
        return NativeInspectMapper.toSymbolInfoList(analysis.dynamicSymbols());
    }

    @Override
    public List<ElfSymbolInfo> importedSymbols() throws IOException {
        return NativeInspectMapper.toSymbolInfoList(analysis.importedSymbols());
    }

    @Override
    public List<ElfSymbolInfo> exportedSymbols() throws IOException {
        return NativeInspectMapper.toSymbolInfoList(analysis.exportedSymbols());
    }

    @Override
    public List<String> neededLibraries() throws IOException {
        return analysis.neededLibraries();
    }

    @Override
    public List<ElfRelocationInfo> relocations() throws IOException {
        return NativeInspectMapper.toRelocationInfoList(analysis.relocations());
    }

    @Override
    public List<ElfVersionNeedInfo> versionNeeds() throws IOException {
        List<ElfVersionNeedInfo> out = new ArrayList<>();
        for (ElfVersionInfo.Need n : analysis.versionNeeds()) {
            List<String> names = new ArrayList<>(n.versions.size());
            for (ElfVersionInfo.Need.Aux a : n.versions) names.add(a.name);
            out.add(new ElfVersionNeedInfo(n.library, names, n.toString()));
        }
        return out;
    }

    @Override
    public List<ElfVersionDefinitionInfo> versionDefinitions() throws IOException {
        List<ElfVersionDefinitionInfo> out = new ArrayList<>();
        for (ElfVersionInfo.Definition d : analysis.versionDefinitions()) {
            out.add(new ElfVersionDefinitionInfo(d.index, d.name, d.base, d.toString()));
        }
        return out;
    }

    @Override
    public List<ElfJniSymbolInfo> jniSymbols() throws IOException {
        List<ElfJniSymbolInfo> out = new ArrayList<>();
        for (ElfAnalysis.JniSymbol s : analysis.jniSymbols()) {
            out.add(new ElfJniSymbolInfo(s.rawName, s.readable, s.cppDemangled,
                    s.address, s.size));
        }
        return out;
    }

    @Override
    public long vaddrToFileOffset(long vaddr) {
        try {
            for (ElfParser.Section s : analysis.parser().sections()) {
                if (vaddr >= s.addr && vaddr < s.addr + s.size && s.size > 0) {
                    return s.offset + (vaddr - s.addr);
                }
            }
        } catch (Exception ignored) {
            // header-less section table: report unmapped
        }
        return -1L;
    }

    @Override
    public byte[] readBytes(long fileOffset, int length) throws IOException {
        return analysis.parser().readBytes(fileOffset, length);
    }

    @Override
    public NativeAnalysisResult analyze(final NativeInspectPort.Progress progress,
                                        final NativeInspectPort.CancelToken cancelToken)
            throws IOException {
        final NativeAnalyzer.CancelToken engineToken =
                cancelToken instanceof NativeInspectMapper.TokenHandle
                        ? ((NativeInspectMapper.TokenHandle) cancelToken).delegate
                        : new NativeAnalyzer.CancelToken();
        NativeAnalyzer.Progress adapter = new NativeAnalyzer.Progress() {
            @Override
            public void onProgress(String stage, int percent) {
                if (cancelToken != null && cancelToken.isCancelled()) {
                    engineToken.cancel();
                }
                if (progress != null) progress.onProgress(stage, percent);
            }
        };
        NativeAnalyzer.Result result = NativeAnalyzer.analyze(analysis, adapter, engineToken);
        return NativeInspectMapper.toAnalysisResult(result);
    }
}

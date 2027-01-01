package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Immutable result snapshot of whole-binary native function and xref analysis. */
public final class NativeAnalysisResult {
    public final List<NativeFunctionInfo> functions;
    public final List<NativeXrefInfo> xrefs;
    public final Map<Long, NativeFunctionInfo> byAddress;
    public final int instructionCount;
    public final int executableBytes;
    public final boolean truncated;
    public final List<String> limitations;
    public final boolean armModeUncertain;

    public NativeAnalysisResult(List<NativeFunctionInfo> functions,
                                List<NativeXrefInfo> xrefs,
                                Map<Long, NativeFunctionInfo> byAddress,
                                int instructionCount, int executableBytes,
                                boolean truncated, List<String> limitations,
                                boolean armModeUncertain) {
        this.functions = functions == null
                ? Collections.<NativeFunctionInfo>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(functions));
        this.xrefs = xrefs == null
                ? Collections.<NativeXrefInfo>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(xrefs));
        this.byAddress = byAddress == null
                ? Collections.<Long, NativeFunctionInfo>emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(byAddress));
        this.instructionCount = instructionCount;
        this.executableBytes = executableBytes;
        this.truncated = truncated;
        this.limitations = limitations == null
                ? Collections.<String>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(limitations));
        this.armModeUncertain = armModeUncertain;
    }
}

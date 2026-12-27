package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Inputs for decompiling one decoded function into pseudo-C or Dart-like text. */
public final class DecompileRequest {
    public final String functionName;
    public final String rawName;
    public final String libraryUri;
    public final long va;
    public final long size;
    public final String arch;
    public final boolean isDart;
    public final List<DisasmLine> instructions;
    public final Map<Long, String> symbolNames;
    public final Map<Long, String> stringLiterals;
    public final Map<Long, String> poolAnnotations;

    public DecompileRequest(String functionName, String rawName, String libraryUri,
                            long va, long size, String arch, boolean isDart,
                            List<DisasmLine> instructions,
                            Map<Long, String> symbolNames,
                            Map<Long, String> stringLiterals) {
        this(functionName, rawName, libraryUri, va, size, arch, isDart, instructions,
                symbolNames, stringLiterals, Collections.<Long, String>emptyMap());
    }

    public DecompileRequest(String functionName, String rawName, String libraryUri,
                            long va, long size, String arch, boolean isDart,
                            List<DisasmLine> instructions,
                            Map<Long, String> symbolNames,
                            Map<Long, String> stringLiterals,
                            Map<Long, String> poolAnnotations) {
        this.functionName = functionName == null ? "" : functionName;
        this.rawName = rawName == null ? "" : rawName;
        this.libraryUri = libraryUri == null ? "" : libraryUri;
        this.va = va;
        this.size = size;
        this.arch = arch == null ? "AArch64" : arch;
        this.isDart = isDart;
        this.instructions = instructions == null
                ? Collections.<DisasmLine>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(instructions));
        this.symbolNames = immutableMap(symbolNames);
        this.stringLiterals = immutableMap(stringLiterals);
        this.poolAnnotations = immutableMap(poolAnnotations);
    }

    private static Map<Long, String> immutableMap(Map<Long, String> source) {
        if (source == null || source.isEmpty()) return Collections.emptyMap();
        return Collections.unmodifiableMap(new LinkedHashMap<>(source));
    }
}

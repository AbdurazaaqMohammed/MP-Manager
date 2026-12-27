package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Dart AOT object-pool annotations and function display names for disassembly. */
public final class DartMetadata {
    public final boolean supported;
    public final Map<Long, String> poolAnnotations;
    public final Map<Long, String> functionNames;

    public DartMetadata(boolean supported, Map<Long, String> poolAnnotations,
                        Map<Long, String> functionNames) {
        this.supported = supported;
        this.poolAnnotations = poolAnnotations == null
                ? Collections.<Long, String>emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(poolAnnotations));
        this.functionNames = functionNames == null
                ? Collections.<Long, String>emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(functionNames));
    }
}

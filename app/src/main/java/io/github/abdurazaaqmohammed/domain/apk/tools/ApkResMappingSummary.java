package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Structural summary of a parsed resource obfuscation mapping.
 */
public record ApkResMappingSummary(
        int entryCount,
        int pathCount,
        String format,
        List<String> packageNames) {
    public ApkResMappingSummary {
        format = format == null ? "" : format;
        packageNames = packageNames == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(packageNames));
    }

}

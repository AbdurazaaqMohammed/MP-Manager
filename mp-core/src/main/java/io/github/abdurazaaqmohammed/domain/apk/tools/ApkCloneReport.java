package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Result of rewriting a manifest for side-by-side coexistence.
 */
public record ApkCloneReport(
        String originalPackage,
        String clonedPackage,
        int updatedAuthorities,
        int updatedPermissions,
        int expandedComponents,
        boolean validStructure,
        List<String> validationWarnings) {
    public ApkCloneReport {
        originalPackage = originalPackage == null ? "" : originalPackage;
        clonedPackage = clonedPackage == null ? "" : clonedPackage;
        validationWarnings = validationWarnings == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(validationWarnings));
    }

}

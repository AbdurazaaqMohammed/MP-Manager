package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Companion editor switch target resolved from an archive or extracted directory.
 */
public record ApkEditorSwitchTarget(
        File archiveFile,
        File directSiblingFile,
        List<String> dexEntryNames,
        String scopeKey,
        String displayName) {
    public ApkEditorSwitchTarget {
        dexEntryNames = dexEntryNames == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(dexEntryNames));
        scopeKey = scopeKey == null ? "" : scopeKey;
        displayName = displayName == null ? "" : displayName;
    }

}

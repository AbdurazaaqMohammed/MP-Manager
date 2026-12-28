package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Flutter engine commit, Dart snapshot hash, ABIs, and asset summary.
 */
public record FlutterVersionInfo(
        String engineCommit,
        String dartSnapshotHash,
        String dartFeatures,
        List<String> abis,
        int assetsCount,
        boolean hasManifest) {
    public FlutterVersionInfo {
        engineCommit = engineCommit == null ? "" : engineCommit;
        dartSnapshotHash = dartSnapshotHash == null ? "" : dartSnapshotHash;
        dartFeatures = dartFeatures == null ? "" : dartFeatures;
        abis = abis == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(abis));
    }

}

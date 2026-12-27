package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Parsed package metadata and install comparison for an APK file.
 */
public record ApkPackageSummary(
        String label,
        String packageName,
        String versionName,
        long versionCode,
        int targetSdk,
        int minSdk,
        List<String> requestedPermissions,
        boolean installed,
        boolean downgrade,
        String installedVersion) {
    public ApkPackageSummary {
        label = label == null ? "" : label;
        packageName = packageName == null ? "" : packageName;
        versionName = versionName == null ? "" : versionName;
        requestedPermissions = requestedPermissions == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(requestedPermissions));
    }

}

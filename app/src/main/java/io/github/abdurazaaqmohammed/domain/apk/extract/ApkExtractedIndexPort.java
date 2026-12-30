package io.github.abdurazaaqmohammed.domain.apk.extract;

import java.util.List;
import java.util.Map;

/** Extracted APKs index entries of the index engine. */
public interface ApkExtractedIndexPort {
    String normalizeKey(String raw);

    int compareVersions(String v1, String v2);

    Map<String, List<ExtractedApkEntry>> scanExtractedFolder();
}

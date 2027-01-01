package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.io.File;
import java.io.IOException;
import java.util.List;

/** APK spec discovery and pure profile/filter matching rules for the AAPT2 optimize flow. */
public interface ApkOptAapt2SpecPort {
    ApkOptSpecs scan(File apk) throws IOException;

    String densityBucket(int dpi);

    List<String> split(String csv);

    /** Deduplicated values (in first-seen order) requested by the filters that the APK does not contain. */
    List<String> findMissingFilters(String densities, String configurations, List<String> abis,
                                    ApkOptSpecs specs);

    /** Adapts a profile to the APK's available specs and reports the deduplicated missing values. */
    ApkOptProfileResolution resolveProfile(ApkOptProfile profile, ApkOptSpecs specs);

    /** Computes which profile row and values to show initially in the AAPT2 optimize dialog. */
    ApkOptInitialProfile initialProfile(List<ApkOptProfile> profiles, int lastSelectedIndex,
                                        ApkOptProfile lastUsed, String lastUsedFallbackName);
}

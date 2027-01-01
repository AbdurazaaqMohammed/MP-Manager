package io.github.abdurazaaqmohammed.re.api;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Resource-id resolution API for the dex editor screen. Callers hand over
 * smali text and an APK or ARSC file. Engine types stay inside the
 * implementation. Obtain an instance through
 * {@link DexResourceResolveHolder#getDefault()}.
 */
public interface DexResourceResolveApi {

    /** APK or ARSC file that holds the resource table for {@code dexPaths}, or {@code null}. */
    File findCandidateArscOrApk(List<String> dexPaths, String explicitApk);

    /** Resource ids referenced by {@code smaliText}. */
    Set<Integer> extractUniqueResourceIds(String smaliText);

    /** Resource id to name map of {@code apkOrArsc}. */
    Map<Integer, String> loadResourceMapFromFile(File apkOrArsc) throws IOException;

    /** Annotates resource ids in {@code smaliText} and reports the outcome. */
    Report annotateSmaliResourceIdsWithReport(String smaliText, Map<Integer, String> resourceMap);

    /** Annotated smali text and the count of matched ids. */
    final class Report {
        /** Smali text with the resolved ids annotated. */
        public final String text;

        /** Number of distinct ids that matched the resource table. */
        public final int resolvedIds;

        /** Creates one report. */
        public Report(String text, int resolvedIds) {
            this.text = text;
            this.resolvedIds = resolvedIds;
        }
    }
}

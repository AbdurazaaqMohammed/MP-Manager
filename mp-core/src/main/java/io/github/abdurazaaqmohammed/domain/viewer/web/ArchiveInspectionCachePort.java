package io.github.abdurazaaqmohammed.domain.viewer.web;

import java.io.File;

/**
 * Persistent archive-inspection cache port for {@link ArchiveProjectAnalyzer}.
 * The feature layer binds its adapter when {@code WebProjectDetector} loads.
 * Before that, {@link Holder} serves {@link #NONE}. The fallback uses plain-file
 * canonical keys and no persistent cache. This matches a process with no detection store.
 */
public interface ArchiveInspectionCachePort {

    /** Resolves the canonical cache key for a local or SAF-backed archive file. */
    String canonicalPath(File archive);

    /**
     * Returns the cached inspection when file size and modification time match.
     * Otherwise drops the stale record and returns null.
     */
    ArchiveInspectionResult loadMatching(
            String canonicalPath, long fileSize, long lastModified);

    /** Stores or refreshes the inspection result for one archive cache key. */
    void put(String canonicalPath, long fileSize, long lastModified,
             ArchiveInspectionResult result);

    /** Deletes the persisted inspection record for one cache key. */
    void delete(String canonicalPath);

    /** Deletes every persisted archive inspection record. */
    void clearAll();

    /** Process-wide binding point for the feature-layer adapter. */
    final class Holder {
        private static volatile ArchiveInspectionCachePort instance = NONE;

        private Holder() {
        }

        public static ArchiveInspectionCachePort get() {
            return instance;
        }

        public static void bind(ArchiveInspectionCachePort port) {
            instance = port != null ? port : NONE;
        }
    }

    /** Cache-free fallback used before the feature layer binds an adapter. */
    ArchiveInspectionCachePort NONE = new ArchiveInspectionCachePort() {
        @Override
        public String canonicalPath(File archive) {
            if (archive == null) return "";
            try {
                return archive.getCanonicalPath();
            } catch (Exception e) {
                return archive.getAbsolutePath();
            }
        }

        @Override
        public ArchiveInspectionResult loadMatching(
                String canonicalPath, long fileSize, long lastModified) {
            return null;
        }

        @Override
        public void put(String canonicalPath, long fileSize, long lastModified,
                        ArchiveInspectionResult result) {
        }

        @Override
        public void delete(String canonicalPath) {
        }

        @Override
        public void clearAll() {
        }
    };
}

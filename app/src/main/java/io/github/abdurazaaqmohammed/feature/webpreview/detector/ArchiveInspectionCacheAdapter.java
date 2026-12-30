package io.github.abdurazaaqmohammed.feature.webpreview.detector;

import java.io.File;

import io.github.abdurazaaqmohammed.domain.viewer.web.ArchiveInspectionCachePort;
import io.github.abdurazaaqmohammed.domain.viewer.web.ArchiveInspectionResult;

/**
 * Archive inspection cache adapter over the staying detection engine.
 * Delegates every call to the static {@link WebProjectDetector} helpers.
 * The persistent store lookup stays live and honors test overrides without rebinding.
 */
public final class ArchiveInspectionCacheAdapter implements ArchiveInspectionCachePort {

    @Override
    public String canonicalPath(File archive) {
        return WebProjectDetector.resolveCanonicalPath(archive);
    }

    @Override
    public ArchiveInspectionResult loadMatching(
            String canonicalPath, long fileSize, long lastModified) {
        DetectionCacheStore store = WebProjectDetector.getPersistentStore();
        if (store == null) return null;
        DetectionCacheStore.CachedArchiveRecord persisted = store.getArchive(canonicalPath);
        if (persisted == null) return null;
        if (persisted.lastModified == lastModified && persisted.fileSize == fileSize) {
            return persisted.toInspectionResult();
        }
        store.deleteArchive(canonicalPath);
        return null;
    }

    @Override
    public void put(String canonicalPath, long fileSize, long lastModified,
                    ArchiveInspectionResult result) {
        DetectionCacheStore store = WebProjectDetector.getPersistentStore();
        if (store == null) return;
        store.upsertArchive(DetectionCacheStore.CachedArchiveRecord
                .fromInspectionResult(canonicalPath, fileSize, lastModified, result));
    }

    @Override
    public void delete(String canonicalPath) {
        DetectionCacheStore store = WebProjectDetector.getPersistentStore();
        if (store != null) {
            store.deleteArchive(canonicalPath);
        }
    }

    @Override
    public void clearAll() {
        DetectionCacheStore store = WebProjectDetector.getPersistentStore();
        if (store != null) {
            store.clearArchives();
        }
    }
}

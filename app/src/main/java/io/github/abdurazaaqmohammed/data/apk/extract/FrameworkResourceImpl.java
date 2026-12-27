package io.github.abdurazaaqmohammed.data.apk.extract;

import android.content.Context;

import java.io.File;
import java.io.IOException;

import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.domain.apk.extract.FrameworkNotDownloadedException;
import io.github.abdurazaaqmohammed.domain.apk.extract.FrameworkResourcePort;
import io.github.abdurazaaqmohammed.domain.apk.extract.FrameworkUnavailableException;
import io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress;
import io.github.abdurazaaqmohammed.feature.apk.FrameworkExtractor;
import io.github.abdurazaaqmohammed.feature.apk.FrameworkFiles;
import io.github.abdurazaaqmohammed.feature.apk.FrameworkVersions;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;

/** Storage/network adapter delegating framework resource helpers to the pinned engine. */
public final class FrameworkResourceImpl implements FrameworkResourcePort {

    private final Context appContext;

    public FrameworkResourceImpl(Context context) {
        Context app = context != null ? context.getApplicationContext() : null;
        this.appContext = app != null ? app : context;
    }

    @Override
    public int minApiLevel() {
        return FrameworkFiles.MIN_API;
    }

    @Override
    public int maxApiLevel() {
        return FrameworkFiles.MAX_API;
    }

    @Override
    public int defaultFrameworkApi() {
        return FrameworkVersions.DEFAULT_FRAMEWORK_API;
    }

    @Override
    public boolean isSupportedApi(int apiLevel) {
        return FrameworkFiles.isSupportedApi(apiLevel);
    }

    @Override
    public int clampApiLevel(int apiLevel) {
        return FrameworkFiles.clampApiLevel(apiLevel);
    }

    @Override
    public String entryNameForApi(int apiLevel) {
        return FrameworkFiles.entryNameForApi(apiLevel);
    }

    @Override
    public String sha256ForApi(int apiLevel) {
        return FrameworkFiles.sha256ForApi(apiLevel);
    }

    @Override
    public String sha256ForEntry(String entryName) {
        return FrameworkFiles.sha256ForEntry(entryName);
    }

    @Override
    public boolean isAllowlistedEntry(String entryName) {
        return FrameworkFiles.isAllowlistedEntry(entryName);
    }

    @Override
    public String zipUrl() {
        return FrameworkFiles.ZIP_URL;
    }

    @Override
    public long zipSizeBytes() {
        return FrameworkFiles.ZIP_SIZE;
    }

    @Override
    public String zipSha256() {
        return FrameworkFiles.ZIP_SHA256;
    }

    @Override
    public int resolveFrameworkIndex(int[] versions, int savedVersion) {
        return FrameworkVersions.resolveFrameworkIndex(versions, savedVersion);
    }

    @Override
    public boolean isFrameworkAvailable(int apiLevel) {
        return FrameworkExtractor.isFrameworkAvailable(appContext, apiLevel);
    }

    @Override
    public File frameworksDirectory() {
        return UiPrefs.frameworkDir(appContext);
    }

    @Override
    public File ensureFrameworkExtracted(int apiLevel) throws IOException {
        try {
            return FrameworkExtractor.ensureFrameworkExtracted(appContext, apiLevel);
        } catch (FrameworkExtractor.FrameworkNotDownloadedException e) {
            throw new FrameworkNotDownloadedException(e.getMessage(), e);
        }
    }

    @Override
    public void downloadFrameworks(OperationProgress progress) throws IOException {
        FrameworkExtractor.Progress bridgeProgress = progress == null ? null : new FrameworkExtractor.Progress() {
            @Override
            public void update(long done, long total) {
                progress.update(done, total);
            }

            @Override
            public void checkpoint() throws IOException {
                if (progress.isCancelled() || Thread.currentThread().isInterrupted()) {
                    throw new TransferCancelledException("Framework download cancelled");
                }
                progress.checkpoint();
            }
        };
        try {
            FrameworkExtractor.downloadFrameworks(appContext, bridgeProgress);
        } catch (FrameworkExtractor.UnavailableException e) {
            throw new FrameworkUnavailableException(e.getMessage(), e);
        }
    }
}

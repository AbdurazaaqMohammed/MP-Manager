package io.github.abdurazaaqmohammed.data.apk.extract;

import android.content.Context;

import java.io.File;
import java.io.IOException;

import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.domain.apk.extract.FrameworkEnginePort;
import io.github.abdurazaaqmohammed.domain.apk.extract.FrameworkFiles;
import io.github.abdurazaaqmohammed.domain.apk.extract.FrameworkResourcePort;
import io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress;

/** Storage/network adapter delegating framework resource helpers through engine ports. */
public final class FrameworkResourceImpl implements FrameworkResourcePort {

    private final Context appContext;
    private final FrameworkEnginePort frameworkEngine;

    public FrameworkResourceImpl(Context context, FrameworkEnginePort frameworkEngine) {
        Context app = context != null ? context.getApplicationContext() : null;
        this.appContext = app != null ? app : context;
        this.frameworkEngine = frameworkEngine;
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
        return frameworkEngine.defaultFrameworkApi();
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
        return frameworkEngine.resolveFrameworkIndex(versions, savedVersion);
    }

    @Override
    public boolean isFrameworkAvailable(int apiLevel) {
        return frameworkEngine.isFrameworkAvailable(apiLevel);
    }

    @Override
    public File frameworksDirectory() {
        return UiPrefs.frameworkDir(appContext);
    }

    @Override
    public File ensureFrameworkExtracted(int apiLevel) throws IOException {
        return frameworkEngine.ensureFrameworkExtracted(apiLevel);
    }

    @Override
    public void downloadFrameworks(OperationProgress progress) throws IOException {
        frameworkEngine.downloadFrameworks(progress);
    }
}

package io.github.abdurazaaqmohammed.domain.viewer.image;

import java.io.File;

/** Motion-photo location metadata, mirroring the detector's info value. */
public final class LivePhotoInfo {
    public final long videoOffset;
    public final File sidecarFile;
    public final String mime;

    public LivePhotoInfo(long videoOffset, File sidecarFile, String mime) {
        this.videoOffset = videoOffset;
        this.sidecarFile = sidecarFile;
        this.mime = mime;
    }

    public boolean isEmbedded() {
        return videoOffset >= 0 && sidecarFile == null;
    }

    public boolean isSidecar() {
        return sidecarFile != null;
    }
}

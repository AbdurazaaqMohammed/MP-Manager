package io.github.abdurazaaqmohammed.domain.viewer.image;

import java.io.File;

/** Motion-photo location metadata, mirroring the detector's info value. */
public final class LivePhotoInfo {
    public final long videoOffset;
    public final File sidecarFile;
    public final String mime;
    public final long videoLength;
    public final String containerEntry;

    public LivePhotoInfo(long videoOffset, File sidecarFile, String mime) {
        this(videoOffset, sidecarFile, mime, -1L, null);
    }

    public LivePhotoInfo(long videoOffset, File sidecarFile, String mime,
                         long videoLength, String containerEntry) {
        this.videoOffset = videoOffset;
        this.sidecarFile = sidecarFile;
        this.mime = mime;
        this.videoLength = videoLength;
        this.containerEntry = containerEntry;
    }

    public boolean isEmbedded() {
        return sidecarFile == null && (videoOffset >= 0 || containerEntry != null);
    }

    public boolean isSidecar() {
        return sidecarFile != null;
    }
}

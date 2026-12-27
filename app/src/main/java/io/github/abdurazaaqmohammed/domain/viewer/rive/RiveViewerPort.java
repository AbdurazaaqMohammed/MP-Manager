package io.github.abdurazaaqmohammed.domain.viewer.rive;

import java.io.File;
import java.io.IOException;

/**
 * Domain port for non-widget Rive viewer work: native runtime readiness and
 * download, file validation and byte loading, artboard/animation/state machine
 * metadata extraction, toolbar summary text, thumbnail cache storage and
 * runtime license notice loading.
 *
 * <p>Rendering and playback on the Rive view widget stay in the view layer.
 * Methods that touch disk, network or native libraries run synchronously on
 * the calling thread and must be invoked off the main thread.</p>
 */
public interface RiveViewerPort {

    /** True when the Rive native library is already loaded in this process. */
    boolean isRuntimeLoaded();

    /** Cheap existence hint for an already downloaded runtime library. */
    boolean isRuntimeInstalled();

    /**
     * Initializes the Rive runtime, downloading the pinned native library
     * first when needed. Runs on the calling thread. Cancelling the caller's
     * thread interrupts between download chunks.
     */
    void ensureRuntimeDownloaded(RiveProgressListener listener) throws IOException;

    /**
     * Validates and reads a Rive file (never downloads the runtime) and
     * extracts artboard, state machine and animation names. Returns a
     * typed {@link RiveLoadResult} instead of throwing.
     */
    RiveLoadResult load(File source);

    /** One-line plain summary of artboard, animation and state machine counts. */
    String summary(int artboards, int animations, int stateMachines);

    /** Target square edge in pixels for captured preview thumbnails. */
    int thumbnailSizePx();

    /**
     * Stores a captured preview frame supplied as PNG bytes in the thumbnail
     * cache under {@code source}'s cache key. Pass the original pre-staging
     * source when cache keying by the listing's path is desired.
     */
    void storeThumbnail(File source, byte[] pngBytes);

    /**
     * Returns the full plain-text runtime license notice, including the pinned
     * runtime version header, read from the bundled asset.
     */
    String readLicenseNotice() throws IOException;
}

package io.github.abdurazaaqmohammed.domain.viewer.rive;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Immutable outcome of loading a Rive source file.
 *
 * <p>When {@link #status} is {@link Status#OK}, {@link #bytes} holds the
 * validated file bytes to hand to the view's byte-array entry point and
 * {@link #artboards} lists the artboards in runtime order. An empty
 * {@code artboards} list on OK means the file parsed but has no artboards.
 * For {@link Status#FAILED}, {@link #message} holds the brief failure detail.
 */
public final class RiveLoadResult {

    public enum Status {
        OK,
        NOT_RIVE,
        RUNTIME_NOT_DOWNLOADED,
        RUNTIME_DOWNLOAD_FAILED,
        FAILED
    }

    public final Status status;
    public final String message;
    public final byte[] bytes;
    public final List<RiveArtboardInfo> artboards;

    public RiveLoadResult(Status status, String message, byte[] bytes,
                          List<RiveArtboardInfo> artboards) {
        this.status = status == null ? Status.FAILED : status;
        this.message = message == null ? "" : message;
        this.bytes = bytes;
        this.artboards = artboards == null
                ? Collections.<RiveArtboardInfo>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(artboards));
    }

    public static RiveLoadResult ok(byte[] bytes, List<RiveArtboardInfo> artboards) {
        return new RiveLoadResult(Status.OK, "", bytes, artboards);
    }

    public static RiveLoadResult ofError(Status status, String message) {
        return new RiveLoadResult(status, message, null,
                Collections.<RiveArtboardInfo>emptyList());
    }
}

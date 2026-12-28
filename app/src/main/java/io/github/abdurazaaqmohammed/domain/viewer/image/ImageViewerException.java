package io.github.abdurazaaqmohammed.domain.viewer.image;

import java.io.IOException;

/** Load/render failure that may carry decoded XML source for inspection. */
public class ImageViewerException extends IOException {
    public final String xml;

    public ImageViewerException(String message, String xml, Throwable cause) {
        super(message, cause);
        this.xml = xml;
    }
}

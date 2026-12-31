package io.github.abdurazaaqmohammed.domain.viewer.image;

/** Result of an asynchronous bitmap decode. */
public final class ImageLoadResult {
    public final int width;
    public final int height;
    public final String errorMessage;

    public ImageLoadResult(int width, int height, String errorMessage) {
        this.width = width;
        this.height = height;
        this.errorMessage = errorMessage;
    }

    public boolean ok() {
        return width > 0 && height > 0;
    }
}

package io.github.abdurazaaqmohammed.domain.viewer.image;

import android.graphics.Bitmap;

/** Result of an asynchronous bitmap decode. */
public final class ImageLoadResult {
    public final Bitmap bitmap;
    public final int width;
    public final int height;
    public final String errorMessage;

    public ImageLoadResult(Bitmap bitmap, String errorMessage) {
        this.bitmap = bitmap;
        this.width = bitmap == null ? 0 : bitmap.getWidth();
        this.height = bitmap == null ? 0 : bitmap.getHeight();
        this.errorMessage = errorMessage;
    }

    public boolean ok() {
        return bitmap != null;
    }
}

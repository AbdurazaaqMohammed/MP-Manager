package io.github.abdurazaaqmohammed.domain.viewer.image;

import android.graphics.Bitmap;

/** Result of an asynchronous drawable render and initial rasterization. */
public final class DrawableLoadResult {
    public final DrawableRenderSession session;
    public final DrawableInfo info;
    public final Bitmap bitmap;
    public final String errorMessage;
    public final String fallbackXml;

    public DrawableLoadResult(DrawableRenderSession session, DrawableInfo info,
                              Bitmap bitmap, String errorMessage, String fallbackXml) {
        this.session = session;
        this.info = info;
        this.bitmap = bitmap;
        this.errorMessage = errorMessage;
        this.fallbackXml = fallbackXml;
    }

    public boolean ok() {
        return session != null && errorMessage == null;
    }
}

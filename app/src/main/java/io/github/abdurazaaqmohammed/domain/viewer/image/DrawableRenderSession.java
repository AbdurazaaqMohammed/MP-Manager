package io.github.abdurazaaqmohammed.domain.viewer.image;

import android.graphics.Bitmap;

/**
 * Open drawable preview session that can be re-rasterized for different
 * drawable states and levels without exposing a framework Drawable.
 */
public interface DrawableRenderSession extends AutoCloseable {

    /** Immutable decoded XML and intrinsic-size metadata. */
    DrawableInfo info();

    /**
     * Draws at up to {@code targetPx} on each axis preserving aspect ratio.
     * {@code state} is an Android state-id array (empty or null for default);
     * returns null when the session is closed or allocation fails.
     */
    Bitmap rasterize(int[] state, int level, int targetPx);

    /** Releases the underlying drawable reference; later rasterize calls return null. */
    @Override
    void close();
}

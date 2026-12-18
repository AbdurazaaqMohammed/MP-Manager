package io.github.abdurazaaqmohammed.feature.reader;

import android.graphics.Bitmap;

import java.io.File;

/**
 * Shared HTML-to-bitmap rasterizer for the Office engine's image mode.
 * Renders one unit's chapter HTML in an offscreen WebView on the main thread
 * and captures it as a bitmap; the result is a frozen snapshot (never re-laid
 * out). Slicing logic per format (sheet/slide/document page) lives with the
 * engine; this class only knows "render this HTML file at this size".
 */
final class OfficeHtmlRasterizer {

    private OfficeHtmlRasterizer() {}

    static Bitmap render(OfficeDocEngine engine, int page, int targetWidthPx) throws Exception {
        // Implemented in the rasterizer slice; wired behind the reader's
        // image-mode toggle, so nothing calls it until then.
        throw new UnsupportedOperationException("Office image mode not implemented yet");
    }
}

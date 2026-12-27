package io.github.abdurazaaqmohammed.domain.reader.pdf;

import android.graphics.Bitmap;

/** Domain session for rendering PDF pages without exposing framework PdfRenderer to UI. */
public interface PdfRenderSession extends AutoCloseable {
    int pageCount();

    /** Returns {width, height} in page points/pixels. */
    int[] pageSize(int index) throws Exception;

    /** Renders page into the supplied bitmap using display render mode. */
    void renderPage(int index, Bitmap target) throws Exception;

    @Override
    void close();
}

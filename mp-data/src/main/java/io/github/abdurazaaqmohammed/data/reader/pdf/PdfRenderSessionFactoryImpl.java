package io.github.abdurazaaqmohammed.data.reader.pdf;

import android.graphics.Bitmap;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;

import io.github.abdurazaaqmohammed.domain.reader.pdf.PdfRenderSession;
import io.github.abdurazaaqmohammed.domain.reader.pdf.PdfRenderSessionFactory;

import java.io.File;
import java.io.IOException;

/** Delegates PDF rendering to Android's PdfRenderer with lifecycle-owned descriptor. */
public final class PdfRenderSessionFactoryImpl implements PdfRenderSessionFactory {
    @Override
    public PdfRenderSession open(File pdf) throws IOException {
        final ParcelFileDescriptor pfd = ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY);
        try {
            final PdfRenderer renderer = new PdfRenderer(pfd);
            return new Session(renderer, pfd);
        } catch (IOException | RuntimeException e) {
            try {
                pfd.close();
            } catch (IOException ignored) {
            }
            throw e;
        }
    }

    private static final class Session implements PdfRenderSession {
        private final PdfRenderer renderer;
        private final ParcelFileDescriptor pfd;
        private boolean closed;

        Session(PdfRenderer renderer, ParcelFileDescriptor pfd) {
            this.renderer = renderer;
            this.pfd = pfd;
        }

        @Override
        public int pageCount() {
            return renderer.getPageCount();
        }

        @Override
        public int[] pageSize(int index) throws Exception {
            PdfRenderer.Page page = null;
            try {
                page = renderer.openPage(index);
                return new int[]{page.getWidth(), page.getHeight()};
            } finally {
                if (page != null) page.close();
            }
        }

        @Override
        public void renderPage(int index, Bitmap target) throws Exception {
            PdfRenderer.Page page = null;
            try {
                page = renderer.openPage(index);
                page.render(target, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            } finally {
                if (page != null) page.close();
            }
        }

        @Override
        public void close() {
            if (closed) return;
            closed = true;
            try {
                renderer.close();
            } finally {
                try {
                    pfd.close();
                } catch (IOException ignored) {
                }
            }
        }
    }
}

package io.github.abdurazaaqmohammed.feature.reader;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.List;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;

/**
 * Fixed-page PDF rendering on the platform PdfRenderer (no external library).
 * Plain text and the outline come from MupdfPack when the optional pack is installed.
 */
public final class PdfPageEngine implements ReaderEngine {

    private final File file;
    private final ParcelFileDescriptor pfd;
    private final PdfRenderer renderer;
    private final Object lock = new Object();
    private final List<int[]> aspects = new ArrayList<>();
    private String[] pageTexts; // null until the text pack provides them
    private List<TocEntry> outline; // null until the text pack provides the PDF outline
    private java.util.Map<Integer, List<float[]>> searchQuads = java.util.Collections.emptyMap();
    private java.util.Map<Integer, List<float[]>> quoteRects = java.util.Collections.emptyMap();

    private PdfPageEngine(File file, ParcelFileDescriptor pfd, PdfRenderer renderer) {
        this.file = file;
        this.pfd = pfd;
        this.renderer = renderer;
    }

    public static PdfPageEngine open(File pdf) throws Exception {
        try (FileInputStream fis = new FileInputStream(pdf)) {
            byte[] header = new byte[4];
            if (fis.read(header) != 4 || header[0] != '%' || header[1] != 'P'
                    || header[2] != 'D' || header[3] != 'F') {
                throw new java.io.IOException("Not a PDF file");
            }
        }
        ParcelFileDescriptor pfd = ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY);
        PdfRenderer renderer;
        try {
            renderer = new PdfRenderer(pfd);
        } catch (Exception e) {
            try { pfd.close(); } catch (Exception ignored) {}
            throw e;
        }
        PdfPageEngine engine = new PdfPageEngine(pdf, pfd, renderer);
        synchronized (engine.lock) {
            for (int i = 0; i < renderer.getPageCount(); i++) {
                PdfRenderer.Page page = renderer.openPage(i);
                try {
                    engine.aspects.add(new int[]{Math.max(1, page.getWidth()), Math.max(1, page.getHeight())});
                } finally {
                    page.close();
                }
            }
        }
        return engine;
    }

    @Override
    public void setPageTexts(String[] texts) {
        pageTexts = texts;
    }

    @Override
    public void setOutline(List<TocEntry> entries) {
        outline = entries;
    }

    @Override
    public void setSearchQuads(java.util.Map<Integer, List<float[]>> quads) {
        searchQuads = quads == null ? java.util.Collections.emptyMap() : quads;
    }

    @Override
    public void setQuoteRects(java.util.Map<Integer, List<float[]>> rects) {
        quoteRects = rects == null ? java.util.Collections.emptyMap() : rects;
    }

    @Override
    public List<float[]> searchQuads(int unit) {
        List<float[]> found = searchQuads.get(unit);
        List<float[]> quoted = quoteRects.get(unit);
        if (found == null && quoted == null) return java.util.Collections.emptyList();
        if (quoted == null) return found;
        if (found == null) return quoted;
        List<float[]> combined = new ArrayList<>(found.size() + quoted.size());
        combined.addAll(found);
        combined.addAll(quoted);
        return combined;
    }

    @Override
    public boolean hasPageTexts() {
        return pageTexts != null;
    }

    @Override public ReaderFormat format() { return ReaderFormat.PDF; }
    @Override public String title() { return ReaderEngine.stripExtension(file.getName()); }
    @Override public int unitCount() { return renderer.getPageCount(); }

    @Override
    public List<TocEntry> toc() {
        if (outline != null && !outline.isEmpty()) return new ArrayList<>(outline);
        List<TocEntry> entries = new ArrayList<>();
        for (int i = 0; i < unitCount(); i++) {
            entries.add(new TocEntry("Page " + (i + 1), i, 0f));
        }
        return entries;
    }

    @Override public File chapterFile(int unit) { return null; }

    @Override
    public String unitText(int unit) {
        if (pageTexts == null || unit < 0 || unit >= pageTexts.length) return null;
        return pageTexts[unit];
    }

    @Override
    public Bitmap renderPage(int unit, int targetWidthPx) {
        synchronized (lock) {
            if (renderer == null) return null;
            PdfRenderer.Page page = null;
            Bitmap bitmap = null;
            try {
                page = renderer.openPage(unit);
                int pw = Math.max(1, page.getWidth());
                int ph = Math.max(1, page.getHeight());
                int width = targetWidthPx > 0 ? targetWidthPx : pw;
                int height = Math.max(1, (int) ((float) ph / pw * width));
                bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                bitmap.eraseColor(Color.WHITE);
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                return bitmap;
            } catch (Throwable ignored) {
                if (bitmap != null) bitmap.recycle();
                return null;
            } finally {
                if (page != null) {
                    try { page.close(); } catch (Exception ignored) {}
                }
            }
        }
    }

    @Override
    public int[] pageAspect(int unit) {
        return unit >= 0 && unit < aspects.size() ? aspects.get(unit) : null;
    }

    @Override
    public void close() {
        synchronized (lock) {
            try { renderer.close(); } catch (Exception ignored) {}
            try { pfd.close(); } catch (Exception ignored) {}
        }
    }
}

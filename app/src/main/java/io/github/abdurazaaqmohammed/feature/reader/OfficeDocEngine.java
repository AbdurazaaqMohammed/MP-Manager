package io.github.abdurazaaqmohammed.feature.reader;

import android.graphics.Bitmap;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Unified OOXML preview engine: xlsx workbooks, pptx decks and (later slice)
 * upgraded docx documents. One class per the ImagePageEngine family precedent:
 * each format gets its own loader, they share zip/xml helpers from
 * TextBookEngine, OOXML unit conversions and the session/chapter plumbing.
 *
 * <p>HTML model: every unit (sheet / slide / document part) is written as one
 * chapter HTML file into the session dir, so the reader shows it through the
 * existing GeneratedBookClient pipeline (styleable, selectable text). Units
 * also render as fixed page images through OfficeHtmlRasterizer; each unit
 * keeps a prepared {@link PageSpec} describing its canvas.</p>
 */
public final class OfficeDocEngine implements ReaderEngine {

    /** Canvas description for one unit; drives image-mode rasterization. */
    static final class PageSpec {
        final int widthPx;
        final int heightPx;

        PageSpec(int widthPx, int heightPx) {
            this.widthPx = widthPx;
            this.heightPx = heightPx;
        }
    }

    private final ReaderFormat format;
    private final String title;
    private final File sessionDir;
    private final List<File> unitFiles = new ArrayList<>();
    private final List<String> unitTexts = new ArrayList<>();
    private final List<TocEntry> toc = new ArrayList<>();
    private final List<PageSpec> pageSpecs = new ArrayList<>();

    private OfficeDocEngine(ReaderFormat format, String title, File sessionDir) {
        this.format = format;
        this.title = title;
        this.sessionDir = sessionDir;
    }

    public static OfficeDocEngine open(File book, File cacheRoot) throws Exception {
        ReaderFormat format = ReaderFormat.detect(book);
        if (format == null) throw new IOException("Unsupported reader format");
        if (!format.isOfficeFormat()) throw new IOException("Not an office format");
        if (!cacheRoot.isDirectory() && !cacheRoot.mkdirs() && !cacheRoot.isDirectory()) {
            throw new IOException("Cannot create reader cache");
        }
        File dir = new File(cacheRoot, "office-" + System.nanoTime());
        if (!dir.mkdir()) throw new IOException("Cannot create reader session");
        OfficeDocEngine engine = new OfficeDocEngine(format, ReaderEngine.stripExtension(book.getName()), dir);
        boolean ok = false;
        try {
            switch (format) {
                case XLSX: XlsxLoader.load(book, engine); break;
                case PPTX: PptxLoader.load(book, engine); break;
                default: throw new IOException("Format not handled by the office engine yet");
            }
            if (engine.unitFiles.isEmpty()) throw new IOException(engine.format.name() + " has no readable content");
            ok = true;
            return engine;
        } finally {
            if (!ok) ReaderStore.deleteTree(dir);
        }
    }

    // ---- ReaderEngine ----

    @Override public ReaderFormat format() { return format; }

    @Override public String title() { return title; }

    @Override public int unitCount() { return unitFiles.size(); }

    @Override public List<TocEntry> toc() { return new ArrayList<>(toc); }

    @Override public File chapterFile(int unit) { return unitFiles.get(unit); }

    @Override public String unitText(int unit) { return unitTexts.get(unit); }

    @Override public boolean supportsPageImages() { return true; }

    @Override public int imagePageCount() { return unitFiles.size(); }

    @Override public float imagePageAspect(int page) {
        PageSpec spec = pageSpecs.get(page);
        return spec.heightPx <= 0 ? 0f : (float) spec.widthPx / spec.heightPx;
    }

    @Override public int[] pageAspect(int unit) {
        PageSpec spec = pageSpecs.get(unit);
        return new int[]{spec.widthPx, spec.heightPx};
    }

    @Override public Bitmap renderPageImage(int page, int targetWidthPx) throws Exception {
        return OfficeHtmlRasterizer.render(this, page, targetWidthPx);
    }

    /** Fixed-page pipeline: office units are HTML "chapters", not bitmaps. */
    @Override public Bitmap renderPage(int unit, int targetWidthPx) { return null; }

    @Override public void close() {
        ReaderStore.deleteTree(sessionDir);
    }

    /** Session dir access for the rasterizer (chapter + resource files live here). */
    File sessionDir() { return sessionDir; }

    PageSpec pageSpec(int unit) { return pageSpecs.get(unit); }

    // ---- Loader callbacks ----

    /**
     * Appends one unit. {@code bodyHtml} is the unit's inner HTML (table rows,
     * positioned divs), wrapped by {@link ReaderEngine#chapterHtml}. Titles
     * feed the TOC; plain text feeds search/TTS; the spec drives image mode.
     */
    void addUnit(String unitTitle, String bodyHtml, String plainText, PageSpec spec)
            throws java.io.IOException {
        int unit = unitFiles.size();
        File file = new File(sessionDir, String.format(java.util.Locale.ROOT, "unit-%04d.html", unit));
        try (java.io.OutputStreamWriter out = new java.io.OutputStreamWriter(
                new java.io.FileOutputStream(file), java.nio.charset.StandardCharsets.UTF_8)) {
            out.write(ReaderEngine.chapterHtml(bodyHtml == null ? "" : bodyHtml));
        }
        unitFiles.add(file);
        unitTexts.add(plainText == null ? "" : plainText);
        pageSpecs.add(spec);
        toc.add(new TocEntry(unitTitle == null || unitTitle.isEmpty()
                ? defaultUnitLabel(unit) : unitTitle, unit, 0f));
        OfficeDiagnosticLog.log(null, "unit %d title=%s htmlBytes=%d textChars=%d spec=%dx%d",
                unit, unitTitle, file.length(),
                plainText == null ? 0 : plainText.length(),
                spec == null ? 0 : spec.widthPx, spec == null ? 0 : spec.heightPx);
    }

    private static String defaultUnitLabel(int unit) {
        return "Part " + (unit + 1);
    }
}

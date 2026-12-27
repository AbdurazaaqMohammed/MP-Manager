package io.github.abdurazaaqmohammed.domain.reader.pack;

import java.io.File;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;

/**
 * Port for the optional MuPDF and DjVu native packs and PDF static text/outline
 * extraction, search highlight quads, and word hit-testing.
 * Download and extraction calls run on the caller thread.
 */
public interface ReaderPackPort {

    boolean isMupdfInstalled();

    boolean isDjvuInstalled();

    void ensureMupdfInstalled(ProgressListener listener) throws Exception;

    void ensureDjvuInstalled(ProgressListener listener) throws Exception;

    String[] extractPdfPageTexts(File pdf) throws Exception;

    Map<Integer, List<float[]>> extractPdfSearchQuads(File pdf, String query) throws Exception;

    List<ReaderEngine.TocEntry> pdfOutline(File pdf) throws Exception;

    WordHitInfo wordAtPdfPoint(File pdf, int pageIndex, float px, float py) throws Exception;
}

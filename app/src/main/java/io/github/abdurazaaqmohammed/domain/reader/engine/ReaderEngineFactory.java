package io.github.abdurazaaqmohammed.domain.reader.engine;

import java.io.File;

import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;

/**
 * Opens reader engines for concrete document formats without exposing platform
 * runtime types or concrete engine classes to callers.
 */
public interface ReaderEngineFactory {

    ReaderEngine openPdf(File pdf) throws Exception;

    ReaderEngine openEpub(File epub, File cacheRoot) throws Exception;

    ReaderEngine openText(File book, File cacheRoot) throws Exception;

    ReaderEngine openImagePages(File book, File cacheRoot) throws Exception;

    ReaderEngine openOffice(File book, File cacheDir) throws Exception;

    ReaderEngine openDjvu(File djvu) throws Exception;

    /**
     * Format-dispatching convenience entry point mirroring the unified reader's
     * IO open path. {@code cacheRoot} is the reader cache directory (the activity
     * passes {@code new File(cacheDir, "reader")}): EPUB uses its {@code "epub"}
     * child directory, CBZ/CBR and reflowable text formats use {@code cacheRoot}
     * directly, and PDF/DJVU do not use {@code cacheRoot}. Spreadsheet and slide
     * formats ({@code XLSX}, {@code PPTX}) route to {@link #openOffice}; {@code DOCX}
     * follows the unified reader's default reflowable branch via {@link #openText}.
     */
    ReaderEngine open(ReaderFormat format, File source, File cacheRoot) throws Exception;

    /** Appends one message to the reader diagnostic ring-buffer log. */
    void logOfficeDiagnostic(String message);
}

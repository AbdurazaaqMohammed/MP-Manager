package io.github.abdurazaaqmohammed.feature.reader.engine;

import android.content.Context;

import java.io.File;

import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;
import io.github.abdurazaaqmohammed.domain.reader.engine.ReaderEngineFactory;
import io.github.abdurazaaqmohammed.feature.reader.DjvuEngine;
import io.github.abdurazaaqmohammed.feature.reader.EpubEngine;
import io.github.abdurazaaqmohammed.feature.reader.ImagePageEngine;
import io.github.abdurazaaqmohammed.feature.reader.OfficeDiagnosticLog;
import io.github.abdurazaaqmohammed.feature.reader.OfficeDocEngine;
import io.github.abdurazaaqmohammed.feature.reader.PdfPageEngine;
import io.github.abdurazaaqmohammed.feature.reader.TextBookEngine;

/**
 * Storage/data-layer adapter that delegates engine creation to the existing
 * reader engines and keeps platform context usage inside the implementation.
 */
public final class ReaderEngineFactoryImpl implements ReaderEngineFactory {

    private final Context context;

    public ReaderEngineFactoryImpl(Context context) {
        Context app = context.getApplicationContext();
        this.context = app != null ? app : context;
    }

    @Override
    public ReaderEngine openPdf(File pdf) throws Exception {
        return PdfPageEngine.open(pdf);
    }

    @Override
    public ReaderEngine openEpub(File epub, File cacheRoot) throws Exception {
        return EpubEngine.open(epub, cacheRoot);
    }

    @Override
    public ReaderEngine openText(File book, File cacheRoot) throws Exception {
        return TextBookEngine.open(book, cacheRoot);
    }

    @Override
    public ReaderEngine openImagePages(File book, File cacheRoot) throws Exception {
        return ImagePageEngine.open(book, cacheRoot);
    }

    @Override
    public ReaderEngine openOffice(File book, File cacheDir) throws Exception {
        return OfficeDocEngine.open(book, cacheDir);
    }

    @Override
    public ReaderEngine openDjvu(File djvu) throws Exception {
        return DjvuEngine.open(context, djvu);
    }

    @Override
    public ReaderEngine open(ReaderFormat format, File source, File cacheRoot) throws Exception {
        if (format == null) throw new IllegalArgumentException("format must not be null");
        switch (format) {
            case PDF:
                return openPdf(source);
            case EPUB:
                return openEpub(source, new File(cacheRoot, "epub"));
            case CBZ:
            case CBR:
                return openImagePages(source, cacheRoot);
            case DJVU:
                return openDjvu(source);
            case XLSX:
            case PPTX:
                return openOffice(source, cacheRoot);
            default:
                return openText(source, cacheRoot);
        }
    }

    @Override
    public void logOfficeDiagnostic(String message) {
        OfficeDiagnosticLog.log(context, message);
    }
}

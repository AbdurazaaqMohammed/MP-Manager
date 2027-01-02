package io.github.abdurazaaqmohammed.feature.reader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.util.List;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;

/**
 * Device proof for the optional MuPDF pack: verified AAR download, per-ABI
 * library extraction, native load and PDF structured-text extraction.
 * Requires network access to the MuPDF Maven repository, like the Rive test.
 */
@SdkSuppress(minSdkVersion = 26)
public class MupdfPackDeviceTest {

    private File pdf;

    @After
    public void tearDown() {
        if (pdf != null) pdf.delete();
    }

    @Test
    public void downloadsAndExtractsPdfText() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        pdf = File.createTempFile("mupdf-proof-", ".pdf", context.getFilesDir());
        PdfDocument document = new PdfDocument();
        try (FileOutputStream out = new FileOutputStream(pdf)) {
            Paint paint = new Paint();
            paint.setTextSize(24);
            PdfDocument.Page page = document.startPage(
                    new PdfDocument.PageInfo.Builder(400, 600, 1).create());
            page.getCanvas().drawText("NeedleWord on page one", 20, 60, paint);
            document.finishPage(page);
            document.writeTo(out);
        } finally {
            document.close();
        }

        MupdfPack.ensureInstalled(context, null);
        assertTrue("MuPDF library installed", MupdfPack.isInstalled(context));

        String[] texts = MupdfPack.extractPageTexts(context, pdf);
        assertEquals(1, texts.length);
        assertTrue("extracted text carries the drawn word: " + texts[0],
                texts[0].contains("NeedleWord"));

        List<ReaderEngine.TocEntry> outline = MupdfPack.pdfOutline(context, pdf);
        assertTrue("outline call completes", outline != null);
    }
}

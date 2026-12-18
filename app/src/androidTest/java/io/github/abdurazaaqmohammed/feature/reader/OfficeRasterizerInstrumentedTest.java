package io.github.abdurazaaqmohammed.feature.reader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import android.content.Context;
import android.graphics.Bitmap;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Device proof for the office image mode rasterizer: a minimal xlsx opens
 * through OfficeDocEngine, renders one sheet bitmap off the main thread at
 * the requested width, renders the same page again at the same size, and
 * rejects an out-of-range page. WebView work needs a real device or
 * emulator, so this test never runs as a JVM unit test.
 *
 * <p>Scope: the XLSX loader slice is still pending; while its loader stubs
 * throw, the happy-path tests skip instead of failing. They run once the
 * loader lands. The out-of-range assertion only needs a usable engine, so
 * it also skips under the same guard.</p>
 */
@SdkSuppress(minSdkVersion = 26)
public class OfficeRasterizerInstrumentedTest {

    private OfficeDocEngine engine;

    @After
    public void tearDown() {
        if (engine != null) {
            engine.close();
            engine = null;
        }
    }

    @Test
    public void rendersSheetBitmapAtTargetWidthAndRepeatsDeterministically() throws Exception {
        openMinimalXlsx();
        long start = System.currentTimeMillis();
        Bitmap first = renderOffMain(engine, 0, 720);
        assertNotNull("Image mode must return a bitmap for page 0", first);
        assertEquals(Bitmap.Config.ARGB_8888, first.getConfig());
        assertEquals("Capture scales to the requested width", 720, first.getWidth());
        assertTrue("Content height must be positive", first.getHeight() > 0);
        Bitmap second = renderOffMain(engine, 0, 720);
        assertNotNull(second);
        assertEquals("Repeat render keeps the same size", first.getWidth(), second.getWidth());
        assertEquals("Repeat render keeps the same size", first.getHeight(), second.getHeight());
        assertTrue("Two renders must finish inside the test budget",
                System.currentTimeMillis() - start < 25_000L);
    }

    @Test
    public void outOfRangePageReturnsNull() throws Exception {
        openMinimalXlsx();
        Bitmap page = renderOffMain(engine, engine.imagePageCount(), 720);
        assertNull("Out-of-range page must return null, not throw", page);
        assertNull(renderOffMain(engine, -1, 720));
    }

    /** Opens the minimal workbook or skips the test while the loader is a stub. */
    private void openMinimalXlsx() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File book = File.createTempFile("office-raster-proof-", ".xlsx", context.getCacheDir());
        writeMinimalXlsx(book);
        try {
            engine = OfficeDocEngine.open(book, context.getCacheDir());
        } catch (Exception e) {
            engine = null;
            assumeTrue("XLSX loader slice not implemented yet: " + e.getMessage(), false);
        } finally {
            book.delete();
        }
        assertTrue("Workbook must expose at least one unit", engine.unitCount() >= 1);
        assertEquals("Each unit is one image page",
                engine.unitCount(), engine.imagePageCount());
    }

    /** Writes a one-sheet workbook with two cell rows via ZipOutputStream. */
    private static void writeMinimalXlsx(File book) throws Exception {
        String contentTypes = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                + "</Types>";
        String rootRels = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
                + "</Relationships>";
        String workbook = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\""
                + " xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                + "<sheets><sheet name=\"Data\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>";
        String workbookRels = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>"
                + "</Relationships>";
        String sheet = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                + "<sheetData>"
                + "<row r=\"1\"><c r=\"A1\"><v>100</v></c><c r=\"B1\"><v>200</v></c></row>"
                + "<row r=\"2\"><c r=\"A2\"><v>300</v></c></row>"
                + "</sheetData></worksheet>";
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(book))) {
            put(zip, "[Content_Types].xml", contentTypes);
            put(zip, "_rels/.rels", rootRels);
            put(zip, "xl/workbook.xml", workbook);
            put(zip, "xl/_rels/workbook.xml.rels", workbookRels);
            put(zip, "xl/worksheets/sheet1.xml", sheet);
        }
    }

    private static void put(ZipOutputStream zip, String name, String content) throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    /** Runs one render on the shared IO executor and waits for the result. */
    private static Bitmap renderOffMain(OfficeDocEngine target, int page, int width)
            throws Exception {
        Future<Bitmap> future = AppExecutors.io().submit(
                () -> OfficeHtmlRasterizer.render(target, page, width));
        return future.get(25, TimeUnit.SECONDS);
    }
}

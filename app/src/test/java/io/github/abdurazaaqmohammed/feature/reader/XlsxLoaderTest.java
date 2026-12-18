package io.github.abdurazaaqmohammed.feature.reader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class XlsxLoaderTest {

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    private File cacheDir() throws Exception {
        return folder.newFolder();
    }

    /** Build a minimal xlsx archive from name → bytes parts. */
    private File writeXlsx(String name, Map<String, String> parts) throws Exception {
        File book = folder.newFile(name);
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(book))) {
            for (Map.Entry<String, String> part : parts.entrySet()) {
                zip.putNextEntry(new ZipEntry(part.getKey()));
                zip.write(part.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return book;
    }

    private static final String RELS_ONE_SHEET =
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
            + "<Relationship Id=\"rId1\" Type=\"worksheet\" Target=\"worksheets/sheet1.xml\"/>"
            + "</Relationships>";

    private static final String RELS_TWO_SHEETS =
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
            + "<Relationship Id=\"rId1\" Type=\"worksheet\" Target=\"worksheets/sheet1.xml\"/>"
            + "<Relationship Id=\"rId2\" Type=\"worksheet\" Target=\"worksheets/sheet2.xml\"/>"
            + "</Relationships>";

    @Test
    public void twoSheetsProduceTwoTitledUnitsInOrder() throws Exception {
        Map<String, String> parts = new LinkedHashMap<>();
        parts.put("xl/workbook.xml", "<?xml version=\"1.0\"?>"
                + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>"
                + "<sheet name=\"Alpha\" sheetId=\"1\" r:id=\"rId1\"/>"
                + "<sheet name=\"Beta\" sheetId=\"2\" r:id=\"rId2\"/>"
                + "</sheets></workbook>");
        parts.put("xl/_rels/workbook.xml.rels", RELS_TWO_SHEETS);
        parts.put("xl/worksheets/sheet1.xml", "<?xml version=\"1.0\"?>"
                + "<worksheet><sheetData><row r=\"1\"><c r=\"A1\"><v>1</v></c></row></sheetData></worksheet>");
        parts.put("xl/worksheets/sheet2.xml", "<?xml version=\"1.0\"?>"
                + "<worksheet><sheetData><row r=\"1\"><c r=\"A1\"><v>2</v></c></row></sheetData></worksheet>");
        File book = writeXlsx("two.xlsx", parts);
        try (OfficeDocEngine engine = OfficeDocEngine.open(book, cacheDir())) {
            assertEquals(ReaderFormat.XLSX, engine.format());
            assertEquals(2, engine.unitCount());
            assertEquals("Alpha", engine.toc().get(0).title);
            assertEquals("Beta", engine.toc().get(1).title);
        }
    }

    @Test
    public void cellTypesRenderCorrectText() throws Exception {
        Map<String, String> parts = new LinkedHashMap<>();
        parts.put("xl/workbook.xml", "<?xml version=\"1.0\"?>"
                + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>"
                + "<sheet name=\"Types\" sheetId=\"1\" r:id=\"rId1\"/>"
                + "</sheets></workbook>");
        parts.put("xl/_rels/workbook.xml.rels", RELS_ONE_SHEET);
        parts.put("xl/sharedStrings.xml", "<?xml version=\"1.0\"?>"
                + "<sst><si><t>Shared text</t></si>"
                + "<si><r><t>Rich </t></r><r><t>Runs</t></r></si></sst>");
        parts.put("xl/worksheets/sheet1.xml", "<?xml version=\"1.0\"?>"
                + "<worksheet><sheetData><row r=\"1\">"
                + "<c r=\"A1\" t=\"s\"><v>0</v></c>"
                + "<c r=\"B1\" t=\"s\"><v>1</v></c>"
                + "<c r=\"C1\" t=\"inlineStr\"><is><t>Inline text</t></is></c>"
                + "<c r=\"D1\"><v>1234.5</v></c>"
                + "<c r=\"E1\" t=\"str\"><v>Cached</v></c>"
                + "</row></sheetData></worksheet>");
        File book = writeXlsx("types.xlsx", parts);
        try (OfficeDocEngine engine = OfficeDocEngine.open(book, cacheDir())) {
            assertEquals(1, engine.unitCount());
            String text = engine.unitText(0);
            assertTrue(text.contains("Shared text"));
            assertTrue(text.contains("Rich Runs"));
            assertTrue(text.contains("Inline text"));
            assertTrue(text.contains("1234.5"));
            assertTrue(text.contains("Cached"));
        }
    }
}

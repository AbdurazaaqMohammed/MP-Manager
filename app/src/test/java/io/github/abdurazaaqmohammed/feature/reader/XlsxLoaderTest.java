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
import io.github.abdu.domain.reader.core.ReaderFormat;
import io.github.abdu.feature.reader.OfficeDocEngine;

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

    /** Cell text must stay escaped in the HTML output. */
    @Test
    public void hostileCellTextIsEscapedInHtml() throws Exception {
        Map<String, String> parts = new LinkedHashMap<>();
        parts.put("xl/workbook.xml", "<?xml version=\"1.0\"?>"
                + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>"
                + "<sheet name=\"Hostile\" sheetId=\"1\" r:id=\"rId1\"/>"
                + "</sheets></workbook>");
        parts.put("xl/_rels/workbook.xml.rels", RELS_ONE_SHEET);
        parts.put("xl/sharedStrings.xml", "<?xml version=\"1.0\"?>"
                + "<sst><si><t>&lt;script&gt;alert(1)&lt;/script&gt;</t></si></sst>");
        parts.put("xl/worksheets/sheet1.xml", "<?xml version=\"1.0\"?>"
                + "<worksheet><sheetData><row r=\"1\">"
                + "<c r=\"A1\" t=\"s\"><v>0</v></c>"
                + "</row></sheetData></worksheet>");
        File book = writeXlsx("hostile.xlsx", parts);
        try (OfficeDocEngine engine = OfficeDocEngine.open(book, cacheDir())) {
            assertEquals(1, engine.unitCount());
            // The plain text keeps the raw characters for search and TTS.
            assertTrue(engine.unitText(0).contains("<script>alert(1)</script>"));
            String html = new String(java.nio.file.Files.readAllBytes(
                    engine.chapterFile(0).toPath()), StandardCharsets.UTF_8);
            assertTrue("escaped text missing: " + html,
                    html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
            assertTrue("raw markup leaked: " + html, !html.contains("<script>alert"));
        }
    }

    @Test
    public void realWorldWorkbookLayoutParsesFully() throws Exception {
        // Mirrors an Excel/WPS-written workbook: sheet order differs from rels
        // order, rich-run shared strings, inline strings, formula-cached
        // strings, booleans, merged cells, column widths, and a sheet with
        // more rows than the 200-row cap.
        Map<String, String> parts = new LinkedHashMap<>();
        parts.put("xl/workbook.xml", "<?xml version=\"1.0\"?>"
                + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\""
                + " xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>"
                + "<sheet name=\"\u9500\u552e\u660e\u7ec6\" sheetId=\"1\" r:id=\"rId2\"/>"
                + "<sheet name=\"Summary\" sheetId=\"2\" r:id=\"rId1\"/>"
                + "</sheets></workbook>");
        parts.put("xl/_rels/workbook.xml.rels", "<?xml version=\"1.0\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"worksheet\" Target=\"worksheets/sheet1.xml\"/>"
                + "<Relationship Id=\"rId2\" Type=\"worksheet\" Target=\"worksheets/sheet2.xml\"/>"
                + "</Relationships>");
        parts.put("xl/sharedStrings.xml", "<?xml version=\"1.0\"?>"
                + "<sst xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                + "<si><t>\u4ea7\u54c1\u540d\u79f0</t></si>"
                + "<si><t>\u6708\u4efd</t></si>"
                + "<si><r><t>\u5bcc\u6587\u672c</t></r><r><rPr><b/></rPr><t>\u52a0\u7c97\u5c3e\u90e8</t></r></si>"
                + "<si><t>Sales Report Q4</t></si>"
                + "<si><t>Empoyee &amp; Manager</t></si>"
                + "</sst>");
        // rId1 -> sheet1.xml holds the "Summary" sheet content.
        parts.put("xl/worksheets/sheet1.xml", "<?xml version=\"1.0\"?>"
                + "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                + "<cols><col min=\"1\" max=\"1\" width=\"18.5\" customWidth=\"1\"/></cols>"
                + "<sheetData>"
                + "<row r=\"1\"><c r=\"A1\" t=\"s\"><v>3</v></c><c r=\"B1\" t=\"s\"><v>4</v></c></row>"
                + "<row r=\"2\"><c r=\"A2\" t=\"s\"><v>0</v></c><c r=\"B2\"><v>1234.5</v></c>"
                + "<c r=\"C2\" t=\"b\"><v>1</v></c></row>"
                + "<row r=\"3\"><c r=\"A3\" t=\"s\"><v>1</v></c><c r=\"B3\" t=\"str\"><v>FALSE</v></c>"
                + "<c r=\"C3\"><v>42</v></c></row>"
                + "<row r=\"4\"><c r=\"A4\" t=\"s\"><v>2</v></c>"
                + "<c r=\"B4\" t=\"inlineStr\"><is><t>\u5185\u8054\u5b57\u7b26\u4e32</t></is></c></row>"
                + "</sheetData>"
                + "<mergeCells count=\"1\"><mergeCell ref=\"A1:C1\"/></mergeCells>"
                + "</worksheet>");
        // rId2 -> sheet2.xml holds "\u9500\u552e\u660e\u7ec6" with 212 rows (cap is 200).
        StringBuilder rows = new StringBuilder();
        for (int r = 1; r <= 212; r++) {
            rows.append("<row r=\"").append(r).append("\">")
                    .append("<c r=\"A").append(r).append("\" t=\"s\"><v>").append(r % 5).append("</v></c>")
                    .append("<c r=\"B").append(r).append("\"><v>").append(r * 3.5).append("</v></c>")
                    .append("</row>");
        }
        parts.put("xl/worksheets/sheet2.xml", "<?xml version=\"1.0\"?>"
                + "<worksheet><sheetData>" + rows + "</sheetData></worksheet>");

        File book = writeXlsx("real.xlsx", parts);
        try (OfficeDocEngine engine = OfficeDocEngine.open(book, cacheDir())) {
            assertEquals(ReaderFormat.XLSX, engine.format());
            assertEquals(2, engine.unitCount());
            // Workbook sheet order wins over rels order.
            assertEquals("\u9500\u552e\u660e\u7ec6", engine.toc().get(0).title);
            assertEquals("Summary", engine.toc().get(1).title);
            // First unit: the 212-row sheet, capped with a truncation marker.
            String big = engine.unitText(0);
            assertTrue(big.contains("[truncated]"));
            assertTrue(big.contains("\u4ea7\u54c1\u540d\u79f0"));
            assertTrue(big.contains("700.0"));
            // Second unit: every cell kind of the small sheet.
            String text = engine.unitText(1);
            assertTrue(text.contains("Sales Report Q4"));
            assertTrue(text.contains("Empoyee & Manager"));
            assertTrue(text.contains("\u4ea7\u54c1\u540d\u79f0"));
            assertTrue(text.contains("1234.5"));
            assertTrue(text.contains("FALSE"));
            assertTrue(text.contains("\u5bcc\u6587\u672c\u52a0\u7c97\u5c3e\u90e8"));
            assertTrue(text.contains("\u5185\u8054\u5b57\u7b26\u4e32"));
            assertTrue(text.contains("\u6708\u4efd"));
            assertTrue(text.contains("42"));
        }
    }
}

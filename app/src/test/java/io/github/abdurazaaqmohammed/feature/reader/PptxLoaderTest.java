package io.github.abdurazaaqmohammed.feature.reader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class PptxLoaderTest {

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    private File cacheDir() throws Exception {
        return folder.newFolder();
    }

    private static final String NS =
            "xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\""
            + " xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\""
            + " xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\"";

    private static String presentationXml(String sldIdList) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<p:presentation " + NS + ">"
                + "<p:sldIdLst>" + sldIdList + "</p:sldIdLst>"
                + "<p:sldSz cx=\"12192000\" cy=\"6858000\"/>"
                + "</p:presentation>";
    }

    private static String relsXml(String pairs) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + pairs + "</Relationships>";
    }

    private static void put(ZipOutputStream zip, String name, String content) throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static void put(ZipOutputStream zip, String name, byte[] content) throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content);
        zip.closeEntry();
    }

    private static final String SLIDE1 =
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
            + "<p:sld " + NS + "><p:cSld><p:spTree>"
            + "<p:sp><p:spPr><a:xfrm><a:off x=\"1905000\" y=\"762000\"/><a:ext cx=\"6096000\" cy=\"914400\"/></a:xfrm></p:spPr>"
            + "<p:txBody><a:p><a:r><a:rPr sz=\"2400\" b=\"1\"/>"
            + "<a:t>Alpha Title</a:t></a:r></a:p></p:txBody></p:sp>"
            + "</p:spTree></p:cSld></p:sld>";

    private static final String SLIDE2 =
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
            + "<p:sld " + NS + "><p:cSld><p:spTree>"
            + "<p:sp><p:spPr><a:xfrm><a:off x=\"762000\" y=\"1905000\"/><a:ext cx=\"4572000\" cy=\"914400\"/></a:xfrm></p:spPr>"
            + "<p:txBody><a:p><a:pPr algn=\"ctr\"/><a:r><a:rPr sz=\"1800\" b=\"0\">"
            + "<a:solidFill><a:srgbClr val=\"FF0000\"/></a:solidFill></a:rPr>"
            + "<a:t>Beta body</a:t></a:r></a:p></p:txBody></p:sp>"
            + "</p:spTree></p:cSld></p:sld>";

    private File pptx(String sldIdList, String presRels) throws Exception {
        File book = folder.newFile("deck.pptx");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(book))) {
            put(zip, "ppt/presentation.xml", presentationXml(sldIdList));
            put(zip, "ppt/_rels/presentation.xml.rels", relsXml(presRels));
            put(zip, "ppt/slides/slide1.xml", SLIDE1);
            put(zip, "ppt/slides/slide2.xml", SLIDE2);
        }
        return book;
    }

    /** Two slides whose rels order differs from sldIdLst order. */
    @Test
    public void slideOrderFollowsSldIdLstNotRelsOrder() throws Exception {
        // sldIdLst: slide2.xml first; rels declare slide1 first.
        File book = pptx(
                "<p:sldId id=\"256\" r:id=\"rId9\"/><p:sldId id=\"257\" r:id=\"rId4\"/>",
                "<Relationship Id=\"rId4\" Target=\"slides/slide1.xml\"/>"
                + "<Relationship Id=\"rId9\" Target=\"slides/slide2.xml\"/>");
        try (OfficeDocEngine engine = OfficeDocEngine.open(book, cacheDir())) {
            assertEquals(2, engine.unitCount());
            assertEquals("Beta body", engine.toc().get(0).title);
            assertEquals("Alpha Title", engine.toc().get(1).title);
            assertTrue(engine.unitText(0).contains("Beta body"));
            assertTrue(engine.unitText(1).contains("Alpha Title"));
        }
    }

    /** Run properties emit inline styles: sz→px, b→bold, srgbClr→color, algn→text-align. */
    @Test
    public void runPropsEmitInlineStyles() throws Exception {
        File book = pptx(
                "<p:sldId id=\"256\" r:id=\"rId1\"/>",
                "<Relationship Id=\"rId1\" Target=\"slides/slide2.xml\"/>");
        try (OfficeDocEngine engine = OfficeDocEngine.open(book, cacheDir())) {
            assertEquals(1, engine.unitCount());
            String html = readChapter(engine, 0);
            // sz=1800 -> 1800/100*96/72 = 24px
            assertTrue("font-size missing: " + html, html.contains("font-size:24px"));
            assertTrue("color missing: " + html, html.contains("color:#FF0000"));
            assertTrue("align missing", html.contains("text-align:center"));
            // b="0" must not emit bold
            assertTrue(!html.contains("font-weight:bold"));
            // Position: off x=762000 EMU -> 762000*960/12192000 = 60px
            assertTrue("left missing", html.contains("left:60px"));
            // Canvas
            assertTrue(html.contains("width:960px;height:540px"));
        }
    }

    private static final String SLIDE_MULTI_RUN =
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
            + "<p:sld " + NS + "><p:cSld><p:spTree>"
            + "<p:sp><p:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"4572000\" cy=\"914400\"/></a:xfrm></p:spPr>"
            + "<p:txBody><a:p>"
            + "<a:r><a:rPr b=\"1\"/><a:t>First</a:t></a:r>"
            + "<a:r><a:rPr><a:solidFill><a:srgbClr val=\"FF0000\"/></a:solidFill></a:rPr>"
            + "<a:t>Second</a:t></a:r>"
            + "</a:p></p:txBody></p:sp>"
            + "</p:spTree></p:cSld></p:sld>";

    /** Each run keeps its own style span. Spans must not nest in reverse. */
    @Test
    public void multiRunParagraphKeepsRunStylesOnRunText() throws Exception {
        File book = folder.newFile("multi.pptx");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(book))) {
            put(zip, "ppt/presentation.xml", presentationXml("<p:sldId id=\"256\" r:id=\"rId1\"/>"));
            put(zip, "ppt/_rels/presentation.xml.rels",
                    relsXml("<Relationship Id=\"rId1\" Target=\"slides/slide1.xml\"/>"));
            put(zip, "ppt/slides/slide1.xml", SLIDE_MULTI_RUN);
        }
        try (OfficeDocEngine engine = OfficeDocEngine.open(book, cacheDir())) {
            assertEquals(1, engine.unitCount());
            String html = readChapter(engine, 0);
            String expected = "<span style=\"font-weight:bold;\">First</span>"
                    + "<span style=\"color:#FF0000;\">Second</span>";
            assertTrue("run spans out of order: " + html, html.contains(expected));
            assertTrue(engine.unitText(0).contains("FirstSecond"));
        }
    }

    private static String readChapter(OfficeDocEngine engine, int unit) throws Exception {
        java.nio.file.Path path = engine.chapterFile(unit).toPath();
        return new String(java.nio.file.Files.readAllBytes(path), StandardCharsets.UTF_8);
    }
}

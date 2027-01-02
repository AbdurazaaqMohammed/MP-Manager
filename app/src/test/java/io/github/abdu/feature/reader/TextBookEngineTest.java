package io.github.abdu.feature.reader;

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
import java.nio.file.Files;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import io.github.abdu.domain.reader.core.ReaderEngine;
import io.github.abdu.domain.reader.core.ReaderFormat;
import io.github.abdu.feature.reader.ReaderMetadata;
import io.github.abdu.feature.reader.TextBookEngine;

public class TextBookEngineTest {

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    private File write(String name, byte[] bytes) throws Exception {
        File file = folder.newFile(name);
        Files.write(file.toPath(), bytes);
        return file;
    }

    private File cacheDir() throws Exception {
        return folder.newFolder();
    }

    @Test
    public void readsUtf8TxtAndSearches() throws Exception {
        File book = write("story.txt", ("The quick brown fox.\n\n" + "Filler line. ".repeat(50)
                + "\n\nA needle in the haystack.").getBytes(StandardCharsets.UTF_8));
        try (TextBookEngine engine = TextBookEngine.open(book, cacheDir())) {
            assertEquals(ReaderFormat.TXT, engine.format());
            assertTrue(engine.unitCount() >= 1);
            List<ReaderEngine.SearchHit> hits = engine.search("needle");
            assertEquals(1, hits.size());
            assertTrue(hits.get(0).context.contains("needle"));
        }
    }

    @Test
    public void readsWindows1251Txt() throws Exception {
        String cyrillic = "Глава первая. Наступила ночь, и город уснул.".repeat(30);
        byte[] bytes = cyrillic.getBytes("windows-1251");
        File book = write("kniga.txt", bytes);
        try (TextBookEngine engine = TextBookEngine.open(book, cacheDir())) {
            assertTrue(engine.unitText(0).contains("Глава"));
        }
    }

    @Test
    public void parsesFb2SectionsAndTitle() throws Exception {
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<FictionBook xmlns=\"http://www.gribuser.ru/xml/fictionbook/2.0\">"
                + "<description><title-info><book-title>Night Book</book-title></title-info></description>"
                + "<body>"
                + "<section><title>Morning</title><p>First light.</p></section>"
                + "<section><title>Evening</title><p>Late sun.</p><section><title>Nested</title><p>Deep.</p></section></section>"
                + "</body></FictionBook>";
        File book = write("night.fb2", xml.getBytes(StandardCharsets.UTF_8));
        try (TextBookEngine engine = TextBookEngine.open(book, cacheDir())) {
            assertEquals("Night Book", engine.title());
            assertEquals(2, engine.unitCount());
            assertEquals("Morning", engine.toc().get(0).title);
            assertTrue(engine.unitText(1).contains("Late sun"));
            assertTrue(engine.unitText(1).contains("Deep"));
        }
    }

    @Test
    public void parsesWindows1251AndEntitiesFb2Zip() throws Exception {
        String xml = "<?xml version=\"1.0\" encoding=\"windows-1251\"?>"
                + "<FictionBook>"
                + "<description><title-info><book-title>Сказка &laquo;Огонь&raquo;</book-title></title-info></description>"
                + "<body><section><title><p>Глава 1</p></title>"
                + "<p>Привет&nbsp;мир &mdash; Том & Jerry.</p>"
                + "</section></body></FictionBook>";
        File book = folder.newFile("skazka.fb2.zip");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(book))) {
            zip.putNextEntry(new ZipEntry("skazka.fb2"));
            zip.write(xml.getBytes("windows-1251"));
            zip.closeEntry();
        }
        try (TextBookEngine engine = TextBookEngine.open(book, cacheDir())) {
            assertEquals(ReaderFormat.FB2, engine.format());
            assertEquals("Сказка «Огонь»", engine.title());
            assertEquals(1, engine.unitCount());
            assertEquals("Глава 1", engine.toc().get(0).title);
            assertTrue(engine.unitText(0).contains("Привет"));
            assertTrue(engine.unitText(0).contains("Том & Jerry"));
        }
    }

    @Test
    public void parsesMalformedFb2WithLenientFallback() throws Exception {
        String broken = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<FictionBook><description><title-info><book-title>Broken & Co</book-title></title-info></description>"
                + "<body><section><title>Part One</title><p>Readable line &#8212; <br>after &#x2014; unclosed tag.</section></body>"
                + "<binary id=\"cover.jpg\">BASE64COVERJUNK</binary>";
        File book = write("broken.fb2", broken.getBytes(StandardCharsets.UTF_8));
        try (TextBookEngine engine = TextBookEngine.open(book, cacheDir())) {
            assertEquals("Broken & Co", engine.title());
            assertEquals(1, engine.unitCount());
            String unit = engine.unitText(0);
            assertTrue(unit.contains("Readable line — after — unclosed tag."));
            assertTrue(!unit.contains("BASE64COVERJUNK"));
        }
    }

    @Test
    public void parsesMalformedFb2WithoutSectionsExcludesBinaryAndDescription() throws Exception {
        String broken = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<FictionBook><description><title-info><book-title>Loose Book</book-title>"
                + "<annotation><p>Desc only</p></annotation></title-info></description>"
                + "<body><p>Body text &#8212; ok</p><br></body>"
                + "<binary id=\"c.jpg\">BASE64JUNK</binary>";
        File book = write("loose.fb2", broken.getBytes(StandardCharsets.UTF_8));
        try (TextBookEngine engine = TextBookEngine.open(book, cacheDir())) {
            assertEquals("Loose Book", engine.title());
            assertEquals(1, engine.unitCount());
            String unit = engine.unitText(0);
            assertTrue(unit.contains("Body text — ok"));
            assertTrue(!unit.contains("Desc only"));
            assertTrue(!unit.contains("BASE64JUNK"));
        }
    }

    @Test
    public void fb2SkipsEmptySectionsStripsBinaryAndOmitsEmptyTitleParagraphs() throws Exception {
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<FictionBook xmlns:l=\"http://www.w3.org/1999/xlink\">"
                + "<description><title-info><book-title>Clean FB2</book-title></title-info></description>"
                + "<body>"
                + "<section><image l:href=\"#cover.jpg\"/></section>"
                + "<section><title><p>Part 1</p><p>Intro</p></title><p>Real body text.</p></section>"
                + "</body>"
                + "<binary id=\"cover.jpg\" content-type=\"image/jpeg\">AAAA&amp;BBBB&notanentity;</binary>"
                + "<fb:binary id=\"pic.png\"/>"
                + "</FictionBook>";
        File book = write("clean.fb2", xml.getBytes(StandardCharsets.UTF_8));
        try (TextBookEngine engine = TextBookEngine.open(book, cacheDir())) {
            assertEquals("Clean FB2", engine.title());
            assertEquals(1, engine.unitCount());
            assertEquals("Part 1 Intro", engine.toc().get(0).title);
            String html = Files.readString(engine.chapterFile(0).toPath(), StandardCharsets.UTF_8);
            assertTrue(!html.contains("<p></p>"));
            assertTrue(html.contains("<h2>Part 1 Intro</h2>"));
            assertTrue(html.contains("<p>Real body text.</p>"));
            assertTrue(!html.contains("AAAA"));
        }
    }

    @Test
    public void sanitizeFb2XmlHandlesEntitiesAndBareAmpersandsInSinglePass() {
        String input = "\uFEFF<p>\u0007Tom & Jerry &amp; &laquo;Hi&raquo; &#8212; &#x2014; &#0; &#x0B; &unknown; &#; &#x;</p>";
        String out = TextBookEngine.sanitizeFb2Xml(input);
        assertEquals("<p>Tom &amp; Jerry &amp; \u00ABHi\u00BB &#8212; &#x2014;   &amp;unknown; &amp;#; &amp;#x;</p>", out);
    }

    @Test
    public void splitSpeechChunksRespectsLimitAndPreservesWords() {
        String sentence = "Глава первая. Наступила тихая ночь над городом! ";
        StringBuilder longChapter = new StringBuilder();
        for (int i = 0; i < 120; i++) longChapter.append(sentence);
        List<String> chunks = ReaderEngine.splitSpeechChunks(longChapter.toString(), 500);
        assertTrue(chunks.size() > 5);
        StringBuilder rejoined = new StringBuilder();
        for (String chunk : chunks) {
            assertTrue(!chunk.isEmpty());
            assertTrue("chunk exceeds limit: " + chunk.length(), chunk.length() <= 500);
            if (rejoined.length() > 0) rejoined.append(' ');
            rejoined.append(chunk);
        }
        assertEquals(longChapter.toString().trim(), rejoined.toString());
    }

    @Test
    public void parsesDocxHeadings() throws Exception {
        String documentXml = "<?xml version=\"1.0\"?>"
                + "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>"
                + "<w:p><w:r><w:t>Intro paragraph.</w:t></w:r></w:p>"
                + "<w:p><w:pPr><w:pStyle w:val=\"Heading1\"/></w:pPr><w:r><w:t>Chapter One</w:t></w:r></w:p>"
                + "<w:p><w:r><w:t>Body text here.</w:t></w:r></w:p>"
                + "</w:body></w:document>";
        File book = folder.newFile("notes.docx");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(book))) {
            zip.putNextEntry(new ZipEntry("word/document.xml"));
            zip.write(documentXml.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        try (TextBookEngine engine = TextBookEngine.open(book, cacheDir())) {
            assertEquals(ReaderFormat.DOCX, engine.format());
            assertTrue(engine.unitCount() >= 2);
            boolean foundChapter = engine.toc().stream().anyMatch(t -> t.title.equals("Chapter One"));
            assertTrue(foundChapter);
        }
    }

    @Test
    public void parsesOdtHeadings() throws Exception {
        String contentXml = "<?xml version=\"1.0\"?>"
                + "<office:document-content xmlns:office=\"urn:oasis:names:tc:opendocument:xmlns:office:1.0\""
                + " xmlns:text=\"urn:oasis:names:tc:opendocument:xmlns:text:1.0\"><office:body><office:text>"
                + "<text:h text:outline-level=\"1\">Start</text:h><text:p>Opening words.</text:p>"
                + "<text:h text:outline-level=\"1\">Next Part</text:h><text:p>More words.</text:p>"
                + "</office:text></office:body></office:document-content>";
        File book = folder.newFile("notes.odt");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(book))) {
            zip.putNextEntry(new ZipEntry("content.xml"));
            zip.write(contentXml.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("META-INF/manifest.xml"));
            zip.write("<manifest/>".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        try (TextBookEngine engine = TextBookEngine.open(book, cacheDir())) {
            assertEquals(ReaderFormat.ODT, engine.format());
            assertEquals(2, engine.unitCount());
            assertEquals("Next Part", engine.toc().get(1).title);
        }
    }

    @Test
    public void convertsRtfParagraphsAndUnicode() {
        String rtf = "{\\rtf1\\ansi {\\fonttbl {\\f0 Arial;}}"
                + "\\f0 First paragraph with caf\\'e9.\\par"
                + "Second \\u1055\\u1088\\u1080\\u1074\\u1077\\u1090 line.\\par}";
        String text = TextBookEngine.rtfToText(rtf);
        assertTrue(text.contains("First paragraph"));
        assertTrue(text.contains("café"));
        assertTrue(text.contains("Привет"));
        assertTrue(!text.contains("fonttbl"));
        assertTrue(!text.contains("Arial"));
    }

    @Test
    public void parsesMinimalMobi() throws Exception {
        byte[] mobi = buildMobi("<html><body><h1>Chapter 1</h1><p>Hello mobi world.</p></body></html>");
        TextBookEngine.MobiBook parsed = TextBookEngine.parseMobi(mobi);
        assertNotNull(parsed);
        assertTrue(parsed.html.contains("Hello mobi world"));
        assertEquals("Test Book", parsed.title);

        File book = write("tiny.mobi", mobi);
        try (TextBookEngine engine = TextBookEngine.open(book, cacheDir())) {
            assertEquals(ReaderFormat.MOBI, engine.format());
            assertTrue(engine.unitText(0).contains("Hello mobi world"));
        }
    }

    private static final String HUFFMAN_FIXTURE_TEXT =
            "<html><body><h1>Huffman Chapter</h1>"
            + "<p>Hello huffman world, this text was packed with the Huff CDIC dictionary.</p>"
            + "<p>Second paragraph with closing tags and repeated words the the the.</p>"
            + "<p>Numbers 0123456789 and punctuation!</p></body></html>";

    @Test
    public void parsesHuffmanCompressedMobiFixture() throws Exception {
        // Fixture generated with a Huff/CDIC encoder and validated byte-exact
        // against calibre's independent decoder (see gen script in repo history).
        byte[] bytes;
        try (java.io.InputStream in = getClass().getResourceAsStream("/huffman-sample.mobi")) {
            assertNotNull("huffman fixture resource", in);
            bytes = in.readAllBytes();
        }
        TextBookEngine.MobiBook parsed = TextBookEngine.parseMobi(bytes);
        assertNotNull(parsed);
        assertEquals("Huffman Book", parsed.title);
        assertEquals(HUFFMAN_FIXTURE_TEXT, parsed.html);

        File book = write("huffman.mobi", bytes);
        try (TextBookEngine engine = TextBookEngine.open(book, cacheDir())) {
            assertEquals(ReaderFormat.MOBI, engine.format());
            assertTrue(engine.unitText(0).contains("Hello huffman world"));
            assertTrue(engine.unitText(0).contains("Huffman Chapter"));
            assertEquals(1, engine.search("huffman world").size());
        }
    }

    @Test
    public void parsesRealKf8Az3Fixture() throws Exception {
        // Real Project Gutenberg KF8 file (Alice, public domain), validated
        // byte-for-byte against KindleUnpack's PalmdocReader on the PC side:
        // PalmDOC compression 2, KF8 indexes, trailing-data flags 0x3.
        byte[] bytes;
        try (java.io.InputStream in = getClass().getResourceAsStream("/alice-kf8.azw3")) {
            assertNotNull("kf8 fixture resource", in);
            bytes = in.readAllBytes();
        }
        TextBookEngine.MobiBook parsed = TextBookEngine.parseMobi(bytes);
        assertNotNull(parsed);
        assertEquals("Alice's Adventures in Wonderland", parsed.title);
        assertTrue("decoded length: " + parsed.html.length(), parsed.html.length() > 200_000);
        assertTrue(parsed.html.contains("Down the Rabbit-Hole"));
        assertTrue(parsed.html.contains("CHAPTER"));

        File book = write("alice-kf8.azw3", bytes);
        try (TextBookEngine engine = TextBookEngine.open(book, cacheDir())) {
            assertEquals(ReaderFormat.MOBI, engine.format());
            assertEquals("Alice's Adventures in Wonderland", engine.title());
            assertTrue(engine.search("Rabbit-Hole").size() >= 1);
        }
        ReaderMetadata.BookInfo meta = ReaderMetadata.extract(book);
        assertEquals("Lewis Carroll", meta.author);
        assertEquals(59, meta.unitCount);
    }

    @Test
    public void parsesRealHuffKf8Fixture() throws Exception {
        // Same Alice stream as the PalmDOC KF8 fixture, re-encoded as
        // Huff/CDIC (compression 17480) with a copied FDST record. Generated
        // by tools/gen-huff-kf8-fixture.py and validated byte-exact against
        // both calibre's and KindleUnpack's Huff/CDIC decoders.
        byte[] huffBytes;
        try (java.io.InputStream in = getClass().getResourceAsStream("/alice-huff-kf8.azw3")) {
            assertNotNull("huff kf8 fixture resource", in);
            huffBytes = in.readAllBytes();
        }
        TextBookEngine.MobiBook parsed = TextBookEngine.parseMobi(huffBytes);
        assertNotNull(parsed);
        assertEquals("Alice's Adventures in Wonderland", parsed.title);
        assertTrue(parsed.html.contains("Down the Rabbit-Hole"));
        assertTrue(parsed.html.contains("CHAPTER"));

        // Cross-check: Huff and PalmDOC decodings of the same stream agree.
        byte[] palmBytes;
        try (java.io.InputStream in = getClass().getResourceAsStream("/alice-kf8.azw3")) {
            palmBytes = in.readAllBytes();
        }
        TextBookEngine.MobiBook palmParsed = TextBookEngine.parseMobi(palmBytes);
        assertEquals(palmParsed.html, parsed.html);

        File book = write("alice-huff-kf8.azw3", huffBytes);
        try (TextBookEngine engine = TextBookEngine.open(book, cacheDir())) {
            assertEquals(ReaderFormat.MOBI, engine.format());
            assertTrue(engine.search("Rabbit-Hole").size() >= 1);
        }
        ReaderMetadata.BookInfo meta = ReaderMetadata.extract(book);
        assertEquals("Lewis Carroll", meta.author);
        assertEquals(8, meta.unitCount);
    }

    @Test
    public void recombinesKf8FlowsWithoutUnresolvedRefs() throws Exception {
        // Both the PalmDOC and Huff encodings of the same KF8 stream must
        // recombine: CSS flows inlined, SVG flow inlined with its raster
        // image extracted to the session dir, no kindle: refs left behind.
        for (String resource : new String[]{"/alice-kf8.azw3", "/alice-huff-kf8.azw3"}) {
            byte[] bytes;
            try (java.io.InputStream in = getClass().getResourceAsStream(resource)) {
                assertNotNull(resource, in);
                bytes = in.readAllBytes();
            }
            File book = write("alice" + (resource.contains("huff") ? "-huff" : "") + ".azw3", bytes);
            try (TextBookEngine engine = TextBookEngine.open(book, cacheDir())) {
                StringBuilder combined = new StringBuilder();
                for (int i = 0; i < engine.unitCount(); i++) {
                    combined.append(Files.readString(engine.chapterFile(i).toPath()));
                }
                String html = combined.toString();
                assertTrue(resource + " story present",
                        engine.search("Rabbit-Hole").size() >= 1);
                assertTrue(resource + " no unresolved flow refs",
                        !html.contains("kindle:flow:"));
                assertTrue(resource + " no unresolved embed refs",
                        !html.contains("kindle:embed:"));
                assertTrue(resource + " css inlined", html.contains("<style>"));
                assertTrue(resource + " svg inlined", html.contains("<svg"));
                assertTrue(resource + " cover image referenced", html.contains("img-1.jpg"));
                boolean hasJpg = false;
                File[] files = engine.sessionDir().listFiles();
                if (files != null) {
                    for (File file : files) {
                        if (file.getName().endsWith(".jpg")) hasJpg = true;
                    }
                }
                assertTrue(resource + " extracted jpg in session", hasJpg);
            }
        }
    }

    @Test
    public void palmdocDecompressHandlesLiteralAndPair() {
        // 'a' 'b' then an LZ pair reusing the two previous bytes, length 3.
        byte[] input = new byte[]{'a', 'b', (byte) 0x80, 0x0B};
        // pair 0x80 0x0B: distance = (0x800B >> 3) & 0x3FFF = 1, len = (0x0B & 7) + 3 = 6
        byte[] out = TextBookEngine.palmdocDecompress(input);
        assertEquals("abbbbbbb", new String(out, StandardCharsets.ISO_8859_1));
    }

    /** Minimal PalmDB + PalmDOC(uncompressed-literals) + MOBI header fixture. */
    static byte[] buildMobi(String html) throws Exception {
        byte[] text = html.getBytes(StandardCharsets.UTF_8);
        // PalmDOC stream: ASCII bytes > 8 are literal singles in this encoding.
        ByteArrayOutputStream palm = new ByteArrayOutputStream();
        for (byte b : text) {
            int v = b & 0xFF;
            assertTrue("fixture byte needs literal form", v > 8 && v < 0x80);
            palm.write(v);
        }
        byte[] textRecord = palm.toByteArray();

        ByteArrayOutputStream record0 = new ByteArrayOutputStream();
        // PalmDOC header (16 bytes): compression=2 (PalmDOC LZ77), text length, record count.
        record0.write(0); record0.write(2);
        record0.write(0); record0.write(0);
        record0.write((text.length >> 24) & 0xFF); record0.write((text.length >> 16) & 0xFF);
        record0.write((text.length >> 8) & 0xFF); record0.write(text.length & 0xFF);
        record0.write(0); record0.write(1);
        record0.write(0); record0.write(16);
        record0.write(0); record0.write(0);
        record0.write(0); record0.write(0);
        // MOBI header.
        record0.write(new byte[]{'M', 'O', 'B', 'I'});
        byte[] mobiHeader = new byte[264];
        // header length (offset 4 from MOBI start)
        mobiHeader[4] = 1; mobiHeader[5] = 8;
        // encoding (MOBI+12, record0+0x1C): 65001 UTF-8
        mobiHeader[12] = 0; mobiHeader[13] = 0;
        mobiHeader[14] = (byte) (65001 >> 8); mobiHeader[15] = (byte) 65001;
        record0.write(mobiHeader);
        byte[] rec0 = record0.toByteArray();

        int headerSize = 78;
        int recordInfoSize = 16;
        int rec0Offset = headerSize + recordInfoSize;
        int rec1Offset = rec0Offset + rec0.length;

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] header = new byte[headerSize];
        byte[] name = "Test Book".getBytes(StandardCharsets.UTF_8);
        System.arraycopy(name, 0, header, 0, Math.min(name.length, 60));
        header[76] = 0; header[77] = 2; // record count
        out.write(header);
        writeInt(out, rec0Offset); out.write(new byte[4]);
        writeInt(out, rec1Offset); out.write(new byte[4]);
        out.write(rec0);
        out.write(textRecord);
        return out.toByteArray();
    }

    private static void writeInt(ByteArrayOutputStream out, int value) {
        out.write((value >> 24) & 0xFF);
        out.write((value >> 16) & 0xFF);
        out.write((value >> 8) & 0xFF);
        out.write(value & 0xFF);
    }
}

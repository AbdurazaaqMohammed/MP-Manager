package io.github.abdurazaaqmohammed.domain.reader.epub;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import io.github.abdu.domain.reader.epub.Fb2Document;

/** Mirrors the BAKE-SA TextBookEngine test cases 1-5 for Fb2Document (JVM-safe inputs). */
public class Fb2DocumentTest {

    @Test
    public void sanitizesEntitiesSinglePass() {
        String input = "\uFEFF<p>\u0007Tom & Jerry &amp; &laquo;Hi&raquo; &#8212; &#x2014; &#0; &#x0B; &unknown; &#; &#x;</p>";
        String out = Fb2Document.sanitizeFb2Xml(input);
        assertEquals("<p>Tom &amp; Jerry &amp; \u00ABHi\u00BB &#8212; &#x2014;   &amp;unknown; &amp;#; &amp;#x;</p>", out);
    }

    @Test
    public void decodesWindows1251Header() throws Exception {
        String xml = "<?xml version=\"1.0\" encoding=\"windows-1251\"?>"
                + "<FictionBook><description><title-info><book-title>Сказка «Огонь»</book-title></title-info></description>"
                + "<body><section><p>Привет мир.</p></section></body></FictionBook>";
        byte[] raw = xml.getBytes("windows-1251");
        String decoded = Fb2Document.decodeFb2Xml(raw);
        assertTrue(decoded.contains("Сказка «Огонь»"));
        assertTrue(decoded.contains("encoding=\"windows-1251\""));
    }

    @Test
    public void strictSectionsAndTitle() throws Exception {
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<FictionBook xmlns=\"http://www.gribuser.ru/xml/fictionbook/2.0\">"
                + "<description><title-info><book-title>Night Book</book-title></title-info></description>"
                + "<body>"
                + "<section><title>Morning</title><p>First light.</p></section>"
                + "<section><title>Evening</title><p>Late sun.</p><section><title>Nested</title><p>Deep.</p></section></section>"
                + "</body></FictionBook>";
        String[] parsed = Fb2Document.parseFb2(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        assertEquals("Night Book", parsed[0]);
        // Two chapter title/html pairs follow the title slot.
        assertEquals(5, parsed.length);
        assertEquals("Morning", parsed[1]);
        assertTrue(parsed[2].contains("First light."));
        assertEquals("Evening", parsed[3]);
        assertTrue(parsed[4].contains("Late sun"));
        assertTrue(parsed[4].contains("Deep"));
    }

    @Test
    public void malformedFallsBackLenient() throws Exception {
        String broken = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<FictionBook><description><title-info><book-title>Broken & Co</book-title></title-info></description>"
                + "<body><section><title>Part One</title><p>Readable line &#8212; <br>after &#x2014; unclosed tag.</section></body>"
                + "<binary id=\"cover.jpg\">BASE64COVERJUNK</binary>";
        String[] parsed = Fb2Document.parseFb2(new ByteArrayInputStream(broken.getBytes(StandardCharsets.UTF_8)));
        assertEquals("Broken & Co", parsed[0]);
        assertEquals(3, parsed.length);
        assertTrue(parsed[2].contains("Readable line — after — unclosed tag."));
        assertTrue(!parsed[2].contains("BASE64COVERJUNK"));
    }

    @Test
    public void extractsTitleAndAuthor() {
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<FictionBook><description><title-info>"
                + "<book-title>Meta Title</book-title>"
                + "<author><first-name>First</first-name><last-name>Last</last-name></author>"
                + "</title-info></description></FictionBook>";
        String[] meta = Fb2Document.extractFb2MetaLenient(Fb2Document.sanitizeFb2Xml(xml));
        assertEquals("Meta Title", meta[0]);
        assertEquals("First Last", meta[1]);

        String nicknameOnly = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<FictionBook><description><title-info>"
                + "<book-title>Nick Title</book-title>"
                + "<author><nickname>PenName</nickname></author>"
                + "</title-info></description></FictionBook>";
        String[] nick = Fb2Document.extractFb2MetaLenient(Fb2Document.sanitizeFb2Xml(nicknameOnly));
        assertEquals("Nick Title", nick[0]);
        assertEquals("PenName", nick[1]);

        assertArrayEquals(new String[]{"", ""}, Fb2Document.extractFb2MetaLenient(""));
    }
}

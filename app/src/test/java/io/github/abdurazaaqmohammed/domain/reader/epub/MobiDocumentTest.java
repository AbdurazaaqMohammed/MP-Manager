package io.github.abdurazaaqmohammed.domain.reader.epub;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Paths;
import io.github.abdu.domain.reader.epub.MobiDocument;

/**
 * Mirrors the BAKE-SA TextBookEngine test cases 9-13 for MobiDocument.
 * Feed logic mirrors parseMobi (TextBookEngine.java:1062-1156) record
 * plumbing with MobiDocument statics; the feature class stays untouched.
 */
public class MobiDocumentTest {

    private static final String HUFFMAN_FIXTURE_TEXT =
            "<html><body><h1>Huffman Chapter</h1>"
            + "<p>Hello huffman world, this text was packed with the Huff CDIC dictionary.</p>"
            + "<p>Second paragraph with closing tags and repeated words the the the.</p>"
            + "<p>Numbers 0123456789 and punctuation!</p></body></html>";

    /** Minimal MOBI header fields needed to feed MobiDocument from fixture bytes. */
    private static final class Header {
        byte[] data;
        int[] offsets;
        int rec0;
        String charsetName;
        int compression;
        int lastTextRecord;
        int trailers;
        boolean multibyte;
        long huffOffset;
        long huffNum;
    }

    private static Header header(byte[] data) {
        Header h = new Header();
        h.data = data;
        h.offsets = MobiDocument.offsetsOf(data);
        h.rec0 = MobiDocument.rec0Of(data);
        int recordCount = MobiDocument.u16(data, 76);
        h.compression = MobiDocument.u16(data, h.rec0);
        int encoding = (int) MobiDocument.u32(data, h.rec0 + 0x1C);
        h.charsetName = encoding == 65001 ? "UTF-8" : "windows-1252";
        int textRecords = MobiDocument.u16(data, h.rec0 + 8);
        h.lastTextRecord = textRecords > 0 ? Math.min(textRecords, recordCount - 1) : recordCount - 1;
        long headerLength = MobiDocument.u32(data, h.rec0 + 0x14);
        long versionGate = MobiDocument.u32(data, h.rec0 + 0x68);
        if (headerLength >= 0xE4 && versionGate >= 5 && h.rec0 + 0xF4 <= data.length) {
            int flags = MobiDocument.u16(data, h.rec0 + 0xF2);
            h.multibyte = (flags & 1) != 0;
            int f = flags;
            while (f > 1) {
                if ((f & 2) != 0) h.trailers++;
                f >>= 1;
            }
        }
        h.huffOffset = MobiDocument.u32(data, h.rec0 + 0x70);
        h.huffNum = MobiDocument.u32(data, h.rec0 + 0x74);
        return h;
    }

    private static byte[] resource(String name) throws Exception {
        try (java.io.InputStream in = MobiDocumentTest.class.getResourceAsStream(name)) {
            assertNotNull(name, in);
            return in.readAllBytes();
        }
    }

    @Test
    public void huffmanFixtureDecodes() throws Exception {
        byte[] data = resource("/huffman-sample.mobi");
        Header h = header(data);
        assertEquals(17480, h.compression);
        MobiDocument.HuffCdicReader reader = new MobiDocument.HuffCdicReader();
        reader.loadHuff(MobiDocument.recordBytes(data, h.offsets, (int) h.huffOffset));
        for (long i = 1; i < h.huffNum; i++) {
            long index = h.huffOffset + i;
            if (index >= h.offsets.length - 1) break;
            reader.loadCdic(MobiDocument.recordBytes(data, h.offsets, (int) index));
        }
        ByteArrayOutputStream text = new ByteArrayOutputStream();
        for (int record = 1; record <= h.lastTextRecord; record++) {
            byte[] chunk = MobiDocument.recordBytes(data, h.offsets, record);
            if (chunk == null) break;
            chunk = MobiDocument.trimTrailingDataEntries(chunk, h.trailers, h.multibyte);
            byte[] decoded = reader.unpack(chunk);
            text.write(decoded, 0, decoded.length);
        }
        assertEquals(HUFFMAN_FIXTURE_TEXT, new String(text.toByteArray(), h.charsetName));
    }

    @Test
    public void literalAndPairTokens() {
        byte[] input = new byte[]{'a', 'b', (byte) 0x80, 0x0B};
        byte[] out = MobiDocument.palmdocDecompress(input);
        assertEquals("abbbbbbb", new String(out, java.nio.charset.StandardCharsets.ISO_8859_1));
    }

    @Test
    public void flowsResolvedNoKindleRefs() throws Exception {
        for (String resource : new String[]{"/alice-kf8.azw3", "/alice-huff-kf8.azw3"}) {
            byte[] data = resource(resource);
            Header h = header(data);
            ByteArrayOutputStream text = new ByteArrayOutputStream();
            MobiDocument.HuffCdicReader huff = null;
            if (h.compression == 17480) {
                huff = new MobiDocument.HuffCdicReader();
                huff.loadHuff(MobiDocument.recordBytes(data, h.offsets, (int) h.huffOffset));
                for (long i = 1; i < h.huffNum; i++) {
                    long index = h.huffOffset + i;
                    if (index >= h.offsets.length - 1) break;
                    huff.loadCdic(MobiDocument.recordBytes(data, h.offsets, (int) index));
                }
            }
            for (int record = 1; record <= h.lastTextRecord; record++) {
                byte[] chunk = MobiDocument.recordBytes(data, h.offsets, record);
                if (chunk == null) break;
                chunk = MobiDocument.trimTrailingDataEntries(chunk, h.trailers, h.multibyte);
                byte[] decoded = h.compression == 2 ? MobiDocument.palmdocDecompress(chunk)
                        : huff.unpack(chunk);
                text.write(decoded, 0, decoded.length);
            }
            File sessionDir = Files.createTempDirectory("kf8-flow").toFile();
            byte[] recombined = new MobiDocument.Kf8Rewriter(data, h.offsets, h.rec0,
                    text.toByteArray(), h.charsetName).recombine(sessionDir);
            assertNotNull(resource + " recombined", recombined);
            String html = new String(recombined,
                    java.nio.charset.Charset.forName(h.charsetName));
            assertTrue(resource + " no unresolved flow refs", !html.contains("kindle:flow:"));
            assertTrue(resource + " no unresolved embed refs", !html.contains("kindle:embed:"));
            assertTrue(resource + " css inlined", html.contains("<style>"));
            assertTrue(resource + " story present", html.contains("Rabbit-Hole"));
            assertTrue(resource + " img extracted",
                    new File(sessionDir, "img-1.jpg").isFile());
            deleteTree(sessionDir);
        }
    }

    @Test
    public void positionalBase32() {
        assertEquals(42, MobiDocument.fromBase32("1A"));
        assertEquals(0, MobiDocument.fromBase32("0"));
        assertEquals(-1, MobiDocument.fromBase32("!"));
        assertEquals(-1, MobiDocument.fromBase32("VVVVVVVVV"));
        assertEquals(-1, MobiDocument.fromBase32(""));
        assertEquals(-1, MobiDocument.fromBase32(null));
    }

    @Test
    public void stripsTrailersAndMultibyte() throws Exception {
        // Synthetic: one varint trailer (0x80 resets, final 0x03 = 3 bytes)
        // then, with multibyte, a stay-count byte ('e' & 3) + 1 = 2 more.
        byte[] record = "abcdef\u0080\u0003".getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
        byte[] trailerOnly = MobiDocument.trimTrailingDataEntries(record, 1, false);
        assertEquals("abcde", new String(trailerOnly, java.nio.charset.StandardCharsets.ISO_8859_1));
        byte[] both = MobiDocument.trimTrailingDataEntries(record, 1, true);
        assertEquals("abc", new String(both, java.nio.charset.StandardCharsets.ISO_8859_1));
        // Real input: alice-kf8.azw3 text records with flags 0x3.
        byte[] data = resource("/alice-kf8.azw3");
        Header h = header(data);
        assertTrue(h.multibyte);
        assertEquals(1, h.trailers);
        byte[] chunk = MobiDocument.recordBytes(data, h.offsets, 1);
        // Mirror implementation order: trailers first, then the multibyte
        // stay-count read from the last byte of the trailer-trimmed array.
        byte[] intermediate = MobiDocument.trimTrailingDataEntries(chunk, h.trailers, false);
        int expected = intermediate.length - ((intermediate[intermediate.length - 1] & 3) + 1);
        byte[] trimmed = MobiDocument.trimTrailingDataEntries(chunk, h.trailers, h.multibyte);
        assertEquals(expected, trimmed.length);
        assertTrue(trimmed.length > 0);
        assertTrue(MobiDocument.palmdocDecompress(trimmed).length > 0);
    }

    private static void deleteTree(File dir) {
        File[] files = dir.listFiles();
        if (files != null) {
            for (File file : files) {
                if (file.isDirectory()) deleteTree(file);
                else file.delete();
            }
        }
        dir.delete();
    }
}

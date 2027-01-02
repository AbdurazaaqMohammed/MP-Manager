package io.github.abdurazaaqmohammed.util.misc;

import org.junit.Test;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.util.Arrays;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import io.github.abdu.util.misc.TextFileEncoding;

public class TextFileEncodingTest {
    private byte[] encode(TextFileEncoding encoding, String text) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        encoding.write(text, output);
        return output.toByteArray();
    }

    private String read(TextFileEncoding encoding, BufferedInputStream input) throws IOException {
        StringBuilder text = new StringBuilder();
        try (Reader reader = encoding.reader(input)) {
            char[] buffer = new char[101];
            int count;
            while ((count = reader.read(buffer)) != -1) text.append(buffer, 0, count);
        }
        return text.toString();
    }

    private void roundTrip(String charset, boolean bom, String text) throws Exception {
        TextFileEncoding original = new TextFileEncoding(charset, bom);
        byte[] bytes = encode(original, text);
        BufferedInputStream input = new BufferedInputStream(new ByteArrayInputStream(bytes));
        TextFileEncoding detected = TextFileEncoding.detect(input);
        assertEquals(original, detected);
        String decoded = read(detected, input);
        assertEquals(text, decoded);
        assertArrayEquals(bytes, encode(detected, decoded));
        String edit = decoded + "\r\nEdited 123";
        assertArrayEquals(encode(original, edit), encode(detected, edit));
    }

    @Test public void utf8PreservesBothBomPoliciesAndLineEndings() throws Exception {
        for (boolean bom : new boolean[]{false, true}) {
            roundTrip("UTF-8", bom, "Hello café — Привет 世界 😀\r\nsecond\rthird\n");
        }
    }

    @Test public void utf16PreservesEndianAndBomPolicies() throws Exception {
        for (String charset : new String[]{"UTF-16LE", "UTF-16BE"}) {
            for (boolean bom : new boolean[]{false, true}) {
                roundTrip(charset, bom, "Hello from this file\r\nSome text: Привет 世界 😀\n");
            }
        }
    }

    @Test public void utf32SignaturesAreNotMistakenForUtf16() throws Exception {
        for (String charset : new String[]{"UTF-32LE", "UTF-32BE"}) {
            roundTrip(charset, true, "Hello 世界 😀\r\n");
        }
    }

    @Test public void bomOnlyUnicodeFilesAndShortUtf16FilesRetainTheirFormat() throws Exception {
        for (String charset : new String[]{"UTF-16LE", "UTF-16BE", "UTF-32LE", "UTF-32BE"}) {
            roundTrip(charset, true, "");
        }
        roundTrip("UTF-16LE", false, "A");
        roundTrip("UTF-16BE", false, "A");
        roundTrip("UTF-32LE", false, "Hello plain text");
        roundTrip("UTF-32BE", false, "Hello plain text");
    }

    @Test public void detectsWindows1252AndRetainsExactBytes() throws Exception {
        roundTrip("windows-1252", false,
                "Résumé français: déjà vu, café, naïve, élève. “Hello” — £25 €30.\r\n");
    }

    @Test public void detectsWindows1251AndRetainsExactBytes() throws Exception {
        roundTrip("windows-1251", false,
                "Привет, мир! Это русский текст для проверки определения кодировки.\r\n"
                        + "Сохранение файла должно сохранять исходную кодировку без потери символов.\n");
    }

    @Test public void cyrillicNearTiePrefersWindowsWhileClearMacInputStaysMac() throws Exception {
        String text = "Привет, мир! Это русский текст для проверки определения кодировки.\r\nСохранение исходного текста.\n";
        roundTrip("windows-1251", false, text);
        roundTrip("x-MacCyrillic", false, text);
    }

    @Test public void asciiAndEmptyFilesDefaultToUtf8WithoutBom() throws Exception {
        roundTrip("UTF-8", false, "ASCII only\r\n");
        roundTrip("UTF-8", false, "");
        roundTrip("UTF-8", true, "");
    }

    @Test public void signaturesAreNotDuplicatedAndLiteralLeadingFeffSurvives() throws Exception {
        roundTrip("UTF-8", true, "\ufeffText");
        byte[] bytes = encode(new TextFileEncoding("UTF-16LE", true), "x");
        assertArrayEquals(new byte[]{(byte) 255, (byte) 254, 'x', 0}, bytes);
        assertEquals("UTF-16BE", new TextFileEncoding("UTF-16", true).charsetName());
    }

    @Test public void manualReloadAndConversionUseSelectedEncoding() throws Exception {
        byte[] original = "Привет, мир!".getBytes(Charset.forName("windows-1251"));
        TextFileEncoding selected = new TextFileEncoding("windows-1251", false);
        String text = read(selected, new BufferedInputStream(new ByteArrayInputStream(original)));
        assertEquals("Привет, мир!", text);
        assertArrayEquals(text.getBytes("UTF-8"), encode(TextFileEncoding.UTF8, text));
        for (boolean bom : new boolean[]{false, true}) {
            TextFileEncoding utf8 = new TextFileEncoding("UTF-8", bom);
            BufferedInputStream input = new BufferedInputStream(new ByteArrayInputStream(encode(utf8, text)));
            assertEquals(text, read(TextFileEncoding.UTF8, input));
        }
    }

    @Test public void strictEncodingRejectsUnrepresentableCharactersAndMalformedSurrogates() throws Exception {
        for (String text : new String[]{"😀", "Привет", "\ud800"}) {
            try {
                new TextFileEncoding("windows-1252", false).validate(text);
                fail("Must reject lossy save: " + text);
            } catch (CharacterCodingException expected) { }
        }
        try { TextFileEncoding.UTF8.validate("trailing\ud800"); fail(); }
        catch (CharacterCodingException expected) { }
    }

    @Test public void strictReaderRejectsWrongEncodingWithoutReplacementCharacters() throws Exception {
        try {
            read(TextFileEncoding.UTF8, new BufferedInputStream(new ByteArrayInputStream(new byte[]{(byte) 0xff})));
            fail();
        } catch (CharacterCodingException expected) { }
    }

    @Test public void multibyteCharacterAcrossSampleAndWriterBoundariesIsPreserved() throws Exception {
        char[] prefix = new char[65535];
        Arrays.fill(prefix, 'a');
        roundTrip("UTF-8", false, new String(prefix) + "😀é\r\n");
        Arrays.fill(prefix, 'z');
        roundTrip("UTF-8", true, new String(prefix) + "😀");
    }

    @Test public void sampleIsBoundedAndResetWorksWithSmallBufferAndShortReads() throws Exception {
        byte[] bytes = new byte[200000];
        Arrays.fill(bytes, (byte) 'x');
        final int[] readBytes = {0};
        ByteArrayInputStream raw = new ByteArrayInputStream(bytes) {
            @Override public synchronized int read(byte[] buffer, int offset, int length) {
                int count = super.read(buffer, offset, Math.min(length, 7));
                if (count > 0) readBytes[0] += count;
                return count;
            }
        };
        BufferedInputStream input = new BufferedInputStream(raw, 8);
        assertEquals(TextFileEncoding.UTF8, TextFileEncoding.detect(input));
        assertEquals(65536, readBytes[0]);
        assertEquals(200000, read(TextFileEncoding.UTF8, input).length());
    }

    @Test public void selectableEncodingsIncludeWindowsAndExplicitBomVariants() {
        assertTrue(TextFileEncoding.choices().contains(new TextFileEncoding("windows-1251", false)));
        assertTrue(TextFileEncoding.choices().contains(new TextFileEncoding("windows-1252", false)));
        assertTrue(TextFileEncoding.choices().contains(new TextFileEncoding("UTF-8", true)));
        assertTrue(TextFileEncoding.choices().contains(TextFileEncoding.UTF8));
    }

    @Test public void selectableEncodingsCoverBroadCharsetFamiliesWithoutDuplicates() {
        java.util.List<TextFileEncoding> choices = TextFileEncoding.choices();
        // Families beyond the original short list, where the host JVM/ICU
        // supports them (assertions are conditional like the code itself).
        for (String name : new String[]{"ISO-8859-15", "windows-1256", "windows-874",
                "KOI8-U", "GB2312", "Big5-HKSCS", "windows-949", "IBM850"}) {
            if (Charset.isSupported(name)) {
                assertTrue(name + " should be offered when supported",
                        choices.contains(new TextFileEncoding(name, false)));
            }
        }
        java.util.Set<String> noBomNames = new java.util.HashSet<>();
        for (TextFileEncoding choice : choices) {
            if (!choice.hasBom()) {
                assertTrue("duplicate charset row: " + choice.charsetName(),
                        noBomNames.add(choice.charsetName()));
            }
        }
        assertTrue("expected a broad list, got " + choices.size(), choices.size() >= 28);
    }

    @Test public void lenientReaderDecodesMalformedBytesPastSampleWhileStrictRejects() throws Exception {
        byte[] prefix = new byte[70000];
        Arrays.fill(prefix, (byte) 'a');
        prefix[prefix.length - 1] = (byte) 0xff;
        TextFileEncoding detected = TextFileEncoding.detect(
                new BufferedInputStream(new ByteArrayInputStream(prefix)));
        assertEquals(TextFileEncoding.UTF8, detected);

        try {
            read(detected, new BufferedInputStream(new ByteArrayInputStream(prefix)));
            fail("Strict reader must reject malformed bytes");
        } catch (CharacterCodingException expected) {
        }

        StringBuilder out = new StringBuilder();
        try (Reader r = detected.reader(
                new BufferedInputStream(new ByteArrayInputStream(prefix)), false)) {
            char[] buf = new char[4096];
            int n;
            while ((n = r.read(buf)) != -1) out.append(buf, 0, n);
        }
        assertTrue(out.toString().endsWith("\uFFFD"));
    }
}

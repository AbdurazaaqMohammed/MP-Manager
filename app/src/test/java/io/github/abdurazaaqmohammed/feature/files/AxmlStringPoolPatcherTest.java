package io.github.abdurazaaqmohammed.feature.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.github.abdu.domain.files.AxmlReplaceMode;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import io.github.abdu.feature.files.AxmlStringPoolPatcher;

/**
 * Byte-level checks for {@link AxmlStringPoolPatcher}. Builds minimal binary
 * XML documents so pool rebuilds, size fields and typed attribute patches can
 * be asserted without an Android device.
 */
public class AxmlStringPoolPatcherTest {

    @Test
    public void textReplaceRebuildsUtf8Pool() {
        byte[] doc = document(false, "hello", "android", "widget");
        assertEquals("hello", readPool(doc)[0]);
        AxmlStringPoolPatcher.Result result = AxmlStringPoolPatcher.replace(doc,
                AxmlReplaceMode.TEXT, "hello", "hi there", false, false);
        assertNotNull(result);
        assertEquals(1, result.replacements());
        assertTrue(result.changed());
        assertEquals(result.bytes().length, readInt(result.bytes(), 4));
        String[] strings = readPool(result.bytes());
        assertEquals("hi there", strings[0]);
        assertEquals("android", strings[1]);
        assertEquals("widget", strings[2]);
    }

    @Test
    public void wholeValueModeIgnoresPartialMatches() {
        byte[] doc = document(false, "hello", "android");
        assertEquals(0, AxmlStringPoolPatcher.replace(doc,
                AxmlReplaceMode.STRING, "ell", "x", false, false).replacements());
        assertEquals(1, AxmlStringPoolPatcher.replace(doc,
                AxmlReplaceMode.STRING, "hello", "x", false, false).replacements());
    }

    @Test
    public void utf16PoolIsPatchedInPlace() {
        byte[] doc = document(true, "alpha", "beta");
        AxmlStringPoolPatcher.Result result = AxmlStringPoolPatcher.replace(doc,
                AxmlReplaceMode.TEXT, "alpha", "omega", false, true);
        assertNotNull(result);
        assertEquals(1, result.replacements());
        String[] strings = readPool(result.bytes());
        assertEquals("omega", strings[0]);
        assertEquals("beta", strings[1]);
    }

    @Test
    public void colorTypedAttributeIsPatched() {
        byte[] doc = documentWithColorAttribute(0xFFFF0000);
        AxmlStringPoolPatcher.Result result = AxmlStringPoolPatcher.replace(doc,
                AxmlReplaceMode.COLOR, "#FF0000", "#00FF00", false, false);
        assertNotNull(result);
        assertEquals(1, result.replacements());
        int data = readInt(result.bytes(), result.bytes().length - 4);
        assertEquals(0xFF00FF00, data);
    }

    @Test
    public void realManifestIsPatched() throws Exception {
        java.io.File apk = new java.io.File("build/outputs/apk/full/debug/app-full-debug.apk");
        org.junit.Assume.assumeTrue(apk.exists());
        byte[] manifest;
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(apk)) {
            java.util.zip.ZipEntry entry = zip.getEntry("AndroidManifest.xml");
            try (java.io.InputStream in = zip.getInputStream(entry)) {
                manifest = in.readAllBytes();
            }
        }
        assertTrue(AxmlStringPoolPatcher.isBinary(manifest));
        AxmlStringPoolPatcher.Result result = AxmlStringPoolPatcher.replace(manifest,
                AxmlReplaceMode.TEXT, "mpmanager", "mpmanagerx", false, false);
        assertNotNull(result);
        assertTrue("expected replacements", result.replacements() > 0);
    }

    @Test
    public void plainTextIsRejected() {
        byte[] plain = "<xml>hello</xml>".getBytes(StandardCharsets.UTF_8);
        assertNull(AxmlStringPoolPatcher.replace(plain,
                AxmlReplaceMode.TEXT, "hello", "x", false, false));
    }

    @Test
    public void duplicateOffsetsShareOneEntryAndUntouchedBytesSurvive() {
        // Indices 0 and 1 point at the same inline "hello" entry.
        byte[] doc = documentWithDuplicateOffsets();

        // Untouched duplicates keep their exact inline bytes when another
        // entry forces a pool rebuild.
        AxmlStringPoolPatcher.Result untouched = AxmlStringPoolPatcher.replace(doc,
                AxmlReplaceMode.TEXT, "other", "changed!", false, true);
        assertNotNull(untouched);
        assertEquals(1, untouched.replacements());
        org.junit.Assert.assertArrayEquals(rawEntry(doc, 0), rawEntry(untouched.bytes(), 0));
        org.junit.Assert.assertArrayEquals(rawEntry(doc, 1), rawEntry(untouched.bytes(), 1));
        assertEquals(readInt(untouched.bytes(), 8 + 28), readInt(untouched.bytes(), 8 + 28 + 4));
        String[] kept = readPool(untouched.bytes());
        assertEquals("hello", kept[0]);
        assertEquals("hello", kept[1]);
        assertEquals("changed!", kept[2]);

        // A replaced duplicate applies to both indices (one shared entry).
        AxmlStringPoolPatcher.Result replaced = AxmlStringPoolPatcher.replace(doc,
                AxmlReplaceMode.TEXT, "hello", "bye", false, true);
        assertNotNull(replaced);
        assertEquals(1, replaced.replacements());
        String[] strings = readPool(replaced.bytes());
        assertEquals("bye", strings[0]);
        assertEquals("bye", strings[1]);
        assertEquals("other", strings[2]);
    }

    @Test
    public void utf16LongStringUsesTwoUnitLength() {
        String longText = repeat('x', 0x8000);
        byte[] doc = document(true, longText, "small");

        // Decoding the two-unit length keeps the untouched long entry intact.
        AxmlStringPoolPatcher.Result untouched = AxmlStringPoolPatcher.replace(doc,
                AxmlReplaceMode.TEXT, "small", "tiny!", false, true);
        assertNotNull(untouched);
        String[] kept = readPool(untouched.bytes());
        assertEquals(longText, kept[0]);
        assertEquals("tiny!", kept[1]);

        // Encoding a replacement at/above 0x8000 also uses two units.
        String longer = repeat('y', 0x8001);
        AxmlStringPoolPatcher.Result replaced = AxmlStringPoolPatcher.replace(doc,
                AxmlReplaceMode.STRING, longText, longer, false, true);
        assertNotNull(replaced);
        assertEquals(1, replaced.replacements());
        String[] strings = readPool(replaced.bytes());
        assertEquals(longer, strings[0]);
        assertEquals("small", strings[1]);
    }

    // ------------------------------------------------------------ fixtures

    private static byte[] document(boolean utf16, String... strings) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        byte[] pool = pool(utf16, strings);
        writeShort(body, 0x0003);
        writeShort(body, 8);
        writeInt(body, 8 + pool.length);
        body.write(pool, 0, pool.length);
        return body.toByteArray();
    }

    private static byte[] documentWithDuplicateOffsets() {
        // Inline entries are "hello" then "other"; the offset table is
        // [helloOffset, helloOffset, otherOffset] (3 strings, 2 entries).
        String[] inline = {"hello", "other"};
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        int[] inlineOffsets = new int[inline.length];
        for (int i = 0; i < inline.length; i++) {
            inlineOffsets[i] = data.size();
            byte[] bytes = inline[i].getBytes(StandardCharsets.UTF_8);
            writeLength(data, inline[i].length());
            writeLength(data, bytes.length);
            data.write(bytes, 0, bytes.length);
            data.write(0);
        }
        int[] offsets = {inlineOffsets[0], inlineOffsets[0], inlineOffsets[1]};
        int header = 28;
        int stringsStart = header + offsets.length * 4;
        int total = stringsStart + data.size();
        ByteArrayOutputStream pool = new ByteArrayOutputStream();
        writeShort(pool, 0x0001);
        writeShort(pool, header);
        writeInt(pool, total);
        writeInt(pool, offsets.length);
        writeInt(pool, 0);
        writeInt(pool, 0x100);
        writeInt(pool, stringsStart);
        writeInt(pool, 0);
        for (int offset : offsets) writeInt(pool, offset);
        byte[] payload = data.toByteArray();
        pool.write(payload, 0, payload.length);

        ByteArrayOutputStream body = new ByteArrayOutputStream();
        byte[] poolBytes = pool.toByteArray();
        writeShort(body, 0x0003);
        writeShort(body, 8);
        writeInt(body, 8 + poolBytes.length);
        body.write(poolBytes, 0, poolBytes.length);
        return body.toByteArray();
    }

    /** Raw inline bytes of pool index {@code index}, up to the next distinct offset. */
    private static byte[] rawEntry(byte[] doc, int index) {
        int pool = 8;
        int header = readShort(doc, pool + 2);
        int count = readInt(doc, pool + 8);
        int poolSize = readInt(doc, pool + 4);
        int stringsStart = readInt(doc, pool + 20);
        int offset = readInt(doc, pool + header + index * 4);
        int end = poolSize - stringsStart;
        for (int i = 0; i < count; i++) {
            int candidate = readInt(doc, pool + header + i * 4);
            if (candidate > offset && candidate < end) end = candidate;
        }
        byte[] out = new byte[end - offset];
        System.arraycopy(doc, pool + stringsStart + offset, out, 0, out.length);
        return out;
    }

    private static String repeat(char c, int count) {
        char[] chars = new char[count];
        java.util.Arrays.fill(chars, c);
        return new String(chars);
    }

    private static byte[] documentWithColorAttribute(int color) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        byte[] pool = pool(false, "color");
        int chunkSize = 16 + 20 + 20;
        writeShort(body, 0x0003);
        writeShort(body, 8);
        writeInt(body, 8 + pool.length + chunkSize);
        body.write(pool, 0, pool.length);

        writeShort(body, 0x0102);
        writeShort(body, 16);
        writeInt(body, chunkSize);
        writeInt(body, 0);
        writeInt(body, 0xffffffff);
        writeInt(body, 0xffffffff);
        writeInt(body, 0);
        writeShort(body, 20);
        writeShort(body, 20);
        writeShort(body, 1);
        writeShort(body, 0);
        writeShort(body, 0);
        writeShort(body, 0);
        writeInt(body, 0xffffffff);
        writeInt(body, 0);
        writeInt(body, 0xffffffff);
        writeShort(body, 8);
        body.write(0);
        body.write(0x1c);
        writeInt(body, color);
        return body.toByteArray();
    }

    private static byte[] pool(boolean utf16, String... strings) {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        int[] offsets = new int[strings.length];
        for (int i = 0; i < strings.length; i++) {
            offsets[i] = data.size();
            if (utf16) {
                byte[] bytes = strings[i].getBytes(StandardCharsets.UTF_16LE);
                writeLength16(data, strings[i].length());
                data.write(bytes, 0, bytes.length);
                writeShort(data, 0);
            } else {
                byte[] bytes = strings[i].getBytes(StandardCharsets.UTF_8);
                writeLength(data, strings[i].length());
                writeLength(data, bytes.length);
                data.write(bytes, 0, bytes.length);
                data.write(0);
            }
        }
        int header = 28;
        int stringsStart = header + strings.length * 4;
        int total = stringsStart + data.size();
        ByteArrayOutputStream pool = new ByteArrayOutputStream();
        writeShort(pool, 0x0001);
        writeShort(pool, header);
        writeInt(pool, total);
        writeInt(pool, strings.length);
        writeInt(pool, 0);
        writeInt(pool, utf16 ? 0 : 0x100);
        writeInt(pool, stringsStart);
        writeInt(pool, 0);
        for (int offset : offsets) writeInt(pool, offset);
        byte[] payload = data.toByteArray();
        pool.write(payload, 0, payload.length);
        return pool.toByteArray();
    }

    private static String[] readPool(byte[] doc) {
        int pool = 8;
        int header = readShort(doc, pool + 2);
        int count = readInt(doc, pool + 8);
        int flags = readInt(doc, pool + 16);
        int stringsStart = readInt(doc, pool + 20);
        boolean utf8 = (flags & 0x100) != 0;
        String[] out = new String[count];
        for (int i = 0; i < count; i++) {
            int at = pool + stringsStart + readInt(doc, pool + header + i * 4);
            if (utf8) {
                int pos = at;
                int len = doc[pos++] & 0xff;
                if ((len & 0x80) != 0) pos++;
                int byteLen = doc[pos++] & 0xff;
                if ((byteLen & 0x80) != 0) {
                    byteLen = ((byteLen & 0x7f) << 8) | (doc[pos] & 0xff);
                    pos++;
                }
                out[i] = new String(doc, pos, byteLen, StandardCharsets.UTF_8);
            } else {
                int first = readShort(doc, at);
                int len;
                int pos;
                if ((first & 0x8000) != 0) {
                    len = ((first & 0x7fff) << 16) | readShort(doc, at + 2);
                    pos = at + 4;
                } else {
                    len = first;
                    pos = at + 2;
                }
                out[i] = new String(doc, pos, len * 2, StandardCharsets.UTF_16LE);
            }
        }
        return out;
    }

    private static void writeShort(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >> 8) & 0xff);
    }

    private static void writeLength16(ByteArrayOutputStream out, int value) {
        if (value >= 0x8000) {
            writeShort(out, 0x8000 | (value >> 16));
        }
        writeShort(out, value & 0xffff);
    }

    private static void writeLength(ByteArrayOutputStream out, int value) {
        if (value < 0x80) {
            out.write(value);
        } else {
            out.write(0x80 | (value >> 8));
            out.write(value & 0xff);
        }
    }

    private static void writeInt(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >> 8) & 0xff);
        out.write((value >> 16) & 0xff);
        out.write((value >> 24) & 0xff);
    }

    private static int readShort(byte[] d, int off) {
        return (d[off] & 0xff) | (d[off + 1] & 0xff) << 8;
    }

    private static int readInt(byte[] d, int off) {
        return (d[off] & 0xff) | (d[off + 1] & 0xff) << 8
                | (d[off + 2] & 0xff) << 16 | (d[off + 3] & 0xff) << 24;
    }
}

package io.github.abdurazaaqmohammed.feature.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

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
                AxmlBulkReplaceEngine.Mode.TEXT, "hello", "hi there", false, false);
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
                AxmlBulkReplaceEngine.Mode.STRING, "ell", "x", false, false).replacements());
        assertEquals(1, AxmlStringPoolPatcher.replace(doc,
                AxmlBulkReplaceEngine.Mode.STRING, "hello", "x", false, false).replacements());
    }

    @Test
    public void utf16PoolIsPatchedInPlace() {
        byte[] doc = document(true, "alpha", "beta");
        AxmlStringPoolPatcher.Result result = AxmlStringPoolPatcher.replace(doc,
                AxmlBulkReplaceEngine.Mode.TEXT, "alpha", "omega", false, true);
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
                AxmlBulkReplaceEngine.Mode.COLOR, "#FF0000", "#00FF00", false, false);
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
                AxmlBulkReplaceEngine.Mode.TEXT, "mpmanager", "mpmanagerx", false, false);
        assertNotNull(result);
        assertTrue("expected replacements", result.replacements() > 0);
    }

    @Test
    public void plainTextIsRejected() {
        byte[] plain = "<xml>hello</xml>".getBytes(StandardCharsets.UTF_8);
        assertNull(AxmlStringPoolPatcher.replace(plain,
                AxmlBulkReplaceEngine.Mode.TEXT, "hello", "x", false, false));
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
                writeShort(data, strings[i].length());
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
                int len = readShort(doc, at);
                out[i] = new String(doc, at + 2, len * 2, StandardCharsets.UTF_16LE);
            }
        }
        return out;
    }

    private static void writeShort(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >> 8) & 0xff);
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

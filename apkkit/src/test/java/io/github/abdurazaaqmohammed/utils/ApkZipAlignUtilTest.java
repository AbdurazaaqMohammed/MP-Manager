package io.github.abdurazaaqmohammed.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Unit tests for ApkZipAlignUtil hardening against EOCD-like comment bytes,
 * prepended prefix offsets, and standard APK entry replacements (#71).
 */
public class ApkZipAlignUtilTest {

    private File writeSampleApk(File dir, String name, byte[] comment) throws IOException {
        File out = new File(dir, name);
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(out))) {
            if (comment != null) {
                zos.setComment(new String(comment, StandardCharsets.ISO_8859_1));
            }
            zos.putNextEntry(new ZipEntry("AndroidManifest.xml"));
            zos.write("manifest-old".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            zos.putNextEntry(new ZipEntry("resources.arsc"));
            zos.write("res-bytes".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        return out;
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) != -1) baos.write(buf, 0, n);
        return baos.toByteArray();
    }

    private static void deleteTree(File f) {
        if (f == null) return;
        File[] children = f.listFiles();
        if (children != null) for (File c : children) deleteTree(c);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    @Test
    public void rebuildsApkWhoseCommentContainsEocdSignatureBytes() throws Exception {
        File dir = Files.createTempDirectory("apkzipalign-comment").toFile();
        try {
            // Embedded 0x50,0x4B,0x05,0x06 inside archive comment used to fool naive backward scan
            byte[] trickyComment = new byte[]{
                    'a', 'b', 0x50, 0x4B, 0x05, 0x06, 0, 0, 0, 0,
                    1, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 99, 99
            };
            File input = writeSampleApk(dir, "tricky_comment.apk", trickyComment);
            File rebuilt = new File(dir, "tricky_rebuilt.apk");
            File replacement = new File(dir, "manifest.xml");
            try (FileOutputStream fos = new FileOutputStream(replacement)) {
                fos.write("manifest-new".getBytes(StandardCharsets.UTF_8));
            }

            ApkZipAlignUtil.rebuildApk(input, rebuilt,
                    Collections.singletonMap("AndroidManifest.xml", replacement),
                    null, null, null);
            assertNull(ApkZipAlignUtil.installIssue(rebuilt));
            try (ZipFile zf = new ZipFile(rebuilt);
                 InputStream is = zf.getInputStream(zf.getEntry("AndroidManifest.xml"))) {
                assertEquals("manifest-new", new String(readAll(is), StandardCharsets.UTF_8));
            }
        } finally {
            deleteTree(dir);
        }
    }

    @Test
    public void rebuildsApkWithPrependedPrefixShiftViaOffsetDelta() throws Exception {
        File dir = Files.createTempDirectory("apkzipalign-prefix").toFile();
        try {
            File base = writeSampleApk(dir, "base.apk", null);
            byte[] raw;
            try (FileInputStream in = new FileInputStream(base)) {
                raw = readAll(in);
            }
            File prefixed = new File(dir, "prefixed.apk");
            try (FileOutputStream fos = new FileOutputStream(prefixed)) {
                // Simulate 64 prepended stub bytes shifting actual offsets by +64 without updating CD
                fos.write(new byte[64]);
                fos.write(raw);
            }
            File rebuilt = new File(dir, "prefixed_rebuilt.apk");
            File replacement = new File(dir, "manifest2.xml");
            try (FileOutputStream fos = new FileOutputStream(replacement)) {
                fos.write("manifest-updated".getBytes(StandardCharsets.UTF_8));
            }

            ApkZipAlignUtil.rebuildApk(prefixed, rebuilt,
                    Collections.singletonMap("AndroidManifest.xml", replacement),
                    null, null, null);
            assertNull(ApkZipAlignUtil.installIssue(rebuilt));
            try (ZipFile zf = new ZipFile(rebuilt);
                 InputStream is = zf.getInputStream(zf.getEntry("AndroidManifest.xml"))) {
                assertEquals("manifest-updated", new String(readAll(is), StandardCharsets.UTF_8));
            }
        } finally {
            deleteTree(dir);
        }
    }
}

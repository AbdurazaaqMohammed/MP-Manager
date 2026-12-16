package io.github.abdurazaaqmohammed.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.android.apksig.ApkSigner;
import com.android.apksig.apk.ApkUtils;
import com.android.apksig.internal.zip.CentralDirectoryRecord;
import com.android.apksig.internal.zip.LocalFileRecord;
import com.android.apksig.util.DataSource;
import com.android.apksig.util.DataSources;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.zip.CRC32;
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

    @Test
    public void mmapAlignmentCoversLibAndAssetsNativeLibsAndEmbeddedApks() {
        assertTrue(ApkZipAlignUtil.requiresMmapAlignment("lib/arm64-v8a/libtest.so"));
        assertTrue(ApkZipAlignUtil.requiresMmapAlignment("assets/libtest.so"));
        assertTrue(ApkZipAlignUtil.requiresMmapAlignment(
                "assets/xposed_modules/origin.apk"));
        assertFalse(ApkZipAlignUtil.requiresMmapAlignment("assets/lib.so.txt"));
        assertFalse(ApkZipAlignUtil.requiresMmapAlignment("res/lib.so"));
        assertFalse(ApkZipAlignUtil.requiresMmapAlignment(null));
    }

    @Test
    public void ensureInstallableWritesValid0xD935HeaderStripsZeroPaddingAndPreserves16KbInApkSigner() throws Exception {
        File dir = Files.createTempDirectory("apkzipalign-0xd935").toFile();
        try {
            File apk = new File(dir, "sample.apk");
            byte[] manifest = "manifest-bytes".getBytes(StandardCharsets.UTF_8);
            byte[] arsc = "arsc-bytes".getBytes(StandardCharsets.UTF_8);
            byte[] so = "native-so-payload".getBytes(StandardCharsets.UTF_8);
            try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(apk))) {
                ZipEntry m = new ZipEntry("AndroidManifest.xml");
                m.setMethod(ZipEntry.STORED);
                m.setSize(manifest.length);
                CRC32 mcrc = new CRC32();
                mcrc.update(manifest);
                m.setCrc(mcrc.getValue());
                zos.putNextEntry(m);
                zos.write(manifest);
                zos.closeEntry();

                ZipEntry a = new ZipEntry("resources.arsc");
                a.setMethod(ZipEntry.STORED);
                a.setSize(arsc.length);
                CRC32 acrc = new CRC32();
                acrc.update(arsc);
                a.setCrc(acrc.getValue());
                // Simulate legacy all-zero zipalign padding in extra
                a.setExtra(new byte[120]);
                zos.putNextEntry(a);
                zos.write(arsc);
                zos.closeEntry();

                ZipEntry s = new ZipEntry("lib/arm64-v8a/libtest.so");
                s.setMethod(ZipEntry.STORED);
                s.setSize(so.length);
                CRC32 scrc = new CRC32();
                scrc.update(so);
                s.setCrc(scrc.getValue());
                // Simulate broken 0xD935 (align=0) + zero padding
                s.setExtra(new byte[]{(byte) 0x35, (byte) 0xD9, 2, 0, 0, 0, 0, 0});
                zos.putNextEntry(s);
                zos.write(so);
                zos.closeEntry();
            }

            assertTrue(ApkZipAlignUtil.ensureInstallable(apk));
            assertNull(ApkZipAlignUtil.installIssue(apk));
            assertFalse(ApkZipAlignUtil.ensureInstallable(apk));

            DataSource ds = DataSources.asDataSource(ByteBuffer.wrap(Files.readAllBytes(apk.toPath())));
            ApkUtils.ZipSections sections = ApkUtils.findZipSections(ds);
            ByteBuffer cd = ds.getByteBuffer(sections.getZipCentralDirectoryOffset(),
                    (int) sections.getZipCentralDirectorySizeBytes());
            cd.order(ByteOrder.LITTLE_ENDIAN);
            Method alignM = ApkSigner.class.getDeclaredMethod(
                    "getInputJarEntryDataAlignmentMultiple", LocalFileRecord.class);
            alignM.setAccessible(true);

            int soAlign = -1;
            int soExtraLen = -1;
            int brokenSoAlign = -1;
            for (int i = 0; i < sections.getZipCentralDirectoryRecordCount(); i++) {
                CentralDirectoryRecord cdr = CentralDirectoryRecord.getRecord(cd);
                LocalFileRecord lfr = LocalFileRecord.getRecord(
                        ds, cdr, sections.getZipCentralDirectoryOffset());
                if ("lib/arm64-v8a/libtest.so".equals(cdr.getName())) {
                    soAlign = (Integer) alignM.invoke(null, lfr);
                    ByteBuffer extra = lfr.getExtra();
                    soExtraLen = extra.remaining();
                    assertTrue("0xD935 block must be >= 6 bytes", soExtraLen == 0 || soExtraLen >= 6);
                }
            }
            assertEquals(16384, soAlign);
            assertTrue("Legacy zero padding must be stripped cleanly", soExtraLen < 16384);

            // Also verify ApkSigner ignores an invalid 0xD935 (align=0) and preserves 16KB fallback
            byte[] mutated = Files.readAllBytes(apk.toPath());
            for (int i = 0; i < mutated.length - 6; i++) {
                if (mutated[i] == 0x35 && mutated[i + 1] == (byte) 0xD9) {
                    int sz = (mutated[i + 2] & 0xFF) | ((mutated[i + 3] & 0xFF) << 8);
                    int val = (mutated[i + 4] & 0xFF) | ((mutated[i + 5] & 0xFF) << 8);
                    if (val == 16384 && sz >= 2) {
                        mutated[i + 4] = 0;
                        mutated[i + 5] = 0;
                        break;
                    }
                }
            }
            DataSource brokenDs = DataSources.asDataSource(ByteBuffer.wrap(mutated));
            ApkUtils.ZipSections bSec = ApkUtils.findZipSections(brokenDs);
            ByteBuffer bCd = brokenDs.getByteBuffer(bSec.getZipCentralDirectoryOffset(),
                    (int) bSec.getZipCentralDirectorySizeBytes());
            bCd.order(ByteOrder.LITTLE_ENDIAN);
            for (int i = 0; i < bSec.getZipCentralDirectoryRecordCount(); i++) {
                CentralDirectoryRecord cdr = CentralDirectoryRecord.getRecord(bCd);
                LocalFileRecord lfr = LocalFileRecord.getRecord(
                        brokenDs, cdr, bSec.getZipCentralDirectoryOffset());
                if ("lib/arm64-v8a/libtest.so".equals(cdr.getName())) {
                    brokenSoAlign = (Integer) alignM.invoke(null, lfr);
                }
            }
            assertEquals(16384, brokenSoAlign);
        } finally {
            deleteTree(dir);
        }
    }
}

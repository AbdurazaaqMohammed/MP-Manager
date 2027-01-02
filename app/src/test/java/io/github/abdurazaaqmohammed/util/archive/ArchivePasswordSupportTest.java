package io.github.abdurazaaqmohammed.util.archive;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.exception.ZipException;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.EncryptionMethod;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import io.github.abdu.util.archive.ArchiveBrowseUtil;
import io.github.abdu.util.archive.ArchiveUtil;

public class ArchivePasswordSupportTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void extractsAesAndStandardEncryptedZipEntriesWithPromptableErrors() throws Exception {
        extractEncryptedZipCheck(EncryptionMethod.AES);
        extractEncryptedZipCheck(EncryptionMethod.ZIP_STANDARD);
    }

    private void extractEncryptedZipCheck(EncryptionMethod method) throws Exception {
        byte[] secretBytes = ("Top secret content for " + method).getBytes(StandardCharsets.UTF_8);
        File zip = new File(folder.getRoot(), "encrypted_" + method.name() + ".zip");
        try (ZipFile zf = new ZipFile(zip)) {
            zf.setPassword("s3cr3t!".toCharArray());
            ZipParameters params = new ZipParameters();
            params.setEncryptFiles(true);
            params.setEncryptionMethod(method);
            params.setFileNameInZip("docs/note.txt");
            zf.addStream(new ByteArrayInputStream(secretBytes), params);
        }

        assertTrue(ArchiveUtil.needsPassword(zip));

        File outMissing = new File(folder.getRoot(), "missing_" + method.name() + ".txt");
        try {
            ArchiveBrowseUtil.extractEntry(zip, "docs/note.txt", outMissing, null);
            fail("Expected password error when password is null");
        } catch (IOException expected) {
            assertTrue("Expected password error, got: " + expected,
                    ArchiveUtil.isPasswordError(expected));
        }
        assertFalse(outMissing.exists());

        File outWrong = new File(folder.getRoot(), "wrong_" + method.name() + ".txt");
        try {
            ArchiveBrowseUtil.extractEntry(zip, "docs/note.txt", outWrong, "wrongpass".toCharArray());
            fail("Expected password error when password is wrong");
        } catch (IOException expected) {
            assertTrue("Expected password error, got: " + expected,
                    ArchiveUtil.isPasswordError(expected));
        }
        assertFalse(outWrong.exists());

        File outOk = new File(folder.getRoot(), "ok_" + method.name() + ".txt");
        ArchiveBrowseUtil.extractEntry(zip, "docs/note.txt", outOk, "s3cr3t!".toCharArray());
        assertTrue(outOk.isFile());
        assertArrayEquals(secretBytes, Files.readAllBytes(outOk.toPath()));
    }

    @Test
    public void sessionPasswordCacheRoundTripsAndBatchExtractsEntries() throws Exception {
        byte[] aBytes = "alpha-payload".getBytes(StandardCharsets.UTF_8);
        byte[] bBytes = "beta-payload".getBytes(StandardCharsets.UTF_8);
        File zip = new File(folder.getRoot(), "batch.zip");
        try (ZipFile zf = new ZipFile(zip)) {
            zf.setPassword("pass123".toCharArray());
            ZipParameters p1 = new ZipParameters();
            p1.setEncryptFiles(true);
            p1.setEncryptionMethod(EncryptionMethod.AES);
            p1.setFileNameInZip("dir/a.txt");
            zf.addStream(new ByteArrayInputStream(aBytes), p1);

            ZipParameters p2 = new ZipParameters();
            p2.setEncryptFiles(true);
            p2.setEncryptionMethod(EncryptionMethod.AES);
            p2.setFileNameInZip("dir/b.txt");
            zf.addStream(new ByteArrayInputStream(bBytes), p2);
        }

        ArchiveBrowseUtil.clearCachedPassword(zip);
        assertNull(ArchiveBrowseUtil.getCachedPassword(zip));

        ArchiveBrowseUtil.putCachedPassword(zip, "pass123".toCharArray());
        char[] cached = ArchiveBrowseUtil.getCachedPassword(zip);
        assertNotNull(cached);
        assertEquals("pass123", new String(cached));

        File outA = new File(folder.getRoot(), "out_a.txt");
        File outB = new File(folder.getRoot(), "out_b.txt");
        Map<String, File> targets = new LinkedHashMap<>();
        targets.put("dir/a.txt", outA);
        targets.put("dir/b.txt", outB);
        ArchiveBrowseUtil.extractEntries(zip, targets, ArchiveBrowseUtil.getCachedPassword(zip), null);
        assertArrayEquals(aBytes, Files.readAllBytes(outA.toPath()));
        assertArrayEquals(bBytes, Files.readAllBytes(outB.toPath()));

        ArchiveBrowseUtil.invalidateCache(zip);
        assertNull(ArchiveBrowseUtil.getCachedPassword(zip));
    }

    @Test
    public void isPasswordErrorDetectsMessagesAndCauses() {
        assertTrue(ArchiveUtil.isPasswordError(
                new ArchiveUtil.ArchivePasswordException(false, "Password required")));
        assertTrue(ArchiveUtil.isPasswordError(
                new ZipException("empty or null password provided for AES decryption")));
        assertTrue(ArchiveUtil.isPasswordError(
                new IOException("Failed to read RAR archive: test.rar",
                        new ArchiveUtil.ArchivePasswordException(true, "wrong password"))));
        assertTrue(ArchiveUtil.isPasswordError(
                new IOException("Cannot read encrypted content - please verify password")));
        assertFalse(ArchiveUtil.isPasswordError(new IOException("Disk full")));
    }
}

package io.github.abdurazaaqmohammed.feature.files;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Random;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import io.github.abdu.feature.files.FileEncryptionTool;

public class FileEncryptionToolTest {

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void encryptThenDecryptRestoresBytes() throws Exception {
        File source = temp.newFile("notes.txt");
        byte[] payload = new byte[150_000];
        new Random(6767).nextBytes(payload);
        try (FileOutputStream out = new FileOutputStream(source)) {
            out.write(payload);
        }
        File encrypted = FileEncryptionTool.defaultEncryptedFile(source);
        FileEncryptionTool.encrypt(source, encrypted, "correct horse".toCharArray());
        assertTrue(encrypted.isFile());
        assertTrue(encrypted.length() > payload.length);
        File decrypted = temp.newFile("restored.txt");
        FileEncryptionTool.decrypt(encrypted, decrypted, "correct horse".toCharArray());
        assertArrayEquals(payload, Files.readAllBytes(decrypted.toPath()));
    }

    @Test
    public void multiChunkRoundTripMatchesExactly() throws Exception {
        File source = temp.newFile("video.bin");
        byte[] payload = new byte[(1 << 20) * 2 + 37];
        new Random(41).nextBytes(payload);
        Files.write(source.toPath(), payload);
        File encrypted = FileEncryptionTool.defaultEncryptedFile(source);
        FileEncryptionTool.encrypt(source, encrypted, "long-file-pass".toCharArray());
        assertEquals(payload.length + 3 * 16 + 45, encrypted.length());
        File decrypted = temp.newFile("video-out.bin");
        FileEncryptionTool.decrypt(encrypted, decrypted, "long-file-pass".toCharArray());
        assertEquals(payload.length, decrypted.length());
        assertArrayEquals(payload, Files.readAllBytes(decrypted.toPath()));
    }

    @Test
    public void tamperedChunkIsRejected() throws Exception {
        File source = temp.newFile("payload.bin");
        byte[] payload = new byte[(1 << 20) + 500];
        new Random(6767).nextBytes(payload);
        Files.write(source.toPath(), payload);
        File encrypted = FileEncryptionTool.defaultEncryptedFile(source);
        FileEncryptionTool.encrypt(source, encrypted, "tamper-pass".toCharArray());
        byte[] container = Files.readAllBytes(encrypted.toPath());
        container[container.length - 8] ^= 0x5A;
        Files.write(encrypted.toPath(), container);
        File out = new File(temp.getRoot(), "tampered-out.bin");
        try {
            FileEncryptionTool.decrypt(encrypted, out, "tamper-pass".toCharArray());
            fail("A flipped ciphertext byte must fail authentication");
        } catch (IOException expected) {
            assertFalse(out.exists());
        }
    }

    @Test
    public void wrongPasswordFailsAndLeavesNoOutput() throws Exception {
        File source = temp.newFile("secret.bin");
        Files.write(source.toPath(), "classified".getBytes(StandardCharsets.UTF_8));
        File encrypted = FileEncryptionTool.defaultEncryptedFile(source);
        FileEncryptionTool.encrypt(source, encrypted, "right-pass".toCharArray());
        File out = new File(temp.getRoot(), "wrong.txt");
        try {
            FileEncryptionTool.decrypt(encrypted, out, "wrong-pass".toCharArray());
            fail("Decrypt with the wrong password must fail");
        } catch (IOException expected) {
            assertFalse(out.exists());
        }
    }

    @Test
    public void rejectsFilesWithoutTheMagicHeader() throws Exception {
        File fake = temp.newFile("fake.mpe");
        Files.write(fake.toPath(), "not encrypted at all".getBytes(StandardCharsets.UTF_8));
        try {
            FileEncryptionTool.decrypt(fake, temp.newFile("out.bin"), "password".toCharArray());
            fail("Plain data must not decrypt");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("Not an encrypted file"));
        }
    }

    @Test
    public void targetNamesRoundTrip() throws Exception {
        File source = temp.newFile("report.pdf");
        Files.write(source.toPath(), new byte[]{1, 2, 3});
        File encrypted = FileEncryptionTool.defaultEncryptedFile(source);
        assertEquals("report.pdf.mpe", encrypted.getName());
        assertEquals("report.pdf", FileEncryptionTool.defaultDecryptedFile(encrypted).getName());
        assertFalse(FileEncryptionTool.looksEncrypted(source));
        Files.write(encrypted.toPath(), new byte[]{4});
        assertTrue(FileEncryptionTool.looksEncrypted(encrypted));
    }
}

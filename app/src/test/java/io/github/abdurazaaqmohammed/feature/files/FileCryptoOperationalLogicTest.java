package io.github.abdurazaaqmohammed.feature.files;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import io.github.abdu.feature.files.FileEncryptionTool;

/**
 * Operational logic checks for file encryption: real files encrypted and decrypted with
 * passwords, format markers, round-trip integrity, and wrong-password cleanup behavior.
 */
public class FileCryptoOperationalLogicTest {

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    private static byte[] sampleBytes(int size) {
        byte[] data = new byte[size];
        for (int i = 0; i < size; i++) {
            data[i] = (byte) ((i * 31 + 7) & 0xff);
        }
        return data;
    }

    @Test
    public void encryptThenDecryptRestoresExactBytes() throws Exception {
        byte[] original = sampleBytes(1_200_000); // Crosses the 1 MiB chunk boundary.
        File source = temp.newFile("notes.dat");
        Files.write(source.toPath(), original);

        File encrypted = FileEncryptionTool.defaultEncryptedFile(source);
        FileEncryptionTool.encrypt(source, encrypted, "correct horse battery".toCharArray());

        assertTrue("Encrypted output must exist", encrypted.isFile());
        assertTrue(encrypted.getName().endsWith(FileEncryptionTool.EXTENSION));
        assertTrue("Encrypted header must be recognized by looksEncrypted", FileEncryptionTool.looksEncrypted(encrypted));
        assertFalse("Ciphertext must not contain plaintext header", Arrays.equals(original, Files.readAllBytes(encrypted.toPath())));

        File decrypted = temp.newFile("restored.dat");
        // defaultDecryptedFile may produce a different name; decrypt into explicit target file.
        decrypted.delete();
        FileEncryptionTool.decrypt(encrypted, decrypted, "correct horse battery".toCharArray());

        assertTrue(decrypted.isFile());
        assertArrayEquals(original, Files.readAllBytes(decrypted.toPath()));
    }

    @Test
    public void wrongPasswordFailsCleanlyWithoutLeavingPartialOutput() throws Exception {
        File source = temp.newFile("payload.bin");
        byte[] original = sampleBytes(4096);
        Files.write(source.toPath(), original);
        File encrypted = new File(temp.getRoot(), "payload.mpe");
        FileEncryptionTool.encrypt(source, encrypted, "right-password".toCharArray());

        File wrongOut = new File(temp.getRoot(), "wrong-out.bin");
        try {
            FileEncryptionTool.decrypt(encrypted, wrongOut, "wrong-password".toCharArray());
            fail("Decrypting with a wrong password must throw IOException");
        } catch (IOException expected) {
            assertNotNullMessage(expected);
        }
        assertFalse("Failed decrypt must not publish target plaintext", wrongOut.exists());
        File[] leftovers = temp.getRoot().listFiles((dir, name) -> name.contains("wrong-out.bin") && !name.equals("wrong-out.bin"));
        assertTrue("Failed decrypt must clean staged partial files", leftovers == null || leftovers.length == 0);
    }

    @Test
    public void emptyPasswordIsRejected() throws Exception {
        File source = temp.newFile("empty-pw.txt");
        Files.writeString(source.toPath(), "hello");
        File target = new File(temp.getRoot(), "out.mpe");
        try {
            FileEncryptionTool.encrypt(source, target, new char[0]);
            fail("Empty password must be rejected");
        } catch (IOException expected) {
            assertNotNullMessage(expected);
        }
    }

    @Test
    public void defaultNamesFollowExtensionConvention() throws Exception {
        File folder = temp.newFolder("names");
        File plain = new File(folder, "report.txt");
        assertEquals("report.txt.mpe", FileEncryptionTool.defaultEncryptedFile(plain).getName());
        File enc = new File(folder, "report.txt.mpe");
        assertEquals("report.txt", FileEncryptionTool.defaultDecryptedFile(enc).getName());
    }

    private static void assertNotNullMessage(Exception e) {
        assertTrue("Exception message expected", e.getMessage() != null && !e.getMessage().isEmpty());
    }
}

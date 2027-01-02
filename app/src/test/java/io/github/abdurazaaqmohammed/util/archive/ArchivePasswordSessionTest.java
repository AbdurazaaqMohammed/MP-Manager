package io.github.abdurazaaqmohammed.util.archive;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import io.github.abdu.util.archive.ArchivePasswordSession;

public class ArchivePasswordSessionTest {

    @Test
    public void passwordMessageDetectionCoversZip7zAndRarErrors() {
        assertTrue(ArchivePasswordSession.isKnownPasswordMessage(
                "empty or null password provided for AES decryption"));
        assertTrue(ArchivePasswordSession.isKnownPasswordMessage(
                "Cannot read encrypted content from file.7z - please verify password"));
        assertTrue(ArchivePasswordSession.isKnownPasswordMessage("Wrong password!"));
        assertTrue(ArchivePasswordSession.isKnownPasswordMessage("Encrypted entry requires password"));
        assertFalse(ArchivePasswordSession.isKnownPasswordMessage("No space left on device"));
        assertFalse(ArchivePasswordSession.isKnownPasswordMessage(null));
    }

    @Test
    public void sessionCacheStoresClonesInvalidatesOnFileChangeAndClears() throws Exception {
        File tmp = Files.createTempFile("mp_pw_session_", ".zip").toFile();
        try {
            try (FileOutputStream os = new FileOutputStream(tmp)) {
                os.write(new byte[]{1, 2, 3, 4});
            }
            ArchivePasswordSession.clear();
            assertNull(ArchivePasswordSession.get(tmp));

            char[] input = "secret!".toCharArray();
            ArchivePasswordSession.put(tmp, input);
            input[0] = 'X';

            char[] stored = ArchivePasswordSession.get(tmp);
            assertNotNull(stored);
            assertNotSame(input, stored);
            assertEquals("secret!", new String(stored));

            // Mutating length/timestamp invalidates the stale credential automatically.
            try (FileOutputStream os = new FileOutputStream(tmp, true)) {
                os.write(new byte[]{5, 6});
            }
            assertNull(ArchivePasswordSession.get(tmp));

            ArchivePasswordSession.put(tmp, "newpass".toCharArray());
            char[] refreshed = ArchivePasswordSession.get(tmp);
            assertNotNull(refreshed);
            assertEquals("newpass", new String(refreshed));
            ArchivePasswordSession.remove(tmp);
            assertNull(ArchivePasswordSession.get(tmp));
        } finally {
            ArchivePasswordSession.clear();
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
    }
}

package io.github.abdurazaaqmohammed.feature.system.linux;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Locks in the parts of the rootfs install that do not need a device: which archive an ABI
 * downloads, the digest it is pinned to, the progress arithmetic, and the SHA-256 helper the
 * download is verified with. The unpack itself runs in libcortex-pty.so and can only be covered
 * on a device.
 */
public final class CortexRootfsTest {

    @Test
    public void arm64DownloadsTheArm64BaseImage() {
        String archive = CortexRootfsManager.expectedArchive("arm64-v8a");
        assertNotNull(archive);
        assertTrue(archive.endsWith("-arm64.tar.gz"));
        assertTrue(archive.startsWith("ubuntu-base-24.04"));
    }

    @Test
    public void armhfDownloadsTheArmhfBaseImage() {
        String archive = CortexRootfsManager.expectedArchive("armeabi-v7a");
        assertNotNull(archive);
        assertTrue(archive.endsWith("-armhf.tar.gz"));
    }

    @Test
    public void otherAbisGetNothingSoTheInstallStopsEarly() {
        assertNull(CortexRootfsManager.expectedArchive("x86_64"));
        assertNull(CortexRootfsManager.expectedArchive("arm64"));
        assertNull(CortexRootfsManager.expectedSha256("x86_64"));
        assertNull(CortexRootfsManager.expectedArchive(null));
    }

    @Test
    public void everySupportedAbiPinsAFullSha256() {
        for (String abi : new String[]{"arm64-v8a", "armeabi-v7a"}) {
            String digest = CortexRootfsManager.expectedSha256(abi);
            assertNotNull(digest);
            assertEquals(64, digest.length());
            assertTrue(digest, digest.matches("[0-9a-f]{64}"));
        }
    }

    @Test
    public void sha256MatchesAKnownDigest() throws IOException {
        File file = File.createTempFile("cortex-sha", ".bin");
        try {
            byte[] content = "abc".getBytes(StandardCharsets.US_ASCII);
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(content);
            }
            assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                    CortexRootfsManager.sha256(file));
        } finally {
            assertTrue(file.delete() || !file.exists());
        }
    }

    @Test
    public void progressIsUnknownWithoutAContentLength() {
        CortexRootfsManager.Status unknown = new CortexRootfsManager.Status(
                CortexRootfsManager.Phase.DOWNLOADING, 10, 0, null);
        assertEquals(-1, unknown.percent());

        CortexRootfsManager.Status half = new CortexRootfsManager.Status(
                CortexRootfsManager.Phase.DOWNLOADING, 50, 100, null);
        assertEquals(50, half.percent());

        CortexRootfsManager.Status over = new CortexRootfsManager.Status(
                CortexRootfsManager.Phase.DOWNLOADING, 120, 100, null);
        assertEquals(100, over.percent());

        CortexRootfsManager.Status fresh = new CortexRootfsManager.Status(
                CortexRootfsManager.Phase.IDLE, 0, 100, null);
        assertEquals(0, fresh.percent());
        assertFalse(over.percent() > 100);
    }

    @Test
    public void newManagerIsNotRunning() {
        CortexRootfsManager manager = new CortexRootfsManager();
        assertFalse(manager.isRunning());
        manager.cancel();
        assertFalse(manager.isRunning());
    }
}

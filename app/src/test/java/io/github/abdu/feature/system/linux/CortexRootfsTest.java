package io.github.abdu.feature.system.linux;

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
import java.util.ArrayList;
import java.util.List;
import io.github.abdu.feature.system.linux.CortexRootfsManager;

/**
 * Locks in the parts of the rootfs install that do not need a device: which archive an ABI
 * downloads, the digest it is pinned to, the progress arithmetic, the SHA-256 helper the download
 * is verified with, and the rewrite that turns the base image's absolute symbolic links into
 * relative ones. The extractor itself runs in libcortex-pty.so and can only be covered on a device.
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
    public void absoluteLinkTargetsBecomeRelativeToTheirOwnDirectory() {
        // The exact shapes the Ubuntu base image uses; see the rewrite in CortexRootfsManager.
        assertEquals("../run", CortexRootfsManager.relativeLink("var/run", "/run"));
        assertEquals("../run/lock", CortexRootfsManager.relativeLink("var/lock", "/run/lock"));
        assertEquals("../usr/sbin/rmt", CortexRootfsManager.relativeLink("etc/rmt", "/usr/sbin/rmt"));
        assertEquals("../../usr/bin/mawk",
                CortexRootfsManager.relativeLink("etc/alternatives/awk", "/usr/bin/mawk"));
        assertEquals("../../etc/alternatives/awk",
                CortexRootfsManager.relativeLink("usr/bin/awk", "/etc/alternatives/awk"));
        assertEquals("../../../../lib/systemd/system/apt-daily.timer",
                CortexRootfsManager.relativeLink(
                        "etc/systemd/system/timers.target.wants/apt-daily.timer",
                        "/lib/systemd/system/apt-daily.timer"));
    }

    @Test
    public void linksThatAreAlreadyRelativeAreLeftAlone() {
        assertEquals("../bin/busybox",
                CortexRootfsManager.relativeLink("usr/bin/sh", "../bin/busybox"));
        assertEquals("lib/x.so", CortexRootfsManager.relativeLink("usr/lib/x.so", "lib/x.so"));
        assertNull(CortexRootfsManager.relativeLink("usr/bin/x", null));
        // A link in the root itself needs no "..": the target is already relative to it.
        assertEquals("run", CortexRootfsManager.relativeLink("run", "/run"));
    }

    @Test
    public void rewrittenLinksStillPointAtTheSamePlaceInsideTheRootfs() {
        String[] entries = {
                "var/run",
                "var/lock",
                "etc/rmt",
                "etc/alternatives/awk",
                "usr/bin/awk",
                "etc/systemd/system/timers.target.wants/apt-daily.timer",
                "etc/systemd/system/multi-user.target.wants/ssh.service",
        };
        String[] targets = {
                "/run",
                "/run/lock",
                "/usr/sbin/rmt",
                "/usr/bin/mawk",
                "/etc/alternatives/awk",
                "/lib/systemd/system/apt-daily.timer",
                "/lib/systemd/system/ssh.service",
        };
        for (int i = 0; i < entries.length; i++) {
            String rewritten = CortexRootfsManager.relativeLink(entries[i], targets[i]);
            assertFalse("still absolute: " + rewritten, rewritten.startsWith("/"));
            assertEquals(targets[i], resolve(entries[i], rewritten));
        }
    }

    /** Resolves a link the way the filesystem would, failing if it leaves the rootfs. */
    private static String resolve(String entryName, String linkName) {
        List<String> stack = new ArrayList<>();
        String[] parents = entryName.split("/");
        for (int i = 0; i < parents.length - 1; i++) {
            if (!parents[i].isEmpty()) {
                stack.add(parents[i]);
            }
        }
        for (String part : linkName.split("/")) {
            if (part.isEmpty() || ".".equals(part)) {
                continue;
            }
            if ("..".equals(part)) {
                assertFalse("link escapes the rootfs: " + linkName, stack.isEmpty());
                stack.remove(stack.size() - 1);
            } else {
                stack.add(part);
            }
        }
        StringBuilder path = new StringBuilder("/");
        for (int i = 0; i < stack.size(); i++) {
            if (i > 0) {
                path.append('/');
            }
            path.append(stack.get(i));
        }
        return path.toString();
    }

    @Test
    public void newManagerIsNotRunning() {
        CortexRootfsManager manager = new CortexRootfsManager();
        assertFalse(manager.isRunning());
        manager.cancel();
        assertFalse(manager.isRunning());
    }
}

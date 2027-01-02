package io.github.abdurazaaqmohammed.domain.system.linux;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.util.List;
import io.github.abdu.domain.system.linux.CortexRootfsPaths;

/** Pure JVM tests for {@link CortexRootfsPaths}. */
public final class CortexRootfsPathsTest {

    @Test
    public void normalizeRelativePathKeepsCleanPaths() {
        assertEquals("etc/os-release", CortexRootfsPaths.normalizeRelativePath("etc/os-release"));
        assertEquals("usr/lib", CortexRootfsPaths.normalizeRelativePath("./usr//./lib/"));
        assertEquals("usr/lib", CortexRootfsPaths.normalizeRelativePath("usr/bin/../lib"));
        assertEquals(".", CortexRootfsPaths.normalizeRelativePath("a/b/../.."));
        assertEquals(".", CortexRootfsPaths.normalizeRelativePath("."));
    }

    @Test
    public void normalizeRelativePathRejectsTraversalAboveRoot() {
        assertInvalidRelative(null);
        assertInvalidRelative("");
        assertInvalidRelative("/etc/passwd");
        assertInvalidRelative("..");
        assertInvalidRelative("../etc/passwd");
        assertInvalidRelative("a/../../etc/passwd");
        assertInvalidRelative("../../rootfs");
        assertInvalidRelative("etc\0/passwd");
    }

    @Test
    public void resolveInsideJoinsUnderRootOnly() {
        File root = new File("/data/data/app/files/rootfs");
        assertEquals(new File(root, "etc/os-release"),
                CortexRootfsPaths.resolveInside(root, "etc/os-release"));
        assertEquals(new File(root, "usr/lib"),
                CortexRootfsPaths.resolveInside(root, "./usr/bin/../lib"));
        try {
            CortexRootfsPaths.resolveInside(root, "../outside");
            fail("expected traversal rejection");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("rootfs"));
        }
        try {
            CortexRootfsPaths.resolveInside(null, "etc/os-release");
            fail("expected null root rejection");
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
    }

    @Test
    public void executablePathsMatchRootfsVerificationOrderAndAreImmutable() {
        List<String> paths = CortexRootfsPaths.executablePaths();
        assertEquals(5, paths.size());
        assertEquals("bin/dash", paths.get(0));
        assertEquals("usr/bin/dash", paths.get(1));
        assertEquals(CortexRootfsPaths.APT_PATH, paths.get(2));
        assertEquals("usr/bin/apt-get", paths.get(3));
        assertEquals("usr/bin/dpkg", paths.get(4));
        try {
            paths.add("tmp/evil");
            fail("expected unmodifiable list");
        } catch (UnsupportedOperationException expected) {
            // Expected.
        }
    }

    @Test
    public void relativeLinkRewritesAbsoluteTargetsIntoRootfs() {
        assertEquals("../run", CortexRootfsPaths.relativeLink("var/run", "/run"));
        assertEquals("../run/lock", CortexRootfsPaths.relativeLink("var/lock", "/run/lock"));
        assertEquals("../usr/sbin/rmt", CortexRootfsPaths.relativeLink("etc/rmt", "/usr/sbin/rmt"));
        assertEquals("../../usr/bin/mawk",
                CortexRootfsPaths.relativeLink("etc/alternatives/awk", "/usr/bin/mawk"));
        assertEquals("run", CortexRootfsPaths.relativeLink("run", "/run"));
        assertEquals("awk-target", CortexRootfsPaths.relativeLink("usr/bin/awk", "/usr/bin/awk-target"));
        assertEquals(".", CortexRootfsPaths.relativeLink("run", "/"));
    }

    @Test
    public void relativeLinkLeavesRelativeOrNullTargetsAlone() {
        assertEquals("../bin/busybox",
                CortexRootfsPaths.relativeLink("usr/bin/sh", "../bin/busybox"));
        assertEquals("lib/x.so", CortexRootfsPaths.relativeLink("usr/lib/x.so", "lib/x.so"));
        assertNull(CortexRootfsPaths.relativeLink("usr/bin/x", null));
    }

    @Test
    public void parseContentLengthHandlesValidMissingAndBrokenHeaders() {
        assertEquals(29936675L, CortexRootfsPaths.parseContentLength("29936675"));
        assertEquals(123L, CortexRootfsPaths.parseContentLength("  123  "));
        assertEquals(-1L, CortexRootfsPaths.parseContentLength(null));
        assertEquals(-1L, CortexRootfsPaths.parseContentLength(""));
        assertEquals(-1L, CortexRootfsPaths.parseContentLength("not-a-number"));
        assertEquals(-1L, CortexRootfsPaths.parseContentLength("999999999999999999999"));
    }

    @Test
    public void resolveRedirectResolvesAbsoluteAndRelativeLocations() throws IOException {
        String base = "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/file.tar.gz";
        assertEquals("https://mirror.example.org/pub/file.tar.gz",
                CortexRootfsPaths.resolveRedirect(base, "https://mirror.example.org/pub/file.tar.gz"));
        assertEquals("https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/other.tar.gz",
                CortexRootfsPaths.resolveRedirect(base, "other.tar.gz"));
        assertEquals("https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/file.tar.gz",
                CortexRootfsPaths.resolveRedirect(base, "../file.tar.gz"));
        try {
            CortexRootfsPaths.resolveRedirect(base, null);
            fail("expected missing Location failure");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains(base));
        }
        try {
            CortexRootfsPaths.resolveRedirect("not a url", "next");
            fail("expected malformed base URL failure");
        } catch (IOException expected) {
            // Expected: MalformedURLException is an IOException.
        }
    }

    @Test
    public void partFileNameUsesPartSuffix() {
        assertEquals("ubuntu-base.tar.gz.part",
                CortexRootfsPaths.partFileName("ubuntu-base.tar.gz"));
        assertFalse(CortexRootfsPaths.partFileName("a").equals("a"));
    }

    private static void assertInvalidRelative(String path) {
        try {
            CortexRootfsPaths.normalizeRelativePath(path);
            fail("expected IllegalArgumentException for " + path);
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage() != null);
        }
    }
}

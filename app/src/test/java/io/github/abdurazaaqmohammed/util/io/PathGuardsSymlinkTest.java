package io.github.abdurazaaqmohammed.util.io;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.util.io.PathGuards;

/**
 * Verifies where directory symlink creation should and should not be offered.
 */
public class PathGuardsSymlinkTest {

    @Test
    public void sharedExternalAndPseudoFilesystemsNeverAllowSymlinkCreation() {
        assertFalse(PathGuards.isPosixSymlinkFilesystemPath(null));
        assertFalse(PathGuards.isPosixSymlinkFilesystemPath(""));
        assertFalse(PathGuards.isPosixSymlinkFilesystemPath("relative/folder"));
        assertFalse(PathGuards.isPosixSymlinkFilesystemPath("/storage/emulated/0"));
        assertFalse(PathGuards.isPosixSymlinkFilesystemPath("/storage/emulated/0/Download/"));
        assertFalse(PathGuards.isPosixSymlinkFilesystemPath("/storage/emulated/0///"));
        assertFalse(PathGuards.isPosixSymlinkFilesystemPath("/storage/1234-5678/Movies"));
        assertFalse(PathGuards.isPosixSymlinkFilesystemPath("/sdcard/Download"));
        assertFalse(PathGuards.isPosixSymlinkFilesystemPath("/mnt/sdcard/Download"));
        assertFalse(PathGuards.isPosixSymlinkFilesystemPath("/mnt/media_rw/usb"));
        assertFalse(PathGuards.isPosixSymlinkFilesystemPath("/mnt/user/0/emulated/0"));
        assertFalse(PathGuards.isPosixSymlinkFilesystemPath("/proc/self"));
        assertFalse(PathGuards.isPosixSymlinkFilesystemPath("/sys/class"));
        assertFalse(PathGuards.isPosixSymlinkFilesystemPath("/apex/com.android.art"));

        assertFalse(PathGuards.canCreateSymlinkInPath("/storage/emulated/0/Download", true, true, true));
        assertFalse(PathGuards.canCreateSymlinkInPath("/sdcard", true, true, true));
    }

    @Test
    public void posixDirectoriesRespectAppRootAndShizukuWritePrivileges() {
        assertTrue(PathGuards.isPosixSymlinkFilesystemPath("/data/local/tmp"));
        assertTrue(PathGuards.isPosixSymlinkFilesystemPath("/data/user/0/io.github.abdurazaaqmohammed.MPManager/files"));
        assertTrue(PathGuards.isPosixSymlinkFilesystemPath("/data/adb/modules"));

        // App-private writable path allowed without Root or Shizuku
        assertTrue(PathGuards.canCreateSymlinkInPath(
                "/data/user/0/io.github.abdurazaaqmohammed.MPManager/files",
                true, false, false));

        // System/root paths blocked without Root even if Shizuku is granted
        assertFalse(PathGuards.canCreateSymlinkInPath("/data/adb/modules", false, false, false));
        assertFalse(PathGuards.canCreateSymlinkInPath("/data/adb/modules", false, false, true));
        assertFalse(PathGuards.canCreateSymlinkInPath("/system/bin", false, false, true));

        // Root unlocks POSIX paths outside pseudo/shared storage
        assertTrue(PathGuards.canCreateSymlinkInPath("/data/adb/modules", false, true, false));

        // Shizuku unlocks /data/local/tmp even when app UID cannot write directly
        assertTrue(PathGuards.canCreateSymlinkInPath("/data/local/tmp", false, false, true));
        assertTrue(PathGuards.canCreateSymlinkInPath("/data/local/tmp/work//", false, false, true));
    }
}

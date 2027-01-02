package io.github.abdurazaaqmohammed.util.io;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.util.io.PathGuards;

public class PathGuardsTest {

    @Test
    public void nonRootStopsAtEmulatedAndUnreadableParents() {
        // Normal user browsing inside user storage can step up to /storage/emulated/0.
        assertTrue(PathGuards.canStepUpTo(
                "/storage/emulated/0/Download", "/storage/emulated/0", false, true, false));
        // Once at /storage/emulated/0 or /storage/emulated, going up stops to trigger Back-to-exit.
        assertFalse(PathGuards.canStepUpTo(
                "/storage/emulated/0", "/storage/emulated", false, false, false));
        assertFalse(PathGuards.canStepUpTo(
                "/storage/emulated/0", "/storage/emulated", false, true, false));
        assertFalse(PathGuards.canStepUpTo(
                "/storage/emulated", "/storage", false, false, false));
        assertFalse(PathGuards.canStepUpTo(
                "/sdcard", "/", false, false, false));
        // External SD volume stops cleanly instead of trying to open unreadable /storage.
        assertFalse(PathGuards.canStepUpTo(
                "/storage/1234-5678", "/storage", false, false, false));
        // Shizuku user inside Android/data can step up to Android/data and then to /storage/emulated/0.
        assertTrue(PathGuards.canStepUpTo(
                "/storage/emulated/0/Android/data/com.pkg",
                "/storage/emulated/0/Android/data",
                false, false, true));
        assertTrue(PathGuards.canStepUpTo(
                "/storage/emulated/0/Android/data",
                "/storage/emulated/0/Android",
                false, true, false));
        // Android/data|obb|media are traverse-only for an app uid, so
        // File.canRead() reports false even though the folder loader lists
        // them (Shizuku/top-level path). The up-guard passes the loader's
        // eligibility as targetCanRead — regression guard for "Back out of
        // <pkg>/cache stopped working".
        assertTrue("Android/data must be steppable-into when the loader lists it "
                        + "(targetCanRead=true from isTopLevel), even though raw canRead() is false",
                PathGuards.canStepUpTo(
                        "/storage/emulated/0/Android/data/com.pkg/cache",
                        "/storage/emulated/0/Android/data/com.pkg",
                        false, true, false));
        assertTrue(PathGuards.canStepUpTo(
                "/storage/emulated/0/Android/data/com.pkg/cache",
                "/storage/emulated/0/Android/data/com.pkg",
                false, false, true));
        // Without any privilege and without loader eligibility the step is refused.
        assertFalse(PathGuards.canStepUpTo(
                "/storage/emulated/0/Android/data/com.pkg/cache",
                "/storage/emulated/0/Android/data/com.pkg",
                false, false, false));
        // Internal app-private directory steps up cleanly while parent is readable, then stops above app dir.
        assertTrue(PathGuards.canStepUpTo(
                "/data/user/0/pkg/files/nav/child",
                "/data/user/0/pkg/files/nav",
                false, true, false));
        assertFalse(PathGuards.canStepUpTo(
                "/data/user/0/pkg",
                "/data/user/0",
                false, false, false));
    }

    @Test
    public void rootClimbsToSlashAndStopsAtRootWithoutLooping() {
        assertTrue(PathGuards.canStepUpTo(
                "/storage/emulated/0", "/storage/emulated", true, true, false));
        assertTrue(PathGuards.canStepUpTo(
                "/storage/emulated", "/storage", true, true, false));
        assertTrue(PathGuards.canStepUpTo(
                "/storage", "/", true, true, false));
        // At "/", parent points to "/" (or null) — must stop so Back exits instead of looping to /storage.
        assertFalse(PathGuards.canStepUpTo("/", "/", true, true, false));
        assertFalse(PathGuards.canStepUpTo("/", null, true, true, false));
        assertFalse(PathGuards.canStepUpTo("/", "/storage", true, true, false));
    }

    @Test
    public void shizukuTraversesRestrictedDataParentsUpToRootWithoutBreakingEmulatedStop() {
        // Stepping up /data/local/tmp -> /data/local -> /data -> / works under Shizuku.
        assertTrue(PathGuards.isShizukuUpTarget("/data/local", false));
        assertTrue(PathGuards.canStepUpTo("/data/local/tmp", "/data/local",
                false, false, PathGuards.isShizukuUpTarget("/data/local", false)));

        assertTrue(PathGuards.isShizukuUpTarget("/data", false));
        assertTrue(PathGuards.canStepUpTo("/data/local", "/data",
                false, false, PathGuards.isShizukuUpTarget("/data", false)));

        assertTrue(PathGuards.isShizukuUpTarget("/", false));
        assertTrue(PathGuards.canStepUpTo("/data", "/",
                false, false, PathGuards.isShizukuUpTarget("/", false)));

        // Once at "/", Shizuku also stops so Back triggers exit.
        assertFalse(PathGuards.canStepUpTo("/", "/",
                false, false, PathGuards.isShizukuUpTarget("/", false)));

        // User storage top boundary still stops at /storage/emulated/0 even under Shizuku.
        assertFalse(PathGuards.isShizukuUpTarget("/storage/emulated", false));
        assertFalse(PathGuards.canStepUpTo("/storage/emulated/0", "/storage/emulated",
                false, false, PathGuards.isShizukuUpTarget("/storage/emulated", false)));
    }
}

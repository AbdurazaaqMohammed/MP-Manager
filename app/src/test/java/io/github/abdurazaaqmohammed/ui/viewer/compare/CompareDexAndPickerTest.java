package io.github.abdurazaaqmohammed.ui.viewer.compare;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import io.github.abdu.ui.editor.core.FilePickerSupport;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import io.github.abdu.ui.viewer.compare.CompareDexExportSupport;

public class CompareDexAndPickerTest {

    @Test
    public void resolveLastPathPreferenceKeyIsolatesCallers() {
        assertEquals("custom_picker_last_path", FilePickerSupport.resolveLastPathPreferenceKey(null));
        assertEquals("custom_picker_last_path", FilePickerSupport.resolveLastPathPreferenceKey(""));
        assertEquals("custom_picker_last_path_compare_dex_export",
                FilePickerSupport.resolveLastPathPreferenceKey("compare_dex_export"));
        assertNotEquals(
                FilePickerSupport.resolveLastPathPreferenceKey("arsc_import_zip"),
                FilePickerSupport.resolveLastPathPreferenceKey("arsc_export_strings"));
    }

    @Test
    public void normalizeSaveFileNameValidatesAndAppendsRequiredExtension() {
        assertEquals("diff_result.mtcr", FilePickerSupport.normalizeSaveFileName("  diff_result  ", ".mtcr"));
        assertEquals("diff_result.mtcr", FilePickerSupport.normalizeSaveFileName("diff_result.mtcr", ".mtcr"));
        assertEquals("diff_result.MTCR", FilePickerSupport.normalizeSaveFileName("diff_result.MTCR", ".mtcr"));
        assertNull(FilePickerSupport.normalizeSaveFileName("", ".mtcr"));
        assertNull(FilePickerSupport.normalizeSaveFileName("   ", ".mtcr"));
        assertNull(FilePickerSupport.normalizeSaveFileName(".", ".mtcr"));
        assertNull(FilePickerSupport.normalizeSaveFileName("..", ".mtcr"));
        assertNull(FilePickerSupport.normalizeSaveFileName("sub/file.mtcr", ".mtcr"));
        assertNull(FilePickerSupport.normalizeSaveFileName("sub\\file.mtcr", ".mtcr"));
    }

    @Test
    public void pendingSaveExportHandlesCacheFinishBeforeAndAfterUserPick() {
        File cache = new File("/tmp/pending.mtcr");
        File target = new File("/tmp/dest.mtcr");

        // Cache finishes while user is still browsing -> waits for target, then moves immediately.
        CompareDexExportSupport.PendingSaveExport cacheFirst =
                new CompareDexExportSupport.PendingSaveExport(cache);
        assertEquals(CompareDexExportSupport.PendingSaveExport.Action.NONE, cacheFirst.onCacheGenerated(null));
        assertEquals(CompareDexExportSupport.PendingSaveExport.Action.MOVE_TO_TARGET, cacheFirst.onTargetChosen(target));

        // User chooses target while cache is still generating -> waits for cache, then cache moves.
        CompareDexExportSupport.PendingSaveExport userFirst =
                new CompareDexExportSupport.PendingSaveExport(cache);
        assertEquals(CompareDexExportSupport.PendingSaveExport.Action.WAIT_FOR_CACHE, userFirst.onTargetChosen(target));
        final boolean[] dismissed = {false};
        assertTrue(userFirst.attachWaitingDismiss(() -> dismissed[0] = true));
        assertEquals(CompareDexExportSupport.PendingSaveExport.Action.MOVE_TO_TARGET, userFirst.onCacheGenerated(null));
        userFirst.dismissWaiting();
        assertTrue(dismissed[0]);

        // Error in cache when user picked early -> surfaces error.
        CompareDexExportSupport.PendingSaveExport errored =
                new CompareDexExportSupport.PendingSaveExport(cache);
        assertEquals(CompareDexExportSupport.PendingSaveExport.Action.WAIT_FOR_CACHE, errored.onTargetChosen(target));
        assertEquals(CompareDexExportSupport.PendingSaveExport.Action.SHOW_ERROR,
                errored.onCacheGenerated(new RuntimeException("boom")));

        // User cancels before cache finishes -> cache cleans itself on finish.
        CompareDexExportSupport.PendingSaveExport cancelledEarly =
                new CompareDexExportSupport.PendingSaveExport(cache);
        assertEquals(CompareDexExportSupport.PendingSaveExport.Action.NONE, cancelledEarly.onUserCancelled());
        assertEquals(CompareDexExportSupport.PendingSaveExport.Action.CLEANUP_CACHE,
                cancelledEarly.onCacheGenerated(null));

        // User cancels after cache finished -> caller cleans immediately.
        CompareDexExportSupport.PendingSaveExport cancelledLate =
                new CompareDexExportSupport.PendingSaveExport(cache);
        assertEquals(CompareDexExportSupport.PendingSaveExport.Action.NONE, cancelledLate.onCacheGenerated(null));
        assertEquals(CompareDexExportSupport.PendingSaveExport.Action.CLEANUP_CACHE, cancelledLate.onUserCancelled());
    }

    @Test
    public void moveExportFileRenamesAndReplacesDestinationCleanly() throws Exception {
        File dir = Files.createTempDirectory("mp_mtcr_move").toFile();
        try {
            File src = new File(dir, "cache.mtcr");
            File dst = new File(dir, "sub/final.mtcr");
            Files.write(src.toPath(), "mtcr-v1".getBytes(StandardCharsets.UTF_8));

            CompareDexExportSupport.moveExportFile(src, dst);
            assertFalse(src.exists());
            assertTrue(dst.isFile());
            assertEquals("mtcr-v1", Files.readString(dst.toPath(), StandardCharsets.UTF_8));

            // Replace existing target safely.
            Files.write(src.toPath(), "mtcr-v2".getBytes(StandardCharsets.UTF_8));
            CompareDexExportSupport.moveExportFile(src, dst);
            assertFalse(src.exists());
            assertEquals("mtcr-v2", Files.readString(dst.toPath(), StandardCharsets.UTF_8));
        } finally {
            deleteDir(dir);
        }
    }

    private static void deleteDir(File f) {
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteDir(k);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}

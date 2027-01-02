package io.github.abdurazaaqmohammed.domain.compare.dex;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import io.github.abdu.domain.compare.dex.DexExportFileOps;

public class DexExportFileOpsTest {

    @Test
    public void null_and_same_path_are_noops() throws IOException {
        assertThrows(IOException.class,
                () -> DexExportFileOps.moveExportFile(null, new File("x.bin")));
        File same = new File("/tmp/opencode/whatever.bin");
        DexExportFileOps.moveExportFile(same, new File(same.getAbsolutePath()));
        DexExportFileOps.deleteQuietly(null);
        DexExportFileOps.cleanupStaleExportCache(null);
        DexExportFileOps.cleanupStaleExportCache(new File("/tmp/opencode/no-such-dir"));
        assertTrue(true);
    }

    @Test
    public void move_renames_within_same_dir() throws IOException {
        File dir = Files.createTempDirectory("dexops").toFile();
        File cache = new File(dir, "cache.bin");
        File target = new File(dir, "out.bin");
        Files.write(cache.toPath(), "PAYLOAD".getBytes(StandardCharsets.UTF_8));
        DexExportFileOps.moveExportFile(cache, target);
        assertEquals("PAYLOAD",
                new String(Files.readAllBytes(target.toPath()), StandardCharsets.UTF_8));
        assertFalse(cache.exists());
        DexExportFileOps.cleanupStaleExportCache(dir);
        DexExportFileOps.deleteQuietly(target);
    }
}
package io.github.abdurazaaqmohammed.feature.rive;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import io.github.abdu.feature.rive.RiveThumbnailCache;

public class RiveThumbnailCacheTest {

    @Test
    public void keyIsStableForTheSameFileState() throws IOException {
        Path dir = Files.createTempDirectory("rive-thumb");
        File file = dir.resolve("owl.riv").toFile();
        Files.write(file.toPath(), new byte[]{'R', 'I', 'V', 'E'});
        String first = RiveThumbnailCache.cacheKey(file);
        String second = RiveThumbnailCache.cacheKey(file);
        assertEquals(first, second);
        assertEquals(40, first.length());
        assertTrue(first.matches("[0-9a-f]+"));
    }

    @Test
    public void keyChangesWhenContentChanges() throws IOException {
        Path dir = Files.createTempDirectory("rive-thumb");
        File file = dir.resolve("owl.riv").toFile();
        Files.write(file.toPath(), new byte[]{'R', 'I', 'V', 'E'});
        String first = RiveThumbnailCache.cacheKey(file);
        Files.write(file.toPath(), new byte[]{'R', 'I', 'V', 'E', 0, 1, 2});
        // Force a distinct modification time so the key derivation is exercised
        // even on file systems with a coarse timestamp granularity.
        file.setLastModified(System.currentTimeMillis() + 2000L);
        String second = RiveThumbnailCache.cacheKey(file);
        assertNotEquals(first, second);
    }

    @Test
    public void nullSourceHasEmptyKey() {
        assertEquals("", RiveThumbnailCache.cacheKey(null));
    }
}

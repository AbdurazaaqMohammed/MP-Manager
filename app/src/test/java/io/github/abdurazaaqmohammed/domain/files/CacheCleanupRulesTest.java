package io.github.abdurazaaqmohammed.domain.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import io.github.abdu.domain.files.CacheCleanupRules;

/**
 * Unit checks for {@link CacheCleanupRules}: protection list, cleanable size
 * computation, and deletion order on a real temp cache layout.
 */
public class CacheCleanupRulesTest {

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    private File write(String relativePath, String content) throws Exception {
        File file = new File(temp.getRoot(), relativePath);
        file.getParentFile().mkdirs();
        Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));
        return file;
    }

    // ---- isProtectedCacheItem ----

    @Test
    public void namedIconAndRuntimeDirectoriesAreProtected() {
        assertTrue(CacheCleanupRules.isProtectedCacheItem(new File("apk_icon_cache")));
        assertTrue(CacheCleanupRules.isProtectedCacheItem(new File("extractor_icons")));
        assertTrue(CacheCleanupRules.isProtectedCacheItem(new File("apk_icon_tmp")));
        assertTrue(CacheCleanupRules.isProtectedCacheItem(new File("oat_primary")));
        assertTrue(CacheCleanupRules.isProtectedCacheItem(new File("code_cache")));
    }

    @Test
    public void sessionDraftsAndKeystoresAreProtected() {
        assertTrue(CacheCleanupRules.isProtectedCacheItem(new File("text_editor_session_42.json")));
        // Suffix check is case-insensitive; prefix check is exact.
        assertTrue(CacheCleanupRules.isProtectedCacheItem(new File("text_editor_session_42.JSON")));
        assertTrue(CacheCleanupRules.isProtectedCacheItem(new File("xposed-user-key.jks")));
        assertTrue(CacheCleanupRules.isProtectedCacheItem(new File("keys.BKS")));
        assertTrue(CacheCleanupRules.isProtectedCacheItem(new File("signing.keystore")));
    }

    @Test
    public void ordinaryCacheNamesAreNotProtected() {
        assertFalse(CacheCleanupRules.isProtectedCacheItem(new File("glide_disk_cache")));
        assertFalse(CacheCleanupRules.isProtectedCacheItem(new File("text_editor_session_42.txt")));
        assertFalse(CacheCleanupRules.isProtectedCacheItem(new File("notes.json")));
        assertFalse(CacheCleanupRules.isProtectedCacheItem(null));
    }

    // ---- getCleanableDirectorySize ----

    @Test
    public void sizeCountsOnlyUnprotectedEntries() throws Exception {
        write("plain/a.bin", "12345");          // 5 bytes, cleanable
        write("plain/nested/b.bin", "678");      // 3 bytes, cleanable
        write("code_cache/jit.bin", "999999");   // protected, skipped
        write("apk_icon_cache/icon.png", "9999999"); // protected, skipped
        write("xposed-user-key.jks", "999999");  // protected file, skipped

        assertEquals(8L, CacheCleanupRules.getCleanableDirectorySize(temp.getRoot()));
    }

    @Test
    public void emptyAndMissingDirectoriesHaveZeroSize() throws Exception {
        File empty = temp.newFolder("empty");
        assertEquals(0L, CacheCleanupRules.getCleanableDirectorySize(empty));
        assertEquals(0L, CacheCleanupRules.getCleanableDirectorySize(new File(temp.getRoot(), "no-such-dir")));
        assertEquals(0L, CacheCleanupRules.getCleanableDirectorySize(null));
    }

    // ---- deleteCleanableDirContents ----

    @Test
    public void deleteRemovesCleanableEntriesAndKeepsProtectedOnes() throws Exception {
        File plainDir = write("plain/a.bin", "12345").getParentFile();
        write("plain/nested/b.bin", "678");
        File codeCache = write("code_cache/jit.bin", "999999").getParentFile();
        File iconCache = write("apk_icon_cache/icon.png", "9999999").getParentFile();
        File keystore = write("xposed-user-key.jks", "999999");

        CacheCleanupRules.deleteCleanableDirContents(temp.getRoot());

        assertFalse(plainDir.exists());
        assertFalse(new File(temp.getRoot(), "plain/nested").exists());
        assertTrue(codeCache.exists());
        assertTrue(new File(codeCache, "jit.bin").exists());
        assertTrue(iconCache.exists());
        assertTrue(new File(iconCache, "icon.png").exists());
        assertTrue(keystore.exists());
    }

    @Test
    public void deleteOnEmptyAndMissingDirectoriesIsNoOp() throws Exception {
        File empty = temp.newFolder("empty");
        CacheCleanupRules.deleteCleanableDirContents(empty);
        assertTrue(empty.exists());
        assertTrue(empty.listFiles().length == 0);

        // Must not throw.
        CacheCleanupRules.deleteCleanableDirContents(new File(temp.getRoot(), "no-such-dir"));
        CacheCleanupRules.deleteCleanableDirContents(null);
    }
}
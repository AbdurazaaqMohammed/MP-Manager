package io.github.abdu.util.misc;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import java.io.File;
import java.nio.file.Files;
import static org.junit.Assert.*;
import io.github.abdu.util.misc.AddonsDir;

public class AddonsDirTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private final byte[] sentinel = {0, 12, -1, 67};

    @Test public void movesExactBytesAndRepeatedCallsKeepTarget() throws Exception {
        File legacy = temp.newFolder("legacy");
        Files.write(new File(legacy, "sentinel").toPath(), sentinel);
        File target = new File(temp.getRoot(), "addons/tools");
        assertEquals(target, AddonsDir.migrate(legacy, target));
        assertFalse(legacy.exists());
        assertArrayEquals(sentinel, Files.readAllBytes(new File(target, "sentinel").toPath()));
        assertEquals(target, AddonsDir.migrate(legacy, target));
        assertArrayEquals(sentinel, Files.readAllBytes(new File(target, "sentinel").toPath()));
    }

    @Test public void existingTargetRetainsBothFiles() throws Exception {
        File legacy = temp.newFile("legacy");
        File target = temp.newFile("target");
        Files.write(legacy.toPath(), sentinel);
        byte[] current = {9, 8};
        Files.write(target.toPath(), current);
        assertEquals(target, AddonsDir.migrate(legacy, target));
        assertArrayEquals(sentinel, Files.readAllBytes(legacy.toPath()));
        assertArrayEquals(current, Files.readAllBytes(target.toPath()));
    }

    @Test public void renameFailureReturnsReadableLegacy() throws Exception {
        File legacy = temp.newFile("legacy");
        Files.write(legacy.toPath(), sentinel);
        File blocker = temp.newFile("blocker");
        File target = new File(blocker, "target");
        assertEquals(legacy, AddonsDir.migrate(legacy, target));
        assertArrayEquals(sentinel, Files.readAllBytes(legacy.toPath()));
        assertFalse(target.exists());
    }

    @Test public void migratesLegacyFilesCatalogBeforeRead() throws Exception {
        checkCatalogMigration(false);
    }

    @Test public void freshCatalogLocationSupportsFirstWrite() throws Exception {
        File files = temp.newFolder("files");
        File cache = temp.newFolder("cache");
        File target = new File(temp.getRoot(), "no_backup/addons/packs-catalog.json");
        File catalog = AddonsDir.migrateCatalog(files, cache, target);
        assertEquals(target, catalog);
        assertFalse(catalog.exists());
        try (java.io.FileWriter writer = new java.io.FileWriter(catalog)) {
            writer.write("fresh catalog");
        }
        assertEquals("fresh catalog", new String(Files.readAllBytes(catalog.toPath()),
                java.nio.charset.StandardCharsets.UTF_8));
    }

    @Test public void migratesLegacyCacheCatalogBeforeRead() throws Exception {
        checkCatalogMigration(true);
    }

    private void checkCatalogMigration(boolean fromCache) throws Exception {
        File files = temp.newFolder("files");
        File cache = temp.newFolder("cache");
        File legacy = new File(fromCache ? cache : files, "packs-catalog.json");
        Files.write(legacy.toPath(), sentinel);
        File target = new File(temp.getRoot(), "addons/packs-catalog.json");
        assertEquals(target, AddonsDir.migrateCatalog(files, cache, target));
        assertFalse(legacy.exists());
        assertArrayEquals(sentinel, Files.readAllBytes(target.toPath()));
        assertEquals(target, AddonsDir.migrateCatalog(files, cache, target));
    }
}

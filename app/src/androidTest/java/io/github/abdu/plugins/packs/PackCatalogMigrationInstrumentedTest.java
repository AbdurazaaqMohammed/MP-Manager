package io.github.abdu.plugins.packs;

import android.content.Context;
import android.content.ContextWrapper;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import io.github.abdu.util.misc.AddonsDir;
import static org.junit.Assert.*;
import io.github.abdu.plugins.packs.PackCatalog;

public class PackCatalogMigrationInstrumentedTest {
    @Test public void loadMigratesFilesCatalogBeforeStartupSweep() throws Exception {
        checkLoad(false);
    }

    @Test public void loadMigratesCacheCatalogBeforeStartupSweep() throws Exception {
        checkLoad(true);
    }

    private void checkLoad(boolean fromCache) throws Exception {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue("Requires isolated regression package", app.getPackageName().endsWith(".editorregression"));
        File root = new File(app.getNoBackupFilesDir(), "catalog-test-" + java.util.UUID.randomUUID());
        Context isolated = new ContextWrapper(app) {
            @Override public File getFilesDir() { return new File(root, "files"); }
            @Override public File getCacheDir() { return new File(root, "cache"); }
            @Override public File getNoBackupFilesDir() { return new File(root, "no_backup"); }
        };
        try {
            File folder = fromCache ? isolated.getCacheDir() : isolated.getFilesDir();
            assertTrue(folder.mkdirs());
            File legacy = new File(folder, "packs-catalog.json");
            String body = "{\"packs\":[{\"id\":\"migration-test\",\"entryClass\":\"test.Entry\",\"version\":1}]}";
            try (FileOutputStream output = new FileOutputStream(legacy)) {
                output.write(body.getBytes(StandardCharsets.UTF_8));
            }
            assertNotNull(PackCatalog.byId(PackCatalog.load(isolated), "migration-test"));
            assertFalse(legacy.exists());
            assertTrue(AddonsDir.catalogFile(isolated).isFile());
            assertNotNull(PackCatalog.byId(PackCatalog.load(isolated), "migration-test"));
        } finally {
            delete(root);
        }
    }

    private static void delete(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) delete(child);
        if (file.exists()) assertTrue(file.delete());
    }
}

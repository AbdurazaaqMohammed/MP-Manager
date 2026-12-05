package io.github.abdurazaaqmohammed.feature.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.value.Entry;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.file.Files;

import io.github.abdurazaaqmohammed.feature.apk.ArscData.ConfigOpResult;
import io.github.abdurazaaqmohammed.feature.apk.ArscData.ConfigOpStatus;

/** JVM integration tests for ARSC config copy, rename, and delete against real {@link TableBlock}. */
public class ArscConfigOperationsTest {

    private static ArscData buildSampleData() {
        TableBlock table = new TableBlock();
        PackageBlock pkg = table.newPackage(0x7F, "com.example.app");
        Entry appName = pkg.getOrCreate("", "string", "app_name");
        appName.setValueAsString("Demo");
        Entry appNameCa = pkg.getOrCreate("-ca", "string", "app_name");
        appNameCa.setValueAsString("Demo CA");
        ArscData data = new ArscData();
        data.table = table;
        return data;
    }

    @Test
    public void copyRenameAndDeleteConfigUpdateTableAndPersistCleanly() throws Exception {
        ArscData data = buildSampleData();
        TypeBlock ca = data.packageByName("com.example.app").getSpecTypePair("string").getTypeBlock("-ca");
        assertNotNull(ca);

        // Invalid & same-config checks
        assertEquals(ConfigOpStatus.INVALID_INPUT, data.copyTypeBlock(ca, "bad_qualifier!", false).status);
        assertEquals(ConfigOpStatus.SAME_CONFIG, data.copyTypeBlock(ca, "string-ca", false).status);

        // Copy to French
        ConfigOpResult copied = data.copyTypeBlock(ca, "string-fr", false);
        assertEquals(ConfigOpStatus.OK, copied.status);
        assertEquals("string-fr", copied.targetLabel);
        TypeBlock fr = data.packageByName("com.example.app").getSpecTypePair("string").getTypeBlock("-fr");
        assertNotNull(fr);
        assertEquals("Demo CA", fr.getEntry("app_name").getValueAsString());

        // Rename fr -> de
        ConfigOpResult renamed = data.renameTypeBlock(fr, "de", false);
        assertEquals(ConfigOpStatus.OK, renamed.status);
        assertEquals("string-de", renamed.targetLabel);
        assertNull(data.packageByName("com.example.app").getSpecTypePair("string").getTypeBlock("-fr"));
        TypeBlock de = data.packageByName("com.example.app").getSpecTypePair("string").getTypeBlock("-de");
        assertNotNull(de);
        assertEquals("Demo CA", de.getEntry("app_name").getValueAsString());

        // Collision check then delete ca cleanly (must vanish from configsOf)
        assertEquals(ConfigOpStatus.EXISTS, data.copyTypeBlock(ca, "string-de", false).status);
        ConfigOpResult deleted = data.removeTypeBlock(ca);
        assertEquals(ConfigOpStatus.OK, deleted.status);
        assertNull(data.packageByName("com.example.app").getSpecTypePair("string").getTypeBlock("-ca"));

        // Save -> reload round-trip
        File tmpDir = Files.createTempDirectory("arsc_cfg_test").toFile();
        File arscFile = new File(tmpDir, "resources.arsc");
        data.arscFile = arscFile;
        data.save();

        byte[] bytes = Files.readAllBytes(arscFile.toPath());
        TableBlock reloaded = TableBlock.load(new ByteArrayInputStream(bytes));
        ArscData reloadedData = new ArscData();
        reloadedData.table = reloaded;
        PackageBlock reloadedPkg = reloadedData.packageByName("com.example.app");
        assertNotNull(reloadedPkg);
        assertNull(reloadedPkg.getSpecTypePair("string").getTypeBlock("-ca"));
        assertTrue(reloadedPkg.getSpecTypePair("string").getTypeBlock("-de") != null);
    }
}

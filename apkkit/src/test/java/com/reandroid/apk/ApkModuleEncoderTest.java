package com.reandroid.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import com.reandroid.archive.ByteInputSource;
import com.reandroid.archive.ZipEntryMap;
import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.value.Entry;

import org.junit.Test;

import java.io.IOException;

public class ApkModuleEncoderTest {

    private static ApkModule moduleWithDrawable(String entryValue, String... archivePaths) {
        ApkModule module = new ApkModule("test", new ZipEntryMap());
        TableBlock table = TableBlock.createEmpty();
        module.setTableBlock(table);
        PackageBlock pkg = table.getOrCreatePackage(0x7f, "test.pkg");
        TypeBlock typeBlock = pkg.getOrCreateTypeBlock("", "drawable");
        Entry entry = typeBlock.getOrCreateEntry("icon");
        entry.setValueAsString(entryValue);
        for (String path : archivePaths) {
            module.getZipEntryMap().add(new ByteInputSource(new byte[]{1}, path));
        }
        return module;
    }

    @Test
    public void repairsReferenceToExistingFile() throws Exception {
        ApkModule module = moduleWithDrawable("res/drawable/old.xml",
                "res/drawable/icon.xml");

        int repaired = ApkModuleEncoder.repairResourceFileReferences(module, null);

        assertEquals(1, repaired);
        Entry entry = module.getTableBlock().getPackageBlockById(0x7f)
                .getEntries("drawable", "icon").next();
        assertEquals("res/drawable/icon.xml", entry.getResValue().getValueAsString());
    }

    @Test
    public void failsWhenReferencedFileCannotBeRecovered() {
        ApkModule module = moduleWithDrawable("res/drawable/old.xml",
                "res/drawable/other.xml");

        assertThrows(IOException.class,
                () -> ApkModuleEncoder.repairResourceFileReferences(module, null));
    }
}

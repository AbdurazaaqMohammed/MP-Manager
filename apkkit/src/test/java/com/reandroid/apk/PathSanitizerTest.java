package com.reandroid.apk;

import static org.junit.Assert.assertEquals;

import com.reandroid.archive.ByteInputSource;
import com.reandroid.archive.ZipEntryMap;
import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.value.Entry;

import org.junit.Test;

public class PathSanitizerTest {

    @Test
    public void renamedResourceFileKeepsTableEntryInSync() {
        ApkModule module = new ApkModule("test", new ZipEntryMap());
        TableBlock table = TableBlock.createEmpty();
        module.setTableBlock(table);
        PackageBlock pkg = table.getOrCreatePackage(0x7f, "test.pkg");
        TypeBlock typeBlock = pkg.getOrCreateTypeBlock("", "drawable");
        Entry entry = typeBlock.getOrCreateEntry("icon");
        entry.setValueAsString("res/drawable/K-.xml");

        ByteInputSource source = new ByteInputSource(new byte[]{1, 2, 3},
                "res/drawable/K-.xml");
        // An earlier stage (case-insensitive collision on the output filesystem)
        // already renamed the archive path.
        source.setAlias("res/drawable/alias_1");
        module.getZipEntryMap().add(source);

        PathSanitizer.create(module).sanitize();

        // The table must follow the rename, or the entry is orphaned and the
        // rebuilt APK references a file that does not exist.
        assertEquals(source.getAlias(), entry.getResValue().getValueAsString());
    }
}

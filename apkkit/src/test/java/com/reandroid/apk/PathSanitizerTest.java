package com.reandroid.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import com.reandroid.archive.ByteInputSource;
import com.reandroid.archive.ZipEntryMap;
import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.value.Entry;

import org.junit.Test;

public class PathSanitizerTest {

    private static Entry addDrawable(ApkModule module, ByteInputSource source, String entryValue) {
        TableBlock table = TableBlock.createEmpty();
        module.setTableBlock(table);
        PackageBlock pkg = table.getOrCreatePackage(0x7f, "test.pkg");
        TypeBlock typeBlock = pkg.getOrCreateTypeBlock("", "drawable");
        Entry entry = typeBlock.getOrCreateEntry("icon");
        entry.setValueAsString(entryValue);
        module.getZipEntryMap().add(source);
        return entry;
    }

    @Test
    public void pathRenamedByEarlierStageIsFollowed() {
        ApkModule module = new ApkModule("test", new ZipEntryMap());
        ByteInputSource source = new ByteInputSource(new byte[]{1, 2, 3}, "res/K-.xml");
        // An earlier stage (resources dir validation) renamed the archive path.
        source.setAlias("res/drawable-anydpi/K-.xml");
        Entry entry = addDrawable(module, source, "res/drawable-anydpi/K-.xml");

        PathSanitizer.create(module).sanitize();

        // "K-.xml" has two symbols in a row, so the sanitizer renames it.
        assertNotEquals("res/drawable-anydpi/K-.xml", source.getAlias());
        // The table must follow the rename, or the entry is orphaned and the
        // rebuilt APK references a file that does not exist.
        assertEquals(source.getAlias(), entry.getResValue().getValueAsString());
    }
}

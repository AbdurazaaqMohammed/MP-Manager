package io.github.abdurazaaqmohammed.feature.apk;

import com.reandroid.apk.ApkModule;
import com.reandroid.archive.ByteInputSource;
import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.model.ResourceEntry;
import com.reandroid.arsc.value.Entry;

import org.junit.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ResGuardObfuscatorTest {

    @Test
    public void obfuscatesAndReverseDeobfuscatesArscAndPaths() {
        assertEquals("a", ResGuardObfuscator.encodeShortName(0));
        assertEquals("z", ResGuardObfuscator.encodeShortName(25));
        assertEquals("aa", ResGuardObfuscator.encodeShortName(26));

        TableBlock table = new TableBlock();
        PackageBlock pkg = table.newPackage(0x7f, "com.demo.app");
        Entry e = pkg.getOrCreate("", "drawable", "ic_banner_hero");
        e.setValueAsString("res/drawable/ic_banner_hero.png");
        table.refresh();

        ApkModule module = new ApkModule();
        module.setTableBlock(table);
        module.getZipEntryMap().add(new ByteInputSource(
                "PNG".getBytes(StandardCharsets.UTF_8), "res/drawable/ic_banner_hero.png"));

        ResGuardObfuscator.Options opts = new ResGuardObfuscator.Options();
        opts.resRootPrefix = "r";
        opts.customEntryPrefix = "x_";
        ResGuardObfuscator.ObfuscationReport report = ResGuardObfuscator.obfuscate(module, opts);

        assertEquals(1, report.renamedEntries);
        assertEquals(1, report.renamedPaths);
        assertEquals("x_a", e.getResourceEntry().getName());
        assertEquals("r/a/x_a.png", e.getValueAsString());
        assertNull(module.getZipEntryMap().getInputSource("res/drawable/ic_banner_hero.png"));
        assertNotNull(module.getZipEntryMap().getInputSource("r/a/x_a.png"));

        int restored = ResGuardObfuscator.deobfuscate(module, report.mappingText);
        assertTrue(restored >= 1);
        ResourceEntry restoredEntry = e.getResourceEntry();
        assertEquals("ic_banner_hero", restoredEntry.getName());
        assertEquals("res/drawable/ic_banner_hero.png", e.getValueAsString());
        assertNotNull(module.getZipEntryMap().getInputSource("res/drawable/ic_banner_hero.png"));
    }
}

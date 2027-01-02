package io.github.abdurazaaqmohammed.data.apk.optimize;

import static org.junit.Assert.*;
import org.junit.Test;
import com.reandroid.apk.ApkModule;
import com.reandroid.archive.ByteInputSource;
import com.reandroid.archive.ZipEntryMap;
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock;
import io.github.abdurazaaqmohammed.domain.apk.optimize.MergeCompressionRules;
import java.io.ByteArrayInputStream;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipEntry;

public class MergeCompressionSupportTest {
    @Test public void writesOnlyEligibleEntriesCompressed() throws Exception { verify(false); }
    @Test public void keepsEmbeddedDexStored() throws Exception { verify(true); }

    private void verify(boolean embedded) throws Exception {
        ApkModule module = new ApkModule("test", new ZipEntryMap());
        AndroidManifestBlock manifest = new AndroidManifestBlock();
        manifest.setPackageName("test.merge");
        manifest.getOrCreateApplicationElement().getOrCreateAndroidAttribute("useEmbeddedDex", 0x0101059e)
                .setValueAsBoolean(embedded);
        module.setManifest(manifest);
        for (String name : new String[]{"classes.dex", "classes2.dex", "other.dex", "lib/x86/libtest.so", "assets/test.so"}) {
            ByteInputSource source = new ByteInputSource(new byte[8192], name);
            source.setUncompressed(true);
            module.getZipEntryMap().add(source);
            module.getUncompressedFiles().addPath(name);
        }
        module.getUncompressedFiles().addExtension("dex");
        module.getUncompressedFiles().addExtension("so");
        MergeCompressionRules.applyUltraMergeCompression(module, true, null);
        assertEquals(Boolean.TRUE, manifest.isExtractNativeLibs());
        module.refreshManifest();
        int count = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(module.writeApkBytes()))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                boolean compress = name.startsWith("lib/") || (!embedded && name.matches("classes[2-9]*\\.dex"));
                assertEquals(name, compress ? ZipEntry.DEFLATED : ZipEntry.STORED, entry.getMethod());
                count++;
            }
        }
        assertEquals(6, count);
    }
}

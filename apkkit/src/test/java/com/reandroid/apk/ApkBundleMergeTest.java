package com.reandroid.apk;

import com.reandroid.archive.ByteInputSource;
import com.reandroid.archive.ZipEntryMap;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock;
import com.reandroid.arsc.value.ValueType;
import org.junit.Test;

import java.io.IOException;
import java.util.zip.ZipEntry;

import static org.junit.Assert.*;

public class ApkBundleMergeTest {
    private static ApkModule module(String name, String split) {
        ApkModule module = new ApkModule(name, new ZipEntryMap());
        AndroidManifestBlock manifest = new AndroidManifestBlock();
        manifest.setPackageName("example.app");
        if (split != null) manifest.setSplit(split, true);
        module.setManifest(manifest);
        return module;
    }

    private static ApkBundle bundle(ApkModule... modules) {
        ApkBundle bundle = new ApkBundle();
        for (ApkModule module : modules) bundle.addModule(module);
        return bundle;
    }

    @Test public void launcherlessBaseAndEquivalentVersionEncodingsMerge() throws IOException {
        ApkModule base = module("main", null);
        ApkModule split = module("lang", "config.en");
        AndroidManifestBlock manifest = base.getAndroidManifest();
        manifest.setVersionCode(23);
        split.getAndroidManifest().getManifestElement()
                .getOrCreateAndroidAttribute("versionCode", AndroidManifestBlock.ID_versionCode)
                .setValueAsHex(23);
        split.getAndroidManifest().getManifestElement()
                .getOrCreateAndroidAttribute("versionCodeMajor", 0x01010576).setValueAsHex(0);
        try (ApkBundle bundle = bundle(split, base); ApkModule merged = bundle.mergeModules(false)) {
            assertSame(base, bundle.getBaseModule());
            assertSame(manifest, base.getAndroidManifest());
            assertNotSame(manifest, merged.getAndroidManifest());
            assertEquals("example.app", merged.getPackageName());
            assertEquals("config.en", split.getAndroidManifest().getSplit());
        }
    }

    @Test public void rejectsMissingOrDuplicateBaseAndDuplicateSplit() {
        ApkModule base = module("main", null);
        ApkModule split = module("lang", "config.en");
        assertThrows(IOException.class, () -> bundle(split).mergeModules(false));
        assertThrows(IOException.class, () -> bundle(base, module("second", null)).mergeModules(false));
        assertThrows(IOException.class, () -> bundle(base, split, module("copy", "config.en")).mergeModules(false));
        assertThrows(IOException.class, () -> bundle(new ApkModule()).mergeModules(false));
    }

    @Test public void mergedOutputDropsStaleSignaturesButKeepsOtherMetadata() throws IOException {
        ApkModule base = module("main", null);
        String[] signatures = {"META-INF/MANIFEST.MF", "META-INF/TEST.SF", "META-INF/TEST.RSA",
                "META-INF/TEST.DSA", "META-INF/test.ec", "stamp-cert-sha256"};
        for (String name : signatures) base.getZipEntryMap().add(new ByteInputSource(new byte[]{1}, name));
        base.getZipEntryMap().add(new ByteInputSource(new byte[]{2}, "META-INF/services/test"));
        base.setApkSignatureBlock(new com.reandroid.archive.block.ApkSignatureBlock());
        try (ApkBundle bundle = bundle(base, module("lang", "config.fr"));
             ApkModule merged = bundle.mergeModules(false)) {
            assertFalse(merged.hasSignatureBlock());
            assertTrue(base.hasSignatureBlock());
            for (String name : signatures) {
                assertTrue(base.containsFile(name));
                assertFalse(merged.containsFile(name));
            }
            assertTrue(merged.containsFile("META-INF/services/test"));
        }
    }

    @Test public void rejectsIncompatiblePackageAndBothVersionPartsWithoutTables() throws IOException {
        ApkModule base = module("main", null);
        AndroidManifestBlock manifest = base.getAndroidManifest();
        ApkModule split = module("lang", "config.en");
        AndroidManifestBlock other = split.getAndroidManifest();
        try (ApkBundle bundle = bundle(base, split)) {
            other.setPackageName("other.app");
            assertThrows(IOException.class, () -> bundle.mergeModules(false));
            other.setPackageName("example.app");
            other.setVersionCode(0);
            assertThrows(IOException.class, () -> bundle.mergeModules(false));
            manifest.setVersionCode(1);
            other.getManifestElement().searchAttributeByResourceId(AndroidManifestBlock.ID_versionCode)
                    .setValueAsHex(2);
            assertThrows(IOException.class, () -> bundle.mergeModules(false));
            other.setVersionCode(1);
            manifest.getManifestElement().getOrCreateAndroidAttribute("versionCodeMajor", 0x01010576)
                    .setTypeAndData(ValueType.DEC, 3);
            other.getManifestElement().getOrCreateAndroidAttribute("versionCodeMajor", 0x01010576)
                    .setValueAsHex(4);
            assertThrows(IOException.class, () -> bundle.mergeModules(false));
        }
    }

    private static ApkModule dexModule(boolean stored) {
        ZipEntryMap map = new ZipEntryMap();
        ByteInputSource dex = new ByteInputSource(new byte[]{1}, "classes.dex");
        dex.setUncompressed(stored);
        map.add(dex);
        return new ApkModule(map);
    }

    @Test public void renamedDexDoesNotChangeBaseOrSourceCompression() throws IOException {
        ApkModule result = dexModule(false);
        ApkModule split = dexModule(true);
        result.merge(split);
        result.merge(dexModule(false));
        result.updateUncompressedFiles();
        assertEquals(ZipEntry.DEFLATED, result.getInputSource("classes.dex").getMethod());
        assertEquals(ZipEntry.STORED, result.getInputSource("classes2.dex").getMethod());
        assertEquals(ZipEntry.DEFLATED, result.getInputSource("classes3.dex").getMethod());
        assertTrue(split.getUncompressedFiles().containsPath("classes.dex"));
        assertFalse(split.getUncompressedFiles().containsPath("classes2.dex"));
    }

    @Test public void tableStaysStoredAndNativeCompressionFollowsExplicitSetting() throws IOException {
        String path = "lib/arm64-v8a/libtest.so";
        ByteInputSource library = new ByteInputSource(new byte[]{1}, path);
        library.setUncompressed(true);
        ZipEntryMap map = new ZipEntryMap();
        map.add(library);
        ApkModule split = new ApkModule(map);
        ApkModule result = new ApkModule();
        result.merge(split);
        result.setTableBlock(TableBlock.createEmpty());
        result.getUncompressedFiles().removePath(TableBlock.FILE_NAME);
        result.setExtractNativeLibs(true);
        result.updateUncompressedFiles();
        assertTrue(result.getInputSource(TableBlock.FILE_NAME).isUncompressed());
        assertFalse(result.getInputSource(path).isUncompressed());
        assertTrue(split.getInputSource(path).isUncompressed());
        assertTrue(split.getUncompressedFiles().containsPath(path));
        result.setExtractNativeLibs(false);
        result.updateUncompressedFiles();
        assertTrue(result.getInputSource(path).isUncompressed());
    }

    @Test public void closesEveryOwnedModuleOnceAndPreservesFailures() throws IOException {
        ApkModule first = module("first", null);
        ApkModule second = module("second", "config.en");
        first.setCloseable(() -> { throw new IOException("first"); });
        second.setCloseable(() -> { throw new IOException("second"); });
        ApkBundle bundle = bundle(first, second);
        assertThrows(IllegalArgumentException.class, () -> bundle.addModule(module("first", null)));
        assertSame(first, bundle.getApkModule("first"));
        IOException failure = assertThrows(IOException.class, bundle::close);
        assertEquals(1, failure.getSuppressed().length);
        assertEquals(0, bundle.countModules());
        first.close();
        second.close();
    }
}

package io.github.abdu.feature.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.file.Files;
import io.github.abdu.feature.apk.Aapt2ResourceDecompiler;

public class Aapt2ResourceDecompilerTest {

    @Test
    public void binaryXmlEntriesAreDecodedNotCopied() {
        assertTrue(Aapt2ResourceDecompiler.isBinaryXmlEntry("AndroidManifest.xml"));
        assertTrue(Aapt2ResourceDecompiler.isBinaryXmlEntry("res/layout/main.xml"));
        assertTrue(Aapt2ResourceDecompiler.isBinaryXmlEntry("res/values/styles.xml"));
        assertFalse(Aapt2ResourceDecompiler.isBinaryXmlEntry("res/drawable/icon.png"));
        assertFalse(Aapt2ResourceDecompiler.isBinaryXmlEntry("resources.arsc"));
        assertFalse(Aapt2ResourceDecompiler.isBinaryXmlEntry("classes.dex"));
        assertFalse(Aapt2ResourceDecompiler.isBinaryXmlEntry("assets/config.xml"));
    }

    @Test
    public void copiedEntriesAreNonXmlResourcesAndArsc() {
        assertTrue(Aapt2ResourceDecompiler.isCopiedResourceEntry("res/drawable-hdpi/icon.png"));
        assertTrue(Aapt2ResourceDecompiler.isCopiedResourceEntry("resources.arsc"));
        assertFalse(Aapt2ResourceDecompiler.isCopiedResourceEntry("res/layout/main.xml"));
        assertFalse(Aapt2ResourceDecompiler.isCopiedResourceEntry("classes.dex"));
        assertFalse(Aapt2ResourceDecompiler.isCopiedResourceEntry("assets/data.bin"));
    }

    @Test
    public void outputDirAvoidsExistingNames() throws Exception {
        File dir = Files.createTempDirectory("aapt2res-test").toFile();
        try {
            File input = new File(dir, "sample.apk");
            assertEquals(new File(dir, "sample_aapt2res"), Aapt2ResourceDecompiler.unusedOutputDir(input));
            assertTrue(new File(dir, "sample_aapt2res").mkdirs());
            assertEquals(new File(dir, "sample_aapt2res_1"), Aapt2ResourceDecompiler.unusedOutputDir(input));
            assertTrue(new File(dir, "sample_aapt2res_1").mkdirs());
            assertEquals(new File(dir, "sample_aapt2res_2"), Aapt2ResourceDecompiler.unusedOutputDir(input));
        } finally {
            deleteTree(dir);
        }
    }

    private static void deleteTree(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        file.delete();
    }
}

package io.github.abdu.feature.hardening;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import io.github.abdu.feature.hardening.ApkHardener;

/**
 * Atomic-rebuild failure cleanup (§8.73/§8.98, host side): a failed rebuild
 * leaves neither a partial output nor temp leftovers. The binary AXML
 * round-trip runs on-device (the encoder needs a real Context).
 */
public class ApkHardenerAtomicRebuildTest {

    @Test
    public void failedRebuildLeavesNoPartialOutput() throws Exception {
        File dir = java.nio.file.Files.createTempDirectory("harden-atomic-").toFile();
        File output = new File(dir, "never-created.apk");
        File missingInput = new File(dir, "missing.apk");
        try {
            ApkHardener.rebuildAtomically(missingInput, output,
                    Collections.emptyMap(), Collections.emptySet());
            fail("expected rebuild failure");
        } catch (IOException expected) {
            // expected: input does not exist
        }
        assertFalse("No partial output at the advertised path", output.exists());
        String[] leftovers = dir.list((d, name) -> name.contains(".tmp-"));
        assertTrue("No temp leftovers: " + java.util.Arrays.toString(leftovers),
                leftovers == null || leftovers.length == 0);
        deleteRecursively(dir);
    }

    @Test
    public void metaInfSkipSelectsOnlySignatureEntries() {
        java.util.Set<String> names = new java.util.HashSet<>(java.util.List.of(
                "AndroidManifest.xml", "META-INF/MANIFEST.MF", "META-INF/CERT.SF",
                "classes.dex", "res/xHeYo"));
        names.add(null);
        java.util.Set<String> skip = ApkHardener.metaInfSkip(names);
        org.junit.Assert.assertEquals(2, skip.size());
        org.junit.Assert.assertTrue(skip.contains("META-INF/MANIFEST.MF"));
        org.junit.Assert.assertTrue(skip.contains("META-INF/CERT.SF"));
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) deleteRecursively(child);
            }
        }
        file.delete();
    }
}

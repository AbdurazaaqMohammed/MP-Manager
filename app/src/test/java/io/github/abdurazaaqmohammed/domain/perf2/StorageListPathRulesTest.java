package io.github.abdurazaaqmohammed.domain.perf2;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class StorageListPathRulesTest {

    private final StorageListPathRules rules = StorageListPathRules.defaultInstance;

    @Test
    public void isPackageRootDir_acceptsKnownPackageRoots() {
        assertTrue(rules.isPackageRootDir("/sdcard/Android/data"));
        assertTrue(rules.isPackageRootDir("/sdcard/Android/obb"));
        assertTrue(rules.isPackageRootDir("/storage/emulated/0/Android/data"));
        assertTrue(rules.isPackageRootDir("/storage/emulated/10/Android/obb"));
    }

    @Test
    public void isPackageRootDir_rejectsOtherPaths() {
        assertFalse(rules.isPackageRootDir(null));
        assertFalse(rules.isPackageRootDir("/sdcard/Android/data/"));
        assertFalse(rules.isPackageRootDir("/data/Android/data"));
        assertFalse(rules.isPackageRootDir("/storage/emulated/abc/Android/data"));
    }
}

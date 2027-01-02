package io.github.abdurazaaqmohammed.domain.files;

import org.junit.Assert;
import org.junit.Test;

import java.io.File;
import io.github.abdu.domain.files.InstallStagingRules;

public class InstallStagingRulesTest {

    private static File entry(String name) {
        return new File("/cache", name);
    }

    @Test
    public void recognizesShizukuStageDir() {
        Assert.assertTrue(InstallStagingRules.isShizukuStageDir(
                entry("shizuku_install_3f2a9c1b-1234-5678-abcd-001122334455")));
        Assert.assertFalse(InstallStagingRules.isShizukuStageDir(entry("cache")));
        Assert.assertFalse(InstallStagingRules.isShizukuStageDir(null));
    }

    @Test
    public void staleDependsOnAge() throws Exception {
        File dir = java.nio.file.Files.createTempDirectory("shizuku_install_abc").toFile();
        try {
            long now = System.currentTimeMillis();
            Assert.assertTrue(dir.setLastModified(now - 60L * 60L * 1000L - 1L));
            Assert.assertTrue(InstallStagingRules.isStaleShizukuStageDir(
                    dir, now, 60L * 60L * 1000L));
            Assert.assertTrue(dir.setLastModified(now));
            Assert.assertFalse(InstallStagingRules.isStaleShizukuStageDir(
                    dir, now, 60L * 60L * 1000L));
        } finally {
            //noinspection ResultOfMethodCallIgnored
            dir.delete();
        }
    }

    @Test
    public void recognizesShizukuTmpApkNames() {
        Assert.assertTrue(InstallStagingRules.isInstallTmpApkName(
                "_mp3f2a9c1b12345678abcd001122334455_0.apk"));
        Assert.assertFalse(InstallStagingRules.isInstallTmpApkName(
                "_mp3f2a9c1b12345678abcd001122334455X_0.apk"));
    }

    @Test
    public void recognizesRootTmpApkNames() {
        Assert.assertTrue(InstallStagingRules.isInstallTmpApkName("_mp12345_0.apk"));
        Assert.assertTrue(InstallStagingRules.isInstallTmpApkName("_mp99999_3.apk"));
    }

    @Test
    public void recognizesLegacyTmpApkNames() {
        Assert.assertTrue(InstallStagingRules.isInstallTmpApkName("_install.apk"));
        Assert.assertTrue(InstallStagingRules.isInstallTmpApkName("_split_0.apk"));
        Assert.assertTrue(InstallStagingRules.isInstallTmpApkName("_split_12.apk"));
    }

    @Test
    public void rejectsForeignTmpNames() {
        Assert.assertFalse(InstallStagingRules.isInstallTmpApkName(null));
        Assert.assertFalse(InstallStagingRules.isInstallTmpApkName(""));
        Assert.assertFalse(InstallStagingRules.isInstallTmpApkName("someapp.apk"));
        Assert.assertFalse(InstallStagingRules.isInstallTmpApkName("tmp_mp3_1.apk"));
        Assert.assertFalse(InstallStagingRules.isInstallTmpApkName("_install_backup.apk"));
        Assert.assertFalse(InstallStagingRules.isInstallTmpApkName("_split_readme.txt"));
        Assert.assertFalse(InstallStagingRules.isInstallTmpApkName("_mpshort.apk"));
    }
}

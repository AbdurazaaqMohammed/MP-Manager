package mt.modder.hub.apkCloner.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.reandroid.apk.ApkModule;
import com.reandroid.apk.framework.InternalFrameworks;
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;

public class ApkClonerTest {

    @Rule
    public final TemporaryFolder tempFolder = new TemporaryFolder();

    private String previousResourceDirectory;

    @Before
    public void capturePreviousFrameworkDirectory() {
        previousResourceDirectory = InternalFrameworks.getAndroidResourceDirectoryOverride();
    }

    @After
    public void restoreDefaultFrameworkDirectory() {
        InternalFrameworks.setAndroidResourceDirectory(previousResourceDirectory);
    }

    @Test
    public void clonesApkWithoutDownloadedFramework() throws Exception {
        File emptyFrameworksDir = tempFolder.newFolder("missing_frameworks");
        InternalFrameworks.setAndroidResourceDirectory(emptyFrameworksDir.getAbsolutePath());

        File srcApk = new File(tempFolder.getRoot(), "input.apk");
        try (ApkModule src = new ApkModule()) {
            src.setLoadDefaultFramework(false);
            AndroidManifestBlock manifest = new AndroidManifestBlock();
            manifest.setPackageName("com.example.original");
            manifest.setCompileSdkVersion(36);
            manifest.setPlatformBuildVersionCode(36);
            src.setManifest(manifest);
            src.writeApk(srcApk);
        }

        ApkCloner cloner = new ApkCloner(null, new ApkCloner.ApkClonerCallBack() {
            @Override public void onMessage(String message) {}
            @Override public void onProgress(int progress, int total) {}
        });
        cloner.setPath(srcApk.getAbsolutePath(), "com.example.original", "com.example.origina2");
        cloner.processApk();

        File cloned = new File(cloner.getOutApk());
        assertTrue(cloned.isFile());
        try (ApkModule out = ApkModule.loadApkFile(cloned)) {
            out.setLoadDefaultFramework(false);
            assertEquals("com.example.origina2", out.getAndroidManifest().getPackageName());
        }
    }
}

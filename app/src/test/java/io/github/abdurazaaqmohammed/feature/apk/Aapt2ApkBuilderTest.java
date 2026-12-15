package io.github.abdurazaaqmohammed.feature.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.regex.Pattern;

public class Aapt2ApkBuilderTest {

    @Test
    public void parsesSdkVersionsFromTextManifest() throws Exception {
        File manifest = Files.createTempFile("AndroidManifest", ".xml").toFile();
        try {
            Files.write(manifest.toPath(), (
                    "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                    + "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" package=\"com.example\">\n"
                    + "    <uses-sdk android:minSdkVersion=\"24\" android:targetSdkVersion=\"34\"/>\n"
                    + "</manifest>\n").getBytes(StandardCharsets.UTF_8));
            assertEquals(Integer.valueOf(24),
                    Aapt2ApkBuilder.parseSdkVersion(manifest, Pattern.compile("android:minSdkVersion\\s*=\\s*\"(\\d+)\"")));
            assertEquals(Integer.valueOf(34),
                    Aapt2ApkBuilder.parseSdkVersion(manifest, Pattern.compile("android:targetSdkVersion\\s*=\\s*\"(\\d+)\"")));
        } finally {
            manifest.delete();
        }
    }

    @Test
    public void missingManifestParsesToNull() {
        assertNull(Aapt2ApkBuilder.parseSdkVersion(new File("/nonexistent/AndroidManifest.xml"),
                Pattern.compile("android:minSdkVersion\\s*=\\s*\"(\\d+)\"")));
    }

    @Test
    public void frameworkApiParsing() {
        assertEquals(Integer.valueOf(34), Aapt2ApkBuilder.parseFrameworkApi("android_34.apk"));
        assertEquals(Integer.valueOf(21), Aapt2ApkBuilder.parseFrameworkApi("android_21.apk"));
        assertNull(Aapt2ApkBuilder.parseFrameworkApi("framework.apk"));
        assertNull(Aapt2ApkBuilder.parseFrameworkApi("android_x.apk"));
        assertNull(Aapt2ApkBuilder.parseFrameworkApi(null));
    }
}

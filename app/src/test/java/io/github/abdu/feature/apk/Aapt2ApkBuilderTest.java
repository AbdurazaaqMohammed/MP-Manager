package io.github.abdu.feature.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.reandroid.apk.ApkModule;
import com.reandroid.archive.ByteInputSource;
import com.reandroid.archive.ZipEntryMap;
import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.value.Entry;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.regex.Pattern;
import io.github.abdu.feature.apk.Aapt2ApkBuilder;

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

    @Test
    public void ninePatchesAreHiddenAndRestored() throws Exception {
        File res = Files.createTempDirectory("res").toFile();
        File dir = new File(res, "drawable-hdpi");
        assertTrue(dir.mkdirs());
        File source = new File(dir, "icon.9.png");
        Files.write(source.toPath(), new byte[]{1, 2, 3});

        List<Aapt2ApkBuilder.NinePatchFile> files = Aapt2ApkBuilder.hideNinePatches(res);

        assertEquals(1, files.size());
        assertFalse(source.exists());
        assertTrue(new File(dir, "icon.png").isFile());

        Aapt2ApkBuilder.restoreNinePatches(files);

        assertTrue(source.isFile());
        assertFalse(new File(dir, "icon.png").exists());
    }

    @Test
    public void ninePatchPlaceholderIsRepointedAfterLink() throws Exception {
        File work = Files.createTempDirectory("work").toFile();
        File res = new File(work, "res");
        File dir = new File(res, "drawable-hdpi");
        assertTrue(dir.mkdirs());
        File ninePatch = new File(dir, "icon.9.png");
        Files.write(ninePatch.toPath(), new byte[]{9, 9});

        ApkModule module = new ApkModule("test", new ZipEntryMap());
        TableBlock table = TableBlock.createEmpty();
        module.setTableBlock(table);
        PackageBlock pkg = table.getOrCreatePackage(0x7f, "test.pkg");
        TypeBlock typeBlock = pkg.getOrCreateTypeBlock("hdpi", "drawable");
        Entry entry = typeBlock.getOrCreateEntry("icon");
        entry.setValueAsString("res/drawable-hdpi/icon.png");
        module.getZipEntryMap().add(
                new ByteInputSource(new byte[]{1}, "res/drawable-hdpi/icon.png"));

        List<Aapt2ApkBuilder.NinePatchFile> files = List.of(
                new Aapt2ApkBuilder.NinePatchFile(ninePatch,
                        new File(dir, "icon.png")));
        Aapt2ApkBuilder.patchNinePatches(module, res, files);

        assertEquals("res/drawable-hdpi/icon.9.png",
                entry.getResValue().getValueAsString());
        assertNotNull(module.getInputSource("res/drawable-hdpi/icon.9.png"));
        assertNull(module.getInputSource("res/drawable-hdpi/icon.png"));
        module.close();
    }
}

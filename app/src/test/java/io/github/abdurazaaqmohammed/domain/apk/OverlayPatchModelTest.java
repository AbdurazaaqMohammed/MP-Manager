package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Map;
import io.github.abdu.domain.apk.OverlayOptions;
import io.github.abdu.domain.apk.OverlayPatchModel;

/** Bake tests SE.md card 1 test case 9. Mirrors OverlaySmaliAuditTest.java:123-132. */
public class OverlayPatchModelTest {
    @Test
    public void fonts_collect_and_oversize_skip() throws Exception {
        File font = File.createTempFile("testfont", ".ttf");
        File big = File.createTempFile("bigfont", ".ttf");
        try {
            FileOutputStream fos = new FileOutputStream(font);
            fos.write(new byte[]{0, 1, 0, 0, 0, 10, 0, 0, 0, 0});
            fos.close();
            byte[] chunk = new byte[65536];
            FileOutputStream bfos = new FileOutputStream(big);
            for (int i = 0; i < 10 * 1024 * 1024 + 1; i += chunk.length) bfos.write(chunk);
            bfos.close();

            OverlayOptions.DialogOptions o = new OverlayOptions.DialogOptions();
            o.title = "T";
            o.message = "M";
            o.positive = "OK";
            o.dlgFontPath = font.getAbsolutePath();
            Map<String, byte[]> bytes = OverlayPatchModel.collectFontAssets(o, msg -> { });
            assertEquals(1, bytes.size());
            assertTrue(bytes.containsKey(font.getAbsolutePath()));

            OverlayOptions.DialogOptions bigOpts = new OverlayOptions.DialogOptions();
            bigOpts.dlgFontPath = big.getAbsolutePath();
            Map<String, byte[]> none = OverlayPatchModel.collectFontAssets(bigOpts, msg -> { });
            assertTrue(none.isEmpty());

            assertTrue(OverlayPatchModel.collectFontAssets(null, msg -> { }).isEmpty());
        } finally {
            font.delete();
            big.delete();
        }
    }

    @Test
    public void inferpatch_walks_up() throws Exception {
        File base = new File(System.getProperty("java.io.tmpdir"), "se3bi-m10");
        File tmp = new File(base, "tmp");
        File app = new File(new File(new File(tmp, "com"), "example"), "app");
        assertTrue(app.mkdirs() || app.isDirectory());
        File smali = new File(app, "Foo.smali");
        FileOutputStream fos = new FileOutputStream(smali);
        fos.write(new byte[]{1});
        fos.close();
        try {
            File root = OverlayPatchModel.inferPatchRoot(smali, "com.example.app.Foo");
            assertEquals(tmp.getAbsolutePath(), root.getAbsolutePath());
            File parent = OverlayPatchModel.inferPatchRoot(smali, "Foo");
            assertEquals(app.getAbsolutePath(), parent.getAbsolutePath());
        } finally {
            smali.delete();
            app.delete();
            new File(tmp, "com/example").delete();
            new File(tmp, "com").delete();
            tmp.delete();
            base.delete();
        }
    }

    @Test
    public void audioext_allowlist() {
        for (String ext : new String[]{"mp3", "m4a", "ogg", "wav", "aac"}) {
            assertEquals(ext, OverlayPatchModel.safeAudioExt("a." + ext));
        }
        assertEquals("mp3", OverlayPatchModel.safeAudioExt("a.flac"));
        assertEquals("mp3", OverlayPatchModel.safeAudioExt(null));
        assertEquals("mp3", OverlayPatchModel.safeAudioExt("noname"));
    }
}
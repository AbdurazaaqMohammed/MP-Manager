package io.github.abdurazaaqmohammed.ui.viewer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

import io.github.abdurazaaqmohammed.feature.reader.DjvuEngine;
import io.github.abdurazaaqmohammed.feature.reader.DjvuPack;

/**
 * Direct DjVuLibre probe: the pinned pack downloads, loads, opens the
 * fixture and renders page 1 non-blank, independent of activity wiring.
 * Fixture: androidTest/assets/reader-sample.djvu (Wikimedia Commons
 * File:Example.djvu, 3 pages, free software license).
 */
@SdkSuppress(minSdkVersion = 26)
public class DjvuDocumentProbeTest {

    @Test
    public void djvulibreOpensAndRendersDjvuFixture() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File djvu = copyFixture(context);

        DjvuPack.ensureInstalled(context, null);
        assertTrue("pack installed", DjvuPack.isInstalled(context));
        assertTrue("engine sees pack", DjvuEngine.isInstalled(context));

        DjvuEngine engine = DjvuEngine.open(context, djvu);
        try {
            assertEquals("fixture page count", 3, engine.unitCount());
            Bitmap page = engine.renderPage(0, 800);
            assertNotNull("page 1 renders", page);
            assertTrue("page width", page.getWidth() >= 700);
            int nonWhite = countNonWhite(page);
            int total = page.getWidth() * page.getHeight();
            page.recycle();
            assertTrue("page 1 is not blank (non-white=" + nonWhite + "/" + total + ")",
                    nonWhite > total / 50);
        } finally {
            engine.close();
        }
    }

    private static int countNonWhite(Bitmap bitmap) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int stepX = Math.max(1, width / 400);
        int stepY = Math.max(1, height / 400);
        int count = 0;
        int sampled = 0;
        for (int y = 0; y < height; y += stepY) {
            for (int x = 0; x < width; x += stepX) {
                int pixel = bitmap.getPixel(x, y);
                sampled++;
                int r = (pixel >> 16) & 0xFF;
                int g = (pixel >> 8) & 0xFF;
                int b = pixel & 0xFF;
                if (r < 240 || g < 240 || b < 240) count++;
            }
        }
        return sampled == 0 ? 0 : count * (width * height / sampled);
    }

    private File copyFixture(Context context) throws Exception {
        File out = new File(context.getCacheDir(), "reader-sample.djvu");
        try (InputStream in = InstrumentationRegistry.getInstrumentation().getContext()
                .getAssets().open("reader-sample.djvu");
             OutputStream os = new FileOutputStream(out)) {
            byte[] buffer = new byte[16 * 1024];
            int read;
            while ((read = in.read(buffer)) > 0) os.write(buffer, 0, read);
        }
        return out;
    }
}

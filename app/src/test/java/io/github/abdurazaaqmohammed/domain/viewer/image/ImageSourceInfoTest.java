package io.github.abdurazaaqmohammed.domain.viewer.image;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.Test;
import io.github.abdu.domain.viewer.image.ImageSourceInfo;

public class ImageSourceInfoTest {

    private static ImageSourceInfo build(String format, Map<String, String> exif, float[] gps) {
        return new ImageSourceInfo("/p/a.png", "image/png", format, 10, 20, 20, 10,
                90, true, exif != null, exif, gps);
    }

    @Test
    public void null_defaults_and_passthrough() {
        ImageSourceInfo bare = build(null, null, null);
        assertEquals("", bare.format);
        assertTrue(bare.exif.isEmpty());
        assertNull(bare.gpsLatLong);
        assertEquals("/p/a.png", bare.path);
        assertEquals("image/png", bare.mimeType);
        assertEquals(10, bare.width);
        assertEquals(20, bare.height);
        assertEquals(90, bare.orientation);
        assertEquals(true, bare.vector);
    }

    @Test
    public void gps_clamp_and_defense() {
        assertNull(build("png", null, new float[]{1.5f}).gpsLatLong);
        ImageSourceInfo three = build("png", null, new float[]{1.5f, 2.5f, 3.5f});
        assertEquals(2, three.gpsLatLong.length);
        assertEquals(1.5f, three.gpsLatLong[0], 0.0f);
        assertEquals(2.5f, three.gpsLatLong[1], 0.0f);
        Map<String, String> exif = new LinkedHashMap<>();
        exif.put("Orientation", "90");
        ImageSourceInfo withExif = build("png", exif, null);
        exif.put("leak", "x");
        assertEquals(1, withExif.exif.size());
        assertEquals("90", withExif.exif.get("Orientation"));
        try {
            withExif.exif.put("k", "v");
            fail("exif must be unmodifiable");
        } catch (UnsupportedOperationException expected) {
            // target contract
        }
    }
}
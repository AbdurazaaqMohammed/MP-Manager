package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertEquals;

import net.lingala.zip4j.model.enums.CompressionLevel;

import org.junit.Test;

import java.util.zip.Deflater;
import io.github.abdu.domain.apk.ApkOptCompressionRules;

public class ApkOptCompressionRulesTest {

    @Test
    public void deflater_level_mapping() {
        assertEquals(Deflater.NO_COMPRESSION,
                ApkOptCompressionRules.toDeflaterLevel(CompressionLevel.NO_COMPRESSION));
        assertEquals(Deflater.BEST_SPEED,
                ApkOptCompressionRules.toDeflaterLevel(CompressionLevel.FASTEST));
        assertEquals(2, ApkOptCompressionRules.toDeflaterLevel(CompressionLevel.FASTER));
        assertEquals(3, ApkOptCompressionRules.toDeflaterLevel(CompressionLevel.FAST));
        assertEquals(4, ApkOptCompressionRules.toDeflaterLevel(CompressionLevel.MEDIUM_FAST));
        assertEquals(7, ApkOptCompressionRules.toDeflaterLevel(CompressionLevel.HIGHER));
        assertEquals(8, ApkOptCompressionRules.toDeflaterLevel(CompressionLevel.MAXIMUM));
        assertEquals(Deflater.BEST_COMPRESSION,
                ApkOptCompressionRules.toDeflaterLevel(CompressionLevel.ULTRA));
        assertEquals(Deflater.BEST_COMPRESSION,
                ApkOptCompressionRules.toDeflaterLevel(CompressionLevel.PRE_ULTRA));
    }

    @Test
    public void null_and_normal_defaults() {
        assertEquals(Deflater.DEFAULT_COMPRESSION, ApkOptCompressionRules.toDeflaterLevel(null));
        assertEquals(Deflater.DEFAULT_COMPRESSION,
                ApkOptCompressionRules.toDeflaterLevel(CompressionLevel.NORMAL));
        assertEquals("apk_compress_level", ApkOptCompressionRules.APK_COMPRESS_LEVEL_KEY);
    }
}
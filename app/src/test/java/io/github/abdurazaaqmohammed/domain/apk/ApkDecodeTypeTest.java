package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.domain.apk.ApkDecodeType;

public class ApkDecodeTypeTest {

    @Test
    public void engine_strings_and_stage_flags() {
        assertEquals("xml", ApkDecodeType.XML.toEngineString());
        assertEquals("json", ApkDecodeType.JSON.toEngineString());
        assertEquals("raw", ApkDecodeType.RAW.toEngineString());
        assertEquals("sig", ApkDecodeType.SIG.toEngineString());
        assertEquals("raw", ApkDecodeType.AAPT2.toEngineString());
        assertEquals(false, ApkDecodeType.XML.runsAapt2Stage());
        assertEquals(true, ApkDecodeType.AAPT2.runsAapt2Stage());
        assertEquals(true, ApkDecodeType.SIG.setsSignaturesDirectory());
        assertEquals(false, ApkDecodeType.AAPT2.setsSignaturesDirectory());
    }

    @Test
    public void fromPosition_maps_known_and_falls_back_to_sig() {
        assertEquals(ApkDecodeType.XML, ApkDecodeType.fromPosition(0));
        assertEquals(ApkDecodeType.JSON, ApkDecodeType.fromPosition(1));
        assertEquals(ApkDecodeType.RAW, ApkDecodeType.fromPosition(2));
        assertEquals(ApkDecodeType.AAPT2, ApkDecodeType.fromPosition(4));
        assertEquals(ApkDecodeType.SIG, ApkDecodeType.fromPosition(3));
        assertEquals(ApkDecodeType.SIG, ApkDecodeType.fromPosition(7));
        assertEquals(ApkDecodeType.SIG, ApkDecodeType.fromPosition(-1));
    }
}

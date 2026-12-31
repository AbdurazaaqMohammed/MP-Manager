package io.github.abdurazaaqmohammed.re.strings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import io.github.abdurazaaqmohammed.re.api.MultiEncodingStringScanner;

public class MultiEncodingStringScannerTest {

    @Test
    public void scansUtf8AndBengaliAndAscii() {
        String bengali = "ACS-এর টাইমারে এইচএসসির তারিখ দিন";
        byte[] b = ("\0\0hello_world\0" + bengali + "\0").getBytes(StandardCharsets.UTF_8);
        List<MultiEncodingStringScanner.Hit> hits =
                MultiEncodingStringScanner.scanBytes(b, 0x100, 0x4000, ".rodata", 4, 100);
        assertTrue(hits.stream().anyMatch(h -> h.text.equals("hello_world") && "ascii".equals(h.encoding)));
        assertTrue(hits.stream().anyMatch(h -> h.text.equals(bengali) && "utf8".equals(h.encoding)));
    }

    @Test
    public void rejectsOverlongUtf8AndRepeatedNoise() {
        // Overlong encoding of 'A' (0xC1 0x81) and repeated 'A' run
        byte[] data = new byte[]{
                (byte) 0xC1, (byte) 0x81, 'A', 'B', 'C', 0,
                'A', 'A', 'A', 'A', 'A', 'A', 'A', 'A', 0
        };
        List<MultiEncodingStringScanner.Hit> hits =
                MultiEncodingStringScanner.scanBytes(data, 0, 0x1000, ".rodata", 4, 100);
        assertFalse(hits.stream().anyMatch(h -> h.text.equals("AAAAAAAA")));
        assertTrue(MultiEncodingStringScanner.isLikelyFalsePositive("--------"));
    }

    @Test
    public void scansUtf16LeStrings() {
        byte[] u16 = "FlutterSecret".getBytes(StandardCharsets.UTF_16LE);
        byte[] buf = new byte[u16.length + 4];
        System.arraycopy(u16, 0, buf, 2, u16.length);
        List<MultiEncodingStringScanner.Hit> hits =
                MultiEncodingStringScanner.scanBytes(buf, 0x200, 0x5000, ".rodata", 4, 100);
        assertTrue(hits.stream().anyMatch(h -> h.text.equals("FlutterSecret") && "utf16le".equals(h.encoding)));
    }

    @Test
    public void tagsAndScoresHighValueStringsAbovePlainText() {
        assertEquals(MultiEncodingStringScanner.TAG_URL,
                MultiEncodingStringScanner.classifyTag("https://api.example.com/v1/login"));
        assertEquals(MultiEncodingStringScanner.TAG_DART_URI,
                MultiEncodingStringScanner.classifyTag("package:flutter/material.dart"));
        assertEquals(MultiEncodingStringScanner.TAG_KEY,
                MultiEncodingStringScanner.classifyTag("api_key=123456"));
        assertEquals(MultiEncodingStringScanner.TAG_PATH,
                MultiEncodingStringScanner.classifyTag("/data/local/tmp/lib.so"));
        assertTrue(
                MultiEncodingStringScanner.scoreString("https://api.example.com/v1", true, false)
                        > MultiEncodingStringScanner.scoreString("plain", false, false));
    }

    @Test
    public void recoversArm64StackStrings() {
        // Builds "ABCD" (0x44434241) on [sp, #0] and calls bl
        List<String> asm = Arrays.asList(
                "movz w8, #0x4241",
                "movk w8, #0x4443, lsl #16",
                "str w8, [sp, #0]",
                "bl 0x1234"
        );
        List<Long> addrs = Arrays.asList(0x1000L, 0x1004L, 0x1008L, 0x100CL);
        List<MultiEncodingStringScanner.Hit> hits =
                MultiEncodingStringScanner.recoverArm64StackStrings(asm, addrs, ".text", 4);
        assertEquals(1, hits.size());
        assertEquals("ABCD", hits.get(0).text);
        assertEquals(MultiEncodingStringScanner.ENC_STACK, hits.get(0).encoding);
    }
}

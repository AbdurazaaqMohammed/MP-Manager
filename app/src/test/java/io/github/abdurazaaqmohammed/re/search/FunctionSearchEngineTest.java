package io.github.abdurazaaqmohammed.re.search;

import io.github.abdurazaaqmohammed.re.api.FunctionSearchEngine;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ArmInstruction;

public class FunctionSearchEngineTest {

    @Test
    public void parseHexPatternAcceptsSeparatorsAndPrefixes() {
        assertArrayEquals(new byte[]{(byte) 0xE0, 0x03, 0x1F, 0x2A},
                FunctionSearchEngine.parseHexPattern("E0 03 1F 2A"));
        assertArrayEquals(new byte[]{(byte) 0xE0, 0x03, 0x1F, 0x2A},
                FunctionSearchEngine.parseHexPattern("0xE0,0x03:1f;2a"));
        assertArrayEquals(new byte[]{(byte) 0xAB, (byte) 0xCD},
                FunctionSearchEngine.parseHexPattern("0xABCD"));
        assertArrayEquals(new byte[]{(byte) 0xAB, (byte) 0xCD},
                FunctionSearchEngine.parseHexPattern("abcd"));
    }

    @Test
    public void parseHexPatternRejectsMalformedInput() {
        assertParseFails(null);
        assertParseFails("");
        assertParseFails("   ");
        assertParseFails("E");
        assertParseFails("E0 0");
        assertParseFails("0x");
        assertParseFails("0x1");
        assertParseFails("E0 ZZ");
        assertParseFails("0xGG");
        assertParseFails(", ; :");
    }

    private static void assertParseFails(String input) {
        try {
            FunctionSearchEngine.parseHexPattern(input);
            fail("Expected failure for " + input);
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
    }

    @Test
    public void resolveHexQueryClassifiesHexAndText() {
        FunctionSearchEngine.HexQuery empty = FunctionSearchEngine.resolveHexQuery("  ");
        assertEquals(FunctionSearchEngine.HexQuery.Kind.EMPTY, empty.kind);
        assertNull(empty.pattern);

        FunctionSearchEngine.HexQuery hex = FunctionSearchEngine.resolveHexQuery("E0 03 1F 2A");
        assertEquals(FunctionSearchEngine.HexQuery.Kind.HEX, hex.kind);
        assertArrayEquals(new byte[]{(byte) 0xE0, 0x03, 0x1F, 0x2A}, hex.pattern);

        FunctionSearchEngine.HexQuery compact = FunctionSearchEngine.resolveHexQuery("e003");
        assertEquals(FunctionSearchEngine.HexQuery.Kind.HEX, compact.kind);
        assertArrayEquals(new byte[]{(byte) 0xE0, 0x03}, compact.pattern);

        FunctionSearchEngine.HexQuery prefixed = FunctionSearchEngine.resolveHexQuery("0x1F2A");
        assertEquals(FunctionSearchEngine.HexQuery.Kind.HEX, prefixed.kind);
        assertArrayEquals(new byte[]{0x1F, 0x2A}, prefixed.pattern);

        FunctionSearchEngine.HexQuery text = FunctionSearchEngine.resolveHexQuery("hello world");
        assertEquals(FunctionSearchEngine.HexQuery.Kind.TEXT, text.kind);
        assertArrayEquals("hello world".getBytes(StandardCharsets.UTF_8), text.pattern);

        FunctionSearchEngine.HexQuery odd = FunctionSearchEngine.resolveHexQuery("abc");
        assertEquals(FunctionSearchEngine.HexQuery.Kind.TEXT, odd.kind);
        assertArrayEquals("abc".getBytes(StandardCharsets.UTF_8), odd.pattern);

        FunctionSearchEngine.HexQuery single = FunctionSearchEngine.resolveHexQuery("A");
        assertEquals(FunctionSearchEngine.HexQuery.Kind.TEXT, single.kind);
        assertArrayEquals("A".getBytes(StandardCharsets.UTF_8), single.pattern);

        FunctionSearchEngine.HexQuery badPrefix = FunctionSearchEngine.resolveHexQuery("0xZZ");
        assertEquals(FunctionSearchEngine.HexQuery.Kind.INVALID_HEX, badPrefix.kind);

        FunctionSearchEngine.HexQuery badSeparated = FunctionSearchEngine.resolveHexQuery("E0 0");
        assertEquals(FunctionSearchEngine.HexQuery.Kind.INVALID_HEX, badSeparated.kind);

        FunctionSearchEngine.HexQuery mixed = FunctionSearchEngine.resolveHexQuery("E0 ZZ");
        assertEquals(FunctionSearchEngine.HexQuery.Kind.TEXT, mixed.kind);
    }

    @Test
    public void findByteMatchesFindsOverlappingRanges() {
        byte[] data = {(byte) 0xAA, (byte) 0xAA, (byte) 0xAA, 0x01};
        byte[] pattern = {(byte) 0xAA, (byte) 0xAA};
        assertArrayEquals(new int[]{0, 1}, FunctionSearchEngine.findByteMatches(data, data.length, pattern));
        assertArrayEquals(new int[]{0, 1}, FunctionSearchEngine.findByteMatches(data, 3, pattern));
        assertArrayEquals(new int[0], FunctionSearchEngine.findByteMatches(data, 1, pattern));
        assertArrayEquals(new int[0], FunctionSearchEngine.findByteMatches(data, data.length, new byte[0]));
        assertArrayEquals(new int[0], FunctionSearchEngine.findByteMatches(null, 4, pattern));
        assertArrayEquals(new int[0], FunctionSearchEngine.findByteMatches(data, data.length, null));
    }

    @Test
    public void findByteMatchesFindsUtf8TextBytes() {
        byte[] data = "xxHello world!Hello".getBytes(StandardCharsets.UTF_8);
        byte[] pattern = "Hello".getBytes(StandardCharsets.UTF_8);
        assertArrayEquals(new int[]{2, 14},
                FunctionSearchEngine.findByteMatches(data, data.length, pattern));
    }

    @Test
    public void findOccurrencesIgnoreCaseIsNonOverlapping() {
        assertArrayEquals(new int[]{0, 3}, FunctionSearchEngine.findOccurrencesIgnoreCase("Abcabc", "ABC"));
        assertArrayEquals(new int[]{0, 2}, FunctionSearchEngine.findOccurrencesIgnoreCase("aaaa", "aa"));
        assertArrayEquals(new int[0], FunctionSearchEngine.findOccurrencesIgnoreCase("abc", "abcd"));
        assertArrayEquals(new int[0], FunctionSearchEngine.findOccurrencesIgnoreCase("abc", ""));
        assertArrayEquals(new int[0], FunctionSearchEngine.findOccurrencesIgnoreCase(null, "a"));
        assertArrayEquals(new int[0], FunctionSearchEngine.findOccurrencesIgnoreCase("abc", null));
    }

    @Test
    public void addressQueriesParseAndFormat() {
        assertEquals("1", FunctionSearchEngine.addressQueryDigits("0x1"));
        assertEquals("1a2b", FunctionSearchEngine.addressQueryDigits("0X1a2b"));
        assertNull(FunctionSearchEngine.addressQueryDigits("0x"));
        assertEquals("12", FunctionSearchEngine.addressQueryDigits("0x12"));
        assertNull(FunctionSearchEngine.addressQueryDigits("0x1G"));
        assertNull(FunctionSearchEngine.addressQueryDigits("1234"));
        assertTrue(FunctionSearchEngine.isAddressQuery("0x1234"));
        assertFalse(FunctionSearchEngine.isAddressQuery("0x"));
        assertArrayEquals(new int[]{2}, FunctionSearchEngine.findAddressOccurrences("00123456", "0x123456"));
        assertArrayEquals(new int[]{4}, FunctionSearchEngine.findAddressOccurrences("00001234", "0x1234"));
        assertArrayEquals(new int[]{0}, FunctionSearchEngine.findAddressOccurrences("00001234", "0x00001234"));
        assertArrayEquals(new int[0], FunctionSearchEngine.findAddressOccurrences("00001234", "0x9999"));
    }

    @Test
    public void instructionMatchesAsmBytesAndAddresses() {
        List<ArmInstruction> instructions = Arrays.asList(
                insn(0x1000L, "mov", "mov x0, x1", "E0 03 01 AA"),
                insn(0x1004L, "bl", "bl #0x2000", "02 00 00 94"),
                insn(0x123456L, "ldr", "ldr x2, [x0, #0x10]", "02 08 40 F9"));
        List<String> display = Arrays.asList(
                "mov x0, x1  <target>",
                "bl #0x2000  <sub_2000>",
                "ldr x2, [x0, #0x10]  ; note");
        assertArrayEquals(new int[]{0},
                FunctionSearchEngine.findInstructionMatches(instructions, display, "MOV X0"));
        assertArrayEquals(new int[]{0},
                FunctionSearchEngine.findInstructionMatches(instructions, display, "target"));
        assertArrayEquals(new int[]{1},
                FunctionSearchEngine.findInstructionMatches(instructions, display, "0x2000"));
        assertArrayEquals(new int[]{0},
                FunctionSearchEngine.findInstructionMatches(instructions, display, "E003"));
        assertArrayEquals(new int[]{1},
                FunctionSearchEngine.findInstructionMatches(instructions, display, "02 00"));
        assertArrayEquals(new int[]{2},
                FunctionSearchEngine.findInstructionMatches(instructions, display, "0x1234"));
        assertArrayEquals(new int[]{2},
                FunctionSearchEngine.findInstructionMatches(instructions, display, "0x123456"));
        assertArrayEquals(new int[0],
                FunctionSearchEngine.findInstructionMatches(instructions, display, "nope"));
        assertArrayEquals(new int[0],
                FunctionSearchEngine.findInstructionMatches(instructions, display, "   "));
        assertArrayEquals(new int[0],
                FunctionSearchEngine.findInstructionMatches(Collections.emptyList(), display, "mov"));
    }

    @Test
    public void instructionMatchesHandlesNullDisplayLineAndFallbackAsm() {
        ArmInstruction inst = insn(0x2000L, "ret", null, "C0 03 5F D6");
        assertTrue(FunctionSearchEngine.instructionMatches(inst, null, "RET"));
        assertTrue(FunctionSearchEngine.instructionMatches(inst, null, "C003"));
        assertFalse(FunctionSearchEngine.instructionMatches(inst, null, ""));
        assertFalse(FunctionSearchEngine.instructionMatches(null, "ret", "ret"));
    }

    @Test
    public void toHexFormatsUppercasePairs() {
        assertEquals("", FunctionSearchEngine.toHex(null));
        assertEquals("", FunctionSearchEngine.toHex(new byte[0]));
        assertEquals("00 0A FF", FunctionSearchEngine.toHex(new byte[]{0x00, 0x0A, (byte) 0xFF}));
        assertNotNull(FunctionSearchEngine.parseHexPattern("00 0A FF"));
    }

    private static ArmInstruction insn(long address, String mnemonic, String fullAsm, String hex) {
        return new ArmInstruction(address, address, 0, null, mnemonic, fullAsm,
                false, -1L, hex);
    }
}

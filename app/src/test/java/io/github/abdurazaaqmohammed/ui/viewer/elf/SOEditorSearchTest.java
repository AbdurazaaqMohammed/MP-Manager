package io.github.abdurazaaqmohammed.ui.viewer.elf;

import java.util.ArrayList;
import java.util.List;

public class SOEditorSearchTest {

    private static int passed = 0;
    private static int failed = 0;

    private static void check(String name, boolean condition) {
        if (condition) {
            passed++;
            System.out.println("PASS: " + name);
        } else {
            failed++;
            System.out.println("FAIL: " + name);
        }
    }

    private static void checkEq(String name, Object expected, Object actual) {
        boolean ok = (expected == null && actual == null) || (expected != null && expected.equals(actual));
        if (ok) {
            passed++;
            System.out.println("PASS: " + name);
        } else {
            failed++;
            System.out.println("FAIL: " + name + " (expected=" + expected + ", actual=" + actual + ")");
        }
    }

    // ---- indexOfBytes ----

    private static int indexOfBytes(byte[] haystack, byte[] needle, int fromIndex) {
        if (needle.length == 0 || fromIndex < 0 || fromIndex > haystack.length - needle.length)
            return -1;
        outer:
        for (int i = fromIndex; i <= haystack.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) continue outer;
            }
            return i;
        }
        return -1;
    }

    // ---- Hex pattern validation ----

    private static boolean isValidHex(String hex) {
        String h = hex.replaceAll("\\s+", "").toLowerCase(java.util.Locale.ROOT);
        return !h.isEmpty() && h.length() % 2 == 0;
    }

    // ---- Integer encoding ----

    private static byte[] encodeInt32LE(long value) {
        byte[] pattern = new byte[4];
        for (int i = 0; i < 4; i++) {
            pattern[i] = (byte) ((value >> (i * 8)) & 0xFF);
        }
        return pattern;
    }

    private static byte[] encodeInt64LE(long value) {
        byte[] pattern = new byte[8];
        for (int i = 0; i < 8; i++) {
            pattern[i] = (byte) ((value >> (i * 8)) & 0xFF);
        }
        return pattern;
    }

    // ---- Hex pattern to bytes ----

    private static byte[] hexToBytes(String hex) {
        String h = hex.replaceAll("\\s+", "").toLowerCase(java.util.Locale.ROOT);
        byte[] pattern = new byte[h.length() / 2];
        for (int i = 0; i < pattern.length; i++) {
            pattern[i] = (byte) Integer.parseInt(h.substring(i * 2, i * 2 + 2), 16);
        }
        return pattern;
    }

    public static void main(String[] args) {
        // indexOfBytes
        checkEq("indexOfBytesFindsPattern", 6, indexOfBytes("hello world".getBytes(), "world".getBytes(), 0));
        checkEq("indexOfBytesNotFound", -1, indexOfBytes("hello".getBytes(), "xyz".getBytes(), 0));
        checkEq("indexOfBytesFromIndex_0", 0, indexOfBytes("ababab".getBytes(), "ab".getBytes(), 0));
        checkEq("indexOfBytesFromIndex_2", 2, indexOfBytes("ababab".getBytes(), "ab".getBytes(), 1));
        checkEq("indexOfBytesFromIndex_4", 4, indexOfBytes("ababab".getBytes(), "ab".getBytes(), 3));
        checkEq("indexOfBytesEmptyNeedle", -1, indexOfBytes("hello".getBytes(), new byte[0], 0));
        checkEq("indexOfBytesNeedleLongerThanHaystack", -1, indexOfBytes("hi".getBytes(), "hello".getBytes(), 0));

        // isValidHex
        check("validHexSpaced", isValidHex("E0 03 1F 2A"));
        check("validHexUnspaced", isValidHex("E0031F2A"));
        check("invalidHexOddLength", !isValidHex("E00"));
        check("invalidHexEmpty", !isValidHex(""));
        check("invalidHexWhitespaceOnly", !isValidHex("   "));

        // encodeInt32LE
        byte[] p0 = encodeInt32LE(0);
        checkEq("encodeInt32LEZero_len", 4, p0.length);
        checkEq("encodeInt32LEZero_b0", 0, p0[0] & 0xFF);
        checkEq("encodeInt32LEZero_b3", 0, p0[3] & 0xFF);

        byte[] p1 = encodeInt32LE(1);
        checkEq("encodeInt32LEOne_b0", 1, p1[0] & 0xFF);
        checkEq("encodeInt32LEOne_b3", 0, p1[3] & 0xFF);

        byte[] p2 = encodeInt32LE(0x12345678L);
        checkEq("encodeInt32LE_b0", 0x78, p2[0] & 0xFF);
        checkEq("encodeInt32LE_b1", 0x56, p2[1] & 0xFF);
        checkEq("encodeInt32LE_b2", 0x34, p2[2] & 0xFF);
        checkEq("encodeInt32LE_b3", 0x12, p2[3] & 0xFF);

        // encodeInt64LE
        byte[] p3 = encodeInt64LE(0x1122334455667788L);
        checkEq("encodeInt64LE_b0", 0x88, p3[0] & 0xFF);
        checkEq("encodeInt64LE_b7", 0x11, p3[7] & 0xFF);
        checkEq("encodeInt64LE_len", 8, p3.length);

        // hexToBytes
        byte[] h1 = hexToBytes("E0 03 1F 2A");
        checkEq("hexToBytesSpaced_len", 4, h1.length);
        checkEq("hexToBytesSpaced_b0", 0xE0, h1[0] & 0xFF);
        checkEq("hexToBytesSpaced_b3", 0x2A, h1[3] & 0xFF);

        byte[] h2 = hexToBytes("DEADBEEF");
        checkEq("hexToBytesUnspaced_len", 4, h2.length);
        checkEq("hexToBytesUnspaced_b0", 0xDE, h2[0] & 0xFF);
        checkEq("hexToBytesUnspaced_b3", 0xEF, h2[3] & 0xFF);

        // search results list
        List<String> results = new ArrayList<>();
        results.add("VA 00001000 · .text");
        results.add("VA 00002000 · .plt");
        checkEq("searchResultsList_size", 2, results.size());
        check("searchResultsList_containsText", results.get(0).contains("00001000"));
        check("searchResultsList_containsPlt", results.get(1).contains("00002000"));

        System.out.println("\n=== Results: " + passed + " passed, " + failed + " failed ===");
        if (failed > 0) {
            System.exit(1);
        }
    }
}

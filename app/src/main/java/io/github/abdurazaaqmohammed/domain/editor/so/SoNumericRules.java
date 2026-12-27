package io.github.abdurazaaqmohammed.domain.editor.so;

/**
 * Pure numeric parsing and range rules for SO addresses and search integers.
 */
public final class SoNumericRules {

    /** Largest value representable by an unsigned 32-bit integer. */
    public static final long UINT32_MAX = 0xFFFFFFFFL;

    private SoNumericRules() {
    }

    /**
     * Parses an unsigned hex address. Accepts an optional 0x or 0X prefix and
     * surrounding whitespace. Returns -1 on null, overflow past 64 unsigned
     * bits, or invalid digits, and 0 when only a prefix or blank text is given.
     */
    public static long parseHexAddress(String raw) {
        if (raw == null) return -1;
        String s = raw.trim();
        if (s.startsWith("0x") || s.startsWith("0X")) s = s.substring(2);
        if (s.isEmpty()) return 0;
        try {
            return Long.parseUnsignedLong(s, 16);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * Parses a signed decimal or 0x-prefixed hex integer literal.
     *
     * @throws IllegalArgumentException if null, malformed, or outside long range
     */
    public static long parseIntegerLiteral(String query) {
        if (query == null) {
            throw new IllegalArgumentException("Invalid integer: null");
        }
        boolean isHex = query.startsWith("0x") || query.startsWith("0X");
        String numStr = isHex ? query.substring(2) : query;
        try {
            return isHex ? Long.parseLong(numStr, 16) : Long.parseLong(numStr);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid integer: " + query, e);
        }
    }

    /**
     * Parses a decimal or 0x-prefixed integer and requires a value inside the
     * inclusive range [minValue, maxValue].
     *
     * @throws IllegalArgumentException if malformed or outside the range
     */
    public static long parseIntegerInRange(String query, long minValue, long maxValue) {
        if (minValue > maxValue) {
            throw new IllegalArgumentException("minValue must not exceed maxValue");
        }
        long value = parseIntegerLiteral(query);
        if (value < minValue || value > maxValue) {
            throw new IllegalArgumentException(
                    "Integer out of range [" + minValue + ", " + maxValue + "]: " + query);
        }
        return value;
    }

    /** Returns the integer search byte width: 4 for values up to UINT32_MAX, else 8. */
    public static int integerByteWidth(long value) {
        return value > UINT32_MAX ? 8 : 4;
    }

    /**
     * Encodes the low byteCount bytes of value in little-endian order.
     *
     * @throws IllegalArgumentException if byteCount is not in [1, 8]
     */
    public static byte[] toLittleEndianBytes(long value, int byteCount) {
        if (byteCount < 1 || byteCount > 8) {
            throw new IllegalArgumentException("byteCount must be in [1, 8]: " + byteCount);
        }
        byte[] pattern = new byte[byteCount];
        for (int i = 0; i < byteCount; i++) {
            pattern[i] = (byte) ((value >> (i * 8)) & 0xFF);
        }
        return pattern;
    }
}

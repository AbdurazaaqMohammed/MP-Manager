package io.github.abdurazaaqmohammed.domain.editor.so;

/**
 * Pure hex and byte-pattern rules for the SO editor. Converts hex text to byte
 * arrays, formats bounded hex previews, and locates byte patterns in buffers.
 */
public final class SoHexCodec {

    private static final char[] UPPER_DIGITS = "0123456789ABCDEF".toCharArray();

    private SoHexCodec() {
    }

    /**
     * Parses hex text into bytes. Whitespace and an optional leading 0x or 0X
     * prefix are ignored. Digits are case-insensitive.
     *
     * @throws IllegalArgumentException if raw is null, has no digits, has an
     *         odd digit count, or contains a non-hex character
     */
    public static byte[] parseHexBytes(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("Hex string must not be null");
        }
        String s = raw.replaceAll("\\s+", "");
        if (s.startsWith("0x") || s.startsWith("0X")) {
            s = s.substring(2);
        }
        if (s.isEmpty()) {
            throw new IllegalArgumentException("Hex string must not be empty");
        }
        if ((s.length() & 1) != 0) {
            throw new IllegalArgumentException(
                    "Hex string must have an even number of digits");
        }
        byte[] out = new byte[s.length() / 2];
        for (int i = 0; i < out.length; i++) {
            int hi = hexDigit(s.charAt(i * 2));
            int lo = hexDigit(s.charAt(i * 2 + 1));
            out[i] = (byte) ((hi << 4) | lo);
        }
        return out;
    }

    /** Encodes bytes as uppercase two-digit hex pairs separated by spaces. */
    public static String toHex(byte[] data) {
        if (data == null || data.length == 0) return "";
        StringBuilder sb = new StringBuilder(data.length * 3 - 1);
        for (int i = 0; i < data.length; i++) {
            if (i > 0) sb.append(' ');
            int v = data[i] & 0xFF;
            sb.append(UPPER_DIGITS[v >>> 4]).append(UPPER_DIGITS[v & 0x0F]);
        }
        return sb.toString();
    }

    /**
     * Formats a bounded hex preview of a patch byte array. Truncated previews
     * end with an ellipsis and empty arrays yield "(none)".
     *
     * @throws IllegalArgumentException if maxBytes is negative
     */
    public static String formatHexPreview(byte[] data, int maxBytes) {
        if (maxBytes < 0) {
            throw new IllegalArgumentException("maxBytes must be >= 0: " + maxBytes);
        }
        if (data == null || data.length == 0) return "(none)";
        int n = Math.min(data.length, maxBytes);
        byte[] slice = new byte[n];
        System.arraycopy(data, 0, slice, 0, n);
        String hex = toHex(slice);
        return data.length > maxBytes ? hex + " …" : hex;
    }

    /**
     * Finds the first index of needle in haystack at or after fromIndex.
     * Returns -1 when absent or when the bounds cannot fit a non-empty match.
     */
    public static int indexOfBytes(byte[] haystack, byte[] needle, int fromIndex) {
        if (haystack == null || needle == null || needle.length == 0
                || fromIndex < 0 || fromIndex > haystack.length - needle.length) {
            return -1;
        }
        outer:
        for (int i = fromIndex; i <= haystack.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) continue outer;
            }
            return i;
        }
        return -1;
    }

    private static int hexDigit(char c) {
        int d = Character.digit(c, 16);
        if (d < 0) {
            throw new IllegalArgumentException("Invalid hex character: '" + c + "'");
        }
        return d;
    }
}

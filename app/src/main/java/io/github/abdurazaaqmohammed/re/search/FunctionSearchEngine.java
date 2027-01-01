package io.github.abdurazaaqmohammed.re.search;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ArmInstruction;

/**
 * Pure-Java search helpers for the Hex and Disassembly tabs of a function
 * detail screen. All methods are stateless and reject malformed hex input
 * with {@link IllegalArgumentException}.
 */
public final class FunctionSearchEngine {

    private static final char[] HEX = "0123456789ABCDEF".toCharArray();

    private FunctionSearchEngine() {
    }

    /** Result of interpreting a hex-tab query as bytes or text. */
    public static final class HexQuery {
        public enum Kind { EMPTY, HEX, TEXT, INVALID_HEX }

        public final Kind kind;
        public final byte[] pattern;

        HexQuery(Kind kind, byte[] pattern) {
            this.kind = kind;
            this.pattern = pattern;
        }
    }

    /**
     * Resolves a hex-tab query. Queries with a 0x prefix or only hex tokens
     * are decoded as bytes. Other queries search for UTF-8 text. A malformed
     * explicit hex query yields {@link HexQuery.Kind#INVALID_HEX}.
     */
    public static HexQuery resolveHexQuery(String raw) {
        if (raw == null) return new HexQuery(HexQuery.Kind.EMPTY, null);
        String query = raw.trim();
        if (query.isEmpty()) return new HexQuery(HexQuery.Kind.EMPTY, null);
        boolean explicitPrefix = query.startsWith("0x") || query.startsWith("0X");
        boolean hasSeparator = containsHexSeparator(query);
        if (explicitPrefix) {
            try {
                return new HexQuery(HexQuery.Kind.HEX, parseHexPattern(query));
            } catch (IllegalArgumentException e) {
                return new HexQuery(HexQuery.Kind.INVALID_HEX, null);
            }
        }
        if (hasSeparator) {
            if (allHexTokens(query)) {
                try {
                    return new HexQuery(HexQuery.Kind.HEX, parseHexPattern(query));
                } catch (IllegalArgumentException e) {
                    return new HexQuery(HexQuery.Kind.INVALID_HEX, null);
                }
            }
            return new HexQuery(HexQuery.Kind.TEXT,
                    query.getBytes(StandardCharsets.UTF_8));
        }
        boolean allHex = isAllHexDigits(query);
        if (allHex && query.length() >= 2 && (query.length() & 1) == 0) {
            try {
                return new HexQuery(HexQuery.Kind.HEX, parseHexPattern(query));
            } catch (IllegalArgumentException e) {
                return new HexQuery(HexQuery.Kind.INVALID_HEX, null);
            }
        }
        return new HexQuery(HexQuery.Kind.TEXT, query.getBytes(StandardCharsets.UTF_8));
    }

    private static boolean containsHexSeparator(String query) {
        for (int i = 0; i < query.length(); i++) {
            char c = query.charAt(i);
            if (Character.isWhitespace(c) || c == ',' || c == ';' || c == ':') {
                return true;
            }
        }
        return false;
    }

    private static boolean allHexTokens(String query) {
        String[] tokens = query.split("[\\s,;:]+");
        for (String token : tokens) {
            if (token.isEmpty()) continue;
            String value = token;
            if (value.startsWith("0x") || value.startsWith("0X")) {
                value = value.substring(2);
            }
            if (value.isEmpty()) return false;
            if (!isAllHexDigits(value)) return false;
        }
        return true;
    }

    private static boolean isAllHexDigits(String value) {
        if (value == null || value.isEmpty()) return false;
        for (int i = 0; i < value.length(); i++) {
            if (Character.digit(value.charAt(i), 16) < 0) return false;
        }
        return true;
    }

    /**
     * Parses a hex byte pattern. The parser accepts whitespace, comma, colon,
     * or semicolon separators. Each token can have a 0x prefix. A single
     * continuous token without a prefix must contain an even number of digits.
     */
    public static byte[] parseHexPattern(String raw) {
        if (raw == null) throw new IllegalArgumentException("Hex pattern is null");
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) throw new IllegalArgumentException("Hex pattern is empty");
        String[] tokens = trimmed.split("[\\s,;:]+");
        List<Byte> bytes = new ArrayList<>();
        for (String token : tokens) {
            if (token.isEmpty()) continue;
            String value = token;
            if (value.startsWith("0x") || value.startsWith("0X")) {
                value = value.substring(2);
            }
            if (value.isEmpty()) {
                throw new IllegalArgumentException("Hex token has no digits");
            }
            if ((value.length() & 1) != 0) {
                if (tokens.length == 1) {
                    throw new IllegalArgumentException("Hex pattern has an odd digit count");
                }
                throw new IllegalArgumentException("Hex token has an odd digit count");
            }
            for (int i = 0; i < value.length(); i += 2) {
                int hi = Character.digit(value.charAt(i), 16);
                int lo = Character.digit(value.charAt(i + 1), 16);
                if (hi < 0 || lo < 0) {
                    throw new IllegalArgumentException("Hex pattern has an invalid digit");
                }
                bytes.add((byte) ((hi << 4) | lo));
            }
        }
        if (bytes.isEmpty()) throw new IllegalArgumentException("Hex pattern is empty");
        byte[] out = new byte[bytes.size()];
        for (int i = 0; i < out.length; i++) out[i] = bytes.get(i);
        return out;
    }

    /** Finds overlapping matches inside {@code data[0..length)}. */
    public static int[] findByteMatches(byte[] data, int length, byte[] pattern) {
        if (data == null || pattern == null || pattern.length == 0) return new int[0];
        int limit = Math.min(Math.max(0, length), data.length);
        if (pattern.length > limit) return new int[0];
        int[] found = new int[Math.min(limit - pattern.length + 1, 64)];
        int count = 0;
        outer:
        for (int i = 0; i <= limit - pattern.length; i++) {
            for (int j = 0; j < pattern.length; j++) {
                if (data[i + j] != pattern[j]) continue outer;
            }
            if (count == found.length) {
                found = java.util.Arrays.copyOf(found, found.length * 2);
            }
            found[count++] = i;
        }
        return java.util.Arrays.copyOf(found, count);
    }

    /** Finds non-overlapping case-insensitive occurrences of a non-empty query. */
    public static int[] findOccurrencesIgnoreCase(String text, String query) {
        if (text == null || query == null || query.isEmpty() || text.length() < query.length()) {
            return new int[0];
        }
        int[] found = new int[Math.min(text.length(), 32)];
        int count = 0;
        int from = 0;
        while (from <= text.length() - query.length()) {
            int hit = indexOfIgnoreCase(text, query, from);
            if (hit < 0) break;
            if (count == found.length) {
                found = java.util.Arrays.copyOf(found, found.length * 2);
            }
            found[count++] = hit;
            from = hit + query.length();
        }
        return java.util.Arrays.copyOf(found, count);
    }

    private static int indexOfIgnoreCase(String text, String query, int from) {
        int max = text.length() - query.length();
        for (int i = from; i <= max; i++) {
            if (text.regionMatches(true, i, query, 0, query.length())) return i;
        }
        return -1;
    }

    /**
     * Finds instruction indexes whose display text, hex bytes, or address
     * match the query. {@code displayLines} must align with {@code instructions}.
     */
    public static int[] findInstructionMatches(List<ArmInstruction> instructions,
                                               List<String> displayLines,
                                               String query) {
        if (instructions == null || instructions.isEmpty()) return new int[0];
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) return new int[0];
        int size = instructions.size();
        int[] found = new int[Math.min(size, 32)];
        int count = 0;
        for (int i = 0; i < size; i++) {
            String line = displayLines != null && i < displayLines.size()
                    ? displayLines.get(i) : null;
            if (!instructionMatches(instructions.get(i), line, q)) continue;
            if (count == found.length) {
                found = java.util.Arrays.copyOf(found, found.length * 2);
            }
            found[count++] = i;
        }
        return java.util.Arrays.copyOf(found, count);
    }

    public static boolean instructionMatches(ArmInstruction inst, String displayLine, String query) {
        if (inst == null) return false;
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) return false;
        if (displayLine != null && containsIgnoreCase(displayLine, q)) return true;
        String raw = inst.fullAsm != null && !inst.fullAsm.isEmpty()
                ? inst.fullAsm : inst.mnemonic;
        if (raw != null && containsIgnoreCase(raw, q)) return true;
        String hex = inst.getHexBytes();
        if (hex != null && containsIgnoreCase(hex, q)) return true;
        if (hex != null && isHexByteQuery(q)) {
            String compactQuery = compactHex(q);
            if (hex.replace(" ", "").toUpperCase(Locale.ROOT)
                    .contains(compactQuery.toUpperCase(Locale.ROOT))) {
                return true;
            }
        }
        return addressMatches(inst.address, q);
    }

    /** Returns formatted-address highlight offsets for a 0x-prefixed query. */
    public static int[] findAddressOccurrences(String formattedAddress, String query) {
        String digits = addressQueryDigits(query);
        if (formattedAddress == null || digits == null) return new int[0];
        int[] direct = findOccurrencesIgnoreCase(formattedAddress, digits);
        if (direct.length > 0) return direct;
        String trimmed = stripLeadingZeros(digits);
        if (!trimmed.equals(digits) && !trimmed.isEmpty()) {
            return findOccurrencesIgnoreCase(formattedAddress, trimmed);
        }
        return direct;
    }

    public static boolean isAddressQuery(String query) {
        return addressQueryDigits(query) != null;
    }

    public static String addressQueryDigits(String query) {
        if (query == null) return null;
        String q = query.trim();
        if (q.length() < 3) return null;
        if (!q.startsWith("0x") && !q.startsWith("0X")) return null;
        String digits = q.substring(2);
        for (int i = 0; i < digits.length(); i++) {
            if (Character.digit(digits.charAt(i), 16) < 0) return null;
        }
        return digits;
    }

    private static boolean addressMatches(long address, String query) {
        String digits = addressQueryDigits(query);
        if (digits == null) return false;
        try {
            long parsed = Long.parseUnsignedLong(digits, 16);
            if (parsed == address) return true;
        } catch (NumberFormatException ignored) {
            // Fall back to a formatted substring check below.
        }
        String formatted = String.format(Locale.US, "%08X", address);
        String upperDigits = digits.toUpperCase(Locale.ROOT);
        if (formatted.contains(upperDigits)) return true;
        String trimmed = stripLeadingZeros(upperDigits);
        String trimmedFormatted = stripLeadingZeros(formatted);
        if (trimmed.isEmpty()) return address == 0L;
        return trimmedFormatted.contains(trimmed);
    }

    private static String stripLeadingZeros(String value) {
        int i = 0;
        while (i < value.length() - 1 && value.charAt(i) == '0') i++;
        return value.substring(i);
    }

    private static boolean containsIgnoreCase(String text, String query) {
        return indexOfIgnoreCase(text, query, 0) >= 0;
    }

    private static boolean isHexByteQuery(String query) {
        String compact = compactHex(query);
        if (compact.length() < 2 || (compact.length() & 1) != 0) return false;
        String raw = query.trim();
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (!Character.isWhitespace(c) && Character.digit(c, 16) < 0) return false;
        }
        return true;
    }

    private static String compactHex(String query) {
        StringBuilder sb = new StringBuilder(query.length());
        for (int i = 0; i < query.length(); i++) {
            char c = query.charAt(i);
            if (!Character.isWhitespace(c)) sb.append(c);
        }
        return sb.toString();
    }

    /** Formats raw bytes as uppercase hex pairs separated by spaces. */
    public static String toHex(byte[] bytes) {
        if (bytes == null || bytes.length == 0) return "";
        StringBuilder sb = new StringBuilder(bytes.length * 3 - 1);
        for (int i = 0; i < bytes.length; i++) {
            if (i > 0) sb.append(' ');
            int v = bytes[i] & 0xFF;
            sb.append(HEX[v >>> 4]).append(HEX[v & 0x0F]);
        }
        return sb.toString();
    }
}

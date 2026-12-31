package io.github.abdurazaaqmohammed.domain.crypto;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public final class CryptoDetectors {

    private CryptoDetectors() {}

    // Sample window constant from FileCryptoEngine.java:54. Not an SB.md row.
    // Rows 30, 31, and 35 use it.
    private static final int SAMPLE = 65536;

    // ---------------------------------------------------------------- detection

    /** Moved from FileCryptoEngine.java:755-766 (SB.md row 20). */
    public static final class EncodingCandidate {
        public final String name;
        public final byte[] data;
        public final int confidence;
        public final boolean uncertain;
        EncodingCandidate(String name, byte[] data, int confidence, boolean uncertain) {
            this.name = name;
            this.data = data;
            this.confidence = confidence;
            this.uncertain = uncertain;
        }
    }

    /** Moved from FileCryptoEngine.java:768-811 (SB.md row 21). */
    public static EncodingCandidate detectEncoding(byte[] data) {
        if (data == null || data.length < 6) return null;
        String text = new String(data, StandardCharsets.US_ASCII).trim();
        if (text.length() < 6) return null;
        String compact = text.replaceAll("\\s+", "");

        if (compact.length() >= 16 && compact.length() % 2 == 0
                && compact.matches("^[0-9a-fA-F]+$")) {
            byte[] out = CryptoDecoders.decodeHex(data);
            if (out != null && out.length >= 4) {
                return new EncodingCandidate("Hex", out, isKnownBinary(out) ? 90 : 78, false);
            }
        }
        if (compact.length() >= 12 && compact.matches("^[A-Za-z0-9+/=_-]+$")
                && (compact.contains("=") || compact.length() % 4 == 0)
                && !compact.matches("^[A-Za-z]+$")) {
            byte[] out = CryptoDecoders.decodeBase64(data);
            if (out != null && out.length >= 4) {
                int c = 88;
                if (isKnownBinary(out) || isZipType(detectType(out, ""))) c = 95;
                if (isPlainText(out)) c = Math.max(c, 92);
                return new EncodingCandidate("Base64", out, c, false);
            }
        }
        if (compact.length() >= 16 && compact.matches("^[A-Z2-7]+=*$")) {
            byte[] out = CryptoDecoders.decodeBase32(data);
            if (out != null && out.length >= 4) {
                return new EncodingCandidate("Base32", out, 82, false);
            }
        }
        if (text.matches("(?s).*%[0-9a-fA-F]{2}.*")) {
            byte[] out = CryptoDecoders.decodeUrl(data);
            if (out != null) return new EncodingCandidate("URL", out, 80, false);
        }
        if (text.matches("(?s).*&(?:#x?[0-9a-fA-F]+|[a-zA-Z]+);.*")) {
            byte[] out = CryptoDecoders.decodeHtml(data);
            if (out != null) return new EncodingCandidate("HTML", out, 80, false);
        }
        if (text.matches("(?s).*\\\\u[0-9a-fA-F]{4}.*")) {
            byte[] out = CryptoDecoders.decodeUnicode(data);
            if (out != null) return new EncodingCandidate("Unicode", out, 80, false);
        }
        return null;
    }

    /** Moved from FileCryptoEngine.java:813-833 (SB.md row 22). */
    public static String likelyTransform(byte[] data) {
        String s = new String(data, StandardCharsets.UTF_8);
        if (s.length() < 8) return null;
        String rot = CryptoDecoders.rot13(data);
        if (FileCryptoRules.defaultInstance.scoreEnglish(rot) > FileCryptoRules.defaultInstance.scoreEnglish(s) + 3) return "ROT13";
        for (int shift = 1; shift < 26; shift++) {
            String c = caesar(s, shift);
            if (FileCryptoRules.defaultInstance.scoreEnglish(c) > FileCryptoRules.defaultInstance.scoreEnglish(s) + 4) return "Caesar " + shift;
        }
        return null;
    }

    /** Moved from FileCryptoEngine.java:813-833 (SB.md row 22). */
    public static String caesar(String s, int shift) {
        StringBuilder sb = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            if (c >= 'a' && c <= 'z') c = (char) ('a' + (c - 'a' + shift) % 26);
            else if (c >= 'A' && c <= 'Z') c = (char) ('A' + (c - 'A' + shift) % 26);
            sb.append(c);
        }
        return sb.toString();
    }

    /** Moved from FileCryptoEngine.java:835-858 (SB.md row 23). */
    public static final class XorGuess {
        public int key;
        public int score;
        public byte[] data;
    }

    /** Moved from FileCryptoEngine.java:835-858 (SB.md row 23). */
    public static XorGuess guessSingleByteXor(byte[] data) {
        if (data.length < 6) return null;
        XorGuess best = null;
        for (int key = 1; key < 256; key++) {
            byte[] out = new byte[data.length];
            for (int i = 0; i < data.length; i++) out[i] = (byte) (data[i] ^ key);
            int score = (int) (printableRatio(out) * 80)
                    + FileCryptoRules.defaultInstance.scoreEnglish(new String(out, StandardCharsets.UTF_8));
            if (best == null || score > best.score) {
                best = new XorGuess();
                best.key = key;
                best.score = score;
                best.data = out;
            }
        }
        if (best != null && best.score >= 75 && printableRatio(best.data) > 0.9) return best;
        return null;
    }

    /** Moved from FileCryptoEngine.java:864-897 (SB.md row 25). */
    public static String detectType(byte[] data, String name) {
        if (data == null || data.length < 2) return "Empty/Short";
        if (startsWith(data, 0x50, 0x4B, 0x03, 0x04) || startsWith(data, 0x50, 0x4B, 0x05, 0x06)
                || startsWith(data, 0x50, 0x4B, 0x07, 0x08)) {
            String lower = name == null ? "" : name.toLowerCase(Locale.US);
            return lower.endsWith(".apk") ? "APK (ZIP)" : "ZIP";
        }
        if (startsWith(data, 0x1F, 0x8B)) return "GZIP";
        if (startsWith(data, 'B', 'Z', 'h')) return "BZIP2";
        if (startsWith(data, 0xFD, 0x37, 0x7A, 0x58, 0x5A, 0x00)) return "XZ";
        if (startsWith(data, 0x37, 0x7A, 0xBC, 0xAF, 0x27, 0x1C)) return "7Z";
        if (startsWith(data, 'R', 'a', 'r', '!')) return "RAR";
        if (startsWith(data, 0x04, 0x22, 0x4D, 0x18)) return "LZ4";
        if (startsWith(data, 0x28, 0xB5, 0x2F, 0xFD)) return "ZSTD";
        if (data.length > 262 && new String(data, 257, 5, StandardCharsets.US_ASCII).equals("ustar")) return "TAR";
        if (startsWith(data, '%', 'P', 'D', 'F')) return "PDF";
        if (startsWith(data, 0x89, 'P', 'N', 'G')) return "PNG";
        if (startsWith(data, 0xFF, 0xD8, 0xFF)) return "JPEG";
        if (startsWith(data, 'G', 'I', 'F', '8')) return "GIF";
        if (startsWith(data, 'R', 'I', 'F', 'F') && data.length > 12
                && new String(data, 8, 4, StandardCharsets.US_ASCII).equals("WEBP")) return "WEBP";
        if (startsWith(data, 'B', 'M')) return "BMP";
        if (startsWith(data, 'd', 'e', 'x', '\n')) return "DEX";
        if (startsWith(data, 0x7F, 'E', 'L', 'F')) return "ELF";
        if (startsWith(data, 'S', 'Q', 'L', 'i', 't', 'e', ' ', 'f', 'o', 'r', 'm', 'a', 't')) return "SQLite";
        if (startsWith(data, 0xAC, 0xED)) return "Java Serialized";
        if (startsWith(data, 'S', 'a', 'l', 't', 'e', 'd', '_', '_')) return "AES/OpenSSL (Salted__)";
        String head = new String(data, 0, Math.min(data.length, 64), StandardCharsets.US_ASCII);
        if (head.contains("-----BEGIN ENCRYPTED")
                || (head.contains("-----BEGIN RSA PRIVATE KEY")
                && head.contains("Proc-Type: 4,ENCRYPTED"))) return "Encrypted PEM";
        if (head.contains("-----BEGIN ")) return "PEM";
        return isPlainText(data) ? "Text" : "Binary";
    }

    /** Moved from FileCryptoEngine.java:899-915 (SB.md row 26). */
    public static boolean isZipType(String type) {
        return "ZIP".equals(type) || "APK (ZIP)".equals(type);
    }

    /** Moved from FileCryptoEngine.java:899-915 (SB.md row 26). */
    public static boolean isCompressionType(String type) {
        return "GZIP".equals(type) || "BZIP2".equals(type) || "XZ".equals(type)
                || "7Z".equals(type) || "RAR".equals(type) || "LZ4".equals(type)
                || "ZSTD".equals(type) || "TAR".equals(type);
    }

    /** Moved from FileCryptoEngine.java:899-915 (SB.md row 26). */
    public static boolean isKnownBinaryType(String type) {
        return FileCryptoRules.defaultInstance.isKnownBinaryType(type);
    }

    /** Moved from FileCryptoEngine.java:899-915 (SB.md row 26). */
    public static boolean isKnownBinary(byte[] data) {
        return isKnownBinaryType(detectType(data, ""));
    }

    /** Moved from FileCryptoEngine.java:928-934 (SB.md row 28). */
    private static boolean startsWith(byte[] data, int... values) {
        if (data == null || data.length < values.length) return false;
        for (int i = 0; i < values.length; i++) {
            if ((data[i] & 0xFF) != (values[i] & 0xFF)) return false;
        }
        return true;
    }

    /** Moved from FileCryptoEngine.java:966-984 (SB.md row 30). */
    public static boolean isPlainText(byte[] data) {
        if (data == null || data.length == 0) return false;
        int limit = Math.min(data.length, SAMPLE);
        CharsetDecoder dec = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        try {
            dec.decode(ByteBuffer.wrap(data, 0, limit));
        } catch (CharacterCodingException e) {
            return false;
        }
        int printable = 0;
        for (int i = 0; i < limit; i++) {
            int b = data[i] & 0xFF;
            if (b == 9 || b == 10 || b == 13 || b >= 32) printable++;
        }
        return printable >= limit * 0.92;
    }

    /** Moved from FileCryptoEngine.java:985-994 (SB.md row 31). */
    public static double printableRatio(byte[] data) {
        if (data == null || data.length == 0) return 0;
        int limit = Math.min(data.length, SAMPLE);
        int printable = 0;
        for (int i = 0; i < limit; i++) {
            int b = data[i] & 0xFF;
            if (b == 9 || b == 10 || b == 13 || (b >= 32 && b < 127) || b >= 0xC0) printable++;
        }
        return (double) printable / limit;
    }

    /** Moved from FileCryptoEngine.java:996-999 (SB.md row 32). */
    public static boolean meaningful(byte[] data) {
        if (data == null || data.length == 0) return false;
        return isPlainText(data) || isKnownBinary(data) || isZipType(detectType(data, ""));
    }

    /** Moved from FileCryptoEngine.java:1001-1008 (SB.md row 33). */
    public static String previewText(byte[] data, int max) {
        if (data == null || data.length == 0) return "";
        if (isPlainText(data)) {
            String s = new String(data, StandardCharsets.UTF_8);
            return s.length() > max ? s.substring(0, max) + "\n…" : s;
        }
        return hexDump(data, Math.min(max / 3, 2048));
    }

    /** Moved from FileCryptoEngine.java:1010-1027 (SB.md row 34). */
    public static String hexDump(byte[] data, int maxBytes) {
        if (data == null) return "";
        int n = Math.min(data.length, maxBytes);
        StringBuilder sb = new StringBuilder(n * 4);
        for (int i = 0; i < n; i += 16) {
            sb.append(String.format(Locale.US, "%08x  ", i));
            int end = Math.min(i + 16, n);
            for (int j = i; j < end; j++) sb.append(String.format(Locale.US, "%02x ", data[j] & 0xFF));
            for (int j = end; j < i + 16; j++) sb.append("   ");
            sb.append(" |");
            for (int j = i; j < end; j++) {
                int b = data[j] & 0xFF;
                sb.append(b >= 32 && b < 127 ? (char) b : '.');
            }
            sb.append("|\n");
        }
        if (n < data.length) sb.append("… (").append(data.length - n).append(" additional bytes)");
        return sb.toString();
    }

    /** Moved from FileCryptoEngine.java:1030-1042 (SB.md row 35). */
    public static double entropy(byte[] data) {
        if (data == null || data.length == 0) return 0;
        int n = Math.min(data.length, SAMPLE);
        int[] freq = new int[256];
        for (int i = 0; i < n; i++) freq[data[i] & 0xFF]++;
        double e = 0;
        for (int c : freq) {
            if (c == 0) continue;
            double p = (double) c / n;
            e -= p * (Math.log(p) / Math.log(2));
        }
        return e;
    }
}
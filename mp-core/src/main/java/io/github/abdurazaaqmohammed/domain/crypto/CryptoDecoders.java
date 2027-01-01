package io.github.abdurazaaqmohammed.domain.crypto;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;

public final class CryptoDecoders {

    private CryptoDecoders() {}

    /** Moved from FileCryptoEngine.java:610-636 (SB.md row 16). */
    public static byte[] parseKey(String text) {
        if (text == null) return new byte[0];
        String s = text.trim();
        if (s.isEmpty()) return new byte[0];
        try {
            String lower = s.toLowerCase(Locale.US);
            if (lower.startsWith("hex:")) return hexToBytes(s.substring(4).replaceAll("[\\s:-]", ""));
            if (lower.startsWith("b64:")) return Base64.getDecoder().decode(s.substring(4));
            if (s.matches("(?i)^(?:[0-9a-f]{2}[\\s:-]?)+$")) {
                String hex = s.replaceAll("[\\s:-]", "");
                // 16/24/32-character hex-looking values are usually a text
                // passphrase; use hex: prefix for a raw hex key of that length.
                if (hex.length() % 2 == 0 && hex.length() != 16
                        && hex.length() != 24 && hex.length() != 32) {
                    return hexToBytes(hex);
                }
            }
            // Plain words such as "password" are UTF-8 keys; Base64 needs an
            // explicit b64: prefix or an unmistakable Base64 marker.
            if (s.length() >= 8 && (s.contains("+") || s.contains("/") || s.endsWith("="))) {
                byte[] b = Base64.getDecoder().decode(s.replace('-', '+').replace('_', '/'));
                if (b.length >= 4) return b;
            }
        } catch (Exception ignored) {
        }
        return s.getBytes(StandardCharsets.UTF_8);
    }

    /** Moved from FileCryptoEngine.java:637-732 (SB.md row 17). */
    public static byte[] decodeBase64(byte[] data) {
        String s = new String(data, StandardCharsets.US_ASCII).replaceAll("\\s+", "");
        if (s.isEmpty() || !s.matches("^[A-Za-z0-9+/=_-]+$")) return null;
        try {
            return Base64.getDecoder().decode(s.replace('-', '+').replace('_', '/'));
        } catch (Exception e) {
            try {
                return Base64.getMimeDecoder().decode(s);
            } catch (Exception ignored) {
                return null;
            }
        }
    }

    /** Moved from FileCryptoEngine.java:637-732 (SB.md row 17). */
    public static byte[] decodeHex(byte[] data) {
        String s = new String(data, StandardCharsets.US_ASCII).replaceAll("[\\s:-]", "");
        if (s.isEmpty() || s.length() % 2 != 0 || !s.matches("^[0-9a-fA-F]+$")) return null;
        return hexToBytes(s);
    }

    /** Moved from FileCryptoEngine.java:637-732 (SB.md row 17). */
    public static byte[] decodeBase32(byte[] data) {
        String s = new String(data, StandardCharsets.US_ASCII).replaceAll("\\s+", "").replace("=", "");
        if (s.isEmpty() || !s.matches("^[A-Z2-7]+$")) return null;
        final String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int buffer = 0, bits = 0;
        for (char c : s.toCharArray()) {
            int v = alphabet.indexOf(c);
            if (v < 0) return null;
            buffer = (buffer << 5) | v;
            bits += 5;
            if (bits >= 8) {
                bits -= 8;
                out.write((buffer >> bits) & 0xFF);
            }
        }
        return out.toByteArray();
    }

    /** Moved from FileCryptoEngine.java:637-732 (SB.md row 17). */
    public static byte[] decodeUrl(byte[] data) {
        try {
            String s = new String(data, StandardCharsets.UTF_8);
            if (!s.matches("(?s).*%[0-9a-fA-F]{2}.*")) return null;
            return java.net.URLDecoder.decode(s, "UTF-8").getBytes(StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    /** Moved from FileCryptoEngine.java:637-732 (SB.md row 17). */
    public static byte[] decodeHtml(byte[] data) {
        String s = new String(data, StandardCharsets.UTF_8);
        if (!s.matches("(?s).*&(?:#x?[0-9a-fA-F]+|[a-zA-Z]+);.*")) return null;
        s = s.replace("&quot;", "\"").replace("&apos;", "'").replace("&lt;", "<")
                .replace("&gt;", ">").replace("&amp;", "&").replace("&nbsp;", " ");
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("&#x([0-9a-fA-F]+);|&#([0-9]+);").matcher(s);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            try {
                int code = m.group(1) != null ? Integer.parseInt(m.group(1), 16)
                        : Integer.parseInt(m.group(2));
                m.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(
                        new String(Character.toChars(code))));
            } catch (Exception ignored) {
            }
        }
        m.appendTail(sb);
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** Moved from FileCryptoEngine.java:637-732 (SB.md row 17). */
    public static byte[] decodeUnicode(byte[] data) {
        String s = new String(data, StandardCharsets.UTF_8);
        if (!s.matches("(?s).*\\\\u[0-9a-fA-F]{4}.*")) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\\\u([0-9a-fA-F]{4})").matcher(s);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            m.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(
                    new String(Character.toChars(Integer.parseInt(m.group(1), 16)))));
        }
        m.appendTail(sb);
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** Moved from FileCryptoEngine.java:637-732 (SB.md row 17). */
    public static String rot13(byte[] data) {
        String s = new String(data, StandardCharsets.UTF_8);
        StringBuilder sb = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            if (c >= 'a' && c <= 'm') c += 13;
            else if (c >= 'A' && c <= 'M') c += 13;
            else if (c >= 'n' && c <= 'z') c -= 13;
            else if (c >= 'N' && c <= 'Z') c -= 13;
            sb.append(c);
        }
        return sb.toString();
    }

    /** Moved from FileCryptoEngine.java:733-740 (SB.md row 18). */
    public static byte[] hexToBytes(String hex) {
        byte[] out = new byte[hex.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }
}
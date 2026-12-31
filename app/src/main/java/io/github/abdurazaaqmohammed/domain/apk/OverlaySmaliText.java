package io.github.abdurazaaqmohammed.domain.apk;

import java.nio.charset.StandardCharsets;

/**
 * Smali text helpers.
 * Moved verbatim from feature/apk/OverlayInjectorUtil.java:333-346 (SE-1a row 6),
 * :348-365 (row 7), :367-368 + :481-494 (row 12; B64_ALPHABET moves with its
 * only consumer encodeBase64NoWrap), :496-499 (SE-1b-i row 13),
 * :501-508 (row 14), :510-513 (row 15), :515-536 (row 16),
 * :538-549 (row 17), :551-579 (row 18).
 */
public class OverlaySmaliText {

    public static String shorten(String smali) {
        String[] lines = smali.split("\n", -1);
        StringBuilder sb = new StringBuilder();
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.startsWith("const-string") && line.length() > 220) {
                sb.append(line.substring(0, 200)).append("...<")
                        .append(line.length() - 200).append(" more chars>\n");
            } else {
                sb.append(line).append('\n');
            }
        }
        return sb.toString();
    }

    public static String escapeSmali(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"') sb.append("\\\"");
            else if (c == '\\') sb.append("\\\\");
            else if (c == '\n') sb.append("\\n");
            else if (c == '\r') sb.append("\\r");
            else if (c == '\t') sb.append("\\t");
            else if (c == '\b') sb.append("\\b");
            else if (c == '\f') sb.append("\\f");
            else if (c < 0x20 || c > 0x7E) {
                sb.append(String.format("\\u%04x", (int) c));
            } else sb.append(c);
        }
        return sb.toString();
    }

    private static final char[] B64_ALPHABET =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray();

    public static String encodeBase64NoWrap(byte[] data) {
        if (data == null || data.length == 0) return "";
        StringBuilder out = new StringBuilder(((data.length + 2) / 3) * 4);
        for (int i = 0; i < data.length; i += 3) {
            int b0 = data[i] & 0xFF;
            int b1 = (i + 1 < data.length) ? (data[i + 1] & 0xFF) : -1;
            int b2 = (i + 2 < data.length) ? (data[i + 2] & 0xFF) : -1;
            out.append(B64_ALPHABET[b0 >>> 2]);
            out.append(B64_ALPHABET[((b0 & 0x03) << 4) | (b1 >= 0 ? (b1 >>> 4) : 0)]);
            out.append(b1 >= 0 ? B64_ALPHABET[((b1 & 0x0F) << 2) | (b2 >= 0 ? (b2 >>> 6) : 0)] : '=');
            out.append(b2 >= 0 ? B64_ALPHABET[b2 & 0x3F] : '=');
        }
        return out.toString();
    }

    // SE-1b-i rows 13-18. Moved verbatim from OverlayInjectorUtil.java:496-579.
    // Same-class calls (encodeBase64NoWrap, escapeSmali) unqualified; ProtectSpec
    // qualifies to OverlayProtect.ProtectSpec (SE-1a home).

    public static String b64(String text) {
        if (text == null) text = "";
        return encodeBase64NoWrap(text.getBytes(StandardCharsets.UTF_8));
    }

    public static String xorB64(String raw, int key) {
        if (raw == null) raw = "";
        byte[] bytes = raw.getBytes(StandardCharsets.UTF_8);
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) (bytes[i] ^ key);
        }
        return encodeBase64NoWrap(bytes);
    }

    public static String stripMpSource(String smali) {
        if (smali == null) return null;
        return smali.replaceFirst("(?m)^\\.source\\s+\"mp[^\"]*\"\\r?\\n", "");
    }

    public static String decodeHelperMethodSmali(OverlayProtect.ProtectSpec ps) {
        return ".method public static " + ps.decodeMethod + "(Ljava/lang/String;I)Ljava/lang/String;\n"
                + "    .locals 4\n"
                + "    const/4 v0, 0x0\n"
                + "    invoke-static {p0, v0}, Landroid/util/Base64;->decode(Ljava/lang/String;I)[B\n"
                + "    move-result-object v0\n"
                + "    array-length v1, v0\n"
                + "    const/4 v2, 0x0\n"
                + "    :mp_dec_loop\n"
                + "    if-ge v2, v1, :mp_dec_done\n"
                + "    aget-byte v3, v0, v2\n"
                + "    xor-int/2addr v3, p1\n"
                + "    int-to-byte v3, v3\n"
                + "    aput-byte v3, v0, v2\n"
                + "    add-int/lit8 v2, v2, 0x1\n"
                + "    goto :mp_dec_loop\n"
                + "    :mp_dec_done\n"
                + "    new-instance v1, Ljava/lang/String;\n"
                + "    invoke-direct {v1, v0}, Ljava/lang/String;-><init>([B)V\n"
                + "    return-object v1\n"
                + ".end method\n";
    }

    public static String loadStringSmali(OverlayProtect.ProtectSpec ps, String raw, int reg, int tmpReg) {
        if (ps == null) {
            return "    const-string v" + reg + ", \"" + escapeSmali(raw) + "\"\n";
        }
        int key = ps.nextKey();
        String enc = xorB64(raw, key);
        return "    const-string v" + reg + ", \"" + enc + "\"\n"
                + "    const/16 v" + tmpReg + ", 0x" + Integer.toHexString(key) + "\n"
                + "    invoke-static {v" + reg + ", v" + tmpReg + "}, " + ps.helperClassDesc + "->"
                + ps.decodeMethod + "(Ljava/lang/String;I)Ljava/lang/String;\n"
                + "    move-result-object v" + reg + "\n";
    }

    public static String loadTextSmali(String raw, boolean base64, boolean html, int textReg, int tmpReg) {
        return loadTextSmali(raw, base64, html, textReg, tmpReg, null);
    }

    public static String loadTextSmali(String raw, boolean base64, boolean html, int textReg, int tmpReg, OverlayProtect.ProtectSpec ps) {
        StringBuilder sb = new StringBuilder();
        if (ps != null) {
            sb.append(loadStringSmali(ps, raw == null ? "" : raw, textReg, tmpReg));
        } else if (base64) {
            String content = b64(raw);
            sb.append("    const-string v").append(textReg).append(", \"").append(content).append("\"\n");
            sb.append("    const/4 v").append(tmpReg).append(", 0x0\n");
            sb.append("    invoke-static {v").append(textReg).append(", v").append(tmpReg)
                    .append("}, Landroid/util/Base64;->decode(Ljava/lang/String;I)[B\n");
            sb.append("    move-result-object v").append(textReg).append("\n");
            sb.append("    new-instance v").append(tmpReg).append(", Ljava/lang/String;\n");
            sb.append("    invoke-direct {v").append(tmpReg).append(", v").append(textReg)
                    .append("}, Ljava/lang/String;-><init>([B)V\n");
            sb.append("    move-object v").append(textReg).append(", v").append(tmpReg).append("\n");
        } else {
            sb.append("    const-string v").append(textReg).append(", \"").append(escapeSmali(raw)).append("\"\n");
        }
        if (html) {
            sb.append("    invoke-static {v").append(textReg)
                    .append("}, Landroid/text/Html;->fromHtml(Ljava/lang/String;)Landroid/text/Spanned;\n");
            sb.append("    move-result-object v").append(textReg).append("\n");
        }
        return sb.toString();
    }
}
package io.github.abdurazaaqmohammed.re.strings;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure-Java, zero-dependency multi-encoding binary string scanner & classifier.
 *
 * <p>Combines three proven open-source techniques:
 * <ul>
 *   <li><b>Rizin-style</b> strict multi-encoding state machine ({@code utf8},
 *       {@code utf16le}, {@code ascii}) rejecting invalid continuation bytes,
 *       overlong UTF-8 sequences, and unpaired UTF-16 surrogates.</li>
 *   <li><b>FLOSS-inspired</b> static ARM64 stack-string recovery for
 *       {@code movz}/{@code movk} + {@code strb}/{@code strh}/{@code str}
 *       sequences writing immediate bytes onto {@code [sp, #imm]}.</li>
 *   <li><b>StringSifter-inspired</b> lightweight feature scoring & tagging
 *       (URL, API/secret hint, file path, Dart URI, Unicode, symbol) with
 *       no Python/ML runtime dependency.</li>
 * </ul></p>
 */
public final class MultiEncodingStringScanner {

    public static final String ENC_ASCII = "ascii";
    public static final String ENC_UTF8 = "utf8";
    public static final String ENC_UTF16LE = "utf16le";
    public static final String ENC_STACK = "stack";

    public static final String TAG_URL = "url";
    public static final String TAG_PATH = "path";
    public static final String TAG_DART_URI = "dart_uri";
    public static final String TAG_KEY = "key";
    public static final String TAG_UNICODE = "unicode";
    public static final String TAG_SYMBOL = "symbol";
    public static final String TAG_TEXT = "text";

    public static final class Hit {
        public final String text;
        public final long fileOffset;
        public final long va;
        public final boolean hasVa;
        public final int byteLength;
        public final String section;
        public final String encoding;
        public final String tag;
        public final int score;

        public Hit(String text, long fileOffset, long va, boolean hasVa,
                   int byteLength, String section, String encoding,
                   String tag, int score) {
            this.text = text;
            this.fileOffset = fileOffset;
            this.va = va;
            this.hasVa = hasVa;
            this.byteLength = byteLength;
            this.section = section;
            this.encoding = encoding;
            this.tag = tag;
            this.score = score;
        }
    }

    private MultiEncodingStringScanner() {}

    /**
     * Streams a section via {@link FileChannel} in 64 KB chunks and extracts
     * validated UTF-8/ASCII and UTF-16LE strings with false-positive filtering.
     */
    public static List<Hit> scanSection(FileChannel channel, long secOffset, long secVaddr,
                                        long secSize, String sectionName,
                                        int minLen, int maxCount, long maxBytes) throws IOException {
        List<Hit> out = new ArrayList<>();
        if (secSize <= 0 || maxCount <= 0) return out;
        long scanLen = Math.min(secSize, maxBytes);
        byte[] data = new byte[(int) Math.min(scanLen, 64 * 1024)];
        ByteBuffer bb = ByteBuffer.wrap(data);
        long pos = 0;

        while (pos < scanLen && out.size() < maxCount) {
            int toRead = (int) Math.min(data.length, scanLen - pos);
            bb.clear();
            bb.limit(toRead);
            int read = channel.read(bb, secOffset + pos);
            if (read <= 0) break;

            scanUtf8Chunk(data, read, secOffset + pos, secVaddr, pos, sectionName, minLen, maxCount, out);
            if (out.size() < maxCount) {
                scanUtf16LeChunk(data, read, secOffset + pos, secVaddr, pos, sectionName, minLen, maxCount, out);
            }
            pos += read;
        }
        return out;
    }

    /** Scans an in-memory byte array for validated UTF-8/ASCII and UTF-16LE strings. */
    public static List<Hit> scanBytes(byte[] data, long baseOffset, long baseVaddr,
                                      String sectionName, int minLen, int maxCount) {
        List<Hit> out = new ArrayList<>();
        if (data == null || data.length == 0 || maxCount <= 0) return out;
        scanUtf8Chunk(data, data.length, baseOffset, baseVaddr, 0L, sectionName, minLen, maxCount, out);
        if (out.size() < maxCount) {
            scanUtf16LeChunk(data, data.length, baseOffset, baseVaddr, 0L, sectionName, minLen, maxCount, out);
        }
        return out;
    }

    /**
     * Strictly decodes UTF-8 (ASCII + valid multi-byte, rejecting overlongs and
     * UTF-16 surrogates) and emits printable runs meeting {@code minLen}.
     */
    private static void scanUtf8Chunk(byte[] buf, int len, long fileBase, long secVaddr,
                                      long secRelPos, String sectionName,
                                      int minLen, int maxCount, List<Hit> out) {
        int i = 0;
        while (i < len && out.size() < maxCount) {
            int start = i;
            int codePoints = 0;
            boolean hasNonAscii = false;
            StringBuilder sb = null;

            while (i < len) {
                int b = buf[i] & 0xFF;
                if (b >= 0x20 && b <= 0x7E) {
                    if (sb != null) sb.append((char) b);
                    i++;
                    codePoints++;
                } else if (b == '\t' || b == '\n' || b == '\r') {
                    // Only allow control whitespace inside an already-started readable run
                    if (codePoints == 0) break;
                    if (sb != null) sb.append((char) b);
                    i++;
                    codePoints++;
                } else if (b >= 0xC2 && b <= 0xF4) {
                    int cpLen = utf8SeqLen(buf, i, len);
                    if (cpLen <= 0) break;
                    int cp = decodeUtf8CodePoint(buf, i, cpLen);
                    if (!isPrintableCodePoint(cp)) break;
                    if (sb == null) {
                        sb = new StringBuilder(Math.max(16, (i - start) + 8));
                        for (int k = start; k < i; k++) sb.append((char) (buf[k] & 0xFF));
                    }
                    sb.appendCodePoint(cp);
                    hasNonAscii = true;
                    i += cpLen;
                    codePoints++;
                } else {
                    break;
                }
            }

            if (codePoints >= minLen) {
                int byteLen = i - start;
                String text = (sb != null) ? sb.toString() : new String(buf, start, byteLen, StandardCharsets.US_ASCII);
                if (!isLikelyFalsePositive(text)) {
                    boolean hasVa = secVaddr > 0;
                    long va = hasVa ? (secVaddr + secRelPos + start) : -1L;
                    String enc = hasNonAscii ? ENC_UTF8 : ENC_ASCII;
                    int score = scoreString(text, hasVa, false);
                    String tag = classifyTag(text);
                    out.add(new Hit(text, fileBase + start, va, hasVa, byteLen, sectionName, enc, tag, score));
                }
            } else if (i == start) {
                i++;
            }
        }
    }

    /**
     * Scans for little-endian UTF-16 strings (BMP printable + valid surrogate pairs).
     * Rejects accidental ASCII byte pairs by requiring high-byte consistency.
     */
    private static void scanUtf16LeChunk(byte[] buf, int len, long fileBase, long secVaddr,
                                         long secRelPos, String sectionName,
                                         int minLen, int maxCount, List<Hit> out) {
        int need = Math.max(4, minLen);
        for (int align = 0; align <= 1 && out.size() < maxCount; align++) {
            int i = align;
            while (i + 1 < len && out.size() < maxCount) {
                int start = i;
                int units = 0;
                int asciiCount = 0;
                int scriptUnits = 0;
                Character.UnicodeScript activeScript = null;
                StringBuilder sb = null;

                while (i + 1 < len) {
                    int lo = buf[i] & 0xFF;
                    int hi = buf[i + 1] & 0xFF;
                    int ch = lo | (hi << 8);
                    if (ch >= 0x20 && ch <= 0x7E) {
                        if (sb == null) sb = new StringBuilder(16);
                        sb.append((char) ch);
                        asciiCount++;
                        units++;
                        i += 2;
                    } else if (ch >= 0xD800 && ch <= 0xDBFF && i + 3 < len) {
                        int low = (buf[i + 2] & 0xFF) | ((buf[i + 3] & 0xFF) << 8);
                        if (low >= 0xDC00 && low <= 0xDFFF) {
                            int cp = Character.toCodePoint((char) ch, (char) low);
                            Character.UnicodeScript sc = Character.UnicodeScript.of(cp);
                            if (activeScript == null || activeScript == sc) {
                                activeScript = sc;
                                if (sb == null) sb = new StringBuilder(16);
                                sb.append((char) ch).append((char) low);
                                scriptUnits++;
                                units++;
                                i += 4;
                                continue;
                            }
                        }
                        break;
                    } else if (ch >= 0x00A0 && ch < 0xD800 && ch != 0xFFFD && isPrintableCodePoint(ch)
                            && !(lo >= 0x20 && lo <= 0x7E && hi >= 0x20 && hi <= 0x7E)) {
                        // Only accept non-ASCII BMP units belonging to a coherent Unicode script run
                        // (eliminates random instruction/pointer pairs while preserving Bengali/Arabic/etc.).
                        Character.UnicodeScript sc = Character.UnicodeScript.of(ch);
                        if (sc == Character.UnicodeScript.HAN) {
                            // Random varint/opcode byte pairs (0x80..0x9F high bytes) collide densely with CJK;
                            // real Dart TwoByteString CJK literals are decoded directly by DartClusterParser.
                            break;
                        }
                        if (sc == Character.UnicodeScript.UNKNOWN
                                || sc == Character.UnicodeScript.COMMON
                                || sc == Character.UnicodeScript.INHERITED) {
                            if (units == 0) break;
                            // Allow common punctuation/diacritics inside an already-active real string
                            if (sb == null) sb = new StringBuilder(16);
                            sb.append((char) ch);
                            units++;
                            i += 2;
                            continue;
                        }
                        if (activeScript == null || activeScript == sc) {
                            activeScript = sc;
                            if (sb == null) sb = new StringBuilder(16);
                            sb.append((char) ch);
                            scriptUnits++;
                            units++;
                            i += 2;
                            continue;
                        }
                        break;
                    } else {
                        break;
                    }
                }

                boolean valid = units >= need && (asciiCount == units
                        || (asciiCount >= 2 && scriptUnits >= 1)
                        || scriptUnits >= Math.max(4, need));
                if (valid) {
                    String text = sb.toString();
                    if (!isLikelyFalsePositive(text)) {
                        int byteLen = i - start;
                        boolean hasVa = secVaddr > 0;
                        long va = hasVa ? (secVaddr + secRelPos + start) : -1L;
                        out.add(new Hit(text, fileBase + start, va, hasVa, byteLen, sectionName,
                                ENC_UTF16LE, classifyTag(text), scoreString(text, hasVa, false)));
                    }
                } else if (i == start) {
                    i += 2;
                }
            }
        }
    }

    /**
     * Pure-static ARM64 stack-string recovery (FLOSS-inspired):
     * tracks {@code movz}/{@code movk} immediate loads into GPRs and
     * {@code strb}/{@code strh}/{@code str} writes into {@code [sp, #imm]}.
     */
    public static List<Hit> recoverArm64StackStrings(List<String> asmLines, List<Long> addrs,
                                                     String sectionName, int minLen) {
        List<Hit> out = new ArrayList<>();
        if (asmLines == null || addrs == null || asmLines.size() != addrs.size()) return out;

        Map<String, Long> regs = new HashMap<>();
        Map<Integer, Byte> stackBytes = new HashMap<>();
        long firstAddr = -1L;

        for (int idx = 0; idx < asmLines.size(); idx++) {
            String raw = asmLines.get(idx);
            if (raw == null) continue;
            String line = raw.trim().toLowerCase(Locale.ROOT).replace('\t', ' ');
            long pc = addrs.get(idx);

            if (line.startsWith("movz ") || line.startsWith("mov ")) {
                String[] parts = line.split("[,\\s]+");
                if (parts.length >= 3) {
                    String rd = normReg(parts[1]);
                    Long imm = parseImm(parts[2]);
                    if (imm != null) {
                        int lsl = parseShift(line);
                        regs.put(rd, imm << lsl);
                    } else if ("wzr".equals(parts[2]) || "xzr".equals(parts[2])) {
                        regs.put(rd, 0L);
                    }
                }
            } else if (line.startsWith("movk ")) {
                String[] parts = line.split("[,\\s]+");
                if (parts.length >= 3) {
                    String rd = normReg(parts[1]);
                    Long imm = parseImm(parts[2]);
                    if (imm != null && regs.containsKey(rd)) {
                        int lsl = parseShift(line);
                        long mask = ~(0xFFFFL << lsl);
                        regs.put(rd, (regs.get(rd) & mask) | ((imm & 0xFFFFL) << lsl));
                    }
                }
            } else if (line.startsWith("strb ") || line.startsWith("strh ") || line.startsWith("str ")) {
                int lb = line.indexOf("[sp");
                int rb = line.indexOf(']', lb >= 0 ? lb : 0);
                if (lb >= 0 && rb > lb) {
                    String[] head = line.substring(0, lb).trim().split("[,\\s]+");
                    if (head.length >= 2) {
                        String rt = normReg(head[1]);
                        Long val = regs.get(rt);
                        if (val != null) {
                            String inside = line.substring(lb + 3, rb).trim();
                            int spOff = 0;
                            if (inside.startsWith(",")) {
                                Long parsed = parseImm(inside.substring(1).trim());
                                if (parsed == null) continue;
                                spOff = parsed.intValue();
                            }
                            if (firstAddr < 0) firstAddr = pc;
                            int width = line.startsWith("strb ") ? 1
                                    : line.startsWith("strh ") ? 2
                                    : head[1].startsWith("x") ? 8 : 4;
                            for (int b = 0; b < width; b++) {
                                stackBytes.put(spOff + b, (byte) ((val >>> (b * 8)) & 0xFF));
                            }
                        }
                    }
                }
            } else if (line.startsWith("bl ") || line.startsWith("blr ") || line.startsWith("ret")) {
                flushStackBytes(stackBytes, firstAddr, sectionName, minLen, out);
                stackBytes.clear();
                firstAddr = -1L;
                regs.clear();
            }
        }
        flushStackBytes(stackBytes, firstAddr, sectionName, minLen, out);
        return out;
    }

    private static void flushStackBytes(Map<Integer, Byte> stackBytes, long firstAddr,
                                        String sectionName, int minLen, List<Hit> out) {
        if (stackBytes.size() < minLen) return;
        int minOff = Integer.MAX_VALUE;
        int maxOff = Integer.MIN_VALUE;
        for (Integer k : stackBytes.keySet()) {
            if (k < minOff) minOff = k;
            if (k > maxOff) maxOff = k;
        }
        StringBuilder sb = new StringBuilder();
        int runStart = -1;
        for (int off = minOff; off <= maxOff + 1; off++) {
            Byte b = stackBytes.get(off);
            int u = b != null ? (b & 0xFF) : 0;
            if (u >= 0x20 && u <= 0x7E) {
                if (runStart < 0) runStart = off;
                sb.append((char) u);
            } else {
                if (sb.length() >= minLen) {
                    String text = sb.toString();
                    if (!isLikelyFalsePositive(text)) {
                        out.add(new Hit(text, firstAddr, firstAddr, firstAddr >= 0, text.length(),
                                sectionName, ENC_STACK, classifyTag(text), scoreString(text, firstAddr >= 0, true)));
                    }
                }
                sb.setLength(0);
                runStart = -1;
            }
        }
    }

    /** Lightweight StringSifter-inspired semantic tagger. */
    public static String classifyTag(String s) {
        if (s == null || s.isEmpty()) return TAG_TEXT;
        String lower = s.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://")
                || lower.startsWith("ws://") || lower.startsWith("wss://")
                || lower.contains("://")) {
            return TAG_URL;
        }
        if (lower.startsWith("package:") || lower.startsWith("dart:")) {
            return TAG_DART_URI;
        }
        if (lower.contains("bearer ") || lower.contains("api_key") || lower.contains("apikey")
                || lower.contains("secret") || lower.contains("authorization")
                || lower.contains("token") || lower.contains("private key")) {
            return TAG_KEY;
        }
        if (s.startsWith("/") && s.length() >= 4 && !s.contains("  ")) {
            return TAG_PATH;
        }
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) > 0x7E) return TAG_UNICODE;
        }
        if (s.indexOf(' ') < 0 && (s.startsWith("_") || s.contains("::") || s.contains("@"))) {
            return TAG_SYMBOL;
        }
        return TAG_TEXT;
    }

    /** Lightweight StringSifter-inspired relevance score (0..100). */
    public static int scoreString(String s, boolean hasPoolOrVa, boolean isStack) {
        if (s == null || s.isEmpty()) return 0;
        int score = 10;
        if (hasPoolOrVa) score += 10;
        if (isStack) score += 25;
        String tag = classifyTag(s);
        switch (tag) {
            case TAG_URL: score += 45; break;
            case TAG_KEY: score += 45; break;
            case TAG_DART_URI: score += 25; break;
            case TAG_PATH: score += 20; break;
            case TAG_UNICODE: score += 15; break;
            default: break;
        }
        int len = s.length();
        if (len >= 8 && len <= 120) score += 10;
        double ent = shannonEntropy(s);
        if (ent >= 2.5 && ent <= 5.2) score += 10;
        else if (ent < 1.5) score -= 15;
        return Math.max(0, Math.min(100, score));
    }

    /** Rejects degenerate padding/repetition runs common in raw binary scans. */
    public static boolean isLikelyFalsePositive(String s) {
        int n = s.length();
        if (n == 0) return true;
        if (n >= 6) {
            int sameCount = 1;
            char first = s.charAt(0);
            for (int i = 1; i < n; i++) {
                if (s.charAt(i) == first) sameCount++;
            }
            if (sameCount == n) return true; // "AAAAAA" / "------"
        }
        return false;
    }

    private static double shannonEntropy(String s) {
        int n = s.length();
        if (n == 0) return 0.0;
        Map<Character, Integer> freq = new HashMap<>();
        for (int i = 0; i < n; i++) {
            freq.merge(s.charAt(i), 1, Integer::sum);
        }
        double h = 0.0;
        for (int c : freq.values()) {
            double p = (double) c / n;
            h -= p * (Math.log(p) / Math.log(2.0));
        }
        return h;
    }

    private static int utf8SeqLen(byte[] buf, int i, int len) {
        int b0 = buf[i] & 0xFF;
        if (b0 >= 0xC2 && b0 <= 0xDF) {
            if (i + 1 >= len || !isCont(buf[i + 1])) return -1;
            return 2;
        }
        if (b0 >= 0xE0 && b0 <= 0xEF) {
            if (i + 2 >= len || !isCont(buf[i + 1]) || !isCont(buf[i + 2])) return -1;
            int b1 = buf[i + 1] & 0xFF;
            if (b0 == 0xE0 && b1 < 0xA0) return -1; // overlong
            if (b0 == 0xED && b1 >= 0xA0) return -1; // UTF-16 surrogate
            return 3;
        }
        if (b0 >= 0xF0 && b0 <= 0xF4) {
            if (i + 3 >= len || !isCont(buf[i + 1]) || !isCont(buf[i + 2]) || !isCont(buf[i + 3])) return -1;
            int b1 = buf[i + 1] & 0xFF;
            if (b0 == 0xF0 && b1 < 0x90) return -1; // overlong
            if (b0 == 0xF4 && b1 >= 0x90) return -1; // > U+10FFFF
            return 4;
        }
        return -1;
    }

    private static int decodeUtf8CodePoint(byte[] buf, int i, int cpLen) {
        int b0 = buf[i] & 0xFF;
        if (cpLen == 2) return ((b0 & 0x1F) << 6) | (buf[i + 1] & 0x3F);
        if (cpLen == 3) return ((b0 & 0x0F) << 12) | ((buf[i + 1] & 0x3F) << 6) | (buf[i + 2] & 0x3F);
        return ((b0 & 0x07) << 18) | ((buf[i + 1] & 0x3F) << 12)
                | ((buf[i + 2] & 0x3F) << 6) | (buf[i + 3] & 0x3F);
    }

    private static boolean isCont(byte b) {
        return (b & 0xC0) == 0x80;
    }

    private static boolean isPrintableCodePoint(int cp) {
        if (cp < 0x20 || (cp >= 0x7F && cp < 0xA0)) return false;
        if (cp >= 0xD800 && cp <= 0xDFFF) return false;
        if (cp > 0x10FFFF) return false;
        return Character.isDefined(cp);
    }

    private static String normReg(String r) {
        if (r.startsWith("w") && r.length() >= 2 && Character.isDigit(r.charAt(1))) {
            return "x" + r.substring(1);
        }
        return r;
    }

    private static Long parseImm(String token) {
        String t = token.replace("#", "").replace(",", "").trim();
        try {
            if (t.startsWith("0x")) return Long.parseLong(t.substring(2), 16);
            if (t.startsWith("-0x")) return -Long.parseLong(t.substring(3), 16);
            return Long.parseLong(t, 10);
        } catch (Exception e) {
            return null;
        }
    }

    private static int parseShift(String line) {
        int idx = line.indexOf("lsl #");
        if (idx < 0) return 0;
        String rest = line.substring(idx + 5).trim().split("[,\\s]+")[0];
        try {
            return Integer.parseInt(rest);
        } catch (Exception e) {
            return 0;
        }
    }
}

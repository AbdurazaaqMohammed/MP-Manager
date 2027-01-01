package io.github.abdurazaaqmohammed.domain.reader.epub;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * MOBI/AZW3 record plumbing: PalmDB record access, trailing-data trimming,
 * PalmDOC and Huff/CDIC decompression, and KF8 FDST flow recombination.
 * Moved verbatim from feature/reader/TextBookEngine.java:1158-1197,1338-1398
 * and nested classes HuffCdicReader (:1199-1336) and Kf8Rewriter (:1400-1669).
 * parseMobi itself stays in the origin engine: it calls feature
 * ReaderMetadata.mobiResolvedTitle and tests pin TextBookEngine.MobiBook.
 */
public final class MobiDocument {

    private MobiDocument() {}

    // Moved verbatim from TextBookEngine.java:1158-1163 (public for origin parseMobi callers).
    public static byte[] recordBytes(byte[] data, int[] offsets, int record) {
        int start = offsets[record];
        int end = offsets[record + 1];
        if (start < 0 || end < start || end > data.length) return null;
        return java.util.Arrays.copyOfRange(data, start, end);
    }

    // Moved verbatim from TextBookEngine.java:1165-1167.
    public static int u16(byte[] data, int offset) {
        return ((data[offset] & 0xFF) << 8) | (data[offset + 1] & 0xFF);
    }

    // Moved verbatim from TextBookEngine.java:1169-1172.
    public static long u32(byte[] data, int offset) {
        return ((long) (data[offset] & 0xFF) << 24) | ((long) (data[offset + 1] & 0xFF) << 16)
                | ((long) (data[offset + 2] & 0xFF) << 8) | (data[offset + 3] & 0xFF);
    }

    // Moved verbatim from TextBookEngine.java:1174-1186.
    public static byte[] trimTrailingDataEntries(byte[] data, int trailers, boolean multibyte) {
        byte[] result = data;
        for (int i = 0; i < trailers; i++) {
            int num = trailingEntrySize(result);
            if (num <= 0 || num > result.length) break;
            result = java.util.Arrays.copyOf(result, result.length - num);
        }
        if (multibyte && result.length > 0) {
            int num = (result[result.length - 1] & 3) + 1;
            if (num <= result.length) result = java.util.Arrays.copyOf(result, result.length - num);
        }
        return result;
    }

    // Moved verbatim from TextBookEngine.java:1188-1197.
    public static int trailingEntrySize(byte[] data) {
        int num = 0;
        int from = Math.max(0, data.length - 4);
        for (int i = from; i < data.length; i++) {
            int v = data[i] & 0xFF;
            if ((v & 0x80) != 0) num = 0;
            num = (num << 7) | (v & 0x7F);
        }
        return num;
    }

    /** PalmDOC LZ77 decompression. */
    // Moved verbatim from TextBookEngine.java:1338-1367.
    public static byte[] palmdocDecompress(byte[] data) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(data.length * 2);
        int i = 0;
        while (i < data.length) {
            int c = data[i++] & 0xFF;
            if (c >= 1 && c <= 8) {
                int n = Math.min(c, data.length - i);
                out.write(data, i, n);
                i += n;
            } else if (c <= 0x7F) {
                out.write(c);
            } else if (c <= 0xBF) {
                if (i >= data.length) break;
                // PalmDOC pair: 14-bit distance in the high bits, 3-bit length (+3) low.
                int pair = ((c & 0x3F) << 8) | (data[i++] & 0xFF);
                int distance = (pair >> 3) & 0x3FFF;
                int length = (pair & 7) + 3;
                for (int k = 0; k < length; k++) {
                    byte[] history = out.toByteArray();
                    int from = history.length - distance;
                    out.write(from < 0 ? ' ' : history[from]);
                }
            } else {
                out.write(' ');
                out.write(c ^ 0x80);
            }
        }
        return out.toByteArray();
    }

    // Moved verbatim from TextBookEngine.java:1369-1377.
    public static int[] offsetsOf(byte[] data) {
        int recordCount = u16(data, 76);
        int[] offsets = new int[recordCount + 1];
        for (int i = 0; i < recordCount; i++) {
            offsets[i] = (int) u32(data, 78 + i * 8);
        }
        offsets[recordCount] = data.length;
        return offsets;
    }

    // Moved verbatim from TextBookEngine.java:1379-1381.
    public static int rec0Of(byte[] data) {
        return (int) u32(data, 78);
    }

    /** KindleUnpack fromBase32: positional base-32, digits then A=10..V=31. */
    // Moved verbatim from TextBookEngine.java:1383-1398.
    public static int fromBase32(String token) {
        if (token == null || token.isEmpty()) return -1;
        long value = 0;
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            int digit;
            if (c >= '0' && c <= '9') digit = c - '0';
            else if (c >= 'A' && c <= 'V') digit = c - 'A' + 10;
            else if (c >= 'a' && c <= 'v') digit = c - 'a' + 10;
            else return -1;
            value = value * 32 + digit;
            if (value > Integer.MAX_VALUE) return -1;
        }
        return (int) value;
    }

    /**
     * Huff/CDIC decoder (the MOBI compression used by Huff-compressed books
     * and KF8 text sections). Port of the calibre/KindleUnpack algorithm:
     * a HUFF record supplies code-length tables, CDIC records supply the
     * phrase dictionary; dictionary entries flagged not-ready are decoded
     * recursively and memoized.
     * Moved verbatim from TextBookEngine.java:1199-1336 (loadHuff/loadCdic/
     * unpack widened to public for the origin parseMobi caller and JVM tests).
     */
    public static final class HuffCdicReader {
        private static final int MAX_DEPTH = 32;

        private final int[] dict1Codelen = new int[256];
        private final boolean[] dict1Term = new boolean[256];
        private final long[] dict1Maxcode = new long[256];
        private final long[] mincode = new long[33];
        private final long[] maxcode = new long[33];
        private final List<byte[]> dictionary = new ArrayList<>();
        private final List<Boolean> dictionaryReady = new ArrayList<>();
        private final List<Boolean> dictionaryBusy = new ArrayList<>();

        public void loadHuff(byte[] huff) throws IOException {
            if (huff == null || huff.length < 16 || !startsWith(huff, "HUFF\u0000\u0000\u0000\u0018")) {
                throw new IOException("Invalid HUFF header");
            }
            long off1 = u32(huff, 8);
            long off2 = u32(huff, 12);
            if (off1 < 0 || off1 + 256L * 4 > huff.length || off2 < 0 || off2 + 64L * 4 > huff.length) {
                throw new IOException("HUFF table out of bounds");
            }
            for (int i = 0; i < 256; i++) {
                long v = u32(huff, (int) off1 + i * 4);
                int codelen = (int) (v & 0x1F);
                if (codelen == 0) throw new IOException("Invalid HUFF code length");
                dict1Codelen[i] = codelen;
                dict1Term[i] = (v & 0x80) != 0;
                long rawMax = v >> 8;
                dict1Maxcode[i] = ((rawMax + 1) << (32 - codelen)) - 1;
            }
            for (int codelen = 1; codelen <= 32; codelen++) {
                long minRaw = u32(huff, (int) off2 + (codelen - 1) * 8);
                long maxRaw = u32(huff, (int) off2 + (codelen - 1) * 8 + 4);
                mincode[codelen] = minRaw << (32 - codelen);
                maxcode[codelen] = ((maxRaw + 1) << (32 - codelen)) - 1;
            }
        }

        public void loadCdic(byte[] cdic) throws IOException {
            if (cdic == null || cdic.length < 16 || !startsWith(cdic, "CDIC\u0000\u0000\u0000\u0010")) {
                throw new IOException("Invalid CDIC header");
            }
            long phrases = u32(cdic, 8);
            long bits = u32(cdic, 12);
            long capacity = bits >= 31 ? Long.MAX_VALUE : (1L << bits);
            long want = Math.min(capacity, phrases - dictionary.size());
            if (want <= 0) return;
            if (16 + want * 2 > cdic.length) throw new IOException("CDIC table out of bounds");
            for (long i = 0; i < want; i++) {
                int tableAt = 16 + (int) i * 2;
                int off = u16(cdic, tableAt);
                int entryAt = 16 + off;
                if (entryAt + 2 > cdic.length) throw new IOException("CDIC entry out of bounds");
                int blen = u16(cdic, entryAt);
                int length = blen & 0x7FFF;
                if (entryAt + 2 + length > cdic.length) throw new IOException("CDIC slice out of bounds");
                byte[] slice = java.util.Arrays.copyOfRange(cdic, entryAt + 2, entryAt + 2 + length);
                dictionary.add(slice);
                dictionaryReady.add((blen & 0x8000) != 0);
                dictionaryBusy.add(false);
            }
        }

        public byte[] unpack(byte[] data) throws IOException {
            return unpack(data, 0);
        }

        private byte[] unpack(byte[] data, int depth) throws IOException {
            if (depth > MAX_DEPTH) throw new IOException("Huff/CDIC recursion too deep");
            byte[] padded = java.util.Arrays.copyOf(data, data.length + 8);
            long bitsLeft = (long) data.length * 8;
            int pos = 0;
            long x = u64be(padded, pos);
            int n = 32;
            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(32, data.length * 2));
            while (true) {
                if (n <= 0) {
                    pos += 4;
                    if (pos + 8 > padded.length) throw new IOException("Huff/CDIC stream truncated");
                    x = u64be(padded, pos);
                    n += 32;
                }
                long code = (x >>> n) & 0xFFFFFFFFL;
                int top = (int) (code >>> 24);
                int codelen = dict1Codelen[top];
                long max = dict1Maxcode[top];
                if (!dict1Term[top]) {
                    while (codelen <= 32 && code < mincode[codelen]) codelen++;
                    if (codelen > 32) throw new IOException("Invalid Huff/CDIC code length");
                    max = maxcode[codelen];
                }
                if (codelen <= 0 || codelen > 32) throw new IOException("Invalid Huff/CDIC code length");
                n -= codelen;
                bitsLeft -= codelen;
                if (bitsLeft < 0) break;
                long index = (max - code) >>> (32 - codelen);
                if (index < 0 || index >= dictionary.size()) {
                    throw new IOException("Huff/CDIC dictionary index out of range");
                }
                int r = (int) index;
                byte[] slice = dictionary.get(r);
                if (!dictionaryReady.get(r)) {
                    if (dictionaryBusy.get(r)) throw new IOException("Huff/CDIC dictionary cycle");
                    dictionaryBusy.set(r, true);
                    try {
                        slice = unpack(slice, depth + 1);
                    } finally {
                        dictionaryBusy.set(r, false);
                    }
                    dictionary.set(r, slice);
                    dictionaryReady.set(r, true);
                }
                out.write(slice, 0, slice.length);
            }
            return out.toByteArray();
        }

        private static boolean startsWith(byte[] data, String prefix) {
            if (data.length < prefix.length()) return false;
            for (int i = 0; i < prefix.length(); i++) {
                if (data[i] != (byte) prefix.charAt(i)) return false;
            }
            return true;
        }

        private static long u64be(byte[] data, int offset) {
            long value = 0;
            for (int i = 0; i < 8; i++) value = (value << 8) | (data[offset + i] & 0xFFL);
            return value;
        }
    }

    /**
     * KF8 FDST recombination, following KindleUnpack's model in simplified
     * form: flow 0 is the main document stream; later flows are CSS or SVG
     * resources referenced as kindle:flow:NNNN (base-32 flow index).
     * CSS flows are inlined into style elements where a link referenced
     * them; SVG flows with raster image references are inlined as markup
     * (external refs do not load inside SVG-as-image), self-contained SVG
     * flows become session files; kindle:embed:NNNN raster references
     * (1-based image index) are rewritten to extracted image records.
     * Any validation failure returns null so the caller keeps the plain
     * concatenated stream.
     * Moved verbatim from TextBookEngine.java:1400-1669 (constructor and
     * recombine widened to public for the origin loadMobi caller and JVM
     * tests; recordBytes/u32/fromBase32 resolve to the MobiDocument statics).
     */
    public static final class Kf8Rewriter {
        private static final String TRANSPARENT_GIF =
                "data:image/gif;base64,R0lGODlhAQABAAAAADs=";
        private static final java.util.regex.Pattern LINK_FLOW = java.util.regex.Pattern.compile(
                "(?i)<link\\b[^>]*href\\s*=\\s*[\"']kindle:flow:([0-9A-Za-z]+)(?:\\?[^\"']*)?[\"'][^>]*>");
        private static final java.util.regex.Pattern IMG_FLOW_TAG = java.util.regex.Pattern.compile(
                "(?i)<img\\b[^>]*kindle:flow:([0-9A-Za-z]+)[^>]*>");
        private static final java.util.regex.Pattern SRC_FLOW = java.util.regex.Pattern.compile(
                "(?i)(src|xlink:href)\\s*=\\s*([\"'])kindle:flow:([0-9A-Za-z]+)(?:\\?[^\"']*)?\\2");
        private static final java.util.regex.Pattern SRC_EMBED = java.util.regex.Pattern.compile(
                "(?i)(src|xlink:href)\\s*=\\s*([\"'])kindle:embed:([0-9A-Za-z]+)(?:\\?[^\"']*)?\\2");
        private static final java.util.regex.Pattern URL_EMBED = java.util.regex.Pattern.compile(
                "(?i)url\\(\\s*([\"']?)kindle:embed:([0-9A-Za-z]+)(?:\\?[^)\"']*)?\\1\\s*\\)");
        private static final java.util.regex.Pattern URL_FLOW = java.util.regex.Pattern.compile(
                "(?i)url\\(\\s*([\"']?)kindle:flow:([0-9A-Za-z]+)(?:\\?[^)\"']*)?\\1\\s*\\)");

        private final byte[] data;
        private final int[] offsets;
        private final int rec0;
        private final byte[] stream;
        private final String charsetName;
        private final Map<Integer, String> imageCache = new HashMap<>();

        public Kf8Rewriter(byte[] data, int[] offsets, int rec0, byte[] stream, String charsetName) {
            this.data = data;
            this.offsets = offsets;
            this.rec0 = rec0;
            this.stream = stream;
            this.charsetName = charsetName == null ? "UTF-8" : charsetName;
        }

        public byte[] recombine(File sessionDir) throws Exception {
            List<int[]> flows = parseFdstFlows();
            if (flows == null || flows.size() < 2) return null;
            String main = decode(stream, flows.get(0)[0], flows.get(0)[1] - flows.get(0)[0]);
            Map<Integer, String> cssByFlow = new HashMap<>();
            Map<Integer, String> svgFileByFlow = new HashMap<>();
            Map<Integer, String> svgInlineByFlow = new HashMap<>();
            for (int j = 1; j < flows.size(); j++) {
                int[] range = flows.get(j);
                String content = decode(stream, range[0], range[1] - range[0]);
                if (containsIgnoreCase(content, "<svg")) {
                    String rewritten = rewriteEmbedRefs(content, sessionDir);
                    if (containsIgnoreCase(rewritten, "<image")) {
                        // Raster refs do not load inside SVG-as-image; inline markup.
                        int svgStart = indexOfIgnoreCase(rewritten, "<svg");
                        svgInlineByFlow.put(j, svgStart > 0 ? rewritten.substring(svgStart) : rewritten);
                    } else {
                        File file = writeSessionFile(sessionDir, "flow-" + j + ".svg",
                                rewritten.getBytes(StandardCharsets.UTF_8));
                        if (file != null) svgFileByFlow.put(j, file.getName());
                    }
                } else {
                    cssByFlow.put(j, content);
                }
            }
            main = replaceLinkFlowRefs(main, cssByFlow);
            main = replaceImgFlowTags(main, svgInlineByFlow);
            main = replaceSrcFlowRefs(main, cssByFlow, svgFileByFlow, svgInlineByFlow, sessionDir);
            main = rewriteEmbedRefs(main, sessionDir);
            main = replaceUrlFlowRefs(main, cssByFlow, svgFileByFlow, sessionDir);
            return main.getBytes(java.nio.charset.Charset.forName(charsetName));
        }

        private List<int[]> parseFdstFlows() {
            if (rec0 < 0 || rec0 + 0xC8 > data.length) return null;
            long fdstIndex = u32(data, rec0 + 0xC0);
            long fdstCount = u32(data, rec0 + 0xC4);
            if (fdstIndex == 0xFFFFFFFFL || fdstIndex < 0 || fdstIndex >= offsets.length - 1
                    || fdstCount < 2 || fdstCount > 256) {
                return null;
            }
            byte[] fdst = recordBytes(data, offsets, (int) fdstIndex);
            if (fdst == null || fdst.length < 12) return null;
            if (!(fdst[0] == 'F' && fdst[1] == 'D' && fdst[2] == 'S' && fdst[3] == 'T')) {
                return null;
            }
            int count = (int) fdstCount;
            if (12 + count * 8 > fdst.length) return null;
            List<int[]> flows = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                long start = u32(fdst, 12 + i * 8);
                long end = u32(fdst, 12 + i * 8 + 4);
                if (start < 0 || end < start || end > stream.length) return null;
                if (i > 0 && start < flows.get(i - 1)[1]) return null;
                flows.add(new int[]{(int) start, (int) end});
            }
            if (flows.get(0)[0] != 0) return null;
            return flows;
        }

        private String replaceLinkFlowRefs(String html, Map<Integer, String> cssByFlow) {
            java.util.regex.Matcher matcher = LINK_FLOW.matcher(html);
            StringBuffer out = new StringBuffer();
            while (matcher.find()) {
                int num = fromBase32(matcher.group(1));
                String css = num >= 0 ? cssByFlow.get(num) : null;
                String replacement = css == null ? "" : "<style>\n"
                        + css.replace("</style", "<\\/style") + "\n</style>";
                matcher.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(replacement));
            }
            matcher.appendTail(out);
            return out.toString();
        }

        private String replaceImgFlowTags(String html, Map<Integer, String> svgInlineByFlow) {
            java.util.regex.Matcher matcher = IMG_FLOW_TAG.matcher(html);
            StringBuffer out = new StringBuffer();
            while (matcher.find()) {
                int num = fromBase32(matcher.group(1));
                String svg = num >= 0 ? svgInlineByFlow.get(num) : null;
                if (svg == null) continue; // handled by the generic src pass below
                matcher.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(svg));
            }
            matcher.appendTail(out);
            return out.toString();
        }

        private String replaceSrcFlowRefs(String html, Map<Integer, String> cssByFlow,
                                          Map<Integer, String> svgFileByFlow,
                                          Map<Integer, String> svgInlineByFlow,
                                          File sessionDir) throws Exception {
            java.util.regex.Matcher matcher = SRC_FLOW.matcher(html);
            StringBuffer out = new StringBuffer();
            while (matcher.find()) {
                int num = fromBase32(matcher.group(3));
                String replacement = null;
                if (num >= 0 && svgFileByFlow.containsKey(num)) {
                    replacement = svgFileByFlow.get(num);
                } else if (num >= 0 && cssByFlow.containsKey(num)) {
                    File file = writeSessionFile(sessionDir, "flow-" + num + ".css",
                            cssByFlow.get(num).getBytes(java.nio.charset.Charset.forName(charsetName)));
                    replacement = file == null ? TRANSPARENT_GIF : file.getName();
                }
                if (replacement == null) replacement = TRANSPARENT_GIF;
                String text = matcher.group(1) + "=" + matcher.group(2) + replacement + matcher.group(2);
                matcher.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(text));
            }
            matcher.appendTail(out);
            return out.toString();
        }

        private String replaceUrlFlowRefs(String html, Map<Integer, String> cssByFlow,
                                          Map<Integer, String> svgFileByFlow,
                                          File sessionDir) throws Exception {
            java.util.regex.Matcher matcher = URL_FLOW.matcher(html);
            StringBuffer out = new StringBuffer();
            while (matcher.find()) {
                int num = fromBase32(matcher.group(2));
                String replacement = null;
                if (num >= 0 && svgFileByFlow.containsKey(num)) {
                    replacement = svgFileByFlow.get(num);
                } else if (num >= 0 && cssByFlow.containsKey(num)) {
                    File file = writeSessionFile(sessionDir, "flow-" + num + ".css",
                            cssByFlow.get(num).getBytes(java.nio.charset.Charset.forName(charsetName)));
                    replacement = file == null ? TRANSPARENT_GIF : file.getName();
                }
                if (replacement == null) replacement = TRANSPARENT_GIF;
                matcher.appendReplacement(out,
                        java.util.regex.Matcher.quoteReplacement("url(\"" + replacement + "\")"));
            }
            matcher.appendTail(out);
            return out.toString();
        }

        private String rewriteEmbedRefs(String html, File sessionDir) throws Exception {
            java.util.regex.Matcher srcMatcher = SRC_EMBED.matcher(html);
            StringBuffer srcOut = new StringBuffer();
            while (srcMatcher.find()) {
                int num = fromBase32(srcMatcher.group(3));
                String file = num > 0 ? extractImageFile(num, sessionDir) : null;
                String replacement = file == null ? TRANSPARENT_GIF : file;
                String text = srcMatcher.group(1) + "=" + srcMatcher.group(2)
                        + replacement + srcMatcher.group(2);
                srcMatcher.appendReplacement(srcOut,
                        java.util.regex.Matcher.quoteReplacement(text));
            }
            srcMatcher.appendTail(srcOut);
            java.util.regex.Matcher urlMatcher = URL_EMBED.matcher(srcOut.toString());
            StringBuffer urlOut = new StringBuffer();
            while (urlMatcher.find()) {
                int num = fromBase32(urlMatcher.group(2));
                String file = num > 0 ? extractImageFile(num, sessionDir) : null;
                String replacement = file == null ? TRANSPARENT_GIF : file;
                urlMatcher.appendReplacement(urlOut,
                        java.util.regex.Matcher.quoteReplacement("url(\"" + replacement + "\")"));
            }
            urlMatcher.appendTail(urlOut);
            return urlOut.toString();
        }

        /** Extracts image record (1-based embed index) to the session dir. */
        private String extractImageFile(int imageNumber, File sessionDir) throws Exception {
            String cached = imageCache.get(imageNumber);
            if (cached != null) return cached;
            if (rec0 + 0x70 > data.length) return null;
            long firstResc = u32(data, rec0 + 0x6C);
            if (firstResc == 0xFFFFFFFFL || firstResc < 0) return null;
            long recordIndex = firstResc + imageNumber - 1L;
            if (recordIndex < 0 || recordIndex >= offsets.length - 1) return null;
            byte[] image = recordBytes(data, offsets, (int) recordIndex);
            if (image == null || image.length < 4) return null;
            String ext = imageExtension(image);
            if (ext == null) return null;
            String name = "img-" + imageNumber + "." + ext;
            File file = writeSessionFile(sessionDir, name, image);
            if (file == null) return null;
            imageCache.put(imageNumber, name);
            return name;
        }

        private File writeSessionFile(File dir, String name, byte[] bytes) throws Exception {
            if (dir == null) return null;
            if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) return null;
            File out = new File(dir, name);
            if (!out.isFile()) {
                try (OutputStream os = new FileOutputStream(out)) {
                    os.write(bytes);
                }
            }
            return out;
        }

        private String decode(byte[] bytes, int offset, int length) {
            return new String(bytes, offset, length,
                    java.nio.charset.Charset.forName(charsetName));
        }

        private static String imageExtension(byte[] bytes) {
            if (bytes.length >= 4 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8) {
                return "jpg";
            }
            if (bytes.length >= 4 && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 'P'
                    && bytes[2] == 'N' && bytes[3] == 'G') {
                return "png";
            }
            if (bytes.length >= 4 && bytes[0] == 'G' && bytes[1] == 'I' && bytes[2] == 'F') {
                return "gif";
            }
            if (bytes.length >= 12 && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F'
                    && bytes[3] == 'F' && bytes[8] == 'W' && bytes[9] == 'E') {
                return "webp";
            }
            if (bytes.length >= 2 && bytes[0] == 'B' && bytes[1] == 'M') {
                return "bmp";
            }
            return null;
        }

        private static boolean containsIgnoreCase(String text, String needle) {
            return indexOfIgnoreCase(text, needle) >= 0;
        }

        private static int indexOfIgnoreCase(String text, String needle) {
            return text.toLowerCase(java.util.Locale.ROOT)
                    .indexOf(needle.toLowerCase(java.util.Locale.ROOT));
        }
    }
}

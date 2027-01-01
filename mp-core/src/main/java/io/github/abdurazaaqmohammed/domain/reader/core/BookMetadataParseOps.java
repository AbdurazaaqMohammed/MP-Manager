package io.github.abdurazaaqmohammed.domain.reader.core;

import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.InflaterInputStream;

/** Static parse helpers for {@link BookMetadataParser}, moved verbatim. */
public final class BookMetadataParseOps {

    private static final long PDF_INFLATED_CAP = 4L * 1024 * 1024;

    private BookMetadataParseOps() {
    }

    public static String decodePdfHex(String hex) {
        if (hex.length() < 2 || (hex.length() % 2) != 0) return null;
        byte[] bytes = new byte[hex.length() / 2];
        for (int i = 0; i < bytes.length; i++) {
            int hi = Character.digit(hex.charAt(i * 2), 16);
            int lo = Character.digit(hex.charAt(i * 2 + 1), 16);
            if (hi < 0 || lo < 0) return null;
            bytes[i] = (byte) ((hi << 4) | lo);
        }
        if (bytes.length >= 2 && (bytes[0] & 0xFF) == 0xFE && (bytes[1] & 0xFF) == 0xFF) {
            String decoded = new String(bytes, StandardCharsets.UTF_16BE);
            return decoded.startsWith("\uFEFF") ? decoded.substring(1) : decoded;
        }
        return new String(bytes, StandardCharsets.ISO_8859_1);
    }

    /** Moved from ReaderMetadata.java:353-367 (xmpValue). */
    public static String xmpValue(String xml, String element) {
        String open = "<" + element;
        int at = xml.indexOf(open);
        if (at < 0) return null;
        int li = xml.indexOf("<rdf:li", at);
        if (li < 0) return null;
        int gt = xml.indexOf('>', li);
        if (gt < 0) return null;
        int close = xml.indexOf("</rdf:li>", gt);
        if (close < 0) return null;
        String value = xml.substring(gt + 1, close).trim();
        return value.isEmpty() ? null : value
                .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&apos;", "'");
    }

    /** Moved from ReaderMetadata.java:369-398 (inflatePdfStreams) with constants :39-40, row 10. */
    public static String inflatePdfStreams(byte[] head) {
        StringBuilder out = new StringBuilder();
        int from = 0;
        long budget = PDF_INFLATED_CAP;
        while (budget > 0) {
            int streamAt = indexOf(head, "stream", from);
            if (streamAt < 0) break;
            int dataAt = streamAt + 6;
            if (dataAt < head.length && head[dataAt] == '\r') dataAt++;
            if (dataAt < head.length && head[dataAt] == '\n') dataAt++;
            int endAt = indexOf(head, "endstream", dataAt);
            if (endAt < 0) break;
            try (InflaterInputStream inflater = new InflaterInputStream(
                    new ByteArrayInputStream(head, dataAt, endAt - dataAt))) {
                byte[] buffer = new byte[8192];
                int read;
                long pageBudget = Math.min(budget, 512 * 1024);
                long total = 0;
                while (total < pageBudget && (read = inflater.read(buffer)) > 0) {
                    total += read;
                    out.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
                }
                budget -= total;
            } catch (Exception ignored) {
                // Not a FlateDecode stream; skip it.
            }
            from = endAt + 9;
        }
        return out.length() == 0 ? null : out.toString();
    }

    /** Moved from ReaderMetadata.java:400-410 (indexOf). */
    private static int indexOf(byte[] data, String needle, int from) {
        byte[] pattern = needle.getBytes(StandardCharsets.ISO_8859_1);
        outer:
        for (int i = Math.max(0, from); i + pattern.length <= data.length; i++) {
            for (int j = 0; j < pattern.length; j++) {
                if (data[i + j] != pattern[j]) continue outer;
            }
            return i;
        }
        return -1;
    }

    /** Moved from ReaderMetadata.java:241-246 (local); row 21. */
    public static String local(XmlPullParser parser) {
        String name = parser.getName();
        if (name == null) return "";
        int colon = name.indexOf(':');
        return colon >= 0 ? name.substring(colon + 1) : name;
    }

    /** Moved from ReaderMetadata.java:248-253 (localAttr); row 22. */
    public static String localAttr(XmlPullParser parser, int index) {
        String name = parser.getAttributeName(index);
        if (name == null) return "";
        int colon = name.indexOf(':');
        return colon >= 0 ? name.substring(colon + 1) : name;
    }

    /** Moved from ReaderMetadata.java:634-637. */
    public static long u32(byte[] data, int offset) {
        return ((long) (data[offset] & 0xFF) << 24) | ((long) (data[offset + 1] & 0xFF) << 16)
                | ((data[offset + 2] & 0xFF) << 8) | (data[offset + 3] & 0xFF);
    }
}

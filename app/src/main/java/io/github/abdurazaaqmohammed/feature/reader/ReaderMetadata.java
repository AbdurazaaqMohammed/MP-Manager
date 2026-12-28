package io.github.abdurazaaqmohammed.feature.reader;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.zip.InflaterInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;

/**
 * Lightweight per-format book metadata for the library list: title, author,
 * series and unit count. Extraction is bounded and never throws; a failure
 * falls back to the file name as the title.
 */
public final class ReaderMetadata {

    public static final class BookInfo {
        public String path = "";
        public String title = "";
        public String author = "";
        public String series = "";
        public float seriesIndex = 0f;
        public ReaderFormat format;
        public long size = 0L;
        public long modified = 0L;
        public int unitCount = 0;
    }

    private static final long PDF_SCAN_BYTES = 2L * 1024 * 1024;
    private static final long PDF_INFLATED_CAP = 4L * 1024 * 1024;

    private ReaderMetadata() {}

    public static BookInfo extract(File file) {
        BookInfo info = new BookInfo();
        info.path = file.getAbsolutePath();
        info.size = file.length();
        info.modified = file.lastModified();
        info.title = ReaderEngine.stripExtension(file.getName());
        info.format = ReaderFormat.detect(file);
        if (info.format == null) return info;
        try {
            switch (info.format) {
                case EPUB: fromEpub(file, info); break;
                case FB2: fromFb2(file, info); break;
                case PDF: fromPdf(file, info); break;
                case MOBI: fromMobi(file, info); break;
                case DOCX: fromDocx(file, info); break;
                case ODT: fromOdt(file, info); break;
                default: break;
            }
        } catch (Exception ignored) {
            // Metadata is chrome; keep the filename fallback.
        }
        if (info.title == null || info.title.isEmpty()) {
            info.title = ReaderEngine.stripExtension(file.getName());
        }
        return info;
    }

    // ---- EPUB: container -> OPF metadata + spine count ----

    private static void fromEpub(File file, BookInfo info) throws Exception {
        ZipFile zip = new ZipFile(file);
        try {
            String opfPath = readEpubOpfPath(zip);
            if (opfPath == null) return;
            byte[] opf = readZipEntry(zip, opfPath, 4L * 1024 * 1024);
            if (opf == null) return;
            XmlPullParser parser = xmlParser(new ByteArrayInputStream(opf));
            boolean inMetadata = false;
            boolean inSpine = false;
            StringBuilder text = new StringBuilder();
            String capture = null;
            String creatorRole = null;
            String firstCreator = null;
            int spineRefs = 0;
            int event;
            while ((event = parser.next()) != XmlPullParser.END_DOCUMENT) {
                String name = local(parser);
                if (event == XmlPullParser.START_TAG) {
                    if (name.equals("metadata")) inMetadata = true;
                    else if (name.equals("spine")) inSpine = true;
                    else if (name.equals("itemref") && inSpine) spineRefs++;
                    else if (inMetadata && name.equals("title")) capture = "title";
                    else if (inMetadata && name.equals("creator")) {
                        capture = "creator";
                        creatorRole = parser.getAttributeValue(null, "role");
                        if (creatorRole == null) {
                            for (int i = 0; i < parser.getAttributeCount(); i++) {
                                if (localAttr(parser, i).equals("role")) {
                                    creatorRole = parser.getAttributeValue(i);
                                }
                            }
                        }
                    } else if (inMetadata && name.equals("meta")) {
                        String metaName = parser.getAttributeValue(null, "name");
                        String content = parser.getAttributeValue(null, "content");
                        if (content != null) {
                            if ("calibre:series".equals(metaName)) info.series = content.trim();
                            else if ("calibre:series_index".equals(metaName)) {
                                try {
                                    info.seriesIndex = Float.parseFloat(content.trim());
                                } catch (NumberFormatException ignored) {
                                }
                            }
                        }
                        capture = null;
                    }
                    if (capture != null) text.setLength(0);
                } else if (event == XmlPullParser.TEXT) {
                    if (capture != null && parser.getText() != null) text.append(parser.getText());
                } else if (event == XmlPullParser.END_TAG) {
                    if (name.equals("metadata")) inMetadata = false;
                    else if (name.equals("spine")) inSpine = false;
                    else if (capture != null && name.equals(capture)) {
                        String value = text.toString().trim();
                        if (capture.equals("title")) {
                            if (info.title == null || info.title.isEmpty()
                                    || info.title.equals(ReaderEngine.stripExtension(file.getName()))) {
                                if (!value.isEmpty()) info.title = value;
                            }
                        } else if (capture.equals("creator") && !value.isEmpty()) {
                            if (firstCreator == null) firstCreator = value;
                            if ("aut".equals(creatorRole)) info.author = value;
                        }
                        capture = null;
                    }
                }
            }
            if ((info.author == null || info.author.isEmpty()) && firstCreator != null) {
                info.author = firstCreator;
            }
            info.unitCount = spineRefs;
        } finally {
            zip.close();
        }
    }

    private static String readEpubOpfPath(ZipFile zip) throws Exception {
        byte[] container = readZipEntry(zip, "META-INF/container.xml", 256 * 1024);
        if (container == null) return null;
        XmlPullParser parser = xmlParser(new ByteArrayInputStream(container));
        int event;
        while ((event = parser.next()) != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && "rootfile".equals(local(parser))) {
                String fullPath = parser.getAttributeValue(null, "full-path");
                if (fullPath != null && !fullPath.isEmpty()) return fullPath;
            }
        }
        return null;
    }

    // ---- FB2: title-info only (stop at first body) ----

    private static void fromFb2(File file, BookInfo info) throws Exception {
        byte[] raw = null;
        boolean zipped = ReaderFormat.extensionOf(file.getName()).equals("zip")
                || TextBookEngine.isZipFileHead(file);
        if (zipped) {
            try (ZipFile zip = new ZipFile(file)) {
                String entryName = null;
                java.util.Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    if (!entry.isDirectory()
                            && entry.getName().toLowerCase(Locale.ROOT).endsWith(".fb2")) {
                        entryName = entry.getName();
                        break;
                    }
                }
                if (entryName == null) return;
                try (InputStream in = zip.getInputStream(zip.getEntry(entryName))) {
                    raw = TextBookEngine.readUpToBytes(in, 512 * 1024);
                }
            }
        } else {
            try (InputStream in = new FileInputStream(file)) {
                raw = TextBookEngine.readUpToBytes(in, 512 * 1024);
            }
        }
        if (raw == null || raw.length == 0) return;
        String xml = TextBookEngine.sanitizeFb2Xml(TextBookEngine.decodeFb2Xml(raw));
        try {
            XmlPullParserFactory factory = XmlPullParserFactory.newInstance();
            factory.setNamespaceAware(true);
            XmlPullParser parser = factory.newPullParser();
            try {
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false);
            } catch (Exception ignored) {
            }
            parser.setInput(new StringReader(xml));
            boolean inTitleInfo = false;
            boolean inAuthor = false;
            StringBuilder text = new StringBuilder();
            StringBuilder firstName = new StringBuilder();
            StringBuilder lastName = new StringBuilder();
            StringBuilder nickname = new StringBuilder();
            String capture = null;
            int event;
            while ((event = parser.next()) != XmlPullParser.END_DOCUMENT) {
                String name = local(parser);
                if (event == XmlPullParser.START_TAG) {
                    if (name.equals("body")) break;
                    if (name.equals("title-info")) inTitleInfo = true;
                    else if (inTitleInfo && name.equals("book-title")) capture = "book-title";
                    else if (inTitleInfo && name.equals("sequence")) {
                        String seqName = parser.getAttributeValue(null, "name");
                        if (seqName != null && info.series.isEmpty()) info.series = seqName.trim();
                        String seqNumber = parser.getAttributeValue(null, "number");
                        if (seqNumber != null && info.seriesIndex == 0f) {
                            try {
                                info.seriesIndex = Float.parseFloat(seqNumber.trim());
                            } catch (NumberFormatException ignored) {
                            }
                        }
                    } else if (inTitleInfo && name.equals("author")) {
                        inAuthor = true;
                        firstName.setLength(0);
                        lastName.setLength(0);
                        nickname.setLength(0);
                    } else if (inAuthor && name.equals("first-name")) capture = "first-name";
                    else if (inAuthor && name.equals("last-name")) capture = "last-name";
                    else if (inAuthor && name.equals("nickname")) capture = "nickname";
                    if (capture != null) text.setLength(0);
                } else if (event == XmlPullParser.TEXT) {
                    if (capture != null && parser.getText() != null) text.append(parser.getText());
                } else if (event == XmlPullParser.END_TAG) {
                    if (name.equals("title-info")) inTitleInfo = false;
                    else if (name.equals("author") && inAuthor) {
                        inAuthor = false;
                        String author = (firstName.toString().trim() + " "
                                + lastName.toString().trim()).trim();
                        if (author.isEmpty()) author = nickname.toString().trim();
                        if (!author.isEmpty() && info.author.isEmpty()) info.author = author;
                        capture = null;
                    } else if (capture != null && name.equals(capture)) {
                        String value = text.toString().trim();
                        if (capture.equals("book-title") && !value.isEmpty()) info.title = value;
                        else if (capture.equals("first-name")) firstName.append(value);
                        else if (capture.equals("last-name")) lastName.append(value);
                        else if (capture.equals("nickname")) nickname.append(value);
                        capture = null;
                    }
                }
            }
        } catch (Exception ignored) {
            String[] fallback = TextBookEngine.extractFb2MetaLenient(xml);
            if ((info.title.isEmpty() || info.title.equals(ReaderEngine.stripExtension(file.getName())))
                    && !fallback[0].isEmpty()) {
                info.title = fallback[0];
            }
            if (info.author.isEmpty() && !fallback[1].isEmpty()) {
                info.author = fallback[1];
            }
        }
    }

    // ---- PDF: info dict literals + XMP in (inflated) streams ----

    private static void fromPdf(File file, BookInfo info) throws Exception {
        byte[] head;
        try (InputStream in = new FileInputStream(file)) {
            head = readUpTo(in, PDF_SCAN_BYTES);
        }
        String raw = new String(head, StandardCharsets.ISO_8859_1);
        String title = pdfStringValue(raw, "/Title");
        String author = pdfStringValue(raw, "/Author");
        // XMP metadata may live in a FlateDecode stream; try inflating streams.
        String inflated = inflatePdfStreams(head);
        if (inflated != null) {
            String xmpTitle = xmpValue(inflated, "dc:title");
            if (xmpTitle != null && !xmpTitle.isEmpty()) title = xmpTitle;
            String xmpAuthor = xmpValue(inflated, "dc:creator");
            if (xmpAuthor != null && !xmpAuthor.isEmpty()) author = xmpAuthor;
        }
        if (title != null && !title.isEmpty()) info.title = title;
        if (author != null && !author.isEmpty()) info.author = author;
    }

    /** First /Key (literal) or /Key <hex> value in raw PDF text, decoded best-effort. */
    static String pdfStringValue(String raw, String key) {
        int from = 0;
        while (true) {
            int at = raw.indexOf(key, from);
            if (at < 0) return null;
            int i = at + key.length();
            while (i < raw.length() && Character.isWhitespace(raw.charAt(i))) i++;
            if (i < raw.length() && raw.charAt(i) == '(') {
                StringBuilder out = new StringBuilder();
                int depth = 1;
                i++;
                while (i < raw.length() && depth > 0) {
                    char c = raw.charAt(i++);
                    if (c == '\\' && i < raw.length()) {
                        char escaped = raw.charAt(i++);
                        if (escaped == 'n') out.append('\n');
                        else if (escaped == 'r') out.append('\r');
                        else if (escaped == 't') out.append('\t');
                        else out.append(escaped);
                    } else if (c == '(') {
                        depth++;
                        out.append(c);
                    } else if (c == ')') {
                        depth--;
                        if (depth > 0) out.append(c);
                    } else {
                        out.append(c);
                    }
                }
                String value = out.toString().trim();
                return value.isEmpty() ? null : value;
            }
            if (i < raw.length() && raw.charAt(i) == '<' && i + 1 < raw.length()
                    && raw.charAt(i + 1) != '<') {
                int end = raw.indexOf('>', i);
                if (end > i) {
                    String hex = raw.substring(i + 1, end).replaceAll("\\s", "");
                    String value = decodePdfHex(hex);
                    if (value != null && !value.trim().isEmpty()) return value.trim();
                }
            }
            from = at + key.length();
        }
    }

    private static String decodePdfHex(String hex) {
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

    private static String xmpValue(String xml, String element) {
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

    private static String inflatePdfStreams(byte[] head) {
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

    // ---- MOBI: PalmDB name + EXTH author/title + PalmDOC text record count ----

    private static void fromMobi(File file, BookInfo info) throws Exception {
        byte[] data;
        try (InputStream in = new FileInputStream(file)) {
            data = readUpTo(in, 256 * 1024);
        }
        if (data.length < 86) return;
        int recordCount = ((data[76] & 0xFF) << 8) | (data[77] & 0xFF);
        if (recordCount < 1) return;
        int rec0 = ((data[78] & 0xFF) << 24) | ((data[79] & 0xFF) << 16)
                | ((data[80] & 0xFF) << 8) | (data[81] & 0xFF);
        if (rec0 < 0 || rec0 + 16 > data.length) return;
        info.unitCount = ((data[rec0 + 8] & 0xFF) << 8) | (data[rec0 + 9] & 0xFF);
        // PalmDB name is the fallback title (already the filename fallback slot).
        int nameEnd = 0;
        while (nameEnd < 60 && data[nameEnd] != 0) nameEnd++;
        String palmName = new String(data, 0, nameEnd, StandardCharsets.ISO_8859_1).trim();
        // MOBI header length at rec0+0x14; EXTH follows the MOBI header.
        if (rec0 + 0x18 > data.length) return;
        long headerLength = u32(data, rec0 + 0x14);
        long exthAt = (long) rec0 + 16 + headerLength;
        if (exthAt < 0 || exthAt + 12 > data.length) {
            if (!palmName.isEmpty()) info.title = palmName;
            return;
        }
        int at = (int) exthAt;
        if (!(data[at] == 'E' && data[at + 1] == 'X' && data[at + 2] == 'T' && data[at + 3] == 'H')) {
            if (!palmName.isEmpty()) info.title = palmName;
            return;
        }
        long exthLength = u32(data, at + 4);
        long count = u32(data, at + 8);
        int pos = at + 12;
        int end = (int) Math.min(data.length, at + Math.max(12, exthLength));
        String encoding = mobiCharset(data, rec0);
        for (long i = 0; i < count && pos + 8 <= end; i++) {
            long type = u32(data, pos);
            long length = u32(data, pos + 4);
            if (length < 8 || pos + length > end + 8) break;
            int dataStart = pos + 8;
            int dataEnd = (int) Math.min(end, pos + length);
            if (dataEnd > dataStart) {
                String value = new String(data, dataStart, dataEnd - dataStart,
                        StandardCharsets.ISO_8859_1).trim();
                // Re-decode with the book encoding when it is UTF-8.
                if ("UTF-8".equals(encoding)) {
                    value = new String(data, dataStart, dataEnd - dataStart,
                            StandardCharsets.UTF_8).trim();
                }
                if (type == 100 && info.author.isEmpty()) info.author = value;
                else if (type == 503 && !value.isEmpty()) info.title = value;
            }
            pos += (int) length;
        }
        // Title priority after EXTH 503: MOBI header title field, then PalmDB name.
        if (info.title == null || info.title.isEmpty()
                || info.title.equals(ReaderEngine.stripExtension(file.getName()))) {
            String headerTitle = mobiHeaderTitle(data, rec0, encoding);
            if (headerTitle != null && !headerTitle.isEmpty()) info.title = headerTitle;
            else if (!palmName.isEmpty()) info.title = palmName;
        }
    }

    private static String mobiHeaderTitle(byte[] data, int rec0, String charset) {
        if (rec0 + 0x5C > data.length) return null;
        long offset = u32(data, rec0 + 0x54);
        long length = u32(data, rec0 + 0x58);
        if (offset <= 0 || length <= 0 || offset + length > data.length - rec0) return null;
        try {
            return decodeMobiBytes(data, rec0 + (int) offset, (int) length, charset).trim();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * MOBI title resolution shared with TextBookEngine: EXTH updated title
     * (503), then the MOBI header title field, then the PalmDB name.
     */
    static String mobiResolvedTitle(byte[] data, int rec0, String charsetName, String palmName) {
        String fromExth = null;
        if (rec0 + 0x18 <= data.length) {
            long headerLength = u32(data, rec0 + 0x14);
            long exthAt = (long) rec0 + 16 + headerLength;
            if (exthAt >= 0 && exthAt + 12 <= data.length
                    && data[(int) exthAt] == 'E' && data[(int) exthAt + 1] == 'X'
                    && data[(int) exthAt + 2] == 'T' && data[(int) exthAt + 3] == 'H') {
                long exthLength = u32(data, (int) exthAt + 4);
                long count = u32(data, (int) exthAt + 8);
                int pos = (int) exthAt + 12;
                int end = (int) Math.min(data.length, exthAt + Math.max(12, exthLength));
                for (long i = 0; i < count && pos + 8 <= end; i++) {
                    long type = u32(data, pos);
                    long length = u32(data, pos + 4);
                    if (length < 8 || pos + length > end + 8) break;
                    if (type == 503 && length > 8) {
                        fromExth = decodeMobiBytes(data, pos + 8,
                                (int) Math.min(end, pos + length) - (pos + 8), charsetName);
                    }
                    pos += (int) length;
                }
            }
        }
        if (fromExth != null && !fromExth.trim().isEmpty()) return fromExth.trim();
        String headerTitle = mobiHeaderTitle(data, rec0, charsetName);
        if (headerTitle != null && !headerTitle.isEmpty()) return headerTitle;
        return palmName == null ? "" : palmName;
    }

    private static String decodeMobiBytes(byte[] data, int offset, int length, String charsetName) {
        if ("UTF-8".equals(charsetName)) {
            return new String(data, offset, length, StandardCharsets.UTF_8);
        }
        return new String(data, offset, length, StandardCharsets.ISO_8859_1);
    }

    private static String mobiCharset(byte[] data, int rec0) {
        if (rec0 + 0x1C + 4 <= data.length) {
            long encoding = u32(data, rec0 + 0x1C);
            return encoding == 65001 ? "UTF-8" : "windows-1252";
        }
        return "windows-1252";
    }

    // ---- DOCX / ODT core properties ----

    private static void fromDocx(File file, BookInfo info) throws Exception {
        ZipFile zip = new ZipFile(file);
        try {
            byte[] core = readZipEntry(zip, "docProps/core.xml", 256 * 1024);
            if (core != null) readCoreProperties(core, info);
        } finally {
            zip.close();
        }
    }

    private static void fromOdt(File file, BookInfo info) throws Exception {
        ZipFile zip = new ZipFile(file);
        try {
            byte[] meta = readZipEntry(zip, "meta.xml", 256 * 1024);
            if (meta != null) readCoreProperties(meta, info);
        } finally {
            zip.close();
        }
    }

    private static void readCoreProperties(byte[] xml, BookInfo info) throws Exception {
        XmlPullParser parser = xmlParser(new ByteArrayInputStream(xml));
        String capture = null;
        StringBuilder text = new StringBuilder();
        int event;
        while ((event = parser.next()) != XmlPullParser.END_DOCUMENT) {
            String name = local(parser);
            if (event == XmlPullParser.START_TAG) {
                if (name.equals("title") || name.equals("creator")) {
                    capture = name;
                    text.setLength(0);
                }
            } else if (event == XmlPullParser.TEXT) {
                if (capture != null && parser.getText() != null) text.append(parser.getText());
            } else if (event == XmlPullParser.END_TAG) {
                if (capture != null && name.equals(capture)) {
                    String value = text.toString().trim();
                    if (capture.equals("title") && !value.isEmpty()) info.title = value;
                    else if (capture.equals("creator") && !value.isEmpty()
                            && info.author.isEmpty()) info.author = value;
                    capture = null;
                }
            }
        }
    }

    // ---- shared helpers ----

    private static XmlPullParser xmlParser(InputStream in) throws Exception {
        XmlPullParserFactory factory = XmlPullParserFactory.newInstance();
        factory.setNamespaceAware(true);
        XmlPullParser parser = factory.newPullParser();
        try {
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false);
        } catch (Exception ignored) {
        }
        parser.setInput(in, null);
        return parser;
    }

    private static String local(XmlPullParser parser) {
        String name = parser.getName();
        if (name == null) return "";
        int colon = name.indexOf(':');
        return colon >= 0 ? name.substring(colon + 1) : name;
    }

    private static String localAttr(XmlPullParser parser, int index) {
        String name = parser.getAttributeName(index);
        if (name == null) return "";
        int colon = name.indexOf(':');
        return colon >= 0 ? name.substring(colon + 1) : name;
    }

    private static byte[] readZipEntry(ZipFile zip, String name, long maxBytes) throws IOException {
        ZipEntry entry = zip.getEntry(name);
        if (entry == null) return null;
        try (InputStream in = zip.getInputStream(entry)) {
            return readUpTo(in, maxBytes);
        }
    }

    private static byte[] readUpTo(InputStream in, long maxBytes) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[16 * 1024];
        long total = 0;
        int read;
        while ((read = in.read(buffer)) > 0) {
            total += read;
            if (total > maxBytes) break;
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private static long u32(byte[] data, int offset) {
        return ((long) (data[offset] & 0xFF) << 24) | ((long) (data[offset + 1] & 0xFF) << 16)
                | ((data[offset + 2] & 0xFF) << 8) | (data[offset + 3] & 0xFF);
    }
}

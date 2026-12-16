package io.github.abdurazaaqmohammed.feature.reader;

import android.graphics.Bitmap;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.util.Map;
import java.util.HashMap;
import java.io.OutputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import io.github.abdurazaaqmohammed.util.misc.TextFileEncoding;

/**
 * Reflowable engines built only on ZIP + XML pull parsing + the bundled
 * charset detector: TXT, FB2, DOCX, ODT, RTF and MOBI/AZW3.
 * Each book is converted once into generated chapter HTML files in a
 * private session directory; plain text is kept for search and TTS.
 */
public final class TextBookEngine implements ReaderEngine {

    private static final int CHAPTER_CHARS = 45_000;
    private static final long MAX_BOOK_BYTES = 128L * 1024 * 1024;

    private final ReaderFormat format;
    private String title;
    private final File sessionDir;
    private final List<File> chapterFiles = new ArrayList<>();
    private final List<String> chapterTexts = new ArrayList<>();
    private final List<TocEntry> toc = new ArrayList<>();

    private TextBookEngine(ReaderFormat format, String title, File sessionDir) {
        this.format = format;
        this.title = title;
        this.sessionDir = sessionDir;
    }

    public static TextBookEngine open(File book, File cacheRoot) throws Exception {
        ReaderFormat format = ReaderFormat.detect(book);
        if (format == null) throw new IOException("Unsupported reader format");
        if (book.length() > MAX_BOOK_BYTES) throw new IOException("Book exceeds safety limit");
        if (!cacheRoot.isDirectory() && !cacheRoot.mkdirs() && !cacheRoot.isDirectory()) {
            throw new IOException("Cannot create reader cache");
        }
        File dir = new File(cacheRoot, "text-" + System.nanoTime());
        if (!dir.mkdir()) throw new IOException("Cannot create reader session");
        TextBookEngine engine = new TextBookEngine(format, ReaderEngine.stripExtension(book.getName()), dir);
        boolean ok = false;
        try {
            switch (format) {
                case TXT: engine.loadTxt(book); break;
                case FB2: engine.loadFb2(book); break;
                case DOCX: engine.loadDocx(book); break;
                case ODT: engine.loadOdt(book); break;
                case RTF: engine.loadRtf(book); break;
                case MOBI: engine.loadMobi(book); break;
                default: throw new IOException("Not a reflowable format");
            }
            if (engine.chapterFiles.isEmpty()) throw new IOException("Book has no readable text");
            ok = true;
            return engine;
        } finally {
            if (!ok) ReaderStore.deleteTree(dir);
        }
    }

    @Override public ReaderFormat format() { return format; }
    @Override public String title() { return title; }
    @Override public int unitCount() { return chapterFiles.size(); }
    @Override public List<TocEntry> toc() { return new ArrayList<>(toc); }
    @Override public File chapterFile(int unit) { return chapterFiles.get(unit); }
    @Override public String unitText(int unit) { return chapterTexts.get(unit); }
    @Override public Bitmap renderPage(int unit, int targetWidthPx) { return null; }
    @Override public int[] pageAspect(int unit) { return null; }

    @Override
    public void close() {
        ReaderStore.deleteTree(sessionDir);
    }

    public File sessionDir() {
        return sessionDir;
    }

    private void addChapter(String chapterTitle, String bodyHtml, String plainText) throws IOException {
        int unit = chapterFiles.size();
        File file = new File(sessionDir, String.format(Locale.ROOT, "chapter-%04d.html", unit));
        try (OutputStreamWriter out = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
            out.write(ReaderEngine.chapterHtml(bodyHtml == null ? "" : bodyHtml));
        }
        chapterFiles.add(file);
        chapterTexts.add(plainText == null ? "" : plainText);
        String label = chapterTitle != null && !chapterTitle.isEmpty()
                ? chapterTitle : ("Chapter " + (unit + 1));
        toc.add(new TocEntry(label, unit, 0f));
    }

    /** Add chapters from plain paragraphs, splitting long text at paragraph breaks. */
    private void addTextChapters(String text) throws IOException {
        List<String> chunks = ReaderEngine.splitText(text, CHAPTER_CHARS);
        for (String chunk : chunks) {
            addChapter(firstLineTitle(chunk, chapterFiles.size()), ReaderEngine.textToHtmlParagraphs(chunk), chunk);
        }
    }

    private static String firstLineTitle(String text, int index) {
        if (text == null) return "";
        for (String line : text.split("\n")) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty() && trimmed.length() <= 80) return trimmed;
            if (!trimmed.isEmpty()) return trimmed.substring(0, 80);
        }
        return "Chapter " + (index + 1);
    }

    // ---- TXT ----

    private void loadTxt(File book) throws Exception {
        String text;
        try (BufferedInputStream in = new BufferedInputStream(new FileInputStream(book))) {
            TextFileEncoding encoding = TextFileEncoding.detect(in);
            StringBuilder out = new StringBuilder();
            char[] buffer = new char[8192];
            try (Reader reader = encoding.reader(in, false)) {
                int read;
                while ((read = reader.read(buffer)) > 0) {
                    out.append(buffer, 0, read);
                    if (out.length() > MAX_BOOK_BYTES) throw new IOException("Book exceeds safety limit");
                }
            }
            text = out.toString();
        }
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        addTextChapters(text);
    }

    // ---- shared ZIP/XML helpers ----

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

    private static byte[] readEntry(ZipFile zip, String name) throws IOException {
        ZipEntry entry = zip.getEntry(name);
        if (entry == null) return null;
        try (InputStream in = zip.getInputStream(entry)) {
            return readAll(in, 64L * 1024 * 1024);
        }
    }

    private static byte[] readAll(InputStream in, long max) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[16 * 1024];
        long total = 0;
        int read;
        while ((read = in.read(buffer)) > 0) {
            total += read;
            if (total > max) throw new IOException("Entry exceeds safety limit");
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private static String readEntryText(ZipFile zip, String name) throws IOException {
        byte[] bytes = readEntry(zip, name);
        return bytes == null ? null : new String(bytes, StandardCharsets.UTF_8);
    }

    // ---- FB2 ----

    private void loadFb2(File book) throws Exception {
        InputStream in;
        String bookTitle = null;
        List<String[]> rawChapters = new ArrayList<>(); // [title, html]
        if ("zip".equals(ReaderFormat.extensionOf(book.getName()))) {
            ZipFile zip = new ZipFile(book);
            try {
                Enumeration<? extends ZipEntry> entries = zip.entries();
                String entryName = null;
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    if (!entry.isDirectory() && entry.getName().toLowerCase(Locale.ROOT).endsWith(".fb2")) {
                        entryName = entry.getName();
                        break;
                    }
                }
                if (entryName == null) throw new IOException("No FB2 document in archive");
                in = zip.getInputStream(zip.getEntry(entryName));
                try {
                    String[] parsed = parseFb2(in);
                    bookTitle = parsed[0];
                    for (int i = 1; i < parsed.length; i += 2) rawChapters.add(new String[]{parsed[i], parsed[i + 1]});
                } finally {
                    in.close();
                }
            } finally {
                zip.close();
            }
        } else {
            try (InputStream fis = new FileInputStream(book)) {
                String[] parsed = parseFb2(fis);
                bookTitle = parsed[0];
                for (int i = 1; i < parsed.length; i += 2) rawChapters.add(new String[]{parsed[i], parsed[i + 1]});
            }
        }
        if (rawChapters.isEmpty()) throw new IOException("FB2 has no body");
        for (String[] chapter : rawChapters) {
            addChapter(chapter[0], chapter[1], stripTags(chapter[1]));
        }
        if (bookTitle != null && !bookTitle.isEmpty()) setTitle(bookTitle);
    }

    private void setTitle(String newTitle) {
        if (newTitle != null && !newTitle.isEmpty()) title = newTitle;
    }

    static String stripTags(String html) {
        if (html == null) return "";
        return html.replaceAll("<[^>]+>", " ")
                .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replaceAll("\\s+", " ").trim();
    }

    /** Returns [bookTitle, chapterTitle1, chapterHtml1, chapterTitle2, chapterHtml2, ...]. */
    static String[] parseFb2(InputStream in) throws Exception {
        XmlPullParser parser = xmlParser(in);
        List<String> result = new ArrayList<>();
        result.add("");
        boolean inTitleInfo = false;
        boolean inBody = false;
        int bodyDepth = 0;
        int sectionDepth = 0;
        StringBuilder body = new StringBuilder();
        StringBuilder sectionTitle = new StringBuilder();
        boolean capturingTitle = false;
        boolean inSectionTitle = false;
        StringBuilder text = new StringBuilder();
        int event;
        while ((event = parser.next()) != XmlPullParser.END_DOCUMENT) {
            String name = local(parser);
            if (event == XmlPullParser.START_TAG) {
                if (name.equals("title-info")) inTitleInfo = true;
                else if (name.equals("book-title") && inTitleInfo) capturingTitle = true;
                else if (name.equals("body")) { inBody = true; bodyDepth = 1; }
                else if (inBody && name.equals("section")) {
                    if (sectionDepth == 0) {
                        body.setLength(0);
                        sectionTitle.setLength(0);
                    }
                    sectionDepth++;
                    bodyDepth++;
                } else if (inBody) {
                    bodyDepth++;
                    if (name.equals("title")) inSectionTitle = true;
                    else if (name.equals("p") || name.equals("subtitle")) body.append("\n<p>");
                    else if (name.equals("empty-line")) body.append("\n<br/>\n");
                    else if (name.equals("emphasis")) body.append("<em>");
                    else if (name.equals("strikethrough")) body.append("<s>");
                    else if (name.equals("strong")) body.append("<strong>");
                }
            } else if (event == XmlPullParser.TEXT) {
                String t = parser.getText();
                if (t == null) continue;
                if (capturingTitle) text.append(t);
                else if (inSectionTitle) sectionTitle.append(t);
                else if (inBody) body.append(ReaderEngine.escapeHtml(t));
            } else if (event == XmlPullParser.END_TAG) {
                if (name.equals("title-info")) inTitleInfo = false;
                else if (name.equals("book-title") && capturingTitle) {
                    result.set(0, text.toString().trim());
                    text.setLength(0);
                    capturingTitle = false;
                } else if (inBody) {
                    if (name.equals("section")) {
                        if (sectionDepth == 1) {
                            String title = sectionTitle.toString().trim();
                            result.add(title);
                            result.add(body.toString());
                        }
                        sectionDepth = Math.max(0, sectionDepth - 1);
                    } else if (name.equals("title")) {
                        inSectionTitle = false;
                        if (sectionTitle.length() > 0) {
                            body.append("<h2>").append(ReaderEngine.escapeHtml(sectionTitle.toString().trim())).append("</h2>");
                        }
                    } else if (name.equals("p") || name.equals("subtitle")) body.append("</p>\n");
                    else if (name.equals("emphasis")) body.append("</em>");
                    else if (name.equals("strikethrough")) body.append("</s>");
                    else if (name.equals("strong")) body.append("</strong>");
                    bodyDepth--;
                    if (name.equals("body")) {
                        inBody = false;
                        if (result.size() == 1 && !stripTags(body.toString()).isEmpty()) {
                            result.add("");
                            result.add(body.toString());
                        }
                    }
                }
            }
        }
        return result.toArray(new String[0]);
    }

    // ---- DOCX ----

    private void loadDocx(File book) throws Exception {
        ZipFile zip = new ZipFile(book);
        try {
            byte[] xmlBytes = readEntry(zip, "word/document.xml");
            if (xmlBytes == null) throw new IOException("DOCX document part missing");
            List<String[]> chapters = parseDocx(xmlBytes);
            if (chapters.isEmpty()) throw new IOException("DOCX has no text");
            for (String[] chapter : chapters) {
                addChapter(chapter[0], chapter[1], stripTags(chapter[1]));
            }
        } finally {
            zip.close();
        }
    }

    static List<String[]> parseDocx(byte[] xml) throws Exception {
        List<String[]> chapters = new ArrayList<>();
        StringBuilder body = new StringBuilder();
        StringBuilder para = new StringBuilder();
        String heading = null;
        int headingLevel = 0;
        boolean inParagraph = false;
        boolean inText = false;
        XmlPullParser parser = xmlParser(new java.io.ByteArrayInputStream(xml));
        int event;
        while ((event = parser.next()) != XmlPullParser.END_DOCUMENT) {
            String name = local(parser);
            if (event == XmlPullParser.START_TAG) {
                if (name.equals("p")) {
                    inParagraph = true;
                    para.setLength(0);
                    headingLevel = 0;
                } else if (inParagraph && name.equals("pStyle")) {
                    String style = parser.getAttributeValue(null, "val");
                    if (style == null) {
                        for (int i = 0; i < parser.getAttributeCount(); i++) {
                            if (local(parser, i).equals("val")) style = parser.getAttributeValue(i);
                        }
                    }
                    if (style != null) {
                        String lower = style.toLowerCase(Locale.ROOT);
                        if (lower.startsWith("heading1") || lower.equals("title")) headingLevel = 1;
                        else if (lower.startsWith("heading2")) headingLevel = 2;
                        else if (lower.startsWith("heading")) headingLevel = 3;
                    }
                } else if (inParagraph && name.equals("t")) {
                    inText = true;
                } else if (inParagraph && name.equals("tab")) {
                    para.append(' ');
                } else if (inParagraph && name.equals("br")) {
                    para.append('\n');
                }
            } else if (event == XmlPullParser.TEXT) {
                if (inText && parser.getText() != null) para.append(parser.getText());
            } else if (event == XmlPullParser.END_TAG) {
                if (name.equals("t")) inText = false;
                else if (name.equals("p") && inParagraph) {
                    inParagraph = false;
                    String text = para.toString().trim();
                    if (text.isEmpty()) continue;
                    if (headingLevel == 1) {
                        flushDocxChapter(chapters, heading, body);
                        heading = text;
                        body.setLength(0);
                        body.append("<h1>").append(ReaderEngine.escapeHtml(text)).append("</h1>\n");
                    } else if (headingLevel > 0) {
                        body.append("<h").append(headingLevel).append('>')
                                .append(ReaderEngine.escapeHtml(text))
                                .append("</h").append(headingLevel).append(">\n");
                    } else {
                        body.append("<p>").append(ReaderEngine.escapeHtml(text)).append("</p>\n");
                    }
                }
            }
        }
        flushDocxChapter(chapters, heading, body);
        return chapters;
    }

    private static String local(XmlPullParser parser, int index) {
        String name = parser.getAttributeName(index);
        if (name == null) return "";
        int colon = name.indexOf(':');
        return colon >= 0 ? name.substring(colon + 1) : name;
    }

    private static void flushDocxChapter(List<String[]> chapters, String heading, StringBuilder body) {
        if (body.length() == 0) return;
        chapters.add(new String[]{heading == null ? "" : heading, body.toString()});
    }

    // ---- ODT ----

    private void loadOdt(File book) throws Exception {
        ZipFile zip = new ZipFile(book);
        try {
            byte[] xmlBytes = readEntry(zip, "content.xml");
            if (xmlBytes == null) throw new IOException("ODT content part missing");
            List<String[]> chapters = parseOdt(xmlBytes);
            if (chapters.isEmpty()) throw new IOException("ODT has no text");
            for (String[] chapter : chapters) {
                addChapter(chapter[0], chapter[1], stripTags(chapter[1]));
            }
        } finally {
            zip.close();
        }
    }

    static List<String[]> parseOdt(byte[] xml) throws Exception {
        List<String[]> chapters = new ArrayList<>();
        StringBuilder body = new StringBuilder();
        StringBuilder para = new StringBuilder();
        String heading = null;
        int headingLevel = 0;
        boolean inPara = false;
        boolean inHeading = false;
        XmlPullParser parser = xmlParser(new java.io.ByteArrayInputStream(xml));
        int event;
        while ((event = parser.next()) != XmlPullParser.END_DOCUMENT) {
            String name = local(parser);
            if (event == XmlPullParser.START_TAG) {
                if (name.equals("h")) {
                    inHeading = true;
                    inPara = true;
                    para.setLength(0);
                    String outline = parser.getAttributeValue(null, "outline-level");
                    headingLevel = 1;
                    try {
                        if (outline != null) headingLevel = Math.min(6, Math.max(1, Integer.parseInt(outline)));
                    } catch (NumberFormatException ignored) {
                    }
                } else if (name.equals("p")) {
                    inPara = true;
                    inHeading = false;
                    para.setLength(0);
                } else if (name.equals("tab")) {
                    para.append(' ');
                } else if (name.equals("line-break")) {
                    para.append('\n');
                }
            } else if (event == XmlPullParser.TEXT) {
                if ((inPara || inHeading) && parser.getText() != null) para.append(parser.getText());
            } else if (event == XmlPullParser.END_TAG) {
                if (name.equals("h") && inHeading) {
                    String text = para.toString().trim();
                    inHeading = false;
                    inPara = false;
                    if (text.isEmpty()) continue;
                    if (headingLevel == 1) {
                        flushDocxChapter(chapters, heading, body);
                        heading = text;
                        body.setLength(0);
                    }
                    body.append("<h").append(headingLevel).append('>')
                            .append(ReaderEngine.escapeHtml(text))
                            .append("</h").append(headingLevel).append(">\n");
                } else if (name.equals("p") && inPara && !inHeading) {
                    inPara = false;
                    String text = para.toString().trim();
                    if (!text.isEmpty()) {
                        body.append("<p>").append(ReaderEngine.escapeHtml(text)).append("</p>\n");
                    }
                }
            }
        }
        flushDocxChapter(chapters, heading, body);
        return chapters;
    }

    // ---- RTF ----

    private void loadRtf(File book) throws Exception {
        byte[] bytes;
        try (InputStream in = new FileInputStream(book)) {
            bytes = readAll(in, MAX_BOOK_BYTES);
        }
        String text = rtfToText(new String(bytes, StandardCharsets.ISO_8859_1));
        addTextChapters(text);
    }

    /** Small RTF text converter: paragraphs, tabs, hex escapes and unicode escapes. */
    static String rtfToText(String rtf) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        int len = rtf.length();
        int skipDepth = -1;
        boolean bol = true;
        while (i < len) {
            char c = rtf.charAt(i);
            if (c == '{') {
                i++;
                if (skipDepth > 0) {
                    skipDepth++;
                    continue;
                }
                // Destination groups that carry no body text.
                int save = i;
                while (i < len && rtf.charAt(i) == ' ') i++;
                if (i < len && rtf.charAt(i) == '\\') {
                    int j = i + 1;
                    while (j < len && Character.isLetter(rtf.charAt(j))) j++;
                    String word = rtf.substring(i + 1, j);
                    if (word.equals("fonttbl") || word.equals("colortbl") || word.equals("stylesheet")
                            || word.equals("info") || word.equals("pict") || word.equals("object")
                            || word.equals("header") || word.equals("footer") || word.equals("footnote")) {
                        skipDepth = 1;
                        i = j;
                        continue;
                    }
                    i = save;
                } else {
                    i = save;
                }
                bol = true;
            } else if (c == '}') {
                i++;
                if (skipDepth > 0) {
                    skipDepth--;
                    if (skipDepth == 0) skipDepth = -1;
                }
                bol = true;
            } else if (c == '\\') {
                i++;
                if (i >= len) break;
                char next = rtf.charAt(i);
                if (next == '\'') {
                    if (i + 2 < len && skipDepth < 0) {
                        int hi = hexVal(rtf.charAt(i + 1));
                        int lo = hexVal(rtf.charAt(i + 2));
                        if (hi >= 0 && lo >= 0) out.append((char) ((hi << 4) | lo));
                    }
                    i += 3;
                } else if (Character.isLetter(next)) {
                    int j = i;
                    while (j < len && Character.isLetter(rtf.charAt(j))) j++;
                    String word = rtf.substring(i, j);
                    int paramStart = j;
                    if (j < len && (rtf.charAt(j) == '-' || Character.isDigit(rtf.charAt(j)))) j++;
                    while (j < len && Character.isDigit(rtf.charAt(j))) j++;
                    String param = rtf.substring(paramStart, j);
                    if (j < len && rtf.charAt(j) == ' ') j++;
                    if (skipDepth < 0) {
                        if (word.equals("par") || word.equals("sect") || word.equals("line")) {
                            out.append("\n\n");
                        } else if (word.equals("tab")) {
                            out.append('\t');
                        } else if (word.equals("u") && !param.isEmpty()) {
                            try {
                                int code = Integer.parseInt(param);
                                if (code < 0) code += 65536;
                                out.append((char) code);
                            } catch (NumberFormatException ignored) {
                            }
                        }
                    }
                    i = j;
                } else {
                    if (skipDepth < 0) {
                        if (next == '\\' || next == '{' || next == '}') out.append(next);
                        else if (next == '~') out.append(' ');
                        else if (next == '\n' || next == '\r') out.append('\n');
                    }
                    i++;
                }
                bol = false;
            } else if (c == '\n' || c == '\r') {
                i++;
            } else {
                if (skipDepth < 0) out.append(c);
                i++;
                bol = false;
            }
            if (bol && skipDepth >= 0) {
                // still inside a skipped group
            }
        }
        return out.toString();
    }

    private static int hexVal(char c) {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= 'a' && c <= 'f') return c - 'a' + 10;
        if (c >= 'A' && c <= 'F') return c - 'A' + 10;
        return -1;
    }

    // ---- MOBI / AZW3 ----

    private void loadMobi(File book) throws Exception {
        byte[] data;
        try (InputStream in = new FileInputStream(book)) {
            data = readAll(in, MAX_BOOK_BYTES);
        }
        MobiBook mobi = parseMobi(data);
        if (mobi == null) throw new IOException("Not a readable MOBI file");
        if (mobi.title != null && !mobi.title.isEmpty()) setTitle(mobi.title);
        String html = mobi.html;
        if (mobi.rawStream != null) {
            try {
                byte[] recombined = new Kf8Rewriter(data, offsetsOf(data), rec0Of(data),
                        mobi.rawStream, mobi.charsetName).recombine(sessionDir);
                if (recombined != null) {
                    html = new String(recombined,
                            mobi.charsetName == null ? StandardCharsets.UTF_8
                                    : java.nio.charset.Charset.forName(mobi.charsetName));
                }
            } catch (Exception ignored) {
                // Fall back to the concatenated stream on any rewrite failure.
            }
        }
        boolean looksHtml = html.contains("<") && html.contains(">");
        List<String> chunks = splitHtml(html, CHAPTER_CHARS);
        for (String chunk : chunks) {
            String body = looksHtml ? chunk : ReaderEngine.textToHtmlParagraphs(chunk.replaceAll("<[^>]+>", "\n"));
            addChapter(headingOf(chunk, chapterFiles.size()), body, stripTags(chunk));
        }
    }

    static final class MobiBook {
        String title;
        String html;
        byte[] rawStream;
        String charsetName;
    }

    static MobiBook parseMobi(byte[] data) {
        if (data.length < 78) return null;
        int recordCount = ((data[76] & 0xFF) << 8) | (data[77] & 0xFF);
        if (recordCount < 2) return null;
        int[] offsets = new int[recordCount + 1];
        for (int i = 0; i < recordCount; i++) {
            int at = 78 + i * 8;
            if (at + 4 > data.length) return null;
            offsets[i] = ((data[at] & 0xFF) << 24) | ((data[at + 1] & 0xFF) << 16)
                    | ((data[at + 2] & 0xFF) << 8) | (data[at + 3] & 0xFF);
        }
        offsets[recordCount] = data.length;
        if (offsets[0] < 0 || offsets[0] + 16 > data.length) return null;
        int rec0 = offsets[0];
        // Record-0 relative field offsets (PalmDOC header 16 bytes, then MOBI).
        // Compression: 1 = none, 2 = PalmDOC LZ77, 17480 = Huff/CDIC.
        int compression = u16(data, rec0);
        if (compression != 1 && compression != 2 && compression != 17480) return null;
        String identifier = new String(data, rec0 + 16, 4, StandardCharsets.ISO_8859_1);
        if (!identifier.equals("MOBI") && !identifier.equals("BOOK") && !identifier.equals("TEXt")) return null;
        int encoding = rec0 + 0x1C + 4 <= data.length ? (int) u32(data, rec0 + 0x1C) : 0;
        String charsetName = encoding == 65001 ? "UTF-8" : "windows-1252";
        int textRecords = rec0 + 10 <= data.length ? u16(data, rec0 + 8) : 0;
        int lastTextRecord = textRecords > 0
                ? Math.min(textRecords, recordCount - 1) : recordCount - 1;
        // Trailing-data entries (multibyte flag + varint trailers) per text record.
        boolean multibyte = false;
        int trailers = 0;
        long headerLength = rec0 + 0x18 <= data.length ? u32(data, rec0 + 0x14) : 0;
        long versionGate = rec0 + 0x6C <= data.length ? u32(data, rec0 + 0x68) : 0;
        if (headerLength >= 0xE4 && versionGate >= 5 && rec0 + 0xF4 <= data.length) {
            int flags = u16(data, rec0 + 0xF2);
            multibyte = (flags & 1) != 0;
            int f = flags;
            while (f > 1) {
                if ((f & 2) != 0) trailers++;
                f >>= 1;
            }
        }
        HuffCdicReader huff = null;
        if (compression == 17480) {
            try {
                long huffOffset = rec0 + 0x74 <= data.length ? u32(data, rec0 + 0x70) : -1;
                long huffNum = rec0 + 0x78 <= data.length ? u32(data, rec0 + 0x74) : 0;
                if (huffOffset < 0 || huffOffset >= recordCount || huffNum < 1) return null;
                huff = new HuffCdicReader();
                huff.loadHuff(recordBytes(data, offsets, (int) huffOffset));
                for (long i = 1; i < huffNum; i++) {
                    long index = huffOffset + i;
                    if (index >= recordCount) break;
                    huff.loadCdic(recordBytes(data, offsets, (int) index));
                }
            } catch (Exception e) {
                return null;
            }
        }
        // PalmDB name (bytes 0..59, NUL terminated).
        int nameEnd = 0;
        while (nameEnd < 60 && data[nameEnd] != 0) nameEnd++;
        MobiBook mobi = new MobiBook();
        try {
            String palmName = new String(data, 0, nameEnd, charsetName).trim();
            mobi.title = ReaderMetadata.mobiResolvedTitle(data, rec0, charsetName, palmName);
        } catch (Exception ignored) {
            mobi.title = "";
        }
        ByteArrayOutputStream text = new ByteArrayOutputStream();
        try {
            for (int record = 1; record <= lastTextRecord; record++) {
                byte[] chunk = recordBytes(data, offsets, record);
                if (chunk == null) break;
                chunk = trimTrailingDataEntries(chunk, trailers, multibyte);
                byte[] decoded;
                if (compression == 1) {
                    decoded = chunk;
                } else if (compression == 2) {
                    decoded = palmdocDecompress(chunk);
                } else {
                    decoded = huff.unpack(chunk);
                }
                text.write(decoded, 0, decoded.length);
            }
        } catch (Exception e) {
            return null;
        }
        byte[] raw = text.toByteArray();
        mobi.rawStream = raw;
        mobi.charsetName = charsetName;
        try {
            mobi.html = new String(raw, charsetName);
        } catch (Exception e) {
            mobi.html = new String(raw, StandardCharsets.UTF_8);
        }
        return mobi.html.isEmpty() ? null : mobi;
    }

    private static byte[] recordBytes(byte[] data, int[] offsets, int record) {
        int start = offsets[record];
        int end = offsets[record + 1];
        if (start < 0 || end < start || end > data.length) return null;
        return java.util.Arrays.copyOfRange(data, start, end);
    }

    private static int u16(byte[] data, int offset) {
        return ((data[offset] & 0xFF) << 8) | (data[offset + 1] & 0xFF);
    }

    private static long u32(byte[] data, int offset) {
        return ((long) (data[offset] & 0xFF) << 24) | ((long) (data[offset + 1] & 0xFF) << 16)
                | ((long) (data[offset + 2] & 0xFF) << 8) | (data[offset + 3] & 0xFF);
    }

    private static byte[] trimTrailingDataEntries(byte[] data, int trailers, boolean multibyte) {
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

    private static int trailingEntrySize(byte[] data) {
        int num = 0;
        int from = Math.max(0, data.length - 4);
        for (int i = from; i < data.length; i++) {
            int v = data[i] & 0xFF;
            if ((v & 0x80) != 0) num = 0;
            num = (num << 7) | (v & 0x7F);
        }
        return num;
    }

    /**
     * Huff/CDIC decoder (the MOBI compression used by Huff-compressed books
     * and KF8 text sections). Port of the calibre/KindleUnpack algorithm:
     * a HUFF record supplies code-length tables, CDIC records supply the
     * phrase dictionary; dictionary entries flagged not-ready are decoded
     * recursively and memoized.
     */
    static final class HuffCdicReader {
        private static final int MAX_DEPTH = 32;

        private final int[] dict1Codelen = new int[256];
        private final boolean[] dict1Term = new boolean[256];
        private final long[] dict1Maxcode = new long[256];
        private final long[] mincode = new long[33];
        private final long[] maxcode = new long[33];
        private final List<byte[]> dictionary = new ArrayList<>();
        private final List<Boolean> dictionaryReady = new ArrayList<>();
        private final List<Boolean> dictionaryBusy = new ArrayList<>();

        void loadHuff(byte[] huff) throws IOException {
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

        void loadCdic(byte[] cdic) throws IOException {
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

        byte[] unpack(byte[] data) throws IOException {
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

    /** PalmDOC LZ77 decompression. */
    static byte[] palmdocDecompress(byte[] data) {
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


    private static int[] offsetsOf(byte[] data) {
        int recordCount = u16(data, 76);
        int[] offsets = new int[recordCount + 1];
        for (int i = 0; i < recordCount; i++) {
            offsets[i] = (int) u32(data, 78 + i * 8);
        }
        offsets[recordCount] = data.length;
        return offsets;
    }

    private static int rec0Of(byte[] data) {
        return (int) u32(data, 78);
    }

    /** KindleUnpack fromBase32: positional base-32, digits then A=10..V=31. */
    static int fromBase32(String token) {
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
     */
    static final class Kf8Rewriter {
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

        Kf8Rewriter(byte[] data, int[] offsets, int rec0, byte[] stream, String charsetName) {
            this.data = data;
            this.offsets = offsets;
            this.rec0 = rec0;
            this.stream = stream;
            this.charsetName = charsetName == null ? "UTF-8" : charsetName;
        }

        byte[] recombine(File sessionDir) throws Exception {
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

    static List<String> splitHtml(String html, int maxChars) {
        List<String> chunks = new ArrayList<>();
        int from = 0;
        while (from < html.length()) {
            if (html.length() - from <= maxChars) {
                chunks.add(html.substring(from));
                break;
            }
            int cut = html.lastIndexOf("</p>", from + maxChars);
            if (cut <= from) cut = html.lastIndexOf('<', from + maxChars);
            if (cut <= from) cut = from + maxChars;
            else cut += 4;
            chunks.add(html.substring(from, cut));
            from = cut;
        }
        if (chunks.isEmpty()) chunks.add(html);
        return chunks;
    }

    static String headingOf(String html, int index) {
        if (html == null) return "Chapter " + (index + 1);
        String lower = html.toLowerCase(Locale.ROOT);
        int at = lower.indexOf("<h1");
        if (at < 0) at = lower.indexOf("<h2");
        if (at < 0) return "Chapter " + (index + 1);
        int end = html.indexOf('>', at);
        if (end < 0) return "Chapter " + (index + 1);
        int close = html.indexOf('<', end);
        if (close < 0) return "Chapter " + (index + 1);
        String title = stripTags(html.substring(end + 1, close));
        return title.isEmpty() ? "Chapter " + (index + 1) : title;
    }
}

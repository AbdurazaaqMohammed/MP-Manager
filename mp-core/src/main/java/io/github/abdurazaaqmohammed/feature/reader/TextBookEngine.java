package io.github.abdurazaaqmohammed.feature.reader;

import android.graphics.Bitmap;

import org.xmlpull.v1.XmlPullParser;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import io.github.abdurazaaqmohammed.util.misc.TextFileEncoding;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;
import io.github.abdurazaaqmohammed.domain.reader.epub.BookTextRules;
import io.github.abdurazaaqmohammed.domain.reader.epub.BookZipXml;
import io.github.abdurazaaqmohammed.domain.reader.epub.DocxDocument;
import io.github.abdurazaaqmohammed.domain.reader.epub.Fb2Document;
import io.github.abdurazaaqmohammed.domain.reader.epub.MobiDocument;
import io.github.abdurazaaqmohammed.domain.reader.epub.OdtDocument;
import io.github.abdurazaaqmohammed.domain.reader.epub.RtfDocument;
import io.github.abdurazaaqmohammed.domain.editor.text.TextBookRules;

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

    @Override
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
        return TextBookRules.defaultInstance.firstLineTitle(text, index);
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

    /** Moved to domain/reader/epub/BookZipXml (SA.md row 1); delegator kept for XlsxLoader/PptxLoader. */
    static XmlPullParser xmlParser(InputStream in) throws Exception {
        return BookZipXml.xmlParser(in);
    }

    /** Moved to domain/reader/epub/BookZipXml (SA.md row 1); delegator kept for XlsxLoader/PptxLoader. */
    static String local(XmlPullParser parser) {
        return BookZipXml.local(parser);
    }

    /** Moved to domain/reader/epub/BookZipXml (SA.md row 1); delegator kept for XlsxLoader/PptxLoader. */
    static byte[] readEntry(ZipFile zip, String name) throws IOException {
        return BookZipXml.readEntry(zip, name);
    }

    // readAll moved verbatim to domain/reader/epub/BookZipXml (SA.md row 1, no delegator);
    // internal callers repathed to BookZipXml.readAll.

    // ---- FB2 ----
    // FB2 regex constants, htmlEntities() and the parse/sanitize/decode bodies
    // moved verbatim to domain/reader/epub/Fb2Document (SA.md rows 5-11).

    private void loadFb2(File book) throws Exception {
        String bookTitle = null;
        List<String[]> rawChapters = new ArrayList<>(); // [title, html]
        boolean zipped = "zip".equals(ReaderFormat.extensionOf(book.getName())) || isZipFileHead(book);
        if (zipped) {
            try (ZipFile zip = new ZipFile(book)) {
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
                try (InputStream in = zip.getInputStream(zip.getEntry(entryName))) {
                    String[] parsed = Fb2Document.parseFb2(in);
                    bookTitle = parsed[0];
                    for (int i = 1; i < parsed.length; i += 2) rawChapters.add(new String[]{parsed[i], parsed[i + 1]});
                }
            }
        } else {
            try (InputStream fis = new FileInputStream(book)) {
                String[] parsed = Fb2Document.parseFb2(fis);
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

    /** Moved to domain/reader/epub/BookTextRules (SA.md row 2); delegator kept for EpubEngine. */
    static String stripTags(String html) {
        return BookTextRules.stripTags(html);
    }

    /** Moved to domain/reader/epub/BookZipXml (SA.md row 3); delegator kept for ReaderMetadata. */
    static boolean isZipFileHead(File file) {
        return BookZipXml.isZipFileHead(file);
    }

    /** Moved to domain/reader/epub/BookZipXml (SA.md row 4); delegator kept for ReaderMetadata. */
    static byte[] readUpToBytes(InputStream in, int maxBytes) throws IOException {
        return BookZipXml.readUpToBytes(in, maxBytes);
    }

    /** Moved to domain/reader/epub/Fb2Document (SA.md row 7); delegator kept for ReaderMetadata. */
    static String decodeFb2Xml(byte[] raw) {
        return Fb2Document.decodeFb2Xml(raw);
    }

    /** Moved to domain/reader/epub/Fb2Document (SA.md row 6); delegator kept for ReaderMetadata. */
    static String sanitizeFb2Xml(String xml) {
        return Fb2Document.sanitizeFb2Xml(xml);
    }

    /** Moved to domain/reader/epub/Fb2Document (SA.md row 10); delegator kept for ReaderMetadata. */
    static String[] extractFb2MetaLenient(String xml) {
        return Fb2Document.extractFb2MetaLenient(xml);
    }

    // ---- DOCX ----

    /** Parser of one office-XML part into chapters; throws on malformed input. */
    @FunctionalInterface
    private interface ChapterParser {
        List<String[]> parse(byte[] xml) throws Exception;
    }

    /** Shared DOCX/ODT loader: one zip part, one parser, verbatim failure messages. */
    private void loadXmlBook(File book, String part, String missingError, String emptyError,
            ChapterParser parser) throws Exception {
        ZipFile zip = new ZipFile(book);
        try {
            byte[] xmlBytes = readEntry(zip, part);
            if (xmlBytes == null) throw new IOException(missingError);
            List<String[]> chapters = parser.parse(xmlBytes);
            if (chapters.isEmpty()) throw new IOException(emptyError);
            for (String[] chapter : chapters) {
                addChapter(chapter[0], chapter[1], stripTags(chapter[1]));
            }
        } finally {
            zip.close();
        }
    }

    private void loadDocx(File book) throws Exception {
        loadXmlBook(book, "word/document.xml", "DOCX document part missing", "DOCX has no text",
                DocxDocument::parseDocx);
    }

    /** Moved to domain/reader/epub/BookZipXml (SA.md row 1); delegator kept for XlsxLoader/PptxLoader. */
    static String local(XmlPullParser parser, int index) {
        return BookZipXml.local(parser, index);
    }

    // ---- ODT ----

    private void loadOdt(File book) throws Exception {
        loadXmlBook(book, "content.xml", "ODT content part missing", "ODT has no text",
                OdtDocument::parseOdt);
    }

    // ---- RTF ----

    private void loadRtf(File book) throws Exception {
        byte[] bytes;
        try (InputStream in = new FileInputStream(book)) {
            bytes = BookZipXml.readAll(in, MAX_BOOK_BYTES);
        }
        String text = rtfToText(new String(bytes, StandardCharsets.ISO_8859_1));
        addTextChapters(text);
    }

    /** Moved to domain/reader/epub/RtfDocument (SA.md row 14); delegator kept for TextBookEngineTest. */
    static String rtfToText(String rtf) {
        return RtfDocument.rtfToText(rtf);
    }

    // ---- MOBI / AZW3 ----

    private void loadMobi(File book) throws Exception {
        byte[] data;
        try (InputStream in = new FileInputStream(book)) {
            data = BookZipXml.readAll(in, MAX_BOOK_BYTES);
        }
        MobiBook mobi = parseMobi(data);
        if (mobi == null) throw new IOException("Not a readable MOBI file");
        if (mobi.title != null && !mobi.title.isEmpty()) setTitle(mobi.title);
        String html = mobi.html;
        if (mobi.rawStream != null) {
            try {
                byte[] recombined = new MobiDocument.Kf8Rewriter(data, MobiDocument.offsetsOf(data),
                        MobiDocument.rec0Of(data), mobi.rawStream, mobi.charsetName).recombine(sessionDir);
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
        List<String> chunks = BookTextRules.splitHtml(html, CHAPTER_CHARS);
        for (String chunk : chunks) {
            String body = looksHtml ? chunk : ReaderEngine.textToHtmlParagraphs(chunk.replaceAll("<[^>]+>", "\n"));
            addChapter(BookTextRules.headingOf(chunk, chapterFiles.size()), body, stripTags(chunk));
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
        int compression = MobiDocument.u16(data, rec0);
        if (compression != 1 && compression != 2 && compression != 17480) return null;
        String identifier = new String(data, rec0 + 16, 4, StandardCharsets.ISO_8859_1);
        if (!identifier.equals("MOBI") && !identifier.equals("BOOK") && !identifier.equals("TEXt")) return null;
        int encoding = rec0 + 0x1C + 4 <= data.length ? (int) MobiDocument.u32(data, rec0 + 0x1C) : 0;
        String charsetName = encoding == 65001 ? "UTF-8" : "windows-1252";
        int textRecords = rec0 + 10 <= data.length ? MobiDocument.u16(data, rec0 + 8) : 0;
        int lastTextRecord = textRecords > 0
                ? Math.min(textRecords, recordCount - 1) : recordCount - 1;
        // Trailing-data entries (multibyte flag + varint trailers) per text record.
        boolean multibyte = false;
        int trailers = 0;
        long headerLength = rec0 + 0x18 <= data.length ? MobiDocument.u32(data, rec0 + 0x14) : 0;
        long versionGate = rec0 + 0x6C <= data.length ? MobiDocument.u32(data, rec0 + 0x68) : 0;
        if (headerLength >= 0xE4 && versionGate >= 5 && rec0 + 0xF4 <= data.length) {
            int flags = MobiDocument.u16(data, rec0 + 0xF2);
            multibyte = (flags & 1) != 0;
            int f = flags;
            while (f > 1) {
                if ((f & 2) != 0) trailers++;
                f >>= 1;
            }
        }
        MobiDocument.HuffCdicReader huff = null;
        if (compression == 17480) {
            try {
                long huffOffset = rec0 + 0x74 <= data.length ? MobiDocument.u32(data, rec0 + 0x70) : -1;
                long huffNum = rec0 + 0x78 <= data.length ? MobiDocument.u32(data, rec0 + 0x74) : 0;
                if (huffOffset < 0 || huffOffset >= recordCount || huffNum < 1) return null;
                huff = new MobiDocument.HuffCdicReader();
                huff.loadHuff(MobiDocument.recordBytes(data, offsets, (int) huffOffset));
                for (long i = 1; i < huffNum; i++) {
                    long index = huffOffset + i;
                    if (index >= recordCount) break;
                    huff.loadCdic(MobiDocument.recordBytes(data, offsets, (int) index));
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
                byte[] chunk = MobiDocument.recordBytes(data, offsets, record);
                if (chunk == null) break;
                chunk = MobiDocument.trimTrailingDataEntries(chunk, trailers, multibyte);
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

    /** PalmDOC LZ77 decompression. */
    // Moved verbatim to domain/reader/epub/MobiDocument.palmdocDecompress (SA.md row 17);
    // delegator kept for TextBookEngineTest.
    static byte[] palmdocDecompress(byte[] data) {
        return MobiDocument.palmdocDecompress(data);
    }

    // offsetsOf/rec0Of/fromBase32 moved verbatim to domain/reader/epub/MobiDocument
    // (SA.md row 18, no delegator); Kf8Rewriter moved to MobiDocument.Kf8Rewriter
    // (SA.md row 19); splitHtml/headingOf moved to BookTextRules (SA.md row 20).
}

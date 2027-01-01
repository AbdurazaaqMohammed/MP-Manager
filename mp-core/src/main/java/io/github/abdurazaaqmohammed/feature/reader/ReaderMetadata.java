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
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import io.github.abdurazaaqmohammed.domain.reader.core.BookMetadataParser;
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
        BookMetadataParser.Info m = BookMetadataParser.parseEpub(file);
        info.title = m.title;
        info.author = m.author;
        info.series = m.series;
        info.seriesIndex = m.seriesIndex;
        info.unitCount = m.unitCount;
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
            BookMetadataParser.Info m = BookMetadataParser.parseFb2TitleInfo(xml, info.title);
            if (!m.title.isEmpty()) info.title = m.title;
            if (!m.author.isEmpty()) info.author = m.author;
            if (!m.series.isEmpty()) info.series = m.series;
            if (m.seriesIndex != 0f) info.seriesIndex = m.seriesIndex;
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
        BookMetadataParser.Info m = BookMetadataParser.parsePdf(file);
        info.title = m.title;
        info.author = m.author;
    }

    // ---- MOBI: PalmDB name + EXTH author/title + PalmDOC text record count ----

    private static void fromMobi(File file, BookInfo info) throws Exception {
        BookMetadataParser.Info m = BookMetadataParser.parseMobi(file);
        if (!m.title.isEmpty()) info.title = m.title;
        if (!m.author.isEmpty()) info.author = m.author;
        info.unitCount = m.unitCount;
    }

    /**
     * MOBI title resolution shared with TextBookEngine: EXTH updated title
     * (503), then the MOBI header title field, then the PalmDB name.
     */
    static String mobiResolvedTitle(byte[] data, int rec0, String charsetName, String palmName) {
        return BookMetadataParser.mobiResolvedTitle(data, rec0, charsetName, palmName);
    }

    // ---- DOCX / ODT core properties ----

    private static void fromDocx(File file, BookInfo info) throws Exception {
        BookMetadataParser.Info m = BookMetadataParser.parseDocx(file);
        if (!m.title.isEmpty()) info.title = m.title;
        if (!m.author.isEmpty()) info.author = m.author;
    }

    private static void fromOdt(File file, BookInfo info) throws Exception {
        BookMetadataParser.Info m = BookMetadataParser.parseOdt(file);
        if (!m.title.isEmpty()) info.title = m.title;
        if (!m.author.isEmpty()) info.author = m.author;
    }
}

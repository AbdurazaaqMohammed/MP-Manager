package io.github.abdurazaaqmohammed.feature.reader;

import android.graphics.Bitmap;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.abdurazaaqmohammed.feature.epub.EpubBook;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;

/** EPUB engine over the existing hardened EpubBook session, plus NCX/nav TOC parsing. */
public final class EpubEngine implements ReaderEngine {

    private final EpubBook book;
    private final List<TocEntry> toc = new ArrayList<>();
    private final Map<Integer, String> textCache = new HashMap<>();

    private EpubEngine(EpubBook book) {
        this.book = book;
    }

    public static EpubEngine open(File epub, File cacheRoot) throws Exception {
        EpubBook book = EpubBook.open(epub, cacheRoot);
        EpubEngine engine = new EpubEngine(book);
        try {
            engine.parseToc();
        } catch (Exception ignored) {
            // TOC is chrome; a spine-only book still reads.
            engine.toc.clear();
        }
        if (engine.toc.isEmpty()) {
            for (int i = 0; i < book.chapters.size(); i++) {
                engine.toc.add(new TocEntry("Chapter " + (i + 1), i, 0f));
            }
        }
        return engine;
    }

    public EpubBook book() {
        return book;
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.reader.epub.EpubBookPort bookPort() {
        return book;
    }

    @Override public ReaderFormat format() { return ReaderFormat.EPUB; }
    @Override public String title() { return book.title; }
    @Override public int unitCount() { return book.chapters.size(); }
    @Override public List<TocEntry> toc() { return new ArrayList<>(toc); }

    @Override
    public File chapterFile(int unit) throws Exception {
        return new File(book.rootDir, book.chapters.get(unit));
    }

    /** Styled chapter via the existing EpubBook publisher (style injection). */
    @Override
    public File prepareChapter(int unit, String style) throws IOException {
        return book.prepareChapter(unit, style);
    }

    @Override
    public String resourceUrl(File file) throws IOException {
        return book.resourceUrl(file);
    }

    @Override
    public String unitText(int unit) {
        String cached = textCache.get(unit);
        if (cached != null) return cached;
        try {
            File chapter = chapterFile(unit);
            String html = ReaderStore.readTextFile(chapter, 8L * 1024 * 1024);
            String text = TextBookEngine.stripTags(html);
            textCache.put(unit, text);
            return text;
        } catch (Exception e) {
            return "";
        }
    }

    @Override public Bitmap renderPage(int unit, int targetWidthPx) { return null; }
    @Override public int[] pageAspect(int unit) { return null; }

    @Override
    public void close() {
        book.close();
    }

    // ---- TOC: NCX (EPUB2) or nav document (EPUB3), resolved against the spine ----

    private void parseToc() throws Exception {
        File opfFile = findOpf();
        if (opfFile == null) return;
        String opfRel = relativeToRoot(opfFile);
        Map<String, String> manifest = new HashMap<>();
        String tocId = null;
        String navId = null;
        try (InputStream in = new FileInputStream(opfFile)) {
            XmlPullParser parser = xmlParser(in);
            boolean inManifest = false;
            boolean inSpine = false;
            int event;
            while ((event = parser.next()) != XmlPullParser.END_DOCUMENT) {
                String name = local(parser);
                if (event == XmlPullParser.START_TAG) {
                    if (name.equals("manifest")) inManifest = true;
                    else if (name.equals("spine")) {
                        inSpine = true;
                        tocId = parser.getAttributeValue(null, "toc");
                    } else if (name.equals("item") && inManifest) {
                        String id = parser.getAttributeValue(null, "id");
                        String href = parser.getAttributeValue(null, "href");
                        String type = parser.getAttributeValue(null, "properties");
                        if (id != null && href != null) {
                            manifest.put(id, href);
                            if (type != null && type.contains("nav")) navId = id;
                        }
                    }
                } else if (event == XmlPullParser.END_TAG) {
                    if (name.equals("manifest")) inManifest = false;
                    else if (name.equals("spine")) inSpine = false;
                }
            }
        }
        List<TocEntry> entries = new ArrayList<>();
        String ncxHref = tocId != null ? manifest.get(tocId) : null;
        if (ncxHref != null) {
            entries = parseNcx(resolveRel(opfRel, ncxHref));
        }
        if (entries.isEmpty() && navId != null) {
            entries = parseNav(resolveRel(opfRel, manifest.get(navId)));
        }
        if (!entries.isEmpty()) {
            toc.addAll(entries);
            toc.sort((a, b) -> a.unit != b.unit
                    ? Integer.compare(a.unit, b.unit) : Float.compare(a.fraction, b.fraction));
        }
    }

    private File findOpf() throws Exception {
        // EpubBook already resolved the OPF; rediscover it from container.xml.
        File container = new File(book.rootDir, "META-INF/container.xml");
        if (!container.isFile()) return findByExtension(book.rootDir, ".opf");
        try (InputStream in = new FileInputStream(container)) {
            XmlPullParser parser = xmlParser(in);
            int event;
            while ((event = parser.next()) != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && "rootfile".equals(local(parser))) {
                    String fullPath = parser.getAttributeValue(null, "full-path");
                    if (fullPath != null) {
                        File opf = new File(book.rootDir, fullPath);
                        if (opf.isFile()) return opf;
                    }
                }
            }
        }
        return findByExtension(book.rootDir, ".opf");
    }

    private static File findByExtension(File dir, String ext) {
        File[] files = dir.listFiles();
        if (files == null) return null;
        for (File file : files) {
            if (file.isDirectory()) {
                File found = findByExtension(file, ext);
                if (found != null) return found;
            } else if (file.getName().toLowerCase(Locale.ROOT).endsWith(ext)) {
                return file;
            }
        }
        return null;
    }

    private String relativeToRoot(File file) throws IOException {
        String root = book.rootDir.getCanonicalPath() + File.separator;
        String path = file.getCanonicalPath();
        return path.startsWith(root) ? path.substring(root.length()).replace(File.separatorChar, '/') : file.getName();
    }

    private static String resolveRel(String baseRel, String href) {
        int hash = href.indexOf('#');
        if (hash >= 0) href = href.substring(0, hash);
        int slash = baseRel.lastIndexOf('/');
        String dir = slash >= 0 ? baseRel.substring(0, slash + 1) : "";
        return normalizePath(dir + href);
    }

    private static String normalizePath(String path) {
        List<String> parts = new ArrayList<>();
        for (String part : path.split("/")) {
            if (part.isEmpty() || part.equals(".")) continue;
            if (part.equals("..")) {
                if (!parts.isEmpty()) parts.remove(parts.size() - 1);
            } else {
                parts.add(part);
            }
        }
        return String.join("/", parts);
    }

    private int spineIndexOf(String rel) {
        for (int i = 0; i < book.chapters.size(); i++) {
            if (book.chapters.get(i).equals(rel)) return i;
        }
        return -1;
    }

    private List<TocEntry> parseNcx(String rel) throws Exception {
        List<TocEntry> entries = new ArrayList<>();
        File ncx = new File(book.rootDir, rel);
        if (!ncx.isFile()) return entries;
        try (InputStream in = new FileInputStream(ncx)) {
            XmlPullParser parser = xmlParser(in);
            boolean inNavPoint = false;
            String label = null;
            String src = null;
            boolean inLabel = false;
            StringBuilder text = new StringBuilder();
            int event;
            while ((event = parser.next()) != XmlPullParser.END_DOCUMENT) {
                String name = local(parser);
                if (event == XmlPullParser.START_TAG) {
                    if (name.equals("navPoint")) { inNavPoint = true; label = null; src = null; }
                    else if (inNavPoint && name.equals("text")) { inLabel = true; text.setLength(0); }
                    else if (inNavPoint && name.equals("content")) src = parser.getAttributeValue(null, "src");
                } else if (event == XmlPullParser.TEXT) {
                    if (inLabel) text.append(parser.getText());
                } else if (event == XmlPullParser.END_TAG) {
                    if (name.equals("text")) { label = text.toString().trim(); inLabel = false; }
                    else if (name.equals("navPoint") && inNavPoint) {
                        inNavPoint = false;
                        if (src != null && !src.isEmpty()) {
                            String chapterRel = rel.substring(0, rel.lastIndexOf('/') + 1) + src;
                            int hash = chapterRel.indexOf('#');
                            String clean = hash >= 0 ? chapterRel.substring(0, hash) : chapterRel;
                            int unit = spineIndexOf(normalizePath(clean));
                            if (unit >= 0) entries.add(new TocEntry(
                                    label == null || label.isEmpty() ? "Chapter " + (unit + 1) : label, unit, 0f));
                        }
                    }
                }
            }
        }
        return entries;
    }

    private List<TocEntry> parseNav(String rel) throws Exception {
        List<TocEntry> entries = new ArrayList<>();
        File nav = new File(book.rootDir, rel);
        if (!nav.isFile()) return entries;
        String html = ReaderStore.readTextFile(nav, 8L * 1024 * 1024);
        if (html == null) return entries;
        // Anchor scan: <a href="chapter.xhtml#frag">label</a> inside nav.
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("<a\\s[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>", java.util.regex.Pattern.DOTALL)
                .matcher(html);
        String baseDir = rel.contains("/") ? rel.substring(0, rel.lastIndexOf('/') + 1) : "";
        while (matcher.find()) {
            String href = matcher.group(1);
            String label = TextBookEngine.stripTags(matcher.group(2));
            if (label.isEmpty()) continue;
            String chapter = href;
            int hash = chapter.indexOf('#');
            if (hash >= 0) chapter = chapter.substring(0, hash);
            if (chapter.isEmpty()) chapter = rel;
            int unit = spineIndexOf(normalizePath(baseDir + chapter));
            if (unit >= 0) entries.add(new TocEntry(label, unit, 0f));
        }
        return entries;
    }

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

    static String readUtf8(File file) throws IOException {
        byte[] bytes = java.nio.file.Files.readAllBytes(file.toPath());
        return new String(bytes, StandardCharsets.UTF_8);
    }
}

package io.github.abdurazaaqmohammed.feature.epub;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** EPUB 2/3 manifest and spine, with an independently owned private extraction session. */
public final class EpubBook implements AutoCloseable {
    static final Limits DEFAULT_LIMITS = new Limits(
            2L * 1024 * 1024, 8L * 1024 * 1024, 64L * 1024 * 1024,
            512L * 1024 * 1024, 10_000);

    /** Separate limits keep metadata/markup heap use below the archive's disk budget. */
    static final class Limits {
        final long metadataBytes;
        final long chapterBytes;
        final long entryBytes;
        final long extractedBytes;
        final int entries;

        Limits(long metadataBytes, long chapterBytes, long entryBytes,
               long extractedBytes, int entries) {
            this.metadataBytes = metadataBytes;
            this.chapterBytes = chapterBytes;
            this.entryBytes = entryBytes;
            this.extractedBytes = extractedBytes;
            this.entries = entries;
        }
    }

    public final String title;
    public final File rootDir;
    /** Decoded archive paths relative to rootDir, in spine order. */
    public final List<String> chapters;

    private final Limits limits;
    private final EpubResourcePolicy resources;
    private final Map<Integer, StyledChapter> styledChapters = new HashMap<>();
    private boolean closed;

    private EpubBook(String title, File rootDir, List<String> chapters, Limits limits)
            throws IOException {
        this.title = title;
        this.rootDir = rootDir;
        this.chapters = Collections.unmodifiableList(new ArrayList<>(chapters));
        this.limits = limits;
        resources = new EpubResourcePolicy(rootDir);
    }

    public static EpubBook open(File epub, File cacheRoot) throws Exception {
        return open(epub, cacheRoot, DEFAULT_LIMITS);
    }

    static EpubBook open(File epub, File cacheRoot, Limits limits) throws Exception {
        if (!cacheRoot.isDirectory() && !cacheRoot.mkdirs() && !cacheRoot.isDirectory()) {
            throw new IOException("Cannot create EPUB cache");
        }
        File dir = new File(cacheRoot, "epub-" + UUID.randomUUID());
        if (!dir.mkdir()) throw new IOException("Cannot create EPUB session");
        boolean success = false;
        try {
            EpubBook result;
            try (ZipFile zip = new ZipFile(epub)) {
                if (zip.size() > limits.entries) throw new IOException("Too many EPUB entries");
                String opfPath = readRootfile(zip, limits);
                if (opfPath == null) throw new IOException("EPUB has no package document");
                PackageInfo info;
                try (InputStream in = metadata(zip, opfPath, limits)) {
                    info = parsePackage(in, opfPath);
                }
                if (info.spine.isEmpty()) throw new IOException("EPUB spine is empty");
                Set<String> chapterPaths = new HashSet<>(info.spine);
                for (String path : chapterPaths) {
                    ZipEntry entry = zip.getEntry(path);
                    if (entry == null || entry.isDirectory()) {
                        throw new IOException("Missing EPUB chapter: " + path);
                    }
                    if (entry.getSize() > limits.chapterBytes) {
                        throw new IOException("EPUB chapter exceeds the safety limit");
                    }
                }
                extractAll(zip, dir, chapterPaths, limits);
                String title = info.title;
                if (title == null || title.trim().isEmpty()) title = stripExtension(epub.getName());
                result = new EpubBook(title.trim(), dir, info.spine, limits);
            }
            success = true;
            return result;
        } finally {
            if (!success) deleteTree(dir);
        }
    }

    public static void close(EpubBook book) {
        if (book != null) book.close();
    }

    @Override
    public synchronized void close() {
        if (closed) return;
        closed = true;
        styledChapters.clear();
        deleteTree(rootDir);
    }

    /** No resource request may fall back to unrestricted WebView file/network access. */
    public synchronized InputStream openResource(String url) throws IOException {
        File file = resolveResource(url);
        if (file == null) throw new IOException("EPUB resource is outside the active session");
        return new FileInputStream(file);
    }

    public synchronized File resolveResource(String url) {
        return closed ? null : resources.resolve(url);
    }

    /** A session-specific virtual origin preserves relative paths without granting file access. */
    public synchronized String resourceUrl(File file) throws IOException {
        if (closed) throw new IOException("EPUB session is closed");
        return resources.urlFor(file);
    }

    /** Recognizes original spine links and fragment links into a generated chapter. */
    public synchronized int chapterIndex(File file) {
        if (closed || file == null) return -1;
        try {
            File canonical = file.getCanonicalFile();
            for (int i = 0; i < chapters.size(); i++) {
                if (new File(rootDir, chapters.get(i)).getCanonicalFile().equals(canonical)) return i;
            }
            for (Map.Entry<Integer, StyledChapter> entry : styledChapters.entrySet()) {
                if (entry.getValue().file.equals(canonical)) return entry.getKey();
            }
        } catch (IOException ignored) {
        }
        return -1;
    }

    /**
     * Publishes an immutable styled copy by rename, beside its source for relative assets.
     * The lock also prevents close() from deleting a session while a writer owns it.
     */
    public synchronized File prepareChapter(int index, String style) throws IOException {
        if (closed) throw new IOException("EPUB session is closed");
        StyledChapter cached = styledChapters.get(index);
        if (cached != null && cached.style.equals(style)) return cached.file;
        File chapter = new File(rootDir, chapters.get(index));
        String html = EpubIo.readUtf8(chapter, limits.chapterBytes);
        String styled = injectStyle(html, style);
        File pending = File.createTempFile(".mpm-reader-", ".part", chapter.getParentFile());
        File published = new File(pending.getParentFile(),
                ".mpm-reader-" + UUID.randomUUID() + ".html");
        boolean success = false;
        boolean renamed = false;
        try {
            try (OutputStreamWriter out = new OutputStreamWriter(
                    new FileOutputStream(pending), StandardCharsets.UTF_8)) {
                out.write(styled);
            }
            if (published.exists() || !pending.renameTo(published)) {
                throw new IOException("Cannot publish EPUB chapter");
            }
            renamed = true;
            published = published.getCanonicalFile();
            styledChapters.put(index, new StyledChapter(style, published));
            success = true;
            return published;
        } finally {
            if (!success) {
                pending.delete();
                if (renamed) published.delete();
            }
        }
    }

    private static final class StyledChapter {
        final String style;
        final File file;

        StyledChapter(String style, File file) {
            this.style = style;
            this.file = file;
        }
    }

    private static String injectStyle(String html, String style) {
        String lower = html.toLowerCase(Locale.ROOT);
        int headEnd = lower.indexOf("</head>");
        if (headEnd >= 0) return html.substring(0, headEnd) + style + html.substring(headEnd);
        int body = lower.indexOf("<body");
        if (body >= 0) return html.substring(0, body) + style + html.substring(body);
        return "<html><head>" + style + "</head>" + html;
    }

    private static InputStream metadata(ZipFile zip, String name, Limits limits) throws IOException {
        ZipEntry entry = zip.getEntry(name);
        if (entry == null || entry.isDirectory()) throw new IOException("Missing EPUB metadata: " + name);
        if (entry.getSize() > limits.metadataBytes) {
            throw new IOException("EPUB metadata exceeds the safety limit");
        }
        return EpubIo.limited(zip.getInputStream(entry), limits.metadataBytes);
    }

    private static XmlPullParser parser(InputStream in) throws Exception {
        // The factory has a JVM implementation in tests and the platform implementation on Android.
        XmlPullParserFactory factory = XmlPullParserFactory.newInstance();
        factory.setNamespaceAware(true);
        XmlPullParser parser = factory.newPullParser();
        try {
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false);
        } catch (XmlPullParserException unsupported) {
            // KXml2 leaves DTD processing off but does not support setting this feature.
            // Fail if it is enabled; next() also rejects every DOCDECL token.
            if (parser.getFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL)) throw unsupported;
        }
        parser.setInput(in, null);
        return parser;
    }

    private static int next(XmlPullParser parser) throws Exception {
        int event = parser.nextToken();
        if (event == XmlPullParser.DOCDECL) throw new IOException("EPUB DTDs are not supported");
        if (event == XmlPullParser.ENTITY_REF && parser.getText() == null) {
            throw new IOException("Unresolved EPUB XML entity");
        }
        return event;
    }

    private static String readRootfile(ZipFile zip, Limits limits) throws Exception {
        try (InputStream in = metadata(zip, "META-INF/container.xml", limits)) {
            XmlPullParser parser = parser(in);
            String path = null;
            int event;
            // Consume the entire bounded document, including trailing content after rootfile.
            while ((event = next(parser)) != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && "rootfile".equals(parser.getName())
                        && path == null) {
                    String href = parser.getAttributeValue(null, "full-path");
                    if (href != null && !href.isEmpty()) path = EpubPaths.resolve("", href);
                }
            }
            return path;
        }
    }

    private static final class PackageInfo {
        String title;
        final List<String> spine = new ArrayList<>();
    }

    private static PackageInfo parsePackage(InputStream in, String opfPath) throws Exception {
        PackageInfo info = new PackageInfo();
        Map<String, String> manifest = new HashMap<>();
        List<String> idrefs = new ArrayList<>();
        XmlPullParser parser = parser(in);
        boolean inMetadata = false;
        boolean inManifest = false;
        boolean inSpine = false;
        int event;
        while ((event = next(parser)) != XmlPullParser.END_DOCUMENT) {
            String name = parser.getName();
            if (event == XmlPullParser.START_TAG) {
                if ("metadata".equals(name)) inMetadata = true;
                else if ("manifest".equals(name)) inManifest = true;
                else if ("spine".equals(name)) inSpine = true;
                else if ("title".equals(name) && inMetadata && info.title == null) {
                    info.title = readText(parser);
                } else if ("item".equals(name) && inManifest) {
                    String id = parser.getAttributeValue(null, "id");
                    String href = parser.getAttributeValue(null, "href");
                    if (id != null && href != null) manifest.put(id, href);
                } else if ("itemref".equals(name) && inSpine) {
                    String idref = parser.getAttributeValue(null, "idref");
                    if (idref != null) idrefs.add(idref);
                }
            } else if (event == XmlPullParser.END_TAG) {
                if ("metadata".equals(name)) inMetadata = false;
                else if ("manifest".equals(name)) inManifest = false;
                else if ("spine".equals(name)) inSpine = false;
            }
        }
        for (String idref : idrefs) {
            String href = manifest.get(idref);
            if (href == null) throw new IOException("Missing EPUB spine item: " + idref);
            info.spine.add(EpubPaths.resolve(opfPath, href));
        }
        return info;
    }

    private static String readText(XmlPullParser parser) throws Exception {
        StringBuilder text = new StringBuilder();
        int depth = 1;
        while (depth > 0) {
            int event = next(parser);
            if (event == XmlPullParser.END_DOCUMENT) throw new IOException("Incomplete EPUB title");
            if (event == XmlPullParser.START_TAG) depth++;
            else if (event == XmlPullParser.END_TAG) depth--;
            else if (event == XmlPullParser.TEXT || event == XmlPullParser.CDSECT
                    || event == XmlPullParser.ENTITY_REF) text.append(parser.getText());
        }
        return text.toString();
    }

    private static void extractAll(ZipFile zip, File root, Set<String> chapters, Limits limits)
            throws IOException {
        String rootPath = root.getCanonicalPath() + File.separator;
        long total = 0;
        var entries = zip.entries();
        byte[] buffer = new byte[16 * 1024];
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            String name = EpubPaths.normalize(entry.getName());
            if (name.isEmpty()) continue;
            File out = new File(root, name);
            if (!out.getCanonicalPath().startsWith(rootPath)) {
                throw new IOException("EPUB entry escapes the session");
            }
            if (entry.isDirectory()) {
                if (!out.isDirectory() && !out.mkdirs()) throw new IOException("Cannot extract EPUB directory");
                continue;
            }
            long entryLimit = chapters.contains(name)
                    ? Math.min(limits.chapterBytes, limits.entryBytes) : limits.entryBytes;
            if (entry.getSize() > entryLimit || entry.getSize() > limits.extractedBytes - total) {
                throw new IOException("EPUB expands beyond the safety limit");
            }
            File parent = out.getParentFile();
            if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot extract EPUB directory");
            if (!out.createNewFile()) throw new IOException("Duplicate EPUB entry: " + name);
            try (InputStream in = EpubIo.limited(zip.getInputStream(entry),
                    Math.min(entryLimit, limits.extractedBytes - total));
                 FileOutputStream os = new FileOutputStream(out)) {
                int n;
                while ((n = in.read(buffer)) != -1) {
                    if (Thread.currentThread().isInterrupted()) throw new IOException("EPUB open cancelled");
                    os.write(buffer, 0, n);
                    total += n;
                }
            }
        }
    }

    private static String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private static void deleteTree(File file) {
        try {
            deleteTree(file, file.getCanonicalPath() + File.separator);
        } catch (IOException ignored) {
            file.delete();
        }
    }

    private static void deleteTree(File file, String rootPrefix) {
        try {
            // Never follow a link out of the owned directory during failure/lifecycle cleanup.
            String canonical = file.getCanonicalPath();
            File parent = file.getParentFile();
            boolean link = parent != null && !file.getCanonicalFile().equals(
                    new File(parent.getCanonicalFile(), file.getName()));
            File[] children = !link && (canonical + File.separator).startsWith(rootPrefix)
                    ? file.listFiles() : null;
            if (children != null) for (File child : children) deleteTree(child, rootPrefix);
        } catch (IOException ignored) {
            // Still attempt the owned entry's deletion and continue with its siblings.
        }
        file.delete();
    }

    public String describe() {
        return String.format(Locale.ROOT, "%s (%d chapters)", title, chapters.size());
    }
}

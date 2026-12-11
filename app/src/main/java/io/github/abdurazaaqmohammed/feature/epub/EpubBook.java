package io.github.abdurazaaqmohammed.feature.epub;

import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Minimal EPUB 2/3 container reader: locates the OPF package through
 * {@code META-INF/container.xml}, reads the manifest and spine, and extracts
 * the archive into a private directory so chapters can load their images, CSS
 * and fonts through relative paths.
 *
 * <p>Only the reading order is modelled; navigation documents and media
 * overlays stay untouched on disk. DRM-protected books are rejected by the
 * caller when no chapter markup can be read.</p>
 */
public final class EpubBook {

    private static final long MAX_EXTRACTED_BYTES = 512L * 1024 * 1024;

    public final String title;
    public final File rootDir;
    /** Chapter paths relative to {@link #rootDir}, in reading order. */
    public final List<String> chapters;

    private EpubBook(String title, File rootDir, List<String> chapters) {
        this.title = title;
        this.rootDir = rootDir;
        this.chapters = chapters;
    }

    public static EpubBook open(File epub, File cacheRoot) throws Exception {
        File dir = new File(cacheRoot,
                "epub-" + Long.toHexString(epub.getAbsolutePath().hashCode())
                        + '-' + epub.length() + '-' + epub.lastModified());
        if (dir.isDirectory()) deleteTree(dir);
        if (!dir.mkdirs() && !dir.isDirectory()) {
            throw new IOException("Cannot create EPUB cache: " + dir);
        }

        String opfPath;
        byte[] opfBytes;
        try (ZipFile zip = new ZipFile(epub)) {
            opfPath = readRootfile(zip);
            if (opfPath == null) throw new IOException("EPUB has no package document");
            ZipEntry opfEntry = zip.getEntry(opfPath);
            if (opfEntry == null) throw new IOException("Missing OPF: " + opfPath);
            opfBytes = readAll(zip.getInputStream(opfEntry));
            extractAll(zip, dir);
        }

        PackageInfo info = parsePackage(opfBytes, opfPath);
        List<String> chapters = new ArrayList<>();
        for (String href : info.spine) {
            chapters.add(href);
        }
        if (chapters.isEmpty()) throw new IOException("EPUB spine is empty");
        String title = info.title;
        if (title == null || title.trim().isEmpty()) title = stripExtension(epub.getName());
        return new EpubBook(title.trim(), dir, chapters);
    }

    public static void close(EpubBook book) {
        if (book != null) deleteTree(book.rootDir);
    }

    // ---------- Container ----------

    private static String readRootfile(ZipFile zip) throws Exception {
        ZipEntry entry = zip.getEntry("META-INF/container.xml");
        if (entry == null) return null;
        try (InputStream in = zip.getInputStream(entry)) {
            XmlPullParser parser = Xml.newPullParser();
            parser.setInput(in, null);
            int event = parser.getEventType();
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG
                        && "rootfile".equals(parser.getName())) {
                    String path = parser.getAttributeValue(null, "full-path");
                    if (path != null && !path.isEmpty()) return normalize(path);
                }
                event = parser.next();
            }
        }
        return null;
    }

    // ---------- OPF ----------

    private static final class PackageInfo {
        String title;
        final List<String> spine = new ArrayList<>();
    }

    private static PackageInfo parsePackage(byte[] bytes, String opfPath) throws Exception {
        PackageInfo info = new PackageInfo();
        String opfDir = parentDir(opfPath);
        Map<String, String> manifest = new HashMap<>();
        List<String> idrefs = new ArrayList<>();

        XmlPullParser parser = Xml.newPullParser();
        parser.setInput(new ByteArrayInputStream(bytes), null);
        boolean inMetadata = false;
        int event = parser.getEventType();
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                String name = parser.getName();
                if ("metadata".equals(name)) {
                    inMetadata = true;
                } else if ("title".equals(name) && inMetadata && info.title == null) {
                    info.title = readText(parser);
                    event = parser.getEventType();
                    continue;
                } else if ("item".equals(name)) {
                    String id = parser.getAttributeValue(null, "id");
                    String href = parser.getAttributeValue(null, "href");
                    if (id != null && href != null) {
                        manifest.put(id, resolve(opfDir, href));
                    }
                } else if ("itemref".equals(name)) {
                    String idref = parser.getAttributeValue(null, "idref");
                    if (idref != null) idrefs.add(idref);
                }
            } else if (event == XmlPullParser.END_TAG) {
                if ("metadata".equals(parser.getName())) inMetadata = false;
            }
            event = parser.next();
        }

        for (String idref : idrefs) {
            String href = manifest.get(idref);
            if (href != null) info.spine.add(href);
        }
        return info;
    }

    private static String readText(XmlPullParser parser) throws Exception {
        StringBuilder text = new StringBuilder();
        int depth = 1;
        while (depth > 0) {
            int event = parser.next();
            if (event == XmlPullParser.START_TAG) depth++;
            else if (event == XmlPullParser.END_TAG) depth--;
            else if (event == XmlPullParser.TEXT) text.append(parser.getText());
        }
        return text.toString();
    }

    // ---------- Extraction ----------

    private static void extractAll(ZipFile zip, File root) throws IOException {
        String rootPath = root.getCanonicalPath();
        long total = 0;
        var entries = zip.entries();
        byte[] buffer = new byte[64 * 1024];
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            String name = normalize(entry.getName());
            if (name.isEmpty() || entry.isDirectory()) continue;
            File out = new File(root, name);
            String outPath = out.getCanonicalPath();
            if (!outPath.startsWith(rootPath + File.separator)) continue;
            File parent = out.getParentFile();
            if (parent != null && !parent.isDirectory() && !parent.mkdirs()) continue;
            try (InputStream in = zip.getInputStream(entry);
                 OutputStream os = new FileOutputStream(out)) {
                int n;
                while ((n = in.read(buffer)) != -1) {
                    total += n;
                    if (total > MAX_EXTRACTED_BYTES) {
                        throw new IOException("EPUB expands beyond the safety limit");
                    }
                    os.write(buffer, 0, n);
                }
            }
        }
    }

    // ---------- Paths ----------

    private static String resolve(String baseDir, String href) {
        String clean = href;
        int fragment = clean.indexOf('#');
        if (fragment >= 0) clean = clean.substring(0, fragment);
        try {
            clean = URLDecoder.decode(clean, StandardCharsets.UTF_8.name());
        } catch (Exception ignored) {
        }
        clean = normalize(clean);
        if (baseDir.isEmpty()) return clean;
        return normalize(baseDir + '/' + clean);
    }

    private static String normalize(String path) {
        String value = path.replace('\\', '/');
        while (value.startsWith("./")) value = value.substring(2);
        if (value.startsWith("/")) value = value.substring(1);
        List<String> parts = new ArrayList<>();
        for (String part : value.split("/")) {
            if (part.isEmpty() || ".".equals(part)) continue;
            if ("..".equals(part)) {
                if (!parts.isEmpty()) parts.remove(parts.size() - 1);
                continue;
            }
            parts.add(part);
        }
        return String.join("/", parts);
    }

    private static String parentDir(String path) {
        int slash = path.lastIndexOf('/');
        return slash < 0 ? "" : path.substring(0, slash);
    }

    private static String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private static byte[] readAll(InputStream in) throws IOException {
        try (InputStream input = in) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[16 * 1024];
            int n;
            while ((n = input.read(buffer)) != -1) out.write(buffer, 0, n);
            return out.toByteArray();
        }
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) deleteTree(child);
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    /** Debug-friendly summary used by the reader header. */
    public String describe() {
        return String.format(Locale.ROOT, "%s (%d chapters)", title, chapters.size());
    }
}

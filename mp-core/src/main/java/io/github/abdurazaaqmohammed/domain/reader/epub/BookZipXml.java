package io.github.abdurazaaqmohammed.domain.reader.epub;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Shared ZIP and XML pull-parsing helpers for book formats.
 * Moved verbatim from feature/reader/TextBookEngine.java:159-204,322-343.
 */
public final class BookZipXml {

    private BookZipXml() {}

    /**
     * Shared namespace-aware pull parser setup: factory, namespace awareness,
     * and DOCDECL feature disabled. Callers supply the input afterwards.
     */
    public static XmlPullParser newParser() throws Exception {
        XmlPullParserFactory factory = XmlPullParserFactory.newInstance();
        factory.setNamespaceAware(true);
        XmlPullParser parser = factory.newPullParser();
        try {
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false);
        } catch (Exception ignored) {
        }
        return parser;
    }

    public static XmlPullParser xmlParser(InputStream in) throws Exception {
        XmlPullParser parser = newParser();
        parser.setInput(in, null);
        return parser;
    }

    public static String local(XmlPullParser parser) {
        String name = parser.getName();
        if (name == null) return "";
        int colon = name.indexOf(':');
        return colon >= 0 ? name.substring(colon + 1) : name;
    }

    public static String local(XmlPullParser parser, int index) {
        String name = parser.getAttributeName(index);
        if (name == null) return "";
        int colon = name.indexOf(':');
        return colon >= 0 ? name.substring(colon + 1) : name;
    }

    public static byte[] readEntry(ZipFile zip, String name) throws IOException {
        ZipEntry entry = zip.getEntry(name);
        if (entry == null) return null;
        try (InputStream in = zip.getInputStream(entry)) {
            return readAll(in, 64L * 1024 * 1024);
        }
    }

    public static byte[] readAll(InputStream in, long max) throws IOException {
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

    public static boolean isZipFileHead(File file) {
        if (file == null || !file.isFile()) return false;
        try (InputStream in = new FileInputStream(file)) {
            byte[] head = new byte[4];
            int n = in.read(head);
            return n == 4 && head[0] == 'P' && head[1] == 'K' && head[2] == 3 && head[3] == 4;
        } catch (IOException ignored) {
            return false;
        }
    }

    public static byte[] readUpToBytes(InputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int total = 0;
        int n;
        while (total < maxBytes && (n = in.read(buf, 0, Math.min(buf.length, maxBytes - total))) != -1) {
            out.write(buf, 0, n);
            total += n;
        }
        return out.toByteArray();
    }
}
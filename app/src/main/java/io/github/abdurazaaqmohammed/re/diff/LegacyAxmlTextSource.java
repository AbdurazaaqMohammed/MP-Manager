package io.github.abdurazaaqmohammed.re.diff;

import com.apk.axml.ResourceTableParser;
import com.apk.axml.aXMLDecoder;
import com.apk.axml.serializableItems.ResEntry;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * In-repo AXML pipeline: reads the resource table lazily once per archive and
 * decodes documents with {@link aXMLDecoder}. Used when the device framework
 * table is not available to ARSCLib or when ARSCLib cannot open the archive.
 */
final class LegacyAxmlTextSource implements AxmlTextSource {

    /** Upper bound for the plain-text XML fallback; larger inputs are not documents. */
    private static final int MAX_TEXT_DOCUMENT_BYTES = 32 * 1024 * 1024;

    private final ZipFile zip;
    private Map<Integer, ResEntry> resources;
    private boolean resourcesLoaded;
    private boolean closed;

    LegacyAxmlTextSource(File apk) throws IOException {
        this.zip = new ZipFile(apk);
    }

    @Override
    public synchronized String read(String entryName) throws Exception {
        if (closed) throw new IOException("AXML text source is closed");
        ZipEntry entry = zip.getEntry(entryName);
        if (entry == null) throw new IOException("Entry not found: " + entryName);
        try (InputStream in = zip.getInputStream(entry)) {
            return decode(in, resourceIndex(), entryName);
        }
    }

    private synchronized Map<Integer, ResEntry> resourceIndex() {
        if (resourcesLoaded) return resources;
        resourcesLoaded = true;
        Map<Integer, ResEntry> index = new HashMap<>();
        ZipEntry table = zip.getEntry("resources.arsc");
        if (table != null) {
            try (InputStream in = zip.getInputStream(table)) {
                List<ResEntry> list = new ResourceTableParser(in, true).parse();
                for (ResEntry entry : list) index.putIfAbsent(entry.getResourceId(), entry);
            } catch (Exception ignored) {
            }
        }
        Map<Integer, ResEntry> framework = FrameworkAttrTable.frameworkResources();
        resources = new AbstractMap<Integer, ResEntry>() {
            @Override
            public ResEntry get(Object key) {
                ResEntry own = index.get(key);
                return own != null ? own : framework.get(key);
            }

            @Override
            public Set<Entry<Integer, ResEntry>> entrySet() {
                return index.entrySet();
            }
        };
        return resources;
    }

    static String decode(InputStream in, Map<Integer, ResEntry> resources, String label)
            throws Exception {
        BufferedInputStream buffered = in instanceof BufferedInputStream
                ? (BufferedInputStream) in : new BufferedInputStream(in);
        buffered.mark(8);
        byte[] header = new byte[4];
        int read = buffered.read(header);
        buffered.reset();
        if (read >= 4 && isBinaryXml(header)) {
            aXMLDecoder decoder = resources == null
                    ? new aXMLDecoder(buffered)
                    : aXMLDecoder.withIndexedResources(buffered, resources);
            return decoder.decodeAsString();
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = buffered.read(buffer)) != -1) {
            if (out.size() + count > MAX_TEXT_DOCUMENT_BYTES) {
                throw new IOException(label + " exceeds the maximum comparable document size");
            }
            out.write(buffer, 0, count);
        }
        String text = new String(out.toByteArray(), StandardCharsets.UTF_8);
        if (!text.trim().startsWith("<")) {
            throw new IOException(label + " is not binary XML and does not contain XML text");
        }
        return text;
    }

    private static boolean isBinaryXml(byte[] header) {
        return header.length >= 4
                && (header[0] & 0xFF) == 0x03
                && (header[1] & 0xFF) == 0x00
                && (header[2] & 0xFF) == 0x08
                && (header[3] & 0xFF) == 0x00;
    }

    @Override
    public boolean isArscLib() {
        return false;
    }

    @Override
    public long entryCrc(String entryName) {
        ZipEntry entry = zip.getEntry(entryName);
        return entry == null ? -1 : entry.getCrc();
    }

    @Override
    public synchronized void close() throws IOException {
        if (closed) return;
        closed = true;
        zip.close();
    }
}

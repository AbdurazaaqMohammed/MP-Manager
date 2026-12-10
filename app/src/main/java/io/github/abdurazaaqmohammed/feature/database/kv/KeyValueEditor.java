package io.github.abdurazaaqmohammed.feature.database.kv;

import android.content.Context;

import androidx.annotation.Nullable;

import org.iq80.leveldb.DBIterator;
import org.iq80.leveldb.Options;
import org.iq80.leveldb.impl.Iq80DBFactory;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.abdurazaaqmohammed.feature.database.DatabaseRuntimeLibs;

/**
 * Key-value access for LevelDB and RocksDB directories.
 *
 * <p>Both engines are ordered byte-key stores. The editor opens an isolated
 * directory copy, exposes a page of entries, and writes through the native
 * engine; the copy is swapped back only by the Save action. Values are kept as
 * bytes so binary payloads survive a round trip.</p>
 */
public final class KeyValueEditor implements Closeable {

    public enum Engine {
        LEVELDB("LevelDB"),
        ROCKSDB("RocksDB");

        public final String label;

        Engine(String label) {
            this.label = label;
        }
    }

    public static final int PAGE_SIZE = 100;
    /** Upper bound for the row counter; larger stores report this plus "+". */
    public static final int COUNT_CAP = 200_000;
    private static final int MAX_VALUE_BYTES = 512 * 1024;

    private final Context appContext;
    private final File directory;
    private final Engine engine;

    private org.iq80.leveldb.DB level;
    private org.rocksdb.RocksDB rocks;
    private org.rocksdb.Options rocksOptions;
    private boolean readOnly;

    public KeyValueEditor(Context context, File directory, Engine engine) {
        if (directory == null) throw new IllegalArgumentException("directory == null");
        this.appContext = context == null ? null : context.getApplicationContext();
        this.directory = directory;
        this.engine = engine;
    }

    public File directory() {
        return directory;
    }

    public Engine engine() {
        return engine;
    }

    public boolean isReadOnly() {
        return readOnly;
    }

    public boolean isOpen() {
        return level != null || rocks != null;
    }

    public void open() throws IOException {
        if (engine == Engine.LEVELDB) {
            Options options = new Options().createIfMissing(false);
            level = Iq80DBFactory.factory.open(directory, options);
            return;
        }
        openRocks(false);
    }

    private void openRocks(boolean readOnlyMode) throws IOException {
        // Downloads + loads the RocksDB native libraries on first use
        // (they are no longer packaged in the APK).
        DatabaseRuntimeLibs.ensureRocksDbLoaded(appContext);
        rocksOptions = new org.rocksdb.Options().setCreateIfMissing(false);
        try {
            rocks = org.rocksdb.RocksDB.open(rocksOptions, directory.getAbsolutePath());
        } catch (org.rocksdb.RocksDBException first) {
            if (readOnlyMode) throw new IOException(first.getMessage(), first);
            readOnly = true;
            try {
                rocks = org.rocksdb.RocksDB.openReadOnly(rocksOptions,
                        directory.getAbsolutePath());
            } catch (org.rocksdb.RocksDBException second) {
                throw new IOException(second.getMessage(), second);
            }
        }
    }

    // ------------------------------------------------------------------ read

    public static final class Entry {
        public final byte[] key;
        public final byte[] value;

        public Entry(byte[] key, byte[] value) {
            this.key = key;
            this.value = value;
        }
    }

    public static final class Page {
        public final List<Entry> entries;
        public final int offset;
        public final int totalRows;
        /** True when the counter stopped at {@link #COUNT_CAP}. */
        public final boolean capped;

        Page(List<Entry> entries, int offset, int totalRows, boolean capped) {
            this.entries = entries;
            this.offset = offset;
            this.totalRows = totalRows;
            this.capped = capped;
        }

        public int pageCount() {
            return Math.max(1, (totalRows + PAGE_SIZE - 1) / PAGE_SIZE);
        }
    }

    public Page loadPage(int offset) throws IOException {
        return loadPage(null, offset);
    }

    /**
     * Reads one page of entries, optionally restricted to keys that start with
     * {@code prefix}. Seeking to the prefix keeps a filtered scan proportional
     * to the matching range instead of the whole store.
     */
    public Page loadPage(@Nullable String prefix, int offset) throws IOException {
        int start = Math.max(0, offset);
        byte[] prefixBytes = prefix == null || prefix.isEmpty()
                ? null : prefix.getBytes(StandardCharsets.UTF_8);
        List<Entry> entries = new ArrayList<>();
        int index = 0;
        boolean capped = false;
        if (engine == Engine.LEVELDB) {
            requireLevel();
            try (DBIterator iterator = level.iterator()) {
                if (prefixBytes == null) iterator.seekToFirst();
                else iterator.seek(prefixBytes);
                while (iterator.hasNext()) {
                    Map.Entry<byte[], byte[]> next = iterator.next();
                    if (prefixBytes != null && !startsWith(next.getKey(), prefixBytes)) break;
                    if (index >= start && entries.size() < PAGE_SIZE) {
                        entries.add(new Entry(next.getKey(), next.getValue()));
                    }
                    index++;
                    if (index >= COUNT_CAP) {
                        capped = true;
                        break;
                    }
                }
            }
        } else {
            requireRocks();
            try (org.rocksdb.RocksIterator iterator = rocks.newIterator()) {
                if (prefixBytes == null) iterator.seekToFirst();
                else iterator.seek(prefixBytes);
                while (iterator.isValid()) {
                    if (prefixBytes != null && !startsWith(iterator.key(), prefixBytes)) break;
                    if (index >= start && entries.size() < PAGE_SIZE) {
                        entries.add(new Entry(iterator.key(), iterator.value()));
                    }
                    index++;
                    if (index >= COUNT_CAP) {
                        capped = true;
                        break;
                    }
                    iterator.next();
                }
            }
        }
        return new Page(entries, start, index, capped);
    }

    private static boolean startsWith(byte[] key, byte[] prefix) {
        if (key.length < prefix.length) return false;
        for (int i = 0; i < prefix.length; i++) {
            if (key[i] != prefix[i]) return false;
        }
        return true;
    }

    /** Looks up one key; null when it is not present. */
    @Nullable
    public byte[] get(byte[] key) throws IOException {
        if (engine == Engine.LEVELDB) {
            requireLevel();
            return level.get(key);
        }
        requireRocks();
        try {
            return rocks.get(key);
        } catch (org.rocksdb.RocksDBException e) {
            throw new IOException(e.getMessage(), e);
        }
    }

    public boolean has(byte[] key) throws IOException {
        return get(key) != null;
    }

    // ----------------------------------------------------------------- write

    public void put(byte[] key, byte[] value) throws IOException {
        if (readOnly) throw new IOException("This store is open read-only");
        if (key == null || key.length == 0) {
            throw new IllegalArgumentException("Keys cannot be empty");
        }
        if (value != null && value.length > MAX_VALUE_BYTES) {
            throw new IOException("Values are limited to " + (MAX_VALUE_BYTES / 1024) + " KB");
        }
        byte[] safe = value == null ? new byte[0] : value;
        if (engine == Engine.LEVELDB) {
            requireLevel();
            level.put(key, safe);
            return;
        }
        requireRocks();
        try {
            rocks.put(key, safe);
        } catch (org.rocksdb.RocksDBException e) {
            throw new IOException(e.getMessage(), e);
        }
    }

    public void delete(byte[] key) throws IOException {
        if (readOnly) throw new IOException("This store is open read-only");
        if (engine == Engine.LEVELDB) {
            requireLevel();
            level.delete(key);
            return;
        }
        requireRocks();
        try {
            rocks.delete(key);
        } catch (org.rocksdb.RocksDBException e) {
            throw new IOException(e.getMessage(), e);
        }
    }

    /** Renames a key by writing the new one and deleting the old one. */
    public void rename(byte[] oldKey, byte[] newKey, @Nullable byte[] value) throws IOException {
        if (Arrays.equals(oldKey, newKey)) {
            if (value != null) put(newKey, value);
            return;
        }
        put(newKey, value == null ? get(oldKey) : value);
        delete(oldKey);
    }

    /** Flushes engine buffers so the directory is complete on disk. */
    public void checkpoint() throws IOException {
        if (engine == Engine.LEVELDB) {
            if (level == null) return;
            try {
                level.compactRange(new byte[0], new byte[]{});
            } catch (Exception ignored) {
                // Compaction is best-effort; the log already holds the writes.
            }
            return;
        }
        if (rocks == null) return;
        try {
            rocks.flush(new org.rocksdb.FlushOptions());
        } catch (Exception ignored) {
        }
    }

    @Override
    public void close() {
        if (level != null) {
            try {
                level.close();
            } catch (Exception ignored) {
            }
            level = null;
        }
        if (rocks != null) {
            rocks.close();
            rocks = null;
        }
        if (rocksOptions != null) {
            rocksOptions.close();
            rocksOptions = null;
        }
    }

    private void requireLevel() {
        if (level == null) throw new IllegalStateException("The store is not open");
    }

    private void requireRocks() {
        if (rocks == null) throw new IllegalStateException("The store is not open");
    }

    // ---------------------------------------------------------------- display

    /** UTF-8 text when the bytes are printable, hex otherwise. */
    public static String preview(@Nullable byte[] bytes) {
        if (bytes == null) return null;
        if (bytes.length == 0) return "(empty)";
        if (isPrintable(bytes)) {
            String text = new String(bytes, StandardCharsets.UTF_8);
            return text.length() > 512 ? text.substring(0, 512) + "…" : text;
        }
        return hex(bytes, 64);
    }

    public static boolean isPrintable(byte[] bytes) {
        if (bytes.length == 0) return true;
        int check = Math.min(bytes.length, 256);
        for (int i = 0; i < check; i++) {
            int b = bytes[i] & 0xff;
            if (b == 0) return false;
            if (b < 0x20 && b != '\n' && b != '\r' && b != '\t') return false;
        }
        return true;
    }

    public static String hex(byte[] bytes, int limit) {
        int count = Math.min(bytes.length, limit);
        StringBuilder out = new StringBuilder(count * 2 + 4);
        for (int i = 0; i < count; i++) {
            out.append(String.format(Locale.ROOT, "%02x", bytes[i] & 0xff));
        }
        if (bytes.length > count) out.append('…');
        return out.toString();
    }

    /** Parses hex text; returns null when the input is not valid hex. */
    @Nullable
    public static byte[] parseHex(String text) {
        String clean = text.replaceAll("\\s+", "");
        if (clean.isEmpty()) return new byte[0];
        if (clean.length() % 2 != 0) return null;
        byte[] out = new byte[clean.length() / 2];
        for (int i = 0; i < out.length; i++) {
            int hi = Character.digit(clean.charAt(i * 2), 16);
            int lo = Character.digit(clean.charAt(i * 2 + 1), 16);
            if (hi < 0 || lo < 0) return null;
            out[i] = (byte) ((hi << 4) | lo);
        }
        return out;
    }
}

package io.github.abdurazaaqmohammed.data.editor.text;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;

import io.github.abdurazaaqmohammed.domain.editor.text.TextSessionRecord;
import io.github.abdurazaaqmohammed.domain.editor.text.TextSessionRepository;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Stores text editor sessions as JSON files in a cache directory.
 * A serial executor runs all file operations in first-in-first-out order.
 * Call {@link #shutdown()} to release the executor.
 */
public final class TextSessionStoreAdapter implements TextSessionRepository {

    private final File sessionDir;
    private final String defaultSourceKey;
    private final ExecutorService executor;

    public TextSessionStoreAdapter(File sessionDir) {
        this(sessionDir, "default");
    }

    public TextSessionStoreAdapter(File sessionDir, String defaultSourceKey) {
        this.sessionDir = Objects.requireNonNull(sessionDir, "sessionDir");
        this.defaultSourceKey = defaultSourceKey == null ? "default" : defaultSourceKey;
        this.executor = AppExecutors.dedicatedWorker();
    }

    @Override
    public CompletableFuture<Void> persist(TextSessionRecord record) {
        return persist(defaultSourceKey, record);
    }

    /** Saves the record under the given source key. */
    public CompletableFuture<Void> persist(String sourceKey, TextSessionRecord record) {
        Objects.requireNonNull(record, "record");
        return CompletableFuture.runAsync(() -> {
            try {
                writeRecord(fileFor(sourceKey), record);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }, executor);
    }

    @Override
    public Optional<TextSessionRecord> restore(String sourceKey) {
        try {
            return executor.submit(() -> readRecord(fileFor(sourceKey))).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (ExecutionException | RejectedExecutionException e) {
            return Optional.empty();
        }
    }

    @Override
    public void clear(String sourceKey) {
        try {
            executor.submit(() -> {
                deleteQuietly(fileFor(sourceKey));
                return null;
            }).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | RejectedExecutionException ignored) {
            // Nothing else to do for a failed cache delete.
        }
    }

    public void shutdown() {
        executor.shutdown();
    }

    private File fileFor(String sourceKey) {
        String key = sourceKey == null ? "" : sourceKey;
        String safe = key.replaceAll("[^A-Za-z0-9_-]", "_");
        if (safe.length() > 64) safe = safe.substring(0, 64);
        return new File(sessionDir, safe + "_" + Integer.toHexString(key.hashCode()) + ".json");
    }

    private static void deleteQuietly(File file) {
        if (file.exists()) file.delete();
    }

    private static void writeRecord(File target, TextSessionRecord record) throws IOException {
        File dir = target.getParentFile();
        if (dir != null && !dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
            throw new IOException("Cannot create session directory: " + dir);
        }
        File tmp = new File(target.getPath() + ".tmp");
        try {
            try (Writer writer = new OutputStreamWriter(
                    new FileOutputStream(tmp), StandardCharsets.UTF_8)) {
                writer.write(toJson(record));
            }
            if (!tmp.renameTo(target)) {
                if (target.exists() && !target.delete()) {
                    throw new IOException("Cannot replace session file: " + target);
                }
                if (!tmp.renameTo(target)) {
                    throw new IOException("Cannot rename session temp file: " + tmp);
                }
            }
        } finally {
            if (tmp.exists()) tmp.delete();
        }
    }

    private Optional<TextSessionRecord> readRecord(File file) {
        if (!file.isFile()) return Optional.empty();
        String text;
        try (Reader reader = new BufferedReader(new InputStreamReader(
                new FileInputStream(file), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[4096];
            int n;
            while ((n = reader.read(buf)) != -1) sb.append(buf, 0, n);
            text = sb.toString();
        } catch (IOException e) {
            return Optional.empty();
        }
        try {
            Object parsed = new JsonParser(text).parse();
            if (!(parsed instanceof Map)) throw new IllegalArgumentException("Root is not an object");
            Map<?, ?> root = (Map<?, ?>) parsed;
            Object rawTabs = root.get("tabs");
            if (!(rawTabs instanceof List) || ((List<?>) rawTabs).isEmpty()) {
                return Optional.empty();
            }
            List<TextSessionRecord.Tab> tabs = new ArrayList<>();
            for (Object item : (List<?>) rawTabs) {
                if (!(item instanceof Map)) throw new IllegalArgumentException("Tab is not an object");
                TextSessionRecord.Tab tab = readTab((Map<?, ?>) item);
                String content = tab.content;
                if ((content == null || content.isEmpty())
                        && tab.path == null && tab.uri == null && tab.rootOriginal == null) {
                    continue;
                }
                tabs.add(tab);
            }
            if (tabs.isEmpty()) return Optional.empty();
            int savedCurrent = optInt(root.get("current"), 0);
            int currentIndex = Math.max(0, Math.min(savedCurrent, tabs.size() - 1));
            return Optional.of(new TextSessionRecord(tabs, currentIndex));
        } catch (Exception e) {
            deleteQuietly(file);
            return Optional.empty();
        }
    }

    private static TextSessionRecord.Tab readTab(Map<?, ?> o) {
        return new TextSessionRecord.Tab(
                str(o, "title"),
                str(o, "file"),
                str(o, "uri"),
                str(o, "rootOriginal"),
                str(o, "zipFile"),
                str(o, "zipEntry"),
                bool(o, "modified"),
                str(o, "textCharset"),
                bool(o, "textBom"),
                str(o, "readCharset"),
                bool(o, "readBom"),
                bool(o, "readOnly"),
                bool(o, "lightweight"),
                bool(o, "hasLongLine"),
                str(o, "charset"),
                bool(o, "pendingArchive"),
                str(o, "content"));
    }

    private static String str(Map<?, ?> o, String key) {
        Object v = o.get(key);
        if (v == null) return null;
        if (!(v instanceof String)) throw new IllegalArgumentException("Bad string field: " + key);
        return (String) v;
    }

    private static boolean bool(Map<?, ?> o, String key) {
        Object v = o.get(key);
        if (v == null) return false;
        if (!(v instanceof Boolean)) throw new IllegalArgumentException("Bad boolean field: " + key);
        return (Boolean) v;
    }

    private static int optInt(Object v, int fallback) {
        return v instanceof Number ? ((Number) v).intValue() : fallback;
    }

    private static String toJson(TextSessionRecord record) {
        StringBuilder sb = new StringBuilder(512);
        sb.append("{\"tabs\":[");
        for (int i = 0; i < record.tabs.size(); i++) {
            if (i > 0) sb.append(',');
            TextSessionRecord.Tab t = record.tabs.get(i);
            sb.append('{');
            putStr(sb, "title", t.title);
            putStr(sb, "file", t.path);
            putStr(sb, "uri", t.uri);
            putStr(sb, "rootOriginal", t.rootOriginal);
            putStr(sb, "zipFile", t.zipFile);
            putStr(sb, "zipEntry", t.zipEntry);
            putBool(sb, "modified", t.modified);
            putStr(sb, "textCharset", t.textCharset);
            putBool(sb, "textBom", t.textBom);
            putStr(sb, "readCharset", t.readCharset);
            putBool(sb, "readBom", t.readBom);
            putBool(sb, "readOnly", t.readOnly);
            putBool(sb, "lightweight", t.lightweight);
            putBool(sb, "hasLongLine", t.hasLongLine);
            putStr(sb, "charset", t.charset);
            putBool(sb, "pendingArchive", t.pendingArchive);
            putStr(sb, "content", t.content);
            sb.append('}');
        }
        sb.append("],\"current\":").append(record.currentIndex).append('}');
        return sb.toString();
    }

    private static void putStr(StringBuilder sb, String key, String value) {
        if (value == null) return;
        comma(sb);
        quote(sb, key);
        sb.append(':');
        quote(sb, value);
    }

    private static void putBool(StringBuilder sb, String key, boolean value) {
        comma(sb);
        quote(sb, key);
        sb.append(':').append(value);
    }

    private static void comma(StringBuilder sb) {
        if (sb.charAt(sb.length() - 1) != '{') sb.append(',');
    }

    private static void quote(StringBuilder sb, String s) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) {
                        sb.append("\\u");
                        for (int shift = 12; shift >= 0; shift -= 4) {
                            sb.append(Character.forDigit((c >> shift) & 0xf, 16));
                        }
                    } else {
                        sb.append(c);
                    }
            }
        }
        sb.append('"');
    }

    /** Parses standard JSON text with strict syntax checks. */
    private static final class JsonParser {
        private final String s;
        private int pos;

        JsonParser(String s) {
            this.s = s;
        }

        Object parse() {
            skipSpace();
            Object v = value(0);
            skipSpace();
            if (pos != s.length()) throw error("Trailing data");
            return v;
        }

        private Object value(int depth) {
            if (depth > 200) throw error("Too deep");
            skipSpace();
            if (pos >= s.length()) throw error("Unexpected end");
            char c = s.charAt(pos);
            switch (c) {
                case '{': return object(depth);
                case '[': return array(depth);
                case '"': return string();
                case 't': literal("true"); return Boolean.TRUE;
                case 'f': literal("false"); return Boolean.FALSE;
                case 'n': literal("null"); return null;
                default: return number();
            }
        }

        private Map<String, Object> object(int depth) {
            pos++;
            Map<String, Object> map = new LinkedHashMap<>();
            skipSpace();
            if (peek('}')) {
                pos++;
                return map;
            }
            while (true) {
                skipSpace();
                if (pos >= s.length() || s.charAt(pos) != '"') throw error("Expected key");
                String key = string();
                skipSpace();
                expect(':');
                map.put(key, value(depth + 1));
                skipSpace();
                if (peek('}')) {
                    pos++;
                    return map;
                }
                expect(',');
            }
        }

        private List<Object> array(int depth) {
            pos++;
            List<Object> list = new ArrayList<>();
            skipSpace();
            if (peek(']')) {
                pos++;
                return list;
            }
            while (true) {
                list.add(value(depth + 1));
                skipSpace();
                if (peek(']')) {
                    pos++;
                    return list;
                }
                expect(',');
            }
        }

        private String string() {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (pos < s.length()) {
                char c = s.charAt(pos++);
                if (c == '"') return sb.toString();
                if (c < 0x20) throw error("Unescaped control character");
                if (c != '\\') {
                    sb.append(c);
                    continue;
                }
                if (pos >= s.length()) throw error("Bad escape");
                char e = s.charAt(pos++);
                switch (e) {
                    case '"': sb.append('"'); break;
                    case '\\': sb.append('\\'); break;
                    case '/': sb.append('/'); break;
                    case 'b': sb.append('\b'); break;
                    case 'f': sb.append('\f'); break;
                    case 'n': sb.append('\n'); break;
                    case 'r': sb.append('\r'); break;
                    case 't': sb.append('\t'); break;
                    case 'u': sb.append(unicode()); break;
                    default: throw error("Bad escape");
                }
            }
            throw error("Unclosed string");
        }

        private char unicode() {
            if (pos + 4 > s.length()) throw error("Bad unicode escape");
            int v = 0;
            for (int i = 0; i < 4; i++) {
                int d = Character.digit(s.charAt(pos++), 16);
                if (d < 0) throw error("Bad unicode escape");
                v = (v << 4) | d;
            }
            return (char) v;
        }

        private Object number() {
            int start = pos;
            if (peek('-')) pos++;
            digits();
            boolean decimal = false;
            if (peek('.')) {
                decimal = true;
                pos++;
                digits();
            }
            if (peek('e') || peek('E')) {
                decimal = true;
                pos++;
                if (peek('+') || peek('-')) pos++;
                digits();
            }
            String token = s.substring(start, pos);
            try {
                return decimal ? (Object) Double.valueOf(token) : (Object) Long.valueOf(token);
            } catch (NumberFormatException e) {
                throw error("Bad number");
            }
        }

        private void digits() {
            int start = pos;
            while (pos < s.length() && Character.isDigit(s.charAt(pos))) pos++;
            if (start == pos) throw error("Expected digit");
        }

        private void literal(String word) {
            if (!s.startsWith(word, pos)) throw error("Bad literal");
            pos += word.length();
        }

        private void skipSpace() {
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if (c != ' ' && c != '\n' && c != '\r' && c != '\t') break;
                pos++;
            }
        }

        private boolean peek(char c) {
            return pos < s.length() && s.charAt(pos) == c;
        }

        private void expect(char c) {
            if (!peek(c)) throw error("Expected " + c);
            pos++;
        }

        private IllegalArgumentException error(String message) {
            return new IllegalArgumentException(message + " at " + pos);
        }
    }
}

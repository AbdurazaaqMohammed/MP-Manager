package io.github.abdurazaaqmohammed.domain.editor.text;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure Java codec for exporting and importing full translation entry lists
 * (key, source, translation, status) in JSON, CSV, and TXT formats.
 *
 * <p>MT Manager {@code .mtd} dictionary blocks are handled by
 * {@code SavedDictionaryHelper} at the UI boundary so the block parser is not
 * duplicated.</p>
 */
public final class TranslationEntriesCodec {

    public static final String STATUS_UNTRANSLATED = "untranslated";
    public static final String STATUS_TRANSLATED = "translated";
    public static final String STATUS_MODIFIED = "modified";

    public enum Format {
        JSON(".json", "application/json"),
        CSV(".csv", "text/csv"),
        TXT(".txt", "text/plain"),
        MTD(".mtd", "application/octet-stream");

        public final String extension;
        public final String mimeType;

        Format(String extension, String mimeType) {
            this.extension = extension;
            this.mimeType = mimeType;
        }
    }

    public static final class Entry {
        public final String key;
        public final String source;
        public final String translation;
        public final String status;

        public Entry(String key, String source, String translation, String status) {
            this.key = key == null ? "" : key;
            this.source = source == null ? "" : source;
            this.translation = translation == null ? "" : translation;
            this.status = status == null || status.isEmpty() ? STATUS_UNTRANSLATED : status;
        }
    }

    private TranslationEntriesCodec() {
    }

    public static Format detectFormat(String fileName, String content) {
        if (fileName != null) {
            String lower = fileName.toLowerCase(Locale.ROOT);
            if (lower.endsWith(".json")) return Format.JSON;
            if (lower.endsWith(".csv")) return Format.CSV;
            if (lower.endsWith(".mtd")) return Format.MTD;
            if (lower.endsWith(".txt")) return Format.TXT;
        }
        String sample = stripBom(content == null ? "" : content).trim();
        if (sample.startsWith("[")) {
            if (sample.length() > 1 && (sample.charAt(1) == '{' || Character.isWhitespace(sample.charAt(1))
                    || sample.charAt(1) == ']')) {
                if (sample.contains("\nSRC:") || sample.contains("\r\nSRC:")) {
                    return Format.TXT;
                }
                return Format.JSON;
            }
            return Format.TXT;
        }
        if (sample.startsWith("{")) {
            int firstQuote = sample.indexOf('"');
            int firstQuoteEnd = firstQuote >= 0 ? findClosingQuote(sample, firstQuote + 1) : -1;
            if (firstQuoteEnd > 0) {
                int next = skipWs(sample, firstQuoteEnd + 1);
                if (next < sample.length() && sample.charAt(next) == '"') {
                    return Format.MTD;
                }
            }
            return Format.JSON;
        }
        if (sample.startsWith("key,source,") || sample.startsWith("\"key\",\"source\",")) {
            return Format.CSV;
        }
        return Format.TXT;
    }

    // ------------------------------------------------------------------ JSON

    public static String encodeJson(List<Entry> entries) {
        StringBuilder sb = new StringBuilder("[");
        if (entries != null) {
            for (int i = 0; i < entries.size(); i++) {
                Entry e = entries.get(i);
                if (i > 0) sb.append(',');
                sb.append("\n  {\n    \"key\": \"").append(escapeJson(e.key))
                        .append("\",\n    \"source\": \"").append(escapeJson(e.source))
                        .append("\",\n    \"translation\": \"").append(escapeJson(e.translation))
                        .append("\",\n    \"status\": \"").append(escapeJson(e.status))
                        .append("\"\n  }");
            }
            if (!entries.isEmpty()) sb.append('\n');
        }
        sb.append("]\n");
        return sb.toString();
    }

    public static List<Entry> decodeJson(String raw) {
        List<Entry> out = new ArrayList<>();
        String s = stripBom(raw == null ? "" : raw);
        int[] pos = new int[]{skipWs(s, 0)};
        if (pos[0] >= s.length()) return out;
        char first = s.charAt(pos[0]);
        if (first == '[') {
            pos[0]++;
            int len = s.length();
            while (pos[0] < len) {
                pos[0] = skipWs(s, pos[0]);
                if (pos[0] >= len || s.charAt(pos[0]) == ']') break;
                if (s.charAt(pos[0]) == ',') {
                    pos[0]++;
                    continue;
                }
                if (s.charAt(pos[0]) == '{') {
                    Map<String, String> obj = readJsonObject(s, pos);
                    String key = firstNonNull(obj.get("key"), obj.get("id"), "");
                    String src = firstNonNull(obj.get("source"), obj.get("original"), "");
                    String tr = firstNonNull(obj.get("translation"), obj.get("target"), "");
                    String status = firstNonNull(obj.get("status"),
                            tr.isEmpty() ? STATUS_UNTRANSLATED : STATUS_TRANSLATED);
                    if (!key.isEmpty() || !src.isEmpty()) {
                        out.add(new Entry(key, src, tr, status));
                    }
                } else {
                    skipJsonValue(s, pos);
                }
            }
        } else if (first == '{') {
            Map<String, String> obj = readJsonObject(s, pos);
            for (Map.Entry<String, String> e : obj.entrySet()) {
                if (e.getKey() != null && !e.getKey().isEmpty()) {
                    String tr = e.getValue() == null ? "" : e.getValue();
                    out.add(new Entry("", e.getKey(), tr,
                            tr.isEmpty() ? STATUS_UNTRANSLATED : STATUS_TRANSLATED));
                }
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ CSV

    public static String encodeCsv(List<Entry> entries) {
        StringBuilder sb = new StringBuilder("\uFEFFkey,source,translation,status\n");
        if (entries != null) {
            for (Entry e : entries) {
                sb.append(escapeCsv(e.key)).append(',')
                        .append(escapeCsv(e.source)).append(',')
                        .append(escapeCsv(e.translation)).append(',')
                        .append(escapeCsv(e.status)).append('\n');
            }
        }
        return sb.toString();
    }

    public static List<Entry> decodeCsv(String raw) {
        List<Entry> out = new ArrayList<>();
        String s = stripBom(raw == null ? "" : raw);
        int len = s.length();
        int i = 0;
        boolean firstRow = true;
        while (i < len) {
            List<String> row = new ArrayList<>(4);
            StringBuilder cell = new StringBuilder();
            boolean inQuotes = false;
            boolean rowHasContent = false;
            while (i < len) {
                char c = s.charAt(i++);
                if (inQuotes) {
                    if (c == '"') {
                        if (i < len && s.charAt(i) == '"') {
                            cell.append('"');
                            i++;
                        } else {
                            inQuotes = false;
                        }
                    } else if (c == '\r') {
                        if (i < len && s.charAt(i) == '\n') i++;
                        cell.append('\n');
                    } else {
                        cell.append(c);
                    }
                    rowHasContent = true;
                } else if (c == '"' && cell.length() == 0) {
                    inQuotes = true;
                    rowHasContent = true;
                } else if (c == ',') {
                    row.add(cell.toString());
                    cell.setLength(0);
                    rowHasContent = true;
                } else if (c == '\r') {
                    if (i < len && s.charAt(i) == '\n') i++;
                    break;
                } else if (c == '\n') {
                    break;
                } else {
                    cell.append(c);
                    rowHasContent = true;
                }
            }
            if (!rowHasContent && cell.length() == 0 && row.isEmpty()) continue;
            row.add(cell.toString());
            if (firstRow) {
                firstRow = false;
                if (row.size() >= 2
                        && "key".equalsIgnoreCase(row.get(0).trim())
                        && "source".equalsIgnoreCase(row.get(1).trim())) {
                    continue;
                }
            }
            if (row.size() >= 3) {
                String key = row.get(0);
                String src = row.get(1);
                String tr = row.get(2);
                String status = row.size() >= 4 ? row.get(3)
                        : (tr.isEmpty() ? STATUS_UNTRANSLATED : STATUS_TRANSLATED);
                out.add(new Entry(key, src, tr, status));
            } else if (row.size() == 2) {
                String src = row.get(0);
                String tr = row.get(1);
                out.add(new Entry("", src, tr,
                        tr.isEmpty() ? STATUS_UNTRANSLATED : STATUS_TRANSLATED));
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ TXT

    public static String encodeTxt(List<Entry> entries) {
        StringBuilder sb = new StringBuilder();
        if (entries != null) {
            for (int i = 0; i < entries.size(); i++) {
                Entry e = entries.get(i);
                if (i > 0) sb.append('\n');
                sb.append('[').append(escapeTxtKey(e.key)).append("] # ").append(e.status).append('\n');
                sb.append("SRC: ").append(escapeTxtValue(e.source)).append('\n');
                sb.append("TR: ").append(escapeTxtValue(e.translation)).append('\n');
            }
        }
        return sb.toString();
    }

    public static List<Entry> decodeTxt(String raw) {
        List<Entry> out = new ArrayList<>();
        String s = stripBom(raw == null ? "" : raw);
        String[] lines = s.split("\\r?\\n", -1);
        String key = "";
        String status = STATUS_UNTRANSLATED;
        String src = null;
        String tr = null;
        boolean inBlock = false;
        for (String line : lines) {
            if (line.startsWith("[")) {
                if (inBlock && src != null) {
                    out.add(new Entry(key, src, tr == null ? "" : tr, status));
                }
                int close = findUnescapedBracket(line);
                if (close > 0) {
                    key = unescapeTxtValue(line.substring(1, close));
                    int hash = line.indexOf('#', close + 1);
                    status = hash >= 0 ? line.substring(hash + 1).trim() : STATUS_UNTRANSLATED;
                    src = null;
                    tr = null;
                    inBlock = true;
                    continue;
                }
            }
            if (line.startsWith("SRC: ")) {
                src = unescapeTxtValue(line.substring(5));
                inBlock = true;
            } else if (line.equals("SRC:")) {
                src = "";
                inBlock = true;
            } else if (line.startsWith("TR: ")) {
                tr = unescapeTxtValue(line.substring(4));
                inBlock = true;
            } else if (line.equals("TR:")) {
                tr = "";
                inBlock = true;
            }
        }
        if (inBlock && src != null) {
            out.add(new Entry(key, src, tr == null ? "" : tr, status));
        }
        return out;
    }

    // ------------------------------------------------------------------ helpers

    private static String stripBom(String s) {
        return !s.isEmpty() && s.charAt(0) == '\uFEFF' ? s.substring(1) : s;
    }

    private static String firstNonNull(String a, String b) {
        return a != null ? a : b;
    }

    private static String firstNonNull(String a, String b, String fallback) {
        if (a != null) return a;
        return b != null ? b : fallback;
    }

    private static String escapeCsv(String s) {
        if (s == null) return "";
        boolean quote = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == ',' || c == '"' || c == '\n' || c == '\r') {
                quote = true;
                break;
            }
        }
        return quote ? "\"" + s.replace("\"", "\"\"") + "\"" : s;
    }

    private static String escapeTxtKey(String s) {
        return s == null ? "" : escapeTxtValue(s).replace("[", "\\[").replace("]", "\\]");
    }

    private static String escapeTxtValue(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 4);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default: sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String unescapeTxtValue(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char next = s.charAt(++i);
                switch (next) {
                    case 'n': sb.append('\n'); break;
                    case 'r': sb.append('\r'); break;
                    case 't': sb.append('\t'); break;
                    case '\\': sb.append('\\'); break;
                    case '[': sb.append('['); break;
                    case ']': sb.append(']'); break;
                    default: sb.append(next);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static int findUnescapedBracket(String line) {
        for (int i = 1; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '\\') {
                i++;
                continue;
            }
            if (c == ']') return i;
        }
        return -1;
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                default:
                    if (c < 0x20) sb.append(String.format(Locale.US, "\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        return sb.toString();
    }

    private static Map<String, String> readJsonObject(String s, int[] pos) {
        Map<String, String> out = new LinkedHashMap<>();
        int len = s.length();
        if (pos[0] >= len || s.charAt(pos[0]) != '{') return out;
        pos[0]++;
        while (pos[0] < len) {
            pos[0] = skipWs(s, pos[0]);
            if (pos[0] >= len || s.charAt(pos[0]) == '}') {
                if (pos[0] < len) pos[0]++;
                return out;
            }
            if (s.charAt(pos[0]) == ',') {
                pos[0]++;
                continue;
            }
            if (s.charAt(pos[0]) != '"') {
                pos[0]++;
                continue;
            }
            String key = readJsonString(s, pos);
            if (key == null) return out;
            pos[0] = skipWs(s, pos[0]);
            if (pos[0] >= len || s.charAt(pos[0]) != ':') return out;
            pos[0] = skipWs(s, pos[0] + 1);
            if (pos[0] < len && s.charAt(pos[0]) == '"') {
                String val = readJsonString(s, pos);
                if (val != null) out.put(key, val);
            } else {
                skipJsonValue(s, pos);
            }
        }
        return out;
    }

    private static String readJsonString(String s, int[] pos) {
        int len = s.length();
        int idx = skipWs(s, pos[0]);
        if (idx >= len || s.charAt(idx) != '"') {
            pos[0] = idx;
            return null;
        }
        idx++;
        StringBuilder sb = new StringBuilder();
        while (idx < len) {
            char c = s.charAt(idx++);
            if (c == '"') {
                pos[0] = idx;
                return sb.toString();
            }
            if (c == '\\' && idx < len) {
                char esc = s.charAt(idx++);
                switch (esc) {
                    case 'n': sb.append('\n'); break;
                    case 'r': sb.append('\r'); break;
                    case 't': sb.append('\t'); break;
                    case 'b': sb.append('\b'); break;
                    case 'f': sb.append('\f'); break;
                    case '\\': sb.append('\\'); break;
                    case '/': sb.append('/'); break;
                    case '"': sb.append('"'); break;
                    case 'u':
                        if (idx + 4 <= len) {
                            try {
                                sb.append((char) Integer.parseInt(s.substring(idx, idx + 4), 16));
                                idx += 4;
                            } catch (NumberFormatException ignored) {
                                sb.append("\\u");
                            }
                        } else {
                            sb.append("\\u");
                        }
                        break;
                    default: sb.append(esc);
                }
            } else {
                sb.append(c);
            }
        }
        pos[0] = idx;
        return null;
    }

    private static void skipJsonValue(String s, int[] pos) {
        int len = s.length();
        pos[0] = skipWs(s, pos[0]);
        if (pos[0] >= len) return;
        char ch = s.charAt(pos[0]);
        if (ch == '"') {
            readJsonString(s, pos);
            return;
        }
        if (ch == '{' || ch == '[') {
            char close = ch == '{' ? '}' : ']';
            int depth = 1;
            pos[0]++;
            while (pos[0] < len && depth > 0) {
                char c = s.charAt(pos[0]);
                if (c == '"') {
                    readJsonString(s, pos);
                    continue;
                }
                if (c == ch) depth++;
                else if (c == close) depth--;
                pos[0]++;
            }
            return;
        }
        int start = pos[0];
        while (pos[0] < len) {
            char c = s.charAt(pos[0]);
            if (c == ',' || c == '}' || c == ']') {
                if (pos[0] == start) pos[0]++;
                return;
            }
            pos[0]++;
        }
    }

    private static int findClosingQuote(String s, int start) {
        if (start <= 0) return -1;
        for (int i = start; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\') {
                i++;
                continue;
            }
            if (c == '"') return i;
        }
        return -1;
    }

    /** Skips JSON whitespace at {@code idx}. Shared with dictionary block parsing. */
    public static int skipWs(String s, int idx) {
        int len = s.length();
        while (idx < len && Character.isWhitespace(s.charAt(idx))) idx++;
        return idx;
    }
}

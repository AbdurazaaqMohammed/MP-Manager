package io.github.abdurazaaqmohammed.domain.translation;

import io.github.abdurazaaqmohammed.domain.editor.text.TranslationEntriesCodec;

import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Loads and matches locally saved translation dictionaries ({@code .json} and MT Manager
 * {@code .mtd} blocks) for offline lookup inside {@code TranslationModeActivity}.
 */
public final class SavedDictionaryHelper {

    public static final String ALL_DICTIONARIES = "__all__";

    private SavedDictionaryHelper() {
    }

    public static boolean isDictionaryFile(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".json") || lower.endsWith(".mtd");
    }

    /** Lists every {@code .json} and {@code .mtd} dictionary in {@code dir}, sorted by name. */
    public static List<File> listAllDictionaries(File dir) {
        List<File> out = new ArrayList<>();
        if (dir == null || !dir.isDirectory()) return out;
        File[] files = dir.listFiles();
        if (files == null) return out;
        for (File f : files) {
            if (f != null && f.isFile() && isDictionaryFile(f.getName())) {
                out.add(f);
            }
        }
        Collections.sort(out, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    /**
     * Lists every {@code .json} and {@code .mtd} dictionary in {@code dir}, putting dictionaries
     * matching {@code preferredPrefix + "_"} first so the active file's dictionaries appear at the top.
     */
    public static List<File> listAllDictionariesPrioritized(File dir, String preferredPrefix) {
        List<File> all = listAllDictionaries(dir);
        if (preferredPrefix == null || preferredPrefix.isEmpty() || all.size() <= 1) return all;
        String matchPrefix = preferredPrefix.toLowerCase(Locale.ROOT) + "_";
        List<File> preferred = new ArrayList<>();
        List<File> others = new ArrayList<>();
        for (File f : all) {
            if (f.getName().toLowerCase(Locale.ROOT).startsWith(matchPrefix)) {
                preferred.add(f);
            } else {
                others.add(f);
            }
        }
        preferred.addAll(others);
        return preferred;
    }

    /**
     * Loads either a specific saved dictionary file or merges every dictionary inside {@code dir}.
     * When merging all files, entries whose filename includes {@code _<targetLanguage>.} are layered
     * last so active target-language dictionaries win on key collisions.
     */
    public static Map<String, String> loadDictionaries(
            File dir, String selectedFileName, String targetLanguage) {
        Map<String, String> merged = new LinkedHashMap<>();
        if (dir == null || !dir.isDirectory()) return merged;

        if (selectedFileName != null && !selectedFileName.isEmpty()
                && !ALL_DICTIONARIES.equals(selectedFileName)) {
            File specific = new File(dir, selectedFileName);
            if (specific.isFile()) {
                merged.putAll(parseFile(specific));
            }
            return merged;
        }

        List<File> files = listAllDictionaries(dir);
        if (files.isEmpty()) return merged;

        String normLang = targetLanguage == null || targetLanguage.trim().isEmpty()
                ? null : targetLanguage.trim().toLowerCase(Locale.ROOT);
        String langTagDot = normLang == null ? null : ("_" + normLang + ".");
        String langTagDash = normLang == null ? null : ("_" + normLang + "-");
        List<File> fallback = new ArrayList<>();
        List<File> matchingLang = new ArrayList<>();
        for (File f : files) {
            String lower = f.getName().toLowerCase(Locale.ROOT);
            if (normLang != null && (lower.contains(langTagDot) || lower.contains(langTagDash))) {
                matchingLang.add(f);
            } else {
                fallback.add(f);
            }
        }
        for (File f : fallback) merged.putAll(parseFile(f));
        for (File f : matchingLang) merged.putAll(parseFile(f));
        return merged;
    }

    public static Map<String, String> parseFile(File file) {
        if (file == null || !file.isFile()) return new LinkedHashMap<>();
        try {
            String content = readUtf8(file);
            String lower = file.getName().toLowerCase(Locale.ROOT);
            if (lower.endsWith(".mtd")) {
                return parseMtd(content);
            }
            return parseJson(content);
        } catch (Exception ignored) {
            return new LinkedHashMap<>();
        }
    }

    /**
     * Parses both flat key/value JSON dictionaries and array-of-objects
     * {@code [{"source": "...", "target": "..."}]} exports without requiring {@code org.json}.
     */
    public static Map<String, String> parseJson(String content) {
        Map<String, String> map = new LinkedHashMap<>();
        if (content == null || content.isEmpty()) return map;
        int[] pos = new int[]{0};
        int start = TranslationEntriesCodec.skipWs(content, pos[0]);
        if (start >= content.length()) return map;
        pos[0] = start;
        char first = content.charAt(start);
        if (first == '{') {
            parseJsonObjectMap(content, pos, map);
        } else if (first == '[') {
            parseJsonArray(content, pos, map);
        }
        return map;
    }

    private static void parseJsonArray(String s, int[] pos, Map<String, String> out) {
        int len = s.length();
        pos[0]++; // skip '['
        while (pos[0] < len) {
            int i = TranslationEntriesCodec.skipWs(s, pos[0]);
            pos[0] = i;
            if (i >= len || s.charAt(i) == ']') {
                if (i < len) pos[0]++;
                return;
            }
            if (s.charAt(i) == ',') {
                pos[0]++;
                continue;
            }
            if (s.charAt(i) == '{') {
                Map<String, String> entry = new LinkedHashMap<>();
                parseJsonObjectMap(s, pos, entry);
                String src = entry.get("source");
                String dst = entry.get("target");
                if (src != null && !src.isEmpty() && dst != null && !dst.isEmpty()) {
                    out.put(src, dst);
                }
            } else {
                skipJsonValue(s, pos);
            }
        }
    }

    private static void parseJsonObjectMap(String s, int[] pos, Map<String, String> out) {
        int len = s.length();
        if (pos[0] >= len || s.charAt(pos[0]) != '{') return;
        pos[0]++; // skip '{'
        while (pos[0] < len) {
            int i = TranslationEntriesCodec.skipWs(s, pos[0]);
            pos[0] = i;
            if (i >= len || s.charAt(i) == '}') {
                if (i < len) pos[0]++;
                return;
            }
            if (s.charAt(i) == ',') {
                pos[0]++;
                continue;
            }
            if (s.charAt(i) != '"') {
                pos[0]++;
                continue;
            }
            String key = readQuotedToken(s, pos);
            if (key == null) return;
            i = TranslationEntriesCodec.skipWs(s, pos[0]);
            if (i >= len || s.charAt(i) != ':') {
                pos[0] = i;
                return;
            }
            pos[0] = TranslationEntriesCodec.skipWs(s, i + 1);
            if (pos[0] < len && s.charAt(pos[0]) == '"') {
                String val = readQuotedToken(s, pos);
                if (val != null && !key.isEmpty() && !val.isEmpty()) {
                    out.put(key, val);
                }
            } else {
                skipJsonValue(s, pos);
            }
        }
    }

    private static void skipJsonValue(String s, int[] pos) {
        int len = s.length();
        int i = TranslationEntriesCodec.skipWs(s, pos[0]);
        pos[0] = i;
        if (i >= len) return;
        char ch = s.charAt(i);
        if (ch == '"') {
            readQuotedToken(s, pos);
            return;
        }
        if (ch == '{' || ch == '[') {
            char closeChar = ch == '{' ? '}' : ']';
            int depth = 1;
            pos[0] = i + 1;
            while (pos[0] < len && depth > 0) {
                char c = s.charAt(pos[0]);
                if (c == '"') {
                    readQuotedToken(s, pos);
                    continue;
                }
                if (c == ch) depth++;
                else if (c == closeChar) depth--;
                pos[0]++;
            }
            return;
        }
        while (pos[0] < len) {
            char c = s.charAt(pos[0]);
            if (c == ',' || c == '}' || c == ']') return;
            pos[0]++;
        }
    }

    /** Parses MT Manager {@code .mtd} blocks: {@code { "source" "translation" }}. */
    public static Map<String, String> parseMtd(String content) {
        Map<String, String> map = new LinkedHashMap<>();
        if (content == null || content.isEmpty()) return map;
        int len = content.length();
        int i = 0;
        while (i < len) {
            int open = content.indexOf('{', i);
            if (open == -1) break;
            int[] pos = new int[]{open + 1};
            String src = readQuotedToken(content, pos);
            if (src == null) {
                i = open + 1;
                continue;
            }
            String dst = readQuotedToken(content, pos);
            int close = content.indexOf('}', pos[0]);
            if (dst != null && !src.isEmpty() && !dst.isEmpty()) {
                map.put(src, dst);
            }
            i = close >= 0 ? close + 1 : pos[0];
        }
        return map;
    }

    /** Returns only those target strings that have a non-empty entry in {@code dictionary}. */
    public static Map<String, String> matchTargets(
            Map<String, String> dictionary, List<String> targets) {
        Map<String, String> matched = new LinkedHashMap<>();
        if (dictionary == null || dictionary.isEmpty() || targets == null || targets.isEmpty()) {
            return matched;
        }
        for (String src : targets) {
            if (src == null) continue;
            String tr = dictionary.get(src);
            if (tr != null && !tr.isEmpty()) {
                matched.put(src, tr);
            }
        }
        return matched;
    }

    /** Appends one MT Manager {@code .mtd} translation block to {@code out}. */
    public static void appendMtdBlock(Appendable out, String source, String target) throws IOException {
        out.append("{\n\"")
                .append(escapeMtdString(source))
                .append("\"\n\"")
                .append(escapeMtdString(target))
                .append("\"\n}\n");
    }

    /** Writes {@code entries} to {@code outFile} in UTF-8 MT Manager {@code .mtd} format. */
    public static void writeMtdFile(File outFile, Map<String, String> entries) throws IOException {
        try (BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(
                new FileOutputStream(outFile), StandardCharsets.UTF_8))) {
            if (entries != null) {
                for (Map.Entry<String, String> e : entries.entrySet()) {
                    if (e.getKey() == null) continue;
                    appendMtdBlock(writer, e.getKey(), e.getValue() == null ? "" : e.getValue());
                }
            }
        }
    }

    /** Writes {@code entries} as a flat UTF-8 JSON object mapping {@code source -> target}. */
    public static void writeJsonMapFile(File outFile, Map<String, String> entries) throws IOException {
        StringBuilder sb = new StringBuilder("{\n");
        if (entries != null && !entries.isEmpty()) {
            boolean first = true;
            for (Map.Entry<String, String> e : entries.entrySet()) {
                if (e.getKey() == null) continue;
                if (!first) sb.append(",\n");
                first = false;
                sb.append("  \"")
                        .append(escapeJsonString(e.getKey()))
                        .append("\": \"")
                        .append(escapeJsonString(e.getValue() == null ? "" : e.getValue()))
                        .append('"');
            }
            sb.append('\n');
        }
        sb.append("}\n");
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            fos.write(sb.toString().getBytes(StandardCharsets.UTF_8));
        }
    }

    /** Escapes a string for MT Manager {@code .mtd} blocks. */
    public static String escapeMtdString(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    /** Escapes a string for JSON string literals, including control characters. */
    public static String escapeJsonString(String s) {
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

    private static String readQuotedToken(String s, int[] pos) {
        int len = s.length();
        int idx = TranslationEntriesCodec.skipWs(s, pos[0]);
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
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    case 'b' -> sb.append('\b');
                    case 'f' -> sb.append('\f');
                    case '\\' -> sb.append('\\');
                    case '/' -> sb.append('/');
                    case '"' -> sb.append('"');
                    case 'u' -> {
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
                    }
                    default -> sb.append(esc);
                }
            } else {
                sb.append(c);
            }
        }
        pos[0] = idx;
        return null;
    }

    private static String readUtf8(File file) throws IOException {
        try (FileInputStream in = new FileInputStream(file);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }
}

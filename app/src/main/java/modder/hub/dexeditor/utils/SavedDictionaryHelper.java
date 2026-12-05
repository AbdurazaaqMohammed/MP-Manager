package modder.hub.dexeditor.utils;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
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

        String langTag = targetLanguage == null || targetLanguage.trim().isEmpty()
                ? null : ("_" + targetLanguage.trim().toLowerCase(Locale.ROOT) + ".");
        List<File> fallback = new ArrayList<>();
        List<File> matchingLang = new ArrayList<>();
        for (File f : files) {
            if (langTag != null && f.getName().toLowerCase(Locale.ROOT).contains(langTag)) {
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
        int start = skipWs(content, pos[0]);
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
            int i = skipWs(s, pos[0]);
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
            int i = skipWs(s, pos[0]);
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
            i = skipWs(s, pos[0]);
            if (i >= len || s.charAt(i) != ':') {
                pos[0] = i;
                return;
            }
            pos[0] = skipWs(s, i + 1);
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
        int i = skipWs(s, pos[0]);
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
            String dst = src == null ? null : readQuotedToken(content, pos);
            int close = content.indexOf('}', pos[0]);
            if (src != null && dst != null && !src.isEmpty() && !dst.isEmpty()) {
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

    private static int skipWs(String s, int idx) {
        int len = s.length();
        while (idx < len && Character.isWhitespace(s.charAt(idx))) idx++;
        return idx;
    }

    private static String readQuotedToken(String s, int[] pos) {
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

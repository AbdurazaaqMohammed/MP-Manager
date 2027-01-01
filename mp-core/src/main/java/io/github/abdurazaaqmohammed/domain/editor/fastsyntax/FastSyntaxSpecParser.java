package io.github.abdurazaaqmohammed.domain.editor.fastsyntax;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Minimal pure-Java JSON parser for compact syntax definitions.
 * Avoids Android's stubbed org.json dependency so specs parse identically in JVM tests.
 */
public final class FastSyntaxSpecParser {

    private final String src;
    private int pos;

    private FastSyntaxSpecParser(String src) {
        this.src = src;
    }

    public static FastSyntaxSpec parse(String json) {
        if (json == null || json.isEmpty()) {
            throw new IllegalArgumentException("Empty syntax specification");
        }
        FastSyntaxSpecParser parser = new FastSyntaxSpecParser(json);
        Object root = parser.readValue();
        parser.skipWs();
        if (parser.pos < json.length()) {
            throw parser.error("Unexpected trailing content");
        }
        if (!(root instanceof Map<?, ?> rawMap)) {
            throw new IllegalArgumentException("Syntax specification must be a JSON object");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> m = (Map<String, Object>) rawMap;
        FastSyntaxSpec.Builder b = new FastSyntaxSpec.Builder();
        b.name = str(m, "name", "");
        b.scopeName = str(m, "scopeName", "");
        b.mode = str(m, "mode", "generic").toLowerCase(Locale.ROOT);
        b.caseInsensitive = bool(m, "caseInsensitive", false);
        b.hashPreprocessor = bool(m, "hashPreprocessor", false);
        b.doubleQuoteString = bool(m, "doubleQuoteString", true);
        b.singleQuoteString = bool(m, "singleQuoteString", false);
        b.singleQuoteChar = bool(m, "singleQuoteChar", false);
        b.backtickStrings = bool(m, "backtickStrings", false);
        b.tripleStrings = bool(m, "tripleStrings", false);
        b.rawStrings = bool(m, "rawStrings", false);
        b.regexLiterals = bool(m, "regexLiterals", false);
        b.multilineStrings = bool(m, "multilineStrings", false);
        b.shellDollarVars = bool(m, "shellDollarVars", false);
        b.annotations = bool(m, "annotations", false);
        b.decoratorAt = bool(m, "decoratorAt", false);
        b.dollarIdent = bool(m, "dollarIdent", false);
        b.hyphenIdent = bool(m, "hyphenIdent", false);
        b.highlightFuncCalls = bool(m, "highlightFuncCalls", true);
        b.rustLifetimes = bool(m, "rustLifetimes", false);
        b.luaLongBrackets = bool(m, "luaLongBrackets", false);
        b.braceIndent = bool(m, "braceIndent", true);
        b.colonIndent = bool(m, "colonIndent", false);
        b.numberSuffixes = str(m, "numberSuffixes", "");
        b.lineComments = strArray(m, "lineComments");
        b.blockComments = blockComments(m);
        b.keywords = wordSet(m, "keywords", b.caseInsensitive);
        b.keywords2 = wordSet(m, "keywords2", b.caseInsensitive);
        b.constants = wordSet(m, "constants", b.caseInsensitive);
        b.types = wordSet(m, "types", b.caseInsensitive);
        b.builtins = wordSet(m, "builtins", b.caseInsensitive);
        b.wordOperators = wordSet(m, "wordOperators", b.caseInsensitive);
        b.styleOverrides = styleOverrides(m);
        return new FastSyntaxSpec(b);
    }

    private static String str(Map<String, Object> m, String key, String def) {
        Object v = m.get(key);
        return v instanceof String s ? s : def;
    }

    private static boolean bool(Map<String, Object> m, String key, boolean def) {
        Object v = m.get(key);
        return v instanceof Boolean bl ? bl : def;
    }

    private static String[] strArray(Map<String, Object> m, String key) {
        Object v = m.get(key);
        if (!(v instanceof List<?> list) || list.isEmpty()) return new String[0];
        List<String> out = new ArrayList<>(list.size());
        for (Object item : list) {
            if (item instanceof String s && !s.isEmpty()) out.add(s);
        }
        return out.toArray(new String[0]);
    }

    private static Set<String> wordSet(Map<String, Object> m, String key, boolean lower) {
        Object v = m.get(key);
        String flat = v instanceof String s ? s : null;
        if (flat == null || flat.isEmpty()) return Collections.emptySet();
        Set<String> set = new HashSet<>();
        int n = flat.length();
        int i = 0;
        while (i < n) {
            while (i < n && flat.charAt(i) <= ' ') i++;
            int start = i;
            while (i < n && flat.charAt(i) > ' ') i++;
            if (i > start) {
                String w = flat.substring(start, i);
                set.add(lower ? w.toLowerCase(Locale.ROOT) : w);
            }
        }
        return Collections.unmodifiableSet(set);
    }

    private static FastSyntaxSpec.BlockComment[] blockComments(Map<String, Object> m) {
        Object v = m.get("blockComments");
        if (!(v instanceof List<?> list) || list.isEmpty()) {
            return new FastSyntaxSpec.BlockComment[0];
        }
        List<FastSyntaxSpec.BlockComment> out = new ArrayList<>(list.size());
        for (Object item : list) {
            if (!(item instanceof Map<?, ?> bm)) continue;
            @SuppressWarnings("unchecked")
            Map<String, Object> cm = (Map<String, Object>) bm;
            String start = str(cm, "start", "");
            String end = str(cm, "end", "");
            if (!start.isEmpty() && !end.isEmpty()) {
                out.add(new FastSyntaxSpec.BlockComment(start, end, bool(cm, "nested", false)));
            }
        }
        return out.toArray(new FastSyntaxSpec.BlockComment[0]);
    }

    private static FastSyntaxSpec.StyleOverride[] styleOverrides(Map<String, Object> m) {
        Object v = m.get("styles");
        if (!(v instanceof Map<?, ?> sm) || sm.isEmpty()) {
            return new FastSyntaxSpec.StyleOverride[0];
        }
        List<FastSyntaxSpec.StyleOverride> out = new ArrayList<>(sm.size());
        for (Map.Entry<?, ?> entry : sm.entrySet()) {
            int styleId = FastSyntaxStyle.fromName(String.valueOf(entry.getKey()));
            if (styleId < 0 || !(entry.getValue() instanceof Map<?, ?> vm)) continue;
            @SuppressWarnings("unchecked")
            Map<String, Object> cfg = (Map<String, Object>) vm;
            int dayFg = parseColor(str(cfg, "day", ""), 0);
            int nightFg = parseColor(str(cfg, "night", ""), dayFg);
            int flags = 0;
            if (bool(cfg, "bold", false)) flags |= FastSyntaxStyle.FLAG_BOLD;
            if (bool(cfg, "italic", false)) flags |= FastSyntaxStyle.FLAG_ITALIC;
            out.add(new FastSyntaxSpec.StyleOverride(styleId, dayFg, nightFg, flags));
        }
        return out.toArray(new FastSyntaxSpec.StyleOverride[0]);
    }

    private static int parseColor(String hex, int fallback) {
        if (hex == null || hex.isEmpty()) return fallback;
        String clean = hex.startsWith("#") ? hex.substring(1) : hex;
        try {
            long val = Long.parseLong(clean, 16);
            if (clean.length() == 6) return (int) (0xFF000000L | val);
            if (clean.length() == 8) return (int) val;
        } catch (NumberFormatException ignored) {
        }
        return fallback;
    }

    private void skipWs() {
        while (pos < src.length()) {
            char c = src.charAt(pos);
            if (c == ' ' || c == '\t' || c == '\r' || c == '\n') pos++;
            else break;
        }
    }

    private Object readValue() {
        skipWs();
        if (pos >= src.length()) throw error("Unexpected end of JSON");
        char c = src.charAt(pos);
        if (c == '{') return readObject();
        if (c == '[') return readArray();
        if (c == '"') return readString();
        if (c == 't') return readLiteral("true", Boolean.TRUE);
        if (c == 'f') return readLiteral("false", Boolean.FALSE);
        if (c == 'n') return readLiteral("null", null);
        if (c == '-' || (c >= '0' && c <= '9')) return readNumber();
        throw error("Unexpected char '" + c + "'");
    }

    private Map<String, Object> readObject() {
        pos++; // '{'
        Map<String, Object> map = new HashMap<>();
        skipWs();
        if (pos < src.length() && src.charAt(pos) == '}') {
            pos++;
            return map;
        }
        while (pos < src.length()) {
            skipWs();
            if (pos >= src.length() || src.charAt(pos) != '"') throw error("Expected object key");
            String key = readString();
            skipWs();
            if (pos >= src.length() || src.charAt(pos) != ':') throw error("Expected ':'");
            pos++;
            map.put(key, readValue());
            skipWs();
            if (pos < src.length() && src.charAt(pos) == ',') {
                pos++;
                continue;
            }
            if (pos < src.length() && src.charAt(pos) == '}') {
                pos++;
                return map;
            }
            throw error("Expected ',' or '}'");
        }
        throw error("Unterminated object");
    }

    private List<Object> readArray() {
        pos++; // '['
        List<Object> list = new ArrayList<>();
        skipWs();
        if (pos < src.length() && src.charAt(pos) == ']') {
            pos++;
            return list;
        }
        while (pos < src.length()) {
            list.add(readValue());
            skipWs();
            if (pos < src.length() && src.charAt(pos) == ',') {
                pos++;
                continue;
            }
            if (pos < src.length() && src.charAt(pos) == ']') {
                pos++;
                return list;
            }
            throw error("Expected ',' or ']'");
        }
        throw error("Unterminated array");
    }

    private String readString() {
        pos++; // '"'
        StringBuilder sb = new StringBuilder();
        while (pos < src.length()) {
            char c = src.charAt(pos++);
            if (c == '"') return sb.toString();
            if (c == '\\') {
                if (pos >= src.length()) throw error("Unterminated escape");
                char e = src.charAt(pos++);
                switch (e) {
                    case '"': sb.append('"'); break;
                    case '\\': sb.append('\\'); break;
                    case '/': sb.append('/'); break;
                    case 'b': sb.append('\b'); break;
                    case 'f': sb.append('\f'); break;
                    case 'n': sb.append('\n'); break;
                    case 'r': sb.append('\r'); break;
                    case 't': sb.append('\t'); break;
                    case 'u':
                        if (pos + 4 > src.length()) throw error("Invalid \\u escape");
                        sb.append((char) Integer.parseInt(src.substring(pos, pos + 4), 16));
                        pos += 4;
                        break;
                    default: throw error("Unknown escape \\" + e);
                }
            } else {
                sb.append(c);
            }
        }
        throw error("Unterminated string");
    }

    private Object readLiteral(String lit, Object val) {
        if (!src.startsWith(lit, pos)) throw error("Expected " + lit);
        pos += lit.length();
        return val;
    }

    private Number readNumber() {
        int start = pos;
        if (src.charAt(pos) == '-') pos++;
        while (pos < src.length() && src.charAt(pos) >= '0' && src.charAt(pos) <= '9') pos++;
        if (pos < src.length() && src.charAt(pos) == '.') {
            pos++;
            while (pos < src.length() && src.charAt(pos) >= '0' && src.charAt(pos) <= '9') pos++;
        }
        return Double.parseDouble(src.substring(start, pos));
    }

    private IllegalArgumentException error(String msg) {
        return new IllegalArgumentException(msg + " at " + pos);
    }
}

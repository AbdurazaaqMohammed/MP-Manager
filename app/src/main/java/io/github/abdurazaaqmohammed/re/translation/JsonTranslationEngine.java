package io.github.abdurazaaqmohammed.re.translation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.re.api.TextTranslationDocument;

/**
 * Parses raw JSON text to extract translatable string values in appearance
 * order and writes translated strings back in-place, leaving keys, numbers,
 * booleans, indentation, and compact arrays (such as RPG Maker map arrays)
 * untouched byte-for-byte.
 */
public final class JsonTranslationEngine {

    private static final int CTX_OBJ_KEY_OR_END = 0;
    private static final int CTX_OBJ_COLON = 1;
    private static final int CTX_OBJ_VALUE = 2;
    private static final int CTX_OBJ_COMMA_OR_END = 3;
    private static final int CTX_ARR_VALUE_OR_END = 4;
    private static final int CTX_ARR_COMMA_OR_END = 5;

    /** Immutable byte-exact slice [startQuote, endQuote] for one JSON string value. */
    public static final class StringSpan {
        public final int startQuote;
        public final int endQuote;
        public final String value;

        StringSpan(int startQuote, int endQuote, String value) {
            this.startQuote = startQuote;
            this.endQuote = endQuote;
            this.value = value;
        }
    }

    /** Result of applying translations to a parsed {@link Document}. */
    public static final class ApplyResult {
        public final String jsonText;
        public final int replacedOccurrences;

        ApplyResult(String jsonText, int replacedOccurrences) {
            this.jsonText = jsonText;
            this.replacedOccurrences = replacedOccurrences;
        }
    }

    /** Parsed JSON document retaining original text, value spans, and ordered unique strings. */
    public static final class Document implements TextTranslationDocument {
        private final String rawJson;
        private final List<StringSpan> spans;
        private final List<String> uniqueStrings;

        Document(String rawJson, List<StringSpan> spans, List<String> uniqueStrings) {
            this.rawJson = rawJson;
            this.spans = Collections.unmodifiableList(spans);
            this.uniqueStrings = Collections.unmodifiableList(uniqueStrings);
        }

        @Override
        public List<String> getUniqueStrings() {
            return uniqueStrings;
        }

        public List<StringSpan> getSpans() {
            return spans;
        }

        @Override
        public ApplyTextResult applyTextTranslations(Map<String, String> translations) {
            ApplyResult r = applyTranslations(translations);
            return new ApplyTextResult(r.jsonText, r.replacedOccurrences);
        }

        public ApplyResult applyTranslations(Map<String, String> translations) {
            if (translations.isEmpty() || spans.isEmpty()) {
                return new ApplyResult(rawJson, 0);
            }
            StringBuilder out = new StringBuilder(rawJson.length() + 128);
            int cursor = 0;
            int replaced = 0;
            for (StringSpan span : spans) {
                String replacement = translations.get(span.value);
                if (replacement != null && !replacement.equals(span.value)) {
                    out.append(rawJson, cursor, span.startQuote);
                    appendJsonEscapedString(out, replacement);
                    cursor = span.endQuote + 1;
                    replaced++;
                }
            }
            if (replaced == 0) {
                return new ApplyResult(rawJson, 0);
            }
            out.append(rawJson, cursor, rawJson.length());
            return new ApplyResult(out.toString(), replaced);
        }
    }

    private JsonTranslationEngine() {}

    /**
     * Scans {@code rawJson} and extracts all non-empty string literal values
     * in exact document order while ignoring object property keys.
     */
    public static Document parse(String rawJson) {
        final int len = rawJson.length();
        int i = 0;
        if (len > 0 && rawJson.charAt(0) == '\uFEFF') i = 1;
        i = skipWhitespace(rawJson, i, len);
        if (i >= len) {
            throw new IllegalArgumentException("Empty JSON input");
        }

        List<StringSpan> spans = new ArrayList<>();
        LinkedHashSet<String> orderedUnique = new LinkedHashSet<>();

        int[] stack = new int[64];
        int depth = 0;
        boolean rootDone = false;

        while (i < len) {
            i = skipWhitespace(rawJson, i, len);
            if (i >= len) break;

            if (depth == 0) {
                if (rootDone) {
                    throw new IllegalArgumentException("Unexpected trailing characters at offset " + i);
                }
                char c = rawJson.charAt(i);
                if (c == '{') {
                    stack = push(stack, depth++, CTX_OBJ_KEY_OR_END);
                    i++;
                } else if (c == '[') {
                    stack = push(stack, depth++, CTX_ARR_VALUE_OR_END);
                    i++;
                } else if (c == '"') {
                    int endQuote = findStringEnd(rawJson, i, len);
                    String decoded = unescapeJsonString(rawJson, i + 1, endQuote);
                    if (!decoded.isEmpty()) {
                        spans.add(new StringSpan(i, endQuote, decoded));
                        orderedUnique.add(decoded);
                    }
                    i = endQuote + 1;
                    rootDone = true;
                } else {
                    throw new IllegalArgumentException("Expected JSON object or array at offset " + i);
                }
                continue;
            }

            int state = stack[depth - 1];
            char c = rawJson.charAt(i);
            switch (state) {
                case CTX_OBJ_KEY_OR_END -> {
                    if (c == '}') {
                        depth--;
                        if (depth == 0) rootDone = true;
                        i++;
                    } else if (c == '"') {
                        int endQuote = findStringEnd(rawJson, i, len);
                        stack[depth - 1] = CTX_OBJ_COLON;
                        i = endQuote + 1;
                    } else {
                        throw new IllegalArgumentException("Expected object key or '}' at offset " + i);
                    }
                }
                case CTX_OBJ_COLON -> {
                    if (c != ':') {
                        throw new IllegalArgumentException("Expected ':' after object key at offset " + i);
                    }
                    stack[depth - 1] = CTX_OBJ_VALUE;
                    i++;
                }
                case CTX_OBJ_VALUE, CTX_ARR_VALUE_OR_END -> {
                    if (state == CTX_ARR_VALUE_OR_END && c == ']') {
                        depth--;
                        if (depth == 0) rootDone = true;
                        i++;
                    } else if (c == '{') {
                        stack[depth - 1] = onValueFinishedState(state);
                        stack = push(stack, depth++, CTX_OBJ_KEY_OR_END);
                        i++;
                    } else if (c == '[') {
                        stack[depth - 1] = onValueFinishedState(state);
                        stack = push(stack, depth++, CTX_ARR_VALUE_OR_END);
                        i++;
                    } else if (c == '"') {
                        int endQuote = findStringEnd(rawJson, i, len);
                        String decoded = unescapeJsonString(rawJson, i + 1, endQuote);
                        if (!decoded.isEmpty()) {
                            spans.add(new StringSpan(i, endQuote, decoded));
                            orderedUnique.add(decoded);
                        }
                        stack[depth - 1] = onValueFinishedState(state);
                        i = endQuote + 1;
                    } else {
                        i = skipPrimitive(rawJson, i, len);
                        stack[depth - 1] = onValueFinishedState(state);
                    }
                }
                case CTX_OBJ_COMMA_OR_END -> {
                    if (c == ',') {
                        stack[depth - 1] = CTX_OBJ_KEY_OR_END;
                        i++;
                    } else if (c == '}') {
                        depth--;
                        if (depth == 0) rootDone = true;
                        i++;
                    } else {
                        throw new IllegalArgumentException("Expected ',' or '}' at offset " + i);
                    }
                }
                case CTX_ARR_COMMA_OR_END -> {
                    if (c == ',') {
                        stack[depth - 1] = CTX_ARR_VALUE_OR_END;
                        i++;
                    } else if (c == ']') {
                        depth--;
                        if (depth == 0) rootDone = true;
                        i++;
                    } else {
                        throw new IllegalArgumentException("Expected ',' or ']' at offset " + i);
                    }
                }
            }
        }

        if (depth != 0 || !rootDone) {
            throw new IllegalArgumentException("Unterminated JSON structure");
        }
        return new Document(rawJson, spans, new ArrayList<>(orderedUnique));
    }

    private static int onValueFinishedState(int current) {
        return current == CTX_OBJ_VALUE ? CTX_OBJ_COMMA_OR_END : CTX_ARR_COMMA_OR_END;
    }

    private static int[] push(int[] stack, int depth, int value) {
        if (depth >= stack.length) {
            int[] bigger = new int[stack.length * 2];
            System.arraycopy(stack, 0, bigger, 0, stack.length);
            stack = bigger;
        }
        stack[depth] = value;
        return stack;
    }

    private static int skipWhitespace(String s, int i, int len) {
        while (i < len) {
            char c = s.charAt(i);
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r') i++;
            else break;
        }
        return i;
    }

    private static int skipPrimitive(String s, int i, int len) {
        int start = i;
        while (i < len) {
            char c = s.charAt(i);
            if (c == ',' || c == '}' || c == ']' || c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                break;
            }
            i++;
        }
        if (i == start) {
            throw new IllegalArgumentException("Unexpected token at offset " + start);
        }
        return i;
    }

    private static int findStringEnd(String s, int openQuote, int len) {
        int i = openQuote + 1;
        while (i < len) {
            char c = s.charAt(i);
            if (c == '"') return i;
            if (c == '\\') {
                if (i + 1 >= len) break;
                i += 2;
                continue;
            }
            i++;
        }
        throw new IllegalArgumentException("Unterminated JSON string starting at offset " + openQuote);
    }

    static String unescapeJsonString(String s, int start, int end) {
        if (s.indexOf('\\', start) < 0 || s.indexOf('\\', start) >= end) {
            return s.substring(start, end);
        }
        StringBuilder sb = new StringBuilder(end - start);
        int i = start;
        while (i < end) {
            char c = s.charAt(i++);
            if (c != '\\') {
                sb.append(c);
                continue;
            }
            if (i >= end) {
                throw new IllegalArgumentException("Trailing backslash in JSON string");
            }
            char esc = s.charAt(i++);
            switch (esc) {
                case '"' -> sb.append('"');
                case '\\' -> sb.append('\\');
                case '/' -> sb.append('/');
                case 'b' -> sb.append('\b');
                case 'f' -> sb.append('\f');
                case 'n' -> sb.append('\n');
                case 'r' -> sb.append('\r');
                case 't' -> sb.append('\t');
                case 'u' -> {
                    if (i + 4 > end) {
                        throw new IllegalArgumentException("Incomplete unicode escape in JSON string");
                    }
                    int code = Integer.parseInt(s.substring(i, i + 4), 16);
                    sb.append((char) code);
                    i += 4;
                }
                default -> sb.append(esc);
            }
        }
        return sb.toString();
    }

    static void appendJsonEscapedString(StringBuilder out, String value) {
        out.append('"');
        for (int i = 0, len = value.length(); i < len; i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
    }
}

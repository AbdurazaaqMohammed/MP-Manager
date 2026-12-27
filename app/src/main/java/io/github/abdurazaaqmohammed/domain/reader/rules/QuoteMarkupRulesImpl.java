package io.github.abdurazaaqmohammed.domain.reader.rules;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;

/** Pure-Java implementation of {@link QuoteMarkupRules} with zero Android dependencies. */
public final class QuoteMarkupRulesImpl implements QuoteMarkupRules {

    @Override
    public String wrapQuoteTexts(String html, List<String> quoteTexts) {
        List<String> sorted = new ArrayList<>(quoteTexts);
        sorted.sort((a, b) -> Integer.compare(b.length(), a.length()));
        String result = html;
        String open = "<mark class=\"reader-quote\">";
        for (String quoteText : sorted) {
            String[] variants = {quoteText, escapeHtml(quoteText)};
            for (String variant : variants) {
                if (variant.isEmpty()) continue;
                int from = 0;
                int wrappedCount = 0;
                while (wrappedCount < 10) {
                    int at = result.indexOf(variant, from);
                    if (at < 0) break;
                    if (insideMark(result, at)) {
                        from = at + variant.length();
                        continue;
                    }
                    result = result.substring(0, at) + open + variant + "</mark>"
                            + result.substring(at + variant.length());
                    from = at + open.length() + variant.length() + "</mark>".length();
                    wrappedCount++;
                }
                if (wrappedCount > 0) break;
            }
        }
        return result;
    }

    private static boolean insideMark(String html, int at) {
        int open = html.lastIndexOf("<mark", at);
        if (open < 0) return false;
        int close = html.lastIndexOf("</mark>", at);
        return open > close;
    }

    @Override
    public String escapeHtml(String text) {
        return ReaderEngine.escapeHtml(text);
    }

    @Override
    public String decodeJsString(String value) {
        if (value == null || value.isEmpty() || "null".equals(value)) return "";
        try {
            Object first = new JsArrayElementReader("[" + value + "]").readFirstElement();
            if (first == null) return "";
            if (first instanceof String) return (String) first;
            return String.valueOf(first);
        } catch (Exception e) {
            String trimmed = value.trim();
            if (trimmed.length() >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
                return trimmed.substring(1, trimmed.length() - 1);
            }
            return "";
        }
    }

    /**
     * Pure-Java reader equivalent of wrapping a value in a JSON array and taking
     * {@code optString(0, "")}: lenient string/literal decoding on the first
     * element while validating the surrounding array syntax. Keeps domain rules
     * independent of platform JSON classes so JVM tests match device behavior.
     */
    private static final class JsArrayElementReader {
        private final String in;
        private int pos;

        JsArrayElementReader(String in) {
            this.in = in;
        }

        Object readFirstElement() {
            if (nextCleanInternal() != '[') throw new IllegalArgumentException("Expected '['");
            boolean firstSlot = true;
            Object firstElement = null;
            while (true) {
                int c = nextCleanInternal();
                switch (c) {
                    case -1:
                        throw new IllegalArgumentException("Unterminated array");
                    case ']':
                        return firstElement;
                    case ',':
                    case ';':
                        if (firstSlot) {
                            firstElement = null;
                            firstSlot = false;
                        }
                        continue;
                    default:
                        pos--;
                }
                Object element = readValue();
                if (firstSlot) {
                    firstElement = element;
                    firstSlot = false;
                }
                int separator = nextCleanInternal();
                if (separator == ']') return firstElement;
                if (separator == ',' || separator == ';') {
                    continue;
                }
                throw new IllegalArgumentException("Unterminated array");
            }
        }

        private Object readValue() {
            int c = nextCleanInternal();
            switch (c) {
                case -1:
                    throw new IllegalArgumentException("End of input");
                case '{':
                case '[':
                    throw new IllegalArgumentException("Expected string value");
                case '\'':
                case '"':
                    return nextString((char) c);
                default:
                    pos--;
                    return readLiteral();
            }
        }

        private int nextCleanInternal() {
            final int inLength = in.length();
            while (pos < inLength) {
                int c = in.charAt(pos++);
                switch (c) {
                    case '\t':
                    case ' ':
                    case '\n':
                    case '\r':
                        continue;
                    case '/':
                        if (pos == inLength) return c;
                        char peek = in.charAt(pos);
                        if (peek == '*') {
                            pos++;
                            int commentEnd = in.indexOf("*/", pos);
                            if (commentEnd == -1) {
                                throw new IllegalArgumentException("Unterminated comment");
                            }
                            pos = commentEnd + 2;
                            continue;
                        }
                        if (peek == '/') {
                            pos++;
                            skipToEndOfLine();
                            continue;
                        }
                        return c;
                    case '#':
                        skipToEndOfLine();
                        continue;
                    default:
                        return c;
                }
            }
            return -1;
        }

        private void skipToEndOfLine() {
            final int inLength = in.length();
            for (; pos < inLength; pos++) {
                char c = in.charAt(pos);
                if (c == '\r' || c == '\n') {
                    pos++;
                    break;
                }
            }
        }

        private String nextString(char quote) {
            StringBuilder builder = null;
            int start = pos;
            final int inLength = in.length();
            while (pos < inLength) {
                int c = in.charAt(pos++);
                if (c == quote) {
                    if (builder == null) return in.substring(start, pos - 1);
                    builder.append(in, start, pos - 1);
                    return builder.toString();
                }
                if (c == '\\') {
                    if (pos == inLength) {
                        throw new IllegalArgumentException("Unterminated escape sequence");
                    }
                    if (builder == null) builder = new StringBuilder();
                    builder.append(in, start, pos - 1);
                    builder.append(readEscapeCharacter());
                    start = pos;
                }
            }
            throw new IllegalArgumentException("Unterminated string");
        }

        private char readEscapeCharacter() {
            char escaped = in.charAt(pos++);
            switch (escaped) {
                case 'u':
                    if (pos + 4 > in.length()) {
                        throw new IllegalArgumentException("Unterminated escape sequence");
                    }
                    String hex = in.substring(pos, pos + 4);
                    pos += 4;
                    return (char) Integer.parseInt(hex, 16);
                case 't':
                    return '\t';
                case 'b':
                    return '\b';
                case 'n':
                    return '\n';
                case 'r':
                    return '\r';
                case 'f':
                    return '\f';
                default:
                    return escaped;
            }
        }

        private Object readLiteral() {
            String literal = nextToInternal("{}[]/\\:,=;# \t\f");
            if (literal.length() == 0) throw new IllegalArgumentException("Expected literal value");
            if ("null".equalsIgnoreCase(literal)) return "null";
            if ("true".equalsIgnoreCase(literal)) return Boolean.TRUE;
            if ("false".equalsIgnoreCase(literal)) return Boolean.FALSE;
            if (literal.indexOf('.') == -1) {
                int base = 10;
                String number = literal;
                if (number.startsWith("0x") || number.startsWith("0X")) {
                    number = number.substring(2);
                    base = 16;
                } else if (number.startsWith("0") && number.length() > 1) {
                    number = number.substring(1);
                    base = 8;
                }
                try {
                    long longValue = Long.parseLong(number, base);
                    if (longValue <= Integer.MAX_VALUE && longValue >= Integer.MIN_VALUE) {
                        return (int) longValue;
                    }
                    return longValue;
                } catch (NumberFormatException ignored) {
                    // Fall through to floating point and plain literal handling.
                }
            }
            try {
                return Double.valueOf(literal);
            } catch (NumberFormatException ignored) {
                return literal;
            }
        }

        private String nextToInternal(String excluded) {
            final int inLength = in.length();
            int start = pos;
            for (; pos < inLength; pos++) {
                char c = in.charAt(pos);
                if (c == '\r' || c == '\n' || excluded.indexOf(c) != -1) {
                    return in.substring(start, pos);
                }
            }
            return in.substring(start);
        }
    }
}

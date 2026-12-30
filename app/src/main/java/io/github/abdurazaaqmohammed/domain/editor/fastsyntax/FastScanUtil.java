package io.github.abdurazaaqmohammed.domain.editor.fastsyntax;

import java.util.Locale;

/**
 * Shared low-level character scanning helpers for fast syntax scanners.
 * Pure Java with zero Android dependencies.
 */
final class FastScanUtil {

    static final int STATE_CPP_RAW_BASE = 600;
    static final int STATE_CPP_RAW_LIMIT = 632;
    private static final String[] CPP_RAW_DELIMS = new String[STATE_CPP_RAW_LIMIT - STATE_CPP_RAW_BASE];
    static { CPP_RAW_DELIMS[0] = ")\""; }

    private FastScanUtil() {
    }

    static synchronized int internCppRawDelim(String delim) {
        if (")\"".equals(delim)) return STATE_CPP_RAW_BASE;
        int emptySlot = -1;
        for (int i = 1; i < CPP_RAW_DELIMS.length; i++) {
            if (delim.equals(CPP_RAW_DELIMS[i])) return STATE_CPP_RAW_BASE + i;
            if (emptySlot < 0 && CPP_RAW_DELIMS[i] == null) emptySlot = i;
        }
        int slot = emptySlot >= 0 ? emptySlot : (1 + ((delim.hashCode() & 0x7FFFFFFF) % (CPP_RAW_DELIMS.length - 1)));
        CPP_RAW_DELIMS[slot] = delim;
        return STATE_CPP_RAW_BASE + slot;
    }

    static synchronized String cppRawDelimForState(int state) {
        int idx = state - STATE_CPP_RAW_BASE;
        String d = (idx >= 0 && idx < CPP_RAW_DELIMS.length) ? CPP_RAW_DELIMS[idx] : null;
        return d != null ? d : ")\"";
    }

    static boolean endsWithUnescapedBackslash(CharSequence s, int n) {
        int end = n;
        while (end > 0 && s.charAt(end - 1) == '\r') end--;
        int count = 0;
        for (int i = end - 1; i >= 0 && s.charAt(i) == '\\'; i--) count++;
        return (count & 1) == 1;
    }

    static int skipWs(CharSequence s, int n, int pos) {
        int i = pos;
        while (i < n && (s.charAt(i) == ' ' || s.charAt(i) == '\t' || s.charAt(i) == '\r')) i++;
        return i;
    }

    static int scanIdentEnd(CharSequence s, int n, int start, boolean dollar, boolean hyphen) {
        int i = start;
        while (i < n && isIdentPart(s.charAt(i), dollar, hyphen)) i++;
        return i;
    }

    static int scanNumberEnd(CharSequence s, int n, int start, String suffixes) {
        return scanNumberEnd(s, n, start, suffixes, false);
    }

    static int scanNumberEnd(CharSequence s, int n, int start, String suffixes, boolean digitSep) {
        int i = start;
        if (s.charAt(i) == '-') i++;
        if (i + 1 < n && s.charAt(i) == '0') {
            char next = s.charAt(i + 1);
            if (next == 'x' || next == 'X') {
                i += 2;
                while (i < n && (isHex(s.charAt(i)) || s.charAt(i) == '_'
                        || (digitSep && s.charAt(i) == '\'' && i + 1 < n && isHex(s.charAt(i + 1))))) i++;
                return consumeSuffix(s, n, i, suffixes);
            }
            if (next == 'b' || next == 'B' || next == 'o' || next == 'O') {
                i += 2;
                while (i < n && (isDigit(s.charAt(i)) || s.charAt(i) == '_'
                        || (digitSep && s.charAt(i) == '\'' && i + 1 < n && isDigit(s.charAt(i + 1))))) i++;
                return consumeSuffix(s, n, i, suffixes);
            }
        }
        while (i < n && (isDigit(s.charAt(i)) || s.charAt(i) == '_'
                || (digitSep && s.charAt(i) == '\'' && i + 1 < n && isDigit(s.charAt(i + 1))))) i++;
        if (i < n && s.charAt(i) == '.' && i + 1 < n && isDigit(s.charAt(i + 1))) {
            i++;
            while (i < n && (isDigit(s.charAt(i)) || s.charAt(i) == '_'
                    || (digitSep && s.charAt(i) == '\'' && i + 1 < n && isDigit(s.charAt(i + 1))))) i++;
        }
        if (i < n && (s.charAt(i) == 'e' || s.charAt(i) == 'E')) {
            int e = i + 1;
            if (e < n && (s.charAt(e) == '+' || s.charAt(e) == '-')) e++;
            if (e < n && isDigit(s.charAt(e))) {
                i = e;
                while (i < n && isDigit(s.charAt(i))) i++;
            }
        }
        return consumeSuffix(s, n, i, suffixes);
    }

    private static int consumeSuffix(CharSequence s, int n, int i, String suffixes) {
        while (i < n && suffixes.indexOf(s.charAt(i)) >= 0) i++;
        return i;
    }

    static int scanQuotedEnd(CharSequence s, int n, int start) {
        int i = start + 1;
        while (i < n) {
            char c = s.charAt(i++);
            if (c == '\\' && i < n) i++;
            else if (c == '"') return i;
        }
        return n;
    }

    static void emitQuotedRange(CharSequence s, int start, int end, int baseStyle,
                                boolean hasOpeningQuote, EmittingSink sink) {
        if (end <= start) return;
        sink.emit(start, baseStyle, 0);
        int i = hasOpeningQuote ? start + 1 : start;
        while (i < end) {
            if (s.charAt(i) == '\\' && i + 1 < end) {
                int escEnd = (s.charAt(i + 1) == 'u' && i + 6 <= end) ? i + 6 : i + 2;
                sink.emit(i, FastSyntaxStyle.STR_ESCAPE, 0);
                if (escEnd < end) sink.emit(escEnd, baseStyle, 0);
                i = escEnd;
                continue;
            }
            i++;
        }
    }

    static boolean startsWith(CharSequence s, String prefix, int offset) {
        int pl = prefix.length();
        if (offset + pl > s.length()) return false;
        for (int i = 0; i < pl; i++) {
            if (s.charAt(offset + i) != prefix.charAt(i)) return false;
        }
        return true;
    }

    static int indexOf(CharSequence s, String needle, int from) {
        int nl = needle.length();
        int max = s.length() - nl;
        char first = needle.charAt(0);
        for (int i = from; i <= max; i++) {
            if (s.charAt(i) == first && startsWith(s, needle, i)) return i;
        }
        return -1;
    }

    static int indexOfIgnoreCase(CharSequence s, String lowerNeedle, int from) {
        int nl = lowerNeedle.length();
        int max = s.length() - nl;
        for (int i = from; i <= max; i++) {
            boolean ok = true;
            for (int j = 0; j < nl; j++) {
                if (Character.toLowerCase(s.charAt(i + j)) != lowerNeedle.charAt(j)) {
                    ok = false;
                    break;
                }
            }
            if (ok) return i;
        }
        return -1;
    }

    static int indexOfChar(CharSequence s, char ch, int from) {
        int n = s.length();
        for (int i = from; i < n; i++) {
            if (s.charAt(i) == ch) return i;
        }
        return -1;
    }

    static int indexOfCharRange(CharSequence s, char ch, int from, int to) {
        for (int i = from; i < to; i++) {
            if (s.charAt(i) == ch) return i;
        }
        return -1;
    }

    static String sub(CharSequence s, int start, int end, boolean lower) {
        if (s instanceof String str) {
            String raw = str.substring(start, end);
            return lower ? raw.toLowerCase(Locale.ROOT) : raw;
        }
        char[] buf = new char[end - start];
        for (int i = 0; i < buf.length; i++) {
            char c = s.charAt(start + i);
            buf[i] = lower ? Character.toLowerCase(c) : c;
        }
        return new String(buf);
    }

    static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    static boolean isHex(char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    }

    static boolean isLetter(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    static boolean isUpperStart(char c) {
        return c >= 'A' && c <= 'Z';
    }

    static boolean isIdentStart(char c) {
        return isLetter(c) || c == '_';
    }

    static boolean isIdentPart(char c, boolean dollar, boolean hyphen) {
        return isLetter(c) || isDigit(c) || c == '_' || (dollar && c == '$') || (hyphen && c == '-');
    }

    static boolean isMarkupNameChar(char c) {
        return isLetter(c) || isDigit(c) || c == '_' || c == '-' || c == '.' || c == ':';
    }

    static boolean isOperatorChar(char c) {
        return "{}[](),.:;+-*/%=<>!&|^~?".indexOf(c) >= 0;
    }

    /** Caps per-line span count and deduplicates adjacent identical styles. */
    static final class EmittingSink {
        private final FastSyntaxStyle.SpanSink out;
        private final int maxSpans;
        private int count;
        private int lastCol = -1;
        private int lastStyle = -1;
        private int lastFlags = -1;

        EmittingSink(FastSyntaxStyle.SpanSink out, int maxSpans) {
            this.out = out;
            this.maxSpans = maxSpans;
        }

        void emit(int col, int style, int flags) {
            if (col < 0) return;
            if (count == 0 && col > 0) {
                emitRaw(0, FastSyntaxStyle.DEFAULT, 0);
            }
            if (style == lastStyle && flags == lastFlags) return;
            if (col == lastCol) return;
            if (maxSpans > 0 && count >= maxSpans) {
                if (lastStyle != FastSyntaxStyle.DEFAULT) {
                    emitRaw(col, FastSyntaxStyle.DEFAULT, 0);
                }
                return;
            }
            emitRaw(col, style, flags);
        }

        private void emitRaw(int col, int style, int flags) {
            out.emit(col, style, flags);
            lastCol = col;
            lastStyle = style;
            lastFlags = flags;
            count++;
        }
    }
}

package io.github.abdurazaaqmohammed.domain.editor.fastsyntax;

import static io.github.abdurazaaqmohammed.domain.editor.fastsyntax.FastScanUtil.*;

/**
 * Structured non-C-family line scanners (JSON, XML/HTML, CSS, Properties, Smali, Markdown).
 */
final class FastStructuredScanners {

    static final int STATE_NORMAL = 0;
    static final int STATE_BLOCK_COMMENT_BASE = 1;
    static final int STATE_HTML_TAG = 106;
    static final int STATE_HTML_SCRIPT = 107;
    static final int STATE_HTML_STYLE = 108;
    static final int STATE_HTML_OPEN_SCRIPT_TAG = 109;
    static final int STATE_HTML_OPEN_STYLE_TAG = 110;
    static final int STATE_MD_FENCE = 400;
    static final int STATE_CSS_BLOCK = 500;
    static final int STATE_CSS_PROP_VAL = 501;

    private FastStructuredScanners() {
    }

    static int scanJsonLine(FastSyntaxSpec spec, CharSequence s, int n, int inState, EmittingSink sink) {
        int i = 0;
        if (inState >= STATE_BLOCK_COMMENT_BASE && inState < 100) {
            int end = indexOf(s, "*/", 0);
            sink.emit(0, FastSyntaxStyle.COMMENT, 0);
            if (end < 0) return inState;
            i = end + 2;
        }
        while (i < n) {
            char c = s.charAt(i);
            if (c == ' ' || c == '\t' || c == '\r') {
                i++;
                continue;
            }
            if (c == '/' && i + 1 < n) {
                char next = s.charAt(i + 1);
                if (next == '/') {
                    sink.emit(i, FastSyntaxStyle.COMMENT, 0);
                    return STATE_NORMAL;
                }
                if (next == '*') {
                    sink.emit(i, FastSyntaxStyle.COMMENT, 0);
                    int end = indexOf(s, "*/", i + 2);
                    if (end < 0) return STATE_BLOCK_COMMENT_BASE;
                    i = end + 2;
                    continue;
                }
            }
            if (c == '"') {
                int j = scanQuotedEnd(s, n, i);
                int k = skipWs(s, n, j);
                boolean isKey = k < n && s.charAt(k) == ':';
                emitQuotedRange(s, i, j, isKey ? FastSyntaxStyle.PROP_KEY : FastSyntaxStyle.STRING, true, sink);
                i = j;
                continue;
            }
            if (c == '{' || c == '}' || c == '[' || c == ']' || c == ':' || c == ',') {
                sink.emit(i, FastSyntaxStyle.OPERATOR, 0);
                i++;
                continue;
            }
            if (c == '-' || isDigit(c)) {
                int j = scanNumberEnd(s, n, i, "");
                sink.emit(i, FastSyntaxStyle.NUMBER, 0);
                i = j;
                continue;
            }
            if (isIdentStart(c)) {
                int j = scanIdentEnd(s, n, i, false, false);
                String word = sub(s, i, j, false);
                int style = spec.containsWord(spec.constants, word)
                        ? FastSyntaxStyle.CONSTANT
                        : (spec.containsWord(spec.keywords, word)
                                ? FastSyntaxStyle.KEYWORD : FastSyntaxStyle.DEFAULT);
                sink.emit(i, style, 0);
                i = j;
                continue;
            }
            sink.emit(i, FastSyntaxStyle.DEFAULT, 0);
            i++;
        }
        return STATE_NORMAL;
    }

    static int scanMarkupLine(FastSyntaxSpec spec, CharSequence s, int n,
                              int inState, boolean html, EmittingSink sink) {
        int i = 0;
        int state = inState;
        while (i < n) {
            if (state == STATE_BLOCK_COMMENT_BASE) {
                sink.emit(i, FastSyntaxStyle.COMMENT, 0);
                int end = indexOf(s, "-->", i);
                if (end < 0) return state;
                i = end + 3;
                state = STATE_NORMAL;
                continue;
            }
            if (state == STATE_HTML_TAG || state == STATE_HTML_OPEN_SCRIPT_TAG || state == STATE_HTML_OPEN_STYLE_TAG) {
                int next = scanMarkupTagBody(s, n, i, sink);
                if (next < 0) return state;
                boolean selfClosing = next > 1 && s.charAt(next - 2) == '/';
                if (!selfClosing && state == STATE_HTML_OPEN_SCRIPT_TAG) state = STATE_HTML_SCRIPT;
                else if (!selfClosing && state == STATE_HTML_OPEN_STYLE_TAG) state = STATE_HTML_STYLE;
                else state = STATE_NORMAL;
                i = next;
                continue;
            }
            if (state == STATE_HTML_SCRIPT || state == STATE_HTML_STYLE) {
                String closeTag = state == STATE_HTML_SCRIPT ? "</script" : "</style";
                int close = -1;
                int searchFrom = i;
                while (searchFrom < n) {
                    int cand = indexOfIgnoreCase(s, closeTag, searchFrom);
                    if (cand < 0) break;
                    int afterClose = cand + closeTag.length();
                    if (afterClose >= n || s.charAt(afterClose) == '>' || s.charAt(afterClose) == '/'
                            || s.charAt(afterClose) == ' ' || s.charAt(afterClose) == '\t' || s.charAt(afterClose) == '\r') {
                        close = cand;
                        break;
                    }
                    searchFrom = afterClose;
                }
                int limit = close >= 0 ? close : n;
                if (limit > i) {
                    sink.emit(i, state == STATE_HTML_SCRIPT ? FastSyntaxStyle.VARIABLE : FastSyntaxStyle.PROP_KEY, 0);
                    i = limit;
                }
                if (close < 0) return state;
                state = STATE_NORMAL;
                continue;
            }
            int lt = indexOfChar(s, '<', i);
            if (lt < 0) {
                scanMarkupText(s, i, n, sink);
                return STATE_NORMAL;
            }
            if (lt > i) scanMarkupText(s, i, lt, sink);
            if (startsWith(s, "<!--", lt)) {
                sink.emit(lt, FastSyntaxStyle.COMMENT, 0);
                int end = indexOf(s, "-->", lt + 4);
                if (end < 0) return STATE_BLOCK_COMMENT_BASE;
                i = end + 3;
                continue;
            }
            if (startsWith(s, "<![CDATA[", lt)) {
                sink.emit(lt, FastSyntaxStyle.META, 0);
                int end = indexOf(s, "]]>", lt + 9);
                i = end < 0 ? n : end + 3;
                continue;
            }
            if (startsWith(s, "<?", lt) || startsWith(s, "<!", lt)) {
                sink.emit(lt, FastSyntaxStyle.META, 0);
                int gt = indexOfChar(s, '>', lt + 2);
                i = gt < 0 ? n : gt + 1;
                continue;
            }
            boolean isClose = lt + 1 < n && s.charAt(lt + 1) == '/';
            sink.emit(lt, FastSyntaxStyle.TAG_BRACKET, 0);
            int nameStart = isClose ? lt + 2 : lt + 1;
            int nameEnd = nameStart;
            while (nameEnd < n && isMarkupNameChar(s.charAt(nameEnd))) nameEnd++;
            String tagName = "";
            if (nameEnd > nameStart) {
                sink.emit(nameStart, FastSyntaxStyle.TAG_NAME, 0);
                if (html) tagName = sub(s, nameStart, nameEnd, true);
            }
            int after = scanMarkupTagBody(s, n, nameEnd, sink);
            if (after < 0) {
                if (html && !isClose) {
                    if ("script".equals(tagName)) return STATE_HTML_OPEN_SCRIPT_TAG;
                    if ("style".equals(tagName)) return STATE_HTML_OPEN_STYLE_TAG;
                }
                return STATE_HTML_TAG;
            }
            if (html && !isClose && !(after > 1 && s.charAt(after - 2) == '/')) {
                if ("script".equals(tagName)) state = STATE_HTML_SCRIPT;
                else if ("style".equals(tagName)) state = STATE_HTML_STYLE;
            }
            i = after;
        }
        return state;
    }

    private static int scanMarkupTagBody(CharSequence s, int n, int start, EmittingSink sink) {
        int i = start;
        while (i < n) {
            char c = s.charAt(i);
            if (c == ' ' || c == '\t' || c == '\r') {
                i++;
                continue;
            }
            if (c == '>') {
                sink.emit(i, FastSyntaxStyle.TAG_BRACKET, 0);
                return i + 1;
            }
            if (c == '/' && i + 1 < n && s.charAt(i + 1) == '>') {
                sink.emit(i, FastSyntaxStyle.TAG_BRACKET, 0);
                return i + 2;
            }
            if (c == '"' || c == '\'') {
                int end = indexOfChar(s, c, i + 1);
                sink.emit(i, FastSyntaxStyle.STRING, 0);
                i = end < 0 ? n : end + 1;
                continue;
            }
            if (c == '=') {
                sink.emit(i, FastSyntaxStyle.OPERATOR, 0);
                i++;
                continue;
            }
            if (isMarkupNameChar(c)) {
                int j = i + 1;
                while (j < n && isMarkupNameChar(s.charAt(j))) j++;
                int colon = indexOfCharRange(s, ':', i, j);
                if (colon > i) {
                    sink.emit(i, FastSyntaxStyle.NAMESPACE, 0);
                    sink.emit(colon, FastSyntaxStyle.OPERATOR, 0);
                    sink.emit(colon + 1, FastSyntaxStyle.ATTR_NAME, 0);
                } else {
                    sink.emit(i, FastSyntaxStyle.ATTR_NAME, 0);
                }
                i = j;
                continue;
            }
            sink.emit(i, FastSyntaxStyle.DEFAULT, 0);
            i++;
        }
        return -1;
    }

    private static void scanMarkupText(CharSequence s, int start, int end, EmittingSink sink) {
        int i = start;
        int plainStart = start;
        while (i < end) {
            if (s.charAt(i) == '&') {
                int semi = indexOfCharRange(s, ';', i + 1, Math.min(end, i + 12));
                if (semi > i + 1) {
                    if (i > plainStart) sink.emit(plainStart, FastSyntaxStyle.DEFAULT, 0);
                    sink.emit(i, FastSyntaxStyle.STR_ESCAPE, 0);
                    i = semi + 1;
                    plainStart = i;
                    continue;
                }
            }
            i++;
        }
        if (plainStart < end) sink.emit(plainStart, FastSyntaxStyle.DEFAULT, 0);
    }

    static int scanCssLine(FastSyntaxSpec spec, CharSequence s, int n, int inState, EmittingSink sink) {
        int i = 0;
        int state = inState;
        if (state == STATE_BLOCK_COMMENT_BASE) {
            sink.emit(0, FastSyntaxStyle.COMMENT, 0);
            int end = indexOf(s, "*/", 0);
            if (end < 0) return state;
            i = end + 2;
            state = STATE_NORMAL;
        }
        while (i < n) {
            char c = s.charAt(i);
            if (c == ' ' || c == '\t' || c == '\r') {
                i++;
                continue;
            }
            if (c == '/' && i + 1 < n && s.charAt(i + 1) == '*') {
                sink.emit(i, FastSyntaxStyle.COMMENT, 0);
                int end = indexOf(s, "*/", i + 2);
                if (end < 0) return STATE_BLOCK_COMMENT_BASE;
                i = end + 2;
                continue;
            }
            if (c == '/' && i + 1 < n && s.charAt(i + 1) == '/') {
                sink.emit(i, FastSyntaxStyle.COMMENT, 0);
                return state;
            }
            if (c == '"' || c == '\'') {
                int end = indexOfChar(s, c, i + 1);
                sink.emit(i, FastSyntaxStyle.STRING, 0);
                i = end < 0 ? n : end + 1;
                continue;
            }
            if (c == '{') {
                sink.emit(i, FastSyntaxStyle.OPERATOR, 0);
                state = STATE_CSS_BLOCK;
                i++;
                continue;
            }
            if (c == '}') {
                sink.emit(i, FastSyntaxStyle.OPERATOR, 0);
                state = STATE_NORMAL;
                i++;
                continue;
            }
            if (c == ';') {
                sink.emit(i, FastSyntaxStyle.OPERATOR, 0);
                if (state == STATE_CSS_PROP_VAL) state = STATE_CSS_BLOCK;
                i++;
                continue;
            }
            if (c == '@') {
                int j = scanIdentEnd(s, n, i + 1, false, true);
                sink.emit(i, FastSyntaxStyle.META, 0);
                i = j;
                continue;
            }
            if (c == '#' && i + 1 < n && isHex(s.charAt(i + 1)) && state == STATE_CSS_PROP_VAL) {
                int j = i + 1;
                while (j < n && isHex(s.charAt(j))) j++;
                sink.emit(i, FastSyntaxStyle.CONSTANT, 0);
                i = j;
                continue;
            }
            if (isDigit(c)
                    || (c == '.' && i + 1 < n && isDigit(s.charAt(i + 1)))
                    || (c == '-' && i + 1 < n && (isDigit(s.charAt(i + 1))
                        || (s.charAt(i + 1) == '.' && i + 2 < n && isDigit(s.charAt(i + 2))))
                        && isCssNumStart(s, i))) {
                int j = scanNumberEnd(s, n, i, "%pxemrvwvhsvdlcfhptincmsdegratu");
                sink.emit(i, FastSyntaxStyle.NUMBER, 0);
                i = j;
                continue;
            }
            if (isIdentStart(c) || c == '-' || (c == '#' && state == STATE_NORMAL) || c == '.') {
                int j = scanIdentEnd(s, n, i + 1, false, true);
                if (state == STATE_CSS_BLOCK) {
                    int next = skipWs(s, n, j);
                    if (next < n && s.charAt(next) == ':') {
                        sink.emit(i, FastSyntaxStyle.PROP_KEY, 0);
                        sink.emit(next, FastSyntaxStyle.OPERATOR, 0);
                        i = next + 1;
                        state = STATE_CSS_PROP_VAL;
                        continue;
                    }
                }
                String word = sub(s, i, j, true);
                int style = state == STATE_CSS_PROP_VAL
                        ? (spec.containsWord(spec.constants, word) ? FastSyntaxStyle.CONSTANT : FastSyntaxStyle.PROP_VAL)
                        : (c == '.' || c == '#' ? FastSyntaxStyle.TAG_NAME : FastSyntaxStyle.KEYWORD);
                sink.emit(i, style, 0);
                i = j;
                continue;
            }
            sink.emit(i, FastSyntaxStyle.OPERATOR, 0);
            i++;
        }
        return state == STATE_CSS_PROP_VAL ? STATE_CSS_BLOCK : state;
    }

    static int scanPropLine(CharSequence s, int n, EmittingSink sink) {
        int start = skipWs(s, n, 0);
        if (start >= n) return STATE_NORMAL;
        char first = s.charAt(start);
        if (first == '#' || first == '!' || first == ';') {
            sink.emit(start, FastSyntaxStyle.COMMENT, 0);
            return STATE_NORMAL;
        }
        if (first == '[') {
            sink.emit(start, FastSyntaxStyle.META, 0);
            return STATE_NORMAL;
        }
        int sep = -1;
        for (int i = start; i < n; i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < n) {
                i++;
                continue;
            }
            if (c == '=' || c == ':') {
                sep = i;
                break;
            }
        }
        if (sep > start) {
            sink.emit(start, FastSyntaxStyle.PROP_KEY, 0);
            sink.emit(sep, FastSyntaxStyle.OPERATOR, 0);
            emitQuotedRange(s, sep + 1, n, FastSyntaxStyle.PROP_VAL, false, sink);
            return STATE_NORMAL;
        }
        sink.emit(start, FastSyntaxStyle.DEFAULT, 0);
        return STATE_NORMAL;
    }

    static int scanSmaliLine(FastSyntaxSpec spec, CharSequence s, int n, EmittingSink sink) {
        int i = skipWs(s, n, 0);
        if (i >= n) return STATE_NORMAL;
        if (s.charAt(i) == '#') {
            sink.emit(i, FastSyntaxStyle.COMMENT, 0);
            return STATE_NORMAL;
        }
        while (i < n) {
            char c = s.charAt(i);
            if (c == ' ' || c == '\t' || c == '\r') {
                i++;
                continue;
            }
            if (c == '#') {
                sink.emit(i, FastSyntaxStyle.COMMENT, 0);
                return STATE_NORMAL;
            }
            if (c == '"') {
                int end = scanQuotedEnd(s, n, i);
                emitQuotedRange(s, i, end, FastSyntaxStyle.STRING, true, sink);
                i = end;
                continue;
            }
            if (c == '.' && (i == 0 || !isIdentPart(s.charAt(i - 1), false, false))
                    && i + 1 < n && isIdentStart(s.charAt(i + 1))) {
                int j = scanIdentEnd(s, n, i + 1, false, true);
                String dir = sub(s, i, j, true);
                int style = ".method".equals(dir) ? FastSyntaxStyle.METHOD_START : FastSyntaxStyle.META;
                sink.emit(i, style, FastSyntaxStyle.FLAG_BOLD);
                i = j;
                continue;
            }
            if (c == ':') {
                if (i + 1 < n && s.charAt(i + 1) == 'L' && looksLikeSmaliType(s, i + 1)) {
                    sink.emit(i, FastSyntaxStyle.OPERATOR, 0);
                    int semi = indexOfChar(s, ';', i + 2);
                    sink.emit(i + 1, FastSyntaxStyle.TYPE, 0);
                    i = semi >= 0 ? semi + 1 : n;
                    continue;
                }
                if (i + 1 < n && s.charAt(i + 1) == '[') {
                    sink.emit(i, FastSyntaxStyle.OPERATOR, 0);
                    i++;
                    continue;
                }
                int j = scanIdentEnd(s, n, i + 1, false, false);
                sink.emit(i, FastSyntaxStyle.LABEL, 0);
                i = j;
                continue;
            }
            if (c == 'L' && looksLikeSmaliType(s, i)) {
                int semi = indexOfChar(s, ';', i + 1);
                sink.emit(i, FastSyntaxStyle.TYPE, 0);
                i = semi >= 0 ? semi + 1 : n;
                continue;
            }
            if ((c == 'v' || c == 'p') && i + 1 < n && isDigit(s.charAt(i + 1))) {
                int j = i + 2;
                while (j < n && isDigit(s.charAt(j))) j++;
                if (j >= n || !isIdentPart(s.charAt(j), false, false)) {
                    sink.emit(i, FastSyntaxStyle.VARIABLE, 0);
                    i = j;
                    continue;
                }
            }
            if (c == '-' && i + 1 < n && s.charAt(i + 1) == '>') {
                int j = i + 2;
                while (j < n) {
                    char ch = s.charAt(j);
                    if (ch == '(' || ch == ':' || ch == ' ' || ch == '\t' || ch == '\r'
                            || ch == ',' || ch == ';' || ch == ')' || ch == '}' || ch == '#' || ch == '"') {
                        break;
                    }
                    j++;
                }
                sink.emit(i, FastSyntaxStyle.VARIABLE, 0);
                i = j;
                continue;
            }
            if (isDigit(c) || (c == '-' && i + 1 < n && isDigit(s.charAt(i + 1)))) {
                int j = scanNumberEnd(s, n, i, "LlFfDdSsTt");
                sink.emit(i, FastSyntaxStyle.NUMBER, 0);
                i = j;
                continue;
            }
            if (isIdentStart(c)) {
                int j = scanSmaliWordEnd(s, n, i);
                String word = sub(s, i, j, true);
                int slash = word.indexOf('/');
                String base = slash > 0 ? word.substring(0, slash) : word;
                int style = spec.containsWord(spec.keywords, word)
                        ? FastSyntaxStyle.KEYWORD
                        : (spec.containsWord(spec.keywords2, word) || (slash > 0 && spec.containsWord(spec.keywords2, base))
                                ? FastSyntaxStyle.KEYWORD2
                                : (spec.containsWord(spec.constants, word)
                                        ? FastSyntaxStyle.CONSTANT : FastSyntaxStyle.DEFAULT));
                sink.emit(i, style, 0);
                i = j;
                continue;
            }
            sink.emit(i, isOperatorChar(c) ? FastSyntaxStyle.OPERATOR : FastSyntaxStyle.DEFAULT, 0);
            i++;
        }
        return STATE_NORMAL;
    }

    static int scanMarkdownLine(CharSequence s, int n, int inState, EmittingSink sink) {
        int start = skipWs(s, n, 0);
        if (startsWith(s, "```", start) || startsWith(s, "~~~", start)) {
            sink.emit(start, FastSyntaxStyle.META, 0);
            return inState == STATE_MD_FENCE ? STATE_NORMAL : STATE_MD_FENCE;
        }
        if (inState == STATE_MD_FENCE) {
            sink.emit(0, FastSyntaxStyle.STRING, 0);
            return STATE_MD_FENCE;
        }
        if (start < n && s.charAt(start) == '#') {
            sink.emit(start, FastSyntaxStyle.TAG_NAME, FastSyntaxStyle.FLAG_BOLD);
            return STATE_NORMAL;
        }
        if (start < n && s.charAt(start) == '>') {
            sink.emit(start, FastSyntaxStyle.COMMENT, FastSyntaxStyle.FLAG_ITALIC);
            return STATE_NORMAL;
        }
        int i = 0;
        int plainStart = 0;
        int rb = -1;
        int rp = -1;
        while (i < n) {
            char c = s.charAt(i);
            if (c == '`') {
                int end = indexOfChar(s, '`', i + 1);
                if (end > i) {
                    if (i > plainStart) sink.emit(plainStart, FastSyntaxStyle.DEFAULT, 0);
                    sink.emit(i, FastSyntaxStyle.STRING, 0);
                    i = end + 1;
                    plainStart = i;
                    continue;
                }
            } else if ((c == '*' || c == '_') && i + 1 < n && s.charAt(i + 1) == c) {
                int end = indexOf(s, c == '*' ? "**" : "__", i + 2);
                if (end > i + 2) {
                    if (i > plainStart) sink.emit(plainStart, FastSyntaxStyle.DEFAULT, 0);
                    sink.emit(i, FastSyntaxStyle.KEYWORD, FastSyntaxStyle.FLAG_BOLD);
                    i = end + 2;
                    plainStart = i;
                    continue;
                }
            } else if (c == '[') {
                // Do not search the same suffix for each unmatched bracket.
                if (rb <= i) {
                    rb = indexOfChar(s, ']', i + 1);
                    if (rb < 0) rb = n;
                }
                if (rb + 1 < n && s.charAt(rb + 1) == '(') {
                    if (rp < rb + 2) {
                        rp = indexOfChar(s, ')', rb + 2);
                        if (rp < 0) rp = n;
                    }
                    if (rp < n) {
                        if (i > plainStart) sink.emit(plainStart, FastSyntaxStyle.DEFAULT, 0);
                        sink.emit(i, FastSyntaxStyle.VARIABLE, 0);
                        sink.emit(rb + 1, FastSyntaxStyle.CONSTANT, 0);
                        i = rp + 1;
                        plainStart = i;
                        continue;
                    }
                }
            }
            i++;
        }
        if (plainStart < n) sink.emit(plainStart, FastSyntaxStyle.DEFAULT, 0);
        return STATE_NORMAL;
    }

    private static boolean isCssNumStart(CharSequence s, int pos) {
        if (pos == 0) return true;
        char p = s.charAt(pos - 1);
        return p == ' ' || p == '\t' || p == ':' || p == '(' || p == ',' || p == '/' || p == ';';
    }

    private static int scanSmaliWordEnd(CharSequence s, int n, int start) {
        int i = start;
        while (i < n) {
            char c = s.charAt(i);
            if (isIdentPart(c, false, true) || c == '/') i++;
            else break;
        }
        return i;
    }

    private static boolean looksLikeSmaliType(CharSequence s, int start) {
        int semi = indexOfCharRange(s, ';', start + 1, Math.min(s.length(), start + 241));
        if (semi <= start + 1 || semi - start > 240) return false;
        for (int i = start + 1; i < semi; i++) {
            char c = s.charAt(i);
            if (!isIdentPart(c, true, false) && c != '/' && c != '-') return false;
        }
        return true;
    }
}

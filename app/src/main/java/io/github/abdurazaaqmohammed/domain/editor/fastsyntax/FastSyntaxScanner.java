package io.github.abdurazaaqmohammed.domain.editor.fastsyntax;

import static io.github.abdurazaaqmohammed.domain.editor.fastsyntax.FastScanUtil.*;

import java.util.ArrayList;
import java.util.HashMap;

/**
 * Single-pass O(n) syntax scanner dispatcher driven by a {@link FastSyntaxSpec}.
 * Guarantees linear time (no regex backtracking) and bounds unclosed single-line
 * strings to their line so a missing quote never tints the rest of a document.
 */
public final class FastSyntaxScanner {

    /** No open multi-line construct entering the line. */
    public static final int STATE_NORMAL = 0;
    private static final int STATE_BLOCK_COMMENT_BASE = 1;
    private static final int STATE_BLOCK_COMMENT_LIMIT = 100;
    private static final int STATE_STRING_DOUBLE = 101;
    private static final int STATE_STRING_SINGLE = 102;
    private static final int STATE_STRING_BACKTICK = 103;
    private static final int STATE_TRIPLE_DOUBLE = 104;
    private static final int STATE_TRIPLE_SINGLE = 105;
    private static final int STATE_RUST_RAW_STR_BASE = 120;
    private static final int STATE_RUST_RAW_STR_LIMIT = 140;
    private static final int STATE_LUA_LONG_STR_BASE = 200;
    private static final int STATE_LUA_LONG_CMT_BASE = 300;

    private static final int STATE_CPP_RAW_BASE = 600;
    private final HashMap<String, Integer> cppRawStates = new HashMap<>();
    private final ArrayList<String> cppRawDelims = new ArrayList<>();

    public FastSyntaxScanner() {
    }

    private synchronized int internCppRawDelim(String delim) {
        Integer existing = cppRawStates.get(delim);
        if (existing != null) return existing;
        int state = STATE_CPP_RAW_BASE + cppRawDelims.size();
        cppRawDelims.add(delim);
        cppRawStates.put(delim, state);
        return state;
    }

    private synchronized String cppRawDelimForState(int state) {
        int index = state - STATE_CPP_RAW_BASE;
        return index < cppRawDelims.size() ? cppRawDelims.get(index) : ")\"";
    }

    /** Use the same scanner for all lines that share a state. */
    public int scanLine(FastSyntaxSpec spec, CharSequence line, int inState,
                        int maxSpans, FastSyntaxStyle.SpanSink out) {
        EmittingSink sink = new EmittingSink(out, maxSpans);
        int len = line.length();
        if (len == 0) {
            sink.emit(0, defaultStateStyle(inState), 0);
            return endOfLineState(spec, inState);
        }
        switch (spec.mode) {
            case "json":
                return FastStructuredScanners.scanJsonLine(spec, line, len, inState, sink);
            case "xml":
            case "html":
                return FastStructuredScanners.scanMarkupLine(spec, line, len, inState, "html".equals(spec.mode), sink);
            case "css":
                return FastStructuredScanners.scanCssLine(spec, line, len, inState, sink);
            case "prop":
                return FastStructuredScanners.scanPropLine(line, len, sink);
            case "smali":
                return FastStructuredScanners.scanSmaliLine(spec, line, len, sink);
            case "markdown":
                return FastStructuredScanners.scanMarkdownLine(line, len, inState, sink);
            default:
                return scanCodeLine(spec, line, len, inState, sink);
        }
    }

    private static int defaultStateStyle(int state) {
        if (isBlockCommentState(state) || isLuaLongCommentState(state)) return FastSyntaxStyle.COMMENT;
        if (state == STATE_STRING_DOUBLE || state == STATE_STRING_SINGLE
                || state == STATE_STRING_BACKTICK || state == STATE_TRIPLE_DOUBLE
                || state == STATE_TRIPLE_SINGLE || isRustRawStringState(state)
                || isLuaLongStringState(state) || isCppRawStringState(state)
                || state == FastStructuredScanners.STATE_MD_FENCE) {
            return FastSyntaxStyle.STRING;
        }
        return FastSyntaxStyle.DEFAULT;
    }

    private static int endOfLineState(FastSyntaxSpec spec, int state) {
        if (state == STATE_STRING_DOUBLE || state == STATE_STRING_SINGLE) {
            return spec.multilineStrings ? state : STATE_NORMAL;
        }
        return state;
    }

    private int scanCodeLine(FastSyntaxSpec spec, CharSequence s, int n,
                             int inState, EmittingSink sink) {
        int i = 0;
        boolean canStartRegex = true;
        if (isBlockCommentState(inState)) {
            int nextIdx = consumeBlockComment(spec, s, n, 0, inState, sink);
            if (nextIdx < 0) return -nextIdx;
            i = nextIdx;
        } else if (isLuaLongCommentState(inState)) {
            int eqCount = inState - STATE_LUA_LONG_CMT_BASE;
            sink.emit(0, FastSyntaxStyle.COMMENT, 0);
            int end = findLuaLongClose(s, n, 0, eqCount);
            if (end < 0) return inState;
            i = end;
        } else if (isLuaLongStringState(inState)) {
            int eqCount = inState - STATE_LUA_LONG_STR_BASE;
            sink.emit(0, FastSyntaxStyle.STRING, 0);
            int end = findLuaLongClose(s, n, 0, eqCount);
            if (end < 0) return inState;
            i = end;
            canStartRegex = false;
        } else if (isRustRawStringState(inState)) {
            int hashes = inState - STATE_RUST_RAW_STR_BASE;
            sink.emit(0, FastSyntaxStyle.STRING, 0);
            int end = findHashQuoteClose(s, n, 0, '"', hashes);
            if (end < 0) return inState;
            i = end;
            canStartRegex = false;
        } else if (isCppRawStringState(inState)) {
            String delim = cppRawDelimForState(inState);
            sink.emit(0, FastSyntaxStyle.STRING, 0);
            int close = indexOf(s, delim, 0);
            if (close < 0) return inState;
            i = close + delim.length();
            canStartRegex = false;
        } else if (inState == STATE_TRIPLE_DOUBLE || inState == STATE_TRIPLE_SINGLE) {
            char q = inState == STATE_TRIPLE_DOUBLE ? '"' : '\'';
            int end = consumeTripleString(s, n, 0, q);
            sink.emit(0, FastSyntaxStyle.STRING, 0);
            if (end < 0) return inState;
            i = end;
            canStartRegex = false;
        } else if (inState == STATE_STRING_DOUBLE || inState == STATE_STRING_SINGLE
                || inState == STATE_STRING_BACKTICK) {
            char q = inState == STATE_STRING_DOUBLE ? '"' : (inState == STATE_STRING_SINGLE ? '\'' : '`');
            boolean allowMulti = inState == STATE_STRING_BACKTICK || spec.multilineStrings
                    || (inState == STATE_STRING_DOUBLE && ("c".equals(spec.mode) || "cpp".equals(spec.mode)) && endsWithUnescapedBackslash(s, n));
            int end = consumeQuoted(s, n, 0, q, true, allowMulti);
            emitQuotedRange(s, 0, end < 0 ? n : end, FastSyntaxStyle.STRING, false, sink);
            if (end < 0) return inState;
            i = end;
            canStartRegex = false;
        }

        int firstNonWs = skipWs(s, n, 0);
        while (i < n) {
            char c = s.charAt(i);
            if (c == ' ' || c == '\t' || c == '\r') {
                i++;
                continue;
            }
            if (spec.hashPreprocessor && i == firstNonWs && c == '#') {
                sink.emit(i, FastSyntaxStyle.META, 0);
                int j = i + 1;
                while (j < n && (s.charAt(j) == ' ' || s.charAt(j) == '\t')) j++;
                while (j < n && isIdentPart(s.charAt(j), false, false)) j++;
                if (j < n) {
                    int rest = skipWs(s, n, j);
                    if (rest < n && (s.charAt(rest) == '"' || s.charAt(rest) == '<')) {
                        char close = s.charAt(rest) == '"' ? '"' : '>';
                        int endQ = indexOfChar(s, close, rest + 1);
                        sink.emit(j, FastSyntaxStyle.DEFAULT, 0);
                        sink.emit(rest, FastSyntaxStyle.STRING, 0);
                        i = endQ >= 0 ? endQ + 1 : n;
                        continue;
                    }
                }
                i = j;
                continue;
            }
            if (spec.luaLongBrackets && c == '-' && i + 1 < n && s.charAt(i + 1) == '-') {
                int eq = matchLuaLongOpen(s, n, i + 2);
                if (eq >= 0) {
                    sink.emit(i, FastSyntaxStyle.COMMENT, 0);
                    int close = findLuaLongClose(s, n, i + 4 + eq, eq);
                    if (close < 0) return STATE_LUA_LONG_CMT_BASE + eq;
                    i = close;
                    continue;
                }
            }
            FastSyntaxSpec.BlockComment bc = matchBlockCommentOpen(spec, s, i);
            if (bc != null) {
                int bcState = encodeBlockComment(spec, bc);
                sink.emit(i, FastSyntaxStyle.COMMENT, 0);
                int after = consumeBlockCommentBody(bc, s, n, i + bc.start.length(), 1, bcState);
                if (after < 0) return -after;
                i = after;
                continue;
            }
            if (matchesAny(spec.lineComments, s, i)) {
                sink.emit(i, FastSyntaxStyle.COMMENT, 0);
                return STATE_NORMAL;
            }
            if (spec.tripleStrings && i + 2 < n
                    && (c == '"' || c == '\'') && s.charAt(i + 1) == c && s.charAt(i + 2) == c) {
                int end = consumeTripleString(s, n, i + 3, c);
                sink.emit(i, FastSyntaxStyle.STRING, 0);
                if (end < 0) return c == '"' ? STATE_TRIPLE_DOUBLE : STATE_TRIPLE_SINGLE;
                i = end;
                canStartRegex = false;
                continue;
            }
            if (spec.rawStrings && isRawStringStart(s, n, i)) {
                int rawRes = tryScanRawString(s, n, i, spec, sink);
                if (rawRes == -STATE_TRIPLE_DOUBLE || rawRes == -STATE_TRIPLE_SINGLE
                        || rawRes == -STATE_STRING_DOUBLE
                        || (rawRes <= -STATE_RUST_RAW_STR_BASE && rawRes > -STATE_RUST_RAW_STR_LIMIT)
                        || rawRes <= -STATE_CPP_RAW_BASE) {
                    return -rawRes;
                }
                if (rawRes > i) {
                    i = rawRes;
                    canStartRegex = false;
                    continue;
                }
            }
            if (spec.luaLongBrackets && c == '[') {
                int eq = matchLuaLongOpen(s, n, i);
                if (eq >= 0) {
                    sink.emit(i, FastSyntaxStyle.STRING, 0);
                    int close = findLuaLongClose(s, n, i + 2 + eq, eq);
                    if (close < 0) return STATE_LUA_LONG_STR_BASE + eq;
                    i = close;
                    canStartRegex = false;
                    continue;
                }
            }
            if (spec.doubleQuoteString && c == '"') {
                boolean allowCont = spec.multilineStrings
                        || (("c".equals(spec.mode) || "cpp".equals(spec.mode)) && endsWithUnescapedBackslash(s, n));
                int end = consumeQuoted(s, n, i + 1, '"', true, allowCont);
                emitQuotedRange(s, i, end < 0 ? n : end, FastSyntaxStyle.STRING, true, sink);
                if (end < 0) return STATE_STRING_DOUBLE;
                i = end;
                canStartRegex = false;
                continue;
            }
            if ((spec.singleQuoteString || spec.singleQuoteChar) && c == '\'') {
                if (spec.rustLifetimes && i + 1 < n && isIdentStart(s.charAt(i + 1))) {
                    int j = i + 2;
                    while (j < n && isIdentPart(s.charAt(j), false, false)) j++;
                    if (j >= n || s.charAt(j) != '\'') {
                        sink.emit(i, FastSyntaxStyle.LABEL, 0);
                        i = j;
                        canStartRegex = false;
                        continue;
                    }
                }
                boolean allowSingleEsc = !spec.mode.equals("shell");
                int end = consumeQuoted(s, n, i + 1, '\'', allowSingleEsc, spec.multilineStrings && spec.singleQuoteString);
                if (allowSingleEsc) emitQuotedRange(s, i, end < 0 ? n : end, FastSyntaxStyle.STRING, true, sink);
                else sink.emit(i, FastSyntaxStyle.STRING, 0);
                if (end < 0 && spec.singleQuoteString && spec.multilineStrings) return STATE_STRING_SINGLE;
                i = end < 0 ? n : end;
                canStartRegex = false;
                continue;
            }
            if (spec.backtickStrings && c == '`') {
                int end = consumeQuoted(s, n, i + 1, '`', true, true);
                emitQuotedRange(s, i, end < 0 ? n : end, FastSyntaxStyle.STRING, true, sink);
                if (end < 0) return STATE_STRING_BACKTICK;
                i = end;
                canStartRegex = false;
                continue;
            }
            if (spec.regexLiterals && c == '/' && canStartRegex && i + 1 < n
                    && s.charAt(i + 1) != '/' && s.charAt(i + 1) != '*') {
                int end = tryScanRegexEnd(s, n, i);
                if (end > i + 1) {
                    sink.emit(i, FastSyntaxStyle.STRING, 0);
                    i = end;
                    canStartRegex = false;
                    continue;
                }
            }
            if (spec.shellDollarVars && c == '$') {
                int j = scanShellVarEnd(s, n, i);
                sink.emit(i, FastSyntaxStyle.VARIABLE, 0);
                i = j;
                canStartRegex = false;
                continue;
            }
            if ((spec.annotations || spec.decoratorAt) && c == '@') {
                int j = i + 1;
                while (j < n && (isIdentPart(s.charAt(j), false, false) || s.charAt(j) == '.')) j++;
                if (j > i + 1) {
                    sink.emit(i, FastSyntaxStyle.META, 0);
                    i = j;
                    canStartRegex = false;
                    continue;
                }
            }
            if (isDigit(c) || (c == '.' && i + 1 < n && isDigit(s.charAt(i + 1)))) {
                int j = scanNumberEnd(s, n, i, spec.numberSuffixes, "cpp".equals(spec.mode));
                sink.emit(i, FastSyntaxStyle.NUMBER, 0);
                i = j;
                canStartRegex = false;
                continue;
            }
            if (isIdentStart(c) || (spec.dollarIdent && c == '$')) {
                int j = scanIdentEnd(s, n, i, spec.dollarIdent, spec.hyphenIdent);
                String word = sub(s, i, j, spec.caseInsensitive);
                int style = classifyWord(spec, s, n, i, j, word);
                sink.emit(i, style, 0);
                i = j;
                canStartRegex = style == FastSyntaxStyle.KEYWORD
                        || spec.containsWord(spec.wordOperators, word);
                continue;
            }
            if (isOperatorChar(c)) {
                sink.emit(i, FastSyntaxStyle.OPERATOR, 0);
                canStartRegex = c != ')' && c != ']';
                i++;
                continue;
            }
            sink.emit(i, FastSyntaxStyle.DEFAULT, 0);
            canStartRegex = c == '(' || c == '[' || c == '{' || c == ',' || c == ';' || c == ':' || c == '?';
            i++;
        }
        return STATE_NORMAL;
    }

    private static int classifyWord(FastSyntaxSpec spec, CharSequence s, int n,
                                    int start, int end, String word) {
        if (spec.containsWord(spec.keywords, word)) return FastSyntaxStyle.KEYWORD;
        if (spec.containsWord(spec.keywords2, word)) return FastSyntaxStyle.KEYWORD2;
        if (spec.containsWord(spec.constants, word)) return FastSyntaxStyle.CONSTANT;
        if (spec.containsWord(spec.wordOperators, word)) return FastSyntaxStyle.OPERATOR;
        if (spec.containsWord(spec.types, word)) return FastSyntaxStyle.TYPE;
        if (spec.containsWord(spec.builtins, word)) return FastSyntaxStyle.KEYWORD2;
        if (spec.highlightFuncCalls) {
            int next = skipWs(s, n, end);
            if (next < n && s.charAt(next) == '(') return FastSyntaxStyle.FUNC_NAME;
        }
        if (end > start && isUpperStart(s.charAt(start)) && hasLowercase(s, start, end)
                && (spec.mode.equals("java") || spec.mode.equals("rust") || spec.mode.equals("cpp"))) {
            return FastSyntaxStyle.TYPE;
        }
        return FastSyntaxStyle.DEFAULT;
    }

    private static int consumeQuoted(CharSequence s, int n, int start, char quote,
                                     boolean allowEscape, boolean allowMulti) {
        int i = start;
        while (i < n) {
            char c = s.charAt(i++);
            if (allowEscape && c == '\\') {
                if (i < n) i++;
                continue;
            }
            if (c == quote) return i;
        }
        return allowMulti ? -1 : n;
    }

    private static int consumeTripleString(CharSequence s, int n, int start, char q) {
        int i = start;
        while (i < n) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < n) {
                i += 2;
                continue;
            }
            if (c == q && i + 2 < n && s.charAt(i + 1) == q && s.charAt(i + 2) == q) return i + 3;
            i++;
        }
        return -1;
    }

    private static boolean hasLowercase(CharSequence s, int start, int end) {
        for (int i = start; i < end; i++) {
            char c = s.charAt(i);
            if (c >= 'a' && c <= 'z') return true;
        }
        return false;
    }

    private static boolean isRawStringStart(CharSequence s, int n, int start) {
        char c = s.charAt(start);
        if (c == 'r' || c == 'R' || c == 'b' || c == 'B' || c == 'u' || c == 'U' || c == 'f' || c == 'F') {
            if (start + 1 >= n) return false;
            char next = s.charAt(start + 1);
            return next == '"' || next == '\'' || ((c == 'r' || c == 'b') && next == '#')
                    || (c == 'b' && next == 'r' && start + 2 < n
                    && (s.charAt(start + 2) == '"' || s.charAt(start + 2) == '#'));
        }
        return false;
    }

    private int tryScanRawString(CharSequence s, int n, int start,
                                        FastSyntaxSpec spec, EmittingSink sink) {
        int i = start + 1;
        char first = s.charAt(start);
        boolean rustMode = "rust".equals(spec.mode);
        boolean cppRaw = "cpp".equals(spec.mode);
        if (rustMode && first == 'b' && i < n && s.charAt(i) == 'r') {
            first = 'r';
            i++;
        }
        if (cppRaw && first == 'R' && i < n && s.charAt(i) == '"') {
            int paren = indexOfCharRange(s, '(', i + 1, Math.min(n, i + 18));
            if (paren >= 0) {
                String delim = ")" + sub(s, i + 1, paren, false) + "\"";
                int close = indexOf(s, delim, paren + 1);
                sink.emit(start, FastSyntaxStyle.STRING, 0);
                return close >= 0 ? close + delim.length() : -internCppRawDelim(delim);
            }
        }
        int hashes = 0;
        if (rustMode && first == 'r') {
            while (i < n && s.charAt(i) == '#') {
                hashes++;
                i++;
            }
        }
        if (i >= n || (s.charAt(i) != '"' && s.charAt(i) != '\'')) return start;
        char q = s.charAt(i++);
        if (spec.tripleStrings && i + 1 < n && s.charAt(i) == q && s.charAt(i + 1) == q) {
            int end = consumeTripleString(s, n, i + 2, q);
            sink.emit(start, FastSyntaxStyle.STRING, 0);
            if (end < 0) return -(q == '"' ? STATE_TRIPLE_DOUBLE : STATE_TRIPLE_SINGLE);
            return end;
        }
        sink.emit(start, FastSyntaxStyle.STRING, 0);
        if (rustMode && first == 'r') {
            int close = findHashQuoteClose(s, n, i, q, hashes);
            if (close < 0) {
                return hashes < (STATE_RUST_RAW_STR_LIMIT - STATE_RUST_RAW_STR_BASE)
                        ? -(STATE_RUST_RAW_STR_BASE + hashes) : n;
            }
            return close;
        }
        boolean allowCont = q == '"' && (("c".equals(spec.mode) || cppRaw) && endsWithUnescapedBackslash(s, n));
        int end = consumeQuoted(s, n, i, q, true, allowCont);
        int finalEnd = end < 0 ? n : end;
        if (first != 'r' && first != 'R') {
            emitQuotedRange(s, i - 1, finalEnd, FastSyntaxStyle.STRING, true, sink);
        }
        return end < 0 ? -STATE_STRING_DOUBLE : finalEnd;
    }

    private static int findHashQuoteClose(CharSequence s, int n, int start, char q, int hashes) {
        int i = start;
        while (i < n) {
            if (s.charAt(i) == q) {
                boolean matched = true;
                for (int h = 0; h < hashes; h++) {
                    if (i + 1 + h >= n || s.charAt(i + 1 + h) != '#') {
                        matched = false;
                        break;
                    }
                }
                if (matched) return i + 1 + hashes;
            }
            i++;
        }
        return -1;
    }

    private static int tryScanRegexEnd(CharSequence s, int n, int start) {
        int i = start + 1;
        boolean inClass = false;
        while (i < n) {
            char c = s.charAt(i++);
            if (c == '\\' && i < n) {
                i++;
                continue;
            }
            if (c == '[') inClass = true;
            else if (c == ']') inClass = false;
            else if (c == '/' && !inClass) {
                while (i < n && isLetter(s.charAt(i))) i++;
                return i;
            }
        }
        return start;
    }

    private static int scanShellVarEnd(CharSequence s, int n, int start) {
        int i = start + 1;
        if (i >= n) return i;
        char c = s.charAt(i);
        if (c == '{') {
            int close = indexOfChar(s, '}', i + 1);
            return close >= 0 ? close + 1 : n;
        }
        if (c == '?' || c == '#' || c == '@' || c == '*' || c == '$' || c == '!' || isDigit(c)) return i + 1;
        while (i < n && isIdentPart(s.charAt(i), false, false)) i++;
        return i;
    }

    private static int consumeBlockComment(FastSyntaxSpec spec, CharSequence s, int n,
                                             int start, int state, EmittingSink sink) {
        int raw = state - STATE_BLOCK_COMMENT_BASE;
        int bcIndex = raw / 20;
        int depth = (raw % 20) + 1;
        if (spec.blockComments.length == 0) return n;
        if (bcIndex < 0 || bcIndex >= spec.blockComments.length) bcIndex = 0;
        sink.emit(start, FastSyntaxStyle.COMMENT, 0);
        return consumeBlockCommentBody(spec.blockComments[bcIndex], s, n, start, depth,
                STATE_BLOCK_COMMENT_BASE + bcIndex * 20);
    }

    private static int consumeBlockCommentBody(FastSyntaxSpec.BlockComment bc, CharSequence s, int n,
                                                 int start, int depth, int baseState) {
        int i = start;
        int d = depth;
        while (i < n) {
            if (bc.nested && startsWith(s, bc.start, i)) {
                d++;
                i += bc.start.length();
                continue;
            }
            if (startsWith(s, bc.end, i)) {
                d--;
                i += bc.end.length();
                if (d <= 0) return i;
                continue;
            }
            i++;
        }
        return -(baseState + Math.min(19, d - 1));
    }

    private static FastSyntaxSpec.BlockComment matchBlockCommentOpen(FastSyntaxSpec spec, CharSequence s, int i) {
        for (FastSyntaxSpec.BlockComment bc : spec.blockComments) {
            if (startsWith(s, bc.start, i)) return bc;
        }
        return null;
    }

    private static int encodeBlockComment(FastSyntaxSpec spec, FastSyntaxSpec.BlockComment bc) {
        for (int idx = 0; idx < spec.blockComments.length; idx++) {
            if (spec.blockComments[idx] == bc) return STATE_BLOCK_COMMENT_BASE + Math.min(4, idx) * 20;
        }
        return STATE_BLOCK_COMMENT_BASE;
    }

    private static int matchLuaLongOpen(CharSequence s, int n, int start) {
        if (start >= n || s.charAt(start) != '[') return -1;
        int i = start + 1;
        while (i < n && s.charAt(i) == '=') i++;
        return (i < n && s.charAt(i) == '[') ? Math.min(90, i - start - 1) : -1;
    }

    private static int findLuaLongClose(CharSequence s, int n, int start, int eqCount) {
        int i = start;
        while (i < n) {
            if (s.charAt(i) == ']') {
                int j = i + 1;
                int eq = 0;
                while (j < n && s.charAt(j) == '=' && eq < eqCount) {
                    j++;
                    eq++;
                }
                if (eq == eqCount && j < n && s.charAt(j) == ']') return j + 1;
            }
            i++;
        }
        return -1;
    }

    private static boolean matchesAny(String[] prefixes, CharSequence s, int pos) {
        for (String p : prefixes) {
            if (startsWith(s, p, pos)) return true;
        }
        return false;
    }

    private static boolean isBlockCommentState(int s) {
        return s >= STATE_BLOCK_COMMENT_BASE && s < STATE_BLOCK_COMMENT_LIMIT;
    }

    private static boolean isRustRawStringState(int s) {
        return s >= STATE_RUST_RAW_STR_BASE && s < STATE_RUST_RAW_STR_LIMIT;
    }

    private static boolean isLuaLongStringState(int s) {
        return s >= STATE_LUA_LONG_STR_BASE && s < STATE_LUA_LONG_CMT_BASE;
    }

    private static boolean isLuaLongCommentState(int s) {
        return s >= STATE_LUA_LONG_CMT_BASE && s < FastStructuredScanners.STATE_MD_FENCE;
    }

    private static boolean isCppRawStringState(int s) {
        return s >= STATE_CPP_RAW_BASE;
    }
}

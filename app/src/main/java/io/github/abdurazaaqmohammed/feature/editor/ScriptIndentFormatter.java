package io.github.abdurazaaqmohammed.feature.editor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliIndentFormatter;

/**
 * Structural indentation for Python and Lua, whose blocks are delimited by
 * keywords and indentation rather than braces.
 *
 * <p>These are formatters, not parsers: they rebuild leading indentation from
 * block structure while leaving code, strings and comments byte-for-byte
 * intact. That covers the daily case (pasted or badly indented snippets)
 * without pretending to reflow expressions.
 *
 * <p>Python rules: a logical line ending in {@code :} opens one level;
 * {@code else}/{@code elif}/{@code except}/{@code finally}/{@code case} close
 * one level for their own line and open a new one; brackets and trailing
 * backslashes indent continuation lines one extra level; original source
 * indentation is used as a dedent signal so normal code keeps its structure.
 * Lines inside triple-quoted strings are never touched. Source with leading
 * tabs outside those strings or formfeeds is returned unchanged.
 *
 * <p>Lua rules: {@code function}, {@code then}, {@code do} and {@code repeat}
 * open a level; {@code end} and {@code until} close one; {@code else} and
 * {@code elseif} sit at their {@code if}'s level and open a new body. Long
 * strings and long comments ({@code [[...]]}, {@code --[[...]]}) are copied
 * verbatim.
 *
 * <p>Malformed input (unbalanced brackets, unclosed string or block) is
 * returned unchanged, so the editor keeps the buffer rather than damaging it.
 */
public final class ScriptIndentFormatter {

    private static final String UNIT = SmaliIndentFormatter.INDENT_UNIT;
    // Keep literals as opaque tokens: they are code and separate adjacent keywords.
    private static final String LITERAL_TOKEN = " 0 ";
    private static final Set<String> PYTHON_DEDENT = new HashSet<>(
            Arrays.asList("else", "elif", "except", "finally", "case"));
    private static final Pattern LUA_KEYWORD = Pattern.compile(
            "\\b(function|then|do|repeat|end|until|else|elseif)\\b");
    private static final Pattern LUA_LEADING = Pattern.compile(
            "^(end|until|else|elseif)\\b");

    private ScriptIndentFormatter() {
    }

    public static String formatPython(String raw) {
        return new Scanner(true).format(raw);
    }

    public static String formatLua(String raw) {
        return new Scanner(false).format(raw);
    }

    private record Block(int out, int source) {}

    private static final class Scanner {
        private final boolean python;
        private final List<Block> pythonBlocks = new ArrayList<>();
        private final List<Integer> luaBlocks = new ArrayList<>();
        private int bracketDepth;
        private boolean backslashContinuation;
        private int pendingOut = -1;
        private String activeDelimiter;
        private int literalOut;
        private boolean literalContinuation;
        private boolean failed;

        Scanner(boolean python) {
            this.python = python;
            pythonBlocks.add(new Block(0, 0));
            luaBlocks.add(0);
        }

        String format(String raw) {
            if (raw == null || raw.isEmpty()) return raw;
            // Formfeeds can reset Python's indentation column; preserve the whole buffer.
            if (python && raw.indexOf('\f') >= 0) return raw;
            String[] lines = raw.split("\n", -1);
            boolean trailingNewline = raw.endsWith("\n");
            if (trailingNewline) {
                lines = Arrays.copyOf(lines, lines.length - 1);
            }
            List<String> out = new ArrayList<>(lines.length);
            for (String line : lines) {
                out.add(formatLine(line));
                if (failed) return raw;
            }
            if (bracketDepth != 0 || activeDelimiter != null
                    || (!python && luaBlocks.size() > 1)) {
                return raw;
            }
            String joined = String.join("\n", out);
            return trailingNewline ? joined + "\n" : joined;
        }

        private String formatLine(String line) {
            boolean startedInside = activeDelimiter != null;
            // Python tabs use eight-column stops; do not rewrite unsupported indentation.
            if (python && !startedInside && hasLeadingTab(line)) {
                failed = true;
                return line;
            }
            int sourceIndent = sourceIndent(line);
            boolean wasContinuation = continuation();
            backslashContinuation = false;
            Scan scan = scan(line);
            if (failed) return line;

            if (startedInside) {
                // Content of a multi-line literal: byte-for-byte.
                String code = scan.code.toString().trim();
                if (!python) luaIndent(code, wasContinuation);
                applyAfter(code, literalOut, literalContinuation);
                return line;
            }
            String code = scan.code.toString().trim();
            String body = stripLeadingIndent(line);
            if (code.isEmpty()) {
                if (scan.hadComment || scan.hadLongComment) {
                    int base = pendingOut >= 0 ? pendingOut : currentOut();
                    if (wasContinuation) base += UNIT.length();
                    return indentText(base) + body;
                }
                return body;
            }
            int out = python ? pythonIndent(code, sourceIndent, wasContinuation)
                    : luaIndent(code, wasContinuation);
            if (activeDelimiter != null) {
                literalOut = out;
                literalContinuation = wasContinuation;
            }
            applyAfter(code, out, wasContinuation);
            return indentText(out) + body;
        }

        private void applyAfter(String code, int out, boolean wasContinuation) {
            if (code.isEmpty()) return;
            if (python) {
                if (code.endsWith(":") && bracketDepth == 0) {
                    pendingOut = wasContinuation ? out : out + UNIT.length();
                }
            } else {
                applyLuaBlocks(code);
            }
        }

        private int pythonIndent(String code, int sourceIndent, boolean wasContinuation) {
            // Physical continuation lines cannot change the enclosing suite's indentation.
            if (wasContinuation) return currentOut() + UNIT.length();
            String first = firstWord(code);
            // Only repair a flattened suite here. Source dedents below close real suites;
            // the first case and clauses after inline suites have no body block to close.
            if (pendingOut < 0 && PYTHON_DEDENT.contains(first) && code.endsWith(":")
                    && pythonBlocks.size() > 1
                    && sourceIndent == pythonBlocks.get(pythonBlocks.size() - 1).source()
                    && sourceIndent == pythonBlocks.get(pythonBlocks.size() - 2).source()) {
                pythonBlocks.remove(pythonBlocks.size() - 1);
            }
            while (pythonBlocks.size() > 1
                    && sourceIndent < pythonBlocks.get(pythonBlocks.size() - 1).source()) {
                pythonBlocks.remove(pythonBlocks.size() - 1);
            }
            if (pendingOut >= 0) {
                pythonBlocks.add(new Block(pendingOut, sourceIndent));
                pendingOut = -1;
            }
            return currentOut();
        }

        private int luaIndent(String code, boolean wasContinuation) {
            Matcher leading = LUA_LEADING.matcher(code);
            if (leading.find()) {
                luaBlocks.remove(luaBlocks.size() - 1);
                if (luaBlocks.isEmpty()) {
                    failed = true;
                    luaBlocks.add(0);
                    return 0;
                }
            }
            if (wasContinuation) return luaTop() + UNIT.length();
            return luaTop();
        }

        private boolean continuation() {
            return bracketDepth > 0 || backslashContinuation;
        }

        private int currentOut() {
            return python ? pythonBlocks.get(pythonBlocks.size() - 1).out() : luaTop();
        }

        private int luaTop() {
            return luaBlocks.get(luaBlocks.size() - 1);
        }

        private Scan scan(String line) {
            Scan scan = new Scan();
            StringBuilder code = scan.code;
            int i = 0;
            while (i < line.length()) {
                if (activeDelimiter != null) {
                    int close = python ? stringEnd(line, i, activeDelimiter)
                            : line.indexOf(activeDelimiter, i);
                    if (close < 0) return scan;
                    i = close + activeDelimiter.length();
                    activeDelimiter = null;
                    continue;
                }
                char c = line.charAt(i);
                if (python) {
                    if (c == '#') {
                        scan.hadComment = true;
                        break;
                    }
                    if (c == '\\' && (i + 1 == line.length()
                            || (i + 2 == line.length() && line.charAt(i + 1) == '\r'))) {
                        backslashContinuation = true;
                        code.append(c);
                        i++;
                        continue;
                    }
                    if (c == '"' || c == '\'') {
                        code.append(LITERAL_TOKEN);
                        i = consumeString(line, i, c);
                        continue;
                    }
                    if (c == ')' || c == ']' || c == '}') {
                        if (bracketDepth == 0) {
                            failed = true;
                            return scan;
                        }
                        bracketDepth--;
                    } else if (c == '(' || c == '[' || c == '{') {
                        bracketDepth++;
                    }
                    code.append(c);
                    i++;
                    continue;
                }
                if (c == '-' && i + 1 < line.length() && line.charAt(i + 1) == '-') {
                    int[] longComment = longBracket(line, i + 2);
                    if (longComment != null) {
                        scan.hadLongComment = true;
                        code.append(' ');
                        activeDelimiter = closing(longComment[1]);
                        i = longComment[0];
                        continue;
                    }
                    scan.hadComment = true;
                    break;
                }
                if (c == '[') {
                    int[] longString = longBracket(line, i);
                    if (longString != null) {
                        code.append(LITERAL_TOKEN);
                        activeDelimiter = closing(longString[1]);
                        i = longString[0];
                        continue;
                    }
                    bracketDepth++;
                    code.append(c);
                    i++;
                    continue;
                }
                if (c == '"' || c == '\'') {
                    code.append(LITERAL_TOKEN);
                    i = consumeSimpleString(line, i, c);
                    continue;
                }
                if (c == ']' || c == ')' || c == '}') {
                    bracketDepth--;
                    if (bracketDepth < 0) {
                        failed = true;
                        bracketDepth = 0;
                        return scan;
                    }
                } else if (c == '(' || c == '{') {
                    bracketDepth++;
                }
                code.append(c);
                i++;
            }

            return scan;
        }

        private int consumeString(String line, int start, char quote) {
            boolean triple = line.startsWith("" + quote + quote + quote, start);
            if (!triple) return consumeSimpleString(line, start, quote);
            String delimiter = "" + quote + quote + quote;
            int close = stringEnd(line, start + 3, delimiter);
            if (close < 0) {
                activeDelimiter = delimiter;
                return line.length();
            }
            return close + 3;
        }

        private static int stringEnd(String line, int start, String delimiter) {
            for (int i = start; i < line.length(); i++) {
                if (line.charAt(i) == '\\') {
                    i++;
                } else if (line.startsWith(delimiter, i)) {
                    return i;
                }
            }
            return -1;
        }

        private int consumeSimpleString(String line, int start, char quote) {
            int i = start + 1;
            while (i < line.length()) {
                char c = line.charAt(i);
                if (c == '\\') {
                    i += 2;
                    continue;
                }
                if (c == quote) return i + 1;
                i++;
            }
            // Unsupported or unfinished quoted strings must not be partially formatted.
            failed = true;
            return line.length();
        }

        private void applyLuaBlocks(String code) {
            Matcher matcher = LUA_KEYWORD.matcher(code);
            List<String> keywords = new ArrayList<>();
            while (matcher.find()) keywords.add(matcher.group(1));
            int start = 0;
            if (LUA_LEADING.matcher(code).find()) {
                // luaIndent already consumed exactly one leading closing keyword.
                if (keywords.get(0).equals("else")) {
                    luaBlocks.add(luaTop() + UNIT.length());
                }
                start = 1;
            }
            for (int i = start; i < keywords.size(); i++) {
                String keyword = keywords.get(i);
                switch (keyword) {
                    case "function":
                    case "then":
                    case "do":
                    case "repeat":
                        luaBlocks.add(luaTop() + UNIT.length());
                        break;
                    case "else":
                    case "elseif":
                        luaBlocks.remove(luaBlocks.size() - 1);
                        if (luaBlocks.isEmpty()) {
                            failed = true;
                            luaBlocks.add(0);
                            return;
                        }
                        luaBlocks.add(luaTop() + UNIT.length());
                        break;
                    case "end":
                    case "until":
                        luaBlocks.remove(luaBlocks.size() - 1);
                        if (luaBlocks.isEmpty()) {
                            failed = true;
                            luaBlocks.add(0);
                            return;
                        }
                        break;
                    default:
                        break;
                }
            }
        }

        private static boolean hasLeadingTab(String line) {
            for (int i = 0; i < line.length(); i++) {
                char c = line.charAt(i);
                if (c == '\t') return true;
                if (c != ' ') return false;
            }
            return false;
        }

        private static int sourceIndent(String line) {
            int count = 0;
            for (int i = 0; i < line.length(); i++) {
                char c = line.charAt(i);
                if (c == ' ') count++;
                else if (c == '\t') count += 4;
                else break;
            }
            return count;
        }

        private static String stripLeadingIndent(String line) {
            int i = 0;
            while (i < line.length() && (line.charAt(i) == ' ' || line.charAt(i) == '\t')) {
                i++;
            }
            return line.substring(i);
        }

        private static String indentText(int count) {
            StringBuilder out = new StringBuilder(count);
            for (int i = 0; i < count; i++) out.append(' ');
            return out.toString();
        }

        private static String firstWord(String code) {
            if (code.isEmpty()) return "";
            Matcher word = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]*").matcher(code);
            return word.find() ? word.group() : "";
        }

        private static int[] longBracket(String line, int start) {
            if (start >= line.length() || line.charAt(start) != '[') return null;
            int i = start + 1;
            int equals = 0;
            while (i < line.length() && line.charAt(i) == '=') {
                equals++;
                i++;
            }
            if (i >= line.length() || line.charAt(i) != '[') return null;
            return new int[]{i + 1, equals};
        }

        private static String closing(int equals) {
            StringBuilder out = new StringBuilder("]");
            for (int i = 0; i < equals; i++) out.append('=');
            out.append(']');
            return out.toString();
        }
    }

    private static final class Scan {
        final StringBuilder code = new StringBuilder();
        boolean hadComment;
        boolean hadLongComment;
    }
}

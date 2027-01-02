package io.github.abdurazaaqmohammed.ui.editor.dex.utils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.HiddenApiRestriction;

/** Source locations come from the displayed smali, not dex iteration order or raw pool text. */
public final class SmaliSearchText {
    private SmaliSearchText() {}

    public record Literal(int line, int column, String source, String value, String enclosingMethod,
                          int methodStartLine, String annotationArrayKey) {
        public Literal(int line, int column, String source, String value) {
            this(line, column, source, value, null, -1, null);
        }

        public Literal(int line, int column, String source, String value, String enclosingMethod, int methodStartLine) {
            this(line, column, source, value, enclosingMethod, methodStartLine, null);
        }
    }

    public record LiteralReplacement(String value, int count) {}

    public record ReplaceResult(String text, int count) {}

    @FunctionalInterface
    public interface LiteralReplacer {
        LiteralReplacement replace(String decoded) throws Exception;
    }

    @FunctionalInterface
    private interface LiteralVisitor {
        void visit(int line, int lineStart, int absStart, int absEnd,
                   String trimmedSource, String enclosingMethod, int methodStartLine,
                   String annotationArrayKey) throws Exception;
    }

    public static List<Literal> literals(String smali) {
        List<Literal> out = new ArrayList<>();
        try {
            forEachLiteral(smali, (line, lineStart, absStart, absEnd, trimmedSource, method, methodStartLine, arrayKey) -> {
                String raw = smali.substring(absStart, absEnd);
                out.add(new Literal(line, absStart - lineStart, trimmedSource,
                        unescape(raw), method, methodStartLine, arrayKey));
            });
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        return out;
    }

    public static ReplaceResult replaceLiterals(String smali, LiteralReplacer replacer) throws Exception {
        if (smali == null || replacer == null) {
            return new ReplaceResult(smali, 0);
        }
        final StringBuilder[] outHolder = new StringBuilder[1];
        final int[] state = new int[2]; // [0] = lastCopied, [1] = totalCount
        forEachLiteral(smali, (line, lineStart, absStart, absEnd, trimmedSource, method, methodStartLine, arrayKey) -> {
            String decoded = unescape(smali.substring(absStart, absEnd));
            LiteralReplacement rep = replacer.replace(decoded);
            if (rep != null && rep.count() > 0) {
                if (outHolder[0] == null) {
                    outHolder[0] = new StringBuilder(smali.length());
                }
                outHolder[0].append(smali, state[0], absStart);
                outHolder[0].append(escape(rep.value()));
                state[0] = absEnd;
                state[1] += rep.count();
            }
        });
        if (state[1] == 0 || outHolder[0] == null) {
            return new ReplaceResult(smali, 0);
        }
        outHolder[0].append(smali, state[0], smali.length());
        return new ReplaceResult(outHolder[0].toString(), state[1]);
    }

    private static void forEachLiteral(String smali, LiteralVisitor visitor) throws Exception {
        if (smali == null) return;
        int start = 0, line = 0, annotationDepth = 0;
        String currentMethod = null;
        int currentMethodStartLine = -1;
        String annotationArrayKey = null;
        int annotationArrayDepth = -1;
        while (start < smali.length()) {
            int end = smali.indexOf('\n', start);
            if (end < 0) end = smali.length();
            String source = smali.substring(start, end);
            String trimmed = source.trim();
            if (tokenAt(trimmed, 0, ".method")) {
                currentMethod = declaredSignature(trimmed, ".method");
                if (currentMethod == null) {
                    int p = trimmed.lastIndexOf(' ');
                    currentMethod = p != -1 ? trimmed.substring(p + 1) : trimmed;
                }
                currentMethodStartLine = line;
            } else if (endDirective(trimmed, "method")) {
                currentMethod = null;
                currentMethodStartLine = -1;
            }
            if (tokenAt(trimmed, 0, ".annotation") || tokenAt(trimmed, 0, ".subannotation")
                    || (annotationDepth > 0 && subannotationValue(trimmed))) annotationDepth++;
            if (annotationDepth > 0 && annotationArrayKey == null) {
                String openedKey = annotationArrayStartKey(trimmed);
                if (openedKey != null) {
                    annotationArrayKey = openedKey;
                    annotationArrayDepth = annotationDepth;
                }
            }
            if (annotationDepth > 0 || tokenAt(trimmed, 0, "const-string")
                    || tokenAt(trimmed, 0, "const-string/jumbo") || tokenAt(trimmed, 0, ".field")) {
                boolean escaped = false;
                int quote = -1;
                for (int i = 0; i < source.length(); i++) {
                    char c = source.charAt(i);
                    if (escaped) { escaped = false; continue; }
                    if (quote < 0 && c == '#') break;
                    if (quote >= 0 && c == '\\') { escaped = true; continue; }
                    if (c == '"') {
                        if (quote < 0) quote = i;
                        else {
                            String activeArrayKey = (annotationArrayKey != null
                                    && annotationDepth == annotationArrayDepth) ? annotationArrayKey : null;
                            visitor.visit(line, start, start + quote + 1, start + i,
                                    trimmed, currentMethod, currentMethodStartLine, activeArrayKey);
                            quote = -1;
                        }
                    }
                }
            }
            if (annotationArrayKey != null && annotationDepth == annotationArrayDepth
                    && trimmed.equals("}")) {
                annotationArrayKey = null;
                annotationArrayDepth = -1;
            }
            if (endDirective(trimmed, "annotation") || endDirective(trimmed, "subannotation")) {
                if (annotationDepth == annotationArrayDepth) {
                    annotationArrayKey = null;
                    annotationArrayDepth = -1;
                }
                annotationDepth = Math.max(0, annotationDepth - 1);
            }
            start = end + 1;
            line++;
        }
    }

    /** Returns the element name when a line opens a multi-line annotation array (e.g. {@code d2 = &#123;}). */
    private static String annotationArrayStartKey(String trimmed) {
        if (!trimmed.endsWith("{")) return null;
        int eq = -1;
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c == '#' || c == '"' || c == '\'') return null;
            if (c == '=') { eq = i; break; }
        }
        if (eq <= 0) return null;
        String key = trimmed.substring(0, eq).trim();
        String rhs = trimmed.substring(eq + 1).trim();
        return (!key.isEmpty() && rhs.equals("{")) ? key : null;
    }

    /** Match complete tokens, not a literal space or an opcode/directive prefix. */
    private static boolean tokenAt(String text, int start, String token) {
        int end = start + token.length();
        return text.startsWith(token, start) && (end == text.length()
                || Character.isWhitespace(text.charAt(end)) || text.charAt(end) == '#');
    }

    private static int skipWhitespace(String text, int start) {
        while (start < text.length() && Character.isWhitespace(text.charAt(start))) start++;
        return start;
    }

    private static boolean endDirective(String text, String kind) {
        return tokenAt(text, 0, ".end") && tokenAt(text, skipWhitespace(text, 4), kind);
    }

    private static boolean subannotationValue(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            // An assignment directive must precede a literal/comment, never
            // occur inside one. Do not normalize whitespace in string values.
            if (c == '#' || c == '"' || c == '\'') return false;
            if (c == '=') return tokenAt(text, skipWhitespace(text, i + 1), ".subannotation");
        }
        return false;
    }

    /** Escapes control characters, backslashes, and quotes for Smali string literals. */
    public static String escape(String value) {
        if (value == null || value.isEmpty()) return "";
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                case '\\' -> out.append("\\\\");
                case '"' -> out.append("\\\"");
                default -> {
                    if (c < 0x20 || c == 0x7f) {
                        out.append(String.format(Locale.US, "\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.toString();
    }

    public static String unescape(String literal) {
        StringBuilder out = new StringBuilder(literal.length());
        for (int i = 0; i < literal.length(); i++) {
            char c = literal.charAt(i);
            if (c != '\\' || i + 1 >= literal.length()) { out.append(c); continue; }
            char next = literal.charAt(++i);
            switch (next) {
                case 'n' -> out.append('\n');
                case 'r' -> out.append('\r');
                case 't' -> out.append('\t');
                case 'b' -> out.append('\b');
                case 'f' -> out.append('\f');
                case '\\', '"', '\'' -> out.append(next);
                case 'u' -> {
                    if (i + 4 < literal.length()) {
                        try {
                            out.append((char) Integer.parseInt(literal.substring(i + 1, i + 5), 16));
                            i += 4;
                        } catch (NumberFormatException e) { out.append(c).append(next); }
                    } else out.append(c).append(next);
                }
                default -> out.append(c).append(next);
            }
        }
        return out.toString();
    }

    public static int declarationLine(String smali, String directive, String signature) {
        if (smali == null || signature == null) return -1;
        int start = 0, line = 0;
        while (start < smali.length()) {
            int end = smali.indexOf('\n', start);
            if (end < 0) end = smali.length();
            String text = smali.substring(start, end).trim();
            if (tokenAt(text, 0, directive) && signature.equals(declaredSignature(text, directive))) return line;
            start = end + 1;
            line++;
        }
        return -1;
    }

    /** Read the declaration's member, never search its initializer or trailing comment. */
    private static String declaredSignature(String text, String directive) {
        boolean field = directive.equals(".field");
        if (!field && !directive.equals(".method")) return null;
        DeclarationReader reader = new DeclarationReader(text, directive.length());
        char separator = field ? ':' : '(';
        String name;
        while (true) {
            name = reader.name();
            if (name == null) return null;
            reader.whitespace();
            if (reader.peek() == separator) break;
            if (AccessFlags.getAccessFlag(name) == null && HiddenApiRestriction.forName(name) == null) return null;
        }
        reader.position++;
        StringBuilder signature = new StringBuilder(name);
        signature.append(separator);
        if (!field) {
            reader.whitespace();
            while (reader.peek() != ')') {
                String parameter = reader.type(false);
                if (parameter == null) return null;
                signature.append(parameter);
                reader.whitespace();
            }
            reader.position++;
            signature.append(')');
        }
        String type = reader.type(!field);
        if (type == null) return null;
        signature.append(type);
        reader.whitespace();
        char trailing = reader.peek();
        return trailing == '\0' || trailing == '#' || (field && trailing == '=') ? signature.toString() : null;
    }

    private static final class DeclarationReader {
        private final String text;
        private int position;

        private DeclarationReader(String text, int position) {
            this.text = text;
            this.position = position;
        }

        private char peek() { return position < text.length() ? text.charAt(position) : '\0'; }
        private void whitespace() { position = skipWhitespace(text, position); }

        private String name() {
            whitespace();
            if (peek() == '`') return quotedName();
            int start = position;
            while (position < text.length()) {
                char c = peek();
                if (Character.isWhitespace(c) || ":()=#\"'`;[]/".indexOf(c) >= 0) break;
                position++;
            }
            return position == start ? null : text.substring(start, position);
        }

        private String quotedName() {
            int start = ++position;
            int end = text.indexOf('`', start);
            if (end < 0 || end == start) return null;
            position = end + 1;
            return text.substring(start, end);
        }

        private String type(boolean allowVoid) {
            whitespace();
            StringBuilder type = new StringBuilder();
            while (peek() == '[') {
                type.append('[');
                position++;
                whitespace();
            }
            char kind = peek();
            if ("ZBSCIJFD".indexOf(kind) >= 0 || (kind == 'V' && allowVoid && type.length() == 0)) {
                position++;
                return type.append(kind).toString();
            }
            if (kind != 'L') return null;
            type.append('L');
            position++;
            boolean hasName = false;
            while (peek() != ';') {
                char c = peek();
                if (c == '\0' || Character.isWhitespace(c) || "()=#\"':[]".indexOf(c) >= 0) return null;
                if (c == '`') {
                    String quoted = quotedName();
                    if (quoted == null) return null;
                    type.append(quoted);
                } else {
                    type.append(c);
                    position++;
                }
                hasName = true;
            }
            if (!hasName) return null;
            position++;
            return type.append(';').toString();
        }
    }
}

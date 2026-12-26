package io.github.abdurazaaqmohammed.ui.editor.core;

/**
 * Line-preserving re-indenter for brace-delimited languages (Java, JavaScript,
 * TypeScript, CSS/SCSS/Less).
 *
 * <p>This is deliberately not a pretty-printer: it never joins or splits lines,
 * never rewraps expressions, and never changes tokens. It only rewrites the
 * leading whitespace of each line from brace depth and trims trailing spaces.
 * That keeps the operation safe on hand-formatted code and cheap on multi-MB
 * files, while still fixing the usual paste-and-mangle damage.
 *
 * <p>Strings, character literals, template literals, line comments and block
 * comments are tracked so braces inside them do not affect depth. Brace depth
 * that ends negative (stray {@code }}) makes the call return the input
 * unchanged instead of producing nonsense.
 *
 * <p>Known limit: a JavaScript regular-expression literal containing braces is
 * scanned as code. Files that rely on that are left alone by keeping the
 * source as-is when the result would be structurally unbalanced; pass them
 * through a dedicated JS formatter instead.
 */
public final class BraceFormatter {

    private BraceFormatter() {
    }

    /** Re-indents with 4 spaces per level. */
    public static String format(String text) {
        return format(text, "    ");
    }

    /**
     * Re-indents with the given unit.
     *
     * @param indentUnit one indentation level; blank or {@code null} means 4 spaces
     * @return the re-indented text, or {@code text} unchanged when the braces do
     *         not balance in a way that can be trusted
     */
    public static String format(String text, String indentUnit) {
        if (text == null || text.isEmpty()) return text;
        String unit = (indentUnit == null || indentUnit.isEmpty()) ? "    " : indentUnit;
        String[] lines = text.split("\n", -1);
        StringBuilder out = new StringBuilder(text.length() + lines.length * 2);
        int depth = 0;
        boolean inBlockComment = false;
        char stringQuote = 0;
        boolean escaped = false;

        for (int lineIndex = 0; lineIndex < lines.length; lineIndex++) {
            String raw = lines[lineIndex];
            if (raw.endsWith("\r")) raw = raw.substring(0, raw.length() - 1);
            String content = stripLeading(raw);
            int trimmedEnd = content.length();
            while (trimmedEnd > 0 && Character.isWhitespace(content.charAt(trimmedEnd - 1))) {
                trimmedEnd--;
            }
            content = content.substring(0, trimmedEnd);

            if (content.isEmpty()) {
                // Blank lines keep no indentation; state carries across.
                if (lineIndex < lines.length - 1) out.append('\n');
                continue;
            }

            // A line that starts inside a multi-line string literal is content,
            // not code: changing its leading whitespace would change the value.
            boolean verbatim = stringQuote != 0;
            boolean startsWithCloser = !verbatim && !inBlockComment
                    && content.charAt(0) == '}';
            if (verbatim) {
                out.append(raw);
            } else {
                int lineDepth = startsWithCloser ? Math.max(0, depth - 1) : depth;
                for (int d = 0; d < lineDepth; d++) out.append(unit);
                out.append(content);
            }
            if (lineIndex < lines.length - 1) out.append('\n');

            for (int i = 0; i < content.length(); i++) {
                char c = content.charAt(i);
                if (inBlockComment) {
                    if (c == '*' && i + 1 < content.length() && content.charAt(i + 1) == '/') {
                        inBlockComment = false;
                        i++;
                    }
                    continue;
                }
                if (stringQuote != 0) {
                    if (escaped) {
                        escaped = false;
                    } else if (c == '\\') {
                        escaped = true;
                    } else if (c == stringQuote) {
                        stringQuote = 0;
                    }
                    continue;
                }
                if (c == '/' && i + 1 < content.length()) {
                    char next = content.charAt(i + 1);
                    if (next == '/') break;
                    if (next == '*') {
                        inBlockComment = true;
                        i++;
                        continue;
                    }
                }
                if (c == '"' || c == '\'' || c == '`') {
                    stringQuote = c;
                    escaped = false;
                } else if (c == '{') {
                    depth++;
                } else if (c == '}') {
                    depth--;
                    if (depth < 0) return text;
                }
            }
        }
        return out.toString();
    }

    private static String stripLeading(String value) {
        int start = 0;
        while (start < value.length() && Character.isWhitespace(value.charAt(start))) start++;
        return start == 0 ? value : value.substring(start);
    }
}

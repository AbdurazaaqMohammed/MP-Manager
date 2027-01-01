package io.github.abdurazaaqmohammed.domain.editor.arsc;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Codec and tokenizer for the resource editor's Android-style text format:
 *
 * <pre>{@code <string name="about">About</string>}</pre>
 *
 * <p>One entry per line. Kept free of Android/editor classes so the escaping,
 * parsing and highlight boundaries can be exercised by JVM unit tests. The
 * highlighter consumes {@link #tokenize(String)}; the ARSC apply path consumes
 * {@link #parse(String)}.</p>
 */
public final class ArscResourceText {

    private ArscResourceText() {
    }

    /** Highlight categories. Default categories exist so tests can assert them. */
    public enum Kind {
        TAG_OPEN, ATTR_NAME, ATTR_ASSIGN, BRACKET, TEXT, TAG_CLOSE, OTHER
    }

    public static final class Token {
        public final Kind kind;
        public final int start;
        public final int end;

        public Token(Kind kind, int start, int end) {
            this.kind = kind;
            this.start = start;
            this.end = end;
        }

        public String text(String line) {
            if (line == null || start < 0 || end < start || end > line.length()) return "";
            return line.substring(start, end);
        }

        @Override
        public String toString() {
            return kind + "[" + start + "," + end + ")";
        }
    }

    public static final class Entry {
        public final String name;
        public final String value;

        public Entry(String name, String value) {
            this.name = name;
            this.value = value;
        }
    }

    /** A single resource line, allowing whitespace around '=' and before '>'. */
    private static final Pattern LINE = Pattern.compile(
            "^\\s*(<string\\s+name\\s*=\\s*\"([^\"]*)\"\\s*>)(.*?)(</string\\s*>)\\s*$");

    /** Serializes one resource as an Android string element. */
    public static String serializeLine(String name, String value) {
        return "<string name=\"" + escapeAttr(name) + "\">"
                + escapeText(value) + "</string>";
    }

    /**
     * Parses the whole document. Blank lines, an XML declaration, the
     * {@code <resources>} wrapper and comments are allowed. Anything else that
     * is not a complete resource element is rejected: silently skipping a
     * half-typed line would let Apply report success while dropping the edit.
     */
    public static List<Entry> parse(String text) throws IOException {
        List<Entry> out = new ArrayList<>();
        if (text == null || text.isEmpty()) return out;
        Set<String> names = new HashSet<>();
        boolean inComment = false;
        String[] lines = text.split("\\r?\\n", -1);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            if (inComment) {
                int end = trimmed.indexOf("-->");
                if (end >= 0) {
                    rejectCommentTail(trimmed, end, i + 1);
                    inComment = false;
                }
                continue;
            }
            if (trimmed.startsWith("<!--")) {
                int end = trimmed.indexOf("-->");
                if (end < 0) inComment = true;
                else rejectCommentTail(trimmed, end, i + 1);
                continue;
            }
            if (isIgnorableLine(trimmed)) continue;
            Matcher m = LINE.matcher(line);
            if (!m.matches()) {
                throw new IOException("Invalid resource at line " + (i + 1)
                        + ": expected <string name=\"...\">value</string> — " + snippet(trimmed));
            }
            String name = unescape(m.group(2));
            if (name.isEmpty()) {
                throw new IOException("Empty resource name at line " + (i + 1));
            }
            // The serializer escapes '<' in values; a raw one means a second tag
            // was pasted into the line, so reject instead of swallowing it.
            if (m.group(3).indexOf('<') >= 0) {
                throw new IOException("Invalid resource value at line " + (i + 1)
                        + ": escape '<' as &lt;");
            }
            if (!names.add(name)) {
                throw new IOException("Duplicate resource name '" + name + "' at line " + (i + 1));
            }
            out.add(new Entry(name, unescape(m.group(3))));
        }
        if (inComment) {
            throw new IOException("Unfinished comment at end of resource text");
        }
        return out;
    }

    private static void rejectCommentTail(String trimmed, int end, int line) throws IOException {
        String tail = trimmed.substring(end + 3).trim();
        if (!tail.isEmpty()) {
            throw new IOException("Unexpected content after '-->' at line " + line
                    + " — " + snippet(tail));
        }
    }

    private static boolean isIgnorableLine(String trimmed) {
        if (trimmed.startsWith("<?") && trimmed.endsWith("?>")) return true;
        if ("<resources>".equals(trimmed)) return true;
        if ("</resources>".equals(trimmed)) return true;
        return trimmed.startsWith("<resources ") && trimmed.endsWith(">");
    }

    private static String snippet(String s) {
        return s.length() <= 80 ? s : s.substring(0, 80) + "…";
    }

    /**
     * Tokenizes one line for syntax highlighting. Every token is returned in
     * order, including default-colored ones (ATTR_NAME, TEXT, OTHER), so callers
     * can reset a previous color at each boundary.
     */
    public static List<Token> tokenize(String line) {
        List<Token> out = new ArrayList<>();
        if (line == null || line.isEmpty()) return out;
        Matcher m = LINE.matcher(line);
        if (!m.matches()) {
            out.add(new Token(Kind.OTHER, 0, line.length()));
            return out;
        }
        int openStart = m.start(1);
        int openEnd = m.end(1);
        int valueStart = m.start(3);
        int valueEnd = m.end(3);
        int closeStart = m.start(4);
        int closeEnd = m.end(4);

        if (openStart > 0) out.add(new Token(Kind.OTHER, 0, openStart));

        // "<string" without its '>' is the yellow tag token.
        int tagEnd = openStart;
        while (tagEnd < openEnd && !Character.isWhitespace(line.charAt(tagEnd))) tagEnd++;
        out.add(new Token(Kind.TAG_OPEN, openStart, tagEnd));

        int eq = line.indexOf('=', tagEnd);
        if (eq < 0 || eq >= openEnd) {
            if (openEnd > tagEnd) out.add(new Token(Kind.OTHER, tagEnd, openEnd));
        } else {
            int nameStart = tagEnd;
            while (nameStart < eq && Character.isWhitespace(line.charAt(nameStart))) nameStart++;
            if (nameStart > tagEnd) out.add(new Token(Kind.OTHER, tagEnd, nameStart));
            int nameEnd = eq;
            while (nameEnd > nameStart && Character.isWhitespace(line.charAt(nameEnd - 1))) nameEnd--;
            if (nameEnd > nameStart) out.add(new Token(Kind.ATTR_NAME, nameStart, nameEnd));
            if (eq > nameEnd) out.add(new Token(Kind.OTHER, nameEnd, eq));
            int openingQuote = line.indexOf('"', eq + 1);
            int closingQuote = openingQuote < 0 ? -1 : line.indexOf('"', openingQuote + 1);
            int assignEnd = closingQuote < 0 || closingQuote >= openEnd ? openEnd : closingQuote + 1;
            out.add(new Token(Kind.ATTR_ASSIGN, eq, assignEnd));
            if (openEnd - 1 > assignEnd) out.add(new Token(Kind.OTHER, assignEnd, openEnd - 1));
        }
        // Opening tag's closing bracket is yellow; it is the last char of group 1.
        out.add(new Token(Kind.BRACKET, openEnd - 1, openEnd));

        if (valueEnd > valueStart) out.add(new Token(Kind.TEXT, valueStart, valueEnd));
        out.add(new Token(Kind.TAG_CLOSE, closeStart, closeEnd));
        if (closeEnd < line.length()) out.add(new Token(Kind.OTHER, closeEnd, line.length()));
        return out;
    }

    /** Escapes text content, keeping readable quotes and using entities for control chars. */
    public static String escapeText(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '\n' -> sb.append("&#10;");
                case '\r' -> sb.append("&#13;");
                case '\t' -> sb.append("&#9;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    /** Escapes an attribute value; no raw quotes may survive into the line. */
    public static String escapeAttr(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&apos;");
                case '\n' -> sb.append("&#10;");
                case '\r' -> sb.append("&#13;");
                case '\t' -> sb.append("&#9;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    /** Single-pass entity decoding so {@code &amp;lt;} stays {@code &lt;}. */
    public static String unescape(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length());
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c != '&') {
                sb.append(c);
                i++;
                continue;
            }
            int semi = s.indexOf(';', i + 1);
            if (semi < 0 || semi - i > 12) {
                sb.append(c);
                i++;
                continue;
            }
            String entity = s.substring(i + 1, semi);
            String decoded = decodeEntity(entity);
            if (decoded != null) {
                sb.append(decoded);
                i = semi + 1;
            } else {
                sb.append(c);
                i++;
            }
        }
        return sb.toString();
    }

    private static String decodeEntity(String entity) {
        switch (entity) {
            case "amp": return "&";
            case "lt": return "<";
            case "gt": return ">";
            case "quot": return "\"";
            case "apos": return "'";
            default:
                break;
        }
        if (entity.length() > 1 && entity.charAt(0) == '#') {
            try {
                boolean hex = entity.length() > 2 && (entity.charAt(1) == 'x' || entity.charAt(1) == 'X');
                String digits = hex ? entity.substring(2) : entity.substring(1);
                int code = Integer.parseInt(digits, hex ? 16 : 10);
                if (code > 0 && code <= 0x10FFFF) return new String(Character.toChars(code));
            } catch (Exception ignored) {
            }
        }
        return null;
    }
}

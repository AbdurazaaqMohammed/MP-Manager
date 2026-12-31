package io.github.abdurazaaqmohammed.domain.reader.epub;

/**
 * RTF document rules: small RTF text converter.
 * Moved verbatim from feature/reader/TextBookEngine.java:918-1021.
 */
public final class RtfDocument {

    private RtfDocument() {}

    /** Small RTF text converter: paragraphs, tabs, hex escapes and unicode escapes. */
    // Moved verbatim from TextBookEngine.java:918-1014.
    public static String rtfToText(String rtf) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        int len = rtf.length();
        int skipDepth = -1;
        boolean bol = true;
        while (i < len) {
            char c = rtf.charAt(i);
            if (c == '{') {
                i++;
                if (skipDepth > 0) {
                    skipDepth++;
                    continue;
                }
                // Destination groups that carry no body text.
                int save = i;
                while (i < len && rtf.charAt(i) == ' ') i++;
                if (i < len && rtf.charAt(i) == '\\') {
                    int j = i + 1;
                    while (j < len && Character.isLetter(rtf.charAt(j))) j++;
                    String word = rtf.substring(i + 1, j);
                    if (word.equals("fonttbl") || word.equals("colortbl") || word.equals("stylesheet")
                            || word.equals("info") || word.equals("pict") || word.equals("object")
                            || word.equals("header") || word.equals("footer") || word.equals("footnote")) {
                        skipDepth = 1;
                        i = j;
                        continue;
                    }
                    i = save;
                } else {
                    i = save;
                }
                bol = true;
            } else if (c == '}') {
                i++;
                if (skipDepth > 0) {
                    skipDepth--;
                    if (skipDepth == 0) skipDepth = -1;
                }
                bol = true;
            } else if (c == '\\') {
                i++;
                if (i >= len) break;
                char next = rtf.charAt(i);
                if (next == '\'') {
                    if (i + 2 < len && skipDepth < 0) {
                        int hi = hexVal(rtf.charAt(i + 1));
                        int lo = hexVal(rtf.charAt(i + 2));
                        if (hi >= 0 && lo >= 0) out.append((char) ((hi << 4) | lo));
                    }
                    i += 3;
                } else if (Character.isLetter(next)) {
                    int j = i;
                    while (j < len && Character.isLetter(rtf.charAt(j))) j++;
                    String word = rtf.substring(i, j);
                    int paramStart = j;
                    if (j < len && (rtf.charAt(j) == '-' || Character.isDigit(rtf.charAt(j)))) j++;
                    while (j < len && Character.isDigit(rtf.charAt(j))) j++;
                    String param = rtf.substring(paramStart, j);
                    if (j < len && rtf.charAt(j) == ' ') j++;
                    if (skipDepth < 0) {
                        if (word.equals("par") || word.equals("sect") || word.equals("line")) {
                            out.append("\n\n");
                        } else if (word.equals("tab")) {
                            out.append('\t');
                        } else if (word.equals("u") && !param.isEmpty()) {
                            try {
                                int code = Integer.parseInt(param);
                                if (code < 0) code += 65536;
                                out.append((char) code);
                            } catch (NumberFormatException ignored) {
                            }
                        }
                    }
                    i = j;
                } else {
                    if (skipDepth < 0) {
                        if (next == '\\' || next == '{' || next == '}') out.append(next);
                        else if (next == '~') out.append(' ');
                        else if (next == '\n' || next == '\r') out.append('\n');
                    }
                    i++;
                }
                bol = false;
            } else if (c == '\n' || c == '\r') {
                i++;
            } else {
                if (skipDepth < 0) out.append(c);
                i++;
                bol = false;
            }
            if (bol && skipDepth >= 0) {
                // still inside a skipped group
            }
        }
        return out.toString();
    }

    // Moved verbatim from TextBookEngine.java:1016-1021.
    private static int hexVal(char c) {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= 'a' && c <= 'f') return c - 'a' + 10;
        if (c >= 'A' && c <= 'F') return c - 'A' + 10;
        return -1;
    }
}

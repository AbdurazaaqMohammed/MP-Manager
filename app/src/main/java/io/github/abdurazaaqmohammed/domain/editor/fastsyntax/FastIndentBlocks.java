package io.github.abdurazaaqmohammed.domain.editor.fastsyntax;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure JVM indentation-based code block builder for {@code FastSyntaxLanguage}.
 * Produces indent-count blocks so both unwrapped and word-wrapped renderers draw
 * vertical indent guide lines consistently across JSON, XML, Python, Java, and Smali.
 */
public final class FastIndentBlocks {

    public static final int MAX_LINES_FOR_BLOCKS = 100_000;
    public static final int MAX_BLOCKS = 50_000;

    public interface LineProvider {
        CharSequence lineAt(int line);
    }

    public static final class Block {
        public final int startLine;
        public final int startColumn;
        public final int endLine;
        public final int endColumn;
        public final boolean toBottomOfEndLine;

        public Block(int startLine, int startColumn, int endLine, int endColumn, boolean toBottomOfEndLine) {
            this.startLine = startLine;
            this.startColumn = startColumn;
            this.endLine = endLine;
            this.endColumn = endColumn;
            this.toBottomOfEndLine = toBottomOfEndLine;
        }
    }

    private FastIndentBlocks() {
    }

    /**
     * Returns the visual leading indent width in spaces (tabs expanded to {@code tabSize}),
     * or {@code -1} if the line is empty or whitespace-only.
     */
    public static int leadingIndent(CharSequence line, int tabSize) {
        if (line == null) return -1;
        int n = line.length();
        int step = Math.max(1, tabSize);
        int col = 0;
        for (int i = 0; i < n; i++) {
            char c = line.charAt(i);
            if (c == ' ') {
                col++;
            } else if (c == '\t') {
                col += step - (col % step);
            } else {
                return col;
            }
        }
        return -1;
    }

    private static boolean startsWithCloser(CharSequence line) {
        int n = line.length();
        for (int i = 0; i < n; i++) {
            char c = line.charAt(i);
            if (c == ' ' || c == '\t') continue;
            if (c == '}' || c == ']' || c == ')') return true;
            if (c == '<' && i + 1 < n && line.charAt(i + 1) == '/') return true;
            if (c == '.' && i + 4 <= n
                    && line.charAt(i + 1) == 'e'
                    && line.charAt(i + 2) == 'n'
                    && line.charAt(i + 3) == 'd'
                    && (i + 4 == n || line.charAt(i + 4) == ' ' || line.charAt(i + 4) == '\t')) {
                return true;
            }
            return false;
        }
        return false;
    }

    /** Computes indentation blocks and populates {@code outIndents} when sized to {@code lineCount}. */
    public static List<Block> computeBlocks(int lineCount, LineProvider lines, int tabSize, int[] outIndents) {
        if (lines == null || lineCount <= 1 || lineCount > MAX_LINES_FOR_BLOCKS) {
            if (outIndents != null && lines != null) {
                int count = Math.min(lineCount, outIndents.length);
                for (int i = 0; i < count; i++) {
                    outIndents[i] = leadingIndent(lines.lineAt(i), tabSize);
                }
            }
            return Collections.emptyList();
        }
        List<Block> blocks = new ArrayList<>();
        int[] stackLine = new int[64];
        int[] stackIndent = new int[64];
        int depth = 0;
        int prevLine = -1;
        int prevIndent = -1;

        for (int line = 0; line < lineCount; line++) {
            CharSequence seq = lines.lineAt(line);
            int indent = leadingIndent(seq, tabSize);
            if (outIndents != null && line < outIndents.length) {
                outIndents[line] = indent;
            }
            if (indent < 0) continue;

            if (prevIndent >= 0) {
                if (indent > prevIndent) {
                    if (depth == stackLine.length) {
                        int nextLen = stackLine.length * 2;
                        int[] nl = new int[nextLen];
                        int[] ni = new int[nextLen];
                        System.arraycopy(stackLine, 0, nl, 0, depth);
                        System.arraycopy(stackIndent, 0, ni, 0, depth);
                        stackLine = nl;
                        stackIndent = ni;
                    }
                    stackLine[depth] = prevLine;
                    stackIndent[depth] = prevIndent;
                    depth++;
                } else if (indent < prevIndent) {
                    boolean closer = startsWithCloser(seq);
                    while (depth > 0 && stackIndent[depth - 1] >= indent) {
                        depth--;
                        int startLine = stackLine[depth];
                        int startCol = stackIndent[depth];
                        boolean closeAtCurrent = closer && startCol == indent;
                        int endLine = closeAtCurrent ? line : prevLine;
                        boolean toBottom = !closeAtCurrent;
                        if (blocks.size() < MAX_BLOCKS
                                && (toBottom ? endLine > startLine : endLine > startLine + 1)) {
                            blocks.add(new Block(startLine, startCol, endLine, startCol, toBottom));
                        }
                    }
                }
            }
            prevLine = line;
            prevIndent = indent;
        }

        while (depth > 0) {
            depth--;
            int startLine = stackLine[depth];
            int startCol = stackIndent[depth];
            if (blocks.size() < MAX_BLOCKS && prevLine > startLine) {
                blocks.add(new Block(startLine, startCol, prevLine, startCol, true));
            }
        }
        return blocks;
    }
}

package io.github.abdurazaaqmohammed.ui.editor.dex.utils;

import java.util.List;

/**
 * Pure splice helper for replacing a method body inside smali text.
 * The line-ending and needle semantics intentionally mirror the legacy
 * inline splice in SmaliMethodFieldListFragment.clearMethod(). They are
 * parity, not bugs to fix.
 */
public final class SmaliMethodBlockReplacer {

    private SmaliMethodBlockReplacer() {
    }

    /**
     * Replace the body of the first method block whose header line contains
     * methodSimpleName + methodProto. Returns null when no block is found.
     * "\r" of "\r\n" endings stays attached to untouched line content, and
     * a missing trailing newline stays missing.
     */
    public static String replaceMethodBlock(String smaliText, String methodSimpleName, String methodProto, List<String> newBodyLines) {
        String[] lines = smaliText.split("\n", -1);
        String needle = methodSimpleName + methodProto;
        int start = -1;
        for (int i = 0; i < lines.length; i++) {
            String t = lines[i].trim();
            if (t.startsWith(".method") && t.contains(needle)) {
                start = i;
                break;
            }
        }
        if (start == -1) return null;
        int end = -1;
        for (int i = start + 1; i < lines.length; i++) {
            if (lines[i].trim().startsWith(".end method")) {
                end = i;
                break;
            }
        }
        if (end == -1) return null;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i <= start; i++) sb.append(lines[i]).append('\n');
        for (String b : newBodyLines) sb.append(b).append('\n');
        for (int i = end; i < lines.length; i++) {
            sb.append(lines[i]);
            if (i < lines.length - 1) sb.append('\n');
        }
        return sb.toString();
    }
}

package io.github.abdurazaaqmohammed.domain.editor.text;

/**
 * Mechanical helpers for paged text splitting. These methods came from
 * {@link PagedTextFile}. The bodies did not change. They hold no state.
 * The owner stays in {@link PagedTextFile}.
 */
public final class PagedTextFileOps {

    private PagedTextFileOps() {
    }

    public static int bestCut(StringBuilder buffer, int pageChars) {
        int upper = Math.min(buffer.length() - 1, pageChars);
        int lower = pageChars / 2;
        for (int i = upper; i >= lower; i--) {
            if (buffer.charAt(i) == '\n') return i + 1;
        }
        int cut = Math.min(pageChars, buffer.length());
        if (cut > 0 && cut < buffer.length()
                && Character.isHighSurrogate(buffer.charAt(cut - 1))
                && Character.isLowSurrogate(buffer.charAt(cut))) {
            cut--;
        }
        return cut;
    }

    public static String stripBom(String text, boolean[] sawBom) {
        if (text != null && !text.isEmpty() && text.charAt(0) == '\uFEFF') {
            sawBom[0] = true;
            return text.substring(1);
        }
        return text;
    }

    public static int countLines(CharSequence text) {
        int lines = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') lines++;
        }
        return lines;
    }
}
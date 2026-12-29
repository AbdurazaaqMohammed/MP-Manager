package io.github.abdurazaaqmohammed.domain.editor;

/**
 * Pure decision rules extracted from transformCurrentDocument.
 *
 * Each method mirrors a branch that depends on document length,
 * mode flag, or scope string. No Android or framework types.
 */
public final class DocumentTransformRules {

    public static final DocumentTransformRules DEFAULT_INSTANCE = new DocumentTransformRules();

    private DocumentTransformRules() {
    }

    /**
     * Decide which formatter method to invoke.
     *
     * @return true when compress mode, false when format mode
     * @see UnifiedEditorFragment.java L2308-L2310
     */
    public boolean isCompressMode(boolean compress) {
        return compress;
    }

    /**
     * Determine indentation string length based on compress flag.
     * In compress mode the length is zero. In format mode it is
     * the configured tab size.
     *
     * @param compress whether the user requested compression
     * @param tabSize  the configured tab width (ignored when compress)
     * @return number of spaces for indentation
     * @see UnifiedEditorFragment.java L2296-L2303
     */
    public int computeIndentLength(boolean compress, int tabSize) {
        if (compress) {
            return 0;
        }
        return tabSize;
    }

    /**
     * Resolve the output document name.
     *
     * Uses the file name when present; otherwise falls back to the
     * title string.
     *
     * @param fileName the file name, may be null
     * @param title    the title fallback, may be null
     * @return the non-null name, or the literal string "unknown" when
     *         both inputs are null
     * @see UnifiedEditorFragment.java L2294
     */
    public String resolveName(String fileName, String title) {
        if (fileName != null && !fileName.isEmpty()) {
            return fileName;
        }
        if (title != null && !title.isEmpty()) {
            return title;
        }
        return "unknown";
    }

    /**
     * Build the indent string from its length.
     *
     * @param length the number of spaces
     * @return a string of {@code length} space characters
     * @see UnifiedEditorFragment.java L2302-L2304
     */
    public String buildIndent(int length) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < length; i++) {
            sb.append(' ');
        }
        return sb.toString();
    }

    /**
     * Check whether the document has content worth transforming.
     *
     * @param code the current document text, may be null
     * @return true when the code is null or empty
     * @see UnifiedEditorFragment.java L2314
     */
    public boolean isEmptyCode(String code) {
        return code == null || code.isEmpty();
    }

    /**
     * Detect whether the formatted result differs from the original.
     *
     * @param original the input code
     * @param result   the formatter output, may be null
     * @return true when the two are different
     * @see UnifiedEditorFragment.java L2314
     */
    public boolean hasChanges(String original, String result) {
        return result != null && !result.equals(original);
    }
}

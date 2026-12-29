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

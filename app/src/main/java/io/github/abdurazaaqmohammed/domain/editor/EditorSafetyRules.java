package io.github.abdurazaaqmohammed.domain.editor;

/**
 * Pure-language safety thresholds and decision rules extracted from
 * UnifiedEditorFragment. No Android dependencies.
 *
 * <p>Thresholds and true-tables are ported from:
 * <ul>
 *   <li>{@code AUTO_WORD_WRAP_MAX_CHARS} — L1635</li>
 *   <li>{@code resolveEffectiveWordWrap()} — L1643-L1655</li>
 *   <li>{@code applyAutoSyntax()} JSON / XML block — L3080-L3087</li>
 * </ul>
 */
public final class EditorSafetyRules {
    /** Shared instance for callers that route through an interface-like handle. */
    public static final EditorSafetyRules defaultInstance = new EditorSafetyRules();


    private EditorSafetyRules() {
        // no instances
    }

    // -----------------------------------------------------------------------
    // Threshold — ported verbatim from UnifiedEditorFragment.L1635
    // -----------------------------------------------------------------------

    /**
     * Maximum document length (in characters) below which large-file
     * heuristics may still activate word-wrap for long lines.
     * Original: {@code private static final int AUTO_WORD_WRAP_MAX_CHARS = 4 * 1024 * 1024;}
     */
    public static final int AUTO_WORD_WRAP_MAX_CHARS = 4 * 1024 * 1024;

    // -----------------------------------------------------------------------
    // resolveEffectiveWordWrap — extracted from UnifiedEditorFragment.L1643-L1655
    // -----------------------------------------------------------------------


    // -----------------------------------------------------------------------
    // applyAutoSyntax large-file JSON/XML check — extracted from L3080-L3087
    // -----------------------------------------------------------------------

    /**
     * Decide whether to apply a built-in syntax scope for a large file.
     *
     * <p>Original logic at L3080-L3087 of UnifiedEditorFragment.java:
     * <ul>
     *   <li>{@code jsonOk = "source.json".equals(autoScope) && docLength <= AUTO_WORD_WRAP_MAX_CHARS}</li>
     *   <li>{@code xmlOk = !hasUltraLongLine && "text.xml".equals(autoScope)}</li>
     *   <li>Return {@code true} when either condition holds.</li>
     * </ul>
     *
     * @param autoScope the resolved scope string (e.g. {@code "source.json"})
     * @param docLength current document length
     * @param hasUltraLongLine whether the document has a line exceeding the threshold
     * @return {@code true} when the scope should be applied despite large-file mode
     */
    public boolean shouldApplyScopeInLargeFile(String autoScope,
                                                       int docLength,
                                                       boolean hasUltraLongLine) {
        boolean jsonOk = "source.json".equals(autoScope) && docLength <= AUTO_WORD_WRAP_MAX_CHARS;
        boolean xmlOk = !hasUltraLongLine && "text.xml".equals(autoScope);
        return jsonOk || xmlOk;
    }
}

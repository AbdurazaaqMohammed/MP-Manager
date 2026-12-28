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

    /**
     * Decide whether word-wrap should be enabled based on file size and
     * line-length heuristics.
     *
     * <p>True-table (original L1643-L1655):
     * <table>
     *   <tr><th>sessionOverride</th><th>hasUltraLongLine</th><th>docLen</th><th>largeFile</th><th>Result</th></tr>
     *   <tr><td>not null</td><td>—</td><td>—</td><td>—</td><td>override value</td></tr>
     *   <tr><td>null</td><td>true</td><td>&gt;= threshold</td><td>—</td><td>false</td></tr>
     *   <tr><td>null</td><td>true</td><td>&lt;= threshold</td><td>—</td><td>true</td></tr>
     *   <tr><td>null</td><td>—</td><td>&gt; threshold</td><td>true</td><td>false</td></tr>
     *   <tr><td>all else</td><td>—</td><td>—</td><td>—</td><td>default true</td></tr>
     * </table>
     *
     * @param sessionWordWrapOverride explicit session override, or {@code null}
     * @param hasUltraLongLine whether the document contains a line exceeding the threshold
     * @param docLen document length in characters
     * @param defaultWrap fallback when no heuristic applies
     * @return whether word-wrap should be enabled
     */
    public static  boolean resolveEffectiveWordWrap(Boolean sessionWordWrapOverride,
                                                    boolean hasUltraLongLine,
                                                    int docLen,
                                                    boolean defaultWrap) {
        if (sessionWordWrapOverride != null) {
            return sessionWordWrapOverride;
        }
        if (hasUltraLongLine && docLen <= AUTO_WORD_WRAP_MAX_CHARS) {
            return true;
        }
        return defaultWrap;
    }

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
    public static  boolean shouldApplyScopeInLargeFile(String autoScope,
                                                       int docLength,
                                                       boolean hasUltraLongLine) {
        boolean jsonOk = "source.json".equals(autoScope) && docLength <= AUTO_WORD_WRAP_MAX_CHARS;
        boolean xmlOk = !hasUltraLongLine && "text.xml".equals(autoScope);
        return jsonOk || xmlOk;
    }
}

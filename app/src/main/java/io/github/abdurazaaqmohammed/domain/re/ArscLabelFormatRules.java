package io.github.abdurazaaqmohammed.domain.re;

/**
 * Pure-string formatting rules extracted from ArscEditorPlusActivity.
 *
 * Original class: io.github.abdurazaaqmohammed.re.apk.ArscEditorPlusActivity
 *
 * <p>Methods below reference resource-name strings ("xml", "string") that
 * appear as labels in the editor UI.  They take only java.lang types and
 * return only java.lang types — no Context, View, R, or android imports.</p>
 */
public final class ArscLabelFormatRules {

    public static final ArscLabelFormatRules defaultInstance = new ArscLabelFormatRules();

    // ---- methods extracted verbatim from ArscEditorPlusActivity ----

    // Original method: isTextSearchType (line 453)
    // Original signature: private static boolean isTextSearchType(String type, String[] searchTypes)
    /**
     * Returns true when {@code type} matches one of the text-search types in
     * {@code searchTypes}, or when {@code type} equals the display label
     * {@value #TEXT_LABEL}.
     *
     * @param type       the candidate type to check (may be null)
     * @param searchTypes the array of search type labels [xml, binary, string];
     *                    must have length ≥ 3 (may be null)
     * @return true if the type is a text-search type
     */
    public boolean isTextSearchType(String type, String[] searchTypes) {
        if (type == null || searchTypes == null || searchTypes.length < 3) return false;
        return searchTypes[0].equalsIgnoreCase(type)
                || searchTypes[2].equals(type)
                || TEXT_LABEL.equalsIgnoreCase(type);
    }

    private static final String TEXT_LABEL = "string";
    private static final String XML_LABEL = "xml";

    // Original method: findSearchTypePos (line 460)
    // Original signature: private static int findSearchTypePos(String[] searchTypes, String target)
    /**
     * Finds the position of {@code target} in {@code searchTypes}.  Falls back
     * to a default position when the target is a well-known label.
     *
     * @param searchTypes the array of search type labels (may be null)
     * @param target      the label to find (may be null)
     * @return the index in {@code searchTypes}, or 0 as the default
     */
    public int findSearchTypePos(String[] searchTypes, String target) {
        if (target == null) return 0;
        if (searchTypes != null) {
            for (int i = 0; i < searchTypes.length; i++) {
                if (searchTypes[i].equals(target)) return i;
            }
        }
        if (XML_LABEL.equalsIgnoreCase(target)) return 0;
        if (TEXT_LABEL.equalsIgnoreCase(target)) return 2;
        return 0;
    }
}

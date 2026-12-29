package io.github.abdurazaaqmohammed.domain.editor;

/**
 * Pure rules for translation text handling.
 *
 * Each method keeps the body of one method in TranslationModeActivity.
 * Host fields became method parameters. This file has zero imports.
 */
public final class TranslationMatchRules {

    public static final TranslationMatchRules defaultInstance = new TranslationMatchRules();

    private TranslationMatchRules() {
    }

    /**
     * Verbatim body of TranslationModeActivity.isJsonMode, lines 173-175.
     * The jsonTempPath field becomes a parameter.
     *
     * @param jsonTempPath path of the temporary JSON file, may be null
     * @return true when the path is non-null and not empty
     */
    public boolean isJsonMode(String jsonTempPath) {
        return jsonTempPath != null && !jsonTempPath.isEmpty();
    }

    /**
     * Verbatim body of TranslationModeActivity.isArscMode, lines 177-179.
     * The arscFilePath field becomes a parameter.
     *
     * @param arscFilePath path of the ARSC file, may be null
     * @return true when the path is non-null and not empty
     */
    public boolean isArscMode(String arscFilePath) {
        return arscFilePath != null && !arscFilePath.isEmpty();
    }

    /**
     * Verbatim condition of TranslationModeActivity.translateSingle, line 1119.
     * The match local variable becomes a parameter.
     *
     * @param match dictionary lookup result, may be null
     * @return true when the lookup found a non-empty value
     */
    public boolean hasMatch(String match) {
        return match != null && !match.isEmpty();
    }

    /**
     * Verbatim condition of TranslationModeActivity.showFilterDialog, line 2191.
     * The spec.query access becomes a parameter.
     *
     * @param query filter query text; the host passes a non-null value
     * @return true when the query has text after trim
     */
    public boolean hasText(String query) {
        return !query.trim().isEmpty();
    }

    /**
     * Verbatim ternary of TranslationModeActivity.applyReplaceAll, lines 2364-2365.
     * The eq local variable becomes the method result.
     *
     * @param current   current translation text; the host passes a non-null value
     * @param find      search text; may be null
     * @param matchCase true keeps case; false ignores case
     * @return true when the two texts match under the case rule
     */
    public boolean sameText(String current, String find, boolean matchCase) {
        return matchCase ? current.equals(find) : current.equalsIgnoreCase(find);
    }
}

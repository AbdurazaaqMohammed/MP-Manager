package io.github.abdurazaaqmohammed.domain.editor;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure rules for translation mode paths, text replacement, and save maps.
 * Callers use the defaultInstance handle to reach each method.
 * This class uses Java types only and has no Android dependencies.
 */
public final class TranslationModeMergeRules {

    public static final TranslationModeMergeRules defaultInstance = new TranslationModeMergeRules();

    private TranslationModeMergeRules() {
    }

    /**
     * Checks whether a path ends with the .xml extension in any case.
     *
     * @param path candidate file path, may be null
     * @return true when path is non-null, non-empty, and ends with .xml
     */
    public boolean isXmlPath(String path) {
        return path != null && !path.isEmpty() && path.toLowerCase(Locale.ROOT).endsWith(".xml");
    }

    /**
     * Checks whether the APK XML path argument is present.
     *
     * @param apkXmlFilePath APK XML file path, may be null
     * @return true when apkXmlFilePath is non-null and non-empty
     */
    public boolean isApkXmlPath(String apkXmlFilePath) {
        return apkXmlFilePath != null && !apkXmlFilePath.isEmpty();
    }

    /**
     * Applies one exact, regex, or literal replacement to one string.
     *
     * @param current current text value
     * @param find search text
     * @param replace replacement text
     * @param matchCase true keeps case for exact and literal modes
     * @param regex true uses pattern matching when exact is false
     * @param exact true matches the whole value
     * @param pattern compiled regex pattern for regex mode
     * @return replaced text, or current unchanged when nothing matches
     */
    public String replaceInText(String current, String find, String replace,
                                boolean matchCase, boolean regex, boolean exact, Pattern pattern) {
        if (exact) {
            boolean eq = TranslationMatchRules.defaultInstance.sameText(current, find, matchCase);
            return eq ? replace : current;
        } else if (regex) {
            Matcher m = pattern.matcher(current);
            try {
                return m.replaceAll(replace);
            } catch (IllegalArgumentException | IndexOutOfBoundsException e) {
                return m.replaceAll(Matcher.quoteReplacement(replace));
            }
        }
        return matchCase
                ? current.replace(find, replace)
                : Pattern.compile(Pattern.quote(find),
                        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE)
                        .matcher(current).replaceAll(Matcher.quoteReplacement(replace));
    }

    /**
     * Builds the map of changed translations in insertion order.
     *
     * @param modifiedStrings edited key-value pairs from the adapter
     * @param keepIdentical true keeps entries whose value equals the key
     * @return map of entries to write
     */
    public Map<String, String> collectSaveChanges(Map<String, String> modifiedStrings, boolean keepIdentical) {
        Map<String, String> changes = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : modifiedStrings.entrySet()) {
            if (keepIdentical || !entry.getValue().equals(entry.getKey())) {
                changes.put(entry.getKey(), entry.getValue());
            }
        }
        return changes;
    }

    /**
     * Merges baseline and modified translations for dictionary export.
     * Empty modified values remove their keys. Null keys and values drop out.
     *
     * @param baseline baseline translations
     * @param modified modified translations
     * @return merged map in stable insertion order
     */
    public Map<String, String> mergeNonEmptyTranslations(Map<String, String> baseline,
                                                         Map<String, String> modified) {
        Map<String, String> nonEmpty = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : baseline.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null && !entry.getValue().isEmpty()) {
                nonEmpty.put(entry.getKey(), entry.getValue());
            }
        }
        for (Map.Entry<String, String> entry : modified.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                if (entry.getValue().isEmpty()) {
                    nonEmpty.remove(entry.getKey());
                } else {
                    nonEmpty.put(entry.getKey(), entry.getValue());
                }
            }
        }
        return nonEmpty;
    }

    /**
     * Builds the output APK file name for binary XML translation saves.
     *
     * @param sourceName source APK file name
     * @return name with _xml_translated before the last dot, or .apk suffix
     */
    public String apkXmlOutputName(String sourceName) {
        int dot = sourceName.lastIndexOf('.');
        return dot > 0
                ? sourceName.substring(0, dot) + "_xml_translated" + sourceName.substring(dot)
                : sourceName + "_xml_translated.apk";
    }

    /**
     * Falls back to the default target language for empty input.
     *
     * @param value trimmed language input, may be null
     * @return value when non-empty, otherwise en
     */
    public String orDefaultLanguage(String value) {
        return value == null || value.isEmpty() ? "en" : value;
    }
}

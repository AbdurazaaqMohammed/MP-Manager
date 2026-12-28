package io.github.abdurazaaqmohammed.re.api;

import java.util.List;
import java.util.Map;

/**
 * Common contract for span-preserving text translation engines (JSON, XML)
 * exposed across the {@code re.api} boundary to {@code TranslationModeActivity}.
 */
public interface TextTranslationDocument {

    /** Result of applying translations to a parsed document in-place. */
    final class ApplyTextResult {
        public final String text;
        public final int replacedOccurrences;

        public ApplyTextResult(String text, int replacedOccurrences) {
            this.text = text;
            this.replacedOccurrences = replacedOccurrences;
        }
    }

    /** Unique translatable strings in first-appearance document order. */
    List<String> getUniqueStrings();

    /** Applies {@code translations} in-place, preserving untouched bytes verbatim. */
    ApplyTextResult applyTextTranslations(Map<String, String> translations);
}

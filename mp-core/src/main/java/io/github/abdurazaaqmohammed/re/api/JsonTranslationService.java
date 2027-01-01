package io.github.abdurazaaqmohammed.re.api;

/**
 * Operation-level API over the JSON translation engine.
 *
 * <p>Screen code obtains one instance through {@link ReGateway} and calls
 * {@link #parse} instead of the JSON engine class.
 * The engine stays inside the re domain. The result type is the shared
 * {@link TextTranslationDocument} contract.
 *
 * <p>NOTE: {@link #parse} reports invalid input through the unchecked
 * {@link IllegalArgumentException}. The engine message is preserved.
 * Screen code distinguishes invalid JSON from other failures through that
 * exception type. Do not wrap it in {@link java.io.IOException}.
 */
public interface JsonTranslationService {

    /**
     * Parses raw JSON text and returns the span-preserving document.
     * Extracts only non-empty string values and ignores object keys.
     *
     * @param rawJson the raw JSON text; a leading BOM is skipped
     * @return the parsed document; apply edits through
     *         {@link TextTranslationDocument#applyTextTranslations}
     * @throws IllegalArgumentException when the input is not valid JSON
     */
    TextTranslationDocument parse(String rawJson);
}

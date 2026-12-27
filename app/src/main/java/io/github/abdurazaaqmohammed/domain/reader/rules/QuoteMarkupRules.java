package io.github.abdurazaaqmohammed.domain.reader.rules;

import java.util.List;

/**
 * Pure rules for wrapping saved quote texts in chapter HTML mark elements and
 * decoding strings for reader markup helpers.
 */
public interface QuoteMarkupRules {

    /**
     * Returns a copy of {@code html} with the given quote texts wrapped in
     * {@code <mark class="reader-quote">...</mark>} spans. Quotes are tried in
     * descending text-length order, occurrences already inside a {@code mark}
     * element are skipped, and each quote variant wraps at most 10 occurrences.
     */
    String wrapQuoteTexts(String html, List<String> quoteTexts);

    /** Escapes HTML special characters ({@code &}, {@code <}, {@code >}, {@code "}). */
    String escapeHtml(String text);

    /** Decodes a JS string literal result into plain text. */
    String decodeJsString(String value);

    static QuoteMarkupRules defaultInstance() {
        return new QuoteMarkupRulesImpl();
    }
}

package io.github.abdurazaaqmohammed.domain.reader.rules;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;

import org.junit.Test;
import io.github.abdu.domain.reader.rules.QuoteMarkupRulesImpl;

/** TESTGAP-QuoteMarkupRulesImpl card: decodeJsString + wrapQuoteTexts. */
public class QuoteMarkupRulesImplTest {

    private final QuoteMarkupRulesImpl rules = new QuoteMarkupRulesImpl();

    @Test
    public void decode_js_string_lenient() {
        assertEquals("", rules.decodeJsString(null));
        assertEquals("", rules.decodeJsString(""));
        assertEquals("", rules.decodeJsString("null"));
        assertEquals("abc", rules.decodeJsString("\"abc\""));
        assertEquals("42", rules.decodeJsString("42"));
    }

    @Test
    public void wrap_quote_texts_marks_first_occurrence() {
        String html = rules.wrapQuoteTexts("<p>hello world</p>", Arrays.asList("hello"));
        assertTrue(html.contains("<mark class=\"reader-quote\">hello</mark>"));
        assertTrue(html.startsWith("<p>") && html.endsWith("</p>"));

        String nested = rules.wrapQuoteTexts(
                "<p><mark class=\"reader-quote\">hi</mark></p>", Arrays.asList("hi"));
        assertFalse(nested.contains("<mark class=\"reader-quote\"><mark"));

        assertEquals("<p>x</p>",
                rules.wrapQuoteTexts("<p>x</p>", new ArrayList<String>()));
    }
}
package io.github.abdurazaaqmohammed.domain.reader.epub;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;
import io.github.abdu.domain.reader.epub.BookTextRules;

/** Mirrors the BAKE-SA TextBookEngine test case 15 for BookTextRules (JVM-safe inputs). */
public class BookTextRulesTest {

    @Test
    public void stripSplitAndHeading() {
        // Tags stripped with entities decoded.
        assertEquals("Tom & Jerry", BookTextRules.stripTags("<p>Tom &amp; Jerry</p>"));
        assertEquals("", BookTextRules.stripTags(null));
        // Long html chunks cut at the </p> boundary.
        String longHtml = "<p>" + "word ".repeat(60) + "</p><p>tail</p>";
        List<String> chunks = BookTextRules.splitHtml(longHtml, 120);
        assertTrue(chunks.size() > 1);
        for (String chunk : chunks) {
            assertTrue(chunk.length() <= 120 + 4);
        }
        StringBuilder rejoined = new StringBuilder();
        for (String chunk : chunks) rejoined.append(chunk);
        assertEquals(longHtml, rejoined.toString());
        // Heading detection and the missing-heading fallback.
        assertEquals("Chapter 1", BookTextRules.headingOf("<h1>Chapter 1</h1><p>Hello mobi world.</p>", 0));
        assertEquals("Chapter 2", BookTextRules.headingOf("<p>no heading here</p>", 1));
        assertEquals("Chapter 3", BookTextRules.headingOf(null, 2));
    }
}

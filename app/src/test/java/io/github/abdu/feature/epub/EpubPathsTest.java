package io.github.abdu.feature.epub;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

import java.io.IOException;
import io.github.abdu.feature.epub.EpubPaths;

public class EpubPathsTest {
    @Test public void resolvesParentSegmentsAgainstTheOpfFileBeforeNormalizing() throws Exception {
        assertEquals("OPS/text/ch1.xhtml",
                EpubPaths.resolve("OPS/package/book.opf", "../text/ch1.xhtml#section"));
        assertEquals("OPS/package/book.opf",
                EpubPaths.resolve("OPS/package/book.opf", "#section"));
        assertEquals("text/ch1.xhtml", EpubPaths.resolve("book.opf", "text/./ch1.xhtml"));
    }

    @Test public void decodesUriPathsOnceAndKeepsLiteralPlusSigns() throws Exception {
        assertEquals("OPS/text/a+b %.xhtml", EpubPaths.resolve(
                "OPS/package/book.opf", "../text/a+b%20%25.xhtml#part%202"));
        assertEquals("OPS/text/100%20+文.xhtml", EpubPaths.resolve(
                "OPS/package/book.opf", "../text/100%2520%2B%E6%96%87.xhtml"));
        assertEquals("OPS/a%20+b.xhtml", EpubPaths.normalize("OPS/a%20+b.xhtml"));
        assertEquals("OPS/text/ch1.xhtml", EpubPaths.resolve(
                "OPS/package/book +%.opf", "../text/ch1.xhtml#part"));
    }

    @Test public void rejectsRootEscapesAndNonArchiveReferences() {
        for (String href : new String[] {"../../../escape", "%2e%2e/%2e%2e/%2e%2e/escape",
                "/outside", "https://example.org/ch1", "//host/ch1", "file:///tmp/ch1",
                "..%5cescape", "bad%00name", "bad%uri"}) {
            assertThrows(href, IOException.class,
                    () -> EpubPaths.resolve("OPS/package/book.opf", href));
        }
        assertThrows(IOException.class, () -> EpubPaths.normalize("../outside"));
        assertThrows(IOException.class, () -> EpubPaths.normalize("/absolute"));
    }
}

package io.github.abdurazaaqmohammed.domain.reader.dtocontract;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

import io.github.abdurazaaqmohammed.domain.reader.library.BookInfo;
import io.github.abdurazaaqmohammed.domain.reader.library.Bookmark;

/** Pure-JVM contract tests for {@link Bookmark} and {@link BookInfo}. */
public class BookmarkAndBookInfoContractTest {

    @Test
    public void bookmarkPreservesNonNullFieldsVerbatim() {
        Bookmark b = new Bookmark(3, 0.425f, "  Chapter 3  ", 1700000000123L);
        assertEquals(3, b.unit);
        assertEquals(0.425f, b.fraction, 0.0f);
        assertEquals("  Chapter 3  ", b.label);
        assertEquals(1700000000123L, b.createdAt);

        Bookmark edge = new Bookmark(-1, 1.5f, "", -99L);
        assertEquals(-1, edge.unit);
        assertEquals(1.5f, edge.fraction, 0.0f);
        assertEquals("", edge.label);
        assertEquals(-99L, edge.createdAt);
    }

    @Test
    public void bookmarkNullLabelBecomesEmptyString() {
        Bookmark b = new Bookmark(0, 0f, null, 0L);
        assertEquals("", b.label);
    }

    @Test
    public void bookmarkFieldsArePublicFinal() throws Exception {
        assertFinalPublicField(Bookmark.class, "unit");
        assertFinalPublicField(Bookmark.class, "fraction");
        assertFinalPublicField(Bookmark.class, "label");
        assertFinalPublicField(Bookmark.class, "createdAt");
    }

    @Test
    public void bookInfoNormalizesNullStringsExceptFormat() {
        BookInfo info = new BookInfo(null, null, null, null, 0f, null, 0L, 0L, 0);
        assertEquals("", info.path);
        assertEquals("", info.title);
        assertEquals("", info.author);
        assertEquals("", info.series);
        assertNull(info.format);
        assertEquals(0f, info.seriesIndex, 0.0f);
        assertEquals(0L, info.size);
        assertEquals(0L, info.modified);
        assertEquals(0, info.unitCount);
    }

    @Test
    public void bookInfoPreservesValuesAndFormatVerbatim() {
        BookInfo info = new BookInfo("/books/a.epub", "Title", "Author", "Series",
                2.5f, "EPUB", 123456789L, 1700000000000L, 42);
        assertEquals("/books/a.epub", info.path);
        assertEquals("Title", info.title);
        assertEquals("Author", info.author);
        assertEquals("Series", info.series);
        assertEquals(2.5f, info.seriesIndex, 0.0f);
        assertEquals("EPUB", info.format);
        assertEquals(123456789L, info.size);
        assertEquals(1700000000000L, info.modified);
        assertEquals(42, info.unitCount);

        BookInfo customFormat = new BookInfo("p", "t", "a", "s",
                -1f, "UNKNOWN_FMT", -1L, -5L, -1);
        assertEquals("UNKNOWN_FMT", customFormat.format);
        assertEquals(-1f, customFormat.seriesIndex, 0.0f);
        assertEquals(-1L, customFormat.size);
        assertEquals(-5L, customFormat.modified);
        assertEquals(-1, customFormat.unitCount);
    }

    @Test
    public void bookInfoFieldsArePublicFinal() throws Exception {
        assertFinalPublicField(BookInfo.class, "path");
        assertFinalPublicField(BookInfo.class, "title");
        assertFinalPublicField(BookInfo.class, "author");
        assertFinalPublicField(BookInfo.class, "series");
        assertFinalPublicField(BookInfo.class, "seriesIndex");
        assertFinalPublicField(BookInfo.class, "format");
        assertFinalPublicField(BookInfo.class, "size");
        assertFinalPublicField(BookInfo.class, "modified");
        assertFinalPublicField(BookInfo.class, "unitCount");
    }

    private static void assertFinalPublicField(Class<?> type, String name) throws Exception {
        Field field = type.getField(name);
        assertTrue(Modifier.isPublic(field.getModifiers()));
        assertTrue(Modifier.isFinal(field.getModifiers()));
    }
}

package io.github.abdurazaaqmohammed.domain.reader.dtocontract;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.github.abdurazaaqmohammed.domain.reader.library.BookState;
import io.github.abdurazaaqmohammed.domain.reader.library.Bookmark;
import io.github.abdurazaaqmohammed.domain.reader.library.Quote;

/** Pure-JVM contract tests for {@link Quote} and {@link BookState}. */
public class QuoteAndBookStateContractTest {

    @Test
    public void quoteFiveArgConstructorDefaultsContextAndRect() {
        Quote q = new Quote(2, "quoted text", "my note", 4, 12345L);
        assertEquals(2, q.unit);
        assertEquals("quoted text", q.text);
        assertEquals("my note", q.note);
        assertEquals(4, q.colorIndex);
        assertEquals(12345L, q.createdAt);
        assertEquals("", q.prefix);
        assertEquals("", q.suffix);
        assertAllRectFieldsNaN(q);
        assertFalse(q.hasRect());
        assertNull(q.rect());
    }

    @Test
    public void quoteNullStringsBecomeEmptyStrings() {
        Quote fiveArg = new Quote(0, null, null, 0, 0L);
        assertEquals("", fiveArg.text);
        assertEquals("", fiveArg.note);
        assertEquals("", fiveArg.prefix);
        assertEquals("", fiveArg.suffix);

        Quote sevenArg = new Quote(1, null, null, 2, 3L, null, null);
        assertEquals("", sevenArg.text);
        assertEquals("", sevenArg.note);
        assertEquals("", sevenArg.prefix);
        assertEquals("", sevenArg.suffix);

        Quote nineArg = new Quote(1, null, null, 2, 3L, null, null, new float[]{1, 2, 3, 4});
        assertEquals("", nineArg.text);
        assertEquals("", nineArg.note);
        assertEquals("", nineArg.prefix);
        assertEquals("", nineArg.suffix);
    }

    @Test
    public void quoteSevenArgConstructorKeepsContextWithoutRect() {
        Quote q = new Quote(5, "body", "", 1, 77L, "before ", " after");
        assertEquals("body", q.text);
        assertEquals("", q.note);
        assertEquals("before ", q.prefix);
        assertEquals(" after", q.suffix);
        assertAllRectFieldsNaN(q);
        assertFalse(q.hasRect());
        assertNull(q.rect());
    }

    @Test
    public void quoteValidFourElementRectIsCopiedAndReturnedAsFreshArray() {
        float[] input = {10f, 20f, 30f, 40f};
        Quote q = new Quote(1, "t", "n", 0, 10L, "p", "s", input);

        assertEquals(10f, q.rectX0, 0.0f);
        assertEquals(20f, q.rectY0, 0.0f);
        assertEquals(30f, q.rectX1, 0.0f);
        assertEquals(40f, q.rectY1, 0.0f);
        assertTrue(q.hasRect());

        input[0] = 999f;
        assertEquals(10f, q.rectX0, 0.0f);

        float[] first = q.rect();
        assertEquals(4, first.length);
        assertEquals(10f, first[0], 0.0f);
        assertEquals(20f, first[1], 0.0f);
        assertEquals(30f, first[2], 0.0f);
        assertEquals(40f, first[3], 0.0f);

        float[] second = q.rect();
        assertNotSame(first, second);
        first[0] = -123f;
        assertEquals(10f, q.rectX0, 0.0f);
        assertEquals(10f, q.rect()[0], 0.0f);
    }

    @Test
    public void quoteNullOrNonFourLengthRectYieldsNaNsAndNullRect() {
        int[] invalidLengths = {0, 1, 2, 3, 5, 8};
        for (int len : invalidLengths) {
            float[] rect = new float[len];
            for (int i = 0; i < len; i++) {
                rect[i] = i + 1f;
            }
            Quote q = new Quote(0, "t", "", 0, 0L, "", "", rect);
            assertAllRectFieldsNaN(q);
            assertFalse(q.hasRect());
            assertNull(q.rect());
        }

        Quote nullRect = new Quote(0, "t", "", 0, 0L, "", "", (float[]) null);
        assertAllRectFieldsNaN(nullRect);
        assertFalse(nullRect.hasRect());
        assertNull(nullRect.rect());
    }

    @Test
    public void quoteHasRectDependsOnlyOnRectX0NotNaN() {
        Quote nanFirst = new Quote(0, "t", "", 0, 0L, "", "",
                new float[]{Float.NaN, 2f, 3f, 4f});
        assertTrue(Float.isNaN(nanFirst.rectX0));
        assertEquals(2f, nanFirst.rectY0, 0.0f);
        assertEquals(3f, nanFirst.rectX1, 0.0f);
        assertEquals(4f, nanFirst.rectY1, 0.0f);
        assertFalse(nanFirst.hasRect());
        assertNull(nanFirst.rect());

        Quote nanSecond = new Quote(0, "t", "", 0, 0L, "", "",
                new float[]{1f, Float.NaN, 3f, 4f});
        assertTrue(nanSecond.hasRect());
        float[] rect = nanSecond.rect();
        assertEquals(4, rect.length);
        assertEquals(1f, rect[0], 0.0f);
        assertTrue(Float.isNaN(rect[1]));
        assertEquals(3f, rect[2], 0.0f);
        assertEquals(4f, rect[3], 0.0f);

        Quote infiniteFirst = new Quote(0, "t", "", 0, 0L, "", "",
                new float[]{Float.POSITIVE_INFINITY, 0f, 0f, 0f});
        assertTrue(infiniteFirst.hasRect());
        assertEquals(Float.POSITIVE_INFINITY, infiniteFirst.rect()[0], 0.0f);
    }

    @Test
    public void bookStateDefaultsAndMutableFields() {
        BookState state = new BookState();
        assertEquals(0, state.unit);
        assertEquals(0f, state.fraction, 0.0f);
        assertEquals(0L, state.lastOpenedAt);

        state.unit = 12;
        state.fraction = 0.75f;
        state.lastOpenedAt = 987654321L;
        assertEquals(12, state.unit);
        assertEquals(0.75f, state.fraction, 0.0f);
        assertEquals(987654321L, state.lastOpenedAt);
    }

    @Test
    public void bookStateListsAreNonNullEmptyMutableAndIndependent() {
        BookState a = new BookState();
        BookState b = new BookState();

        assertNotSame(a.bookmarks, b.bookmarks);
        assertNotSame(a.quotes, b.quotes);
        assertNotSame(a.bookmarks, a.quotes);
        assertTrue(a.bookmarks.isEmpty());
        assertTrue(a.quotes.isEmpty());

        Bookmark bookmark = new Bookmark(1, 0.1f, "bm", 1L);
        Quote quote = new Quote(1, "q", "", 0, 2L);
        a.bookmarks.add(bookmark);
        a.quotes.add(quote);

        assertEquals(1, a.bookmarks.size());
        assertSame(bookmark, a.bookmarks.get(0));
        assertEquals(1, a.quotes.size());
        assertSame(quote, a.quotes.get(0));

        assertTrue(b.bookmarks.isEmpty());
        assertTrue(b.quotes.isEmpty());

        a.bookmarks.clear();
        a.quotes.clear();
        assertTrue(a.bookmarks.isEmpty());
        assertTrue(a.quotes.isEmpty());
    }

    private static void assertAllRectFieldsNaN(Quote q) {
        assertTrue(Float.isNaN(q.rectX0));
        assertTrue(Float.isNaN(q.rectY0));
        assertTrue(Float.isNaN(q.rectX1));
        assertTrue(Float.isNaN(q.rectY1));
    }
}

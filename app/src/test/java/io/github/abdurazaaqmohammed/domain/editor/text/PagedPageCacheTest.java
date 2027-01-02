package io.github.abdurazaaqmohammed.domain.editor.text;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import io.github.abdu.domain.editor.text.PagedPageCache;

public class PagedPageCacheTest {

    @Test
    public void defaultCapacityHoldsCurrentAndNeighbours() {
        PagedPageCache cache = new PagedPageCache();
        assertEquals(3, cache.capacity());
        cache.put(1, "one");
        cache.put(2, "two");
        cache.put(3, "three");
        assertEquals(3, cache.size());
        cache.put(4, "four");
        assertEquals(3, cache.size());
        assertNull("oldest entry must be evicted", cache.get(1));
        assertEquals("two", cache.get(2));
    }

    @Test
    public void getRefreshesRecency() {
        PagedPageCache cache = new PagedPageCache(2);
        cache.put(1, "one");
        cache.put(2, "two");
        assertEquals("one", cache.get(1));
        cache.put(3, "three");
        assertFalse(cache.contains(1) && cache.contains(2));
        assertTrue(cache.contains(1));
        assertFalse(cache.contains(2));
    }

    @Test
    public void replacingSavedPageDropsOldTextAndRefreshesRecency() {
        PagedPageCache cache = new PagedPageCache(2);
        cache.put(0, "before save");
        cache.put(1, "neighbour");
        cache.put(0, "saved edits");
        cache.put(2, "next neighbour");

        assertEquals("saved edits", cache.get(0));
        assertFalse("replaced page is newer than its neighbour", cache.contains(1));
        assertEquals(2, cache.size());
    }

    @Test
    public void emptyPageIsCachedNotTreatedAsMiss() {
        PagedPageCache cache = new PagedPageCache();
        cache.put(0, null);
        assertTrue(cache.contains(0));
        assertEquals("", cache.get(0));
        cache.put(1, "");
        assertTrue(cache.contains(1));
    }

    @Test
    public void negativeIndexIsIgnored() {
        PagedPageCache cache = new PagedPageCache();
        cache.put(-1, "nope");
        assertEquals(0, cache.size());
        assertNull(cache.get(-1));
    }

    @Test
    public void missingNeighboursSkipsCachedAndOutOfRangePages() {
        PagedPageCache cache = new PagedPageCache();
        cache.put(1, "one");
        assertArrayEquals(new int[]{0, 2}, cache.missingNeighbours(1, 5));
        assertArrayEquals(new int[0], cache.missingNeighbours(0, 5));
        assertArrayEquals(new int[]{3}, cache.missingNeighbours(4, 5));
        assertArrayEquals(new int[0], cache.missingNeighbours(0, 1));
    }

    @Test
    public void missingNeighboursReturnsBothWhenEmpty() {
        PagedPageCache cache = new PagedPageCache();
        assertArrayEquals(new int[]{0, 2}, cache.missingNeighbours(1, 3));
    }

    @Test
    public void clearAndRemoveDropEntries() {
        PagedPageCache cache = new PagedPageCache();
        cache.put(1, "one");
        cache.put(2, "two");
        cache.remove(1);
        assertFalse(cache.contains(1));
        cache.clear();
        assertEquals(0, cache.size());
    }

    @Test(expected = IllegalArgumentException.class)
    public void capacityMustBePositive() {
        new PagedPageCache(0);
    }
}

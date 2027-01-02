package io.github.abdu.data.prefs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import io.github.abdu.data.prefs.ListPrefs;

/**
 * JVM coverage of the manual-hidden cache helpers: invalidation is scoped to
 * the hidden-paths key, and the cached snapshot is an immutable copy so row
 * binding can read it without touching SharedPreferences or allocating.
 */
public class ListPrefsTest {

    @Test
    public void onlyHiddenKeyInvalidatesCache() {
        assertTrue(ListPrefs.isHiddenKey("manually_hidden_files"));
        assertFalse(ListPrefs.isHiddenKey("sort_by"));
        assertFalse(ListPrefs.isHiddenKey(null));
    }

    @Test
    public void emptyInputYieldsSharedEmptySet() {
        Set<String> empty = ListPrefs.snapshotHidden(Collections.emptySet());
        assertTrue(empty.isEmpty());
        assertSame(Collections.emptySet(), empty);
        assertSame(Collections.emptySet(), ListPrefs.snapshotHidden(null));
    }

    @Test(expected = UnsupportedOperationException.class)
    public void snapshotIsImmutable() {
        Set<String> src = new HashSet<>();
        src.add("/sdcard/secret");
        Set<String> snapshot = ListPrefs.snapshotHidden(src);
        assertEquals(1, snapshot.size());
        assertTrue(snapshot.contains("/sdcard/secret"));
        snapshot.add("/sdcard/other");
    }

    @Test
    public void snapshotIsDetachedFromSource() {
        Set<String> src = new HashSet<>();
        src.add("/sdcard/a");
        Set<String> snapshot = ListPrefs.snapshotHidden(src);
        src.add("/sdcard/b");
        assertEquals(1, snapshot.size());
        assertFalse(snapshot.contains("/sdcard/b"));
    }
}

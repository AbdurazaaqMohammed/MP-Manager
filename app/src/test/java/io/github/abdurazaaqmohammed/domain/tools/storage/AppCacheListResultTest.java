package io.github.abdurazaaqmohammed.domain.tools.storage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;
import io.github.abdu.domain.tools.storage.AppCacheEntry;
import io.github.abdu.domain.tools.storage.AppCacheListResult;

public class AppCacheListResultTest {

    @Test
    public void null_defaults() {
        AppCacheListResult bare = new AppCacheListResult(null, false, false, false, false);
        assertTrue(bare.entries.isEmpty());
        assertEquals(0L, bare.totalCacheBytes);
        assertFalse(bare.needsUsageAccessGrant());
        try {
            bare.entries.add(new AppCacheEntry("com.a", "A", 10L));
            fail("entries must be unmodifiable");
        } catch (UnsupportedOperationException expected) {
            // target contract
        }
    }

    @Test
    public void summation_and_grant_mapping() {
        List<AppCacheEntry> entries = new ArrayList<>();
        entries.add(new AppCacheEntry("com.a", null, 10L));
        entries.add(new AppCacheEntry("com.b", "B", 20L));
        entries.add(new AppCacheEntry("com.c", "C", 40L));
        AppCacheListResult r = new AppCacheListResult(entries, false, false, true, true);
        assertEquals(70L, r.totalCacheBytes);
        assertEquals("com.a", r.entries.get(0).label);
        assertEquals(true, r.needsUsageAccessGrant());
        assertEquals(false, new AppCacheListResult(entries, false, true, true, true).needsUsageAccessGrant());
        assertEquals(false, new AppCacheListResult(entries, true, false, true, true).needsUsageAccessGrant());
        assertEquals(false, new AppCacheListResult(entries, false, false, true, false).needsUsageAccessGrant());
        assertEquals(false, r.rootReady);
        assertEquals(true, r.statsReady);
        assertEquals(true, r.statsSupported);
    }
}

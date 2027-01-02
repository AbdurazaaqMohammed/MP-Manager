package io.github.abdurazaaqmohammed.domain.tools.storage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;
import io.github.abdu.domain.tools.storage.CacheClearResult;

public class CacheClearResultTest {

    @Test
    public void null_defaults_and_success() {
        CacheClearResult bare = new CacheClearResult(0, 0, null, null);
        assertTrue(bare.failedPackages.isEmpty());
        assertTrue(bare.allSucceeded());
        assertEquals("", bare.firstError);
        CacheClearResult cleared = new CacheClearResult(3, 3, new ArrayList<>(), "");
        assertTrue(cleared.allSucceeded());
    }

    @Test
    public void failures_and_defense() {
        List<String> failed = new ArrayList<>();
        failed.add("com.a");
        CacheClearResult r = new CacheClearResult(2, 5, failed, "denied");
        failed.add("leak");
        assertEquals(1, r.failedPackages.size());
        assertEquals("com.a", r.failedPackages.get(0));
        try {
            r.failedPackages.add("x");
            fail("failedPackages must be unmodifiable");
        } catch (UnsupportedOperationException expected) {
            // target contract
        }
        assertEquals(false, r.allSucceeded());
        assertEquals("denied", r.firstError);
        assertEquals(2, r.clearedCount);
        assertEquals(5, r.totalCount);
    }
}

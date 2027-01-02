package io.github.abdu.privilege.internal;

import org.junit.Test;

import java.io.File;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import io.github.abdu.privilege.internal.ShizukuListingCache;

public class ShizukuListingCacheTest {

    @Test
    public void directoryCacheIsolatesTypesClonesArraysAndRespectsTtl() {
        AtomicLong now = new AtomicLong(1_000L);
        ShizukuListingCache.Store store = new ShizukuListingCache.Store(now::get);

        File a = new File("/system/app");
        File b = new File("/system/bin");
        store.putDirectory("/system", new File[]{a, b}, false, false);

        File[] hit = store.getDirectory("/system/", false);
        assertNotNull(hit);
        assertEquals(2, hit.length);
        // Mutating caller array must not affect cached copy.
        hit[0] = null;
        File[] secondHit = store.getDirectory("/system", false);
        assertNotNull(secondHit);
        assertEquals(a, secondHit[0]);

        // Different element type flag must stay distinct.
        assertNull(store.getDirectory("/system", true));

        // Seeded stat cache reflects parent and children.
        ShizukuListingCache.StatEntry appStat = store.getStatIfFresh(a.getAbsolutePath());
        assertNotNull(appStat);
        assertTrue(appStat.exists);

        // Regular listing expires after 15s.
        now.addAndGet(ShizukuListingCache.DEFAULT_LISTING_TTL_MS - 1);
        assertNotNull(store.getDirectory("/system", false));
        now.addAndGet(1);
        assertNull(store.getDirectory("/system", false));
    }

    @Test
    public void traversableDirsKeepLongerTtlAndInvalidateTreeClearsHierarchy() {
        AtomicLong now = new AtomicLong(5_000L);
        ShizukuListingCache.Store store = new ShizukuListingCache.Store(now::get);

        store.putDirectory("/data", new File[]{new File("/data/local")}, true, true);
        store.putDirectory("/data/local/tmp", new File[]{new File("/data/local/tmp/x")}, true, false);

        now.addAndGet(20_000L);
        assertNotNull(store.getDirectory("/data", true));
        assertNull(store.getDirectory("/data/local/tmp", true));

        store.putDirectory("/data/local", new File[]{new File("/data/local/tmp")}, true, true);
        store.invalidateTree("/data/local");

        // Invalidating /data/local invalidates /data/local AND parent /data AND descendants.
        assertNull(store.getDirectory("/data/local", true));
        assertNull(store.getDirectory("/data", true));
        assertNull(store.getStatIfFresh("/data/local"));
    }

    @Test
    public void singleFlightCoalescesConcurrentReadsAndDropsStaleMidflightWrite() throws Exception {
        AtomicLong now = new AtomicLong(10_000L);
        ShizukuListingCache.Store store = new ShizukuListingCache.Store(now::get);
        AtomicInteger calls = new AtomicInteger(0);
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<File[]> f1 = pool.submit(() -> store.getOrFetchDirectory("/data", true, () -> {
                calls.incrementAndGet();
                entered.countDown();
                try {
                    release.await();
                } catch (InterruptedException ignored) {
                }
                return new ShizukuListingCache.FetchResult(new File[]{new File("/data/anr")}, true);
            }));

            entered.await();
            Future<File[]> f2 = pool.submit(() -> store.getOrFetchDirectory("/data", true, () -> {
                calls.incrementAndGet();
                return new ShizukuListingCache.FetchResult(new File[]{new File("/data/misc")}, true);
            }));

            Thread.sleep(60);
            release.countDown();

            File[] r1 = f1.get();
            File[] r2 = f2.get();
            assertEquals(1, calls.get());
            assertNotNull(r1);
            assertNotNull(r2);
            assertEquals(1, r1.length);
            assertEquals(1, r2.length);
        } finally {
            pool.shutdownNow();
        }

        // Mutation during an in-flight fetch must prevent stale result caching.
        ShizukuListingCache.Store raceStore = new ShizukuListingCache.Store(now::get);
        raceStore.getOrFetchDirectory("/data/local/tmp", true, () -> {
            raceStore.invalidateTree("/data/local/tmp");
            return new ShizukuListingCache.FetchResult(new File[]{new File("/data/local/tmp/old")}, false);
        });
        assertNull(raceStore.getDirectory("/data/local/tmp", true));
    }

    @Test
    public void putStatPreservesPriorDirectoryFlagWhenUnknown() {
        AtomicLong now = new AtomicLong(1_000L);
        ShizukuListingCache.Store store = new ShizukuListingCache.Store(now::get);

        store.putStat("/data/anr", true, Boolean.TRUE);
        store.putStat("/data/anr", true, null);
        ShizukuListingCache.StatEntry stat = store.getStatIfFresh("/data/anr");
        assertNotNull(stat);
        assertTrue(stat.exists);
        assertEquals(Boolean.TRUE, stat.isDirectory);
    }
}

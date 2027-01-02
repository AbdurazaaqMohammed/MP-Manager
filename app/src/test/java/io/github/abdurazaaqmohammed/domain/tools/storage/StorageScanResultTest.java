package io.github.abdurazaaqmohammed.domain.tools.storage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;
import io.github.abdu.domain.tools.storage.LargeFileEntry;
import io.github.abdu.domain.tools.storage.StorageScanResult;

public class StorageScanResultTest {

    @Test
    public void null_defaults() {
        StorageScanResult bare = new StorageScanResult(0L, null, 0L, null, false);
        assertTrue(bare.buckets.isEmpty());
        assertTrue(bare.largestFiles.isEmpty());
        assertEquals(false, bare.cancelled);
        try {
            bare.buckets.put("Videos", 1L);
            fail("buckets must be unmodifiable");
        } catch (UnsupportedOperationException expected) {
            // target contract
        }
    }

    @Test
    public void defense_and_entry_mapping() {
        Map<String, Long> buckets = new LinkedHashMap<>();
        buckets.put("Videos", 100L);
        List<LargeFileEntry> files = new ArrayList<>();
        files.add(new LargeFileEntry(new File("/sd/a.mkv"), 2048L, null));
        StorageScanResult r = new StorageScanResult(10L, buckets, 500L, files, true);
        buckets.put("leak", 1L);
        files.clear();
        assertEquals(1, r.buckets.size());
        assertEquals(100L, r.buckets.get("Videos").longValue());
        assertEquals(1, r.largestFiles.size());
        assertEquals("Other", r.largestFiles.get(0).bucket);
        assertEquals(2048L, r.largestFiles.get(0).size);
        assertEquals(10L, r.filesScanned);
        assertEquals(500L, r.grandTotalBytes);
        assertEquals(true, r.cancelled);
    }
}

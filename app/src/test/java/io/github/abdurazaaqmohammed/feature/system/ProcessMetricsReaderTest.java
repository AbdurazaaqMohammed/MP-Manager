package io.github.abdurazaaqmohammed.feature.system;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import io.github.abdu.domain.tools.process.MemSummary;
import io.github.abdu.domain.tools.process.ProcessEntry;
import io.github.abdu.domain.tools.process.ProcessFilter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import io.github.abdu.feature.system.ProcessMetricsReader;

public class ProcessMetricsReaderTest {

    @Test
    public void parsesMemInfoStatusAndSmapsRollup() {
        String memInfo = "MemTotal:        8192000 kB\n"
                + "MemFree:          512000 kB\n"
                + "MemAvailable:    3072000 kB\n";
        MemSummary summary = ProcessMetricsReader.parseMemInfo(memInfo);
        assertEquals(8192000L, summary.totalKb);
        assertEquals(3072000L, summary.availableKb);
        assertEquals(5120000L, summary.usedKb);

        String status = "Name:\tcom.example.app\n"
                + "Uid:\t10245\t10245\t10245\t10245\n"
                + "VmRSS:\t   94208 kB\n";
        assertEquals(10245, ProcessMetricsReader.parseUid(status));
        assertEquals(94208L, ProcessMetricsReader.parseVmRssKb(status));
        assertFalse(ProcessMetricsReader.isSystemUid(10245));
        assertTrue(ProcessMetricsReader.isSystemUid(1000));

        String smaps = "Rss:               94208 kB\n"
                + "Pss:               61440 kB\n";
        assertEquals(61440L, ProcessMetricsReader.parseSmapsPssKb(smaps));
    }

    @Test
    public void filtersByUserSystemAllAndSortsByMemoryDescending() {
        ProcessEntry sys = new ProcessEntry(
                1001, 1000, "system_server", "android", "System Server", 120000L, 180000L, 24000L, true);
        ProcessEntry userSmall = new ProcessEntry(
                2001, 10200, "com.demo.small", "com.demo.small", "Demo Small", 10240L, 12000L, 4096L, false);
        ProcessEntry userLarge = new ProcessEntry(
                2002, 10201, "com.demo.large", "com.demo.large", "Demo Large", 85000L, 110000L, 32000L, false);

        List<ProcessEntry> all = Arrays.asList(userSmall, sys, userLarge);

        List<ProcessEntry> allSorted =
                ProcessMetricsReader.filterAndSort(all, ProcessFilter.ALL, "");
        assertEquals(3, allSorted.size());
        assertEquals("System Server", allSorted.get(0).displayName);
        assertEquals("Demo Large", allSorted.get(1).displayName);

        List<ProcessEntry> userOnly =
                ProcessMetricsReader.filterAndSort(all, ProcessFilter.USER, "");
        assertEquals(2, userOnly.size());
        assertEquals("Demo Large", userOnly.get(0).displayName);

        List<ProcessEntry> sysOnly =
                ProcessMetricsReader.filterAndSort(all, ProcessFilter.SYSTEM, "server");
        assertEquals(1, sysOnly.size());
        assertEquals(1001, sysOnly.get(0).pid);
    }

    @Test
    public void fallsBackToFreeBuffersAndCachedWhenAvailableIsMissing() {
        MemSummary summary = ProcessMetricsReader.parseMemInfo(
                "MemTotal: 8192 kB\nMemFree: 1024 kB\nBuffers: 256 kB\n"
                        + "Cached: 2048 kB\nSwapCached: 4096 kB\n");

        assertEquals(8192L, summary.totalKb);
        assertEquals(3328L, summary.availableKb);
        assertEquals(4864L, summary.usedKb);
    }

    @Test
    public void clampsUnavailableAndInconsistentMemorySummaries() {
        MemSummary missing = ProcessMetricsReader.parseMemInfo(null);
        assertEquals(0L, missing.totalKb);
        assertEquals(0L, missing.availableKb);
        assertEquals(0L, missing.usedKb);

        MemSummary tooMuchAvailable = ProcessMetricsReader.parseMemInfo(
                "MemTotal: 1024 kB\nMemAvailable: 2048 kB\n");
        assertEquals(1024L, tooMuchAvailable.availableKb);
        assertEquals(0L, tooMuchAvailable.usedKb);

        MemSummary negative = new MemSummary(-1L, -2L);
        assertEquals(0L, negative.totalKb);
        assertEquals(0L, negative.availableKb);
        assertEquals(0L, negative.usedKb);
    }

    @Test
    public void toleratesMissingMalformedAndOverflowingProcessFields() {
        assertEquals(0L, ProcessMetricsReader.parseVmRssKb(null));
        assertEquals(0L, ProcessMetricsReader.parseVmRssKb("Name: exited\n"));
        assertEquals(0L, ProcessMetricsReader.parseVmRssKb("VmRSS: unavailable kB\n"));
        assertEquals(0L, ProcessMetricsReader.parseSmapsPssKb("Pss:\n"));
        assertEquals(0L, ProcessMetricsReader.parseSmapsPssKb("Pss: 9223372036854775808 kB\n"));
        assertEquals(-1, ProcessMetricsReader.parseUid(null));
        assertEquals(-1, ProcessMetricsReader.parseUid("Uid:\n"));
        assertEquals(-1, ProcessMetricsReader.parseUid("Uid: invalid\n"));
        assertEquals(-1, ProcessMetricsReader.parseUid("Uid: 2147483648\n"));
    }

    @Test
    public void classifiesSystemUidsWithinEachAndroidUser() {
        assertTrue(ProcessMetricsReader.isSystemUid(0));
        assertTrue(ProcessMetricsReader.isSystemUid(9999));
        assertTrue(ProcessMetricsReader.isSystemUid(101000));
        assertTrue(ProcessMetricsReader.isSystemUid(109999));
        assertFalse(ProcessMetricsReader.isSystemUid(-1));
        assertFalse(ProcessMetricsReader.isSystemUid(10000));
        assertFalse(ProcessMetricsReader.isSystemUid(110000));
        assertFalse(ProcessMetricsReader.isSystemUid(199999));
    }
}

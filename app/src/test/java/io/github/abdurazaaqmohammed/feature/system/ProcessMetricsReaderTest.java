package io.github.abdurazaaqmohammed.feature.system;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ProcessMetricsReaderTest {

    @Test
    public void parsesMemInfoStatusAndSmapsRollup() {
        String memInfo = "MemTotal:        8192000 kB\n"
                + "MemFree:          512000 kB\n"
                + "MemAvailable:    3072000 kB\n";
        ProcessMetricsReader.MemSummary summary = ProcessMetricsReader.parseMemInfo(memInfo);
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
        ProcessMetricsReader.ProcessEntry sys = new ProcessMetricsReader.ProcessEntry(
                1001, 1000, "system_server", "android", "System Server", 120000L, 180000L, 24000L, true);
        ProcessMetricsReader.ProcessEntry userSmall = new ProcessMetricsReader.ProcessEntry(
                2001, 10200, "com.demo.small", "com.demo.small", "Demo Small", 10240L, 12000L, 4096L, false);
        ProcessMetricsReader.ProcessEntry userLarge = new ProcessMetricsReader.ProcessEntry(
                2002, 10201, "com.demo.large", "com.demo.large", "Demo Large", 85000L, 110000L, 32000L, false);

        List<ProcessMetricsReader.ProcessEntry> all = Arrays.asList(userSmall, sys, userLarge);

        List<ProcessMetricsReader.ProcessEntry> allSorted =
                ProcessMetricsReader.filterAndSort(all, ProcessMetricsReader.ProcessFilter.ALL, "");
        assertEquals(3, allSorted.size());
        assertEquals("System Server", allSorted.get(0).displayName);
        assertEquals("Demo Large", allSorted.get(1).displayName);

        List<ProcessMetricsReader.ProcessEntry> userOnly =
                ProcessMetricsReader.filterAndSort(all, ProcessMetricsReader.ProcessFilter.USER, "");
        assertEquals(2, userOnly.size());
        assertEquals("Demo Large", userOnly.get(0).displayName);

        List<ProcessMetricsReader.ProcessEntry> sysOnly =
                ProcessMetricsReader.filterAndSort(all, ProcessMetricsReader.ProcessFilter.SYSTEM, "server");
        assertEquals(1, sysOnly.size());
        assertEquals(1001, sysOnly.get(0).pid);
    }
}

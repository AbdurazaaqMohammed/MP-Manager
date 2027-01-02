package io.github.abdurazaaqmohammed.domain.tools.process;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;
import io.github.abdu.domain.tools.process.MemSummary;
import io.github.abdu.domain.tools.process.PrivilegeMode;
import io.github.abdu.domain.tools.process.ProcessEntry;
import io.github.abdu.domain.tools.process.ProcessSnapshot;

public class ProcessSnapshotTest {

    @Test
    public void null_defaults() {
        ProcessSnapshot bare = new ProcessSnapshot(null, null, null, 0L, 0L);
        assertEquals(PrivilegeMode.NONE, bare.privilege);
        assertEquals(0L, bare.memory.totalKb);
        assertEquals(0L, bare.memory.availableKb);
        assertEquals(0L, bare.memory.usedKb);
        assertTrue(bare.processes.isEmpty());
        try {
            bare.processes.add(new ProcessEntry(1, 0, "p", "p", "p", 0, 0, 0, false));
            fail("processes must be unmodifiable");
        } catch (UnsupportedOperationException expected) {
            // target contract
        }
    }

    @Test
    public void passthrough_and_defense() {
        List<ProcessEntry> entries = new ArrayList<>();
        entries.add(new ProcessEntry(42, 1000, "com.a", "com.a", "A", -5, 10, 20, true));
        ProcessSnapshot s = new ProcessSnapshot(PrivilegeMode.ROOT, new MemSummary(100L, 40L),
                entries, 2048L, 4096L);
        assertEquals(100L, s.memory.totalKb);
        assertEquals(40L, s.memory.availableKb);
        assertEquals(60L, s.memory.usedKb);
        assertEquals(0L, s.processes.get(0).pssKb);
        assertEquals(true, s.processes.get(0).systemProcess);
        entries.clear();
        assertEquals(1, s.processes.size());
        assertEquals(2048L, s.appHeapUsedKb);
        assertEquals(4096L, s.appHeapMaxKb);
    }
}

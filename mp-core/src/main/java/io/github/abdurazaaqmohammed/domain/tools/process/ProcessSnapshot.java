package io.github.abdurazaaqmohammed.domain.tools.process;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** One point-in-time process and memory snapshot for display. */
public final class ProcessSnapshot {
    public final PrivilegeMode privilege;
    public final MemSummary memory;
    public final List<ProcessEntry> processes;
    public final long appHeapUsedKb;
    public final long appHeapMaxKb;

    public ProcessSnapshot(PrivilegeMode privilege, MemSummary memory, List<ProcessEntry> processes,
                           long appHeapUsedKb, long appHeapMaxKb) {
        this.privilege = privilege == null ? PrivilegeMode.NONE : privilege;
        this.memory = memory == null ? new MemSummary(0L, 0L) : memory;
        List<ProcessEntry> copy = processes == null ? new ArrayList<ProcessEntry>() : new ArrayList<>(processes);
        this.processes = Collections.unmodifiableList(copy);
        this.appHeapUsedKb = appHeapUsedKb;
        this.appHeapMaxKb = appHeapMaxKb;
    }
}

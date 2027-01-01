package io.github.abdurazaaqmohammed.domain.tools.process;

import java.util.List;

/** Process memory metrics, dumpsys foreground parsing, and force-stop port. */
public interface ProcessMetricsPort {
    MemSummary parseMemInfo(String memInfoText);

    MemSummary readSystemMemInfo();

    long parseVmRssKb(String procStatusText);

    int parseUid(String procStatusText);

    long parseSmapsPssKb(String smapsRollupText);

    boolean isSystemUid(int uid);

    long readProcVmRssKb(int pid);

    long readProcPssKb(int pid);

    List<RawProcess> parsePsOutput(String psOutput);

    List<ProcessEntry> filterAndSort(List<ProcessEntry> entries, ProcessFilter filter, String query);

    String formatKb(long kb);

    /** Formats kilobytes for a metric cell, or an em dash when not positive. */
    String formatProcessMetric(long kb);

    /** Parses the highest-priority resumed or focused component, or null when absent. */
    DumpsysComponent parseDumpsysActivity(String dumpsysOutput);

    /** Active privilege channel used for process monitor operations. */
    PrivilegeMode activePrivilege();

    /**
     * Collects one RAM and process snapshot, using privileged process listing when
     * root or shell privilege is active and falling back to standard queries.
     * Call on a worker thread.
     */
    ProcessSnapshot collectSnapshot();

    /**
     * Force-stops the given package for the profile matching {@code uid} through the
     * active elevated channel. Refuses to stop this application. Call on a worker thread.
     */
    boolean forceStopProcess(String packageName, int uid);
}

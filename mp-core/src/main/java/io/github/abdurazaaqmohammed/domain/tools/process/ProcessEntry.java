package io.github.abdurazaaqmohammed.domain.tools.process;

/** Immutable per-process memory and identity entry. */
public final class ProcessEntry {
    public final int pid;
    public final int uid;
    public final String processName;
    public final String packageName;
    public final String displayName;
    public final long pssKb;
    public final long vmRssKb;
    public final long javaHeapKb;
    public final boolean systemProcess;

    public ProcessEntry(int pid, int uid, String processName, String packageName, String displayName,
                        long pssKb, long vmRssKb, long javaHeapKb, boolean systemProcess) {
        this.pid = pid;
        this.uid = uid;
        this.processName = processName;
        this.packageName = packageName;
        this.displayName = displayName;
        this.pssKb = Math.max(0L, pssKb);
        this.vmRssKb = Math.max(0L, vmRssKb);
        this.javaHeapKb = Math.max(0L, javaHeapKb);
        this.systemProcess = systemProcess;
    }
}

package io.github.abdurazaaqmohammed.domain.tools.process;

/** One raw row parsed from process list output. */
public final class RawProcess {
    public final int pid;
    public final int uid;
    public final long rssKb;
    public final String name;

    public RawProcess(int pid, int uid, long rssKb, String name) {
        this.pid = pid;
        this.uid = uid;
        this.rssKb = Math.max(0L, rssKb);
        this.name = name;
    }
}

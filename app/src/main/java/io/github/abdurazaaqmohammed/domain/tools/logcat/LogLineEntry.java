package io.github.abdurazaaqmohammed.domain.tools.logcat;

/** Pure value logcat line parsed from the uid/epoch output format. */
public final class LogLineEntry {
    public final long id;
    public final long timeMs;
    public final String uid;
    public final String pid;
    public final String tid;
    public final String packageName;
    public final char level;
    public final String tag;
    public final String content;
    public final int levelIndex;

    public LogLineEntry(long id, long timeMs, String uid, String pid, String tid,
                        String packageName, char level, String tag, String content,
                        int levelIndex) {
        this.id = id;
        this.timeMs = timeMs;
        this.uid = uid;
        this.pid = pid;
        this.tid = tid;
        this.packageName = packageName;
        this.level = level;
        this.tag = tag;
        this.content = content;
        this.levelIndex = levelIndex;
    }
}

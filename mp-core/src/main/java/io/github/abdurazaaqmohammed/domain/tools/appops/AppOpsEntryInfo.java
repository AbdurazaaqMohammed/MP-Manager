package io.github.abdurazaaqmohammed.domain.tools.appops;

/** Pure value entry for one granular app operation and its current mode. */
public final class AppOpsEntryInfo {
    public final String opName;
    public final String label;
    public final String description;
    public String mode;
    public String lastAccessTime;
    public String rejectTime;

    public AppOpsEntryInfo(String opName, String label, String description,
                           String mode, String lastAccessTime, String rejectTime) {
        this.opName = opName;
        this.label = label;
        this.description = description;
        this.mode = mode;
        this.lastAccessTime = lastAccessTime;
        this.rejectTime = rejectTime;
    }
}

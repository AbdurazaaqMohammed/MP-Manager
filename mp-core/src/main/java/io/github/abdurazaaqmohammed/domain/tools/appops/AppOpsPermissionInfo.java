package io.github.abdurazaaqmohammed.domain.tools.appops;

/** Pure value entry for a system special or runtime permission row. */
public final class AppOpsPermissionInfo {
    public final String name;
    public final String label;
    public final String description;
    public boolean isGranted;
    public boolean isFakeGranted;
    public String opName;
    public String opMode;
    public String uidMode;

    public AppOpsPermissionInfo(String name, String label, String description,
                                boolean isGranted, boolean isFakeGranted,
                                String opName, String opMode, String uidMode) {
        this.name = name;
        this.label = label;
        this.description = description;
        this.isGranted = isGranted;
        this.isFakeGranted = isFakeGranted;
        this.opName = opName;
        this.opMode = opMode != null ? opMode : "default";
        this.uidMode = uidMode != null ? uidMode : "default";
    }
}

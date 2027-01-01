package io.github.abdurazaaqmohammed.domain.tools.appops;

/** Pure value snapshot of one installed package row for the app operations list. */
public final class AppOpsItemInfo {
    public final String packageName;
    public final String label;
    public final boolean isSystem;
    public final boolean isEnabled;
    public final boolean isHidden;
    public final long lastUpdateTime;

    public AppOpsItemInfo(String packageName, String label, boolean isSystem,
                          boolean isEnabled, boolean isHidden, long lastUpdateTime) {
        this.packageName = packageName;
        this.label = label;
        this.isSystem = isSystem;
        this.isEnabled = isEnabled;
        this.isHidden = isHidden;
        this.lastUpdateTime = lastUpdateTime;
    }
}

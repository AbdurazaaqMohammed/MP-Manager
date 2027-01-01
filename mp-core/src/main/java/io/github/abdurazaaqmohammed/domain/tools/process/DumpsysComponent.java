package io.github.abdurazaaqmohammed.domain.tools.process;

/** Resolved foreground package and activity component pair. */
public final class DumpsysComponent {
    public final String packageName;
    public final String activityName;

    public DumpsysComponent(String packageName, String activityName) {
        this.packageName = packageName;
        this.activityName = activityName != null && activityName.startsWith(".") && packageName != null
                ? packageName + activityName : activityName;
    }

    public String getComponentString() {
        return packageName + "/" + activityName;
    }
}

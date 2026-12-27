package io.github.abdurazaaqmohammed.domain.apk.optimize;

/** Options for the dpt-shell protector tab. */
public final class ApkOptDptProtectOptions {
    private final boolean sign;
    private final boolean keepClasses;
    private final boolean smaller;
    private final boolean debuggable;
    private final boolean force;
    private final int riskCheckFlags;

    public ApkOptDptProtectOptions(boolean sign, boolean keepClasses, boolean smaller,
                                   boolean debuggable, boolean force) {
        this(sign, keepClasses, smaller, debuggable, force, 0);
    }

    public ApkOptDptProtectOptions(boolean sign, boolean keepClasses, boolean smaller,
                                   boolean debuggable, boolean force, int riskCheckFlags) {
        this.sign = sign;
        this.keepClasses = keepClasses;
        this.smaller = smaller;
        this.debuggable = debuggable;
        this.force = force;
        this.riskCheckFlags = riskCheckFlags;
    }

    public boolean isSign() {
        return sign;
    }

    public boolean isKeepClasses() {
        return keepClasses;
    }

    public boolean isSmaller() {
        return smaller;
    }

    public boolean isDebuggable() {
        return debuggable;
    }

    public boolean isForce() {
        return force;
    }

    public int getRiskCheckFlags() {
        return riskCheckFlags;
    }
}

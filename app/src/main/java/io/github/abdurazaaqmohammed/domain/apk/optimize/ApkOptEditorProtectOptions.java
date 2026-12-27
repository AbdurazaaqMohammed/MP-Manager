package io.github.abdurazaaqmohammed.domain.apk.optimize;

/** Options for the APKEditor protector tab. */
public final class ApkOptEditorProtectOptions {
    private final boolean skipManifest;
    private final boolean confuseZip;
    private final int dexLevel;
    private final boolean force;

    public ApkOptEditorProtectOptions(boolean skipManifest, boolean confuseZip,
                                      int dexLevel, boolean force) {
        this.skipManifest = skipManifest;
        this.confuseZip = confuseZip;
        this.dexLevel = dexLevel;
        this.force = force;
    }

    public boolean isSkipManifest() {
        return skipManifest;
    }

    public boolean isConfuseZip() {
        return confuseZip;
    }

    public int getDexLevel() {
        return dexLevel;
    }

    public boolean isForce() {
        return force;
    }
}

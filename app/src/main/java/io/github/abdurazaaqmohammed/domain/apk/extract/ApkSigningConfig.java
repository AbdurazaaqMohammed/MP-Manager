package io.github.abdurazaaqmohammed.domain.apk.extract;

/** Pure parameters for signing APK files with an explicit key configuration. */
public final class ApkSigningConfig {
    public final String keyPath;
    public final String password;
    public final boolean v1;
    public final boolean v2;
    public final boolean v3;
    public final boolean v4;
    public final boolean zipalign;
    public final String signedBy;
    public final String keyAlias;

    public ApkSigningConfig(String keyPath, String password, boolean v1, boolean v2, boolean v3,
                            boolean v4, boolean zipalign, String signedBy, String keyAlias) {
        this.keyPath = keyPath;
        this.password = password;
        this.v1 = v1;
        this.v2 = v2;
        this.v3 = v3;
        this.v4 = v4;
        this.zipalign = zipalign;
        this.signedBy = signedBy;
        this.keyAlias = keyAlias;
    }

    public ApkSigningConfig(String keyPath, String password, boolean v1, boolean v2, boolean v3, boolean v4) {
        this(keyPath, password, v1, v2, v3, v4, true, null, null);
    }
}

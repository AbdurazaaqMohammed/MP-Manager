package io.github.abdurazaaqmohammed.domain.apk;

import java.util.Locale;

/** Pure signature scheme and debug certificate checks. */
public final class ApkSignatureRules {

    public static final ApkSignatureRules defaultInstance = new ApkSignatureRules();

    private ApkSignatureRules() {
    }

    /** Returns true when the certificate subject contains the standard debug CN. */
    public boolean isDebugCert(String subject) {
        return subject != null && subject.toLowerCase(Locale.ROOT).contains("cn=android debug");
    }

    /** Returns true when v1 is present and v2, v3, v3.1, and v4 are absent. */
    public boolean isV1Only(String schemes) {
        if (schemes == null || schemes.isEmpty()) return false;
        boolean v1 = false, v2 = false, v3 = false, v31 = false, v4 = false;
        for (String token : schemes.split("[^A-Za-z0-9.]+")) {
            switch (token.toUpperCase(Locale.ROOT)) {
                case "V1": v1 = true; break;
                case "V2": v2 = true; break;
                case "V3": v3 = true; break;
                case "V3.1": v31 = true; break;
                case "V4": v4 = true; break;
                default: break;
            }
        }
        return v1 && !v2 && !v3 && !v31 && !v4;
    }
}

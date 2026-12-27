package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/** Immutable summary of protection detectors on an APK or split bundle. */
public final class ApkOptProtectionInfo {
    private final boolean protectedApk;
    private final List<String> protections;
    private final String summary;

    public ApkOptProtectionInfo(boolean protectedApk, Collection<String> protections,
                                String summary) {
        this.protectedApk = protectedApk;
        List<String> copy = new ArrayList<>();
        if (protections != null) {
            for (String value : protections) {
                if (value != null) copy.add(value);
            }
        }
        this.protections = Collections.unmodifiableList(copy);
        this.summary = summary == null ? "" : summary;
    }

    public boolean isProtected() {
        return protectedApk;
    }

    public List<String> getProtections() {
        return protections;
    }

    public String getSummary() {
        return summary;
    }
}

package io.github.abdurazaaqmohammed.feature.apk;

/**
 * Pure-Java helper for resolving framework API level selections against configured choices.
 */
public final class FrameworkVersions {

    public static final int DEFAULT_FRAMEWORK_API = 35;

    private FrameworkVersions() {
    }

    /** Returns the array index matching {@code savedVersion}, falling back to API 35 or the newest entry. */
    public static int resolveFrameworkIndex(int[] versions, int savedVersion) {
        if (versions == null || versions.length == 0) return 0;
        for (int i = 0; i < versions.length; i++) {
            if (versions[i] == savedVersion) return i;
        }
        for (int i = 0; i < versions.length; i++) {
            if (versions[i] == DEFAULT_FRAMEWORK_API) return i;
        }
        return versions.length - 1;
    }
}

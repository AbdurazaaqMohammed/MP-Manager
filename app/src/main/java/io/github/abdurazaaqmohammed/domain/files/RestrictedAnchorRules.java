package io.github.abdurazaaqmohammed.domain.files;

/**
 * Rules for detecting restricted anchor paths.
 */
public final class RestrictedAnchorRules {

    public static final RestrictedAnchorRules defaultInstance = new RestrictedAnchorRules();

    private RestrictedAnchorRules() {
        // Singleton instance via defaultInstance.
    }

    /**
     * Determine whether resolvedAncestor is an expected restricted anchor.
     *
     * @param resolvedAncestor the resolved anchor path (non-null)
     * @param isExternalRestricted whether the context is external-restricted (non-null)
     * @return true if the anchor is expected to be restricted
     */
    public boolean isExpectedRestrictedAnchor(String resolvedAncestor, boolean isExternalRestricted) {
        if (isExternalRestricted) {
            return resolvedAncestor.startsWith("/storage/")
                    || resolvedAncestor.startsWith("/sdcard/")
                    || resolvedAncestor.startsWith("/mnt/");
        }
        return resolvedAncestor.equals("/data")
                || resolvedAncestor.equals("/data/data")
                || resolvedAncestor.startsWith("/data/data/")
                || resolvedAncestor.equals("/data/user")
                || resolvedAncestor.startsWith("/data/user/");
    }
}

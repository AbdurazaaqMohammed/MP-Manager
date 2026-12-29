package io.github.abdurazaaqmohammed.domain.perf;

/**
 * Rules that determine whether a path points to user storage.
 */
public final class StorageRootRules {

    public static final StorageRootRules defaultInstance = new StorageRootRules();

    private StorageRootRules() {
    }

    /**
     * Return true if the normalized path is a user storage root.
     *
     * @param normalized a non-null path that has been normalized
     * @return true when the path matches a known user storage root
     */
    public boolean isUserStorage(String normalized) {
        return "/sdcard".equals(normalized) || normalized.startsWith("/sdcard/")
                || "/storage".equals(normalized) || normalized.startsWith("/storage/")
                || "/mnt/sdcard".equals(normalized) || normalized.startsWith("/mnt/sdcard/");
    }
}

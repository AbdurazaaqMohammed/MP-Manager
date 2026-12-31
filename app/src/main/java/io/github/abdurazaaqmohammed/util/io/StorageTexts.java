package io.github.abdurazaaqmohammed.util.io;

/**
 * Display text for storage labels and rows. The composition root resolves the
 * values from the app string resources; the util layer never reads resources.
 * Format fields keep the raw pattern; use sites apply String.format.
 * Util-local by layering: util must not import domain.
 */
public record StorageTexts(String storage, String documentsBacked,
                           String grantAccessHint, String internalStorage,
                           String system, String noMountedStorageFound,
                           String manageStorage, String openLocation,
                           String used, String usedPct) {
}

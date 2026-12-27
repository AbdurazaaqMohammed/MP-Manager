package io.github.abdurazaaqmohammed.domain.apk.tools;

/**
 * One entry of the APK More menu with resolved label and icon resource.
 */
public record ApkMoreMenuItem(
        String id,
        String label,
        int iconRes,
        boolean hidden) {
    public ApkMoreMenuItem {
        id = id == null ? "" : id;
        label = label == null ? "" : label;
    }

}

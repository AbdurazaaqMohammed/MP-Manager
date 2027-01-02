package io.github.abdu.domain.apk.tools;

/** Minimal description of an activity declared by an APK. */
public record ApkActivityEntry(String name, String label) {
    public ApkActivityEntry {
        name = name == null ? "" : name;
        label = label == null ? "" : label;
    }
}

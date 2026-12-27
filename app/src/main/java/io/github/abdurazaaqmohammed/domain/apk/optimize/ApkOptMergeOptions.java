package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Options for merging split APK containers (AntiSplit). Null splitNames merges all entries. */
public final class ApkOptMergeOptions {
    private final boolean autosign;
    private final boolean deviceOnly;
    private final boolean extractNativeLibs;
    private final List<String> splitNames;

    public ApkOptMergeOptions(boolean autosign, boolean deviceOnly, boolean extractNativeLibs,
                              List<String> splitNames) {
        this.autosign = autosign;
        this.deviceOnly = deviceOnly;
        this.extractNativeLibs = extractNativeLibs;
        this.splitNames = splitNames == null
                ? null : Collections.unmodifiableList(new ArrayList<>(splitNames));
    }

    public boolean isAutosign() {
        return autosign;
    }

    public boolean isDeviceOnly() {
        return deviceOnly;
    }

    public boolean isExtractNativeLibs() {
        return extractNativeLibs;
    }

    public List<String> getSplitNames() {
        return splitNames;
    }
}

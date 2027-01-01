package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/** Result of adapting a profile to an APK's available specs, with deduplicated missing values. */
public final class ApkOptProfileResolution {
    private final ApkOptProfile profile;
    private final List<String> missing;

    public ApkOptProfileResolution(ApkOptProfile profile, Collection<String> missing) {
        this.profile = profile;
        this.missing = missing == null
                ? Collections.<String>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(missing));
    }

    public ApkOptProfile getProfile() {
        return profile;
    }

    public List<String> getMissing() {
        return missing;
    }
}

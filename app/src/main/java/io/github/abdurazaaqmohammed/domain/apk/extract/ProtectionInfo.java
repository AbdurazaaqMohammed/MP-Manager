package io.github.abdurazaaqmohammed.domain.apk.extract;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Pure result of packer/protection detection on an APK or split folder. */
public final class ProtectionInfo {
    public final boolean isProtected;
    public final String summary;
    public final List<String> protections;

    public ProtectionInfo(boolean isProtected, String summary, List<String> protections) {
        this.isProtected = isProtected;
        this.summary = summary == null ? "" : summary;
        this.protections = protections == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(protections));
    }
}

package io.github.abdurazaaqmohammed.domain.apk.extract;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** One structured security scan finding (code, count, and optional names). */
public final class SecurityScanReasonInfo {
    public final SecurityReasonCode code;
    public final int count;
    public final List<String> names;

    public SecurityScanReasonInfo(SecurityReasonCode code, int count, List<String> names) {
        this.code = code;
        this.count = count;
        this.names = names == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(names));
    }
}

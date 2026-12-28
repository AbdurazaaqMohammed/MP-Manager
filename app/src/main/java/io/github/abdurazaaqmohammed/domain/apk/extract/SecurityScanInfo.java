package io.github.abdurazaaqmohammed.domain.apk.extract;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Pure security scan summary (level, numeric score, and findings). */
public final class SecurityScanInfo {
    public final SecurityRiskLevel level;
    public final int score;
    public final List<SecurityScanReasonInfo> reasons;

    public SecurityScanInfo(SecurityRiskLevel level, int score, List<SecurityScanReasonInfo> reasons) {
        this.level = level;
        this.score = score;
        this.reasons = reasons == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(reasons));
    }
}

package io.github.ratul.topactivity.analysis;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Complete analysis output for one snapshot.
 */
public final class UiAnalysis {

    public final UiMetrics metrics;
    public final List<UiFinding> findings;

    public UiAnalysis(UiMetrics metrics, List<UiFinding> findings) {
        this.metrics = metrics;
        this.findings = Collections.unmodifiableList(new ArrayList<>(findings));
    }
}

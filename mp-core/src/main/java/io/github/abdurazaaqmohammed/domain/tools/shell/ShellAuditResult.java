package io.github.abdurazaaqmohammed.domain.tools.shell;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Pure value result of static command auditing. */
public final class ShellAuditResult {
    public final List<ShellAuditFinding> findings;
    public final boolean hasHighRiskFindings;
    public final boolean hasDfrootCritical;
    public final List<String> descriptions;
    public final List<String> snippets;

    public ShellAuditResult(List<ShellAuditFinding> findings, boolean hasHighRiskFindings,
                            boolean hasDfrootCritical, List<String> descriptions,
                            List<String> snippets) {
        this.findings = findings == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(findings));
        this.hasHighRiskFindings = hasHighRiskFindings;
        this.hasDfrootCritical = hasDfrootCritical;
        this.descriptions = descriptions == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(descriptions));
        this.snippets = snippets == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(snippets));
    }
}

package io.github.abdurazaaqmohammed.domain.tools.shell;

/** Pure value description of one static command-audit finding. */
public final class ShellAuditFinding {
    public final ShellAuditCategory category;
    public final int line;
    public final boolean dfrootCritical;
    public final String description;
    public final String snippet;

    public ShellAuditFinding(ShellAuditCategory category, int line, boolean dfrootCritical,
                             String description, String snippet) {
        this.category = category;
        this.line = line;
        this.dfrootCritical = dfrootCritical;
        this.description = description;
        this.snippet = snippet;
    }
}

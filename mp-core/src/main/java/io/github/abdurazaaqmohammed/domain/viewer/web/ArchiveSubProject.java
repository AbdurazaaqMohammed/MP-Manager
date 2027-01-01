package io.github.abdurazaaqmohammed.domain.viewer.web;

/** One detected sub-project inside an archive. */
public final class ArchiveSubProject {
    public final String subdirPrefix;
    public final String displayName;
    public final ProjectStructureReport report;

    public ArchiveSubProject(String subdirPrefix, String displayName, ProjectStructureReport report) {
        this.subdirPrefix = subdirPrefix;
        this.displayName = displayName;
        this.report = report;
    }
}

package io.github.abdurazaaqmohammed.domain.viewer.web;

import java.util.List;

/** Result of inspecting a candidate project archive. */
public final class ArchiveInspectionResult {
    public final ProjectStructureReport overallReport;
    public final List<ArchiveSubProject> subProjects;
    public final boolean hasZipSlipViolation;
    public final String errorMessage;

    public ArchiveInspectionResult(ProjectStructureReport overallReport,
                                   List<ArchiveSubProject> subProjects,
                                   boolean hasZipSlipViolation,
                                   String errorMessage) {
        this.overallReport = overallReport;
        this.subProjects = subProjects;
        this.hasZipSlipViolation = hasZipSlipViolation;
        this.errorMessage = errorMessage;
    }
}

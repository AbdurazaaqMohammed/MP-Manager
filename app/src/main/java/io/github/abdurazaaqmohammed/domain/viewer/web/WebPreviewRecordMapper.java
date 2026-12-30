package io.github.abdurazaaqmohammed.domain.viewer.web;

import java.util.ArrayList;
import java.util.List;

/**
 * Converts domain web console, viewport, and archive records to and from the
 * legacy feature web records that the moved viewer engines still speak.
 */
public final class WebPreviewRecordMapper {

    private WebPreviewRecordMapper() {}

    /** Maps the responsive inspector preset list to domain viewport profiles. */
    public static List<ViewportProfile> toDomainPresets() {
        List<ViewportProfile> out = new ArrayList<>();
        for (io.github.abdurazaaqmohammed.feature.webpreview.model.ViewportProfile p : ResponsiveInspector.PRESETS) {
            out.add(new ViewportProfile(p.id, p.label, p.widthPx, p.heightPx, p.dpr, p.isCustom));
        }
        return out;
    }

    public static io.github.abdurazaaqmohammed.feature.webpreview.model.ViewportProfile toFeatureViewportProfile(
            ViewportProfile src) {
        if (src == null) return null;
        return new io.github.abdurazaaqmohammed.feature.webpreview.model.ViewportProfile(
                src.id, src.label, src.widthPx, src.heightPx, src.dpr, src.isCustom);
    }

    public static io.github.abdurazaaqmohammed.feature.webpreview.model.ConsoleLogEntry.LogLevel toFeatureLogLevel(
            ConsoleLogEntry.LogLevel level) {
        return level == null
                ? null
                : io.github.abdurazaaqmohammed.feature.webpreview.model.ConsoleLogEntry.LogLevel.valueOf(level.name());
    }

    public static List<io.github.abdurazaaqmohammed.feature.webpreview.model.ConsoleLogEntry> toFeatureConsoleList(
            List<ConsoleLogEntry> src) {
        List<io.github.abdurazaaqmohammed.feature.webpreview.model.ConsoleLogEntry> out = new ArrayList<>();
        if (src != null) {
            for (ConsoleLogEntry e : src) {
                if (e == null) continue;
                out.add(new io.github.abdurazaaqmohammed.feature.webpreview.model.ConsoleLogEntry(
                        e.id, e.timestampMs, toFeatureLogLevel(e.level), e.message, e.sourceUrl,
                        e.lineNumber, e.stackTrace, e.requestType, e.httpStatus));
            }
        }
        return out;
    }

    public static List<ConsoleLogEntry> toDomainConsoleList(
            List<io.github.abdurazaaqmohammed.feature.webpreview.model.ConsoleLogEntry> src) {
        List<ConsoleLogEntry> out = new ArrayList<>();
        if (src != null) {
            for (io.github.abdurazaaqmohammed.feature.webpreview.model.ConsoleLogEntry e : src) {
                if (e != null) {
                    out.add(new ConsoleLogEntry(e.id, e.timestampMs,
                            e.level == null ? null : ConsoleLogEntry.LogLevel.valueOf(e.level.name()),
                            e.message, e.sourceUrl, e.lineNumber, e.stackTrace, e.requestType, e.httpStatus));
                }
            }
        }
        return out;
    }

    public static ArchiveInspectionResult toDomainArchiveInspection(
            ArchiveProjectAnalyzer.ArchiveInspectionResult src) {
        if (src == null) return null;
        List<ArchiveSubProject> subs = new ArrayList<>();
        if (src.subProjects != null) {
            for (ArchiveProjectAnalyzer.ArchiveSubProject sub : src.subProjects) {
                if (sub != null) {
                    subs.add(new ArchiveSubProject(sub.subdirPrefix, sub.displayName,
                            WebPreviewModelMapper.toDomainReport(sub.report)));
                }
            }
        }
        return new ArchiveInspectionResult(
                WebPreviewModelMapper.toDomainReport(src.overallReport), subs, src.hasZipSlipViolation, src.errorMessage);
    }

    public static ArchiveProjectAnalyzer.ArchiveSubProject toFeatureSubProject(ArchiveSubProject src) {
        if (src == null) return null;
        return new ArchiveProjectAnalyzer.ArchiveSubProject(
                src.subdirPrefix, src.displayName, WebPreviewModelMapper.toFeatureReport(src.report));
    }
}

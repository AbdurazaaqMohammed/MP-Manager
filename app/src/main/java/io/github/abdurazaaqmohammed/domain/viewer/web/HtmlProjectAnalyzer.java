package io.github.abdurazaaqmohammed.domain.viewer.web;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

/**
 * Pure HTML-file project analysis.
 * Body is verbatim from feature/webpreview/detector/WebProjectDetector.java:472-497
 * (cards/C2.md row 18). Class name unused in repo before this move.
 */
public final class HtmlProjectAnalyzer {

    private HtmlProjectAnalyzer() {}

    /**
     * Origin: WebProjectDetector.java:472-497 (C2.md row 18).
     * Visibility private -> public: cross-package caller WebProjectDetector.java:356.
     * :479 scanLocalFilesBounded repathed to WebProjectFileFacts.
     */
    public static ProjectStructureReport analyzeHtmlFile(File htmlFile) {
        ProjectStructureReport report = new ProjectStructureReport();
        report.type = WebProjectType.HTML_FILE;
        File parent = htmlFile.getParentFile();
        report.rootPath = parent != null ? parent.getAbsolutePath() : htmlFile.getAbsolutePath();
        report.displayTitle = htmlFile.getName();

        List<String> filesInParent = parent != null ? WebProjectFileFacts.scanLocalFilesBounded(parent, 3, 600) : List.of(htmlFile.getName());
        if (!filesInParent.contains(htmlFile.getName())) {
            filesInParent = new ArrayList<>(filesInParent);
            filesInParent.add(0, htmlFile.getName());
        }
        report.allFiles = filesInParent;
        HtmlEntryPointResolver.populateAssetCounts(report, filesInParent);

        HtmlEntryPoint primary = new HtmlEntryPoint(htmlFile.getName(), htmlFile.getName(), 1000,
                htmlFile.getName().equalsIgnoreCase("index.html") || htmlFile.getName().equalsIgnoreCase("index.htm"));
        report.entryPoints = new ArrayList<>(Collections.singletonList(primary));
        report.selectedEntry = htmlFile.getName();

        String content = HtmlEntryPointResolver.readTextCapped(htmlFile);
        report.missingDependencies = HtmlEntryPointResolver.findMissingDependencies(
                htmlFile.getName(), content, new HashSet<>(filesInParent), parent);
        report.status = HtmlEntryPointResolver.computeStatus(report.entryPoints, report.missingDependencies);
        return report;
    }
}

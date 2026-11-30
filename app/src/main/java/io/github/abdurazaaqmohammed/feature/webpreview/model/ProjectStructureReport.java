package io.github.abdurazaaqmohammed.feature.webpreview.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Detailed structural inspection result produced by WebProjectDetector. */
public final class ProjectStructureReport {
    public DetectionStatus status = DetectionStatus.UNSUPPORTED;
    public WebProjectType type = WebProjectType.FOLDER;
    public String rootPath = "";
    public String displayTitle = "";
    public List<HtmlEntryPoint> entryPoints = new ArrayList<>();
    public String selectedEntry = "";
    public int htmlCount;
    public int cssCount;
    public int jsCount;
    public int imageCount;
    public int fontCount;
    public int otherAssetCount;
    public List<String> missingDependencies = new ArrayList<>();
    public List<String> allFiles = new ArrayList<>();

    public ProjectStructureReport() {}

    public boolean isPreviewable() {
        return status == DetectionStatus.SUPPORTED || status == DetectionStatus.PARTIALLY_SUPPORTED;
    }

    public List<String> entryRelativePaths() {
        if (entryPoints == null || entryPoints.isEmpty()) return Collections.emptyList();
        List<String> out = new ArrayList<>(entryPoints.size());
        for (HtmlEntryPoint ep : entryPoints) {
            if (ep != null && ep.relativePath != null) out.add(ep.relativePath);
        }
        return out;
    }
}

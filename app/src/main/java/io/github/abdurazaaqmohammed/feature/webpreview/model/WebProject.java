package io.github.abdurazaaqmohammed.feature.webpreview.model;

import java.util.ArrayList;
import java.util.List;

/** Persisted library record for a web project in Web Preview Studio. */
public class WebProject {
    public String id;
    public String displayName;
    public WebProjectType type = WebProjectType.FOLDER;
    public String originalPath;
    public String safTreeUri;
    public String entryPointRelativePath = "index.html";
    public String workspaceCachePath;
    public String archiveProjectSubdir = "";
    public long importTimestamp;
    public long lastPreviewedTimestamp;
    public DetectionStatus detectionStatus = DetectionStatus.SUPPORTED;
    public int missingDepsCount;
    public List<String> availableEntries = new ArrayList<>();

    public WebProject() {}

    public WebProject(String id, String displayName, WebProjectType type, String originalPath) {
        this.id = id;
        this.displayName = displayName;
        this.type = type;
        this.originalPath = originalPath;
        this.importTimestamp = System.currentTimeMillis();
    }

    public String safeEntryPath() {
        if (entryPointRelativePath != null && !entryPointRelativePath.trim().isEmpty()) {
            return entryPointRelativePath;
        }
        if (availableEntries != null && !availableEntries.isEmpty()) {
            return availableEntries.get(0);
        }
        return "index.html";
    }
}

package io.github.abdurazaaqmohammed.domain.viewer.web;

import java.io.File;
import java.util.List;

/**
 * Web project structure detection port for local and SAF targets.
 * Callers initialize SAF support before they pass SAF-backed files.
 */
public interface WebProjectDetectorPort {

    /** Detects the structure report for a local or SAF-backed file target. */
    ProjectStructureReport detect(File target);

    /** Drops cached detection results for one path. */
    void invalidate(String path);

    /** Lists bounded relative file paths below a local root directory. */
    List<String> scanLocalFilesBounded(File root, int maxDepth, int maxFiles);
}

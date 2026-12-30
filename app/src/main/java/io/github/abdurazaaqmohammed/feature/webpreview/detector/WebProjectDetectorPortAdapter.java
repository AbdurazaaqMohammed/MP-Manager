package io.github.abdurazaaqmohammed.feature.webpreview.detector;

import java.io.File;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewModelMapper;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProjectDetectorPort;

/**
 * Detector port adapter delegating to the static web project detector helpers.
 * The caller initializes SAF support before it passes SAF-backed targets.
 */
public final class WebProjectDetectorPortAdapter implements WebProjectDetectorPort {

    @Override
    public io.github.abdurazaaqmohammed.domain.viewer.web.ProjectStructureReport detect(File target) {
        return WebPreviewModelMapper.toDomainReport(WebProjectDetector.detectSync(target));
    }

    @Override
    public void invalidate(String path) {
        WebProjectDetector.invalidate(path);
    }

    @Override
    public List<String> scanLocalFilesBounded(File root, int maxDepth, int maxFiles) {
        return WebProjectDetector.scanLocalFilesBounded(root, maxDepth, maxFiles);
    }
}

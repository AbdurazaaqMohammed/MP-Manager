package io.github.abdurazaaqmohammed.feature.webpreview.importer;

import android.content.Context;
import android.net.Uri;

import java.io.File;

import io.github.abdurazaaqmohammed.domain.viewer.web.ArchiveProjectAnalyzer;
import io.github.abdurazaaqmohammed.domain.viewer.web.ArchiveSubProject;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewModelMapper;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewRecordMapper;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProject;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProjectImporterPort;

/**
 * Import port adapter delegating to the static web project importer helpers.
 * Converts URI strings to platform URIs at the feature boundary.
 */
public final class WebProjectImporterPortAdapter implements WebProjectImporterPort {

    private final Context appContext;

    public WebProjectImporterPortAdapter(Context context) {
        this.appContext = context.getApplicationContext();
    }

    @Override
    public WebProject buildFromLocalTarget(File target) {
        return WebPreviewModelMapper.toDomainProject(WebProjectImporter.buildFromLocalTarget(target));
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.viewer.web.ProjectStructureReport inspectSafTree(String treeUri) {
        return WebPreviewModelMapper.toDomainReport(
                WebProjectImporter.inspectSafTree(appContext, Uri.parse(treeUri)));
    }

    @Override
    public WebProject buildFromSafTree(String treeUri) {
        return WebPreviewModelMapper.toDomainProject(
                WebProjectImporter.buildFromSafTree(appContext, Uri.parse(treeUri)));
    }

    @Override
    public File resolveOrCopyUriToCache(String uriString, String fallbackName) {
        return WebProjectImporter.resolveOrCopyUriToCache(appContext, Uri.parse(uriString), fallbackName);
    }

    @Override
    public WebProject buildFromArchiveSubProject(File archiveFile, ArchiveSubProject subProject, String chosenEntry) {
        if (subProject == null) return null;
        return WebPreviewModelMapper.toDomainProject(WebProjectImporter.buildFromArchiveSubProject(
                archiveFile, WebPreviewRecordMapper.toFeatureSubProject(subProject), chosenEntry));
    }
}

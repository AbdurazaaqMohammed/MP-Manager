package io.github.abdurazaaqmohammed.feature.webpreview.library;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewLibraryPort;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewModelMapper;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProject;

/**
 * Library port adapter binding one fresh store handle per call.
 * The fresh handle matches the baseline cross-instance write merge semantics.
 */
public final class WebPreviewLibraryPortAdapter implements WebPreviewLibraryPort {

    private final Context appContext;
    private final File storeFileOverride;

    public WebPreviewLibraryPortAdapter(Context context) {
        this.appContext = context.getApplicationContext();
        this.storeFileOverride = null;
    }

    /** JVM test seam: binds every fresh handle to one explicit store file. */
    public WebPreviewLibraryPortAdapter(File storeFile) {
        this.appContext = null;
        this.storeFileOverride = storeFile;
    }

    private WebPreviewLibrary library() {
        return storeFileOverride != null
                ? new WebPreviewLibrary(storeFileOverride)
                : new WebPreviewLibrary(appContext);
    }

    @Override
    public List<WebProject> getAllProjects() {
        return toDomainProjects(library().getAllProjects());
    }

    @Override
    public List<WebProject> getRecentProjects() {
        return toDomainProjects(library().getRecentProjects());
    }

    @Override
    public List<WebProject> search(String query) {
        return toDomainProjects(library().search(query));
    }

    @Override
    public WebProject findById(String id) {
        return WebPreviewModelMapper.toDomainProject(library().findById(id));
    }

    @Override
    public WebProject findByOriginalPath(String path, String subdir) {
        return WebPreviewModelMapper.toDomainProject(library().findByOriginalPath(path, subdir));
    }

    @Override
    public void addOrUpdate(WebProject project) {
        if (project == null) return;
        library().addOrUpdate(WebPreviewModelMapper.toFeatureProject(project));
    }

    @Override
    public boolean remove(String id) {
        return library().remove(id);
    }

    @Override
    public void rename(String id, String newName) {
        library().rename(id, newName);
    }

    @Override
    public void setEntryPoint(String id, String relativeEntryPath) {
        library().setEntryPoint(id, relativeEntryPath);
    }

    @Override
    public void markPreviewed(String id) {
        library().markPreviewed(id);
    }

    private static List<WebProject> toDomainProjects(
            List<io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject> src) {
        List<WebProject> out = new ArrayList<>();
        if (src != null) {
            for (io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject p : src) {
                if (p != null) out.add(WebPreviewModelMapper.toDomainProject(p));
            }
        }
        return out;
    }
}

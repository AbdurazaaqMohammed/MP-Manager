package io.github.abdurazaaqmohammed.domain.viewer.web;

import java.util.List;

/**
 * Library storage port for web preview screens.
 * Each call reads and writes the current persisted store state.
 */
public interface WebPreviewLibraryPort {

    List<WebProject> getAllProjects();

    List<WebProject> getRecentProjects();

    List<WebProject> search(String query);

    WebProject findById(String id);

    WebProject findByOriginalPath(String path, String subdir);

    void addOrUpdate(WebProject project);

    boolean remove(String id);

    void rename(String id, String newName);

    void setEntryPoint(String id, String relativeEntryPath);

    void markPreviewed(String id);
}

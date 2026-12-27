package io.github.abdurazaaqmohammed.domain.viewer.web;

import java.io.File;
import java.io.IOException;
import java.io.Serializable;
import java.util.List;

/**
 * Main project, library, workspace, import, and storage port for web preview screens.
 *
 * <p>All types crossing this boundary are pure domain values or {@code java.*} types.
 * WebView widgets, engine view controllers, dialogs, and screen navigation stay in the
 * caller's presentation layer.
 */
public interface WebPreviewPort {

    /** Extras key carrying the selected project identifier. */
    String EXTRA_PROJECT_ID = "wp_project_id";

    /** Extras key carrying the forced entry relative path. */
    String EXTRA_ENTRY_PATH = "wp_entry_path";

    List<WebProject> getAllProjects();

    List<WebProject> getRecentProjects();

    List<WebProject> searchProjects(String query);

    WebProject findProjectById(String id);

    WebProject findProjectByOriginalPath(String path, String subdir);

    void addOrUpdateProject(WebProject project);

    boolean removeProject(String id);

    void renameProject(String id, String newName);

    void setProjectEntryPoint(String projectId, String relativeEntryPath);

    void markProjectPreviewed(String projectId);

    /**
     * Resolves the initial project for a screen given the requested identifier:
     * exact library match first, then most recently previewed, then first library entry.
     */
    WebProject resolveInitialProject(String projectId);

    /** Registers or updates a project in the library from a local or SAF file target. */
    WebProject addOrGetFromFile(File target);

    /** Prepares a readable disk root directory, or returns null when SAF streams are used. */
    File prepareWorkspaceRoot(WebProject project) throws IOException;

    /** Lists relative file paths inside the project for the explorer panel. */
    List<String> listProjectFiles(WebProject project);

    /**
     * Re-evaluates structure, HTML entry points, and missing dependencies, updates
     * the given project record and library store, and returns the fresh report.
     */
    ProjectStructureReport rescanProject(WebProject project);

    /** Builds an unsaved library record from a local file, folder, or archive target. */
    WebProject importFromLocalTarget(File target);

    /** Builds an unsaved library record from a persisted SAF tree URI string. */
    WebProject importFromSafTree(String treeUri);

    /** Resolves or stages a content URI string into cache and returns the staged file. */
    File resolveOrCopyUriToCache(String uriString, String fallbackName);

    /** Inspects a zip archive for sub-projects, entry points, and zip-slip safety. */
    ArchiveInspectionResult inspectArchive(File zipFile);

    /** Builds an unsaved archive library record for a chosen sub-project and entry. */
    WebProject buildFromArchiveSubProject(File archiveFile, ArchiveSubProject subProject, String chosenEntry);

    boolean isHtmlFileName(String name);

    String normalizeRelativePath(String path);

    /** Guesses MIME type from the file name extension using web preview rules. */
    String guessMimeType(String path);

    /** Formats a timestamp with short date and time, or returns "-" when not positive. */
    String formatDateTime(long ms);

    /** Shared-preferences key used by the library search history dropdown. */
    String studioSearchHistoryKey();

    /** Records a non-empty studio library search query into search history. */
    void pushStudioSearchQuery(String query);

    /** Persists a live-coding workspace snapshot token into cache storage. */
    void writeLiveCodingSnapshot(long id, Serializable snapshot);

    /** Reads a live-coding workspace snapshot token from cache storage, or null. */
    Serializable readLiveCodingSnapshot(long id);

    /** Deletes a cached live-coding workspace snapshot token. */
    void deleteLiveCodingSnapshot(long id);
}

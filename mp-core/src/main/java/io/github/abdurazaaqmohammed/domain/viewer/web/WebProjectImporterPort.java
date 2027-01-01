package io.github.abdurazaaqmohammed.domain.viewer.web;

import java.io.File;

/**
 * Web project import port for local files, SAF trees, and archive sub-projects.
 * URI strings replace platform {@code Uri} values at this boundary.
 */
public interface WebProjectImporterPort {

    /** Builds an unsaved library record from a local file, folder, or archive target. */
    WebProject buildFromLocalTarget(File target);

    /** Inspects a persisted SAF tree URI string and returns the fresh structure report. */
    ProjectStructureReport inspectSafTree(String treeUri);

    /** Builds an unsaved library record from a persisted SAF tree URI string. */
    WebProject buildFromSafTree(String treeUri);

    /** Resolves or stages a content URI string into cache and returns the staged file. */
    File resolveOrCopyUriToCache(String uriString, String fallbackName);

    /** Builds an unsaved archive library record for a chosen sub-project and entry. */
    WebProject buildFromArchiveSubProject(File archiveFile, ArchiveSubProject subProject, String chosenEntry);
}

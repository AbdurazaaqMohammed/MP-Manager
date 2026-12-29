package io.github.abdurazaaqmohammed.domain.files;

/**
 * Zip share output name rules extracted from the FileOpener
 * share-zip section of the app source.
 * Expressions are copied verbatim from the original lines noted per method.
 */
public final class ZipShareRules {

    public static final ZipShareRules defaultInstance = new ZipShareRules();

    private ZipShareRules() {
    }

    /**
     * Single folder share output name.
     * Original: FileOpener.java L2775
     *   zipFile = new File(cacheDir, folder.getName() + ".zip");
     */
    public String folderZipName(String folderName) {
        return folderName + ".zip";
    }

    /**
     * Multi-file and mixed share output name with archive fallback.
     * Original: FileOpener.java L2867 (doShareFilesAsZip) and L2969
     * (doShareMixedFilesAndFolders):
     *   zipFile = new File(cacheDir, (baseName != null && !baseName.isEmpty() ? baseName : "archive") + ".zip");
     */
    public String baseNameOrArchiveZipName(String baseName) {
        return (baseName != null && !baseName.isEmpty() ? baseName : "archive") + ".zip";
    }

    /**
     * Mixed share base name suffix rule.
     * Original: FileOpener.java L2939-2941 (shareMixedFilesAndFolders):
     *   String name = folders.size() == 1
     *           ? folders.get(0).getName()
     *           : folders.get(0).getName() + "_and_more";
     */
    public String mixedShareBaseName(String firstName, boolean singleFolder) {
        return singleFolder ? firstName : firstName + "_and_more";
    }

    /**
     * Zip-entry share output name with unsafe character sanitizing.
     * Original: FileOpener.java L3113 (doShareZipFolderAsZip):
     *   zipFile = new File(cacheDir, entry.getName().replaceAll("[^a-zA-Z0-9._-]", "_") + ".zip");
     */
    public String sanitizedEntryZipName(String entryName) {
        return entryName.replaceAll("[^a-zA-Z0-9._-]", "_") + ".zip";
    }

    /**
     * Entry path prefix normalization for folder extraction inside the zip.
     * Original: FileOpener.java L3120-3121 (doShareZipFolderAsZip):
     *   String prefix = entry.getFullPath();
     *   if (!prefix.endsWith("/")) prefix += "/";
     */
    public String withTrailingSlash(String prefix) {
        return prefix.endsWith("/") ? prefix : prefix + "/";
    }
}

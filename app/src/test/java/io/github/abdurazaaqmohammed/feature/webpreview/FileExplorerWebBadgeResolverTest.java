package io.github.abdurazaaqmohammed.feature.webpreview;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.feature.webpreview.detector.FileExplorerWebBadgeResolver;
import io.github.abdurazaaqmohammed.feature.webpreview.detector.FileExplorerWebBadgeResolver.BadgeType;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FileExplorerWebBadgeResolverTest {

    private File tempRoot;

    @Before
    public void setUp() throws IOException {
        tempRoot = Files.createTempDirectory("explorer_badge_test").toFile();
        FileExplorerWebBadgeResolver.clearCache();
    }

    @After
    public void tearDown() {
        FileExplorerWebBadgeResolver.clearCache();
        deleteRecursively(tempRoot);
    }

    @Test
    public void explorerAndZipRowBadgesAreCompletelyDisabled() throws IOException {
        File project = mkdir("MyWebsite");
        File indexHtml = writeText(new File(project, "index.html"), "<html><body><h1>Home</h1></body></html>");
        File styleCss = writeText(new File(project, "style.css"), "body {}");

        File webZip = new File(tempRoot, "site.zip");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(webZip))) {
            zos.putNextEntry(new ZipEntry("MyWebsite/index.html"));
            zos.write("<html><body>Site</body></html>".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }

        assertFalse(FileExplorerWebBadgeResolver.isQuickCandidate(indexHtml));
        assertFalse(FileExplorerWebBadgeResolver.isQuickCandidate(project));
        assertFalse(FileExplorerWebBadgeResolver.isQuickCandidate(webZip));
        assertFalse(FileExplorerWebBadgeResolver.isEligibleSync(project));

        assertEquals(BadgeType.NONE, FileExplorerWebBadgeResolver.resolveBadgeSync(indexHtml));
        assertEquals(BadgeType.NONE, FileExplorerWebBadgeResolver.resolveBadgeSync(styleCss));
        assertEquals(BadgeType.NONE, FileExplorerWebBadgeResolver.resolveBadgeSync(project));
        assertEquals(BadgeType.NONE, FileExplorerWebBadgeResolver.resolveBadgeSync(webZip));
        assertEquals(BadgeType.NONE, FileExplorerWebBadgeResolver.peekCachedBadge(indexHtml));

        ZipEntryInfo indexEntry = new ZipEntryInfo("index.html", "MyWebsite/index.html", false, 30, 0L, webZip);
        ZipEntryInfo folderEntry = new ZipEntryInfo("MyWebsite", "MyWebsite/", true, 0, 0L, webZip);
        assertEquals(BadgeType.NONE, FileExplorerWebBadgeResolver.resolveZipEntryBadgeSync(indexEntry));
        assertEquals(BadgeType.NONE, FileExplorerWebBadgeResolver.resolveZipEntryBadgeSync(folderEntry));
        assertEquals(BadgeType.NONE, FileExplorerWebBadgeResolver.peekCachedZipEntryBadge(indexEntry));
    }

    @Test
    public void actualProjectRootAcceptsDirectHtmlOnlyAndRejectsContainersAndSystemBuckets() throws IOException {
        File container = mkdir("WebProjects");
        File actualProject = new File(container, "PortfolioSite");
        actualProject.mkdirs();
        writeText(new File(actualProject, "index.html"), "<html></html>");

        File ordinaryFolder = mkdir("PicturesArchive");
        writeText(new File(ordinaryFolder, "notes.txt"), "hello");

        File downloadFolder = new File(mkdir("Device"), "Download");
        downloadFolder.mkdirs();
        writeText(new File(downloadFolder, "index.html"), "<html></html>");

        assertTrue(FileExplorerWebBadgeResolver.isActualProjectRootFolder(actualProject));
        assertFalse(FileExplorerWebBadgeResolver.isActualProjectRootFolder(container));
        assertFalse(FileExplorerWebBadgeResolver.isActualProjectRootFolder(ordinaryFolder));
        assertTrue(FileExplorerWebBadgeResolver.isSystemOrStorageBucket(downloadFolder));
        assertFalse(FileExplorerWebBadgeResolver.isActualProjectRootFolder(downloadFolder));
    }

    private File mkdir(String name) {
        File dir = new File(tempRoot, name);
        dir.mkdirs();
        return dir;
    }

    private static File writeText(File file, String content) throws IOException {
        file.getParentFile().mkdirs();
        Files.writeString(file.toPath(), content, StandardCharsets.UTF_8);
        return file;
    }

    private static void deleteRecursively(File f) {
        if (f == null || !f.exists()) return;
        File[] children = f.listFiles();
        if (children != null) {
            for (File c : children) deleteRecursively(c);
        }
        f.delete();
    }
}

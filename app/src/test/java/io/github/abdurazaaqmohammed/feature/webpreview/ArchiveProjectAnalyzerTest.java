package io.github.abdurazaaqmohammed.feature.webpreview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import io.github.abdurazaaqmohammed.feature.webpreview.detector.ArchiveProjectAnalyzer;
import io.github.abdurazaaqmohammed.feature.webpreview.model.DetectionStatus;

public class ArchiveProjectAnalyzerTest {

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void rejectsZipSlipEntryPaths() {
        assertFalse(ArchiveProjectAnalyzer.isSafeEntryName("../evil.html"));
        assertFalse(ArchiveProjectAnalyzer.isSafeEntryName("site/../../evil.js"));
        assertFalse(ArchiveProjectAnalyzer.isSafeEntryName("/abs/path/index.html"));
        assertFalse(ArchiveProjectAnalyzer.isSafeEntryName("C:\\Windows\\system.ini"));
        assertTrue(ArchiveProjectAnalyzer.isSafeEntryName("site/assets/app.js"));
    }

    @Test
    public void inspectsSingleWrappedFolderWithoutExtractingAndExtractsSafely() throws Exception {
        File zipFile = temp.newFile("portfolio.zip");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zipFile))) {
            writeEntry(zos, "portfolio/index.html", "<link rel=\"stylesheet\" href=\"css/site.css\"><h1>Hi</h1>");
            writeEntry(zos, "portfolio/css/site.css", "body { color: #333; }");
        }

        ArchiveProjectAnalyzer.ArchiveInspectionResult result = ArchiveProjectAnalyzer.inspect(zipFile);
        assertFalse(result.hasZipSlipViolation);
        assertEquals(DetectionStatus.SUPPORTED, result.overallReport.status);
        assertEquals(1, result.subProjects.size());
        assertEquals("portfolio/", result.subProjects.get(0).subdirPrefix);
        assertEquals("index.html", result.subProjects.get(0).report.selectedEntry);

        File ws = temp.newFolder("ws");
        int count = ArchiveProjectAnalyzer.extractProjectWorkspace(zipFile, "portfolio/", ws);
        assertEquals(2, count);
        assertTrue(new File(ws, "index.html").isFile());
        assertTrue(new File(ws, "css/site.css").isFile());
    }

    @Test
    public void detectsMultipleProjectsInsideSingleArchive() throws Exception {
        File zipFile = temp.newFile("bundle.zip");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zipFile))) {
            writeEntry(zos, "site-a/index.html", "<h1>Site A</h1>");
            writeEntry(zos, "site-b/main.htm", "<script src=\"missing.js\"></script>");
        }

        ArchiveProjectAnalyzer.ArchiveInspectionResult result = ArchiveProjectAnalyzer.inspect(zipFile);
        assertEquals(2, result.subProjects.size());
        assertEquals("site-a/", result.subProjects.get(0).subdirPrefix);
        assertEquals(DetectionStatus.SUPPORTED, result.subProjects.get(0).report.status);
        assertEquals("site-b/", result.subProjects.get(1).subdirPrefix);
        assertEquals(DetectionStatus.PARTIALLY_SUPPORTED, result.subProjects.get(1).report.status);
    }

    @Test
    public void reportsMissingSavedPageAndExtensionlessAssetsInArchive() throws Exception {
        File zipFile = temp.newFile("incomplete_saved_page.zip");
        String html = "<a href=\"/groups/123/user/456\">Profile</a>"
                + "<a href=\"member.html\">Member</a><area href=\"/members/123\">"
                + "<script src=\"page_files/app.js\"></script>"
                + "<img src=\"/avatars/current\">"
                + "<script src=\"runtime\"></script>"
                + "<link rel=\"stylesheet\" href=\"theme\">"
                + "<img srcset=\"page_files/available 1x, page_files/retina 2x\">"
                + "<video poster=\"page_files/poster\"></video>"
                + "<link rel=\"stylesheet\" href=\"https://cdn.example.com/theme\">"
                + "<script src=\"//cdn.example.com/runtime\"></script>";
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zipFile))) {
            writeEntry(zos, "index.html", html);
            writeEntry(zos, "page_files/available", "image");
            writeEntry(zos, "page_files/poster", "poster");
        }

        ArchiveProjectAnalyzer.ArchiveInspectionResult result = ArchiveProjectAnalyzer.inspect(zipFile);

        assertEquals(DetectionStatus.PARTIALLY_SUPPORTED, result.overallReport.status);
        assertEquals(Arrays.asList("page_files/app.js", "avatars/current", "runtime", "theme", "page_files/retina"),
                result.overallReport.missingDependencies);
        assertEquals(1, result.subProjects.size());
        assertEquals(result.overallReport.missingDependencies, result.subProjects.get(0).report.missingDependencies);
    }

    @Test
    public void acceptsSavedPageArchiveWithAvailableAssetsAndNavigationLinks() throws Exception {
        File zipFile = temp.newFile("complete_saved_page.zip");
        String html = "<a href=\"/groups/123/user/456\">Profile</a>"
                + "<a href=\"https://example.com/member\">Member</a>"
                + "<script src=\"Saved%20Page_files/app.js\"></script>"
                + "<link rel=\"stylesheet\" href=\"Saved%20Page_files/theme\">"
                + "<img src=\"Saved%20Page_files/avatar+icon\" "
                + "srcset=\"Saved%20Page_files/avatar+icon 1x, https://cdn.example.com/avatar 2x\">"
                + "<video poster=\"//cdn.example.com/poster\"></video>";
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zipFile))) {
            writeEntry(zos, "saved/dialog.html", html);
            writeEntry(zos, "saved/Saved Page_files/app.js", "console.log('saved');");
            writeEntry(zos, "saved/Saved Page_files/theme", "body { color: black; }");
            writeEntry(zos, "saved/Saved Page_files/avatar+icon", "image");
        }

        ArchiveProjectAnalyzer.ArchiveInspectionResult result = ArchiveProjectAnalyzer.inspect(zipFile);

        assertEquals(DetectionStatus.SUPPORTED, result.overallReport.status);
        assertTrue(result.overallReport.missingDependencies.isEmpty());
        assertEquals(1, result.subProjects.size());
        assertEquals("saved/", result.subProjects.get(0).subdirPrefix);
        assertTrue(result.subProjects.get(0).report.missingDependencies.isEmpty());
    }

    @Test
    public void blocksZipSlipDuringExtraction() throws Exception {
        File zipFile = temp.newFile("malicious.zip");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zipFile))) {
            writeEntry(zos, "good/index.html", "<h1>OK</h1>");
            writeEntry(zos, "../../pwned.html", "<script>alert(1)</script>");
        }

        ArchiveProjectAnalyzer.ArchiveInspectionResult result = ArchiveProjectAnalyzer.inspect(zipFile);
        assertTrue(result.hasZipSlipViolation);

        File ws = temp.newFolder("safe_ws");
        try {
            ArchiveProjectAnalyzer.extractProjectWorkspace(zipFile, "", ws);
            fail("Expected SecurityException for ZIP Slip entry");
        } catch (SecurityException expected) {
            assertFalse(new File(temp.getRoot(), "pwned.html").exists());
        }
    }

    @Test
    public void rejectsArchivesWithOnlyDeeplyNestedHtmlFilesAndHandlesRootProjects() throws Exception {
        ArchiveProjectAnalyzer.clearCache();

        File deepOnlyZip = temp.newFile("deep_docs.zip");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(deepOnlyZip))) {
            writeEntry(zos, "docs/v1/guide/page.html", "<h1>Deep doc</h1>");
            writeEntry(zos, "archive/sub/nested/index.html", "<h1>Too deep</h1>");
            writeEntry(zos, "__MACOSX/._index.html", "junk");
        }

        ArchiveProjectAnalyzer.ArchiveInspectionResult deepRes = ArchiveProjectAnalyzer.inspect(deepOnlyZip);
        assertEquals(DetectionStatus.UNSUPPORTED, deepRes.overallReport.status);
        assertFalse(deepRes.overallReport.isPreviewable());
        assertTrue(deepRes.subProjects.isEmpty());

        File rootSiteZip = temp.newFile("root_site.zip");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(rootSiteZip))) {
            writeEntry(zos, "__MACOSX/._index.html", "junk");
            writeEntry(zos, "index.html", "<link rel=\"stylesheet\" href=\"css/app.css\"><h1>Root</h1>");
            writeEntry(zos, "css/app.css", "body {}");
        }

        ArchiveProjectAnalyzer.ArchiveInspectionResult rootRes = ArchiveProjectAnalyzer.inspect(rootSiteZip);
        assertEquals(DetectionStatus.SUPPORTED, rootRes.overallReport.status);
        assertTrue(rootRes.overallReport.isPreviewable());
        assertEquals(1, rootRes.subProjects.size());
        assertEquals("", rootRes.subProjects.get(0).subdirPrefix);
        assertEquals("index.html", rootRes.subProjects.get(0).report.selectedEntry);
    }

    private static void writeEntry(ZipOutputStream zos, String name, String content) throws Exception {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(content.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }
}

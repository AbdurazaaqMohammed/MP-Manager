package io.github.abdurazaaqmohammed.feature.webpreview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import io.github.abdurazaaqmohammed.domain.viewer.web.ArchiveProjectAnalyzer;
import io.github.abdurazaaqmohammed.feature.webpreview.detector.DetectionCacheStore;
import io.github.abdurazaaqmohammed.feature.webpreview.detector.WebProjectDetector;
import io.github.abdurazaaqmohammed.domain.viewer.web.DetectionStatus;
import io.github.abdurazaaqmohammed.domain.viewer.web.ProjectStructureReport;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProjectFileFacts;

public class WebProjectDetectorTest {

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    @After
    public void tearDown() {
        WebProjectDetector.setPersistentStoreForTesting(null);
        WebProjectDetector.clearCache();
    }

    @Test
    public void treatsStandaloneCssAndJsAsUnsupported() throws Exception {
        WebProjectDetector.clearCache();
        File css = temp.newFile("styles.css");
        writeFile(css, "body { margin: 0; }");
        File js = temp.newFile("bundle.js");
        writeFile(js, "console.log('hi');");

        assertFalse(WebProjectFileFacts.isQuickCandidate(css));
        assertFalse(WebProjectFileFacts.isQuickCandidate(js));

        ProjectStructureReport cssReport = WebProjectDetector.detectSync(css);
        assertEquals(DetectionStatus.UNSUPPORTED, cssReport.status);
        assertFalse(cssReport.isPreviewable());

        ProjectStructureReport jsReport = WebProjectDetector.detectSync(js);
        assertEquals(DetectionStatus.UNSUPPORTED, jsReport.status);
        assertFalse(jsReport.isPreviewable());
    }

    @Test
    public void detectsCompleteAndPartialFoldersAndSupportsCacheInvalidation() throws Exception {
        WebProjectDetector.clearCache();
        File siteDir = temp.newFolder("mysite");
        File cssDir = new File(siteDir, "css");
        assertTrue(cssDir.mkdirs());
        File index = new File(siteDir, "index.html");
        writeFile(index, "<link rel=\"stylesheet\" href=\"css/app.css\"><h1>Hello</h1>");

        // Missing css/app.css initially -> PARTIALLY_SUPPORTED
        ProjectStructureReport partial = WebProjectDetector.detectSync(siteDir);
        assertEquals(DetectionStatus.PARTIALLY_SUPPORTED, partial.status);
        assertTrue(partial.isPreviewable());
        assertEquals("index.html", partial.selectedEntry);
        assertEquals(1, partial.missingDependencies.size());

        // Cached hit
        assertNotNull(WebProjectDetector.peekCached(siteDir));

        // Add missing file and invalidate
        writeFile(new File(cssDir, "app.css"), "h1 { color: teal; }");
        WebProjectDetector.invalidate(siteDir.getPath());
        assertNull(WebProjectDetector.peekCached(siteDir));

        ProjectStructureReport complete = WebProjectDetector.detectSync(siteDir);
        assertEquals(DetectionStatus.SUPPORTED, complete.status);
        assertTrue(complete.missingDependencies.isEmpty());
    }

    @Test
    public void reportsOnlyMissingSavedPageAndExtensionlessAssetsInFolder() throws Exception {
        WebProjectDetector.clearCache();
        File siteDir = temp.newFolder("mixedSavedPage");
        File savedAssets = new File(siteDir, "page_files");
        assertTrue(savedAssets.mkdirs());
        writeFile(new File(savedAssets, "available.js"), "console.log('saved');");
        writeFile(new File(siteDir, "avatar-present"), "image");
        writeFile(new File(siteDir, "runtime-present"), "console.log('runtime');");
        writeFile(new File(siteDir, "theme-present"), "body { color: black; }");
        writeFile(new File(siteDir, "index.html"),
                "<a href=\"/groups/123/user/456\">Profile</a>"
                        + "<a href=\"member.html\">Member</a><area href=\"/members/123\">"
                        + "<script src=\"page_files/available.js\"></script>"
                        + "<script src=\"page_files/app.js\"></script>"
                        + "<img src=\"avatar-present\"><img src=\"avatar-missing\">"
                        + "<script src=\"runtime-present\"></script><script src=\"runtime-missing\"></script>"
                        + "<link rel=\"stylesheet\" href=\"theme-present\"><link rel=\"stylesheet\" href=\"theme-missing\">"
                        + "<script src=\"//cdn.example.com/runtime\"></script>");

        ProjectStructureReport report = WebProjectDetector.detectSync(siteDir);

        assertEquals(DetectionStatus.PARTIALLY_SUPPORTED, report.status);
        assertTrue(report.isPreviewable());
        assertEquals("index.html", report.selectedEntry);
        assertEquals(List.of("page_files/app.js", "avatar-missing", "runtime-missing", "theme-missing"),
                report.missingDependencies);
    }

    @Test
    public void detectsIndividualHtmlFileWithSiblingAssets() throws Exception {
        WebProjectDetector.clearCache();
        File dir = temp.newFolder("single");
        File html = new File(dir, "demo.htm");
        File js = new File(dir, "app.js");
        writeFile(js, "console.log(1);");
        writeFile(html, "<script src=\"app.js\"></script>");

        assertTrue(WebProjectFileFacts.isQuickCandidate(html));
        ProjectStructureReport report = WebProjectDetector.detectSync(html);
        assertEquals(DetectionStatus.SUPPORTED, report.status);
        assertEquals("demo.htm", report.selectedEntry);
    }

    @Test
    public void rejectsParentContainerAndDownloadBucketWithNestedOrLooseProjects() throws Exception {
        WebProjectDetector.clearCache();
        File projectsParent = temp.newFolder("Projects");
        File nestedSite = new File(projectsParent, "Portfolio");
        assertTrue(nestedSite.mkdirs());
        writeFile(new File(nestedSite, "index.html"), "<h1>Nested</h1>");

        ProjectStructureReport parentReport = WebProjectDetector.detectSync(projectsParent);
        assertEquals(DetectionStatus.UNSUPPORTED, parentReport.status);
        assertFalse(parentReport.isPreviewable());

        // Deeply nested HTML only must also be rejected
        File archiveDump = temp.newFolder("ArchiveDump");
        File deepDir = new File(archiveDump, "a/b/c");
        assertTrue(deepDir.mkdirs());
        writeFile(new File(deepDir, "page.html"), "<h1>Deep</h1>");
        assertFalse(WebProjectDetector.detectSync(archiveDump).isPreviewable());

        // System Download folder is rejected even if it has a loose HTML file
        File downloadBucket = new File(temp.getRoot(), "Download");
        assertTrue(downloadBucket.mkdirs());
        writeFile(new File(downloadBucket, "saved_page.html"), "<h1>Saved</h1>");
        assertFalse(WebPreviewCandidate(downloadBucket));
        assertFalse(WebProjectDetector.detectSync(downloadBucket).isPreviewable());

        // But opening the actual nested project folder itself succeeds
        ProjectStructureReport actualReport = WebProjectDetector.detectSync(nestedSite);
        assertEquals(DetectionStatus.SUPPORTED, actualReport.status);
        assertTrue(actualReport.isPreviewable());
        assertEquals("index.html", actualReport.selectedEntry);
    }

    @Test
    public void persistsAndReloadsDetectionCacheAcrossSimulatedRestartsAndInvalidatesOnMutations() throws Exception {
        InMemoryPersistentStore store = new InMemoryPersistentStore();
        WebProjectDetector.setPersistentStoreForTesting(store);

        File siteDir = temp.newFolder("PersistentSite");
        File pagesDir = new File(siteDir, "pages");
        assertTrue(pagesDir.mkdirs());
        File index = new File(siteDir, "index.html");
        File nestedHtml = new File(pagesDir, "about.html");
        writeFile(index, "<h1>Home</h1>");
        writeFile(nestedHtml, "<h1>About</h1>");

        File webZip = temp.newFile("bundle.zip");
        writeZip(webZip, "app/index.html", "<h1>ZipApp</h1>");

        assertTrue(WebProjectDetector.detectSync(siteDir).isPreviewable());
        assertTrue(WebProjectDetector.detectSync(nestedHtml).isPreviewable());
        assertTrue(ArchiveProjectAnalyzer.inspect(webZip).overallReport.isPreviewable());
        assertFalse(store.detections.isEmpty());
        assertFalse(store.archives.isEmpty());

        // Simulate process restart: wipe memory caches, reload from persistent store
        WebProjectDetector.clearMemoryCacheOnlyForTest();
        assertNull(WebProjectDetector.peekCached(siteDir));
        WebProjectDetector.preloadSyncFromStore();

        ProjectStructureReport cachedFolder = WebProjectDetector.peekCached(siteDir);
        assertNotNull(cachedFolder);
        assertEquals("index.html", cachedFolder.selectedEntry);

        ProjectStructureReport containing = WebProjectDetector.findCachedContainingProject(nestedHtml);
        assertNotNull(containing);
        assertEquals(siteDir.getAbsolutePath(), containing.rootPath);

        assertTrue(ArchiveProjectAnalyzer.inspect(webZip).overallReport.isPreviewable());

        // Entry HTML modification invalidates folder cache cleanly
        writeFile(index, "<link rel=\"stylesheet\" href=\"missing.css\"><h1>Changed</h1>");
        assertNull(WebProjectDetector.peekCached(siteDir));
        ProjectStructureReport reDetected = WebProjectDetector.detectSync(siteDir);
        assertEquals(DetectionStatus.PARTIALLY_SUPPORTED, reDetected.status);

        // Archive modification invalidates archive cache cleanly
        writeZip(webZip, "docs/notes.txt", "no html anymore");
        assertFalse(ArchiveProjectAnalyzer.inspect(webZip).overallReport.isPreviewable());

        // Deletion / rename evicts stale cache records automatically
        assertTrue(nestedHtml.delete());
        assertNull(WebProjectDetector.peekCached(nestedHtml));
        assertFalse(WebProjectDetector.detectSync(nestedHtml).isPreviewable());
        assertNull(store.getDetection(WebProjectDetector.resolveCanonicalPath(nestedHtml)));
    }

    private static boolean WebPreviewCandidate(File downloadBucket) {
        return WebProjectFileFacts.isQuickCandidate(downloadBucket);
    }

    private static void writeFile(File f, String content) throws Exception {
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(content.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static void writeZip(File zipFile, String entryName, String content) throws Exception {
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zipFile))) {
            zos.putNextEntry(new ZipEntry(entryName));
            zos.write(content.getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
    }

    private static final class InMemoryPersistentStore implements DetectionCacheStore {
        final Map<String, CachedDetectionRecord> detections = new LinkedHashMap<>();
        final Map<String, CachedArchiveRecord> archives = new LinkedHashMap<>();

        @Override
        public List<CachedDetectionRecord> loadAllDetections(int limit) {
            return new ArrayList<>(detections.values());
        }

        @Override
        public CachedDetectionRecord getDetection(String canonicalPath) {
            return detections.get(canonicalPath);
        }

        @Override
        public void upsertDetection(CachedDetectionRecord record) {
            if (record != null && record.canonicalPath != null) {
                detections.put(record.canonicalPath, record);
            }
        }

        @Override
        public void deleteDetection(String canonicalPath) {
            detections.remove(canonicalPath);
        }

        @Override
        public void clearDetections() {
            detections.clear();
        }

        @Override
        public CachedArchiveRecord getArchive(String canonicalPath) {
            return archives.get(canonicalPath);
        }

        @Override
        public void upsertArchive(CachedArchiveRecord record) {
            if (record != null && record.canonicalPath != null) {
                archives.put(record.canonicalPath, record);
            }
        }

        @Override
        public void deleteArchive(String canonicalPath) {
            archives.remove(canonicalPath);
        }

        @Override
        public void clearArchives() {
            archives.clear();
        }
    }
}

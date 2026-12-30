package io.github.abdurazaaqmohammed.feature.webpreview;
import io.github.abdurazaaqmohammed.domain.viewer.web.ArchiveInspectionResult;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import io.github.abdurazaaqmohammed.domain.viewer.web.ArchiveProjectAnalyzer;
import io.github.abdurazaaqmohammed.domain.viewer.web.ArchiveSubProject;
import io.github.abdurazaaqmohammed.feature.webpreview.detector.WebProjectDetector;
import io.github.abdurazaaqmohammed.feature.webpreview.integration.FileTypeResolver;
import io.github.abdurazaaqmohammed.feature.webpreview.integration.SharedWebPreviewHelper;
import io.github.abdurazaaqmohammed.feature.webpreview.integration.WebPreviewEligibilityChecker;
import io.github.abdurazaaqmohammed.feature.webpreview.integration.WebProjectEntryResolver;

public class WebPreviewIntegrationLogicTest {

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void resolvesFileKindsAccurately() throws Exception {
        File dir = temp.newFolder("MyWebsite");
        File html = temp.newFile("index.html");
        File htm = temp.newFile("landing.htm");
        File css = temp.newFile("style.css");
        File js = temp.newFile("app.js");
        File md = temp.newFile("readme.md");
        File zip = temp.newFile("site.zip");
        writeZip(zip, "index.html", "<h1>Hi</h1>");

        assertEquals(FileTypeResolver.FileKind.FOLDER, FileTypeResolver.resolve(dir));
        assertEquals(FileTypeResolver.FileKind.HTML_FILE, FileTypeResolver.resolve(html));
        assertEquals(FileTypeResolver.FileKind.HTML_FILE, FileTypeResolver.resolve(htm));
        assertEquals(FileTypeResolver.FileKind.SUPPORTING_ASSET, FileTypeResolver.resolve(css));
        assertEquals(FileTypeResolver.FileKind.SUPPORTING_ASSET, FileTypeResolver.resolve(js));
        assertEquals(FileTypeResolver.FileKind.OTHER, FileTypeResolver.resolve(md));
        assertEquals(FileTypeResolver.FileKind.ZIP_ARCHIVE, FileTypeResolver.resolve(zip));

        assertFalse(FileTypeResolver.isPotentiallyEligibleKind(FileTypeResolver.FileKind.FOLDER));
        assertTrue(FileTypeResolver.isPotentiallyEligibleKind(FileTypeResolver.FileKind.HTML_FILE));
        assertTrue(FileTypeResolver.isPotentiallyEligibleKind(FileTypeResolver.FileKind.ZIP_ARCHIVE));
        assertFalse(FileTypeResolver.isPotentiallyEligibleKind(FileTypeResolver.FileKind.SUPPORTING_ASSET));
        assertFalse(FileTypeResolver.isPotentiallyEligibleKind(FileTypeResolver.FileKind.OTHER));
    }

    @Test
    public void checksHtmlAndIncompleteHtmlEligibility() throws Exception {
        WebProjectDetector.clearCache();
        File projectDir = temp.newFolder("site");
        File css = new File(projectDir, "style.css");
        writeFile(css, "body {}");

        File completeHtml = new File(projectDir, "index.html");
        writeFile(completeHtml, "<link rel=\"stylesheet\" href=\"style.css\"><h1>Ok</h1>");

        WebPreviewEligibilityChecker.EligibilityResult okRes = WebPreviewEligibilityChecker.evaluate(completeHtml);
        assertTrue(okRes.eligible);
        assertEquals(FileTypeResolver.FileKind.HTML_FILE, okRes.kind);
        assertFalse(okRes.incompleteProject);
        assertEquals(0, okRes.missingDepsCount);

        File partialHtml = new File(projectDir, "broken.htm");
        writeFile(partialHtml, "<link rel=\"stylesheet\" href=\"missing.css\"><script src=\"missing.js\"></script>");

        WebPreviewEligibilityChecker.EligibilityResult partialRes = WebPreviewEligibilityChecker.evaluate(partialHtml);
        assertTrue(partialRes.eligible);
        assertEquals(FileTypeResolver.FileKind.HTML_FILE, partialRes.kind);
        assertTrue(partialRes.incompleteProject);
        assertEquals(2, partialRes.missingDepsCount);
        assertNotNull(WebPreviewEligibilityChecker.peekCached(partialHtml));
    }

    @Test
    public void excludesStandaloneAssetsPlainFoldersAndNonWebZips() throws Exception {
        WebProjectDetector.clearCache();

        File standaloneCss = temp.newFile("theme.css");
        writeFile(standaloneCss, "h1{color:red}");
        assertFalse(WebPreviewEligibilityChecker.evaluate(standaloneCss).eligible);

        File standaloneJs = temp.newFile("main.js");
        writeFile(standaloneJs, "alert(1);");
        assertFalse(WebPreviewEligibilityChecker.evaluate(standaloneJs).eligible);

        File assetsOnlyDir = temp.newFolder("assets_only");
        writeFile(new File(assetsOnlyDir, "style.css"), "body{}");
        writeFile(new File(assetsOnlyDir, "app.js"), "console.log(1)");
        writeFile(new File(assetsOnlyDir, "readme.md"), "# docs");
        assertFalse(WebPreviewEligibilityChecker.evaluate(assetsOnlyDir).eligible);

        File docsZip = temp.newFile("docs.zip");
        writeZip(docsZip, "notes.txt", "hello");
        assertFalse(WebPreviewEligibilityChecker.evaluate(docsZip).eligible);

        assertFalse(WebPreviewEligibilityChecker.evaluate(new File(temp.getRoot(), "missing.html")).eligible);
        assertFalse(WebPreviewEligibilityChecker.evaluate(new File("/")).eligible);
    }

    @Test
    public void excludesFoldersFromDialogAndValidatesWebZipsAndBinaryHtml() throws Exception {
        WebProjectDetector.clearCache();

        File siteDir = temp.newFolder("Template");
        writeFile(new File(siteDir, "index.html"), "<!doctype html><html><body>Hi</body></html>");
        // Folders must always open normally without showing the smart preview dialog
        assertFalse(WebPreviewEligibilityChecker.evaluate(siteDir).eligible);

        File webZip = temp.newFile("web-projects-main.zip");
        writeZip(webZip, "MyWebsite/index.html", "<!doctype html><html><body>ZipSite</body></html>");
        WebPreviewEligibilityChecker.EligibilityResult zipRes = WebPreviewEligibilityChecker.evaluate(webZip);
        assertTrue(zipRes.eligible);
        assertEquals(FileTypeResolver.FileKind.ZIP_ARCHIVE, zipRes.kind);

        File parentContainer = temp.newFolder("AllWebProjects");
        File nestedSite = new File(parentContainer, "ChildSite");
        assertTrue(nestedSite.mkdirs());
        writeFile(new File(nestedSite, "index.html"), "<!doctype html><html><body>Nested</body></html>");
        assertFalse(WebPreviewEligibilityChecker.evaluate(parentContainer).eligible);

        File corruptZip = temp.newFile("corrupt.zip");
        writeFile(corruptZip, "not actually zip bytes");
        assertFalse(WebPreviewEligibilityChecker.evaluate(corruptZip).eligible);

        File binaryHtml = temp.newFile("fake.html");
        try (FileOutputStream fos = new FileOutputStream(binaryHtml)) {
            fos.write(new byte[]{0x7f, 0x45, 0x4c, 0x46, 0x00, 0x01});
        }
        assertFalse(WebPreviewEligibilityChecker.evaluate(binaryHtml).eligible);
    }

    @Test
    public void classifiesSharedEntryCandidatesAndExcludesUnsupportedTypes() throws Exception {
        File folder = temp.newFolder("SharedWebSite");
        assertEquals(SharedWebPreviewHelper.CandidateKind.FOLDER,
                SharedWebPreviewHelper.classifyCandidate("SharedWebSite", null, folder));
        assertEquals(SharedWebPreviewHelper.CandidateKind.FOLDER,
                SharedWebPreviewHelper.classifyCandidate("SharedWebSite", "vnd.android.document/directory", null));

        assertEquals(SharedWebPreviewHelper.CandidateKind.HTML_FILE,
                SharedWebPreviewHelper.classifyCandidate("4_5771637521209368245.html", "text/html", null));
        assertEquals(SharedWebPreviewHelper.CandidateKind.HTML_FILE,
                SharedWebPreviewHelper.classifyCandidate("landing.HTM", "application/octet-stream", null));
        assertEquals(SharedWebPreviewHelper.CandidateKind.HTML_FILE,
                SharedWebPreviewHelper.classifyCandidate("shared_page", "text/html", null));

        assertEquals(SharedWebPreviewHelper.CandidateKind.ZIP_ARCHIVE,
                SharedWebPreviewHelper.classifyCandidate("template.zip", "application/zip", null));
        assertEquals(SharedWebPreviewHelper.CandidateKind.ZIP_ARCHIVE,
                SharedWebPreviewHelper.classifyCandidate("bundle", "application/zip", null));

        assertEquals(SharedWebPreviewHelper.CandidateKind.UNSUPPORTED,
                SharedWebPreviewHelper.classifyCandidate("style.css", "text/css", null));
        assertEquals(SharedWebPreviewHelper.CandidateKind.UNSUPPORTED,
                SharedWebPreviewHelper.classifyCandidate("app.js", "application/javascript", null));
        assertEquals(SharedWebPreviewHelper.CandidateKind.UNSUPPORTED,
                SharedWebPreviewHelper.classifyCandidate("photo.png", "image/png", null));
        assertEquals(SharedWebPreviewHelper.CandidateKind.UNSUPPORTED,
                SharedWebPreviewHelper.classifyCandidate("app-release.apk", "application/zip", null));
        assertEquals(SharedWebPreviewHelper.CandidateKind.UNSUPPORTED,
                SharedWebPreviewHelper.classifyCandidate("archive.7z", "application/x-7z-compressed", null));
    }

    @Test
    public void inspectsZipStreamsForHtmlAndRejectsNonWebOrCorruptStreams() throws Exception {
        File webZip = temp.newFile("stream_web.zip");
        writeZip(webZip, "site/index.htm", "<h1>Hello</h1>");
        try (java.io.FileInputStream fis = new java.io.FileInputStream(webZip)) {
            assertEquals(ArchiveProjectAnalyzer.StreamCheckResult.VALID_WEB_PROJECT,
                    SharedWebPreviewHelper.inspectZipStream(fis));
        }

        File plainZip = temp.newFile("stream_plain.zip");
        writeZip(plainZip, "docs/readme.txt", "plain text");
        try (java.io.FileInputStream fis = new java.io.FileInputStream(plainZip)) {
            assertEquals(ArchiveProjectAnalyzer.StreamCheckResult.NO_HTML_FOUND,
                    SharedWebPreviewHelper.inspectZipStream(fis));
        }

        File deepNestedZip = temp.newFile("stream_deep_nested.zip");
        writeZip(deepNestedZip, "a/b/c/doc.html", "<h1>Too deep</h1>");
        try (java.io.FileInputStream fis = new java.io.FileInputStream(deepNestedZip)) {
            assertEquals(ArchiveProjectAnalyzer.StreamCheckResult.NO_HTML_FOUND,
                    SharedWebPreviewHelper.inspectZipStream(fis));
        }

        ByteArrayInputStream corrupt = new ByteArrayInputStream("not-a-zip".getBytes(StandardCharsets.UTF_8));
        assertEquals(ArchiveProjectAnalyzer.StreamCheckResult.CORRUPT_OR_UNREADABLE,
                SharedWebPreviewHelper.inspectZipStream(corrupt));
        assertEquals(ArchiveProjectAnalyzer.StreamCheckResult.CORRUPT_OR_UNREADABLE,
                SharedWebPreviewHelper.inspectZipStream(null));
    }

    @Test
    public void normalizesArchiveSubProjectOverrideEntries() throws Exception {
        ArchiveProjectAnalyzer.clearCache();
        File webZip = temp.newFile("lazybox.zip");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(webZip))) {
            zos.putNextEntry(new ZipEntry("webroot/index.html"));
            zos.write("<h1>Home</h1>".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("webroot/pages/about.html"));
            zos.write("<h1>About</h1>".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        ArchiveInspectionResult res = ArchiveProjectAnalyzer.inspect(webZip);
        assertEquals(1, res.subProjects.size());
        ArchiveSubProject sub = res.subProjects.get(0);
        assertEquals("webroot/index.html", res.overallReport.selectedEntry);
        assertEquals("index.html",
                WebProjectEntryResolver.normalizeEntryForSubProject(sub, res.overallReport.selectedEntry));
        assertEquals("pages/about.html",
                WebProjectEntryResolver.normalizeEntryForSubProject(sub, "webroot/pages/about.html"));
        assertEquals("pages/about.html",
                WebProjectEntryResolver.normalizeEntryForSubProject(sub, "pages/about.html"));
        assertNull(WebProjectEntryResolver.normalizeEntryForSubProject(sub, "other/index.html"));
        assertNull(WebProjectEntryResolver.normalizeEntryForSubProject(sub, "webroot/missing.html"));
        assertNull(WebProjectEntryResolver.normalizeEntryForSubProject(sub, null));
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
}

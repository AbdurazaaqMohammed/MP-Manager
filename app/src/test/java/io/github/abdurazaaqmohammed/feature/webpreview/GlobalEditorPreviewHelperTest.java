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

import io.github.abdurazaaqmohammed.feature.webpreview.detector.WebProjectDetector;
import io.github.abdurazaaqmohammed.feature.webpreview.integration.GlobalEditorPreviewHelper;
import io.github.abdurazaaqmohammed.feature.webpreview.library.WebPreviewLibrary;
import io.github.abdurazaaqmohammed.feature.webpreview.model.DetectionStatus;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProjectType;

public class GlobalEditorPreviewHelperTest {

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    @After
    public void tearDown() {
        WebProjectDetector.clearCache();
    }

    @Test
    public void visibilityAllowsValidHtmlAndHidesUnsupportedFormats() throws Exception {
        File html = temp.newFile("index.html");
        File htm = temp.newFile("page.htm");
        File css = temp.newFile("style.css");
        File js = temp.newFile("app.js");
        File txt = temp.newFile("notes.txt");
        File xml = temp.newFile("layout.xml");
        File binaryHtml = temp.newFile("binary.html");

        writeText(html, "<!doctype html><html><body>Hi</body></html>");
        writeText(htm, "<h1>Page</h1>");
        writeText(css, "body { margin: 0; }");
        writeText(js, "console.log(1);");
        writeText(txt, "plain text");
        writeText(xml, "<LinearLayout/>");
        try (FileOutputStream fos = new FileOutputStream(binaryHtml)) {
            fos.write(new byte[]{0x00, 0x01, 0x02, 0x03});
        }

        assertTrue(GlobalEditorPreviewHelper.isTabPreviewEligibleSync(
                "index.html", html, false, true, "<h1>Hi</h1>", false, false, false));
        assertTrue(GlobalEditorPreviewHelper.isTabPreviewEligibleSync(
                "page.htm", htm, false, true, "<h1>Page</h1>", false, false, false));
        assertTrue(GlobalEditorPreviewHelper.isTabPreviewEligibleSync(
                "index.html (root)", html, false, true, "<h1>Root</h1>", false, false, false));

        assertFalse(GlobalEditorPreviewHelper.isTabPreviewEligibleSync(
                "style.css", css, false, true, "body{}", false, false, false));
        assertFalse(GlobalEditorPreviewHelper.isTabPreviewEligibleSync(
                "app.js", js, false, true, "console.log(1);", false, false, false));
        assertFalse(GlobalEditorPreviewHelper.isTabPreviewEligibleSync(
                "notes.txt", txt, false, true, "plain", false, false, false));
        assertFalse(GlobalEditorPreviewHelper.isTabPreviewEligibleSync(
                "layout.xml", xml, false, true, "<LinearLayout/>", false, false, false));
        assertFalse(GlobalEditorPreviewHelper.isTabPreviewEligibleSync(
                "AndroidManifest.xml", xml, false, true, "<manifest/>", true, false, false));
        assertFalse(GlobalEditorPreviewHelper.isTabPreviewEligibleSync(
                "binary.xml", xml, false, true, "<x/>", false, true, false));
        assertFalse(GlobalEditorPreviewHelper.isTabPreviewEligibleSync(
                "index.html", html, false, false, null, false, false, true));
        assertFalse(GlobalEditorPreviewHelper.isTabPreviewEligibleSync(
                "binary.html", binaryHtml, false, true, "ok", false, false, false));
    }

    @Test
    public void resolvesEnclosingWebProjectFromLibraryAndCachedDetector() throws Exception {
        File siteRoot = temp.newFolder("WebApp");
        File pagesDir = new File(siteRoot, "pages");
        assertTrue(pagesDir.mkdirs());
        File indexHtml = new File(siteRoot, "index.html");
        File nestedHtml = new File(pagesDir, "about.html");
        writeText(indexHtml, "<h1>Index</h1>");
        writeText(nestedHtml, "<h1>About</h1>");

        // Case A: cached in WebProjectDetector (even before added to WebPreviewLibrary)
        assertTrue(WebProjectDetector.detectSync(siteRoot).isPreviewable());
        File libFile = temp.newFile("library.json");
        WebPreviewLibrary lib = new WebPreviewLibrary(libFile);

        GlobalEditorPreviewHelper.PreviewLaunchSpec cachedSpec =
                GlobalEditorPreviewHelper.resolveFromEnclosingFolderProject(lib, nestedHtml);
        assertNotNull(cachedSpec);
        assertEquals(WebProjectType.FOLDER, cachedSpec.project.type);
        assertEquals(siteRoot.getAbsolutePath(), cachedSpec.project.originalPath);
        assertEquals("pages/about.html", cachedSpec.entryRelativePath);
        assertTrue(cachedSpec.project.availableEntries.contains("pages/about.html"));

        // Case B: already saved in WebPreviewLibrary (reuses existing project + passes relative entry)
        WebProject stored = new WebProject("proj-1", "WebApp", WebProjectType.FOLDER, siteRoot.getAbsolutePath());
        stored.detectionStatus = DetectionStatus.SUPPORTED;
        stored.entryPointRelativePath = "index.html";
        lib.addOrUpdate(stored);

        GlobalEditorPreviewHelper.PreviewLaunchSpec libSpec =
                GlobalEditorPreviewHelper.resolveFromEnclosingFolderProject(lib, nestedHtml);
        assertNotNull(libSpec);
        assertEquals("proj-1", libSpec.project.id);
        assertEquals("pages/about.html", libSpec.entryRelativePath);

        // Outside file resolves to null for enclosing folder project
        File standalone = temp.newFile("standalone.html");
        writeText(standalone, "<h1>Standalone</h1>");
        assertNull(GlobalEditorPreviewHelper.resolveFromEnclosingFolderProject(lib, standalone));
    }

    private static void writeText(File f, String content) throws Exception {
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(content.getBytes(StandardCharsets.UTF_8));
        }
    }
}

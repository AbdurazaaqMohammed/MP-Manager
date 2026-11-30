package io.github.abdurazaaqmohammed.feature.webpreview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import io.github.abdurazaaqmohammed.feature.webpreview.library.WebPreviewLibrary;
import io.github.abdurazaaqmohammed.feature.webpreview.model.DetectionStatus;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProjectType;

public class WebPreviewLibraryTest {

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void persistsRenamesSwitchesEntryAndPreservesOriginalsOnRemove() throws Exception {
        File store = temp.newFile("library.json");
        File originalSite = temp.newFolder("user_site");
        File indexHtml = new File(originalSite, "index.html");
        try (FileOutputStream fos = new FileOutputStream(indexHtml)) {
            fos.write("<h1>Original</h1>".getBytes(StandardCharsets.UTF_8));
        }
        File workspaceCache = temp.newFolder("cache_ws");
        File cachedFile = new File(workspaceCache, "index.html");
        try (FileOutputStream fos = new FileOutputStream(cachedFile)) {
            fos.write("<h1>Cached</h1>".getBytes(StandardCharsets.UTF_8));
        }

        WebPreviewLibrary lib = new WebPreviewLibrary(store);

        WebProject p = new WebProject();
        p.id = "proj-1";
        p.displayName = "My Portfolio";
        p.type = WebProjectType.FOLDER;
        p.originalPath = originalSite.getAbsolutePath();
        p.workspaceCachePath = workspaceCache.getAbsolutePath();
        p.entryPointRelativePath = "index.html";
        p.detectionStatus = DetectionStatus.SUPPORTED;
        p.importTimestamp = 1000L;

        lib.addOrUpdate(p);
        lib.markPreviewed("proj-1");
        lib.rename("proj-1", "Renamed Site");
        lib.setEntryPoint("proj-1", "about.html");

        // Reload fresh instance from disk to verify JSON persistence
        WebPreviewLibrary reloaded = new WebPreviewLibrary(store);
        List<WebProject> found = reloaded.search("renamed");
        assertEquals(1, found.size());
        assertEquals("Renamed Site", found.get(0).displayName);
        assertEquals("about.html", found.get(0).entryPointRelativePath);
        assertEquals(1, reloaded.getRecentProjects().size());

        assertTrue(reloaded.remove("proj-1"));
        assertTrue(reloaded.getAllProjects().isEmpty());
        // Temp workspace cache is cleaned up, but user's original directory and files are preserved!
        assertFalse(workspaceCache.exists());
        assertTrue(originalSite.exists());
        assertTrue(indexHtml.exists());
    }
}

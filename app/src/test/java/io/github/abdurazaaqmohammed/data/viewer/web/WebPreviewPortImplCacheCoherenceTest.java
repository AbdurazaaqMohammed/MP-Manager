package io.github.abdurazaaqmohammed.data.viewer.web;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.viewer.web.WebProject;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProjectType;
import io.github.abdurazaaqmohammed.feature.webpreview.library.WebPreviewLibrary;
import io.github.abdurazaaqmohammed.feature.webpreview.library.WebPreviewLibraryPortAdapter;

/** Guards WebPreviewPortImpl against stale instance-level library caches overwriting cross-instance writes. */
public class WebPreviewPortImplCacheCoherenceTest {

    @Rule
    public final TemporaryFolder temp = new TemporaryFolder();

    private static WebProject project(String id, String name, File sourceDir) {
        WebProject p = new WebProject(id, name, WebProjectType.HTML_FILE,
                new File(sourceDir, id + ".html").getAbsolutePath());
        p.importTimestamp = 1000L;
        return p;
    }

    @Test
    public void stalePortWriteDoesNotWipeProjectsPersistedByAnotherPortInstance() throws Exception {
        File store = new File(temp.getRoot(), "web_preview_library.json");
        WebPreviewPortImpl portA = new WebPreviewPortImpl(new WebPreviewLibraryPortAdapter(store));
        WebPreviewPortImpl portB = new WebPreviewPortImpl(new WebPreviewLibraryPortAdapter(store));

        portA.addOrUpdateProject(project("p-a", "Project A", temp.getRoot()));
        // Warm portA's internal handle before portB writes.
        assertEquals(1, portA.getAllProjects().size());

        portB.addOrUpdateProject(project("p-b", "Project B", temp.getRoot()));

        // A write through portA must merge onto latest persisted state, not overwrite from a stale cache.
        portA.markProjectPreviewed("p-a");
        portA.renameProject("p-a", "Project A renamed");

        List<io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject> persisted =
                new WebPreviewLibrary(store).getAllProjects();
        assertEquals("Both projects must remain in the persisted library", 2, persisted.size());
        assertTrue(new WebPreviewLibrary(store).findById("p-b") != null);
        assertEquals("Project A renamed", new WebPreviewLibrary(store).findById("p-a").displayName);
    }

    @Test
    public void cachedPortReadsObserveExternalLibraryUpdates() throws Exception {
        File store = new File(temp.getRoot(), "web_preview_library.json");
        WebPreviewPortImpl portA = new WebPreviewPortImpl(new WebPreviewLibraryPortAdapter(store));
        assertTrue(portA.getAllProjects().isEmpty());

        WebPreviewPortImpl portB = new WebPreviewPortImpl(new WebPreviewLibraryPortAdapter(store));
        portB.addOrUpdateProject(project("p-ext", "External", temp.getRoot()));

        List<WebProject> seenByA = portA.getAllProjects();
        assertEquals(1, seenByA.size());
        assertEquals("p-ext", seenByA.get(0).id);
        assertTrue(portA.findProjectById("p-ext") != null);
    }
}

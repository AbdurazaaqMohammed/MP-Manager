package io.github.abdurazaaqmohammed.feature.webpreview.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

import io.github.abdurazaaqmohammed.domain.viewer.web.DetectionStatus;
import io.github.abdurazaaqmohammed.domain.viewer.web.HtmlEntryPoint;
import io.github.abdurazaaqmohammed.domain.viewer.web.ProjectStructureReport;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProjectType;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProject;

public class WebPreviewModelMapperTest {

    @Test
    public void projectRoundTripPreservesFieldsAndCopiesLists() {
        WebProject src = project();
        src.availableEntries = new ArrayList<>(List.of("index.html", "about.html"));

        WebProject restored = WebPreviewModelMapper.toDomainProject(
                WebPreviewModelMapper.toFeatureProject(src));

        assertEquals(src.id, restored.id);
        assertEquals(src.displayName, restored.displayName);
        assertEquals(src.type, restored.type);
        assertEquals(src.detectionStatus, restored.detectionStatus);
        assertEquals(src.availableEntries, restored.availableEntries);
        assertNotSame(src.availableEntries, restored.availableEntries);
        restored.availableEntries.add("extra.html");
        assertEquals(2, src.availableEntries.size());
    }

    @Test
    public void reportRoundTripMapsEntriesAndCounts() {
        ProjectStructureReport src = new ProjectStructureReport();
        src.status = DetectionStatus.SUPPORTED;
        src.type = WebProjectType.FOLDER;
        src.rootPath = "/tmp/web";
        src.selectedEntry = "index.html";
        src.htmlCount = 2;
        src.jsCount = 3;
        src.entryPoints = new ArrayList<>(List.of(
                new HtmlEntryPoint("index.html", "Home", 10, true)));

        ProjectStructureReport restored = WebPreviewModelMapper.toDomainReport(
                WebPreviewModelMapper.toFeatureReport(src));

        assertEquals(src.status, restored.status);
        assertEquals(src.type, restored.type);
        assertEquals(src.rootPath, restored.rootPath);
        assertEquals(src.selectedEntry, restored.selectedEntry);
        assertEquals(src.htmlCount, restored.htmlCount);
        assertEquals(src.jsCount, restored.jsCount);
        assertEquals(1, restored.entryPoints.size());
        assertEquals("index.html", restored.entryPoints.get(0).relativePath);
        assertEquals("Home", restored.entryPoints.get(0).displayName);
        assertEquals(10, restored.entryPoints.get(0).priorityScore);
        assertTrue(restored.entryPoints.get(0).isIndex);
    }

    @Test
    public void nullsAndFeatureListsAreHandledConsistently() {
        assertNull(WebPreviewModelMapper.toFeatureProject(null));
        assertNull(WebPreviewModelMapper.toDomainProject(null));
        assertNull(WebPreviewModelMapper.toFeatureReport(null));
        assertNull(WebPreviewModelMapper.toDomainReport(null));
        assertTrue(WebPreviewModelMapper.toFeatureProjects(null).isEmpty());
        assertEquals(1, WebPreviewModelMapper.toFeatureProjects(
                Arrays.asList(null, project())).size());
    }

    private static WebProject project() {
        WebProject p = new WebProject();
        p.id = "p1";
        p.displayName = "Demo";
        p.type = WebProjectType.HTML_FILE;
        p.detectionStatus = DetectionStatus.PARTIALLY_SUPPORTED;
        p.originalPath = "/tmp/demo/index.html";
        p.availableEntries = new java.util.ArrayList<>();
        return p;
    }
}

package io.github.abdurazaaqmohammed.feature.webpreview;

import org.junit.Test;

import java.io.File;

import io.github.abdurazaaqmohammed.feature.webpreview.livecoding.WorkspaceStateManager;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProjectType;

import static org.junit.Assert.*;

public class WorkspaceStateManagerTest {

    @Test
    public void tracksDirtyBuffersAcrossTabsAndPreservesUntilSaved() {
        WorkspaceStateManager mgr = new WorkspaceStateManager();
        WebProject p = new WebProject("id1", "Demo", WebProjectType.FOLDER, "/tmp");
        mgr.resetForProject(p, new File("/tmp") {
            @Override public boolean isDirectory() { return true; }
            @Override public boolean canWrite() { return true; }
        });

        mgr.openTab("index.html", "<h1>Hi</h1>", true);
        mgr.openTab("style.css", "body{}", false);

        assertEquals("index.html", mgr.getActiveFilePath());
        assertFalse(mgr.hasUnsavedChanges());

        mgr.updateBufferContent("index.html", "<h1>Edited</h1>");
        assertTrue(mgr.hasUnsavedChanges());
        assertEquals(1, mgr.getUnsavedCount());

        // Switching tabs preserves edited buffer & cursor
        mgr.updateCursor("index.html", 3, 5);
        mgr.setActiveFilePath("style.css");
        assertEquals("style.css", mgr.getActiveFilePath());
        assertEquals("<h1>Edited</h1>", mgr.getBuffer("index.html").content);
        assertEquals(3, mgr.getBuffer("index.html").cursorLine);

        // Panel mode transitions reset immersive when exiting preview expansion
        mgr.setPanelMode(WorkspaceStateManager.PanelMode.PREVIEW_EXPANDED);
        mgr.setImmersivePreview(true);
        assertTrue(mgr.isImmersivePreview());
        mgr.setPanelMode(WorkspaceStateManager.PanelMode.SPLIT);
        assertFalse(mgr.isImmersivePreview());

        // Saving clears dirty flag
        mgr.markSaved("index.html", "<h1>Edited</h1>");
        assertFalse(mgr.hasUnsavedChanges());
    }

    @Test
    public void clampsSplitRatioAndSafelyDetectsLanguages() {
        WorkspaceStateManager mgr = new WorkspaceStateManager();
        mgr.setSplitRatio(0.99f);
        assertEquals(0.78f, mgr.getSplitRatio(), 0.001f);
        mgr.setSplitRatio(0.05f);
        assertEquals(0.22f, mgr.getSplitRatio(), 0.001f);

        assertEquals(WorkspaceStateManager.LangType.HTML, WorkspaceStateManager.detectLanguage("pages/about.html"));
        assertEquals(WorkspaceStateManager.LangType.CSS, WorkspaceStateManager.detectLanguage("css/main.css"));
        assertEquals(WorkspaceStateManager.LangType.JS, WorkspaceStateManager.detectLanguage("app.mjs"));
        assertEquals(WorkspaceStateManager.LangType.JSON, WorkspaceStateManager.detectLanguage("manifest.json"));
        assertEquals(WorkspaceStateManager.LangType.SVG, WorkspaceStateManager.detectLanguage("logo.svg"));
    }

    @Test
    public void preservesFullSelectionAndScrollOffsetsAcrossTabs() {
        WorkspaceStateManager mgr = new WorkspaceStateManager();
        mgr.openTab("index.html", "<html>\n<body>\n<p>hi</p>\n</body>\n</html>", true);
        mgr.openTab("app.js", "console.log(1);", false);

        assertFalse(mgr.getBuffer("index.html").hasSavedViewportState);
        mgr.updateViewportState("index.html", 2, 1, 2, 8, 44, 190);
        mgr.setActiveFilePath("app.js");

        WorkspaceStateManager.FileBufferState html = mgr.getBuffer("index.html");
        assertTrue(html.hasSavedViewportState);
        assertEquals(2, html.cursorLine);
        assertEquals(1, html.cursorColumn);
        assertEquals(2, html.cursorRightLine);
        assertEquals(8, html.cursorRightColumn);
        assertEquals(44, html.scrollX);
        assertEquals(190, html.scrollY);
    }

    @Test
    public void computesKeyboardAwareSplitKeepingAtLeastFourToFiveCodeLinesVisible() {
        float density = 3.0f;
        int dividerH = Math.round(22 * density);
        int chromePx = Math.round(138 * density);
        int lineH = Math.round(19 * density);
        float minPreviewContent = 92f * density;
        float minPreviewHeader = 42f * density;

        // Standard portrait phone with keyboard open (~460dp workspace left)
        int standardWsH = Math.round(460 * density);
        float stdRatio = io.github.abdurazaaqmohammed.feature.webpreview.livecoding.WorkspacePanelController
                .computeKeyboardAwareSplitRatio(standardWsH, dividerH, chromePx, lineH, 0.50f, minPreviewContent, minPreviewHeader);
        int stdFlex = standardWsH - dividerH;
        float stdEditorPx = stdFlex * (1f - stdRatio);
        assertTrue("Standard phone should keep >= 5 lines visible", (stdEditorPx - chromePx) / lineH >= 5.0f);
        assertTrue("Standard phone should keep balanced preview height", stdFlex * stdRatio >= 160f * density);

        // Tight screen (~285dp workspace left): shrinks preview so editor still keeps >= 4 lines
        int tightWsH = Math.round(285 * density);
        float tightRatio = io.github.abdurazaaqmohammed.feature.webpreview.livecoding.WorkspacePanelController
                .computeKeyboardAwareSplitRatio(tightWsH, dividerH, chromePx, lineH, 0.50f, minPreviewContent, minPreviewHeader);
        int tightFlex = tightWsH - dividerH;
        float tightEditorPx = tightFlex * (1f - tightRatio);
        assertTrue("Tight phone should still preserve >= 4 lines visible", (tightEditorPx - chromePx) / lineH >= 4.0f);

        // Ultra-cramped landscape screen (~180dp left): collapses preview temporarily for editor
        int tinyWsH = Math.round(180 * density);
        float tinyRatio = io.github.abdurazaaqmohammed.feature.webpreview.livecoding.WorkspacePanelController
                .computeKeyboardAwareSplitRatio(tinyWsH, dividerH, chromePx, lineH, 0.50f, minPreviewContent, minPreviewHeader);
        assertEquals(0f, tinyRatio, 0.001f);
    }

    @Test
    public void avoidsDoublePaddingWhenAncestorAlreadyAppliedImeOrSystemInsets() {
        assertEquals(0, io.github.abdurazaaqmohammed.feature.webpreview.livecoding.WorkspacePanelController
                .computeRemainingInsetPadding(890, 890));
        assertEquals(890, io.github.abdurazaaqmohammed.feature.webpreview.livecoding.WorkspacePanelController
                .computeRemainingInsetPadding(890, 0));
        assertEquals(827, io.github.abdurazaaqmohammed.feature.webpreview.livecoding.WorkspacePanelController
                .computeRemainingInsetPadding(890, 63));
        assertEquals(0, io.github.abdurazaaqmohammed.feature.webpreview.livecoding.WorkspacePanelController
                .computeRemainingInsetPadding(63, 120));
    }
}

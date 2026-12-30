package io.github.abdurazaaqmohammed.feature.webpreview;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import io.github.abdurazaaqmohammed.feature.webpreview.engine.WebViewEngine;
import io.github.abdurazaaqmohammed.feature.webpreview.tools.ErudaDevToolsController;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ErudaDevToolsControllerTest {

    @Test
    public void bundledErudaAssetExistsAndExposesGlobalEruda() throws Exception {
        File asset = new File("src/main/assets/eruda/eruda.min.js");
        if (!asset.isFile()) {
            asset = new File("app/src/main/assets/eruda/eruda.min.js");
        }
        assertTrue("Official Eruda bundle must exist in app assets", asset.isFile());
        assertTrue("Official Eruda bundle should not be empty", asset.length() > 100_000L);

        String content = new String(Files.readAllBytes(asset.toPath()), StandardCharsets.UTF_8);
        assertTrue("Bundle should expose eruda UMD export", content.contains("exports.eruda="));
        assertTrue("Bundle should contain built-in DevTools version header", content.contains("eruda v"));
    }

    @Test
    public void erudaEndpointUsesIsolatedVirtualSameOrigin() {
        assertEquals("https://webpreview.mpmanager.local/__mp_eruda/eruda.min.js",
                ErudaDevToolsController.ERUDA_SCRIPT_URL);
        assertEquals("__mp_eruda/eruda.min.js", WebViewEngine.INTERNAL_ERUDA_PATH);
    }

    @Test
    public void hostPlacementAdaptsForDockedAndEditorReplacementModes() {
        String docked = ErudaDevToolsController.buildHostPlacementCss(false, false, 56);
        assertTrue(docked.contains("pointer-events:none"));
        assertTrue(docked.contains("inset:0"));

        String portraitEditor = ErudaDevToolsController.buildHostPlacementCss(true, false, 0f, 48.5f);
        assertTrue(portraitEditor.contains("top:48.50%"));
        assertTrue(portraitEditor.contains("bottom:0"));
        assertTrue(portraitEditor.contains("pointer-events:auto"));
        assertFalse("Portrait inline host must not cover top Live Preview", portraitEditor.contains("top:0"));

        String tabletEditor = ErudaDevToolsController.buildHostPlacementCss(true, true, 44.0f, 8.25f);
        assertTrue(tabletEditor.contains("left:44.00%"));
        assertTrue(tabletEditor.contains("right:0"));
        assertTrue(tabletEditor.contains("top:8.25%"));
        assertTrue(tabletEditor.contains("bottom:0"));
    }

    @Test
    public void ensureAndShowJsUsesOfficialInitAndSuppressesFloatingEntryButton() {
        String js = ErudaDevToolsController.buildEnsureAndShowJs(
                ErudaDevToolsController.ERUDA_SCRIPT_URL,
                true,
                false,
                56,
                true,
                3);

        assertTrue(js.contains("window.eruda.init("));
        assertTrue(js.contains("container:hm.m"));
        assertTrue(js.contains("__chobitsu-hide__"));
        assertTrue(js.contains("useShadowDom:true"));
        assertTrue(js.contains("inline:INLINE"));
        assertTrue(js.contains(".eruda-container{position:absolute!important"));
        assertTrue(js.contains("theme:'Dark'") || js.contains("var THEME='Dark'"));
        assertTrue(js.contains("entryBtn"));
        assertTrue(js.contains(".eruda-entry-btn,.eruda-dev-tools .eruda-resizer{display:none!important"));
        assertTrue(js.contains("window.__mpErudaLoading"));
        assertTrue(js.contains("!window.eruda._isInit"));
        assertFalse("Must never inject remote CDN URL", js.contains("cdn.jsdelivr.net"));
        assertFalse("Must not reload the page", js.contains("location.reload"));
    }

    @Test
    public void hideJsTogglesVisibilityWithoutReloadingPage() {
        String inlineHide = ErudaDevToolsController.buildHideJs(true);
        assertTrue(inlineHide.contains("style.display='none'"));
        assertTrue(inlineHide.contains("window.eruda.hide()"));
        assertFalse(inlineHide.contains("location.reload"));

        String dockedHide = ErudaDevToolsController.buildHideJs(false);
        assertTrue(dockedHide.contains("window.eruda.hide()"));
        assertFalse(dockedHide.contains("location.reload"));
    }

    @Test
    public void clampsPanelPercentSafely() {
        assertEquals(40, ErudaDevToolsController.clampPanelPercent(10));
        assertEquals(58, ErudaDevToolsController.clampPanelPercent(58));
        assertEquals(75, ErudaDevToolsController.clampPanelPercent(99));
    }
}

package io.github.abdurazaaqmohammed.feature.webpreview;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.viewer.web.CodePreviewMapping;
import io.github.abdurazaaqmohammed.domain.viewer.web.CssCursorMapper;
import io.github.abdurazaaqmohammed.domain.viewer.web.HtmlCursorMapper;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class CodePreviewMapperTest {

    private static final String SAMPLE_HTML = String.join("\n",
            "<!DOCTYPE html>",
            "<html>",
            "<head>",
            "  <style>",
            "    .hero .cta:hover { background: #7C3AED; }",
            "    .card { padding: 12px; }",
            "  </style>",
            "</head>",
            "<body>",
            "  <div class=\"hero\">",
            "    <h1>Title</h1>",
            "    <button id=\"startBtn\" class=\"btn primary\">Start Now</button>",
            "    <button class=\"btn outline\">More</button>",
            "  </div>",
            "  <script>",
            "    const btn = document.getElementById('startBtn');",
            "    function helperLogic(x) {",
            "      return x * 2;",
            "    }",
            "  </script>",
            "</body>",
            "</html>"
    );

    @Test
    public void mapsHtmlElementWithIdToUniqueIdSelector() {
        CodePreviewMapping.MappingResult res =
                CodePreviewMapping.mapCursorToPreview("index.html", SAMPLE_HTML, 12, 12);
        assertTrue(res.visualMappable);
        assertFalse(res.matchMultiple);
        assertEquals("#startBtn", res.cssSelector);
        assertEquals("<button#startBtn>", res.displayLabel);
    }

    @Test
    public void mapsHtmlSiblingWithoutIdUsingStructuralNthOfType() {
        CodePreviewMapping.MappingResult res =
                CodePreviewMapping.mapCursorToPreview("index.html", SAMPLE_HTML, 13, 10);
        assertTrue(res.visualMappable);
        assertTrue(res.cssSelector.contains("button:nth-of-type(2)"));
        assertEquals("<button>", res.displayLabel);
    }

    @Test
    public void mapsInlineStyleBlockInHtmlAsCssSelector() {
        CodePreviewMapping.MappingResult res =
                CodePreviewMapping.mapCursorToPreview("index.html", SAMPLE_HTML, 5, 25);
        assertTrue(res.visualMappable);
        assertTrue(res.matchMultiple);
        assertEquals(".hero .cta", res.cssSelector);
        assertEquals(CodePreviewMapping.SourceKind.CSS, res.sourceKind);
    }

    @Test
    public void mapsCssMediaRuleAndStripsDynamicPseudos() {
        String css = "@media (min-width: 600px) {\n  .nav > a:focus, .btn::before {\n    color: white;\n  }\n}";
        CodePreviewMapping.MappingResult res =
                CodePreviewMapping.mapCursorToPreview("styles/app.css", css, 3, 6);
        assertTrue(res.visualMappable);
        assertTrue(res.matchMultiple);
        assertEquals(".nav > a, .btn", res.cssSelector);
    }

    @Test
    public void mapsJsExplicitDomQueryAndGivesHonestFallbackWhenNonVisual() {
        CodePreviewMapping.MappingResult domRes =
                CodePreviewMapping.mapCursorToPreview("index.html", SAMPLE_HTML, 16, 15);
        assertTrue(domRes.visualMappable);
        assertEquals("#startBtn", domRes.cssSelector);

        CodePreviewMapping.MappingResult pureLogic =
                CodePreviewMapping.mapCursorToPreview("index.html", SAMPLE_HTML, 18, 10);
        assertFalse(pureLogic.visualMappable);
        assertEquals(CodePreviewMapping.SourceKind.JS, pureLogic.sourceKind);
        assertEquals(18, pureLogic.sourceLine1Based);
        assertEquals("helperLogic()", pureLogic.displayLabel);
    }

    @Test
    public void detectsInlineStyleOnlyEditsSafely() {
        String updated = SAMPLE_HTML.replace("padding: 12px;", "padding: 24px;");
        List<String> styles = HtmlCursorMapper.extractInlineStylesIfOnlyStyleContentChanged(SAMPLE_HTML, updated);
        assertNotNull(styles);
        assertEquals(1, styles.size());
        assertTrue(styles.get(0).contains("padding: 24px;"));

        String htmlTagChange = SAMPLE_HTML.replace("<h1>Title</h1>", "<h1>New</h1>");
        assertNull(HtmlCursorMapper.extractInlineStylesIfOnlyStyleContentChanged(SAMPLE_HTML, htmlTagChange));
    }

    @Test
    public void reversesPreviewElementTargetBackToExactHtmlLine() {
        CodePreviewMapping.HtmlElementTarget target = new CodePreviewMapping.HtmlElementTarget(
                "button",
                "",
                "btn outline",
                "More",
                Arrays.asList("body:1", "div:1", "button:2")
        );
        CodePreviewMapping.SourceLocation loc = HtmlCursorMapper.findHtmlSourceLocation(SAMPLE_HTML, target);
        assertNotNull(loc);
        assertEquals(13, loc.line1Based);
        assertEquals("button", loc.tagName);
    }

    @Test
    public void mapsEmptyOrNullContentToUnmapped() {
        CodePreviewMapping.MappingResult emptyRes =
                CodePreviewMapping.mapCursorToPreview("index.html", "", 1, 0);
        assertFalse(emptyRes.visualMappable);
        assertEquals(CodePreviewMapping.SourceKind.OTHER, emptyRes.sourceKind);
        assertEquals(1, emptyRes.sourceLine1Based);

        CodePreviewMapping.MappingResult nullRes =
                CodePreviewMapping.mapCursorToPreview("index.html", null, 1, 0);
        assertFalse(nullRes.visualMappable);
        assertEquals(CodePreviewMapping.SourceKind.OTHER, nullRes.sourceKind);
        assertEquals(1, nullRes.sourceLine1Based);
    }

    @Test
    public void computesOffsetForLineColumn() {
        int line13Start = SAMPLE_HTML.indexOf("    <button class=\"btn outline\">");
        assertEquals(line13Start + 2, CodePreviewMapping.lineColumnToOffset(SAMPLE_HTML, 13, 2));
    }

    @Test
    public void stripsDynamicPseudosAndKeepsValidParts() {
        assertEquals(".nav > a, .btn", CssCursorMapper.cleanCssSelectorList(".nav > a:focus, .btn::before"));
    }
}

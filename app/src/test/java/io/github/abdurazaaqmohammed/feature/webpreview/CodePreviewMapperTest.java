package io.github.abdurazaaqmohammed.feature.webpreview;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import io.github.abdurazaaqmohammed.feature.webpreview.livecoding.CodePreviewMapper;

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
        CodePreviewMapper.MappingResult res =
                CodePreviewMapper.mapCursorToPreview("index.html", SAMPLE_HTML, 12, 12);
        assertTrue(res.visualMappable);
        assertFalse(res.matchMultiple);
        assertEquals("#startBtn", res.cssSelector);
        assertEquals("<button#startBtn>", res.displayLabel);
    }

    @Test
    public void mapsHtmlSiblingWithoutIdUsingStructuralNthOfType() {
        CodePreviewMapper.MappingResult res =
                CodePreviewMapper.mapCursorToPreview("index.html", SAMPLE_HTML, 13, 10);
        assertTrue(res.visualMappable);
        assertTrue(res.cssSelector.contains("button:nth-of-type(2)"));
        assertEquals("<button>", res.displayLabel);
    }

    @Test
    public void mapsInlineStyleBlockInHtmlAsCssSelector() {
        CodePreviewMapper.MappingResult res =
                CodePreviewMapper.mapCursorToPreview("index.html", SAMPLE_HTML, 5, 25);
        assertTrue(res.visualMappable);
        assertTrue(res.matchMultiple);
        assertEquals(".hero .cta", res.cssSelector);
        assertEquals(CodePreviewMapper.SourceKind.CSS, res.sourceKind);
    }

    @Test
    public void mapsCssMediaRuleAndStripsDynamicPseudos() {
        String css = "@media (min-width: 600px) {\n  .nav > a:focus, .btn::before {\n    color: white;\n  }\n}";
        CodePreviewMapper.MappingResult res =
                CodePreviewMapper.mapCursorToPreview("styles/app.css", css, 3, 6);
        assertTrue(res.visualMappable);
        assertTrue(res.matchMultiple);
        assertEquals(".nav > a, .btn", res.cssSelector);
    }

    @Test
    public void mapsJsExplicitDomQueryAndGivesHonestFallbackWhenNonVisual() {
        CodePreviewMapper.MappingResult domRes =
                CodePreviewMapper.mapCursorToPreview("index.html", SAMPLE_HTML, 16, 15);
        assertTrue(domRes.visualMappable);
        assertEquals("#startBtn", domRes.cssSelector);

        CodePreviewMapper.MappingResult pureLogic =
                CodePreviewMapper.mapCursorToPreview("index.html", SAMPLE_HTML, 18, 10);
        assertFalse(pureLogic.visualMappable);
        assertEquals(CodePreviewMapper.SourceKind.JS, pureLogic.sourceKind);
        assertEquals(18, pureLogic.sourceLine1Based);
        assertEquals("helperLogic()", pureLogic.displayLabel);
    }

    @Test
    public void detectsInlineStyleOnlyEditsSafely() {
        String updated = SAMPLE_HTML.replace("padding: 12px;", "padding: 24px;");
        List<String> styles = CodePreviewMapper.extractInlineStylesIfOnlyStyleContentChanged(SAMPLE_HTML, updated);
        assertNotNull(styles);
        assertEquals(1, styles.size());
        assertTrue(styles.get(0).contains("padding: 24px;"));

        String htmlTagChange = SAMPLE_HTML.replace("<h1>Title</h1>", "<h1>New</h1>");
        assertNull(CodePreviewMapper.extractInlineStylesIfOnlyStyleContentChanged(SAMPLE_HTML, htmlTagChange));
    }

    @Test
    public void reversesPreviewElementTargetBackToExactHtmlLine() {
        CodePreviewMapper.HtmlElementTarget target = new CodePreviewMapper.HtmlElementTarget(
                "button",
                "",
                "btn outline",
                "More",
                Arrays.asList("body:1", "div:1", "button:2")
        );
        CodePreviewMapper.SourceLocation loc = CodePreviewMapper.findHtmlSourceLocation(SAMPLE_HTML, target);
        assertNotNull(loc);
        assertEquals(13, loc.line1Based);
        assertEquals("button", loc.tagName);
    }
}

package io.github.abdurazaaqmohammed.util.text;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.util.text.MarkdownHtmlRenderer;

public class MarkdownHtmlRendererTest {

    @Test
    public void detectsAllMarkdownExtensionsCaseInsensitively() {
        assertTrue(MarkdownHtmlRenderer.isMarkdownName("README.md"));
        assertTrue(MarkdownHtmlRenderer.isMarkdownName("README.MD"));
        assertTrue(MarkdownHtmlRenderer.isMarkdownName("guide.markdown"));
        assertTrue(MarkdownHtmlRenderer.isMarkdownName("NOTES.MarkDown"));
        assertTrue(MarkdownHtmlRenderer.isMarkdownName("doc.mdown"));
        assertTrue(MarkdownHtmlRenderer.isMarkdownName("doc.MKD"));
        assertTrue(MarkdownHtmlRenderer.isMarkdownName("doc.mkdn"));
        assertTrue(MarkdownHtmlRenderer.isMarkdownName("doc.mdwn"));
        assertTrue(MarkdownHtmlRenderer.isMarkdownName("README.md (root)"));

        assertFalse(MarkdownHtmlRenderer.isMarkdownName(null));
        assertFalse(MarkdownHtmlRenderer.isMarkdownName(""));
        assertFalse(MarkdownHtmlRenderer.isMarkdownName("notes.txt"));
        assertFalse(MarkdownHtmlRenderer.isMarkdownName("README.md.bak"));
    }

    @Test
    public void rendersHeadingsTablesAlignmentAndHtmlSubset() {
        String md = "## Device specifications\n\n"
                + "Codenamed _\"beryl\"_ and `vendor_boot` stays literal.\n\n"
                + "| Feature | Status | Notes |\n"
                + "| ------: | :----: | :---- |\n"
                + "| Touch | ✅ | **Working** |\n\n"
                + "<table><tr><td><img src=\"https://example.com/a.jpg\" width=\"300\"/></td></tr></table>\n\n"
                + "Available at (https://github.com/example/repo)\n\n"
                + "<h2 align=\"center\">Credits</h2>\n"
                + "<p align=\"center\"><i>Thanks</i><br><sub>All</sub></p>\n";
        String html = MarkdownHtmlRenderer.renderDocument(md, "README.md", true);
        assertTrue(html.contains("<h2>Device specifications</h2>"));
        assertTrue(html.contains("<em>&quot;beryl&quot;</em>"));
        assertTrue(html.contains("<code>vendor_boot</code>"));
        assertTrue(html.contains("<th style=\"text-align:right\">Feature</th>"));
        assertTrue(html.contains("<th style=\"text-align:center\">Status</th>"));
        assertTrue(html.contains("<th style=\"text-align:left\">Notes</th>"));
        assertTrue(html.contains("<strong>Working</strong>"));
        assertTrue(html.contains("<img src=\"https://example.com/a.jpg\" width=\"300\">"));
        assertTrue(html.contains("<a href=\"https://github.com/example/repo\">https://github.com/example/repo</a>)"));
        assertTrue(html.contains("<h2 align=\"center\">Credits</h2>"));
        assertTrue(html.contains("<p align=\"center\"><i>Thanks</i><br><sub>All</sub></p>"));
    }

    @Test
    public void rendersListsTaskItemsQuotesAndEscapedCode() {
        String md = "> **Note:** Read carefully\n\n"
                + "- [x] Done\n"
                + "- [ ] Todo\n"
                + "  - Nested\n\n"
                + "```xml\n<tag attr=\"1\"/>\n```\n";
        String body = MarkdownHtmlRenderer.renderBody(md);
        assertTrue(body.contains("<blockquote>"));
        assertTrue(body.contains("checked"));
        assertTrue(body.contains("<ul>"));
        assertTrue(body.contains("Nested"));
        assertTrue(body.contains("&lt;tag attr=&quot;1&quot;/&gt;"));
    }

    @Test
    public void stripsScriptsEventHandlersAndUnsafeUrls() {
        String md = "<script>alert(1)</script>\n\n"
                + "<img src=\"https://example.com/x.png\" onerror=\"alert(2)\" style=\"color:red\">\n\n"
                + "[click](javascript:alert(3))\n\n"
                + "<a href=\"javascript:alert(4)\">bad</a>\n\n"
                + "<iframe src=\"https://evil.example\">hidden</iframe>\n";
        String body = MarkdownHtmlRenderer.renderBody(md);
        assertFalse(body.contains("<script"));
        assertFalse(body.contains("alert(1)"));
        assertFalse(body.contains("onerror"));
        assertFalse(body.contains("style=\"color:red\""));
        assertFalse(body.contains("javascript:"));
        assertFalse(body.contains("<iframe"));
        assertFalse(body.contains("hidden"));
        assertTrue(body.contains("<img src=\"https://example.com/x.png\">"));
        assertTrue(body.contains("click"));
        assertTrue(body.contains("<a>bad</a>"));
    }
}

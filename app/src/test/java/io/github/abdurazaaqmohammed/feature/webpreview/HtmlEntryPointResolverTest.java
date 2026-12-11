package io.github.abdurazaaqmohammed.feature.webpreview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.abdurazaaqmohammed.feature.webpreview.detector.HtmlEntryPointResolver;
import io.github.abdurazaaqmohammed.feature.webpreview.model.DetectionStatus;
import io.github.abdurazaaqmohammed.feature.webpreview.model.HtmlEntryPoint;

public class HtmlEntryPointResolverTest {

    @Test
    public void ranksRootIndexHtmlHighestAmongAlternatives() {
        List<HtmlEntryPoint> entries = HtmlEntryPointResolver.findAndRankEntries(Arrays.asList(
                "pages/about.html",
                "sub/index.html",
                "landing.html",
                "index.htm",
                "index.html",
                "css/style.css"
        ));
        assertEquals(5, entries.size());
        assertEquals("index.html", entries.get(0).relativePath);
        assertTrue(entries.get(0).isIndex);
        assertEquals("index.htm", entries.get(1).relativePath);
        assertEquals("landing.html", entries.get(2).relativePath);
        assertEquals("sub/index.html", entries.get(3).relativePath);
        assertEquals("pages/about.html", entries.get(4).relativePath);
    }

    @Test
    public void parsesRelativeHtmlAndCssReferencesIgnoringExternalUrls() {
        String html = "<link rel=\"stylesheet\" href=\"css/app.css?v=2\">"
                + "<script src='js/main.js'></script>"
                + "<img src=\"https://cdn.example.com/logo.png\">"
                + "<img src=\"data:image/png;base64,AAA\">"
                + "<a href=\"#section1\">Jump</a>"
                + "<img src=\"../assets/hero.webp#top\">";

        List<String> refs = HtmlEntryPointResolver.extractLocalHtmlReferences(html);
        assertEquals(Arrays.asList("css/app.css", "js/main.js", "../assets/hero.webp"), refs);

        String css = "body { background: url('../images/bg.jpg'); } @import \"tokens.css\";";
        List<String> cssRefs = HtmlEntryPointResolver.extractLocalCssReferences(css);
        assertEquals(Arrays.asList("../images/bg.jpg", "tokens.css"), cssRefs);
    }

    @Test
    public void ignoresAnchorNavigationWhenCollectingDependencies() {
        String html = "<a class=\"profile\" href=\"/groups/1798157957799769/\">Group</a>"
                + "<a href=\"pages/member.html\">Member</a>"
                + "<link rel=\"stylesheet\" href=\"css/app.css\">"
                + "<script src=\"js/app.js\"></script>"
                + "<img src=\"img/cover.png\">"
                + "<AREA href=\"/groups/1798157957799769/user/100009108654928\">";

        List<String> refs = HtmlEntryPointResolver.extractLocalHtmlReferences(html);
        assertEquals(Arrays.asList("css/app.css", "js/app.js", "img/cover.png"), refs);
    }

    @Test
    public void savedPageWithProfileLinksReportsNoMissingDependencies() {
        String html = "<a href=\"/groups/1798157957799769/\">Group</a>"
                + "<a href=\"/groups/1798157957799769/user/100009108654928/\">A</a>"
                + "<a href=\"/groups/1798157957799769/user/100091570546834/\">B</a>"
                + "<link rel=\"stylesheet\" href=\"css/app.css\">";
        Set<String> files = new HashSet<>(Arrays.asList("dialog.html", "css/app.css"));

        List<String> missing = HtmlEntryPointResolver.findMissingDependencies("dialog.html", html, files, null);

        assertTrue(missing.isEmpty());
        assertEquals(DetectionStatus.SUPPORTED,
                HtmlEntryPointResolver.computeStatus(HtmlEntryPointResolver.findAndRankEntries(List.of("dialog.html")), missing));
    }

    @Test
    public void ignoresRoutesAndSavedPageAssetFoldersWhenCheckingDependencies() {
        String html = "<a href=\"/groups/1798157957799769/\">Group</a>"
                + "<a href=\"/groups/1798157957799769/user/100009108654928/\">Member</a>"
                + "<img src=\"/accounts/avatar\">"
                + "<link rel=\"stylesheet\" href=\"fb_data1_files/style.css\">"
                + "<script src=\"(8)%20ACS%20Physics%20Facebook_files/app.js\"></script>"
                + "<link rel=\"stylesheet\" href=\"css/app.css\">"
                + "<script src=\"js/main.js\"></script>";
        Set<String> files = new HashSet<>(Arrays.asList("dialog.html", "css/app.css"));

        List<String> missing = HtmlEntryPointResolver.findMissingDependencies("dialog.html", html, files, null);

        // Only the real local asset reference inside the archive is verified.
        assertEquals(List.of("js/main.js"), missing);
    }

    @Test
    public void resolvesRelativePathsAndBlocksRootEscape() {
        assertEquals("css/app.css", HtmlEntryPointResolver.resolveRelativeReference("pages/about.html", "../css/app.css"));
        assertEquals("assets/logo.svg", HtmlEntryPointResolver.resolveRelativeReference("index.html", "./assets/logo.svg"));
        assertNull(HtmlEntryPointResolver.resolveRelativeReference("index.html", "../../etc/passwd"));
    }

    @Test
    public void reportsSupportedVsPartiallySupportedOnMissingDependencies() {
        String html = "<link rel=\"stylesheet\" href=\"css/app.css\"><script src=\"js/app.js\"></script>";
        Set<String> completeFiles = new HashSet<>(Arrays.asList("index.html", "css/app.css", "js/app.js"));
        List<String> missingNone = HtmlEntryPointResolver.findMissingDependencies("index.html", html, completeFiles, null);
        assertTrue(missingNone.isEmpty());
        assertEquals(DetectionStatus.SUPPORTED,
                HtmlEntryPointResolver.computeStatus(HtmlEntryPointResolver.findAndRankEntries(List.of("index.html")), missingNone));

        Set<String> partialFiles = new HashSet<>(Arrays.asList("index.html", "css/app.css"));
        List<String> missingJs = HtmlEntryPointResolver.findMissingDependencies("index.html", html, partialFiles, null);
        assertEquals(List.of("js/app.js"), missingJs);
        assertEquals(DetectionStatus.PARTIALLY_SUPPORTED,
                HtmlEntryPointResolver.computeStatus(HtmlEntryPointResolver.findAndRankEntries(List.of("index.html")), missingJs));

        assertFalse(HtmlEntryPointResolver.isHtmlFileName("style.css"));
        assertFalse(HtmlEntryPointResolver.isHtmlFileName("app.js"));
        assertTrue(HtmlEntryPointResolver.isWebSupportingAssetName("style.css"));
        assertTrue(HtmlEntryPointResolver.isWebSupportingAssetName("app.js"));
    }
}

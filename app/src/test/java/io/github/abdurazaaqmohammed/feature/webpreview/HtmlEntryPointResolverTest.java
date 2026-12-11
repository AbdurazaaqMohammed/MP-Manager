package io.github.abdurazaaqmohammed.feature.webpreview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.abdurazaaqmohammed.feature.webpreview.detector.HtmlEntryPointResolver;
import io.github.abdurazaaqmohammed.feature.webpreview.model.DetectionStatus;
import io.github.abdurazaaqmohammed.feature.webpreview.model.HtmlEntryPoint;

public class HtmlEntryPointResolverTest {

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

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
                + "<A title=\"<img> profile\" HREF=/accounts/avatar><img src=\"/accounts/avatar\"></A>"
                + "<link rel=\"stylesheet\" href=\"css/app.css\">"
                + "<script src=\"js/app.js\"></script>"
                + "<img src=\"img/cover.png\">"
                + "<AREA href=\"/groups/1798157957799769/user/100009108654928\">";

        List<String> refs = HtmlEntryPointResolver.extractLocalHtmlReferences(html);
        assertEquals(Arrays.asList("/accounts/avatar", "css/app.css", "js/app.js", "img/cover.png"), refs);
    }

    @Test
    public void ignoresAttributeLikeTextOutsideResourceAttributes() {
        String html = "<!-- <img src=\"comment-only\"> -->"
                + "<script>const template = '<img src=\"script-only\">';</script>"
                + "<style>p::after { content: '<img src=\"style-only\">'; }</style>"
                + "<textarea><img src=\"textarea-only\"></textarea>"
                + "<title><img src=\"title-only\"></title>"
                + "<div data-href=\"custom-route\" title='href=\"tooltip-only\"'></div>"
                + "<img title='src=\"tooltip-image\"' src=\"actual-image\">";

        assertEquals(List.of("actual-image"), HtmlEntryPointResolver.extractLocalHtmlReferences(html));
    }

    @Test
    public void checksResourcesAfterManyQuotedAttributes() {
        StringBuilder html = new StringBuilder("<a");
        for (int i = 0; i < 5000; i++) {
            html.append(" data-field-").append(i).append("=\"<img> profile\"");
        }
        html.append(" href=\"/members/123\"><img src=\"page_files/avatar\"></a>");

        List<String> missing = HtmlEntryPointResolver.findMissingDependencies(
                "index.html", html.toString(), Set.of("index.html"), null);

        assertEquals(List.of("page_files/avatar"), missing);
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
    public void reportsMissingSavedPageAssets() {
        String html = "<a href=\"/groups/1798157957799769/\">Group</a>"
                + "<a href=\"/groups/1798157957799769/user/100009108654928/\">Member</a>"
                + "<script src=\"page_files/app.js\"></script>"
                + "<link rel=\"stylesheet\" href=\"fb_data1_files/style.css\">"
                + "<script src=\"(8)%20ACS%20Physics%20Facebook_files/app.js\"></script>"
                + "<link rel=\"stylesheet\" href=\"css/app.css\">"
                + "<script src=\"js/main.js\"></script>";
        Set<String> files = new HashSet<>(Arrays.asList("dialog.html", "css/app.css"));

        List<String> missing = HtmlEntryPointResolver.findMissingDependencies("dialog.html", html, files, null);

        assertEquals(Arrays.asList("page_files/app.js", "fb_data1_files/style.css",
                "(8) ACS Physics Facebook_files/app.js", "js/main.js"), missing);
        assertEquals(DetectionStatus.PARTIALLY_SUPPORTED,
                HtmlEntryPointResolver.computeStatus(HtmlEntryPointResolver.findAndRankEntries(List.of("dialog.html")), missing));
    }

    @Test
    public void reportsMissingExtensionlessRenderResources() {
        String html = "<a href=\"/accounts/avatar\">Profile</a>"
                + "<AREA HREF=\"/members/123\">"
                + "<img src=\"/accounts/avatar?v=2\">"
                + "<script src=\"/runtime\"></script>"
                + "<link rel=\"stylesheet\" href=\"/theme\">"
                + "<video poster=\"/poster\"><source src=\"/movie\"></video>"
                + "<img data-src=\"/lazy-avatar\">";
        Set<String> files = Set.of("index.html");

        List<String> missing = HtmlEntryPointResolver.findMissingDependencies("index.html", html, files, null);

        assertEquals(Arrays.asList("accounts/avatar", "runtime", "theme", "poster", "movie", "lazy-avatar"), missing);
    }

    @Test
    public void checksEachLocalSrcsetCandidateAndIgnoresExternalCandidates() {
        String html = "<picture><source SRCSET=\"hero-small 320w, hero-large 640w\">"
                + "<img srcset=\"data:image/png;base64,AAAA 1x, https://cdn.example.com/hero 2x, "
                + "//cdn.example.com/hero-3x 3x, hero-retina 4x\" "
                + "data-srcset=\"lazy-small, lazy-large 2x\"></picture>";
        Set<String> files = Set.of("index.html", "hero-small", "lazy-small");

        List<String> missing = HtmlEntryPointResolver.findMissingDependencies("index.html", html, files, null);

        assertEquals(Arrays.asList("hero-large", "hero-retina", "lazy-large"), missing);
    }

    @Test
    public void acceptsAvailableSavedPageAssetsAndExtensionlessResources() {
        String html = "<a href=\"/members/123\">Member</a>"
                + "<script src=\"page_files/app.js\"></script>"
                + "<link rel=\"stylesheet\" href=\"Saved%20Page_files/theme?v=2\">"
                + "<img src=\"page_files/portrait+icon\" srcset=\"page_files/portrait+icon 1x, page_files/portrait-2x 2x\">"
                + "<video poster=\"page_files/poster\"></video>";
        Set<String> files = Set.of("dialog.html", "page_files/app.js", "Saved Page_files/theme",
                "page_files/portrait+icon", "page_files/portrait-2x", "page_files/poster");

        List<String> missing = HtmlEntryPointResolver.findMissingDependencies("dialog.html", html, files, null);

        assertTrue(missing.isEmpty());
        assertEquals(DetectionStatus.SUPPORTED,
                HtmlEntryPointResolver.computeStatus(HtmlEntryPointResolver.findAndRankEntries(List.of("dialog.html")), missing));
    }

    @Test
    public void requiresAnActualSavedAssetFileOnDisk() throws Exception {
        temp.newFolder("Saved Page_files");
        temp.newFile("Saved Page_files/app.js");
        temp.newFolder("Saved Page_files/avatar");
        String html = "<script src=\"Saved%20Page_files/app.js\"></script>"
                + "<img src=\"Saved%20Page_files/avatar\">"
                + "<script src=\"Saved%20Page_files/missing\"></script>";
        File root = temp.getRoot();

        List<String> missing = HtmlEntryPointResolver.findMissingDependencies("dialog.html", html, Set.of("dialog.html"), root);

        assertEquals(Arrays.asList("Saved Page_files/avatar", "Saved Page_files/missing"), missing);
    }

    @Test
    public void reportsRootEscapesRegardlessOfAssetName() {
        String html = "<a href=\"../profile\">Profile</a>"
                + "<script src=\"../page_files/app.js\"></script>"
                + "<img src=\"../avatar\">"
                + "<img src=\"%2e%2e/avatar\">";

        List<String> missing = HtmlEntryPointResolver.findMissingDependencies("index.html", html, Set.of("index.html"), null);

        assertEquals(Arrays.asList("../page_files/app.js", "../avatar", "%2e%2e/avatar"), missing);
    }

    @Test
    public void ignoresExternalAnchorsAndRenderResources() {
        String html = "<a href=\"https://example.com/member\">Member</a>"
                + "<area href=\"mailto:member@example.com\">"
                + "<link rel=\"stylesheet\" href=\"https://cdn.example.com/theme\">"
                + "<script src=\"//cdn.example.com/runtime\"></script>"
                + "<img src=\"http://cdn.example.com/avatar\">"
                + "<video poster=\"https://cdn.example.com/poster\"></video>"
                + "<img srcset=\"https://cdn.example.com/small 1x, //cdn.example.com/large 2x\">";

        assertTrue(HtmlEntryPointResolver.findMissingDependencies("index.html", html, Set.of("index.html"), null).isEmpty());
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

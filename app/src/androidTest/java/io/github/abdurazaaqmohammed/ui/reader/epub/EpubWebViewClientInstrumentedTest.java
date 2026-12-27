package io.github.abdurazaaqmohammed.ui.reader.epub;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.net.Uri;
import android.system.Os;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.feature.epub.EpubBook;
import io.github.abdurazaaqmohammed.feature.epub.EpubFixtures;
import io.github.abdurazaaqmohammed.ui.reader.epub.EpubWebViewClient;

public class EpubWebViewClientInstrumentedTest {
    private File directory;
    private File fixture;
    private EpubBook book;
    private EpubWebViewClient client;
    private final List<String> navigations = new ArrayList<>();

    @Before public void setUp() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        directory = new File(context.getCacheDir(), "epub-boundary-" + System.nanoTime());
        assertTrue(directory.mkdir());
        fixture = EpubFixtures.nestedBook(directory);
        book = EpubBook.open(fixture, directory);
        client = new EpubWebViewClient(() -> book,
                (index, fragment) -> navigations.add(index + ":" + fragment));
    }

    @After public void tearDown() {
        EpubBook.close(book);
        if (fixture != null) fixture.delete();
        if (directory != null) directory.delete();
    }

    @Test public void legacyAndModernNavigationPreserveEncodedNamesAndFragments() throws Exception {
        String second = book.resourceUrl(new File(book.rootDir, book.chapters.get(1))) + "#part%202";
        assertTrue(client.shouldOverrideUrlLoading(null, second));
        assertTrue(client.shouldOverrideUrlLoading(null, new Request(second, true, "GET")));
        assertEquals(List.of("1:part 2", "1:part 2"), navigations);
        File styled = book.prepareChapter(1, "<style>body{color:red}</style>");
        assertTrue(client.shouldOverrideUrlLoading(null, book.resourceUrl(styled) + "#part%202"));
        assertEquals("1:part 2", navigations.get(2));
    }

    @Test @SdkSuppress(minSdkVersion = 23, maxSdkVersion = 23)
    public void api23LegacyNavigationUsesTheSameBoundary() throws Exception {
        String second = book.resourceUrl(new File(book.rootDir, book.chapters.get(1)));
        assertTrue(client.shouldOverrideUrlLoading(null, second + "#part%202"));
        assertTrue(client.shouldOverrideUrlLoading(null, "https://example.org/"));
        assertTrue(client.shouldOverrideUrlLoading(null, "file:///data/local/tmp/outside.html"));
        assertEquals(List.of("1:part 2"), navigations);
    }

    @Test public void relativeStylesImagesAndUtf8MarkupAreServedOnlyInsideTheSession() throws Exception {
        File styled = book.prepareChapter(0, "<style>body{font-size:18px}</style>");
        String url = book.resourceUrl(styled);
        WebResourceResponse markup = client.shouldInterceptRequest(null, url);
        assertEquals(200, markup.getStatusCode());
        assertEquals("text/html", markup.getMimeType());
        String html = text(markup);
        assertTrue(html.contains("😀é文"));
        assertTrue(html.contains("font-size:18px"));
        assertTrue(markup.getResponseHeaders().get("Content-Security-Policy").contains("connect-src 'none'"));

        String css = new URI(url).resolve("../styles/book.css").toString();
        WebResourceResponse stylesheet = client.shouldInterceptRequest(null, new Request(css, false, "GET"));
        assertEquals(200, stylesheet.getStatusCode());
        assertEquals("text/css", stylesheet.getMimeType());
        assertTrue(text(stylesheet).contains("rgb(10, 20, 30)"));

        String image = new URI(url).resolve("../images/pixel.png").toString();
        WebResourceResponse response = client.shouldInterceptRequest(null, image);
        assertEquals(200, response.getStatusCode());
        assertEquals("image/png", response.getMimeType());
        try (InputStream in = response.getData()) {
            assertEquals(0x89, in.read());
        }
    }

    @Test public void blocksExternalSchemesTraversalSiblingSessionsFramesPostsAndClosedSessions() throws Exception {
        String url = book.resourceUrl(new File(book.rootDir, book.chapters.get(0)));
        String root = url.substring(0, url.indexOf("/OPS/"));
        try (EpubBook other = EpubBook.open(fixture, directory)) {
            for (String blocked : List.of("https://example.org/image.png", "http://example.org/",
                    "file:///data/local/tmp/outside.html", "content://provider/secret", "intent://open",
                    "javascript:alert(1)", "data:text/html,secret", root + "/../outside",
                    root + "/%2e%2e/outside", url + "?redirect=1",
                    other.resourceUrl(new File(other.rootDir, other.chapters.get(0))))) {
                assertTrue(client.shouldOverrideUrlLoading(null, blocked));
                assertTrue(client.shouldOverrideUrlLoading(null, new Request(blocked, true, "GET")));
                assertEquals(blocked, 403, client.shouldInterceptRequest(null, blocked).getStatusCode());
                assertEquals(blocked, 403, client.shouldInterceptRequest(null,
                        new Request(blocked, false, "GET")).getStatusCode());
            }
        }
        client.shouldOverrideUrlLoading(null, new Request(url, false, "GET"));
        client.shouldOverrideUrlLoading(null, new Request(url, true, "POST"));
        assertTrue(navigations.isEmpty());
        assertEquals(403, client.shouldInterceptRequest(null, new Request(url, true, "POST")).getStatusCode());
        book.close();
        assertNull(book.resolveResource(url));
        assertEquals(403, client.shouldInterceptRequest(null, url).getStatusCode());
        client.shouldOverrideUrlLoading(null, url);
        assertTrue(navigations.isEmpty());
    }

    @Test public void canonicalContainmentRejectsSymlinkAndCleanupPreservesOutsideFile() throws Exception {
        File outside = new File(directory, "outside.txt");
        try {
            try (FileOutputStream out = new FileOutputStream(outside)) { out.write(42); }
            File link = new File(book.rootDir, "OPS/text/outside.txt");
            Os.symlink(outside.getAbsolutePath(), link.getAbsolutePath());
            // Internal directory links must also be unlinked rather than recursively followed.
            Os.symlink(book.rootDir.getAbsolutePath(),
                    new File(book.rootDir, "OPS/text/cycle").getAbsolutePath());
            String source = book.resourceUrl(new File(book.rootDir, book.chapters.get(0)));
            String linkUrl = new URI(source).resolve("outside.txt").toString();
            assertNull(book.resolveResource(linkUrl));
            assertEquals(403, client.shouldInterceptRequest(null, linkUrl).getStatusCode());
            book.close();
            assertFalse(book.rootDir.exists());
            assertTrue(outside.isFile());
        } finally {
            outside.delete();
        }
    }

    private static String text(WebResourceResponse response) throws Exception {
        assertNotNull(response.getData());
        try (InputStream in = response.getData(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int n;
            while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static final class Request implements WebResourceRequest {
        private final Uri url;
        private final boolean main;
        private final String method;

        Request(String url, boolean main, String method) {
            this.url = Uri.parse(url);
            this.main = main;
            this.method = method;
        }
        @Override public Uri getUrl() { return url; }
        @Override public boolean isForMainFrame() { return main; }
        @Override public boolean isRedirect() { return false; }
        @Override public boolean hasGesture() { return true; }
        @Override public String getMethod() { return method; }
        @Override public Map<String, String> getRequestHeaders() { return Collections.emptyMap(); }
    }
}

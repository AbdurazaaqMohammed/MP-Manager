package io.github.abdurazaaqmohammed.ui.reader.book;

import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.function.Function;
import java.util.function.IntConsumer;

import io.github.abdurazaaqmohammed.app.UiPortsReader;


/** Serves generated TextBookEngine chapters from the private session dir only. */
public final class GeneratedBookWebClient extends WebViewClient {
    private final File root;
    private final String rootPrefix;
    private final String urlPrefix;
    private final IntConsumer navigation;
    private final Function<File, Integer> chapterIndex;
    private volatile String style = "";

    public GeneratedBookWebClient(File rootDir, IntConsumer navigation,
                                  Function<File, Integer> chapterIndex) {
        File canonical;
        try {
            canonical = rootDir.getCanonicalFile();
        } catch (java.io.IOException ignored) {
            canonical = rootDir;
        }
        this.root = canonical;
        this.rootPrefix = this.root.getPath() + File.separator;
        this.urlPrefix = "/" + this.root.getName() + "/";
        this.navigation = navigation;
        this.chapterIndex = chapterIndex;
    }

    void setStyle(String css) {
        this.style = css == null ? "" : css;
    }

    String urlFor(File file) throws java.io.IOException, java.net.URISyntaxException {
        String path = file.getCanonicalPath();
        if (!path.startsWith(rootPrefix) || !file.isFile()) throw new java.io.IOException("outside session");
        return new java.net.URI("https", "reader.invalid",
                urlPrefix + path.substring(rootPrefix.length()).replace(File.separatorChar, '/'),
                null, null).toASCIIString();
    }

    private File resolve(String url) {
        try {
            java.net.URI uri = new java.net.URI(url);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || !"reader.invalid".equals(uri.getRawAuthority())
                    || uri.getPath() == null || !uri.getPath().startsWith(urlPrefix)) return null;
            File file = new File(root, uri.getPath().substring(urlPrefix.length())
                    .replace('/', File.separatorChar)).getCanonicalFile();
            return file.getPath().startsWith(rootPrefix) && file.isFile() ? file : null;
        } catch (Exception e) {
            return null;
        }
    }

    @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
        return navigate(url);
    }

    @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
        return request.isForMainFrame() && "GET".equals(request.getMethod())
                ? navigate(request.getUrl().toString()) : true;
    }

    private boolean navigate(String url) {
        File target = resolve(url);
        if (target != null && chapterIndex != null) {
            int index = chapterIndex.apply(target);
            if (index >= 0) navigation.accept(index);
        }
        return true;
    }

    @Override public WebResourceResponse shouldInterceptRequest(WebView view, String url) {
        return serve(url);
    }

    @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
        return "GET".equals(request.getMethod()) ? serve(request.getUrl().toString()) : blocked();
    }

    private WebResourceResponse serve(String url) {
        File file = resolve(url);
        if (file == null) return blocked();
        try {
            String html = UiPortsReader.readerStoreRepository().readTextFile(file, 16L * 1024 * 1024);
            String styled = html.replace("<!--READER_STYLE-->", style);
            return new WebResourceResponse("text/html", "UTF-8", 200, "OK",
                    Collections.singletonMap("Content-Security-Policy",
                            "default-src 'none'; img-src 'self' data:; style-src 'self' 'unsafe-inline'; "
                                    + "font-src 'self'; media-src 'self'; script-src 'none'; "
                                    + "connect-src 'none'; frame-src 'none'; object-src 'none'; "
                                    + "base-uri 'none'; form-action 'none'"),
                    new ByteArrayInputStream(styled.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return blocked();
        }
    }

    private WebResourceResponse blocked() {
        return new WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden",
                Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
    }
}

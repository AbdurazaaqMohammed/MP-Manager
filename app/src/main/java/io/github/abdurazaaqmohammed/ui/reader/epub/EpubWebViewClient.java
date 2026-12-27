package io.github.abdurazaaqmohammed.ui.reader.epub;

import android.net.Uri;
import android.webkit.MimeTypeMap;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.Locale;
import java.util.function.Supplier;

import io.github.abdurazaaqmohammed.domain.reader.epub.EpubBookPort;

/** API 23 navigation and resource callbacks share the same private-session boundary. */
public final class EpubWebViewClient extends WebViewClient {
    public interface Navigation {
        void open(int index, String fragment);
    }

    private final Supplier<EpubBookPort> session;
    private final Navigation navigation;

    public EpubWebViewClient(Supplier<EpubBookPort> session, Navigation navigation) {
        this.session = session;
        this.navigation = navigation;
    }

    @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
        return navigate(url);
    }

    @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
        if (request.isForMainFrame() && "GET".equals(request.getMethod())) {
            return navigate(request.getUrl().toString());
        }
        return true;
    }

    private boolean navigate(String url) {
        EpubBookPort book = session.get();
        if (book != null) {
            File target = book.resolveResource(url);
            int index = book.chapterIndex(target);
            if (index >= 0) navigation.open(index, Uri.parse(url).getFragment());
        }
        return true;
    }

    @Override public WebResourceResponse shouldInterceptRequest(WebView view, String url) {
        return resource(url);
    }

    @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
        return "GET".equals(request.getMethod()) ? resource(request.getUrl().toString()) : blocked();
    }

    private WebResourceResponse resource(String url) {
        EpubBookPort book = session.get();
        File file = book == null ? null : book.resolveResource(url);
        if (file == null) return blocked();
        try {
            String name = file.getName();
            int dot = name.lastIndexOf('.');
            String extension = dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
            String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension);
            if ("xhtml".equals(extension) || "html".equals(extension) || "htm".equals(extension)) {
                mime = "text/html";
            }
            if (mime == null) mime = "application/octet-stream";
            String encoding = mime.startsWith("text/") || "image/svg+xml".equals(mime) ? "UTF-8" : null;
            return new WebResourceResponse(mime, encoding, 200, "OK",
                    Collections.singletonMap("Content-Security-Policy",
                            "default-src 'none'; img-src 'self' data:; style-src 'self' 'unsafe-inline'; "
                                    + "font-src 'self'; media-src 'self'; script-src 'none'; "
                                    + "connect-src 'none'; frame-src 'none'; object-src 'none'; "
                                    + "base-uri 'none'; form-action 'none'"), book.openResource(url));
        } catch (IOException e) {
            return blocked();
        }
    }

    private static WebResourceResponse blocked() {
        return new WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden",
                Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
    }
}

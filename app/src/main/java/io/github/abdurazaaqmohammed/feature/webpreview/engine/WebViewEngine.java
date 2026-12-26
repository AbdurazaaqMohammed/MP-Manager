package io.github.abdurazaaqmohammed.feature.webpreview.engine;

import android.annotation.SuppressLint;
import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.provider.DocumentsContract;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.webkit.ConsoleMessage;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.feature.webpreview.detector.HtmlEntryPointResolver;
import io.github.abdurazaaqmohammed.feature.webpreview.model.ConsoleLogEntry;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProjectType;
import io.github.abdurazaaqmohammed.feature.webpreview.tools.JavaScriptConsole;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Shared hardened WebView engine for all four Web Preview Studio tools.
 * Serves local project files, extracted workspaces, and SAF trees through an isolated
 * virtual HTTPS origin ({@code https://webpreview.mpmanager.local/}) with strict path
 * canonicalization, controlled JS console bridging, CSS hot-swapping, and scroll-state
 * preservation.
 */
public final class WebViewEngine {

    public static final String VIRTUAL_HOST = "webpreview.mpmanager.local";
    public static final String VIRTUAL_ORIGIN = "https://" + VIRTUAL_HOST;
    public static final String INTERNAL_ERUDA_PATH = "__mp_eruda/eruda.min.js";
    private static final String ERUDA_ASSET_PATH = "eruda/eruda.min.js";
    private static final String BRIDGE_NAME = "__mpWebConsole";

    private static final Pattern HEAD_TAG_PATTERN = Pattern.compile("(?i)<head[^>]*>");

    public interface EngineCallbacks {
        default void onPageProgress(int progress) {}
        default void onPageLoaded(String relativePath, String title) {}
        default void onExternalNavigationBlocked(Uri uri) {}
        default void onWebViewRecreated(WebView newWebView) {}
        default void onRenderProcessGone(boolean didCrash) {}
    }

    public interface VirtualContentOverride {
        InputStream open(String relativePath);
    }

    private final Context appContext;
    private WebView webView;
    private final JavaScriptConsole console;
    private final Handler mainHandler = AppExecutors.mainHandler();
    private EngineCallbacks callbacks;

    private WebProject currentProject;
    private File diskRoot;
    private Uri safTreeUri;
    private SafFile safRoot;
    private final Map<String, Uri> safPathCache = new HashMap<>();
    private volatile VirtualContentOverride contentOverride;

    private String lastRequestedPath = "";
    private int pendingScrollX = 0;
    private int pendingScrollY = 0;
    private boolean restoreScrollOnFinish = false;
    private volatile boolean destroyed = false;
    private volatile boolean rendererGone = false;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    public WebViewEngine(Context context, WebView webView, JavaScriptConsole console) {
        this.appContext = context.getApplicationContext();
        this.webView = webView;
        this.console = console != null ? console : new JavaScriptConsole();
        SafFs.init(appContext);
        configureWebView(webView);
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    private void configureWebView(WebView target) {
        WebSettings s = target.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(false);
        s.setGeolocationEnabled(false);
        s.setSaveFormData(false);
        // Never allow raw file:// or content:// URLs inside the preview
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setAllowFileAccessFromFileURLs(false);
        s.setAllowUniversalAccessFromFileURLs(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            target.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true);
        }

        target.addJavascriptInterface(new ConsoleBridge(), BRIDGE_NAME);
        target.setWebViewClient(new PreviewWebViewClient());
        target.setWebChromeClient(new PreviewWebChromeClient());
    }

    public void setCallbacks(EngineCallbacks callbacks) {
        this.callbacks = callbacks;
    }

    public void setContentOverride(VirtualContentOverride override) {
        this.contentOverride = override;
    }

    public JavaScriptConsole getConsole() {
        return console;
    }

    public WebView getWebView() {
        return webView;
    }

    public Context getAppContext() {
        return appContext;
    }

    public boolean isDestroyed() {
        return destroyed || rendererGone;
    }

    public String getCurrentRelativePath() {
        if (!isDestroyed()) {
            try {
                String url = webView.getUrl();
                if (url != null && url.startsWith(VIRTUAL_ORIGIN)) {
                    Uri uri = Uri.parse(url);
                    String p = uri.getPath();
                    if (p != null) {
                        return HtmlEntryPointResolver.normalizeRelativePath(p);
                    }
                }
            } catch (Exception ignored) {
            }
        }
        if (lastRequestedPath != null && !lastRequestedPath.isEmpty()) {
            return lastRequestedPath;
        }
        return currentProject != null ? currentProject.safeEntryPath() : "";
    }

    public void bindProject(WebProject project, File resolvedDiskRoot) {
        this.currentProject = project;
        this.diskRoot = resolvedDiskRoot;
        this.safTreeUri = null;
        this.safRoot = null;
        this.safPathCache.clear();
        this.lastRequestedPath = project != null ? project.safeEntryPath() : "";

        if (project != null && project.type == WebProjectType.SAF_TREE) {
            if (project.safTreeUri != null && !project.safTreeUri.isEmpty()) {
                this.safTreeUri = Uri.parse(project.safTreeUri);
            } else if (project.originalPath != null && SafFs.isSafPath(project.originalPath)) {
                File f = SafFs.wrap(new File(project.originalPath));
                if (f instanceof SafFile sf) this.safRoot = sf;
            }
        }
    }

    public void loadEntry(String relativePath) {
        if (currentProject == null || isDestroyed()) return;
        String clean = HtmlEntryPointResolver.normalizeRelativePath(
                (relativePath == null || relativePath.isEmpty()) ? currentProject.safeEntryPath() : relativePath);
        this.lastRequestedPath = clean;
        String url = VIRTUAL_ORIGIN + "/" + encodePathSegments(clean);
        mainHandler.post(() -> {
            if (!isDestroyed()) {
                try {
                    webView.loadUrl(url);
                } catch (Exception ignored) {
                }
            }
        });
    }

    public void reloadPreservingState() {
        if (isDestroyed()) return;
        mainHandler.post(() -> {
            if (isDestroyed()) return;
            try {
                webView.evaluateJavascript("(function(){return Math.round(window.scrollX)+','+Math.round(window.scrollY);})();", value -> {
                    if (isDestroyed()) return;
                    if (value != null) {
                        String clean = value.replace("\"", "").trim();
                        String[] parts = clean.split(",");
                        if (parts.length == 2) {
                            try {
                                pendingScrollX = Integer.parseInt(parts[0]);
                                pendingScrollY = Integer.parseInt(parts[1]);
                                restoreScrollOnFinish = true;
                            } catch (NumberFormatException ignored) {
                                restoreScrollOnFinish = false;
                            }
                        }
                    }
                    try {
                        webView.reload();
                    } catch (Exception ignored) {
                    }
                });
            } catch (Exception e) {
                if (!isDestroyed()) {
                    try {
                        webView.reload();
                    } catch (Exception ignored) {
                    }
                }
            }
        });
    }

    /**
     * Updates matching stylesheet &lt;link&gt; tags in-place without reloading the page,
     * preserving DOM state, form inputs, and scroll offset.
     */
    public void hotReloadStylesheets(String changedRelPath) {
        if (isDestroyed()) return;
        String safeNeedle = changedRelPath == null ? "" : changedRelPath.replace("'", "\\'");
        String js = "(function(){"
                + "var links = document.querySelectorAll('link[rel*=\"stylesheet\"]');"
                + "var ts = Date.now();"
                + "var changed = 0;"
                + "for (var i = 0; i < links.length; i++) {"
                + "  var href = links[i].getAttribute('href') || '';"
                + "  var base = href.split('?')[0].split('#')[0];"
                + "  if (!'" + safeNeedle + "' || href.indexOf('" + safeNeedle + "') !== -1 || base.endsWith('.css')) {"
                + "    links[i].setAttribute('href', base + '?__mp_reload=' + ts);"
                + "    changed++;"
                + "  }"
                + "}"
                + "return changed;"
                + "})();";
        mainHandler.post(() -> {
            if (!isDestroyed()) {
                try {
                    webView.evaluateJavascript(js, null);
                } catch (Exception ignored) {
                }
            }
        });
    }

    public void applyViewportMetaOverride(int widthPx, float dpr) {
        if (isDestroyed()) return;
        String js = "(function(){"
                + "var meta = document.querySelector('meta[name=\"viewport\"]');"
                + "if (!meta) { meta = document.createElement('meta'); meta.name = 'viewport'; document.head && document.head.appendChild(meta); }"
                + "meta.setAttribute('content', 'width=" + Math.max(120, widthPx) + ", initial-scale=1.0');"
                + "document.documentElement.style.setProperty('--mp-simulated-dpr', '" + dpr + "');"
                + "})();";
        mainHandler.post(() -> {
            if (!isDestroyed()) {
                try {
                    webView.evaluateJavascript(js, null);
                } catch (Exception ignored) {
                }
            }
        });
    }

    public boolean canGoBack() {
        return !isDestroyed() && webView.canGoBack();
    }

    public void goBack() {
        if (!isDestroyed() && webView.canGoBack()) webView.goBack();
    }

    public boolean canGoForward() {
        return !isDestroyed() && webView.canGoForward();
    }

    public void goForward() {
        if (!isDestroyed() && webView.canGoForward()) webView.goForward();
    }

    public void onResume() {
        if (!isDestroyed()) {
            try {
                webView.onResume();
            } catch (Exception ignored) {
            }
        }
    }

    public void onPause() {
        if (!isDestroyed()) {
            try {
                webView.onPause();
            } catch (Exception ignored) {
            }
        }
    }

    public void destroy() {
        destroyed = true;
        mainHandler.removeCallbacksAndMessages(null);
        destroyWebViewSafely(webView);
    }

    private static void destroyWebViewSafely(WebView target) {
        if (target == null) return;
        try {
            target.stopLoading();
        } catch (Exception ignored) {
        }
        try {
            target.removeJavascriptInterface(BRIDGE_NAME);
        } catch (Exception ignored) {
        }
        try {
            target.setWebViewClient(new WebViewClient());
            target.setWebChromeClient(null);
        } catch (Exception ignored) {
        }
        try {
            ViewParent parent = target.getParent();
            if (parent instanceof ViewGroup vg) {
                vg.removeView(target);
            }
        } catch (Exception ignored) {
        }
        try {
            target.clearHistory();
            target.destroy();
        } catch (Exception ignored) {
        }
    }

    private final class PreviewWebViewClient extends WebViewClient {
        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            if (request == null || request.getUrl() == null) return null;
            Uri uri = request.getUrl();
            String scheme = uri.getScheme();
            String host = uri.getHost();

            if (!"https".equalsIgnoreCase(scheme) || !VIRTUAL_HOST.equalsIgnoreCase(host)) {
                // External network assets (e.g. CDN fonts/scripts): allow normal network if user has internet,
                // or report error if offline via onReceivedError/onReceivedHttpError.
                return null;
            }

            String relPath = HtmlEntryPointResolver.normalizeRelativePath(uri.getPath());
            if (INTERNAL_ERUDA_PATH.equals(relPath)) {
                try {
                    InputStream erudaStream = appContext.getAssets().open(ERUDA_ASSET_PATH);
                    Map<String, String> erudaHeaders = new HashMap<>();
                    erudaHeaders.put("Cache-Control", "public, max-age=3600");
                    erudaHeaders.put("Access-Control-Allow-Origin", VIRTUAL_ORIGIN);
                    return new WebResourceResponse("application/javascript", "UTF-8", 200, "OK",
                            erudaHeaders, erudaStream);
                } catch (Exception e) {
                    logFailedResource(relPath, 500, "Failed to read bundled Eruda asset: " + e.getMessage());
                    return textResponse(500, "Error", "text/plain", "Failed to load Eruda");
                }
            }
            if (relPath.isEmpty() && currentProject != null) {
                relPath = currentProject.safeEntryPath();
            }

            // Reject traversal attempts
            if (!isSafeRelativePath(relPath)) {
                logFailedResource(uri.toString(), 403, "Blocked unsafe relative path: " + relPath);
                return textResponse(403, "Forbidden", "text/plain", "Forbidden");
            }

            try {
                InputStream stream = openProjectStream(relPath);
                if (stream == null) {
                    logFailedResource(relPath, 404, "Resource not found: " + relPath);
                    return textResponse(404, "Not Found", "text/plain", "404 Not Found: " + relPath);
                }
                String mime = guessMimeType(relPath);
                if ("text/html".equals(mime)) {
                    byte[] raw = readAllBytes(stream);
                    stream.close();
                    String html = new String(raw, StandardCharsets.UTF_8);
                    String instrumented = injectConsoleBootstrap(html);
                    byte[] outBytes = instrumented.getBytes(StandardCharsets.UTF_8);
                    Map<String, String> headers = new HashMap<>();
                    headers.put("Cache-Control", "no-store, no-cache, must-revalidate");
                    return new WebResourceResponse("text/html", "UTF-8", 200, "OK", headers,
                            new ByteArrayInputStream(outBytes));
                }
                Map<String, String> headers = new HashMap<>();
                headers.put("Cache-Control", "no-store, no-cache, must-revalidate");
                headers.put("Access-Control-Allow-Origin", VIRTUAL_ORIGIN);
                return new WebResourceResponse(mime, isTextMime(mime) ? "UTF-8" : null, 200, "OK", headers, stream);
            } catch (Exception e) {
                logFailedResource(relPath, 500, "Failed to read resource: " + e.getMessage());
                return textResponse(500, "Error", "text/plain", "Error loading " + relPath);
            }
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return handleNavigation(request != null ? request.getUrl() : null);
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean shouldOverrideUrlLoading(WebView view, String url) {
            return handleNavigation(url == null ? null : Uri.parse(url));
        }

        private boolean handleNavigation(Uri uri) {
            if (uri == null) return true;
            String s = uri.toString();
            if (s.startsWith(VIRTUAL_ORIGIN) || s.startsWith("about:") || s.startsWith("data:") || s.startsWith("blob:")) {
                return false;
            }
            if (callbacks != null) {
                mainHandler.post(() -> callbacks.onExternalNavigationBlocked(uri));
            }
            return true;
        }

        @Override
        public void onPageStarted(WebView view, String url, Bitmap favicon) {
            if (callbacks != null) callbacks.onPageProgress(10);
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            if (restoreScrollOnFinish) {
                restoreScrollOnFinish = false;
                int sx = pendingScrollX;
                int sy = pendingScrollY;
                view.evaluateJavascript("window.scrollTo(" + sx + "," + sy + ");", null);
            }
            if (callbacks != null) {
                callbacks.onPageProgress(100);
                callbacks.onPageLoaded(getCurrentRelativePath(), view.getTitle());
            }
        }

        @Override
        public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
            String url = request != null && request.getUrl() != null ? request.getUrl().toString() : "";
            String desc = Build.VERSION.SDK_INT >= 23 && error != null ? String.valueOf(error.getDescription()) : "Load error";
            int code = Build.VERSION.SDK_INT >= 23 && error != null ? error.getErrorCode() : -1;
            console.append(ConsoleLogEntry.LogLevel.NETWORK,
                    desc + (url.isEmpty() ? "" : " (" + url + ")"),
                    url, 0, "", "RESOURCE", code);
        }

        @Override
        public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse errorResponse) {
            String url = request != null && request.getUrl() != null ? request.getUrl().toString() : "";
            int status = errorResponse != null ? errorResponse.getStatusCode() : 0;
            String reason = errorResponse != null ? errorResponse.getReasonPhrase() : "HTTP Error";
            console.append(ConsoleLogEntry.LogLevel.NETWORK,
                    "HTTP " + status + " " + reason,
                    url, 0, "", "HTTP", status);
        }

        @Override
        public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            boolean didCrash = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    && detail != null && detail.didCrash();
            console.append(ConsoleLogEntry.LogLevel.ERROR,
                    "WebView renderer process terminated (didCrash=" + didCrash + ")",
                    getCurrentRelativePath(), 0, "", "WEBVIEW", -1);

            if (destroyed || view != webView) {
                destroyWebViewSafely(view);
                return true;
            }

            ViewParent parent = view.getParent();
            ViewGroup container = parent instanceof ViewGroup vg ? vg : null;
            int index = container != null ? container.indexOfChild(view) : -1;
            ViewGroup.LayoutParams lp = view.getLayoutParams();
            int viewId = view.getId();

            rendererGone = true;
            destroyWebViewSafely(view);

            if (callbacks != null) {
                callbacks.onRenderProcessGone(didCrash);
            }

            if (container != null && !destroyed) {
                try {
                    WebView fresh = new WebView(container.getContext());
                    fresh.setId(viewId);
                    if (lp != null) {
                        fresh.setLayoutParams(lp);
                    }
                    configureWebView(fresh);
                    webView = fresh;
                    rendererGone = false;
                    if (index >= 0 && index <= container.getChildCount()) {
                        container.addView(fresh, index);
                    } else {
                        container.addView(fresh);
                    }
                    if (callbacks != null) {
                        callbacks.onWebViewRecreated(fresh);
                    }
                    if (currentProject != null) {
                        loadEntry(lastRequestedPath);
                    }
                } catch (Exception ignored) {
                }
            }
            return true;
        }
    }

    private final class PreviewWebChromeClient extends WebChromeClient {
        @Override
        public void onProgressChanged(WebView view, int newProgress) {
            if (callbacks != null) callbacks.onPageProgress(newProgress);
        }

        @Override
        public boolean onConsoleMessage(ConsoleMessage cm) {
            if (cm == null) return true;
            ConsoleLogEntry.LogLevel level = switch (cm.messageLevel()) {
                case WARNING -> ConsoleLogEntry.LogLevel.WARN;
                case ERROR -> ConsoleLogEntry.LogLevel.ERROR;
                default -> ConsoleLogEntry.LogLevel.LOG;
            };
            String msg = cm.message() == null ? "" : cm.message();
            // Avoid duplicates when ConsoleBridge already captured structured console calls
            if (!msg.startsWith("[__mp]")) {
                console.append(level, msg, cleanSource(cm.sourceId()), cm.lineNumber(), "", "CONSOLE", 0);
            }
            return true;
        }
    }

    private final class ConsoleBridge {
        @JavascriptInterface
        public void post(String nonce, String level, String message, String source, int line, String stack) {
            if (!console.getSessionNonce().equals(nonce)) return;
            ConsoleLogEntry.LogLevel mapped = switch (level == null ? "" : level.toUpperCase(Locale.ROOT)) {
                case "WARN" -> ConsoleLogEntry.LogLevel.WARN;
                case "ERROR" -> ConsoleLogEntry.LogLevel.ERROR;
                case "NETWORK" -> ConsoleLogEntry.LogLevel.NETWORK;
                default -> ConsoleLogEntry.LogLevel.LOG;
            };
            console.append(mapped, message, cleanSource(source), line, stack, "JS", 0);
        }
    }

    private String injectConsoleBootstrap(String html) {
        String nonce = console.getSessionNonce();
        String script = "<script>(function(){"
                + "if(window.__mpConsoleInit)return;window.__mpConsoleInit=true;"
                + "var N='" + nonce + "';"
                + "function fmt(a){var out=[];for(var i=0;i<a.length;i++){var v=a[i];"
                + "try{if(v instanceof Error){out.push(v.name+': '+v.message);}else if(typeof v==='object'&&v!==null){out.push(JSON.stringify(v));}else{out.push(String(v));}}catch(e){out.push(String(v));}}return out.join(' ');}"
                + "function send(lvl,msg,src,ln,stk){try{if(window.location.origin==='" + VIRTUAL_ORIGIN + "'&&window." + BRIDGE_NAME + "){window." + BRIDGE_NAME + ".post(N,lvl,String(msg||''),String(src||''),ln||0,String(stk||''));}}catch(e){}}"
                + "['log','info','debug'].forEach(function(k){var o=console[k];console[k]=function(){send('LOG',fmt(arguments),'',0,'');if(o)return o.apply(console,arguments);};});"
                + "var ow=console.warn;console.warn=function(){send('WARN',fmt(arguments),'',0,'');if(ow)return ow.apply(console,arguments);};"
                + "var oe=console.error;console.error=function(){var s='';for(var i=0;i<arguments.length;i++){if(arguments[i]&&arguments[i].stack){s=arguments[i].stack;break;}}send('ERROR',fmt(arguments),'',0,s);if(oe)return oe.apply(console,arguments);};"
                + "window.addEventListener('error',function(ev){"
                + "if(ev&&ev.target&&ev.target!==window){var u=ev.target.src||ev.target.href||'';send('NETWORK','Failed to load resource: '+u,u,0,'');return;}"
                + "send('ERROR',ev.message||'Script error',ev.filename||'',ev.lineno||0,(ev.error&&ev.error.stack)||'');"
                + "},true);"
                + "window.addEventListener('unhandledrejection',function(ev){"
                + "var r=ev.reason;send('ERROR','Unhandled Promise Rejection: '+(r&&r.message?r.message:String(r)),'',0,(r&&r.stack)||'');"
                + "});"
                + "})();</script>";

        Matcher m = HEAD_TAG_PATTERN.matcher(html);
        if (m.find()) {
            return html.substring(0, m.end()) + script + html.substring(m.end());
        }
        return script + html;
    }

    public InputStream openRawProjectStream(String relPath) throws Exception {
        String clean = HtmlEntryPointResolver.normalizeRelativePath(relPath);
        if (!isSafeRelativePath(clean)) return null;
        if (diskRoot != null) {
            File canonicalRoot = diskRoot.getCanonicalFile();
            File target = new File(canonicalRoot, clean).getCanonicalFile();
            String rootPath = canonicalRoot.getPath();
            String targetPath = target.getPath();
            if (!targetPath.equals(rootPath) && !targetPath.startsWith(rootPath + File.separator)) {
                return null;
            }
            if (!target.isFile()) return null;
            return new FileInputStream(target);
        }
        if (safRoot != null) {
            SafFile target = io.github.abdurazaaqmohammed.feature.webpreview.detector.WebProjectDetector
                    .findSafByRelPath(safRoot, clean);
            if (target == null || target.isDirectory()) return null;
            return SafFs.openInput(target);
        }
        if (safTreeUri != null) {
            Uri docUri = resolveSafTreeUri(clean);
            if (docUri == null) return null;
            return appContext.getContentResolver().openInputStream(docUri);
        }
        return null;
    }

    private InputStream openProjectStream(String relPath) throws Exception {
        VirtualContentOverride override = this.contentOverride;
        if (override != null) {
            InputStream mem = override.open(relPath);
            if (mem != null) return mem;
        }
        return openRawProjectStream(relPath);
    }

    private Uri resolveSafTreeUri(String relPath) {
        synchronized (safPathCache) {
            Uri cached = safPathCache.get(relPath);
            if (cached != null) return cached;
        }
        ContentResolver cr = appContext.getContentResolver();
        String currentDocId = DocumentsContract.getTreeDocumentId(safTreeUri);
        String[] parts = relPath.split("/");
        Uri foundUri = null;
        for (int i = 0; i < parts.length; i++) {
            String segment = parts[i];
            if (segment.isEmpty()) continue;
            boolean expectDir = i < parts.length - 1;
            Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(safTreeUri, currentDocId);
            String nextDocId = null;
            try (Cursor c = cr.query(childrenUri,
                    new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                            DocumentsContract.Document.COLUMN_MIME_TYPE},
                    null, null, null)) {
                if (c != null) {
                    while (c.moveToNext()) {
                        String docId = c.getString(0);
                        String name = c.getString(1);
                        String mime = c.getString(2);
                        boolean isDir = DocumentsContract.Document.MIME_TYPE_DIR.equals(mime);
                        if (segment.equals(name) && (!expectDir || isDir)) {
                            nextDocId = docId;
                            break;
                        }
                    }
                }
            } catch (Exception ignored) {
                return null;
            }
            if (nextDocId == null) return null;
            currentDocId = nextDocId;
            if (i == parts.length - 1) {
                foundUri = DocumentsContract.buildDocumentUriUsingTree(safTreeUri, currentDocId);
            }
        }
        if (foundUri != null) {
            synchronized (safPathCache) {
                safPathCache.put(relPath, foundUri);
            }
        }
        return foundUri;
    }

    private void logFailedResource(String pathOrUrl, int code, String message) {
        console.append(ConsoleLogEntry.LogLevel.NETWORK, message, pathOrUrl, 0, "", "LOCAL_ASSET", code);
    }

    private static String cleanSource(String src) {
        if (src == null) return "";
        if (src.startsWith(VIRTUAL_ORIGIN + "/")) {
            return src.substring((VIRTUAL_ORIGIN + "/").length());
        }
        return src;
    }

    private static boolean isSafeRelativePath(String relPath) {
        if (relPath == null || relPath.isEmpty()) return false;
        if (relPath.indexOf('\0') >= 0) return false;
        for (String seg : relPath.split("/")) {
            if ("..".equals(seg)) return false;
        }
        return true;
    }

    private static WebResourceResponse textResponse(int status, String reason, String mime, String body) {
        Map<String, String> headers = new HashMap<>();
        headers.put("Cache-Control", "no-store");
        return new WebResourceResponse(mime, "UTF-8", status, reason, headers,
                new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8)));
    }

    private static byte[] readAllBytes(InputStream in) throws Exception {
        byte[] buf = new byte[16384];
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        int n;
        while ((n = in.read(buf)) != -1) {
            bos.write(buf, 0, n);
        }
        return bos.toByteArray();
    }

    private static String encodePathSegments(String relPath) {
        String[] parts = relPath.split("/");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) sb.append('/');
            sb.append(Uri.encode(parts[i]));
        }
        return sb.toString();
    }

    private static boolean isTextMime(String mime) {
        return mime.startsWith("text/") || "application/javascript".equals(mime)
                || "application/json".equals(mime) || "image/svg+xml".equals(mime)
                || "application/xml".equals(mime);
    }

    public static String guessMimeType(String path) {
        String ext = HtmlEntryPointResolver.extensionOf(path);
        return switch (ext) {
            case "html", "htm" -> "text/html";
            case "css" -> "text/css";
            case "js", "mjs" -> "application/javascript";
            case "json", "map" -> "application/json";
            case "svg" -> "image/svg+xml";
            case "png" -> "image/png";
            case "jpg", "jpeg" -> "image/jpeg";
            case "gif" -> "image/gif";
            case "webp" -> "image/webp";
            case "ico" -> "image/x-icon";
            case "avif" -> "image/avif";
            case "woff" -> "font/woff";
            case "woff2" -> "font/woff2";
            case "ttf" -> "font/ttf";
            case "otf" -> "font/otf";
            case "eot" -> "application/vnd.ms-fontobject";
            case "wasm" -> "application/wasm";
            case "mp4" -> "video/mp4";
            case "webm" -> "video/webm";
            case "mp3" -> "audio/mpeg";
            case "wav" -> "audio/wav";
            case "ogg" -> "audio/ogg";
            case "xml" -> "application/xml";
            case "txt", "md" -> "text/plain";
            default -> "application/octet-stream";
        };
    }
}

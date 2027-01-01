package io.github.abdurazaaqmohammed.ui.editor.markdown;

import io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.ConsoleMessage;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.SslErrorHandler;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.FileProvider;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.color.MaterialColors;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.web.WebPreviewStatusBar;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemePackEditorColors;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.util.text.MarkdownHtmlRenderer;
import io.github.codehasan.colorpicker.extensions.Extensions;

/**
 * Offline-rendered Markdown preview backed by a hardened system {@link WebView}.
 * Markdown is converted and HTML-sanitized by {@link MarkdownHtmlRenderer} with JavaScript,
 * cookies, storage, and content access disabled. Remote images load automatically per user choice.
 */
public class MarkdownPreviewActivity extends BaseActivity {

    /** Readable Markdown file path (or temporary staged buffer when launched from editor). */
    public static final String EXTRA_PATH = "mdPath";
    /** Optional original filesystem path when staged from elevated storage or editor. */
    public static final String EXTRA_ORIGINAL_PATH = "mdOriginalPath";
    /** Optional directory used as base URL so relative local images resolve. */
    public static final String EXTRA_BASE_DIR = "mdBaseDir";
    /** Display name shown in the toolbar. */
    public static final String EXTRA_NAME = "mdName";
    /** True when launched from the text editor's Preview Markdown menu. */
    public static final String EXTRA_FROM_EDITOR = "mdFromEditor";
    /** True when {@link #EXTRA_PATH} is a temporary cache file owned by this preview. */
    public static final String EXTRA_DELETE_TEMP_ON_DESTROY = "mdDeleteTemp";

    private static final int MENU_EDIT = 1;
    private static final int MENU_REFRESH = 2;
    private static final int MENU_SOURCE = 3;
    private static final int MENU_OPEN_EXTERNAL = 4;
    private static final int PREVIEW_LIMIT = 2 * 1024 * 1024;

    private Toolbar toolbar;
    private ProgressBar progressBar;
    private WebPreviewStatusBar statusBar;
    private WebView webView;
    private File file;
    private String originalPath;
    private String baseDirPath;
    private String displayName;
    private boolean fromEditor;
    private boolean deleteTempOnDestroy;
    private boolean minimized;
    private boolean darkTheme;
    private volatile String currentBaseUrl;
    private String cachedSource;
    private boolean cachedTruncated;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Intent intent = getIntent();
        String path = intent.getStringExtra(EXTRA_PATH);
        file = path != null ? new File(path) : null;
        originalPath = intent.getStringExtra(EXTRA_ORIGINAL_PATH);
        baseDirPath = intent.getStringExtra(EXTRA_BASE_DIR);
        fromEditor = intent.getBooleanExtra(EXTRA_FROM_EDITOR, false);
        deleteTempOnDestroy = intent.getBooleanExtra(EXTRA_DELETE_TEMP_ON_DESTROY, false);
        displayName = intent.getStringExtra(EXTRA_NAME);
        if (displayName == null || displayName.isEmpty()) {
            displayName = originalPath != null && !originalPath.isEmpty()
                    ? new File(originalPath).getName()
                    : (file != null ? file.getName() : "Markdown");
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        toolbar = new Toolbar(this);
        toolbar.setTitle(displayName);
        if (toolbar.getTitle() != null) {
            for (int i = 0; i < toolbar.getChildCount(); i++) {
                View child = toolbar.getChildAt(i);
                if (child instanceof TextView tv) {
                    tv.setEllipsize(TextUtils.TruncateAt.START);
                    tv.setTextDirection(View.TEXT_DIRECTION_LTR);
                }
            }
        }
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        root.addView(toolbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        root.addView(progressBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dpPx(3)));

        statusBar = new WebPreviewStatusBar(this, this::loadAndRender);
        root.addView(statusBar.getView(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        webView = new WebView(this);
        root.addView(webView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        setSupportActionBar(toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        configureWebView();

        if (file == null || !file.isFile()) {
            feedback(R.string.cannot_open_item);
            finish();
            return;
        }

        ParkedMarkdownState parked = takeParkedState(ParkedMarkdownState.class);
        if (parked != null && parked.webViewState != null
                && webView.restoreState(parked.webViewState) != null) {
            return;
        }
        loadAndRender();
    }

    private void configureWebView() {
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(false);
        s.setAllowContentAccess(false);
        s.setAllowFileAccessFromFileURLs(false);
        s.setAllowUniversalAccessFromFileURLs(false);
        s.setAllowFileAccess(resolveBaseDir() != null);
        s.setBlockNetworkLoads(false);
        s.setLoadsImagesAutomatically(true);
        s.setSaveFormData(false);
        s.setGeolocationEnabled(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        if (Build.VERSION.SDK_INT >= 26) s.setSafeBrowsingEnabled(true);
        try {
            WebView.setWebContentsDebuggingEnabled(false);
        } catch (Exception ignored) {
        }
        try {
            CookieManager cm = CookieManager.getInstance();
            cm.setAcceptCookie(false);
            cm.setAcceptThirdPartyCookies(webView, false);
        } catch (Exception ignored) {
        }

        int surfaceColor = MaterialColors.getColor(
                this, com.google.android.material.R.attr.colorSurface, 0);
        if (surfaceColor == 0) {
            surfaceColor = ThemeRegistry.isSystemNightMode(this) ? 0xFF0D1117 : Color.WHITE;
        }
        darkTheme = ThemePackEditorColors.isColorDark(surfaceColor);
        webView.setBackgroundColor(darkTheme ? 0xFF0D1117 : Color.WHITE);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                progressBar.setVisibility(View.VISIBLE);
                statusBar.reset();
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                progressBar.setVisibility(View.GONE);
            }

            @Override
            @SuppressWarnings("deprecation")
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleUrl(url, null);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (request == null || request.getUrl() == null) return true;
                return handleUrl(request.getUrl().toString(), request.getUrl());
            }

            private boolean handleUrl(String url, @Nullable Uri resolved) {
                if (url == null) return true;
                String base = currentBaseUrl;
                if (url.startsWith("#") || url.startsWith("about:")
                        || (base != null && url.startsWith(base + "#"))) {
                    return false;
                }
                if (url.startsWith("http://") || url.startsWith("https://") || url.startsWith("mailto:")) {
                    openUriExternally(resolved != null ? resolved : Uri.parse(url));
                }
                return true;
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                String desc = Build.VERSION.SDK_INT >= 24 && error != null
                        ? String.valueOf(error.getDescription()) : "";
                boolean main = request == null || request.isForMainFrame();
                statusBar.recordResourceError(request == null || request.getUrl() == null
                        ? null : request.getUrl().toString(), desc, main);
                if (main) {
                    feedback(getString(R.string.cannot_open_item)
                            + (desc.isEmpty() ? "" : ": " + desc));
                }
            }

            @Override
            public void onReceivedHttpError(WebView view, WebResourceRequest request,
                                            WebResourceResponse errorResponse) {
                if (request == null || errorResponse == null) return;
                boolean main = request.isForMainFrame();
                String url = request.getUrl() == null ? null : request.getUrl().toString();
                int status = errorResponse.getStatusCode();
                statusBar.recordHttpError(status, url, main);
                if (main) {
                    feedback(getString(R.string.cannot_open_item) + ": HTTP " + status);
                }
            }

            @Override
            public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                if (handler != null) handler.cancel();
                boolean main = error != null && error.getUrl() != null
                        && error.getUrl().equals(webView.getUrl());
                statusBar.recordSslError(error == null ? null : error.getUrl(), main);
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progressBar.setProgress(newProgress);
                if (newProgress >= 100) progressBar.setVisibility(View.GONE);
            }

            @Override
            public boolean onConsoleMessage(ConsoleMessage consoleMessage) {
                return true;
            }
        });
    }

    @Nullable
    private File resolveBaseDir() {
        if (baseDirPath != null && !baseDirPath.isEmpty()) {
            File dir = new File(baseDirPath);
            if (dir.isDirectory()) return dir;
        }
        if (originalPath != null && !originalPath.isEmpty()) {
            File parent = new File(originalPath).getParentFile();
            if (parent != null && parent.isDirectory()) return parent;
        }
        if (file != null && !deleteTempOnDestroy) {
            File parent = file.getParentFile();
            if (parent != null && parent.isDirectory()) return parent;
        }
        return null;
    }

    private void loadAndRender() {
        progressBar.setVisibility(View.VISIBLE);
        if (statusBar != null) statusBar.reset();
        AppExecutors.io().execute(() -> {
            String markdown;
            boolean truncated = false;
            try (InputStream is = FileUtils.getInputStream(file)) {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[65536];
                int total = 0;
                int n;
                while ((n = is.read(buf)) != -1) {
                    int keep = Math.min(n, PREVIEW_LIMIT - total);
                    if (keep > 0) bos.write(buf, 0, keep);
                    total += n;
                    if (total >= PREVIEW_LIMIT) {
                        truncated = true;
                        break;
                    }
                }
                markdown = new String(bos.toByteArray(), StandardCharsets.UTF_8);
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(this, () -> {
                    progressBar.setVisibility(View.GONE);
                    new ErrorUtil(this).showError(e);
                });
                return;
            }
            String html = MarkdownHtmlRenderer.renderDocument(markdown, displayName, darkTheme);
            File baseDir = resolveBaseDir();
            String baseUrl = null;
            if (baseDir != null) {
                String raw = Uri.fromFile(baseDir).toString();
                baseUrl = raw.endsWith("/") ? raw : raw + "/";
            }
            final String finalBaseUrl = baseUrl;
            final String finalMarkdown = markdown;
            final boolean finalTruncated = truncated;
            AppExecutors.runOnUiIfAlive(this, () -> {
                cachedSource = finalMarkdown;
                cachedTruncated = finalTruncated;
                currentBaseUrl = finalBaseUrl;
                if (webView == null) return;
                webView.getSettings().setAllowFileAccess(baseDir != null);
                webView.loadDataWithBaseURL(finalBaseUrl, html, "text/html", "UTF-8", null);
                EditorLongPressHints.showMinimizeOnlyHint(this, "markdown_preview", R.string.markdown_preview);
                if (finalTruncated) {
                    feedback(R.string.html_source_truncated);
                }
            });
        });
    }

    @Override
    protected String getMinimizeTitle() {
        return MinimizedEditors.composeLabel(this, R.string.markdown_preview, displayName);
    }

    @Override
    public MinimizedEditors.ParkedState createParkedStateForMinimize() {
        minimized = true;
        Bundle state = null;
        if (webView != null) {
            state = new Bundle();
            webView.saveState(state);
        }
        return new ParkedMarkdownState(state, deleteTempOnDestroy ? file : null);
    }

    private static final class ParkedMarkdownState implements MinimizedEditors.ParkedState {
        final Bundle webViewState;
        final File tempFile;

        ParkedMarkdownState(Bundle webViewState, File tempFile) {
            this.webViewState = webViewState;
            this.tempFile = tempFile;
        }

        @Override
        public void discard() {
            if (tempFile != null) {
                //noinspection ResultOfMethodCallIgnored
                tempFile.delete();
            }
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(Menu.NONE, MENU_EDIT, Menu.NONE, R.string.edit);
        if (!fromEditor) {
            menu.add(Menu.NONE, MENU_REFRESH, Menu.NONE, R.string.html_menu_refresh);
        }
        menu.add(Menu.NONE, MENU_SOURCE, Menu.NONE, R.string.html_menu_view_source);
        menu.add(Menu.NONE, MENU_OPEN_EXTERNAL, Menu.NONE, R.string.open_with);
        if (toolbar != null) {
            PopupMenus.installOverflowButtonLongClick(toolbar,
                    () -> MinimizedEditors.minimize(this, getMinimizeTitle()));
        }
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        switch (item.getItemId()) {
            case MENU_EDIT -> {
                if (fromEditor) {
                    finish();
                } else {
                    openInEditor();
                }
                return true;
            }
            case MENU_REFRESH -> {
                loadAndRender();
                return true;
            }
            case MENU_SOURCE -> {
                showSourceDialog();
                return true;
            }
            case MENU_OPEN_EXTERNAL -> {
                openFileExternally();
                return true;
            }
            default -> {
                return super.onOptionsItemSelected(item);
            }
        }
    }

    private void openInEditor() {
        if (file == null) return;
        Intent intent = new Intent(this, TextEditorActivity.class)
                .putExtra("path", file.getAbsolutePath());
        if (originalPath != null && !originalPath.isEmpty()
                && !originalPath.equals(file.getAbsolutePath())) {
            intent.putExtra("rootOriginalPath", originalPath);
        }
        startActivity(intent);
    }

    private void openFileExternally() {
        File target = file;
        if (originalPath != null && !originalPath.isEmpty()) {
            File orig = new File(originalPath);
            if (orig.isFile() && orig.canRead()) target = orig;
        }
        if (target == null || !target.isFile()) {
            feedback(R.string.cannot_open_item);
            return;
        }
        try {
            Uri uri = FileProvider.getUriForFile(this,
                    "io.github.abdurazaaqmohammed.MPManager.provider", target);
            startActivity(Intent.createChooser(new Intent(Intent.ACTION_VIEW)
                            .setDataAndType(uri, "text/markdown")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                    getString(R.string.open_with)));
        } catch (Exception e) {
            feedback(R.string.no_apps_found);
        }
    }

    private void openUriExternally(Uri uri) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (Exception e) {
            feedback(R.string.no_apps_found);
        }
    }

    private void showSourceDialog() {
        if (cachedSource == null) {
            loadAndRender();
            return;
        }
        String source = cachedTruncated
                ? cachedSource + "\n\n[… " + getString(R.string.html_source_truncated) + " …]"
                : cachedSource;
        var builder = BaseDialog.builder(this);
        android.content.Context dialogContext = builder.getContext();
        TextView tv = new TextView(dialogContext);
        tv.setText(source);
        tv.setTextIsSelectable(true);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextSize(12);
        int pad = dpPx(16);
        tv.setPadding(pad, pad, pad, pad);
        NestedScrollView sv = KeyboardUtil.boundedScroll(dialogContext, tv);
        int backgroundInset = Extensions.dp2px(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset)
                .setTitle(getString(R.string.html_menu_view_source) + ": " + displayName)
                .setView(sv)
                .setPositiveButton(android.R.string.ok, null);
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
    }


    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(getString(resId));
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
        }
        if (deleteTempOnDestroy && !minimized && isFinishing() && file != null) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
        super.onDestroy();
    }
}

package io.github.abdurazaaqmohammed.ui.editor.html;

import io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.ConsoleMessage;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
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
import io.github.abdurazaaqmohammed.ui.common.theme.ThemePackEditorColors;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.codehasan.colorpicker.extensions.Extensions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Built-in HTML preview backed by the system {@link WebView} (no external engine).
 * <p>
 * SECURITY: the document is untrusted content. The WebView is hardened as much as
 * possible — JavaScript, cookies, storage, geolocation, content access and
 * cross-origin file access are all off, external links leave the app, and a
 * prominent warning must be acknowledged before every file is rendered. Still,
 * a vulnerable renderer can be exploited by a malicious page, especially on
 * older Android versions whose system WebView no longer receives security
 * updates: the renderer itself is the attack surface and no setting can fix a
 * hole inside it. File access is enabled only for the render because local
 * pages load sibling images/css/frames via file:// URLs, which is the one
 * concession needed to "load everything properly".
 */
public class HtmlViewerActivity extends BaseActivity {

    /** Absolute path of the (already staged/readable) HTML file. */
    public static final String EXTRA_PATH = "htmlPath";
    /** Name to display in the title bar. */
    public static final String EXTRA_NAME = "htmlName";

    private static final int MENU_REFRESH = 1;
    private static final int MENU_SOURCE = 2;
    private static final int MENU_OPEN_TEXT = 3;
    private static final int MENU_OPEN_EXTERNAL = 4;
    private static final int SOURCE_PREVIEW_LIMIT = 2 * 1024 * 1024;

    private Toolbar toolbar;
    private WebView webView;
    private ProgressBar progressBar;
    private File file;
    private String displayName;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        String path = getIntent().getStringExtra(EXTRA_PATH);
        file = path != null ? new File(path) : null;
        displayName = getIntent().getStringExtra(EXTRA_NAME);
        if (displayName == null || displayName.isEmpty()) {
            displayName = file != null ? file.getName() : "HTML";
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        toolbar = new Toolbar(this);
        toolbar.setTitle(displayName);
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        root.addView(toolbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        root.addView(progressBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dpPx(3)));

        webView = new WebView(this);
        root.addView(webView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        setSupportActionBar(toolbar);
        toolbar.setNavigationOnClickListener(v -> handleBack());

        configureWebView();

        if (file == null || !file.isFile()) {
            feedback(R.string.cannot_open_item);
            finish();
            return;
        }
        ParkedHtmlState parked = takeParkedState(ParkedHtmlState.class);
        if (parked != null && parked.warningAccepted) {
            warningAccepted = true;
            if (parked.webViewState != null && webView != null) {
                webView.getSettings().setAllowFileAccess(true);
                webView.restoreState(parked.webViewState);
            } else {
                startLoad();
            }
            return;
        }
        showSecurityWarningThenLoad();
    }

    private boolean warningAccepted;

    private void configureWebView() {
        WebSettings s = webView.getSettings();
        // Least-privileged settings a local document can still render under.
        s.setJavaScriptEnabled(false);
        s.setAllowContentAccess(false);
        s.setAllowFileAccessFromFileURLs(false);
        s.setAllowUniversalAccessFromFileURLs(false);
        s.setSaveFormData(false);
        s.setGeolocationEnabled(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        if (Build.VERSION.SDK_INT >= 26) s.setSafeBrowsingEnabled(true);
        // The WebView debug flag follows the app's debuggable flag and is
        // process-global: without this, on a debug build any app sharing the
        // renderer sandbox could attach DevTools to this untrusted page.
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
            surfaceColor = ThemeRegistry.isSystemNightMode(this) ? 0xFF1C1B1F : Color.WHITE;
        }
        webView.setBackgroundColor(surfaceColor);
        configureWebViewDarkening(s, ThemePackEditorColors.isColorDark(surfaceColor));

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                progressBar.setVisibility(LinearLayout.VISIBLE);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                progressBar.setVisibility(LinearLayout.GONE);
            }

            @Override
            @SuppressWarnings("deprecation")
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                // Pre-API 24 devices only see this overload.
                return shouldOverrideUrlLoading(view, url, null);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return shouldOverrideUrlLoading(view, request.getUrl().toString(), request.getUrl());
            }

            private boolean shouldOverrideUrlLoading(WebView view, String url, Uri resolved) {
                // Our document (file://) and WebView-internal schemes stay inside
                // the viewer; anything else (http, mailto, intent:, …) leaves the app.
                if (url.startsWith("file://") || url.startsWith("about:")
                        || url.startsWith("data:") || url.startsWith("blob:")) {
                    return false;
                }
                try {
                    openInExternalApp(resolved != null ? resolved : Uri.parse(url));
                } catch (Exception e) {
                    // Malformed or unroutable target: just block it.
                }
                return true;
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request != null && !request.isForMainFrame()) return;
                String desc = Build.VERSION.SDK_INT >= 24 ? String.valueOf(error.getDescription()) : "";
                feedback(getString(R.string.cannot_open_item) + (desc.isEmpty() ? "" : ": " + desc));
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progressBar.setProgress(newProgress);
                if (newProgress >= 100) progressBar.setVisibility(LinearLayout.GONE);
            }

            @Override
            public boolean onConsoleMessage(ConsoleMessage consoleMessage) {
                // Console output is attacker-controlled; drop it.
                return true;
            }
        });
    }

    /**
     * Renders from a file:// URL. File access is only switched on for this
     * document's lifetime (see class javadoc) so sibling images/css/frames
     * referenced by the page resolve.
     */
    private void startLoad() {
        File dir = file.getParentFile();
        if (dir == null) dir = new File("/");
        try {
            webView.getSettings().setAllowFileAccess(true);
            webView.loadUrl(encodeFileUri(dir) + "/" + Uri.encode(file.getName()));
            EditorLongPressHints.showMinimizeOnlyHint(this, "html_viewer", R.string.html_viewer);
        } catch (Exception e) {
            new ErrorUtil(this).showError(e);
        }
    }

    private static String encodeFileUri(File f) {
        return Uri.fromFile(f).toString().replace(" ", "%20");
    }

    private void showSecurityWarningThenLoad() {
        applyChrome(DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.html_warning_title)
                .setMessage(R.string.html_warning_message)
                .setCancelable(false)
                .setNegativeButton(android.R.string.cancel, (d, w) -> finish())
                .setPositiveButton(R.string.html_warn_proceed, (d, w) -> {
                    warningAccepted = true;
                    startLoad();
                })));
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    // Match AlertDialogLayout's minimum-height lookup through a one-child panel.
    private static int minimumHeight(View view) {
        if (view.getMinimumHeight() > 0) return view.getMinimumHeight();
        if (view instanceof ViewGroup group && group.getChildCount() == 1) {
            return minimumHeight(group.getChildAt(0));
        }
        return 0;
    }

    private void handleBack() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else finish();
    }

    @Override
    protected String getMinimizeTitle() {
        return MinimizedEditors.composeLabel(this, R.string.html_viewer, displayName);
    }

    @Override
    public MinimizedEditors.ParkedState createParkedStateForMinimize() {
        Bundle state = null;
        if (warningAccepted && webView != null) {
            state = new Bundle();
            webView.saveState(state);
        }
        return new ParkedHtmlState(warningAccepted, state);
    }

    private static final class ParkedHtmlState implements MinimizedEditors.ParkedState {
        final boolean warningAccepted;
        final Bundle webViewState;

        ParkedHtmlState(boolean warningAccepted, Bundle webViewState) {
            this.warningAccepted = warningAccepted;
            this.webViewState = webViewState;
        }

        @Override
        public void discard() {
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(Menu.NONE, MENU_REFRESH, Menu.NONE, R.string.html_menu_refresh);
        menu.add(Menu.NONE, MENU_SOURCE, Menu.NONE, R.string.html_menu_view_source);
        menu.add(Menu.NONE, MENU_OPEN_TEXT, Menu.NONE, R.string.open_as_text);
        menu.add(Menu.NONE, MENU_OPEN_EXTERNAL, Menu.NONE, R.string.html_menu_open_external);
        if (toolbar != null) {
            PopupMenus.installOverflowButtonLongClick(toolbar,
                    () -> MinimizedEditors.minimize(this, getMinimizeTitle()));
        }
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        switch (item.getItemId()) {
            case MENU_REFRESH:
                startLoad();
                return true;
            case MENU_SOURCE:
                showSourceDialog();
                return true;
            case MENU_OPEN_TEXT:
                startActivity(new Intent(this, TextEditorActivity.class)
                        .putExtra("path", file.getAbsolutePath()));
                return true;
            case MENU_OPEN_EXTERNAL:
                openExternally();
                return true;
            default:
                return super.onOptionsItemSelected(item);
        }
    }

    private void openExternally() {
        try {
            Uri uri = FileProvider.getUriForFile(this,
                    "io.github.abdurazaaqmohammed.MPManager.provider", file);
            openInExternalApp(uri);
        } catch (Exception e) {
            new ErrorUtil(this).showError(e);
        }
    }

    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(getString(resId));
    }

    private void openInExternalApp(Uri uri) {
        try {
            startActivity(Intent.createChooser(new Intent(Intent.ACTION_VIEW)
                            .setDataAndType(uri, "text/html")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                    getString(R.string.open_with)));
        } catch (Exception e) {
            feedback(R.string.no_apps_found);
        }
    }

    /**
     * Shows the raw file bytes as text. Reads straight from disk instead of the
     * WebView DOM so it works with JavaScript disabled.
     */
    private void showSourceDialog() {
        AppExecutors.io().execute(() -> {
            String text;
            boolean truncated = false;
            try (InputStream is = FileUtils.getInputStream(file)) {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[65536];
                int n;
                int total = 0;
                while ((n = is.read(buf)) != -1) {
                    int keep = Math.min(n, SOURCE_PREVIEW_LIMIT - total);
                    bos.write(buf, 0, keep);
                    total += n;
                    if (total >= SOURCE_PREVIEW_LIMIT) {
                        truncated = true;
                        break;
                    }
                }
                text = new String(bos.toByteArray(), StandardCharsets.UTF_8);
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(HtmlViewerActivity.this, () -> new ErrorUtil(this).showError(e));
                return;
            }
            if (truncated) text = text + "\n\n[… " + getString(R.string.html_source_truncated) + " …]";
            final String source = text;
            AppExecutors.runOnUiIfAlive(HtmlViewerActivity.this, () -> {
                var builder = BaseDialog.builder(this);
                android.content.Context dialogContext = builder.getContext();
                TextView tv = new TextView(dialogContext);
                tv.setText(source);
                tv.setTextIsSelectable(true);
                tv.setTypeface(Typeface.MONOSPACE);
                tv.setTextSize(12);
                int pad = dpPx(16);
                tv.setPadding(pad, pad, pad, pad);
                // AppCompat replaces custom-view LayoutParams during attachment.
                // Bound measurement instead (55% cap, 48dp minimum viewport,
                // button-panel aware), as in HardeningDialog.
                NestedScrollView sv = new NestedScrollView(dialogContext) {
                    @Override
                    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                        int cap55 = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
                        int maxHeight = cap55;
                        if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                            int available = MeasureSpec.getSize(heightMeasureSpec);
                            View buttons = getRootView().findViewById(androidx.appcompat.R.id.buttonPanel);
                            if (buttons != null && buttons.getVisibility() != View.GONE) {
                                available -= Math.max(0, buttons.getMeasuredHeight() - minimumHeight(buttons));
                            }
                            maxHeight = Math.min(maxHeight, Math.max(0, available));
                        }
                        int minViewport = Math.min(Extensions.dp2px(getContext(), 48),
                                Math.max(1, cap55));
                        maxHeight = Math.max(maxHeight, minViewport);
                        super.onMeasure(widthMeasureSpec,
                                MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
                    }
                };
                sv.setFillViewport(false);
                sv.addView(tv, new NestedScrollView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                int backgroundInset = Extensions.dp2px(dialogContext, 24);
                builder.setBackgroundInsetTop(backgroundInset)
                        .setBackgroundInsetBottom(backgroundInset)
                        .setTitle(getString(R.string.html_menu_view_source) + ": " + displayName)
                        .setView(sv)
                        .setPositiveButton(android.R.string.ok, null);
                AlertDialog dialog = DialogUtil.showHorizontal(builder);
                TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
                if (title != null) AppFont.applyTo(title);
                AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
            });
        });
    }

    @SuppressWarnings("deprecation")
    private static void configureWebViewDarkening(WebSettings settings, boolean dark) {
        if (Build.VERSION.SDK_INT >= 33) {
            settings.setAlgorithmicDarkeningAllowed(dark);
        } else if (Build.VERSION.SDK_INT >= 29 && dark) {
            settings.setForceDark(WebSettings.FORCE_DARK_ON);
        }
    }

    @Override
    public void onBackPressed() {
        handleBack();
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
        }
        super.onDestroy();
    }
}

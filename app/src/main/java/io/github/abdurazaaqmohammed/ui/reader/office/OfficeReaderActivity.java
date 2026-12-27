package io.github.abdurazaaqmohammed.ui.reader.office;

import android.annotation.SuppressLint;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;
import io.github.abdurazaaqmohammed.ui.reader.book.UnifiedReaderActivity;

/**
 * Dedicated read-only preview for xlsx/pptx. One WebView, HTML units served
 * over a fake https origin, colors taken from the app theme so the page
 * follows the software theme.
 *
 * <p>NOTE: This page uses no scaffold. The scaffold table covers the
 * Settings, Form, and List page types. This viewer page has no matching
 * scaffold. The chrome mirrors UnifiedReaderActivity.</p>
 */
public class OfficeReaderActivity extends BaseActivity {

    public static final String EXTRA_FILE_PATH = "office_file_path";
    public static final String EXTRA_FILE_NAME = "office_file_name";
    private static final String UNIT_PREFIX = "https://office.invalid/unit/";

    private ReaderEngine engine;
    private WebView webView;
    private ProgressBar loadingBar;
    private TextView unitLabel;
    private MaterialButton prevButton;
    private MaterialButton nextButton;
    private TextView statusText;
    private Toolbar chromeToolbar;
    private LinearLayout chromeBottomBar;
    private File bookFile;
    private String displayName;
    private int currentUnit;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String path = getIntent().getStringExtra(EXTRA_FILE_PATH);
        displayName = getIntent().getStringExtra(EXTRA_FILE_NAME);
        bookFile = path != null ? new File(path) : null;
        logOffice("OfficeReader.onCreate name=%s", displayName);

        if (savedInstanceState != null) {
            currentUnit = savedInstanceState.getInt("unit", 0);
        }

        buildUi();
        if (bookFile == null || !bookFile.isFile() || bookFile.length() == 0) {
            fail("File missing or empty: " + path);
            return;
        }
        loadAsync();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putInt("unit", currentUnit);
        super.onSaveInstanceState(outState);
    }

    @Override
    public void onBackPressed() {
        // Always leave through finish(); no reader-internal back stack.
        finish();
    }

    // ---------- UI construction ----------

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        root.addView(column, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        Toolbar toolbar = new Toolbar(this);
        chromeToolbar = toolbar;
        toolbar.setTitle(displayName != null ? displayName : getString(R.string.office_preview));
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        column.addView(toolbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        loadingBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        loadingBar.setIndeterminate(true);
        loadingBar.setVisibility(View.GONE);
        column.addView(loadingBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3)));

        FrameLayout content = new FrameLayout(this);
        column.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        webView = new WebView(this);
        WebSettings webSettings = webView.getSettings();
        webSettings.setJavaScriptEnabled(false);
        webSettings.setAllowFileAccess(false);
        webSettings.setAllowContentAccess(false);
        webSettings.setBlockNetworkLoads(true);
        webView.setWebViewClient(new WebViewClient() {
            @Override
            @Nullable
            public WebResourceResponse shouldInterceptRequest(WebView view,
                    WebResourceRequest request) {
                return serveUnit(request);
            }
        });
        content.addView(webView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        statusText = new TextView(this);
        statusText.setTextSize(14);
        AppFont.applyTo(statusText);
        statusText.setPadding(dp(16), dp(24), dp(16), dp(24));
        statusText.setVisibility(View.GONE);
        content.addView(statusText, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP));

        LinearLayout bottomBar = buildBottomBar();
        chromeBottomBar = bottomBar;
        column.addView(bottomBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(root);
        setSupportActionBar(toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        applyTheme();
    }

    private LinearLayout buildBottomBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        int pad = dp(8);
        bar.setPadding(pad, pad, pad, pad);

        LinearLayout.LayoutParams buttonLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        prevButton = UiButtons.createIcon(this, R.drawable.chevron_left_24px,
                R.string.reader_previous_unit);
        AppFont.applyTo(prevButton);
        prevButton.setOnClickListener(v -> stepUnit(-1));
        bar.addView(prevButton, buttonLp);

        unitLabel = new TextView(this);
        unitLabel.setGravity(Gravity.CENTER);
        unitLabel.setTextSize(15);
        AppFont.applyTo(unitLabel);
        unitLabel.setPadding(dp(8), 0, dp(8), 0);
        unitLabel.setOnClickListener(v -> showUnitPicker());
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        bar.addView(unitLabel, labelLp);

        nextButton = UiButtons.createIcon(this, R.drawable.chevron_right_24px,
                R.string.reader_next_unit);
        AppFont.applyTo(nextButton);
        nextButton.setOnClickListener(v -> stepUnit(1));
        bar.addView(nextButton, buttonLp);
        return bar;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    // ---------- Loading ----------

    private void loadAsync() {
        loadingBar.setVisibility(View.VISIBLE);
        AppExecutors.io().execute(() -> {
            ReaderEngine opened = null;
            Throwable failure = null;
            try {
                opened = ServiceLocator.get().readerEngineFactory().openOffice(bookFile,
                        new File(getCacheDir(), "office-reader"));
            } catch (Exception | LinkageError e) {
                failure = e;
                logOffice("OFFICE-OPEN-FAILED name=%s error=%s: %s",
                        displayName, e.getClass().getSimpleName(), String.valueOf(e.getMessage()));
            }
            ReaderEngine result = opened;
            Throwable failureFinal = failure;
            AppExecutors.mainHandler().post(() -> {
                if (isFinishing() || isDestroyed()) {
                    if (result != null) result.close();
                    return;
                }
                loadingBar.setVisibility(View.GONE);
                if (result == null) {
                    fail(getString(R.string.office_parse_failed)
                            + (failureFinal != null && failureFinal.getMessage() != null
                            ? ": " + failureFinal.getMessage() : ""));
                    return;
                }
                engine = result;
                logOffice("OfficeReader.units=%d", engine.unitCount());
                if (currentUnit >= engine.unitCount()) currentUnit = 0;
                showCurrentUnit();
            });
        });
    }

    // ---------- Content ----------

    private void showCurrentUnit() {
        if (engine == null) return;
        updateUnitBar();
        webView.setVisibility(View.VISIBLE);
        webView.loadUrl(UNIT_PREFIX + currentUnit + ".html");
    }

    private void updateUnitBar() {
        int count = engine.unitCount();
        List<ReaderEngine.TocEntry> toc = engine.toc();
        String title = toc != null && currentUnit < toc.size()
                ? toc.get(currentUnit).title : "#" + (currentUnit + 1);
        unitLabel.setText(title + " (" + (currentUnit + 1) + "/" + count + ")");
        boolean multi = count > 1;
        prevButton.setEnabled(multi && currentUnit > 0);
        nextButton.setEnabled(multi && currentUnit < count - 1);
    }

    private void stepUnit(int delta) {
        if (engine == null) return;
        int target = currentUnit + delta;
        if (target < 0 || target >= engine.unitCount()) return;
        currentUnit = target;
        showCurrentUnit();
    }

    /** Dialog listing every sheet/slide for direct jumps. */
    private void showUnitPicker() {
        if (engine == null || engine.unitCount() < 2) return;
        List<ReaderEngine.TocEntry> toc = engine.toc();
        String[] titles = new String[toc.size()];
        for (int i = 0; i < titles.length; i++) titles[i] = toc.get(i).title;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        builder.setTitle(displayName)
                .setItems(titles, (dialog, which) -> {
                    currentUnit = which;
                    showCurrentUnit();
                });
        DialogUtil.showHorizontal(builder);
    }

    // ---------- Theme ----------

    /** Chrome and WebView follow the app theme, not the reader palette. */
    private void applyTheme() {
        int bg = MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorSurface, Color.WHITE);
        int fg = MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
        webView.setBackgroundColor(bg);
        unitLabel.setTextColor(fg);
        statusText.setTextColor(fg);
        chromeToolbar.setTitleTextColor(fg);
        chromeToolbar.setBackgroundColor(bg);
        chromeBottomBar.setBackgroundColor(bg);
        if (chromeToolbar.getNavigationIcon() != null) {
            chromeToolbar.getNavigationIcon().mutate().setTintList(
                    android.content.res.ColorStateList.valueOf(fg));
        }
        prevButton.setTextColor(fg);
        nextButton.setTextColor(fg);
        loadingBar.getIndeterminateDrawable().setTint(fg);
    }

    // ---------- HTML serving ----------

    private WebResourceResponse serveUnit(WebResourceRequest request) {
        String url = request.getUrl().toString();
        if (!url.startsWith(UNIT_PREFIX)) return null;
        File file = unitForUrl(url);
        if (file == null) return null;
        try {
            String html = new String(io.github.abdurazaaqmohammed.app.ServiceLocator.get()
                    .readerStoreRepository().readBytes(file), StandardCharsets.UTF_8);
            String styled = html.replace("<!--READER_STYLE-->", appThemeCss());
            InputStream in = new ByteArrayInputStream(styled.getBytes(StandardCharsets.UTF_8));
            return new WebResourceResponse("text/html", "utf-8", 200, "OK",
                    Collections.singletonMap("Content-Security-Policy",
                            "default-src 'none'; style-src 'self' 'unsafe-inline'; "
                                    + "script-src 'none'; connect-src 'none'; img-src 'self' data:; "
                                    + "base-uri 'none'; form-action 'none'"),
                    in);
        } catch (IOException e) {
            logOffice("OfficeReader.serveMiss url=%s", url);
            return null;
        }
    }

    /** Basic document + table style; every color comes from the app theme. */
    private String appThemeCss() {
        int bg = MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorSurface, Color.WHITE);
        int fg = MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
        int muted = MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOutline, 0xFF888888);
        int header = MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorPrimaryContainer, 0xFFEEEEEE);
        return "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                + "<style>"
                + "html,body{margin:0;padding:12px 14px 64px;background:#"
                + io.github.abdurazaaqmohammed.app.ServiceLocator.get().readerDisplayRules().hex(bg) + ";color:#" + io.github.abdurazaaqmohammed.app.ServiceLocator.get().readerDisplayRules().hex(fg)
                + ";font-family:system-ui,sans-serif;font-size:15px;"
                + "overflow-wrap:break-word;}"
                + "table{border-collapse:collapse;max-width:100%;}"
                + "td{border:1px solid #" + io.github.abdurazaaqmohammed.app.ServiceLocator.get().readerDisplayRules().hex(muted)
                + ";padding:6px 10px;overflow-wrap:break-word;}"
                + "tr:first-child td{background:#" + io.github.abdurazaaqmohammed.app.ServiceLocator.get().readerDisplayRules().hex(header)
                + ";font-weight:600;}"
                + "</style>";
    }

    private File unitForUrl(String url) {
        if (engine == null || !url.startsWith(UNIT_PREFIX)) return null;
        String tail = url.substring(UNIT_PREFIX.length());
        int dot = tail.lastIndexOf('.');
        if (dot <= 0) return null;
        int unit;
        try {
            unit = Integer.parseInt(tail.substring(0, dot));
        } catch (NumberFormatException e) {
            return null;
        }
        if (unit < 0 || unit >= engine.unitCount()) return null;
        try {
            return engine.chapterFile(unit);
        } catch (Exception e) {
            return null;
        }
    }
    private void logOffice(String format, Object... args) {
        ServiceLocator.get().readerEngineFactory().logOfficeDiagnostic(String.format(Locale.ROOT, format, args));
    }

    // ---------- Failure ----------

    private void fail(String message) {
        logOffice("OfficeReader.FAIL name=%s reason=%s", displayName, message);
        webView.setVisibility(View.GONE);
        statusText.setVisibility(View.VISIBLE);
        statusText.setText(getString(R.string.office_cannot_preview) + "\n" + message);
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
            webView = null;
        }
        if (engine != null) {
            engine.close();
            engine = null;
        }
        super.onDestroy();
    }
}

package io.github.abdurazaaqmohammed.ui.viewer;

import android.annotation.SuppressLint;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.FileProvider;

import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.reader.OfficeDocEngine;
import io.github.abdurazaaqmohammed.feature.reader.OfficeDiagnosticLog;
import io.github.abdurazaaqmohammed.feature.reader.ReaderEngine;
import io.github.abdurazaaqmohammed.feature.reader.ReaderSettings;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Dedicated read-only preview for xlsx/pptx. Layout mirrors the unified
 * reader chrome (toolbar, hairline progress, content, bottom unit bar) but
 * stays intentionally independent: one engine, two content views, theme
 * from {@link ReaderSettings}, and every failure rendered in-page.
 *
 * <p>HTML mode serves engine unit files over a fake https origin and injects
 * the shared reading style; image mode renders snapshots through
 * {@link OfficeHtmlRasterizer} into a {@link PdfZoomImageView} with the same
 * night filter the PDF pager uses.</p>
 */
public class OfficeReaderActivity extends BaseActivity {

    public static final String EXTRA_FILE_PATH = "office_file_path";
    public static final String EXTRA_FILE_NAME = "office_file_name";
    private static final String UNIT_ORIGIN = "https://office.invalid";
    private static final String UNIT_PREFIX = UNIT_ORIGIN + "/unit/";
    /** Luminance threshold for the night filter on page images. */
    private static final double DARK_LUMINANCE = 0.35;

    private OfficeDocEngine engine;
    private ReaderSettings settings;
    private WebView webView;
    private PdfZoomImageView pageImage;
    private ProgressBar loadingBar;
    private ProgressBar imageProgress;
    private TextView unitLabel;
    private Button prevButton;
    private Button nextButton;
    private TextView statusText;
    private View themeButton;
    private View modeButton;
    private View exportButton;
    private boolean imageMode;
    private File bookFile;
    private String displayName;
    private int currentUnit;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String path = getIntent().getStringExtra(EXTRA_FILE_PATH);
        displayName = getIntent().getStringExtra(EXTRA_FILE_NAME);
        bookFile = path != null ? new File(path) : null;
        OfficeDiagnosticLog.log(this, "OfficeReader.onCreate name=%s path=%s",
                displayName, path);
        settings = new ReaderSettings(
                androidx.preference.PreferenceManager.getDefaultSharedPreferences(this));

        if (savedInstanceState != null) {
            currentUnit = savedInstanceState.getInt("unit", 0);
            imageMode = savedInstanceState.getBoolean("imageMode", false);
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
        outState.putBoolean("imageMode", imageMode);
        super.onSaveInstanceState(outState);
    }

    // ---------- UI construction ----------

    @SuppressLint("SetJavaScriptEnabled")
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
        toolbar.setNavigationOnClickListener(v -> finish());
        column.addView(toolbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        modeButton = toolbarButton(toolbar, R.drawable.image_24px,
                getString(R.string.reader_office_mode_image));
        modeButton.setOnClickListener(v -> toggleImageMode());
        exportButton = toolbarButton(toolbar, R.drawable.baseline_compare_24,
                getString(R.string.reader_office_export_image));
        exportButton.setOnClickListener(v -> exportPageImage());
        themeButton = toolbarButton(toolbar, R.drawable.baseline_compare_24,
                getString(R.string.reader_theme));
        themeButton.setOnClickListener(v -> cycleTheme());

        loadingBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        loadingBar.setIndeterminate(true);
        loadingBar.setVisibility(View.GONE);
        column.addView(loadingBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3)));

        FrameLayout content = new FrameLayout(this);
        column.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        webView = new WebView(this);
        webView.setVisibility(View.GONE);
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

        pageImage = new PdfZoomImageView(this);
        pageImage.setVisibility(View.GONE);
        content.addView(pageImage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        imageProgress = new ProgressBar(this);
        imageProgress.setIndeterminate(true);
        imageProgress.setVisibility(View.GONE);
        FrameLayout.LayoutParams progressLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER);
        content.addView(imageProgress, progressLp);

        statusText = new TextView(this);
        statusText.setTextSize(14);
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
    }

    /** Adds one 48dp-minimum icon button to the toolbar's end corner. */
    private View toolbarButton(Toolbar toolbar, int iconRes, String description) {
        com.google.android.material.button.MaterialButton button =
                io.github.abdurazaaqmohammed.ui.common.util.UiButtons.createIcon(
                        this, iconRes, description);
        int size = dp(48);
        Toolbar.LayoutParams lp = new Toolbar.LayoutParams(size, size);
        lp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        toolbar.addView(button, lp);
        return button;
    }

    private LinearLayout buildBottomBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        int pad = dp(8);
        bar.setPadding(pad, pad, pad, pad);

        LinearLayout.LayoutParams buttonLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        prevButton = new Button(this);
        prevButton.setText("\u25C0");
        prevButton.setContentDescription(getString(R.string.reader_previous_unit));
        prevButton.setOnClickListener(v -> stepUnit(-1));
        bar.addView(prevButton, buttonLp);

        unitLabel = new TextView(this);
        unitLabel.setGravity(Gravity.CENTER);
        unitLabel.setTextSize(15);
        unitLabel.setPadding(dp(8), 0, dp(8), 0);
        unitLabel.setOnClickListener(v -> showUnitPicker());
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        bar.addView(unitLabel, labelLp);

        nextButton = new Button(this);
        nextButton.setText("\u25B6");
        nextButton.setContentDescription(getString(R.string.reader_next_unit));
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
            OfficeDocEngine opened = null;
            Throwable failure = null;
            try {
                opened = OfficeDocEngine.open(bookFile,
                        new File(getCacheDir(), "office-reader"));
            } catch (Exception | LinkageError e) {
                failure = e;
                OfficeDiagnosticLog.log(this, "OFFICE-OPEN-FAILED %s: %s",
                        displayName, android.util.Log.getStackTraceString(e));
            }
            OfficeDocEngine result = opened;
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
                OfficeDiagnosticLog.log(this, "OfficeReader.units=%d", engine.unitCount());
                if (currentUnit >= engine.unitCount()) currentUnit = 0;
                applyTheme();
                showCurrentUnit();
            });
        });
    }

    // ---------- Content ----------

    private void showCurrentUnit() {
        if (engine == null) return;
        updateUnitBar();
        if (imageMode) {
            renderImageMode();
        } else {
            webView.setVisibility(View.VISIBLE);
            pageImage.setVisibility(View.GONE);
            imageProgress.setVisibility(View.GONE);
            webView.loadUrl(UNIT_PREFIX + currentUnit + ".html");
        }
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
        com.google.android.material.dialog.MaterialAlertDialogBuilder builder =
                new com.google.android.material.dialog.MaterialAlertDialogBuilder(this);
        builder.setTitle(displayName)
                .setItems(titles, (dialog, which) -> {
                    currentUnit = which;
                    showCurrentUnit();
                })
                .show();
    }

    // ---------- View modes ----------

    private void toggleImageMode() {
        imageMode = !imageMode;
        applyTheme();
        showCurrentUnit();
    }

    /** Renders the current unit snapshot and applies the palette filter. */
    private void renderImageMode() {
        webView.setVisibility(View.GONE);
        pageImage.setVisibility(View.GONE);
        imageProgress.setVisibility(View.VISIBLE);
        int width = getResources().getDisplayMetrics().widthPixels;
        AppExecutors.io().execute(() -> {
            Bitmap bitmap = null;
            try {
                bitmap = engine.renderPageImage(currentUnit, width);
            } catch (Exception e) {
                OfficeDiagnosticLog.log(this, "OfficeReader.renderFail unit=%d: %s",
                        currentUnit, e.toString());
            }
            Bitmap result = bitmap;
            AppExecutors.mainHandler().post(() -> {
                if (isFinishing() || isDestroyed() || engine == null) {
                    if (result != null) result.recycle();
                    return;
                }
                imageProgress.setVisibility(View.GONE);
                if (result == null) {
                    fail(getString(R.string.reader_office_export_failed));
                    return;
                }
                pageImage.setVisibility(View.VISIBLE);
                pageImage.setImageBitmap(result);
                pageImage.setNightMode(isDarkPalette());
                pageImage.resetZoom();
            });
        });
    }

    // ---------- Theme ----------

    // Chrome views kept for palette application.
    private Toolbar chromeToolbar;
    private LinearLayout chromeBottomBar;

    private void applyTheme() {
        ReaderSettings.Palette palette = themePalette();
        webView.setBackgroundColor(palette.background);
        pageImage.setBackgroundColor(palette.background);
        unitLabel.setTextColor(palette.foreground);
        statusText.setTextColor(palette.foreground);
        pageImage.setNightMode(isDarkPalette());
        chromeToolbar.setTitleTextColor(palette.foreground);
        chromeToolbar.setBackgroundColor(palette.background);
        chromeBottomBar.setBackgroundColor(palette.background);
        chromeToolbar.getNavigationIcon().mutate().setTintList(
                android.content.res.ColorStateList.valueOf(palette.foreground));
        prevButton.setTextColor(palette.foreground);
        nextButton.setTextColor(palette.foreground);
        loadingBar.getIndeterminateDrawable().setTint(palette.foreground);
        // Icon buttons: tint the icons toward the palette foreground.
        for (View button : new View[]{themeButton, modeButton, exportButton}) {
            if (button instanceof com.google.android.material.button.MaterialButton mb) {
                mb.setIconTint(android.content.res.ColorStateList.valueOf(palette.foreground));
            }
        }
    }

    /** Shared reader palette honoring the theme cycle and system night. */
    private ReaderSettings.Palette themePalette() {
        ReaderSettings.Palette base = settings.palette(ThemeRegistry.isDarkTheme(this));
        if (settings.themeMode() == ReaderSettings.ThemeMode.SYSTEM
                && ThemePacks.active(this) != null) {
            int bg = ThemeRegistry.packColor(this, "colorSurface", base.background);
            int fg = ThemeRegistry.packColor(this, "colorOnSurface", base.foreground);
            int muted = ThemeRegistry.packColor(this, "colorOnSurfaceVariant", base.muted);
            int link = ThemeRegistry.packColor(this, "colorPrimary", base.link);
            int selection = ThemeRegistry.packColor(this, "colorPrimaryContainer", base.selection);
            return new ReaderSettings.Palette(bg, fg, muted, link, selection);
        }
        return base;
    }

    private boolean isDarkPalette() {
        ReaderSettings.Palette palette = themePalette();
        int r = Color.red(palette.background);
        int g = Color.green(palette.background);
        int b = Color.blue(palette.background);
        return (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255.0 < DARK_LUMINANCE;
    }

    /** DAY -> SEPIA -> CONSOLE -> NIGHT -> DAY, persisted in the reader pref. */
    private void cycleTheme() {
        ReaderSettings.ThemeMode next;
        switch (settings.themeMode()) {
            case DAY: next = ReaderSettings.ThemeMode.SEPIA; break;
            case SEPIA: next = ReaderSettings.ThemeMode.CONSOLE; break;
            case CONSOLE: next = ReaderSettings.ThemeMode.NIGHT; break;
            default: next = ReaderSettings.ThemeMode.DAY; break;
        }
        settings.setThemeMode(next);
        applyTheme();
        if (!imageMode) {
            // Reload the current unit so the injected stylesheet updates.
            webView.loadUrl(UNIT_PREFIX + currentUnit + ".html");
        }
    }

    // ---------- HTML serving ----------

    private WebResourceResponse serveUnit(WebResourceRequest request) {
        String url = request.getUrl().toString();
        if (!url.startsWith(UNIT_PREFIX)) return null;
        File file = unitForUrl(url);
        if (file == null) return null;
        try {
            String html = new String(java.nio.file.Files.readAllBytes(file.toPath()),
                    StandardCharsets.UTF_8);
            String styled = html.replace("<!--READER_STYLE-->",
                    settings.readingStyle(themePalette()) + officeTableCss());
            InputStream in = new ByteArrayInputStream(styled.getBytes(StandardCharsets.UTF_8));
            return new WebResourceResponse("text/html", "utf-8", 200, "OK",
                    Collections.singletonMap("Content-Security-Policy",
                            "default-src 'none'; style-src 'self' 'unsafe-inline'; "
                                    + "script-src 'none'; connect-src 'none'; img-src 'self' data:; "
                                    + "base-uri 'none'; form-action 'none'"),
                    in);
        } catch (IOException e) {
            OfficeDiagnosticLog.log(this, "OfficeReader.serveMiss url=%s", url);
            return null;
        }
    }

    /** Table polish layered over the shared reading style; palette colors only. */
    private String officeTableCss() {
        ReaderSettings.Palette p = themePalette();
        return "<style>"
                + "table{border-collapse:collapse;max-width:100%;}"
                + "td{border:1px solid #" + ReaderSettings.hex(p.muted)
                + ";padding:6px 10px;overflow-wrap:break-word;}"
                + "tr:first-child td{background:#" + ReaderSettings.hex(p.selection)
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
        return engine.chapterFile(unit);
    }

    // ---------- Export ----------

    /** Exports the current unit snapshot as PNG through the share sheet. */
    private void exportPageImage() {
        if (engine == null) return;
        androidx.appcompat.app.AlertDialog progress =
                new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                        .setMessage(getString(R.string.reader_office_export_running))
                        .show();
        int width = getResources().getDisplayMetrics().widthPixels;
        AppExecutors.io().execute(() -> {
            Bitmap bitmap = null;
            try {
                bitmap = engine.renderPageImage(currentUnit, width);
            } catch (Exception ignored) {
            }
            Bitmap result = bitmap;
            AppExecutors.mainHandler().post(() -> {
                progress.dismiss();
                if (result == null) {
                    fail(getString(R.string.reader_office_export_failed));
                    return;
                }
                shareBitmap(result);
            });
        });
    }

    /** Writes the bitmap to a cache file and opens the share chooser. */
    private void shareBitmap(Bitmap bitmap) {
        try {
            File out = new File(getCacheDir(), "office-export-" + System.nanoTime() + ".png");
            try (FileOutputStream fout = new FileOutputStream(out)) {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fout);
            }
            bitmap.recycle();
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".provider", out);
            Intent intent = new Intent(Intent.ACTION_SEND)
                    .setType("image/png")
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.setClipData(ClipData.newRawUri(uri.toString(), uri));
            startActivity(Intent.createChooser(intent, getString(R.string.share)));
        } catch (Exception e) {
            fail(getString(R.string.reader_office_export_failed));
        }
    }

    // ---------- Failure ----------

    private void fail(String message) {
        OfficeDiagnosticLog.log(this, "OfficeReader.FAIL name=%s reason=%s",
                displayName, message);
        webView.setVisibility(View.GONE);
        pageImage.setVisibility(View.GONE);
        imageProgress.setVisibility(View.GONE);
        statusText.setVisibility(View.VISIBLE);
        statusText.setText(getString(R.string.office_cannot_preview) + "\n" + message);
    }

    @Override
    protected void onDestroy() {
        if (engine != null) {
            engine.close();
            engine = null;
        }
        super.onDestroy();
    }
}

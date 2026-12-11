package io.github.abdurazaaqmohammed.ui.viewer;

import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.preference.PreferenceManager;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.epub.EpubBook;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Built-in EPUB reader.
 *
 * <p>The archive is unpacked into a private cache directory and chapters are
 * rendered by the system WebView with a reading stylesheet injected at load
 * time. Reading order comes from the OPF spine; the last read chapter is
 * remembered per book.</p>
 */
public class EpubReaderActivity extends BaseActivity {

    public static final String EXTRA_FILE_PATH = "epub_file_path";
    public static final String EXTRA_FILE_NAME = "epub_file_name";

    private static final String PREF_PROGRESS_PREFIX = "epub_progress_";

    private File epubFile;
    private String displayName;
    private EpubBook book;
    private int chapterIndex;

    private Toolbar toolbar;
    private WebView webView;
    private ProgressBar progressBar;
    private TextView chapterLabel;
    private Button prevButton;
    private Button nextButton;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        String path = getIntent().getStringExtra(EXTRA_FILE_PATH);
        displayName = getIntent().getStringExtra(EXTRA_FILE_NAME);
        epubFile = path != null ? new File(path) : null;
        if (displayName == null || displayName.isEmpty()) {
            displayName = epubFile != null ? epubFile.getName() : "EPUB";
        }
        prefs = PreferenceManager.getDefaultSharedPreferences(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        toolbar = new Toolbar(this);
        toolbar.setTitle(displayName);
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        root.addView(toolbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setIndeterminate(true);
        root.addView(progressBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3)));

        webView = new WebView(this);
        root.addView(webView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        int pad = dp(12);
        nav.setPadding(pad, dp(4), pad, dp(4));

        prevButton = new Button(this);
        prevButton.setText(R.string.epub_previous);
        prevButton.setAllCaps(false);
        prevButton.setOnClickListener(v -> goToChapter(chapterIndex - 1));

        chapterLabel = new TextView(this);
        chapterLabel.setGravity(android.view.Gravity.CENTER);
        chapterLabel.setTextSize(13f);

        nextButton = new Button(this);
        nextButton.setText(R.string.epub_next);
        nextButton.setAllCaps(false);
        nextButton.setOnClickListener(v -> goToChapter(chapterIndex + 1));

        nav.addView(prevButton, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        nav.addView(chapterLabel, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        nav.addView(nextButton, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(nav, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(root);
        setSupportActionBar(toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        configureWebView();

        if (epubFile == null || !epubFile.isFile()) {
            Toast.makeText(this, R.string.cannot_open_item, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        openBook();
    }

    private void configureWebView() {
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(false);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccess(true);
        settings.setAllowFileAccessFromFileURLs(true);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setSaveFormData(false);
        settings.setGeolocationEnabled(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setSupportZoom(false);
        settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
        settings.setTextZoom(100);
        webView.setBackgroundColor(readerBackground());
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String scheme = uri.getScheme();
                if ("file".equals(scheme)) {
                    String target = uri.getPath();
                    if (target != null && book != null) {
                        for (int i = 0; i < book.chapters.size(); i++) {
                            File chapter = new File(book.rootDir, book.chapters.get(i));
                            if (chapter.getAbsolutePath().equals(target)) {
                                loadChapter(i);
                                return true;
                            }
                        }
                    }
                    return true;
                }
                // http(s), mailto and intent links stay out of the reading surface.
                return true;
            }
        });
    }

    private void openBook() {
        progressBar.setVisibility(View.VISIBLE);
        AppExecutors.io().execute(() -> {
            EpubBook opened;
            try {
                File cache = new File(getCacheDir(), "epub");
                opened = EpubBook.open(epubFile, cache);
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(this, () -> {
                    progressBar.setVisibility(View.GONE);
                    Toast.makeText(this, R.string.epub_open_failed, Toast.LENGTH_LONG).show();
                });
                return;
            }
            AppExecutors.runOnUiIfAlive(this, () -> {
                book = opened;
                progressBar.setVisibility(View.GONE);
                toolbar.setTitle(opened.title);
                toolbar.setSubtitle(displayName);
                int saved = prefs.getInt(progressKey(), 0);
                loadChapter(Math.max(0, Math.min(saved, opened.chapters.size() - 1)));
            });
        });
    }

    private void goToChapter(int index) {
        if (book == null) return;
        if (index < 0 || index >= book.chapters.size()) return;
        loadChapter(index);
    }

    private void loadChapter(int index) {
        if (book == null) return;
        chapterIndex = index;
        chapterLabel.setText(getString(R.string.epub_chapter_progress,
                index + 1, book.chapters.size()));
        prevButton.setEnabled(index > 0);
        nextButton.setEnabled(index < book.chapters.size() - 1);
        prefs.edit().putInt(progressKey(), index).apply();

        File chapter = new File(book.rootDir, book.chapters.get(index));
        AppExecutors.io().execute(() -> {
            File styled;
            try {
                styled = writeStyledChapter(chapter);
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(this, () ->
                        Toast.makeText(this, R.string.cannot_open_item, Toast.LENGTH_SHORT).show());
                return;
            }
            AppExecutors.runOnUiIfAlive(this, () ->
                    webView.loadUrl(Uri.fromFile(styled).toString()));
        });
    }

    /**
     * Writes a copy of the chapter with the reading stylesheet injected, next
     * to the original, so relative images and stylesheets keep resolving.
     * {@code loadDataWithBaseURL} was tried first and cannot read {@code file:}
     * subresources, which left cover pages and every illustration blank.
     */
    private File writeStyledChapter(File chapter) throws Exception {
        String html = readChapter(chapter);
        File styled = new File(chapter.getParentFile(), ".mpm-reader-" + chapter.getName());
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(styled)) {
            out.write(html.getBytes(StandardCharsets.UTF_8));
        }
        return styled;
    }

    private String readChapter(File chapter) throws Exception {
        StringBuilder raw = new StringBuilder();
        try (InputStream in = new FileInputStream(chapter)) {
            byte[] buffer = new byte[16 * 1024];
            int n;
            while ((n = in.read(buffer)) != -1) {
                raw.append(new String(buffer, 0, n, StandardCharsets.UTF_8));
            }
        }
        String html = raw.toString();
        String style = readingStyle();
        String head = html;
        int headEnd = html.toLowerCase(java.util.Locale.ROOT).indexOf("</head>");
        if (headEnd >= 0) {
            return html.substring(0, headEnd) + style + html.substring(headEnd);
        }
        int body = html.toLowerCase(java.util.Locale.ROOT).indexOf("<body");
        if (body >= 0) {
            return html.substring(0, body) + style + html.substring(body);
        }
        return "<html><head>" + style + "</head>" + html;
    }

    private String readingStyle() {
        boolean dark = ThemeRegistry.isDarkTheme(this);
        String background = dark ? "#121212" : "#FAF7F2";
        String foreground = dark ? "#E6E1E5" : "#1F1B16";
        String muted = dark ? "#9E9A9F" : "#6F6459";
        String link = dark ? "#8AB4F8" : "#1565C0";
        return "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                + "<style>"
                + "html,body{margin:0;padding:22px 20px 60px;background:" + background
                + ";color:" + foreground + ";font-family:Georgia,'Noto Serif',serif;"
                + "font-size:18px;line-height:1.65;overflow-wrap:break-word;"
                + "max-width:100%;overflow-x:hidden;}"
                + "img,svg,video{max-width:100%!important;height:auto!important;}"
                + "div,figure,table{max-width:100%!important;box-sizing:border-box;}"
                + "h1,h2,h3{line-height:1.3;}"
                + "a{color:" + link + ";}"
                + "blockquote{margin:1em 0;padding:0 1em;border-left:3px solid " + muted + ";color:" + muted + ";}"
                + "hr{border:0;border-top:1px solid " + muted + ";opacity:.4;}"
                + "::selection{background:" + (dark ? "#4A4458" : "#FFE0B2") + ";}"
                + "</style>";
    }

    private int readerBackground() {
        return ThemeRegistry.isDarkTheme(this) ? 0xFF121212 : 0xFFFAF7F2;
    }

    private String progressKey() {
        return PREF_PROGRESS_PREFIX + epubFile.getAbsolutePath();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}

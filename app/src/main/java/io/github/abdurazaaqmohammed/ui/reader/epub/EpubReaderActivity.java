package io.github.abdurazaaqmohammed.ui.reader.epub;

import android.os.Bundle;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;

import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.util.concurrent.Executor;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.reader.epub.EpubBookPort;
import io.github.abdurazaaqmohammed.domain.reader.settings.KeyValuePrefs;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.ui.reader.book.UnifiedReaderActivity;

/**
 * Legacy built-in EPUB reader. File opening now routes to
 * {@link UnifiedReaderActivity}; this screen stays for its lifecycle tests.
 *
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
    private static final String KEY_SCROLL_Y = "epub_scroll_y";

    private File epubFile;
    private String displayName;
    private volatile EpubBookPort book;
    private int chapterIndex;
    private int pendingScrollY;
    private long openGeneration;
    private long chapterGeneration;
    private boolean destroyed;
    // Package access permits deterministic completion ordering in instrumentation tests.
    Executor bookExecutor = AppExecutors.io();
    Executor chapterExecutor = AppExecutors.io();

    private Toolbar toolbar;
    private WebView webView;
    private ProgressBar progressBar;
    private TextView chapterLabel;
    private MaterialButton prevButton;
    private MaterialButton nextButton;
    private final KeyValuePrefs prefs = ServiceLocator.get().readerKeyValuePrefs();

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            pendingScrollY = savedInstanceState.getInt(KEY_SCROLL_Y, 0);
        }

        String path = getIntent().getStringExtra(EXTRA_FILE_PATH);
        displayName = getIntent().getStringExtra(EXTRA_FILE_NAME);
        epubFile = path != null ? new File(path) : null;
        if (displayName == null || displayName.isEmpty()) {
            displayName = epubFile != null ? epubFile.getName() : "EPUB";
        }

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

        prevButton = UiButtons.create(this, R.string.epub_previous, UiButtons.Variant.PRIMARY);
        prevButton.setOnClickListener(v -> goToChapter(chapterIndex - 1));

        chapterLabel = new TextView(this);
        chapterLabel.setGravity(android.view.Gravity.CENTER);
        chapterLabel.setTextSize(13f);

        nextButton = UiButtons.create(this, R.string.epub_next, UiButtons.Variant.PRIMARY);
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
            MpFeedback.show(this, getString(R.string.cannot_open_item), null);
            finish();
            return;
        }
        openBook();
    }

    private void configureWebView() {
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(false);
        settings.setAllowContentAccess(false);
        // Local content is supplied exclusively by the client's containment-checked interceptor.
        settings.setAllowFileAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setBlockNetworkLoads(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setDomStorageEnabled(false);
        settings.setDatabaseEnabled(false);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setSaveFormData(false);
        settings.setGeolocationEnabled(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setSupportZoom(false);
        settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
        settings.setTextZoom(100);
        webView.setBackgroundColor(readerBackground());
        webView.setWebViewClient(new EpubWebViewClient(() -> book,
                (index, fragment) -> loadChapter(index, fragment)));
    }

    private void openBook() {
        long generation = ++openGeneration;
        ++chapterGeneration;
        EpubBookPort previous = book;
        book = null;
        if (previous != null) AppExecutors.io().execute(previous::close);
        progressBar.setVisibility(View.VISIBLE);
        bookExecutor.execute(() -> {
            EpubBookPort opened;
            try {
                File cache = new File(getCacheDir(), "epub");
                opened = ServiceLocator.get().epubBookPortFactory().open(epubFile, cache);
            } catch (Exception e) {
                AppExecutors.mainHandler().post(() -> {
                    if (!isCurrentOpen(generation)) return;
                    progressBar.setVisibility(View.GONE);
                    MpFeedback.show(this, getString(R.string.epub_open_failed), null);
                });
                return;
            }
            // Always dispatch: a lifecycle-filtered dispatcher would silently drop ownership.
            AppExecutors.mainHandler().post(() -> {
                if (!isCurrentOpen(generation)) {
                    AppExecutors.io().execute(opened::close);
                    return;
                }
                book = opened;
                progressBar.setVisibility(View.GONE);
                toolbar.setTitle(opened.title());
                toolbar.setSubtitle(displayName);
                int saved = prefs.getInt(progressKey(), 0);
                loadChapter(Math.max(0, Math.min(saved, opened.chapters().size() - 1)));
            });
        });
    }

    private boolean isCurrentOpen(long generation) {
        return !destroyed && generation == openGeneration && AppExecutors.isActivityAlive(this);
    }

    private void goToChapter(int index) {
        if (book == null) return;
        if (index < 0 || index >= book.chapters().size()) return;
        loadChapter(index);
    }

    private void loadChapter(int index) {
        loadChapter(index, null);
    }

    private void loadChapter(int index, String fragment) {
        EpubBookPort session = book;
        if (destroyed || session == null || index < 0 || index >= session.chapters().size()) return;
        long generation = ++chapterGeneration;
        chapterIndex = index;
        chapterLabel.setText(getString(R.string.epub_chapter_progress,
                index + 1, session.chapters().size()));
        prevButton.setEnabled(index > 0);
        nextButton.setEnabled(index < session.chapters().size() - 1);
        String style = readingStyle();

        chapterExecutor.execute(() -> {
            File styled;
            String url;
            try {
                styled = session.prepareChapter(index, style);
                url = session.resourceUrl(styled);
            } catch (Exception e) {
                AppExecutors.mainHandler().post(() -> {
                    if (isCurrentChapter(session, generation)) {
                        MpFeedback.show(this, getString(R.string.cannot_open_item), null);
                    }
                });
                return;
            }
            AppExecutors.mainHandler().post(() -> {
                if (!isCurrentChapter(session, generation)) return;
                Uri.Builder uri = Uri.parse(url).buildUpon();
                if (fragment != null) uri.fragment(fragment);
                webView.loadUrl(uri.build().toString());
                prefs.putInt(progressKey(), index);
                if (pendingScrollY > 0) {
                    int targetY = pendingScrollY;
                    pendingScrollY = 0;
                    restoreScrollWhenReady(session, generation, targetY, 0);
                }
            });
        });
    }

    // The restored offset can only land once the chapter has laid out;
    // retry briefly (generation-guarded) until the scroll sticks.
    private void restoreScrollWhenReady(EpubBookPort session, long generation, int targetY, int attempt) {
        if (!isCurrentChapter(session, generation) || webView == null) return;
        int maxScroll = Math.max(0, webView.getContentHeight() - webView.getHeight());
        webView.scrollTo(0, Math.min(targetY, maxScroll));
        if (webView.getScrollY() < targetY && attempt < 50) {
            webView.postDelayed(() -> restoreScrollWhenReady(session, generation, targetY, attempt + 1), 100);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (webView != null) {
            outState.putInt(KEY_SCROLL_Y, webView.getScrollY());
        }
    }

    private boolean isCurrentChapter(EpubBookPort session, long generation) {
        return !destroyed && AppExecutors.isActivityAlive(this) && webView != null
                && book == session && chapterGeneration == generation;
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
        destroyed = true;
        ++openGeneration;
        ++chapterGeneration;
        EpubBookPort closing = book;
        book = null;
        if (webView != null) {
            webView.stopLoading();
            webView.setWebViewClient(new android.webkit.WebViewClient());
            webView.destroy();
            webView = null;
        }
        if (closing != null) AppExecutors.io().execute(closing::close);
        super.onDestroy();
    }
}

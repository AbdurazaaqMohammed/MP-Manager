package io.github.abdurazaaqmohammed.ui.reader.book;

import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.FrameLayout;

import androidx.preference.PreferenceManager;

import java.io.File;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;
import io.github.abdurazaaqmohammed.feature.reader.DjvuEngine;
import io.github.abdurazaaqmohammed.feature.reader.EpubEngine;
import io.github.abdurazaaqmohammed.feature.reader.ImagePageEngine;
import io.github.abdurazaaqmohammed.feature.reader.OfficeDiagnosticLog;
import io.github.abdurazaaqmohammed.feature.reader.PdfPageEngine;
import io.github.abdurazaaqmohammed.feature.reader.TextBookEngine;
import io.github.abdurazaaqmohammed.ui.reader.epub.EpubWebViewClient;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Single authority for the open document session (file, format, settings,
 * store, engine, position and load/open generations) plus engine-open and
 * navigation orchestration. UI controllers read this state rather than
 * keeping their own copies.
 */
public final class ReaderSessionCoordinator {
    private final UnifiedReaderActivity host;

    File bookFile;
    String displayName;
    ReaderFormat format;
    io.github.abdurazaaqmohammed.domain.reader.settings.ReaderSettingsRepository settings = io.github.abdurazaaqmohammed.app.ServiceLocator.get().readerSettingsRepository();
    io.github.abdurazaaqmohammed.domain.reader.library.ReaderStoreRepository store = io.github.abdurazaaqmohammed.app.ServiceLocator.get().readerStoreRepository();
    volatile ReaderEngine engine;
    io.github.abdurazaaqmohammed.domain.reader.library.BookState bookState;
    int currentUnit;
    float currentFraction;
    boolean destroyed;
    long openGeneration;
    long loadGeneration;

    ReaderSessionCoordinator(UnifiedReaderActivity host) {
        this.host = host;
    }

    void openBook() {
        long generation = ++openGeneration;
        ++loadGeneration;
        ReaderEngine previous = engine;
        engine = null;
        if (previous != null) AppExecutors.io().execute(previous::close);
        host.chrome.loadingBar.setVisibility(View.VISIBLE);
        AppExecutors.io().execute(() -> {
            ReaderEngine opened;
            try {
                opened = openEngineOnIo();
            } catch (Exception | LinkageError e) {
                OfficeDiagnosticLog.log(host, "OPEN-FAILED %s: %s",
                        bookFile.getName(), android.util.Log.getStackTraceString(e));
                AppExecutors.mainHandler().post(() -> {
                    if (!isCurrentOpen(generation)) return;
                    host.chrome.loadingBar.setVisibility(View.GONE);
                    host.feedback(host.getString(R.string.reader_open_failed));
                    host.finish();
                });
                return;
            }
            AppExecutors.mainHandler().post(() -> {
                if (!isCurrentOpen(generation)) {
                    AppExecutors.io().execute(opened::close);
                    return;
                }
                onEngineOpened(opened, generation);
            });
        });
    }

    private ReaderEngine openEngineOnIo() throws Exception {
        File cache = new File(host.getCacheDir(), "reader");
        OfficeDiagnosticLog.log(host, "open %s -> format=%s", bookFile.getName(), format);
        switch (format) {
            case EPUB:
                return EpubEngine.open(bookFile, new File(cache, "epub"));
            case PDF:
                return PdfPageEngine.open(bookFile);
            case CBZ:
            case CBR:
                return ImagePageEngine.open(bookFile, cache);
            case DJVU:
                return DjvuEngine.open(host, bookFile);
            default:
                return TextBookEngine.open(bookFile, cache);
        }
    }

    private void onEngineOpened(ReaderEngine opened, long generation) {
        engine = opened;
        host.chrome.loadingBar.setVisibility(View.GONE);
        host.chrome.toolbar.setTitle(opened.title());
        host.chrome.toolbar.setSubtitle(displayName);
        bookState = store.load(bookFile);
        if (opened.unitCount() > 0) {
            int restored = currentUnit > 0 || currentFraction > 0f ? currentUnit : bookState.unit;
            if (restored == 0 && bookState.unit == 0 && opened.format() == ReaderFormat.EPUB) {
                // Legacy chapter-only progress from EpubReaderActivity.
                SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(host);
                restored = prefs.getInt("epub_progress_" + bookFile.getAbsolutePath(), 0);
                currentFraction = 0f;
            } else if (currentUnit == 0 && currentFraction == 0f) {
                currentFraction = bookState.fraction;
            }
            currentUnit = io.github.abdurazaaqmohammed.app.ServiceLocator.get().readerDisplayRules().clamp(restored, 0, opened.unitCount() - 1);
        }
        if (opened instanceof PdfPageEngine) {
            (opened).setQuoteRects(host.gestures.collectQuoteRects());
        }
        buildEngineContent(opened);
        host.chrome.updateProgressUi();
        host.tts.maybeLoadPdfTextsAsync(opened);
    }

    private void buildEngineContent(ReaderEngine opened) {
        host.chrome.contentContainer.removeAllViews();
        host.web.clearWebView();
        if (opened.isFixedPage()) {
            buildFixedContent(opened);
        } else {
            buildReflowableContent(opened);
            host.web.loadChapter(currentUnit, null, currentFraction);
        }
        host.theme.applyPalette(host.theme.themePalette());
    }

    private void buildReflowableContent(ReaderEngine opened) {
        WebView webView = new WebView(host);
        host.web.webView = webView;
        host.web.configureWebView(webView);
        if (opened instanceof EpubEngine) {
            host.web.generatedBookClient = null;
            EpubEngine epub = (EpubEngine) opened;
            webView.setWebViewClient(new EpubWebViewClient(epub::book,
                    (index, fragment) -> goToUnit(index, 0f, fragment)));
        } else if (opened instanceof TextBookEngine) {
            TextBookEngine text = (TextBookEngine) opened;
            host.web.generatedBookClient = new GeneratedBookWebClient(text.sessionDir(),
                    index -> goToUnit(index, 0f, null),
                    file -> {
                        ReaderEngine current = engine;
                        return current instanceof TextBookEngine
                                ? textIndexOf(file, (TextBookEngine) current) : -1;
                    });
            host.web.generatedBookClient.setStyle(settings.readingStyle(host.theme.themePalette()));
            webView.setWebViewClient(host.web.generatedBookClient);
        }
        webView.setOnScrollChangeListener((v, scrollX, scrollY, oldX, oldY) -> {
            currentFraction = host.web.webFraction();
            host.chrome.updateProgressUi();
        });
        host.chrome.contentContainer.addView(webView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        webView.setBackgroundColor(host.theme.themePalette().background);
    }

    int textIndexOf(File file, TextBookEngine text) {
        for (int i = 0; i < text.unitCount(); i++) {
            if (text.chapterFile(i).equals(file)) return i;
        }
        return -1;
    }

    private void buildFixedContent(ReaderEngine opened) {
        host.pages.buildContent(host.chrome.contentContainer);
    }

    void goToUnit(int unit, float fraction, String fragment) {
        ReaderEngine session = engine;
        if (session == null || unit < 0 || unit >= session.unitCount()) return;
        if (session.isFixedPage()) {
            currentUnit = unit;
            currentFraction = fraction;
            if (settings.pageMode() == io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs.PageMode.PAGED && host.pages.viewPager != null) {
                host.pages.viewPager.setCurrentItem(unit, true);
            } else if (host.pages.pageList != null) {
                host.pages.listManager.scrollToPosition(unit);
            }
            host.chrome.updateProgressUi();
            savePosition();
        } else {
            host.web.loadChapter(unit, fragment, fraction);
        }
    }

    void goRelative(int delta) {
        ReaderEngine session = engine;
        if (session == null) return;
        int target = io.github.abdurazaaqmohammed.app.ServiceLocator.get().readerDisplayRules().clamp(currentUnit + delta, 0, session.unitCount() - 1);
        goToUnit(target, delta > 0 ? 0f : 0f, null);
    }

    void savePosition() {
        ReaderEngine session = engine;
        if (session == null || bookState == null || bookFile == null) return;
        bookState.unit = currentUnit;
        bookState.fraction = session.isFixedPage() ? 0f : currentFraction;
        store.save(bookFile, bookState);
        if (session.format() == ReaderFormat.EPUB) {
            PreferenceManager.getDefaultSharedPreferences(host).edit()
                    .putInt("epub_progress_" + bookFile.getAbsolutePath(), currentUnit).apply();
        }
    }

    boolean isCurrentLoad(ReaderEngine session, long generation) {
        return !destroyed && AppExecutors.isActivityAlive(host) && engine == session
                && loadGeneration == generation;
    }

    boolean isCurrentOpen(long generation) {
        return !destroyed && generation == openGeneration && AppExecutors.isActivityAlive(host);
    }
}

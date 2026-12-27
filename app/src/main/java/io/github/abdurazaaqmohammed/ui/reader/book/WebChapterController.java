package io.github.abdurazaaqmohammed.ui.reader.book;

import android.net.Uri;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;
import io.github.abdurazaaqmohammed.feature.reader.EpubEngine;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Configures and loads reflowable chapters in the chapter WebView. */
public final class WebChapterController {
    private final UnifiedReaderActivity host;
    private final ReaderSessionCoordinator session;

    WebView webView;
    GeneratedBookWebClient generatedBookClient;

    WebChapterController(UnifiedReaderActivity host, ReaderSessionCoordinator session) {
        this.host = host;
        this.session = session;
    }

    void configureWebView(WebView view) {
        WebSettings config = view.getSettings();
        config.setJavaScriptEnabled(false);
        config.setAllowContentAccess(false);
        config.setAllowFileAccess(false);
        config.setAllowFileAccessFromFileURLs(false);
        config.setAllowUniversalAccessFromFileURLs(false);
        config.setBlockNetworkLoads(true);
        config.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        config.setDomStorageEnabled(false);
        config.setDatabaseEnabled(false);
        config.setMediaPlaybackRequiresUserGesture(true);
        config.setSaveFormData(false);
        config.setGeolocationEnabled(false);
        config.setBuiltInZoomControls(false);
        config.setDisplayZoomControls(false);
        config.setSupportZoom(false);
        config.setCacheMode(WebSettings.LOAD_NO_CACHE);
        config.setTextZoom(100);
    }

    void loadChapter(int unit, String fragment, float fraction) {
        ReaderEngine current = session.engine;
        if (session.destroyed || current == null || unit < 0 || unit >= current.unitCount()) return;
        long generation = ++session.loadGeneration;
        session.currentUnit = unit;
        session.currentFraction = fraction;
        host.tts.stopTtsIfPlaying();
        String style = session.settings.readingStyle(host.theme.themePalette());
        GeneratedBookWebClient textClient = generatedBookClient;
        if (textClient != null) textClient.setStyle(style);
        AppExecutors.io().execute(() -> {
            String url;
            try {
                File display;
                if (current instanceof EpubEngine) {
                    display = wrapQuotesInChapter(
                            (current).prepareChapter(unit, style), unit);
                    url = (current).resourceUrl(display);
                } else {
                    if (textClient == null) throw new java.io.IOException("webview unavailable");
                    display = wrapQuotesInChapter(current.chapterFile(unit), unit);
                    url = textClient.urlFor(display);
                }
            } catch (Exception e) {
                AppExecutors.mainHandler().post(() -> {
                    if (session.isCurrentLoad(current, generation)) {
                        host.feedback(host.getString(R.string.cannot_open_item));
                    }
                });
                return;
            }
            AppExecutors.mainHandler().post(() -> {
                if (!session.isCurrentLoad(current, generation) || webView == null) return;
                Uri.Builder uri = Uri.parse(url).buildUpon();
                if (!(current instanceof EpubEngine)) {
                    uri.appendQueryParameter("v", Integer.toHexString(style.hashCode()));
                }
                if (fragment != null) uri.fragment(fragment);
                webView.loadUrl(uri.build().toString());
                webView.setBackgroundColor(host.theme.themePalette().background);
                if (fraction > 0f) restoreScrollWhenReady(current, generation, fraction, 0);
                host.chrome.updateProgressUi();
                session.savePosition();
            });
        });
    }

    /**
     * Returns a copy of the chapter HTML with this unit's quote texts wrapped
     * in mark elements (styled by the reading stylesheet), or the source
     * file unchanged when the chapter has no quotes. The copy is
     * content-addressed by its own hash, so style changes never go stale.
     */
    private File wrapQuotesInChapter(File source, int unit) throws Exception {
        if (source == null || session.bookState == null) return source;
        List<io.github.abdurazaaqmohammed.domain.reader.library.Quote> quotes = new ArrayList<>();
        for (io.github.abdurazaaqmohammed.domain.reader.library.Quote quote : session.bookState.quotes) {
            if (quote.unit == unit && quote.text != null && !quote.text.isEmpty()) {
                quotes.add(quote);
            }
        }
        if (quotes.isEmpty()) return source;
        String html = io.github.abdurazaaqmohammed.app.ServiceLocator.get().readerStoreRepository().readTextFile(source, 16L * 1024 * 1024);
        String wrapped = wrapQuoteTexts(html, quotes);
        if (wrapped.equals(html)) return source;
        File dir = source.getParentFile();
        if (dir == null) return source;
        File out = new File(dir, "chapter-" + unit + "-q"
                + Integer.toHexString(wrapped.hashCode()) + ".html");
        if (!out.isFile()) {
            File tmp = new File(out.getAbsolutePath() + ".part");
            try (java.io.OutputStreamWriter writer = new java.io.OutputStreamWriter(
                    new java.io.FileOutputStream(tmp), StandardCharsets.UTF_8)) {
                writer.write(wrapped);
            }
            if (!tmp.renameTo(out)) {
                tmp.delete();
                return source;
            }
        }
        return out;
    }

    static String wrapQuoteTexts(String html, List<io.github.abdurazaaqmohammed.domain.reader.library.Quote> quotes) {
        List<io.github.abdurazaaqmohammed.domain.reader.library.Quote> sorted = new ArrayList<>(quotes);
        sorted.sort((a, b) -> Integer.compare(b.text.length(), a.text.length()));
        String result = html;
        String open = "<mark class=\"reader-quote\">";
        for (io.github.abdurazaaqmohammed.domain.reader.library.Quote quote : sorted) {
            String[] variants = {quote.text, ReaderEngine.escapeHtml(quote.text)};
            for (String variant : variants) {
                if (variant.isEmpty()) continue;
                int from = 0;
                int wrappedCount = 0;
                while (wrappedCount < 10) {
                    int at = result.indexOf(variant, from);
                    if (at < 0) break;
                    if (insideMark(result, at)) {
                        from = at + variant.length();
                        continue;
                    }
                    result = result.substring(0, at) + open + variant + "</mark>"
                            + result.substring(at + variant.length());
                    from = at + open.length() + variant.length() + "</mark>".length();
                    wrappedCount++;
                }
                if (wrappedCount > 0) break;
            }
        }
        return result;
    }

    static boolean insideMark(String html, int at) {
        int open = html.lastIndexOf("<mark", at);
        if (open < 0) return false;
        int close = html.lastIndexOf("</mark>", at);
        return open > close;
    }

    private void restoreScrollWhenReady(ReaderEngine engine, long generation, float fraction, int attempt) {
        if (!session.isCurrentLoad(engine, generation) || webView == null) return;
        int maxScroll = Math.max(0, webView.getContentHeight() - webView.getHeight());
        int targetY = Math.round(maxScroll * fraction);
        webView.scrollTo(0, Math.min(targetY, maxScroll));
        if (Math.abs(webView.getScrollY() - targetY) > 4 && attempt < 50) {
            webView.postDelayed(() -> restoreScrollWhenReady(engine, generation, fraction, attempt + 1), 100);
        }
    }

    float webFraction() {
        if (webView == null || webView.getHeight() <= 0) return session.currentFraction;
        int maxScroll = Math.max(1, webView.getContentHeight() - webView.getHeight());
        return io.github.abdurazaaqmohammed.app.ServiceLocator.get().readerDisplayRules().clamp(Math.round(webView.getScrollY() * 1000f / maxScroll), 0, 1000) / 1000f;
    }

    void reloadChapterKeepingPosition() {
        ReaderEngine current = session.engine;
        if (current == null || current.isFixedPage()) return;
        float fraction = webView != null ? webFraction() : session.currentFraction;
        loadChapter(session.currentUnit, null, fraction);
    }

    void clearWebView() {
        generatedBookClient = null;
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
    }

    void destroyWebView() {
        generatedBookClient = null;
        if (webView != null) {
            webView.stopLoading();
            webView.setWebViewClient(new WebViewClient());
            webView.destroy();
            webView = null;
        }
    }
}

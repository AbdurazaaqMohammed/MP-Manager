package io.github.abdurazaaqmohammed.ui.reader.book;

import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.LinearLayout;
import android.widget.ListView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;
import io.github.abdurazaaqmohammed.feature.reader.MupdfPack;
import io.github.abdurazaaqmohammed.feature.reader.PdfPageEngine;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Contents dialog, in-book search dialog/results, WebView and PDF quad highlights. */
public final class ReaderSearchController {
    private final UnifiedReaderActivity host;
    private final ReaderSessionCoordinator session;

    String activePdfSearchQuery;

    ReaderSearchController(UnifiedReaderActivity host, ReaderSessionCoordinator session) {
        this.host = host;
        this.session = session;
    }

    void showContents() {
        ReaderEngine engine = session.engine;
        if (engine == null) return;
        List<ReaderEngine.TocEntry> toc = engine.toc();
        if (toc.isEmpty()) {
            host.feedback(host.getString(R.string.reader_no_results));
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        LinearLayout box = host.dialogBox(builder.getContext());
        ListView list = new ListView(ReaderShareHandler.botoContext(box));
        String[] labels = new String[toc.size()];
        for (int i = 0; i < toc.size(); i++) labels[i] = toc.get(i).title;
        list.setAdapter(new android.widget.ArrayAdapter<>(ReaderShareHandler.botoContext(box),
                android.R.layout.simple_list_item_1, labels));
        list.setOnItemClickListener((parent, view, position, id) -> {
            ReaderEngine.TocEntry entry = toc.get(position);
            session.goToUnit(entry.unit, entry.fraction, null);
        });
        box.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, host.dp(420)));
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.reader_contents)
                .setView(box)
                .setPositiveButton(R.string.done, null));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
    }

    void showSearchDialog() {
        ReaderEngine engine = session.engine;
        if (engine == null) return;
        if (engine.format() == ReaderFormat.PDF && !((PdfPageEngine) engine).hasPageTexts()) {
            if (!MupdfPack.isInstalled(host)) {
                host.tts.showPdfTextPackConsent(() -> showSearchDialog());
                return;
            }
            host.feedback(host.getString(R.string.reader_pack_failed));
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        LinearLayout box = host.dialogBox(builder.getContext());
        TextInputLayout field = MpFields.outlinedText(
                ReaderShareHandler.botoContext(box), host.getString(R.string.reader_search_hint), "", false);
        box.addView(field);
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.reader_search)
                .setView(box)
                .setPositiveButton(R.string.search, (d, which) -> {
                    String query = UnifiedReaderActivity.textOf(field);
                    if (!query.isEmpty()) runSearch(query);
                })
                .setNegativeButton(android.R.string.cancel, null));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
    }

    void runSearch(String query) {
        ReaderEngine engine = session.engine;
        if (engine == null) return;
        host.chrome.loadingBar.setVisibility(View.VISIBLE);
        AppExecutors.io().execute(() -> {
            List<ReaderEngine.SearchHit> hits;
            try {
                hits = engine.search(query);
            } catch (Exception e) {
                hits = Collections.emptyList();
            }
            List<ReaderEngine.SearchHit> results = hits;
            AppExecutors.mainHandler().post(() -> {
                if (session.destroyed || session.engine != engine) return;
                host.chrome.loadingBar.setVisibility(View.GONE);
                if (engine instanceof PdfPageEngine && ((PdfPageEngine) engine).hasPageTexts()) {
                    loadPdfSearchQuads((PdfPageEngine) engine, query);
                }
                showSearchResults(query, results);
            });
        });
    }

    void showSearchResults(String query, List<ReaderEngine.SearchHit> hits) {
        if (hits.isEmpty()) {
            host.feedback(host.getString(R.string.reader_no_results));
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        LinearLayout box = host.dialogBox(builder.getContext());
        ListView list = new ListView(ReaderShareHandler.botoContext(box));
        String[] labels = new String[hits.size()];
        for (int i = 0; i < hits.size(); i++) {
            labels[i] = (hits.get(i).unit + 1) + ": " + hits.get(i).context;
        }
        list.setAdapter(new android.widget.ArrayAdapter<>(ReaderShareHandler.botoContext(box),
                android.R.layout.simple_list_item_1, labels));
        list.setOnItemClickListener((parent, view, position, id) -> {
            ReaderEngine.SearchHit hit = hits.get(position);
            session.goToUnit(hit.unit, hit.fraction, null);
            if (host.web.webView != null) highlightInWebView(query);
        });
        box.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, host.dp(420)));
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.reader_search)
                .setView(box)
                .setPositiveButton(R.string.done, null));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
    }

    void loadPdfSearchQuads(PdfPageEngine pdf, String query) {
        if (query == null || query.isEmpty()) return;
        activePdfSearchQuery = query;
        pdf.setSearchQuads(Collections.emptyMap());
        AppExecutors.io().execute(() -> {
            Map<Integer, List<float[]>> quads;
            try {
                quads = MupdfPack.extractSearchQuads(host, session.bookFile, query);
            } catch (Exception | LinkageError e) {
                quads = Collections.emptyMap();
            }
            Map<Integer, List<float[]>> results = quads;
            AppExecutors.mainHandler().post(() -> {
                if (session.destroyed || session.engine != pdf || !query.equals(activePdfSearchQuery)) return;
                pdf.setSearchQuads(results);
                host.pages.refreshFixedPages();
            });
        });
    }

    void highlightInWebView(String query) {
        if (host.web.webView == null || query == null || query.isEmpty()) return;
        host.web.webView.postDelayed(() -> {
            try {
                java.lang.reflect.Method find = WebView.class.getMethod("findAllAsync", String.class);
                find.invoke(host.web.webView, query);
            } catch (Exception ignored) {
            }
        }, 350);
    }
}

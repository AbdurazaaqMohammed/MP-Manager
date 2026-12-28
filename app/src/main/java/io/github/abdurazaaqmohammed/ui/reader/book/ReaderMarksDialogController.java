package io.github.abdurazaaqmohammed.ui.reader.book;

import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

/** Bookmark, quote and about-book dialogs and quote anchors/excerpts. */
public final class ReaderMarksDialogController {
    private final UnifiedReaderActivity host;
    private final ReaderSessionCoordinator session;

    ReaderMarksDialogController(UnifiedReaderActivity host, ReaderSessionCoordinator session) {
        this.host = host;
        this.session = session;
    }

    void addBookmark() {
        if (session.engine == null || session.bookState == null) return;
        String label = (session.engine.isFixedPage()
                ? host.getString(R.string.reader_page_label, session.currentUnit + 1, session.engine.unitCount())
                : host.getString(R.string.reader_chapter_label, session.currentUnit + 1, session.engine.unitCount()))
                + " · " + session.displayName;
        session.bookState.bookmarks.add(new io.github.abdurazaaqmohammed.domain.reader.library.Bookmark(
                session.currentUnit, session.currentFraction, label, System.currentTimeMillis()));
        session.savePosition();
        host.feedback(host.getString(R.string.reader_bookmark_added));
    }

    void showBookmarks() {
        if (session.bookState == null) return;
        if (session.bookState.bookmarks.isEmpty()) {
            host.feedback(host.getString(R.string.reader_no_bookmarks));
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        LinearLayout box = host.dialogBox(builder.getContext());
        for (int i = 0; i < session.bookState.bookmarks.size(); i++) {
            final int index = i;
            io.github.abdurazaaqmohammed.domain.reader.library.Bookmark bookmark = session.bookState.bookmarks.get(i);
            LinearLayout row = new LinearLayout(ReaderShareHandler.botoContext(box));
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView label = new TextView(ReaderShareHandler.botoContext(box));
            label.setText(bookmark.label);
            label.setMinHeight(host.dp(48));
            label.setGravity(Gravity.CENTER_VERTICAL);
            AppFont.applyTo(label);
            label.setOnClickListener(v -> {
                session.goToUnit(bookmark.unit, bookmark.fraction, null);
            });
            row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Button delete = UiButtons.create(ReaderShareHandler.botoContext(box),
                    R.string.reader_delete, UiButtons.Variant.TEXT);
            delete.setOnClickListener(v -> {
                session.bookState.bookmarks.remove(index);
                session.savePosition();
                showBookmarks();
            });
            row.addView(delete);
            box.addView(row);
        }
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.reader_bookmarks)
                .setView(new ScrollView(ReaderShareHandler.botoContext(box)) {{
                    addView(box);
                }})
                .setPositiveButton(R.string.done, null));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
    }

    void showAddQuoteDialog() {
        showAddQuoteDialog(currentExcerpt());
    }

    void showAddQuoteDialog(String selectedText) {
        showAddQuoteDialog(selectedText, null, -1);
    }

    void showAddQuoteDialog(String selectedText, float[] rect, int unitArg) {
        if (session.engine == null || session.bookState == null) return;
        String chosen = selectedText == null ? ""
                : selectedText.replaceAll("\\s+", " ").trim();
        if (chosen.isEmpty()) chosen = currentExcerpt();
        final String excerpt = chosen;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        LinearLayout box = host.dialogBox(builder.getContext());
        TextView quoteText = new TextView(ReaderShareHandler.botoContext(box));
        quoteText.setText(excerpt);
        AppFont.applyTo(quoteText);
        box.addView(quoteText);
        com.google.android.material.textfield.TextInputLayout note = MpFields.outlinedText(
                ReaderShareHandler.botoContext(box), host.getString(R.string.archive_password_note), "", true);
        box.addView(note);
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.reader_add_quote)
                .setView(box)
                .setPositiveButton(R.string.save, (d, which) -> {
                    int quoteUnit = unitArg >= 0 ? unitArg : session.currentUnit;
                    String[] anchor = quoteAnchor(excerpt, quoteUnit);
                    io.github.abdurazaaqmohammed.domain.reader.library.Quote quote = rect != null
                            ? new io.github.abdurazaaqmohammed.domain.reader.library.Quote(quoteUnit, excerpt, UnifiedReaderActivity.textOf(note), 0,
                                    System.currentTimeMillis(), anchor[0], anchor[1], rect)
                            : new io.github.abdurazaaqmohammed.domain.reader.library.Quote(quoteUnit, excerpt, UnifiedReaderActivity.textOf(note), 0,
                                    System.currentTimeMillis(), anchor[0], anchor[1]);
                    session.bookState.quotes.add(quote);
                    session.savePosition();
                    host.feedback(host.getString(R.string.reader_quote_added));
                    if (session.engine != null && session.engine.format() == io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat.PDF) {
                        session.engine.setQuoteRects(host.gestures.collectQuoteRects());
                        host.pages.refreshFixedPages();
                    }
                    host.web.reloadChapterKeepingPosition();
                })
                .setNegativeButton(android.R.string.cancel, null));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
    }

    String[] quoteAnchor(String quoteText) {
        return quoteAnchor(quoteText, session.currentUnit);
    }

    String[] quoteAnchor(String quoteText, int unit) {
        ReaderEngine engine = session.engine;
        if (engine == null || quoteText == null || quoteText.isEmpty()
                || unit < 0 || unit >= engine.unitCount()) {
            return new String[]{"", ""};
        }
        String text = engine.unitText(unit);
        if (text == null || text.isEmpty()) return new String[]{"", ""};
        int index = text.indexOf(quoteText);
        if (index < 0) {
            index = text.toLowerCase(java.util.Locale.ROOT)
                    .indexOf(quoteText.toLowerCase(java.util.Locale.ROOT));
        }
        if (index < 0) return new String[]{"", ""};
        String prefix = text.substring(Math.max(0, index - 40), index);
        int end = index + quoteText.length();
        String suffix = text.substring(end, Math.min(text.length(), end + 40));
        return new String[]{prefix, suffix};
    }

    String currentExcerpt() {
        ReaderEngine engine = session.engine;
        if (engine == null) return "";
        String text = engine.unitText(session.currentUnit);
        if (text == null || text.isEmpty()) {
            return engine.isFixedPage()
                    ? host.getString(R.string.reader_page_label, session.currentUnit + 1, engine.unitCount())
                    : "";
        }
        int center = (int) (session.currentFraction * text.length());
        int start = Math.max(0, center - 120);
        int end = Math.min(text.length(), center + 200);
        return text.substring(start, end).replaceAll("\\s+", " ").trim();
    }

    void showQuotes() {
        if (session.bookState == null) return;
        if (session.bookState.quotes.isEmpty()) {
            host.feedback(host.getString(R.string.reader_no_quotes));
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        LinearLayout box = host.dialogBox(builder.getContext());
        for (int i = 0; i < session.bookState.quotes.size(); i++) {
            final int index = i;
            io.github.abdurazaaqmohammed.domain.reader.library.Quote quote = session.bookState.quotes.get(i);
            LinearLayout row = new LinearLayout(ReaderShareHandler.botoContext(box));
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView label = new TextView(ReaderShareHandler.botoContext(box));
            String text = quote.text + (quote.note.isEmpty() ? "" : "\n" + quote.note);
            label.setText(text);
            label.setMinHeight(host.dp(48));
            label.setGravity(Gravity.CENTER_VERTICAL);
            AppFont.applyTo(label);
            label.setOnClickListener(v -> session.goToUnit(quote.unit, 0f, null));
            row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Button delete = UiButtons.create(ReaderShareHandler.botoContext(box),
                    R.string.reader_delete, UiButtons.Variant.TEXT);
            delete.setOnClickListener(v -> {
                session.bookState.quotes.remove(index);
                session.savePosition();
                showQuotes();
            });
            row.addView(delete);
            box.addView(row);
        }
        ScrollView scroll = new ScrollView(ReaderShareHandler.botoContext(box));
        scroll.addView(box);
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.reader_quotes)
                .setView(scroll)
                .setPositiveButton(R.string.done, null));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
    }

    void showAbout() {
        ReaderEngine engine = session.engine;
        if (engine == null || session.bookFile == null) return;
        String size = android.text.format.Formatter.formatFileSize(host, session.bookFile.length());
        String message = engine.title() + "\n\n"
                + session.format.name() + " · " + size + "\n"
                + host.getString(engine.isFixedPage() ? R.string.reader_page_label : R.string.reader_chapter_label,
                        session.currentUnit + 1, engine.unitCount()) + "\n"
                + host.getString(R.string.reader_progress_percent, host.chrome.progressPermille() / 10);
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(host)
                .setTitle(R.string.reader_about_book)
                .setMessage(message)
                .setPositiveButton(R.string.done, null));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
    }
}

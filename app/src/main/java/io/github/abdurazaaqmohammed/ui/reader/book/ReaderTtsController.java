package io.github.abdurazaaqmohammed.ui.reader.book;

import android.os.Handler;

import java.util.List;
import java.util.concurrent.Future;

import androidx.appcompat.app.AlertDialog;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;
import io.github.abdurazaaqmohammed.domain.reader.pack.ProgressListener;
import io.github.abdurazaaqmohammed.domain.reader.pack.ReaderPackPort;
import io.github.abdurazaaqmohammed.domain.reader.pack.TextCacheRepository;
import io.github.abdurazaaqmohammed.domain.reader.tts.ReadAloudPort;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Read-aloud (TTS) state, PDF text extraction/cache and pack consent downloads. */
public final class ReaderTtsController {
    private final UnifiedReaderActivity host;
    private final ReaderSessionCoordinator session;

    private final ReaderPackPort packs = ServiceLocator.get().readerPack();
    private final TextCacheRepository textCache = ServiceLocator.get().pdfTextCache();
    private final ReadAloudPort port = ServiceLocator.get().readAloud();

    private boolean pdfTextsLoading;
    private Future<?> packFuture;
    private final Handler handler = AppExecutors.mainHandler();

    ReaderTtsController(UnifiedReaderActivity host, ReaderSessionCoordinator session) {
        this.host = host;
        this.session = session;
        port.setCallback(new ReadAloudPort.Callback() {
            @Override
            public void onEngineFailed() {
                if (!session.destroyed) {
                    host.feedback(host.getString(R.string.reader_tts_unavailable));
                }
            }

            @Override
            public void onUnitFinished() {
                if (session.destroyed) return;
                ReaderEngine current = session.engine;
                if (current == null) {
                    stopTtsIfPlaying();
                    return;
                }
                int nextUnit = session.currentUnit + 1;
                while (nextUnit < current.unitCount()) {
                    String nextText = current.unitText(nextUnit);
                    if (nextText != null && !nextText.trim().isEmpty()) break;
                    nextUnit++;
                }
                if (nextUnit >= current.unitCount()) {
                    stopTtsIfPlaying();
                    return;
                }
                session.goToUnit(nextUnit, 0f, null);
                speakCurrentUnit();
            }

            @Override
            public void onPlaybackFailed() {
                if (!session.destroyed) {
                    host.feedback(host.getString(R.string.reader_tts_unavailable));
                }
            }

            @Override
            public void onPlaybackError() {
                // Baseline parity: utterance onError stops playback silently; toast only on FAILED/start failure.
            }
        });
    }

    void maybeLoadPdfTextsAsync(ReaderEngine opened) {
        if (opened == null || opened.format() != ReaderFormat.PDF) return;
        String[] cached = textCache.loadPdfTexts(session.bookFile);
        if (cached != null && cached.length == opened.unitCount()) {
            opened.setPageTexts(cached);
            runPendingPdfTts();
            return;
        }
        if (!packs.isMupdfInstalled() || pdfTextsLoading) return;
        pdfTextsLoading = true;
        AppExecutors.io().execute(() -> {
            try {
                String[] texts = extractPdfTextsWithOutline(opened);
                if (texts != null) {
                    textCache.savePdfTexts(session.bookFile, texts);
                    AppExecutors.mainHandler().post(() -> {
                        pdfTextsLoading = false;
                        if (!session.destroyed && session.engine == opened) {
                            opened.setPageTexts(texts);
                        }
                        runPendingPdfTts();
                    });
                    return;
                }
            } catch (Exception | LinkageError ignored) {
            }
            AppExecutors.mainHandler().post(() -> pdfTextsLoading = false);
        });
    }

    /** Runs a read-aloud request that waited for PDF page text. */
    private void runPendingPdfTts() {
        if (!session.destroyed) port.textReady();
    }

    private String[] extractPdfTextsWithOutline(ReaderEngine pdf) throws Exception {
        String[] texts = packs.extractPdfPageTexts(session.bookFile);
        try {
            List<ReaderEngine.TocEntry> outline = packs.pdfOutline(session.bookFile);
            if (outline != null && !outline.isEmpty()) {
                handler.post(() -> {
                    if (!session.destroyed && session.engine == pdf) pdf.setOutline(outline);
                });
            }
        } catch (Exception ignored) {
        }
        return texts;
    }

    void showPdfTextPackConsent(Runnable onReady) {
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(host)
                .setTitle(R.string.reader_pack_title)
                .setMessage(R.string.reader_pack_message_pdftext)
                .setPositiveButton(R.string.reader_pack_install, (d, which) -> {
                    downloadPack(true, onReady);
                })
                .setNegativeButton(android.R.string.cancel, null));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
    }

    void showDjvuPackConsent() {
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(host)
                .setTitle(R.string.reader_pack_title)
                .setMessage(R.string.reader_pack_message_djvu)
                .setPositiveButton(R.string.reader_pack_install, (d, which) -> {
                    downloadPack(false, session::openBook);
                })
                .setNegativeButton(android.R.string.cancel, (d, which) -> host.finish()));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
    }

    private void downloadPack(boolean pdfText, Runnable onReady) {
        ProgressManager pm = new ProgressManager(host, true)
                .setCancellable(true)
                .setOperation(R.string.reader_pack_title)
                .setText(host.getString(R.string.reader_pack_downloading))
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            boolean ok;
            try {
                ProgressListener progress = (done, total) -> {
                    if (total > 0) pm.setBytes(done, total);
                };
                if (pdfText) {
                    packs.ensureMupdfInstalled(progress);
                } else {
                    packs.ensureDjvuInstalled(progress);
                }
                ok = true;
            } catch (Exception e) {
                android.util.Log.w("ReaderPack", pdfText ? "MuPDF download failed" : "DjVu download failed", e);
                ok = false;
            }
            boolean cancelled = pm.isCancelling() || Thread.currentThread().isInterrupted();
            boolean success = ok && !cancelled;
            handler.post(() -> {
                pm.onFinished();
                pm.dismiss();
                if (session.destroyed) return;
                if (!success) {
                    if (!cancelled) host.feedback(host.getString(R.string.reader_pack_failed));
                    if (!pdfText) host.finish();
                    return;
                }
                if (!pdfText) {
                    // DJVU format was the gate on entry; reopen with the pack present.
                    session.openBook();
                } else {
                    ReaderEngine current = session.engine;
                    if (current != null && current.format() == ReaderFormat.PDF) {
                        AppExecutors.io().execute(() -> {
                            try {
                                String[] texts = extractPdfTextsWithOutline(current);
                                textCache.savePdfTexts(session.bookFile, texts);
                                handler.post(() -> {
                                    if (!session.destroyed && session.engine == current) {
                                        current.setPageTexts(texts);
                                    }
                                    runPendingPdfTts();
                                    if (onReady != null) onReady.run();
                                });
                            } catch (Exception | LinkageError e) {
                                handler.post(() -> host.feedback(host.getString(R.string.reader_pack_failed)));
                            }
                        });
                    } else if (onReady != null) {
                        onReady.run();
                    }
                }
            });
        });
        packFuture = future;
        pm.bindFuture(future);
    }

    void toggleTts() {
        if (port.isSpeaking()) {
            stopTtsIfPlaying();
            host.feedback(host.getString(R.string.reader_tts_stop));
            return;
        }
        ReaderEngine current = session.engine;
        if (current == null) return;
        String text = current.unitText(session.currentUnit);
        if (text == null || text.trim().isEmpty()) {
            if (current.format() == ReaderFormat.PDF && !packs.isMupdfInstalled()) {
                showPdfTextPackConsent(this::toggleTts);
                return;
            }
            // PDF page text is extracted in the background after the book opens.
            // Remember the tap and start reading when the text arrives instead
            // of reporting "no text" for a book that is still being prepared.
            if (current.format() == ReaderFormat.PDF && !current.hasPageTexts()) {
                port.requestWhenTextReady(this::toggleTts);
                maybeLoadPdfTextsAsync(current);
                host.feedback(host.getString(R.string.reader_pdf_text_loading));
                return;
            }
            host.feedback(host.getString(R.string.reader_tts_unavailable));
            return;
        }
        ensureTts(this::speakCurrentUnit);
    }

    private void ensureTts(Runnable onReady) {
        applyTtsPace();
        port.ensureEngine(onReady);
    }

    void applyTtsPace() {
        port.setPace(session.settings.ttsRate(), session.settings.ttsPitch());
    }

    private void speakCurrentUnit() {
        ReaderEngine current = session.engine;
        if (current == null || !port.isEngineReady()) return;
        String text = current.unitText(session.currentUnit);
        if (!port.speakText(text, session.currentFraction, String.valueOf(session.currentUnit))) {
            host.feedback(host.getString(R.string.reader_tts_unavailable));
        }
    }

    void stopTtsIfPlaying() {
        port.stop();
    }

    void destroy() {
        port.shutdown();
        Future<?> future = packFuture;
        if (future != null) future.cancel(true);
    }
}

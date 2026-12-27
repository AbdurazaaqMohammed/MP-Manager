package io.github.abdurazaaqmohammed.ui.reader.book;

import android.os.Handler;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Future;

import androidx.appcompat.app.AlertDialog;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;
import io.github.abdurazaaqmohammed.feature.reader.DjvuPack;
import io.github.abdurazaaqmohammed.feature.reader.MupdfPack;
import io.github.abdurazaaqmohammed.feature.reader.PdfPageEngine;
import io.github.abdurazaaqmohammed.feature.reader.ReaderPackDownloader;
import io.github.abdurazaaqmohammed.feature.reader.ReaderSettings;
import io.github.abdurazaaqmohammed.feature.reader.ReaderStore;
import io.github.abdurazaaqmohammed.feature.reader.ReadAloudCoordinator;
import io.github.abdurazaaqmohammed.feature.reader.SpeechPlayback;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Read-aloud (TTS) state, PDF text extraction/cache and pack consent downloads. */
public final class ReaderTtsController {
    private final UnifiedReaderActivity host;
    private final ReaderSessionCoordinator session;

    private long ttsGeneration;
    private TextToSpeech tts;
    private boolean ttsReady;
    /**
     * Waiting taps plus the chunk queue, with the real engine behind a small
     * interface so the sequence is testable without a speech engine.
     */
    private final ReadAloudCoordinator readAloud = new ReadAloudCoordinator(new SpeechPlayback.SpeechEngine() {
        @Override
        public boolean speak(String text, String utteranceId) {
            TextToSpeech engine = tts;
            return engine != null && ttsReady
                    && engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
                    != TextToSpeech.ERROR;
        }

        @Override
        public void stop() {
            TextToSpeech engine = tts;
            if (engine != null) engine.stop();
        }
    });
    private boolean pdfTextsLoading;
    private Future<?> packFuture;
    private final Handler handler = AppExecutors.mainHandler();

    ReaderTtsController(UnifiedReaderActivity host, ReaderSessionCoordinator session) {
        this.host = host;
        this.session = session;
    }

    void maybeLoadPdfTextsAsync(ReaderEngine opened) {
        if (!(opened instanceof PdfPageEngine)) return;
        PdfPageEngine pdf = (PdfPageEngine) opened;
        String[] cached = loadCachedPdfTexts();
        if (cached != null && cached.length == opened.unitCount()) {
            pdf.setPageTexts(cached);
            runPendingPdfTts();
            return;
        }
        if (!MupdfPack.isInstalled(host) || pdfTextsLoading) return;
        pdfTextsLoading = true;
        AppExecutors.io().execute(() -> {
            try {
                String[] texts = extractPdfTextsWithOutline(pdf);
                if (texts != null) {
                    saveCachedPdfTexts(texts);
                    AppExecutors.mainHandler().post(() -> {
                        pdfTextsLoading = false;
                        if (!session.destroyed && session.engine == pdf) pdf.setPageTexts(texts);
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
        if (!session.destroyed) readAloud.textReady();
    }

    private String[] extractPdfTextsWithOutline(PdfPageEngine pdf) throws Exception {
        String[] texts = MupdfPack.extractPageTexts(host, session.bookFile);
        try {
            java.util.List<ReaderEngine.TocEntry> outline = MupdfPack.pdfOutline(host, session.bookFile);
            if (!outline.isEmpty()) {
                handler.post(() -> {
                    if (!session.destroyed && session.engine == pdf) pdf.setOutline(outline);
                });
            }
        } catch (Exception ignored) {
        }
        return texts;
    }

    private File pdfTextCacheFile() {
        String id = session.store.contentId(session.bookFile);
        if (id == null) id = session.store.bookId(session.bookFile);
        return new File(host.getCacheDir(), "reader-text/" + id + ".txt");
    }

    private String[] loadCachedPdfTexts() {
        try {
            File file = pdfTextCacheFile();
            if (!file.isFile()) return null;
            String joined = ReaderStore.readTextFile(file, 256L * 1024 * 1024);
            return joined.split("\f", -1);
        } catch (Exception e) {
            return null;
        }
    }

    private void saveCachedPdfTexts(String[] texts) {
        try {
            File file = pdfTextCacheFile();
            File parent = file.getParentFile();
            if (parent != null && !parent.isDirectory()) parent.mkdirs();
            String joined = String.join("\f", texts);
            try (OutputStreamWriter out = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
                out.write(joined);
            }
        } catch (Exception ignored) {
        }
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
                ReaderPackDownloader.Progress progress = (done, total) -> {
                    if (total > 0) pm.setBytes(done, total);
                };
                if (pdfText) {
                    MupdfPack.ensureInstalled(host, progress);
                } else {
                    DjvuPack.ensureInstalled(host, progress);
                }
                ok = true;
            } catch (Exception e) {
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
                    if (current instanceof PdfPageEngine) {
                        PdfPageEngine pdf = (PdfPageEngine) current;
                        AppExecutors.io().execute(() -> {
                            try {
                                String[] texts = extractPdfTextsWithOutline(pdf);
                                saveCachedPdfTexts(texts);
                                handler.post(() -> {
                                    if (!session.destroyed && session.engine == pdf) pdf.setPageTexts(texts);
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
        if (readAloud.isPlaying()) {
            stopTtsIfPlaying();
            host.feedback(host.getString(R.string.reader_tts_stop));
            return;
        }
        ReaderEngine current = session.engine;
        if (current == null) return;
        String text = current.unitText(session.currentUnit);
        if (text == null || text.trim().isEmpty()) {
            if (current.format() == ReaderFormat.PDF && !MupdfPack.isInstalled(host)) {
                showPdfTextPackConsent(this::toggleTts);
                return;
            }
            // PDF page text is extracted in the background after the book opens.
            // Remember the tap and start reading when the text arrives instead
            // of reporting "no text" for a book that is still being prepared.
            if (current instanceof PdfPageEngine pdf && !pdf.hasPageTexts()) {
                readAloud.requestWhenTextReady(this::toggleTts);
                maybeLoadPdfTextsAsync(pdf);
                host.feedback(host.getString(R.string.reader_pdf_text_loading));
                return;
            }
            host.feedback(host.getString(R.string.reader_tts_unavailable));
            return;
        }
        ensureTts(this::speakCurrentUnit);
    }

    private void ensureTts(Runnable onReady) {
        if (ttsReady && tts != null) {
            onReady.run();
            return;
        }
        // Keep the latest request. The init callback runs it, and a tap while
        // the engine is still starting no longer gets dropped.
        readAloud.requestStart(onReady);
        if (tts != null) return;
        long initGen = ++ttsGeneration;
        tts = new TextToSpeech(host.getApplicationContext(), status -> handler.post(() -> {
            if (session.destroyed || tts == null) return;
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true;
                // A missing voice for the system locale must not leave the
                // engine silent: fall back to English when it is available.
                int language = tts.setLanguage(Locale.getDefault());
                if (language == TextToSpeech.LANG_MISSING_DATA
                        || language == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(Locale.ENGLISH);
                }
                applyTtsPace();
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String utteranceId) { }

                    @Override public void onDone(String utteranceId) {
                        handler.post(() -> {
                            if (session.destroyed) return;
                            SpeechPlayback.Result result = readAloud.onDone(utteranceId);
                            if (result == SpeechPlayback.Result.SPOKE_NEXT
                                    || result == SpeechPlayback.Result.IGNORED) {
                                return;
                            }
                            if (result == SpeechPlayback.Result.FAILED) {
                                host.feedback(host.getString(R.string.reader_tts_unavailable));
                                return;
                            }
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
                        });
                    }

                    @Override public void onError(String utteranceId) {
                        handler.post(() -> readAloud.onError(utteranceId));
                    }

                    @Override public void onError(String utteranceId, int errorCode) {
                        onError(utteranceId);
                    }
                });
                if (ttsGeneration == initGen) readAloud.engineReady();
                else readAloud.cancelAll();
            } else {
                readAloud.engineFailed();
                try {
                    tts.shutdown();
                } catch (Exception ignored) {
                }
                tts = null;
                ttsReady = false;
                host.feedback(host.getString(R.string.reader_tts_unavailable));
            }
        }));
    }

    void applyTtsPace() {
        if (tts != null && ttsReady) {
            tts.setSpeechRate(session.settings.ttsRate());
            tts.setPitch(session.settings.ttsPitch());
        }
    }

    private void speakCurrentUnit() {
        ReaderEngine current = session.engine;
        if (current == null || tts == null || !ttsReady) return;
        String text = current.unitText(session.currentUnit);
        if (text == null || text.trim().isEmpty()) {
            stopTtsIfPlaying();
            host.feedback(host.getString(R.string.reader_tts_unavailable));
            return;
        }
        int offset = (int) (session.currentFraction * text.length());
        offset = ReaderSettings.clamp(offset, 0, text.length());
        while (offset > 0 && offset < text.length() && !Character.isWhitespace(text.charAt(offset - 1))) {
            offset--;
        }
        String speak = ReaderEngine.sanitizeSpeechText(text.substring(offset));
        if (speak.isEmpty()) speak = ReaderEngine.sanitizeSpeechText(text);
        int maxChars = Math.min(1500, Math.max(200, TextToSpeech.getMaxSpeechInputLength() - 200));
        List<String> chunks = ReaderEngine.splitSpeechChunks(speak, maxChars);
        if (chunks.isEmpty()) {
            stopTtsIfPlaying();
            host.feedback(host.getString(R.string.reader_tts_unavailable));
            return;
        }
        if (!readAloud.start(chunks, String.valueOf(session.currentUnit))) {
            host.feedback(host.getString(R.string.reader_tts_unavailable));
        }
    }

    void stopTtsIfPlaying() {
        readAloud.stop();
    }

    void destroy() {
        readAloud.cancelAll();
        stopTtsIfPlaying();
        if (tts != null) {
            tts.stop();
            tts.shutdown();
            tts = null;
        }
        Future<?> future = packFuture;
        if (future != null) future.cancel(true);
    }
}

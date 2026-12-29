package io.github.abdurazaaqmohammed.feature.reader.tts;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;
import io.github.abdurazaaqmohammed.domain.reader.tts.ReadAloudPort;
import io.github.abdurazaaqmohammed.feature.reader.ReadAloudCoordinator;
import io.github.abdurazaaqmohammed.feature.reader.SpeechPlayback;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Combines ReadAloudCoordinator, SpeechPlayback, and Android TextToSpeech behind
 * the domain port, preserving the reader's original engine and chunk lifecycle.
 */
public final class ReadAloudPortImpl implements ReadAloudPort {

    private final Context appContext;
    private final ReadAloudCoordinator readAloud;

    private TextToSpeech tts;
    private boolean ttsReady;
    private long ttsGeneration;
    private float speechRate = 1.0f;
    private float pitch = 1.0f;
    private Callback callback;
    private volatile boolean shutdown;

    public ReadAloudPortImpl(Context context) {
        Context app = context.getApplicationContext();
        this.appContext = app != null ? app : context;
        this.readAloud = new ReadAloudCoordinator(new SpeechPlayback.SpeechEngine() {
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
    }

    @Override
    public void setCallback(Callback callback) {
        this.callback = callback;
    }

    @Override
    public boolean isEngineReady() {
        return tts != null && ttsReady;
    }

    @Override
    public boolean isSpeaking() {
        return readAloud.isPlaying();
    }

    @Override
    public boolean isPlaying() {
        return readAloud.isPlaying();
    }

    @Override
    public void ensureEngine(Runnable onReady) {
        if (shutdown) return;
        if (ttsReady && tts != null) {
            if (onReady != null) onReady.run();
            return;
        }
        readAloud.requestStart(onReady);
        if (tts != null) return;
        long initGen = ++ttsGeneration;
        tts = new TextToSpeech(appContext, status -> AppExecutors.mainHandler().post(() -> {
            if (shutdown || tts == null) return;
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true;
                // A missing voice for the system locale falls back to English.
                int language = tts.setLanguage(Locale.getDefault());
                if (language == TextToSpeech.LANG_MISSING_DATA
                        || language == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(Locale.ENGLISH);
                }
                applyPace();
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String utteranceId) { }

                    @Override public void onDone(String utteranceId) {
                        AppExecutors.mainHandler().post(() -> {
                            if (shutdown) return;
                            SpeechPlayback.Result result = readAloud.onDone(utteranceId);
                            if (result == SpeechPlayback.Result.SPOKE_NEXT
                                    || result == SpeechPlayback.Result.IGNORED) {
                                return;
                            }
                            Callback cb = callback;
                            if (result == SpeechPlayback.Result.FAILED) {
                                if (cb != null) cb.onPlaybackFailed();
                                return;
                            }
                            if (cb != null) cb.onUnitFinished();
                            else readAloud.stop();
                        });
                    }

                    @Override public void onError(String utteranceId) {
                        AppExecutors.mainHandler().post(() -> {
                            if (shutdown) return;
                            if (readAloud.onError(utteranceId)) {
                                Callback cb = callback;
                                if (cb != null) cb.onPlaybackError();
                            }
                        });
                    }

                    @Override public void onError(String utteranceId, int errorCode) {
                        onError(utteranceId);
                    }
                });
                if (ttsGeneration == initGen) {
                    readAloud.engineReady();
                    Callback cb = callback;
                    if (cb != null) cb.onEngineReady();
                } else {
                    readAloud.cancelAll();
                }
            } else {
                readAloud.engineFailed();
                try {
                    tts.shutdown();
                } catch (Exception ignored) {
                }
                tts = null;
                ttsReady = false;
                Callback cb = callback;
                if (cb != null) cb.onEngineFailed();
            }
        }));
    }

    @Override
    public void requestWhenTextReady(Runnable start) {
        readAloud.requestWhenTextReady(start);
    }

    @Override
    public void textReady() {
        readAloud.textReady();
    }

    @Override
    public boolean speak(List<String> chunks, String unitTag) {
        return readAloud.start(chunks, unitTag);
    }

    @Override
    public boolean speakText(String text, float fraction, String unitTag) {
        if (shutdown || tts == null || !ttsReady) return false;
        if (text == null || text.trim().isEmpty()) {
            stop();
            return false;
        }
        int offset = (int) (fraction * text.length());
        offset = Math.max(0, Math.min(text.length(), offset));
        while (offset > 0 && offset < text.length() && !Character.isWhitespace(text.charAt(offset - 1))) {
            offset--;
        }
        String speak = ReaderEngine.sanitizeSpeechText(text.substring(offset));
        if (speak.isEmpty()) speak = ReaderEngine.sanitizeSpeechText(text);
        int maxChars = Math.min(1500, Math.max(200, TextToSpeech.getMaxSpeechInputLength() - 200));
        List<String> chunks = ReaderEngine.splitSpeechChunks(speak, maxChars);
        if (chunks.isEmpty()) {
            stop();
            return false;
        }
        return readAloud.start(chunks, unitTag);
    }

    @Override
    public void setSpeechRate(float rate) {
        speechRate = rate;
        if (tts != null && ttsReady) tts.setSpeechRate(rate);
    }

    @Override
    public void setPitch(float pitch) {
        this.pitch = pitch;
        if (tts != null && ttsReady) tts.setPitch(pitch);
    }

    @Override
    public void setPace(float rate, float pitch) {
        speechRate = rate;
        this.pitch = pitch;
        applyPace();
    }

    @Override
    public void stop() {
        readAloud.stop();
    }

    @Override
    public void cancelAll() {
        readAloud.cancelAll();
    }

    @Override
    public void shutdown() {
        shutdown = true;
        ++ttsGeneration;
        readAloud.cancelAll();
        stop();
        if (tts != null) {
            try {
                tts.stop();
            } catch (Exception ignored) {
            }
            try {
                tts.shutdown();
            } catch (Exception ignored) {
            }
            tts = null;
        }
        ttsReady = false;
        callback = null;
    }

    private void applyPace() {
        if (tts != null && ttsReady) {
            tts.setSpeechRate(speechRate);
            tts.setPitch(pitch);
        }
    }
}

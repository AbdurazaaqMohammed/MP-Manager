package io.github.abdurazaaqmohammed.domain.reader.tts;

import java.util.List;

/**
 * Port for reader read-aloud control: lazy speech engine initialization,
 * waiting for engine or page text, chunk playback, pace, and lifecycle teardown.
 * Speech engine and utterance events reach callers through {@link Callback}.
 */
public interface ReadAloudPort {

    interface Callback {
        /** Speech engine finished initializing and pending start requests ran. */
        default void onEngineReady() {
        }

        /** Speech engine failed to initialize. */
        default void onEngineFailed() {
        }

        /** The last chunk of the current unit finished speaking. */
        default void onUnitFinished() {
        }

        /** The speech engine rejected a chunk and playback stopped. */
        default void onPlaybackFailed() {
        }

        /** A current utterance failed and playback stopped. */
        default void onPlaybackError() {
        }
    }

    void setCallback(Callback callback);

    /** True when the speech engine exists and has initialized successfully. */
    boolean isEngineReady();

    boolean isSpeaking();

    boolean isPlaying();

    /** Runs {@code onReady} now when ready, else after engine initialization; starts init if needed. */
    void ensureEngine(Runnable onReady);

    void requestWhenTextReady(Runnable start);

    void textReady();

    boolean speak(List<String> chunks, String unitTag);

    /** Prepares a unit's text at {@code fraction}, splits it for TTS, and starts speaking it. */
    boolean speakText(String text, float fraction, String unitTag);

    void setSpeechRate(float rate);

    void setPitch(float pitch);

    void setPace(float rate, float pitch);

    void stop();

    void cancelAll();

    void shutdown();
}

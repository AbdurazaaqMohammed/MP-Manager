package io.github.abdurazaaqmohammed.feature.reader;

import java.util.List;

/**
 * Ties the waiting requests to the speech playback.
 *
 * <p>A read-aloud tap can wait for two things: the speech engine and PDF page
 * text. This class remembers the engine state, keeps the latest tap per wait,
 * and forwards the chunk progression to {@link SpeechPlayback}. The engine is
 * an interface, so the whole sequence is testable without a real engine.</p>
 */
public final class ReadAloudCoordinator {

    private final ReadAloudRequests requests = new ReadAloudRequests();
    private final SpeechPlayback playback;
    private boolean engineReady;

    public ReadAloudCoordinator(SpeechPlayback.SpeechEngine engine) {
        this.playback = new SpeechPlayback(engine);
    }

    /** Runs {@code start} now when the engine is ready, else after it initializes. */
    public void requestStart(Runnable start) {
        if (engineReady) {
            if (start != null) start.run();
        } else {
            requests.requestStart(start);
        }
    }

    /** Marks the engine as initialized and runs the saved request. */
    public void engineReady() {
        engineReady = true;
        requests.engineReady();
    }

    /** Marks the engine as unavailable and drops every saved request. */
    public void engineFailed() {
        engineReady = false;
        requests.cancelAll();
    }

    /** Saves a request that waits for PDF page text. */
    public void requestWhenTextReady(Runnable start) {
        requests.requestWhenTextReady(start);
    }

    /** Runs the saved PDF text request, if any. */
    public void textReady() {
        requests.textReady();
    }

    /** Drops every waiting request and stops speech. */
    public void cancelAll() {
        requests.cancelAll();
        playback.stop();
    }

    /** Speaks one unit as chunks. Returns false when the engine rejects it. */
    public boolean start(List<String> chunks, String unitTag) {
        return playback.start(chunks, unitTag);
    }

    public SpeechPlayback.Result onDone(String utteranceId) {
        return playback.onDone(utteranceId);
    }

    public boolean onError(String utteranceId) {
        return playback.onError(utteranceId);
    }

    public void stop() {
        playback.stop();
    }

    public boolean isPlaying() {
        return playback.isPlaying();
    }

    public String expectedUtteranceId() {
        return playback.expectedUtteranceId();
    }
}

package io.github.abdurazaaqmohammed.feature.reader;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Speaks one text unit as a queue of chunks and follows the engine callbacks.
 *
 * <p>The engine is a small interface, so the progression is testable without a
 * real speech engine. An utterance id carries a generation, the unit tag and
 * the chunk index. A late callback from an older utterance is therefore
 * ignored instead of speaking the wrong chunk.</p>
 */
public final class SpeechPlayback {

    /** The part of a speech engine that playback needs. */
    public interface SpeechEngine {
        /** Speaks one chunk. Returns false when the engine rejects it. */
        boolean speak(String text, String utteranceId);

        void stop();
    }

    /** What an engine callback did to the playback. */
    public enum Result {
        /** The callback was late, unknown, or playback had stopped. */
        IGNORED,
        /** The next chunk of this unit started. */
        SPOKE_NEXT,
        /** The last chunk of this unit finished. */
        UNIT_FINISHED,
        /** The engine rejected a chunk. Playback stopped. */
        FAILED
    }

    private final SpeechEngine engine;
    private List<String> chunks = Collections.emptyList();
    private int chunkIndex;
    private String unitTag = "";
    private String expectedUtteranceId;
    private boolean playing;
    private long generation;

    public SpeechPlayback(SpeechEngine engine) {
        this.engine = engine;
    }

    public boolean isPlaying() {
        return playing;
    }

    public String expectedUtteranceId() {
        return expectedUtteranceId;
    }

    /**
     * Starts speaking {@code textChunks} for {@code unitTag}.
     *
     * @return true when the first chunk was accepted
     */
    public boolean start(List<String> textChunks, String unitTag) {
        if (textChunks == null || textChunks.isEmpty()) {
            stop();
            return false;
        }
        this.chunks = new ArrayList<>(textChunks);
        this.chunkIndex = 0;
        this.unitTag = unitTag == null ? "" : unitTag;
        this.playing = true;
        this.generation++;
        return speakCurrent();
    }

    /** Handles a finished-utterance callback. */
    public Result onDone(String utteranceId) {
        if (!playing || utteranceId == null || !utteranceId.equals(expectedUtteranceId)) {
            return Result.IGNORED;
        }
        if (chunkIndex + 1 < chunks.size()) {
            chunkIndex++;
            return speakCurrent() ? Result.SPOKE_NEXT : Result.FAILED;
        }
        expectedUtteranceId = null;
        return Result.UNIT_FINISHED;
    }

    /** Handles an error callback. Returns true when it ended this playback. */
    public boolean onError(String utteranceId) {
        if (utteranceId == null || !utteranceId.equals(expectedUtteranceId)) return false;
        stop();
        return true;
    }

    /** Stops speech and drops every pending callback. */
    public void stop() {
        generation++;
        chunks = Collections.emptyList();
        chunkIndex = 0;
        expectedUtteranceId = null;
        if (playing) engine.stop();
        playing = false;
    }

    private boolean speakCurrent() {
        if (!playing || chunkIndex < 0 || chunkIndex >= chunks.size()) {
            expectedUtteranceId = null;
            return false;
        }
        String utteranceId = "reader-tts-" + generation + "-" + unitTag + "-" + chunkIndex;
        expectedUtteranceId = utteranceId;
        if (!engine.speak(chunks.get(chunkIndex), utteranceId)) {
            expectedUtteranceId = null;
            playing = false;
            engine.stop();
            return false;
        }
        return true;
    }
}

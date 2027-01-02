package io.github.abdurazaaqmohammed.feature.reader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import io.github.abdu.feature.reader.SpeechPlayback;

public class SpeechPlaybackTest {

    private static final class FakeEngine implements SpeechPlayback.SpeechEngine {
        final List<String> spoken = new ArrayList<>();
        final List<String> spokenIds = new ArrayList<>();
        int stops;
        boolean accept = true;

        @Override
        public boolean speak(String text, String utteranceId) {
            if (!accept) return false;
            spoken.add(text);
            spokenIds.add(utteranceId);
            return true;
        }

        @Override
        public void stop() {
            stops++;
        }
    }

    @Test
    public void speaksFirstChunkThenAdvancesInOrder() {
        FakeEngine engine = new FakeEngine();
        SpeechPlayback playback = new SpeechPlayback(engine);

        assertTrue(playback.start(Arrays.asList("one", "two", "three"), "7"));
        assertEquals(List.of("one"), engine.spoken);
        String firstId = playback.expectedUtteranceId();
        assertTrue(firstId.contains("-7-0"));

        assertEquals(SpeechPlayback.Result.SPOKE_NEXT, playback.onDone(firstId));
        assertEquals(List.of("one", "two"), engine.spoken);
        String secondId = playback.expectedUtteranceId();
        assertTrue(secondId.contains("-7-1"));

        // A late callback for the old chunk must not move the queue.
        assertEquals(SpeechPlayback.Result.IGNORED, playback.onDone(firstId));
        assertEquals(2, engine.spoken.size());

        assertEquals(SpeechPlayback.Result.SPOKE_NEXT, playback.onDone(secondId));
        assertEquals(SpeechPlayback.Result.UNIT_FINISHED,
                playback.onDone(playback.expectedUtteranceId()));
        assertNull(playback.expectedUtteranceId());
    }

    @Test
    public void stopStopsTheEngineAndIgnoresLateCallbacks() {
        FakeEngine engine = new FakeEngine();
        SpeechPlayback playback = new SpeechPlayback(engine);
        playback.start(Collections.singletonList("only"), "1");
        String id = playback.expectedUtteranceId();

        playback.stop();
        assertFalse(playback.isPlaying());
        assertEquals(1, engine.stops);
        assertEquals(SpeechPlayback.Result.IGNORED, playback.onDone(id));
    }

    @Test
    public void rejectedChunkReportsFailure() {
        FakeEngine engine = new FakeEngine();
        engine.accept = false;
        SpeechPlayback playback = new SpeechPlayback(engine);

        assertFalse(playback.start(Collections.singletonList("text"), "1"));
        assertFalse(playback.isPlaying());
        assertEquals(1, engine.stops);
    }

    @Test
    public void emptyChunksDoNotStart() {
        FakeEngine engine = new FakeEngine();
        SpeechPlayback playback = new SpeechPlayback(engine);

        assertFalse(playback.start(Collections.emptyList(), "1"));
        assertTrue(engine.spoken.isEmpty());
        assertFalse(playback.isPlaying());
    }
}

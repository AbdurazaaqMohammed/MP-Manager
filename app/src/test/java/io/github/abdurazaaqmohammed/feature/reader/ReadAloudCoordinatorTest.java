package io.github.abdurazaaqmohammed.feature.reader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import io.github.abdu.feature.reader.ReadAloudCoordinator;
import io.github.abdu.feature.reader.SpeechPlayback;

public class ReadAloudCoordinatorTest {

    private static final class FakeEngine implements SpeechPlayback.SpeechEngine {
        final List<String> spoken = new ArrayList<>();
        int stops;

        @Override
        public boolean speak(String text, String utteranceId) {
            spoken.add(text);
            return true;
        }

        @Override
        public void stop() {
            stops++;
        }
    }

    @Test
    public void pdfTextThenLateEngineThenChunksThenStop() {
        FakeEngine engine = new FakeEngine();
        ReadAloudCoordinator readAloud = new ReadAloudCoordinator(engine);

        // The user taps read aloud before the engine or the PDF text is ready.
        readAloud.requestWhenTextReady(() ->
                readAloud.requestStart(() ->
                        readAloud.start(Arrays.asList("page part one", "page part two"), "3")));
        assertTrue(engine.spoken.isEmpty());

        // PDF text arrives first; the engine is still initializing.
        readAloud.textReady();
        assertTrue(engine.spoken.isEmpty());

        // The engine finishes initializing and the saved tap speaks.
        readAloud.engineReady();
        assertEquals(List.of("page part one"), engine.spoken);
        String firstId = readAloud.expectedUtteranceId();
        assertTrue(firstId.contains("-3-0"));

        assertEquals(SpeechPlayback.Result.SPOKE_NEXT, readAloud.onDone(firstId));
        assertEquals(List.of("page part one", "page part two"), engine.spoken);

        assertEquals(SpeechPlayback.Result.UNIT_FINISHED,
                readAloud.onDone(readAloud.expectedUtteranceId()));
        assertTrue(readAloud.isPlaying());

        readAloud.stop();
        assertFalse(readAloud.isPlaying());
        assertEquals(1, engine.stops);
        // A late callback after stop must not speak again.
        assertEquals(SpeechPlayback.Result.IGNORED, readAloud.onDone(firstId));
        assertEquals(2, engine.spoken.size());
    }

    @Test
    public void engineFirstThenText() {
        FakeEngine engine = new FakeEngine();
        ReadAloudCoordinator readAloud = new ReadAloudCoordinator(engine);
        readAloud.engineReady();
        readAloud.requestWhenTextReady(() ->
                readAloud.requestStart(() -> readAloud.start(List.of("text"), "1")));
        assertTrue(engine.spoken.isEmpty());

        readAloud.textReady();
        // The engine is already ready, so the request runs immediately.
        assertEquals(List.of("text"), engine.spoken);
    }

    @Test
    public void engineFailureDropsWaitingTap() {
        FakeEngine engine = new FakeEngine();
        ReadAloudCoordinator readAloud = new ReadAloudCoordinator(engine);
        readAloud.requestStart(() -> readAloud.start(List.of("text"), "1"));

        readAloud.engineFailed();
        readAloud.engineReady();
        assertTrue(engine.spoken.isEmpty());
    }
}

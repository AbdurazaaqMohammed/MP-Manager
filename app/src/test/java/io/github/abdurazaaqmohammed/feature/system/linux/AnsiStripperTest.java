package io.github.abdurazaaqmohammed.feature.system.linux;

import io.github.abdu.domain.system.linux.TerminalTranscript;
import org.junit.Test;
import static org.junit.Assert.*;
import io.github.abdu.feature.system.linux.AnsiStripper;

public class AnsiStripperTest {
    @Test public void eraseSequencesAndNulUseTranscriptRules() {
        AnsiStripper stripper = new AnsiStripper();
        TerminalTranscript transcript = new TerminalTranscript();
        consume(transcript, stripper.feed("old\nlong\rX\u001b[K"));
        assertEquals("old\nX", transcript.render(100));
        consume(transcript, stripper.feed("\u001b[2"));
        consume(transcript, stripper.feed("Jnew\u0000text"));
        assertEquals("newtext", transcript.render(100));
    }

    @Test public void backspaceDoesNotEraseControlsOrDependOnChunks() {
        String input = "abc\r\bX";
        TerminalTranscript together = new TerminalTranscript();
        consume(together, new AnsiStripper().feed(input));
        TerminalTranscript split = new TerminalTranscript();
        AnsiStripper stripper = new AnsiStripper();
        for (int i = 0; i < input.length(); i++) consume(split, stripper.feed(input.substring(i, i + 1)));
        assertEquals("Xbc", together.render(100));
        assertEquals(together.render(100), split.render(100));
    }

    private static void consume(TerminalTranscript transcript, String text) {
        transcript.consume(text, AnsiStripper.CLEAR_TO_END, AnsiStripper.CLEAR_SCREEN);
    }
}

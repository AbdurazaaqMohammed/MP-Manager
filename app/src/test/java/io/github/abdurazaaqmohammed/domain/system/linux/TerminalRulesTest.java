package io.github.abdurazaaqmohammed.domain.system.linux;

import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import io.github.abdu.domain.system.linux.TerminalHistory;
import io.github.abdu.domain.system.linux.TerminalInputGate;
import io.github.abdu.domain.system.linux.TerminalTranscript;

public class TerminalRulesTest {
    private static final char CLEAR = '\u0001';

    @Test public void queuedInputStaysCancelledAfterInterruptCompletes() {
        TerminalInputGate gate = new TerminalInputGate();
        int queuedBeforeInterrupt = gate.snapshot();
        gate.invalidate();
        int control = gate.interrupt();
        gate.completeInterrupt();
        assertFalse(gate.permits(queuedBeforeInterrupt, false));
        assertTrue(gate.permits(control, false));
        gate.invalidate();
        assertFalse(gate.permits(control, false));
        assertTrue(gate.permits(gate.snapshot(), false));
    }

    @Test public void completedCurrentLineDoesNotDuplicatePrefix() {
        TerminalTranscript transcript = new TerminalTranscript();
        transcript.consume("abc", CLEAR);
        String before = transcript.render(100);
        transcript.markFrame();
        transcript.consume("def\nabc-tail", CLEAR);
        assertEquals("def\nabc-tail", transcript.renderDelta(100));
        assertEquals(transcript.render(100), before + transcript.renderDelta(100));
    }

    @Test public void rewriteRequiresFullFrame() {
        TerminalTranscript transcript = new TerminalTranscript();
        transcript.consume("abc", CLEAR);
        transcript.render(100);
        transcript.markFrame();
        transcript.consume("\rxyz\nnext", CLEAR);
        assertNull(transcript.renderDelta(100));
    }

    @Test public void newlineFreeOutputAndTabsStayBounded() {
        TerminalTranscript transcript = new TerminalTranscript();
        char[] chars = new char[TerminalTranscript.MAX_CELL_CHARS];
        Arrays.fill(chars, 'a');
        transcript.consume(new String(chars), CLEAR);
        transcript.consume("\t", CLEAR);
        assertEquals(1, transcript.lines.size());
        assertEquals("        ", transcript.currentLine.toString());
        assertEquals(8, transcript.cursor);
    }

    @Test public void carriageReturnBackspaceAndClearRemainDeterministic() {
        TerminalTranscript transcript = new TerminalTranscript();
        transcript.consume("abcdef\rxy\bZ" + CLEAR, CLEAR);
        assertEquals("xZ", transcript.currentLine.toString());
        assertEquals("Z", transcript.dumpTranscript(1));
        assertEquals("", transcript.dumpTranscript(0));
    }

    @Test public void wideCharactersAndBackspaceKeepTabColumns() {
        TerminalTranscript transcript = new TerminalTranscript();
        transcript.consume("\u4E2D\uD83D\uDE00\b\tX", CLEAR);
        assertEquals("\u4E2D      X", transcript.currentLine.toString());
        assertEquals(9, transcript.cursorCol);
        transcript.clearTranscript();
        transcript.consume("e\u0301\tX", CLEAR);
        assertEquals("e\u0301       X", transcript.currentLine.toString());
        assertEquals(9, transcript.cursorCol);
    }

    @Test public void splitSurrogateAndCarriageReturnRemainValid() {
        TerminalTranscript transcript = new TerminalTranscript();
        transcript.consume("\uD83D", CLEAR);
        transcript.consume("\uDE00\tX", CLEAR);
        assertEquals("\uD83D\uDE00      X", transcript.currentLine.toString());
        transcript.consume("\rZ" + CLEAR, CLEAR);
        assertEquals("Z", transcript.currentLine.toString());
        assertEquals(1, transcript.cursorCol);
    }

    @Test public void emojiOverwriteKeepsFollowingText() {
        TerminalTranscript transcript = new TerminalTranscript();
        transcript.consume("\uD83D\uDE00tail\r\uD83D\uDE01", CLEAR);
        assertEquals("\uD83D\uDE01tail", transcript.currentLine.toString());
        assertEquals(2, transcript.cursorCol);
    }

    @Test public void clearScreenInvalidatesFrameAndNulKeepsText() {
        TerminalTranscript transcript = new TerminalTranscript();
        transcript.consume("old\nline", CLEAR);
        transcript.render(100);
        transcript.markFrame();
        transcript.consume("\uE001new\u0000text", CLEAR, '\uE001');
        assertEquals("newtext", transcript.render(100));
        assertNull(transcript.renderDelta(100));
    }

    @Test public void startupHistoryKeepsOlderAndNewerCommands() {
        TerminalHistory history = new TerminalHistory();
        history.remember("new");
        history.mergeLoaded(Arrays.asList("old", "old"));
        assertEquals(Arrays.asList("old", "new"), history.snapshot());
        assertEquals("new", history.recall(-1));
        assertEquals("old", history.recall(-1));
        assertEquals("", history.recall(Integer.MAX_VALUE));
    }

    @Test public void historyRetainsOnlyNewestHundred() {
        TerminalHistory history = new TerminalHistory();
        for (int i = 0; i < 110; i++) history.remember("cmd" + i);
        assertEquals(100, history.snapshot().size());
        assertEquals("cmd10", history.snapshot().get(0));
        assertFalse(history.remember("cmd109"));
    }

    @Test public void interruptCancelsPasteAndBlocksOrdinaryInputUntilComplete() {
        TerminalInputGate gate = new TerminalInputGate();
        int paste = gate.snapshot();
        int control = gate.interrupt();
        assertFalse(gate.permits(paste, false));
        assertFalse(gate.permits(control, false));
        assertTrue(gate.permits(control, true));
        gate.completeInterrupt();
        assertTrue(gate.permits(control, false));
        assertFalse(gate.permits(paste, false));
    }
}

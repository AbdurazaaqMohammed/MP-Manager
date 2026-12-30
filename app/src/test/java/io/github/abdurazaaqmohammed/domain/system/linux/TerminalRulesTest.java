package io.github.abdurazaaqmohammed.domain.system.linux;

import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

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

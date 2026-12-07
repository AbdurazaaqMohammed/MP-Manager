package io.github.abdurazaaqmohammed.feature.system.shell;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class TerminalKeyMapperTest {

    @Test
    public void mapsExtendedTerminalEscapeSequencesAndModifiers() {
        assertEquals("\u001B", TerminalKeyMapper.escapeSequenceFor(TerminalKeyMapper.Key.ESC));
        assertEquals("\t", TerminalKeyMapper.escapeSequenceFor(TerminalKeyMapper.Key.TAB));
        assertEquals("\u001B[A", TerminalKeyMapper.escapeSequenceFor(TerminalKeyMapper.Key.UP));
        assertEquals("\u001B[B", TerminalKeyMapper.escapeSequenceFor(TerminalKeyMapper.Key.DOWN));
        assertEquals("\u001B[C", TerminalKeyMapper.escapeSequenceFor(TerminalKeyMapper.Key.RIGHT));
        assertEquals("\u001B[D", TerminalKeyMapper.escapeSequenceFor(TerminalKeyMapper.Key.LEFT));
        assertEquals("\u001B[5~", TerminalKeyMapper.escapeSequenceFor(TerminalKeyMapper.Key.PGUP));
        assertEquals("\u001B[6~", TerminalKeyMapper.escapeSequenceFor(TerminalKeyMapper.Key.PGDN));
        assertEquals("\u001B[H", TerminalKeyMapper.escapeSequenceFor(TerminalKeyMapper.Key.HOME));
        assertEquals("\u001B[F", TerminalKeyMapper.escapeSequenceFor(TerminalKeyMapper.Key.END));

        assertEquals("\u0003", TerminalKeyMapper.applyCtrl('c'));
        assertEquals("\u0003", TerminalKeyMapper.applyCtrl('C'));
        assertEquals("\u0004", TerminalKeyMapper.applyCtrl('d'));
        assertEquals("\u001A", TerminalKeyMapper.applyCtrl('z'));
        assertNull(TerminalKeyMapper.applyCtrl('1'));
        assertEquals("\u001Bx", TerminalKeyMapper.applyAlt("x"));
    }

    @Test
    public void clampsFontSizesAndFormatsExitAndTermuxArgs() {
        assertEquals(9f, TerminalKeyMapper.clampFontSizeSp(4f), 0.001f);
        assertEquals(24f, TerminalKeyMapper.clampFontSizeSp(40f), 0.001f);
        assertEquals(14f, TerminalKeyMapper.clampFontSizeSp(14f), 0.001f);
        assertEquals("EXIT 0", TerminalKeyMapper.formatExitBadge(0));
        assertEquals("EXIT 127", TerminalKeyMapper.formatExitBadge(127));
        assertArrayEquals(new String[]{"-c", "id"}, TerminalKeyMapper.buildTermuxArguments(" id "));
        assertArrayEquals(new String[]{"-c", "pwd && ls -la"}, TerminalKeyMapper.buildTermuxArguments(""));
    }
}

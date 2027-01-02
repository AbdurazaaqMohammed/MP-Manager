package io.github.abdurazaaqmohammed.domain.tools.shell;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.tools.shell.CommandLineRules;

public class CommandLineRulesTest {

    // translateToDeviceShell (original line 747)

    @Test
    public void translateNullReturnsEmpty() {
        assertEquals("", CommandLineRules.defaultInstance.translateToDeviceShell(null));
    }

    @Test
    public void translateEmptyReturnsEmpty() {
        assertEquals("", CommandLineRules.defaultInstance.translateToDeviceShell(""));
    }

    @Test
    public void translateAdbShellPrefixIsStripped() {
        assertEquals("pm list packages",
                CommandLineRules.defaultInstance.translateToDeviceShell("adb shell pm list packages"));
    }

    @Test
    public void translateAdbShellAloneBecomesWhoami() {
        assertEquals("whoami",
                CommandLineRules.defaultInstance.translateToDeviceShell("adb shell"));
    }

    @Test
    public void translateAdbDeviceSelectorIsStripped() {
        assertEquals("ls",
                CommandLineRules.defaultInstance.translateToDeviceShell("adb -s EMU shell ls"));
    }

    @Test
    public void translateSuMinusCCQuoteIsStripped() {
        assertEquals("ls -la",
                CommandLineRules.defaultInstance.translateToDeviceShell("su -c 'ls -la'"));
    }

    @Test
    public void translateSuAloneBecomesId() {
        assertEquals("id",
                CommandLineRules.defaultInstance.translateToDeviceShell("su"));
    }

    @Test
    public void translateAdbTabShellIsStripped() {
        assertEquals("whoami",
                CommandLineRules.defaultInstance.translateToDeviceShell("  adb\tshell whoami  "));
    }

    // matchesCurrentFilter (original line 1423)

    @Test
    public void filterEmptyQueryMatchesAnyLine() {
        assertTrue(CommandLineRules.defaultInstance.matchesCurrentFilter("anything", ""));
    }

    @Test
    public void filterNullQueryMatchesAnyLine() {
        assertTrue(CommandLineRules.defaultInstance.matchesCurrentFilter("anything", null));
    }

    @Test
    public void filterMatchIsCaseInsensitive() {
        assertTrue(CommandLineRules.defaultInstance.matchesCurrentFilter("Hello World", "world"));
        assertTrue(CommandLineRules.defaultInstance.matchesCurrentFilter("ABC", "abc"));
    }

    @Test
    public void filterNonMatchReturnsFalse() {
        assertFalse(CommandLineRules.defaultInstance.matchesCurrentFilter("abc", "xyz"));
    }

    // parseHistoryEntries (original lines 340-347)

    @Test
    public void historyNullYieldsNoEntries() {
        assertArrayEquals(new String[0], CommandLineRules.defaultInstance.parseHistoryEntries(null));
    }

    @Test
    public void historyEmptyYieldsNoEntries() {
        assertArrayEquals(new String[0], CommandLineRules.defaultInstance.parseHistoryEntries(""));
    }

    @Test
    public void historySplitsOnNewline() {
        assertArrayEquals(new String[]{"a", "b"},
                CommandLineRules.defaultInstance.parseHistoryEntries("a\nb"));
    }

    @Test
    public void historyDropsDuplicates() {
        assertArrayEquals(new String[]{"a", "b"},
                CommandLineRules.defaultInstance.parseHistoryEntries("a\na\nb"));
    }

    @Test
    public void historyTrimsAndDropsBlankLines() {
        assertArrayEquals(new String[]{"a", "b"},
                CommandLineRules.defaultInstance.parseHistoryEntries(" a \n\nb "));
    }

    @Test
    public void historyKeepsFirstOccurrenceOrder() {
        assertArrayEquals(new String[]{"a", "b", "c"},
                CommandLineRules.defaultInstance.parseHistoryEntries("a\nb\na\nc"));
    }

    // formatStderrLines (original lines 1359-1364)

    @Test
    public void stderrEmptyYieldsNoLines() {
        assertArrayEquals(new String[0], CommandLineRules.defaultInstance.formatStderrLines(""));
    }

    @Test
    public void stderrPlainLinesGetPrefix() {
        assertArrayEquals(new String[]{"[stderr] err1", "[stderr] err2"},
                CommandLineRules.defaultInstance.formatStderrLines("err1\nerr2"));
    }

    @Test
    public void stderrTrailingNewlineDropsLastEmptyPart() {
        assertArrayEquals(new String[]{"[stderr] err1"},
                CommandLineRules.defaultInstance.formatStderrLines("err1\n"));
    }

    @Test
    public void stderrCarriageReturnsNormalizeToNewlines() {
        assertArrayEquals(new String[]{"[stderr] a", "[stderr] b"},
                CommandLineRules.defaultInstance.formatStderrLines("a\rb"));
    }

    @Test
    public void stderrCrlfNormalizesToNewlines() {
        assertArrayEquals(new String[]{"[stderr] a", "[stderr] b"},
                CommandLineRules.defaultInstance.formatStderrLines("a\r\nb"));
    }
}

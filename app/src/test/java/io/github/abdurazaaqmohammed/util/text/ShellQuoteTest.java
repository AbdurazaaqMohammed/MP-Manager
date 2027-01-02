package io.github.abdurazaaqmohammed.util.text;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.util.text.ShellQuote;

public class ShellQuoteTest {

    @Test
    public void plainPathsStayUnquoted() {
        assertEquals("/dev/block/mmcblk0p1",
                ShellQuote.escapeShellArg("/dev/block/mmcblk0p1"));
    }

    @Test
    public void apostrophesUseClosedQuoteEscape() {
        // the standard '...'\''...' pattern: an apostrophe closes the quoted
        // section, escapes itself, and reopens, so the shell sees one argument
        assertEquals("'/sdcard/John'\\''s Photos/img.img'",
                ShellQuote.escapeShellArg("/sdcard/John's Photos/img.img"));
    }

    @Test
    public void shellMetacharactersGetQuoted() {
        assertEquals("'/tmp/a;b.img'", ShellQuote.escapeShellArg("/tmp/a;b.img"));
        assertEquals("'/tmp/$(id).img'", ShellQuote.escapeShellArg("/tmp/$(id).img"));
    }
}

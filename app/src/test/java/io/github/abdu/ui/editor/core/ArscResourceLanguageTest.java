package io.github.abdu.ui.editor.core;
import org.junit.Test;

import io.github.rosemoe.sora.lang.styling.MappedSpans;
import io.github.rosemoe.sora.lang.styling.Span;
import io.github.rosemoe.sora.lang.styling.Spans;
import io.github.rosemoe.sora.lang.styling.TextStyle;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import io.github.abdu.ui.editor.core.ArscResourceLanguage;

/** Exercises the actual Sora builder, including the empty buffer used when opening an editor. */
public class ArscResourceLanguageTest {
    @Test public void emptyBufferHasOneNormalLine() {
        MappedSpans spans = ArscResourceLanguage.buildSpans(new Content(""));
        assertEquals(1, spans.getLineCount());
        assertForeground(spans, 0, 0, EditorColorScheme.TEXT_NORMAL);
    }

    @Test public void resourceLinesKeepColorsAndBlankLinesWithoutInvalidPositions() {
        String line = "<string name=\"about\">About</string>";
        Content content = new Content(line + "\n\n  " + line + "\n");
        MappedSpans spans = ArscResourceLanguage.buildSpans(content);
        assertEquals(content.getLineCount(), spans.getLineCount());
        assertForeground(spans, 0, 0, ArscResourceLanguage.TAG_COLOR_ID);
        assertForeground(spans, 0, line.indexOf("name"), EditorColorScheme.TEXT_NORMAL);
        assertForeground(spans, 0, line.indexOf('='), ArscResourceLanguage.ATTR_COLOR_ID);
        assertForeground(spans, 0, line.indexOf('>'), ArscResourceLanguage.TAG_COLOR_ID);
        assertForeground(spans, 0, line.indexOf("About"), EditorColorScheme.TEXT_NORMAL);
        assertForeground(spans, 0, line.indexOf("</string>"), ArscResourceLanguage.TAG_COLOR_ID);
        assertForeground(spans, 1, 0, EditorColorScheme.TEXT_NORMAL);
        assertForeground(spans, 2, 0, EditorColorScheme.TEXT_NORMAL);
        assertForeground(spans, 2, 2, ArscResourceLanguage.TAG_COLOR_ID);
        assertForeground(spans, 3, 0, EditorColorScheme.TEXT_NORMAL);
    }

    private static void assertForeground(MappedSpans spans, int line, int column, int color) {
        Spans.Reader reader = spans.read();
        reader.moveToLine(line);
        assertTrue(reader.getSpanCount() > 0);
        Span active = reader.getSpanAt(0);
        assertEquals(0, active.getColumn());
        for (int i = 1; i < reader.getSpanCount(); i++) {
            Span candidate = reader.getSpanAt(i);
            if (candidate.getColumn() > column) break;
            active = candidate;
        }
        assertEquals(color, TextStyle.getForegroundColorId(active.getStyle()));
    }
}

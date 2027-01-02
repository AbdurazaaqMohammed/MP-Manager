package io.github.abdurazaaqmohammed.domain.editor.arsc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.util.List;
import io.github.abdu.domain.editor.arsc.ArscResourceText;

public class ArscResourceTextTest {

    @Test
    public void escape_serialize_and_single_pass_unescape() {
        assertEquals("<string name=\"a&amp;b\">x&lt;y&gt;</string>",
                ArscResourceText.serializeLine("a&b", "x<y>"));
        assertEquals("", ArscResourceText.escapeText(null));
        assertEquals("a&#10;b", ArscResourceText.escapeText("a\nb"));
        assertEquals("q&quot;q", ArscResourceText.escapeAttr("q\"q"));
        assertEquals("&lt;", ArscResourceText.unescape("&amp;lt;"));
        assertEquals("A", ArscResourceText.unescape("&#65;"));
        assertEquals("B", ArscResourceText.unescape("&#x42;"));
        assertEquals("no&entity", ArscResourceText.unescape("no&entity"));
    }

    @Test
    public void parse_happy_path_and_rejections() throws IOException {
        List<ArscResourceText.Entry> entries = ArscResourceText.parse(
                "<resources>\n<string name=\"a\">v1</string>\n"
                + "<string name=\"b\">v2</string>\n</resources>");
        assertEquals(2, entries.size());
        assertEquals("a", entries.get(0).name);
        assertEquals("v1", entries.get(0).value);
        assertEquals("b", entries.get(1).name);
        IOException dup = assertThrows(IOException.class, () -> ArscResourceText.parse(
                "<string name=\"a\">1</string>\n<string name=\"a\">2</string>"));
        assertTrue(dup.getMessage().contains("Duplicate resource name 'a' at line 2"));
        IOException raw = assertThrows(IOException.class, () -> ArscResourceText.parse(
                "<string name=\"a\">x<y</string>"));
        assertTrue(raw.getMessage().contains("escape '<' as &lt;"));
    }
}
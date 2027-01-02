package io.github.abdurazaaqmohammed.ui.editor.dex.GraphDot;

import io.github.abdu.ui.editor.dex.GraphDot.GraphImageExporter;
import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Pure-JVM checks for the flowchart image export helpers. */
public class GraphImageExporterTest {

    @Test
    public void targetSizeKeepsAspectWithinLongEdgeCap() {
        assertArrayEquals(new int[]{2400, 1200},
                GraphImageExporter.computeTargetSize(400f, 200f, 2400));
        assertArrayEquals(new int[]{1200, 2400},
                GraphImageExporter.computeTargetSize(200f, 400f, 2400));
        assertArrayEquals(new int[]{2400, 2400},
                GraphImageExporter.computeTargetSize(0f, 0f, 2400));
    }

    @Test
    public void jsonLiteralUnescapeHandlesEscapesAndUnicode() {
        assertEquals("<svg>\n</svg>", GraphImageExporter.unescapeJsonString(
                "\"<svg>\\n</svg>\""));
        assertEquals("a\"b\\c/d", GraphImageExporter.unescapeJsonString(
                "\"a\\\"b\\\\c\\/d\""));
        assertEquals("<svg>→</svg>", GraphImageExporter.unescapeJsonString(
                "\"<svg>\\u2192</svg>\""));
        assertEquals("", GraphImageExporter.unescapeJsonString(null));
        assertEquals("plain", GraphImageExporter.unescapeJsonString("plain"));
    }

    @Test
    public void fileNameIsSanitizedAndBounded() {
        String name = GraphImageExporter.safeFileName(
                "com/example/Foo$Bar", "onCreate(Bundle)-> /weird:");
        assertTrue(name.endsWith(".png"));
        assertTrue(name.contains("com_example_foo_bar"));
        assertTrue(name.length() <= 124);
        for (char c : name.toCharArray()) {
            assertTrue("unexpected char " + c,
                    Character.isLetterOrDigit(c) || c == '.' || c == '_' || c == '-');
        }
        assertEquals("graph_.png", GraphImageExporter.safeFileName(null, null));
    }
}

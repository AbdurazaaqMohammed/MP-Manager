package io.github.abdurazaaqmohammed.ui.editor;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Source invariant for the compact editor header bar: the legacy 48dp bottom
 * status strip is removed from fragment_unified_editor.xml, and the replacement
 * status controls in the slim header bar stay keyboard focusable.
 */
public class EditorStatusStripLayoutTest {

    private static final String LAYOUT = "layout/fragment_unified_editor.xml";

    /** Locates app/src/main/res whether tests run from the module or repo root. */
    private static Path layoutFile() {
        Path cwd = Paths.get("").toAbsolutePath();
        Path[] candidates = {
                cwd, cwd.resolve("app"),
                cwd.getParent() == null ? null : cwd.getParent().resolve("app")
        };
        for (Path candidate : candidates) {
            if (candidate != null) {
                Path file = candidate.resolve("src/main/res").resolve(LAYOUT);
                if (file.toFile().isFile()) {
                    return file;
                }
            }
        }
        throw new AssertionError(LAYOUT + " not found relative to " + cwd);
    }

    private static String readLayout() throws IOException {
        return new String(Files.readAllBytes(layoutFile()), StandardCharsets.UTF_8);
    }

    /** Returns the opening tag carrying {@code @+id/<id>} (self-closing or not). */
    private static String blockForId(String xml, String id) {
        int idIndex = xml.indexOf("@+id/" + id);
        assertTrue("No @+id/" + id + " found in " + LAYOUT, idIndex >= 0);
        int start = xml.lastIndexOf('<', idIndex);
        int end = xml.indexOf('>', idIndex);
        assertTrue("Unterminated element for @+id/" + id + " in " + LAYOUT,
                start >= 0 && end > idIndex);
        return xml.substring(start, end + 1);
    }

    @Test
    public void statusControlsLiveInHeaderAndAreFocusable() throws IOException {
        String xml = readLayout();
        assertFalse("editor_status_strip should be removed from " + LAYOUT,
                xml.contains("@+id/editor_status_strip"));

        for (String id : new String[]{"status_cursor_btn", "status_eol_btn", "status_charset_btn"}) {
            String control = blockForId(xml, id);
            assertTrue(id + " must be keyboard focusable in " + LAYOUT + ", block: " + control,
                    control.contains("android:focusable=\"true\""));
        }
    }
}

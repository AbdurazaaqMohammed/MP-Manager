package io.github.abdurazaaqmohammed.ui.editor;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.assertTrue;

/**
 * Source invariant for the interactive editor status strip: its controls (cursor
 * jump, LF/CRLF toggle, charset picker) are touch targets, so the strip and each
 * control must meet the project's 48dp minimum. Regression guard for the original
 * 30dp container, which capped every control's touch height at 30dp. The controls
 * are TextViews acting as buttons, so each must also be keyboard focusable.
 */
public class EditorStatusStripLayoutTest {

    private static final String LAYOUT = "layout/fragment_unified_editor.xml";
    private static final double MIN_TOUCH_DP = 48.0;

    /** Locates mp-ui/src/main/res whether tests run from the module or repo root. */
    private static Path layoutFile() {
        Path cwd = Paths.get("").toAbsolutePath();
        Path[] candidates = {
                cwd, cwd.resolve("mp-ui"),
                cwd.getParent() == null ? null : cwd.getParent().resolve("mp-ui")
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

    private static double dpValue(String block, String attr) {
        Matcher m = Pattern.compile("android:" + attr + "=\"([0-9]+(?:\\.[0-9]+)?)dp\"")
                .matcher(block);
        return m.find() ? Double.parseDouble(m.group(1)) : 0.0;
    }

    private static double effectiveHeightDp(String block) {
        return Math.max(dpValue(block, "layout_height"), dpValue(block, "minHeight"));
    }

    private static double effectiveWidthDp(String block) {
        return Math.max(dpValue(block, "layout_width"), dpValue(block, "minWidth"));
    }

    @Test
    public void statusStripAndControlsMeet48dpTouchTarget() throws IOException {
        String xml = readLayout();

        String strip = blockForId(xml, "editor_status_strip");
        assertTrue("editor_status_strip must be at least 48dp tall (was 30dp), block: " + strip,
                effectiveHeightDp(strip) >= MIN_TOUCH_DP);

        for (String id : new String[]{"status_cursor_btn", "status_eol_btn", "status_charset_btn"}) {
            String control = blockForId(xml, id);
            assertTrue(id + " must be at least 48dp tall, block: " + control,
                    effectiveHeightDp(control) >= MIN_TOUCH_DP);
            assertTrue(id + " must be at least 48dp wide, block: " + control,
                    effectiveWidthDp(control) >= MIN_TOUCH_DP);
            assertTrue(id + " must be keyboard focusable, block: " + control,
                    control.contains("android:focusable=\"true\""));
        }
    }
}

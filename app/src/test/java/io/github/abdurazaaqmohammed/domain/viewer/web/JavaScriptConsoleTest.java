package io.github.abdurazaaqmohammed.domain.viewer.web;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import io.github.abdu.domain.viewer.web.ConsoleLogEntry;
import io.github.abdu.domain.viewer.web.JavaScriptConsole;

/** Unit tests for JavaScriptConsole filtering, eviction, and restore-id behavior. */
public class JavaScriptConsoleTest {

    @Test
    public void filter_and_snapshot() {
        JavaScriptConsole c = new JavaScriptConsole();
        assertNotNull(c.getSessionNonce());
        c.append(ConsoleLogEntry.LogLevel.ERROR, "Exception at line", "https://a/x.js", 3, null, null, 0);
        c.append(ConsoleLogEntry.LogLevel.LOG, "hello world", "https://a/x.js", 1, null, null, 0);
        assertEquals(2, c.snapshot().size());
        assertEquals(1, c.filter(ConsoleLogEntry.LogLevel.ERROR, null).size());
        assertEquals(1, c.filter(null, "exception").size());
        assertEquals(2, c.filter(null, "x.js").size());
        assertEquals(0, c.filter(ConsoleLogEntry.LogLevel.WARN, "").size());
    }

    @Test
    public void max_entries_and_restore_ids() {
        JavaScriptConsole c = new JavaScriptConsole();
        for (int i = 0; i <= 501; i++) {
            c.append(ConsoleLogEntry.LogLevel.LOG, "m" + i, null, 0, null, null, 0);
        }
        assertEquals(500, c.snapshot().size());
        assertEquals("m2", c.snapshot().get(0).message);
        ConsoleLogEntry restored =
                new ConsoleLogEntry(99, 0, ConsoleLogEntry.LogLevel.LOG, "restored", null, 0, null, null, 0);
        c.restoreAll(List.of(restored));
        assertEquals(1, c.snapshot().size());
        assertEquals(99, c.snapshot().get(0).id);
        c.append(ConsoleLogEntry.LogLevel.LOG, "after", null, 0, null, null, 0);
        assertEquals(503, c.snapshot().get(1).id);
    }
}

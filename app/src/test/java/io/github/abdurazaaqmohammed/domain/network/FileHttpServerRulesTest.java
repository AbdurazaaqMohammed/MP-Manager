package io.github.abdurazaaqmohammed.domain.network;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.domain.network.FileHttpServerRules;

public class FileHttpServerRulesTest {
    private final FileHttpServerRules r = FileHttpServerRules.defaultInstance;

    @Test
    public void cases0() {
        assertEquals("Error", r.reason(0));
        assertEquals("Error", r.reason(1));
        assertEquals("Error", r.reason(-1));
        assertEquals("Error", r.reason(10));
        assertEquals("Error", r.reason(255));
        assertEquals("Error", r.reason(-16));
        assertEquals("0 B", r.formatSize(0L));
        assertEquals("1 B", r.formatSize(1L));
        assertEquals("-1 B", r.formatSize(-1L));
        assertEquals("100 B", r.formatSize(100L));
        assertEquals("1.0 KB", r.formatSize(1024L));
    }
}

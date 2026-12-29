package io.github.abdurazaaqmohammed.domain.rules;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FileHttpServerDomainRulesTest {
    private final FileHttpServerDomainRules r = FileHttpServerDomainRules.defaultInstance;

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

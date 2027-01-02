package io.github.abdurazaaqmohammed.domain.files;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import io.github.abdu.domain.files.ByteUnitFormatRules;

public class ByteUnitFormatRulesTest {

    private final ByteUnitFormatRules rules = ByteUnitFormatRules.defaultInstance;

    @Test
    public void formatBytes_small_values() {
        assertEquals("0 B", rules.formatBytes(0));
        assertEquals("1023 B", rules.formatBytes(1023));
        assertEquals("1.0 KB", rules.formatBytes(1024));
        assertEquals("1.5 KB", rules.formatBytes(1536));
    }

    @Test
    public void formatBytes_large_values() {
        assertEquals("1.0 MB", rules.formatBytes(1048576));
        assertEquals("1.0 GB", rules.formatBytes(1024L * 1024 * 1024));
        assertEquals("5.0 GB", rules.formatBytes(5L * 1024 * 1024 * 1024));
        assertEquals("0 B", rules.formatBytes(0));
    }
}

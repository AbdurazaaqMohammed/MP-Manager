package io.github.abdurazaaqmohammed.domain.files;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class FtpProfileRulesTest {
    private static final FtpProfileRules R = FtpProfileRules.defaultInstance;

    @Test
    public void findsMatchingOptionIndex() {
        String[] opts = {"plain", "ssl", "tls"};
        assertEquals(0, R.getSecurityTypeIndex("plain", opts));
        assertEquals(1, R.getSecurityTypeIndex("ssl", opts));
        assertEquals(2, R.getSecurityTypeIndex("tls", opts));
    }

    @Test
    public void unknownOrNullFallsBackToZero() {
        String[] opts = {"plain", "ssl"};
        assertEquals(0, R.getSecurityTypeIndex("unknown", opts));
        assertEquals(0, R.getSecurityTypeIndex(null, opts));
        assertEquals(0, R.getSecurityTypeIndex("plain", null));
        assertEquals(0, R.getSecurityTypeIndex("plain", new String[0]));
    }

    @Test
    public void worksWithLocalizedLabels() {
        String[] opts = {"无", "加密"};
        assertEquals(1, R.getSecurityTypeIndex("加密", opts));
    }
}

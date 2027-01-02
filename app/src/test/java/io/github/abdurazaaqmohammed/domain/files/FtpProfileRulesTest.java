package io.github.abdurazaaqmohammed.domain.files;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.domain.files.FtpProfileRules;

public class FtpProfileRulesTest {
    private static final FtpProfileRules R = FtpProfileRules.defaultInstance;

    @Test
    public void findsMatchingOptionIndex() {
        String[] opts = {"plain", "ssl", "tls"};
        assertEquals(0, R.securityTypeFromLabel("plain", opts).index());
        assertEquals(1, R.securityTypeFromLabel("ssl", opts).index());
        assertEquals(2, R.securityTypeFromLabel("tls", opts).index());
    }

    @Test
    public void unknownOrNullFallsBackToZero() {
        String[] opts = {"plain", "ssl"};
        assertEquals(0, R.securityTypeFromLabel("unknown", opts).index());
        assertEquals(0, R.securityTypeFromLabel(null, opts).index());
        assertEquals(0, R.securityTypeFromLabel("plain", null).index());
        assertEquals(0, R.securityTypeFromLabel("plain", new String[0]).index());
    }

    @Test
    public void worksWithLocalizedLabels() {
        String[] opts = {"无", "加密"};
        assertEquals(1, R.securityTypeFromLabel("加密", opts).index());
    }
}

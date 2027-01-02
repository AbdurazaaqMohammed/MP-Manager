package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.apk.ApkSignatureRules;

public class ApkSignatureRulesTest {
    private final ApkSignatureRules rules = ApkSignatureRules.defaultInstance;

    @Test
    public void debugCertificateMatchesCaseAndSurroundingSubject() {
        assertTrue(rules.isDebugCert("CN=Android Debug,O=Android"));
        assertTrue(rules.isDebugCert("EMAILADDRESS=dev@example.com, cn=android debug"));
        assertFalse(rules.isDebugCert(null));
        assertFalse(rules.isDebugCert("CN=Release,O=Example"));
    }

    @Test
    public void v1AloneOrSeparatedByPunctuationIsV1Only() {
        assertTrue(rules.isV1Only("V1"));
        assertTrue(rules.isV1Only("v1"));
        assertTrue(rules.isV1Only("V1,;"));
        assertFalse(rules.isV1Only("V1, V2"));
        assertFalse(rules.isV1Only("V2, V1"));
        assertFalse(rules.isV1Only("V3, V1"));
        assertFalse(rules.isV1Only("V3.1, V1"));
        assertFalse(rules.isV1Only("V1, V4"));
    }

    @Test
    public void absentOrUnknownSchemesAreNotV1Only() {
        assertFalse(rules.isV1Only(null));
        assertFalse(rules.isV1Only(""));
        assertFalse(rules.isV1Only("V2"));
        assertFalse(rules.isV1Only("unknown"));
    }
}

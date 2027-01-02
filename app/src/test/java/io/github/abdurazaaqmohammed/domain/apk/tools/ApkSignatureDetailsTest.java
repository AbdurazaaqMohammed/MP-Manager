package io.github.abdurazaaqmohammed.domain.apk.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;
import io.github.abdu.domain.apk.tools.ApkSignatureDetails;
import io.github.abdu.domain.apk.tools.ApkSignatureDetails;
import io.github.abdu.domain.apk.tools.ApkSignatureDetails;
import io.github.abdu.domain.apk.tools.ApkSignatureDetails;
import io.github.abdu.domain.apk.tools.ApkSignatureDetails;
import io.github.abdu.domain.apk.tools.ApkSignatureDetails;
import io.github.abdu.domain.apk.tools.ApkSignatureDetails;
import io.github.abdu.domain.apk.tools.ApkSignatureDetails;

public class ApkSignatureDetailsTest {

    @Test
    public void all_null_defaults() {
        ApkSignatureDetails bare = new ApkSignatureDetails(null, null, false, null, null, null, null, false);
        assertEquals("", bare.statusLabel());
        assertEquals("", bare.schemes());
        assertEquals("", bare.certSha256());
        assertEquals("", bare.certSha1());
        assertEquals("", bare.certMd5());
        assertEquals(true, bare.errors().isEmpty());
        assertEquals(false, bare.verified());
        assertEquals(false, bare.hasSigningMaterial());
    }

    @Test
    public void defensive_errors_and_roundtrip() {
        List<String> errors = new ArrayList<>();
        errors.add("e1");
        ApkSignatureDetails d = new ApkSignatureDetails("ok", "v1+v2", true, errors,
                "s256", "s1", "md5", true);
        errors.add("leak");
        assertEquals(1, d.errors().size());
        try {
            d.errors().add("x");
            fail("errors must be unmodifiable");
        } catch (UnsupportedOperationException expected) {
            // target contract
        }
        assertEquals("ok", d.statusLabel());
        assertEquals("v1+v2", d.schemes());
        assertEquals("s256", d.certSha256());
        assertEquals(true, d.verified());
        assertEquals(true, d.hasSigningMaterial());
    }
}
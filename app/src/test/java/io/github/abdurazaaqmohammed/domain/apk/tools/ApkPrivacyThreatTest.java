package io.github.abdurazaaqmohammed.domain.apk.tools;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.domain.apk.tools.ApkPrivacyThreat;
import io.github.abdu.domain.apk.tools.ApkPrivacyThreat;
import io.github.abdu.domain.apk.tools.ApkPrivacyThreat;
import io.github.abdu.domain.apk.tools.ApkPrivacyThreat;
import io.github.abdu.domain.apk.tools.ApkPrivacyThreat;
import io.github.abdu.domain.apk.tools.ApkPrivacyThreat;
import io.github.abdu.domain.apk.tools.ApkPrivacyThreat;
import io.github.abdu.domain.apk.tools.ApkPrivacyThreat;

public class ApkPrivacyThreatTest {

    @Test
    public void null_defaults() {
        ApkPrivacyThreat bare = new ApkPrivacyThreat(null, null, null, null, null, null, false, 0);
        assertEquals("", bare.category());
        assertEquals("", bare.title());
        assertEquals("", bare.description());
        assertEquals("", bare.targetClass());
        assertEquals("", bare.targetMethod());
        assertEquals("", bare.excisionType());
        assertEquals(false, bare.requiresRoot());
        assertEquals(0, bare.occurrences());
    }

    @Test
    public void roundtrip_accessors() {
        ApkPrivacyThreat t = new ApkPrivacyThreat("crypto", "AES misuse", "weak mode",
                "com.a.B", "doWork", "rewrite", true, 3);
        assertEquals("crypto", t.category());
        assertEquals("AES misuse", t.title());
        assertEquals("weak mode", t.description());
        assertEquals("com.a.B", t.targetClass());
        assertEquals("doWork", t.targetMethod());
        assertEquals("rewrite", t.excisionType());
        assertEquals(true, t.requiresRoot());
        assertEquals(3, t.occurrences());
    }
}
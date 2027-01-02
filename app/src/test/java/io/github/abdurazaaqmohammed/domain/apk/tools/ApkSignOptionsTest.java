package io.github.abdurazaaqmohammed.domain.apk.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import io.github.abdu.domain.apk.tools.ApkSignOptions;
import io.github.abdu.domain.apk.tools.ApkSignOptions;
import io.github.abdu.domain.apk.tools.ApkSignOptions;
import io.github.abdu.domain.apk.tools.ApkSignOptions;
import io.github.abdu.domain.apk.tools.ApkSignOptions;
import io.github.abdu.domain.apk.tools.ApkSignOptions;
import io.github.abdu.domain.apk.tools.ApkSignOptions;
import io.github.abdu.domain.apk.tools.ApkSignOptions;
import io.github.abdu.domain.apk.tools.ApkSignOptions;
import io.github.abdu.domain.apk.tools.ApkSignOptions;

public class ApkSignOptionsTest {

    @Test
    public void builder_defaults() {
        ApkSignOptions o = ApkSignOptions.builder().build();
        assertNull(o.keyFile());
        assertNull(o.password());
        assertTrue(o.v1() && o.v2() && o.v3());
        assertFalse(o.v4());
        assertTrue(o.zipalign());
        assertNull(o.signedBy());
        assertNull(o.keyAlias());
    }

    @Test
    public void setters_and_toBuilder_roundtrip() {
        ApkSignOptions o = ApkSignOptions.builder().keyFile(new File("k.jks"))
                .password("pw").v1(false).v4(true).signedBy("me").keyAlias("alias").build();
        assertFalse(o.v1());
        assertTrue(o.v4());
        assertEquals("pw", o.password());
        assertEquals("alias", o.keyAlias());
        ApkSignOptions copy = o.toBuilder().v1(true).build();
        assertTrue(copy.v1());
        assertTrue(copy.v4());
        assertEquals("k.jks", copy.keyFile().getName());
        assertEquals("me", copy.signedBy());
    }
}
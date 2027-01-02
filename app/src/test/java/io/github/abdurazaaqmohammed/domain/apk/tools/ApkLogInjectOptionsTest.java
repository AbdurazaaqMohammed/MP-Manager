package io.github.abdurazaaqmohammed.domain.apk.tools;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.domain.apk.tools.ApkLogInjectOptions;
import io.github.abdu.domain.apk.tools.ApkLogInjectOptions;
import io.github.abdu.domain.apk.tools.ApkLogInjectOptions;
import io.github.abdu.domain.apk.tools.ApkLogInjectOptions;
import io.github.abdu.domain.apk.tools.ApkLogInjectOptions;
import io.github.abdu.domain.apk.tools.ApkLogInjectOptions;
import io.github.abdu.domain.apk.tools.ApkLogInjectOptions;
import io.github.abdu.domain.apk.tools.ApkLogInjectOptions;
import io.github.abdu.domain.apk.tools.ApkLogInjectOptions;
import io.github.abdu.domain.apk.tools.ApkLogInjectOptions;

public class ApkLogInjectOptionsTest {

    @Test
    public void builder_defaults_match_record_contract() {
        ApkLogInjectOptions o = ApkLogInjectOptions.builder().build();
        assertEquals(true, o.includeConstructors());
        assertEquals(false, o.includeStaticInitializers());
        assertEquals(true, o.skipLibraries());
        assertEquals(false, o.includeSynthetic());
        assertEquals(true, o.logEntry());
        assertEquals(true, o.logExit());
        assertEquals(false, o.logFieldReads());
        assertEquals(false, o.logFieldWrites());
        assertEquals(false, o.logArguments());
        assertEquals(false, o.logReturnValues());
        assertEquals("d", o.logLevel());
        assertEquals("both", o.outputMode());
        assertEquals("", o.logFilePath());
        assertEquals("", o.packageName());
    }

    @Test
    public void toBuilder_roundtrip_and_overrides() {
        ApkLogInjectOptions base = ApkLogInjectOptions.builder().build();
        assertEquals(base, base.toBuilder().build());
        ApkLogInjectOptions changed = base.toBuilder()
                .includeConstructors(false).skipLibraries(false)
                .logFieldReads(true).logLevel("v").packageName("com.example").build();
        assertEquals(false, changed.includeConstructors());
        assertEquals(false, changed.skipLibraries());
        assertEquals(true, changed.logFieldReads());
        assertEquals("v", changed.logLevel());
        assertEquals("com.example", changed.packageName());
        assertEquals(true, changed.logEntry());
        assertEquals("both", changed.outputMode());
    }
}
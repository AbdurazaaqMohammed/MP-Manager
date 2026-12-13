package io.github.abdurazaaqmohammed.feature.apk.deepopt;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

public class RepackUtilTest {

    private static Set<String> rules(String... entries) {
        return new LinkedHashSet<>(Arrays.asList(entries));
    }

    @Test
    public void literalSuffixRuleMatchesPlainSuffix() {
        assertTrue(RepackUtil.isJunk("firebase-common.properties", rules("firebase-common.properties")));
        assertTrue(RepackUtil.isJunk("foo/firebase-common.properties", rules("firebase-common.properties")));
    }

    @Test
    public void dottedLiteralRuleDoesNotMatchSeparatorVariants() {
        assertFalse(RepackUtil.isJunk("transport_api.properties", rules("transport-api.properties")));
        assertFalse(RepackUtil.isJunk("transportXapiYproperties", rules("transport-api.properties")));
    }

    @Test
    public void userRegexStillApplies() {
        assertTrue(RepackUtil.isJunk("logs/debug_crash.txt", rules(".*debug.*")));
        assertTrue(RepackUtil.isJunk("session-1.tmp", rules("session-.*\\.tmp")));
    }

    @Test
    public void regexSyntaxEntryStillDeletesItsOwnLiteralName() {
        assertTrue(RepackUtil.isJunk("media/google(1).txt", rules("google(1).txt")));
    }

    @Test
    public void invalidRegexEntryFallsBackToLiteralSuffix() {
        assertTrue(RepackUtil.isJunk("misc/sticker[1", rules("sticker[1")));
        assertFalse(RepackUtil.isJunk("misc/sticker1", rules("sticker[1")));
    }

    @Test
    public void protectedPathsAreNeverJunk() {
        Set<String> everything = rules(".*");
        assertTrue(RepackUtil.isProtectedPath("res/layout/main.xml"));
        assertTrue(RepackUtil.isProtectedPath("lib/arm64-v8a/libapp.so"));
        assertTrue(RepackUtil.isProtectedPath("classes.dex"));
        assertTrue(RepackUtil.isProtectedPath("AndroidManifest.xml"));
        assertTrue(RepackUtil.isProtectedPath("resources.arsc"));
        assertTrue(RepackUtil.isProtectedPath("r/a.png"));
        assertTrue(RepackUtil.isProtectedPath("META-INF/services/java.nio.file.spi.FileSystemProvider"));
        assertFalse(RepackUtil.isJunk("res/layout/main.xml", everything));
        assertFalse(RepackUtil.isJunk("classes.dex", everything));
        assertFalse(RepackUtil.isJunk("AndroidManifest.xml", everything));
        assertFalse(RepackUtil.isJunk("resources.arsc", everything));
    }

    @Test
    public void emptyAndNullEntriesAreIgnored() {
        assertFalse(RepackUtil.isJunk("misc/cache.bin", rules(null, "", "  ")));
        assertFalse(RepackUtil.isJunk("misc/cache.bin", Collections.emptySet()));
        assertFalse(RepackUtil.isJunk("misc/cache.bin", (Set<String>) null));
    }
}

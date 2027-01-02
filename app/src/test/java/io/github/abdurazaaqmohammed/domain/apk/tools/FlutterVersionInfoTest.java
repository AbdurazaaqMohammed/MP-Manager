package io.github.abdurazaaqmohammed.domain.apk.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;
import io.github.abdu.domain.apk.tools.FlutterVersionInfo;
import io.github.abdu.domain.apk.tools.FlutterVersionInfo;
import io.github.abdu.domain.apk.tools.FlutterVersionInfo;
import io.github.abdu.domain.apk.tools.FlutterVersionInfo;
import io.github.abdu.domain.apk.tools.FlutterVersionInfo;
import io.github.abdu.domain.apk.tools.FlutterVersionInfo;
import io.github.abdu.domain.apk.tools.FlutterVersionInfo;
import io.github.abdu.domain.apk.tools.FlutterVersionInfo;

public class FlutterVersionInfoTest {

    @Test
    public void null_defaults() {
        FlutterVersionInfo bare = new FlutterVersionInfo(null, null, null, null, 0, false);
        assertEquals("", bare.engineCommit());
        assertEquals("", bare.dartSnapshotHash());
        assertEquals("", bare.dartFeatures());
        assertTrue(bare.abis().isEmpty());
        assertEquals(0, bare.assetsCount());
        assertEquals(false, bare.hasManifest());
    }

    @Test
    public void defense_and_roundtrip() {
        List<String> abis = new ArrayList<>();
        abis.add("arm64-v8a");
        FlutterVersionInfo f = new FlutterVersionInfo("abc123", "def456", "null-safe", abis, 7, true);
        abis.add("leak");
        assertEquals(1, f.abis().size());
        assertEquals("arm64-v8a", f.abis().get(0));
        try {
            f.abis().add("x");
            fail("abis must be unmodifiable");
        } catch (UnsupportedOperationException expected) {
            // target contract
        }
        assertEquals("abc123", f.engineCommit());
        assertEquals("def456", f.dartSnapshotHash());
        assertEquals("null-safe", f.dartFeatures());
        assertEquals(7, f.assetsCount());
        assertEquals(true, f.hasManifest());
    }
}
package io.github.abdurazaaqmohammed.domain.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;
import io.github.abdu.domain.database.RuntimeLibCatalog;

/**
 * Bake cases 1-4 of cards/A2.md (DatabaseRuntimeLibs targets).
 * Shapes mirror DatabaseRuntimeLibsTest.java lines 24-59.
 * Case 15 is device-only; it stays with Realm*InstrumentedTest
 * and EngineProbeTest.java:92.
 */
public class RuntimeLibCatalogTest {

    @Test
    public void pickAbiFindsFirstSupportedAbi() {
        // Bake case 1. Mirrors DatabaseRuntimeLibsTest.java lines 45-50.
        assertEquals("arm64-v8a", RuntimeLibCatalog.pickAbi(
                new String[]{"arm64-v8a", "armeabi-v7a"}));
        assertEquals("x86_64", RuntimeLibCatalog.pickAbi(
                new String[]{"mips64", "x86_64"}));
        assertNull(RuntimeLibCatalog.pickAbi(new String[]{"mips"}));
        assertNull(RuntimeLibCatalog.pickAbi(null));
    }

    @Test
    public void rocksJniFileNameMatchesLoaderHook() {
        // Bake case 2. Mirrors DatabaseRuntimeLibsTest.java lines 54-58.
        assertEquals("librocksdbjni-linux-aarch64.so",
                RuntimeLibCatalog.rocksJniFileName("AARCH64"));
        assertEquals("librocksdbjni-linux-x86_64.so",
                RuntimeLibCatalog.rocksJniFileName("x86_64"));
    }

    @Test
    public void catalogCoversAllRocksDbLibsPerAbi() {
        // Bake case 3. 4 abis x 7 names = 28 pairs must resolve.
        String[] abis = {"arm64-v8a", "armeabi-v7a", "x86", "x86_64"};
        String[] libs = RuntimeLibCatalog.rocksDbLibs();
        assertEquals(7, libs.length);
        for (String abi : abis) {
            for (String lib : libs) {
                assertNotNull("missing pin for " + abi + "/" + lib,
                        RuntimeLibCatalog.rocksDbLibSha256(abi, lib));
            }
        }
    }

    @Test
    public void realmCatalogHasFourAbis() {
        // Bake case 4. Mirrors DatabaseRuntimeLibs.java lines 94-97.
        assertNotNull(RuntimeLibCatalog.realmLibSha256("arm64-v8a"));
        assertNotNull(RuntimeLibCatalog.realmLibSha256("armeabi-v7a"));
        assertNotNull(RuntimeLibCatalog.realmLibSha256("x86"));
        assertNotNull(RuntimeLibCatalog.realmLibSha256("x86_64"));
        assertNull(RuntimeLibCatalog.realmLibSha256("mips"));
    }
}
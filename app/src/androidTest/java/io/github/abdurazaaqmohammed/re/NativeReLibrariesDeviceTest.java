package io.github.abdurazaaqmohammed.re;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.os.Build;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import java.io.File;
import java.util.List;

import io.github.abdurazaaqmohammed.re.decompile.GhidraDecompiler;
import io.github.abdurazaaqmohammed.re.disasm.CapstoneBridge;
import io.github.abdurazaaqmohammed.re.disasm.DisasmInsn;
import io.github.abdurazaaqmohammed.re.NativeReLibraries;

/**
 * Device probe for the download-on-demand Capstone/Ghidra libraries
 * (emulator x86_64). Network-dependent: downloads the pinned per-ABI
 * native-re zip from the native-tools-v1 GitHub release on first run in a
 * fresh install, exactly like {@code RiveRuntimeLibsDeviceTest} downloads
 * its pinned AAR.
 */
public class NativeReLibrariesDeviceTest {

    @Test
    public void ensureLoadedDownloadsAndSecondCallIsNoOp() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();

        NativeReLibraries.LoadResult result =
                NativeReLibraries.ensureLoaded(context, true, null);
        assertNotNull(result);
        assertTrue("Capstone must report loaded after ensureLoaded(true)",
                NativeReLibraries.isCapstoneLoaded());
        assertTrue("CapstoneBridge must report available after ensureLoaded(true)",
                CapstoneBridge.isAvailable());
        assertFalse("Capstone version string must be non-empty after load",
                CapstoneBridge.version().isEmpty());
        assertTrue("downloaded libraries must be installed after ensureLoaded(true)",
                NativeReLibraries.isInstalled(context)
                        || result == NativeReLibraries.LoadResult.LOADED_BUNDLED);

        // A real Capstone decode (the bridge returns null when it falls back).
        byte[] code = {0x02, 0x00, 0x00, (byte) 0x94}; // bl #0x1008
        List<DisasmInsn> insns = CapstoneBridge.decode(0xB7, code, 0x1000L, false, 4);
        assertNotNull("Capstone decode must not fall back after ensureLoaded(true)", insns);
        assertEquals(1, insns.size());
        assertTrue(insns.get(0).text.startsWith("bl"));

        String abi = NativeReFiles.chooseAbi(Build.SUPPORTED_ABIS);
        if (abi != null && NativeReFiles.supportsGhidra(abi)) {
            assertTrue("Ghidra must report loaded on a 64-bit ABI after ensureLoaded(true)",
                    NativeReLibraries.isGhidraLoaded());
            assertTrue("GhidraDecompiler must report available after ensureLoaded(true)",
                    GhidraDecompiler.isAvailable());
            File specs = NativeReLibraries.ghidraSpecsDirectory(context);
            assertNotNull(specs);
            for (String name : NativeReFiles.SPEC_FILES) {
                assertTrue("downloaded spec must exist: " + name,
                        new File(specs, name).isFile());
            }
        }

        // Second call: loaded fast path, no network and no re-load.
        long start = System.nanoTime();
        NativeReLibraries.LoadResult second =
                NativeReLibraries.ensureLoaded(context, true, null);
        long elapsedMs = (System.nanoTime() - start) / 1_000_000L;
        assertEquals(result, second);
        assertTrue("second ensureLoaded must be a no-network no-op, took "
                + elapsedMs + "ms", elapsedMs < 5000L);
    }
}

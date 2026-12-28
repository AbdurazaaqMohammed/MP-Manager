package io.github.abdurazaaqmohammed.re.disasm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Before;
import org.junit.Test;

import java.util.List;

import io.github.abdurazaaqmohammed.re.NativeReLibraries;
import io.github.abdurazaaqmohammed.re.disasm.NativeAnalyzer;
import io.github.abdurazaaqmohammed.re.NativeReLibraries;

/**
 * Device proof that the Capstone JNI bridge loads and decodes on the shipped
 * ABI. Runs on an emulator/device through connectedFullDebugAndroidTest.
 * The library is download-on-demand now, so each test first provisions it
 * (a no-network no-op once loaded/downloaded).
 */
public class CapstoneBridgeInstrumentedTest {

    @Before
    public void provisionBridge() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        NativeReLibraries.ensureLoaded(context, true, null);
    }

    @Test
    public void bridgeLoadsWithVersion() {
        assertTrue("native bridge present", CapstoneBridge.isAvailable());
        assertFalse("version string", CapstoneBridge.version().isEmpty());
        assertTrue(NativeDisassembler.capstoneAvailable());
    }

    @Test
    public void decodesAarch64() {
        // bl #0x1008
        byte[] code = {0x02, 0x00, 0x00, (byte) 0x94};
        List<DisasmInsn> insns = CapstoneBridge.decode(0xB7, code, 0x1000L, false, 4);
        assertNotNull(insns);
        assertEquals(1, insns.size());
        assertEquals(0x1000L, insns.get(0).address);
        assertEquals(4, insns.get(0).size);
        assertTrue(insns.get(0).text.startsWith("bl"));
        assertEquals(0x1008L, NativeAnalyzer.branchTarget(insns.get(0).text));
    }

    @Test
    public void decodesX8664() {
        // push rbp ; mov rbp, rsp
        byte[] code = {0x55, 0x48, (byte) 0x89, (byte) 0xE5};
        List<DisasmInsn> insns = CapstoneBridge.decode(0x3E, code, 0x2000L, false, 8);
        assertNotNull(insns);
        assertEquals(2, insns.size());
        assertTrue(insns.get(0).text.startsWith("push"));
        assertTrue(insns.get(1).text.startsWith("mov"));
        assertEquals(0x2001L, insns.get(1).address);
    }

    @Test
    public void decodesX8632() {
        byte[] code = {(byte) 0x90, (byte) 0xC3};
        List<DisasmInsn> insns = CapstoneBridge.decode(0x03, code, 0x3000L, false, 8);
        assertNotNull(insns);
        assertEquals(2, insns.size());
        assertEquals("nop", insns.get(0).text.trim());
    }

    @Test
    public void decodesThumb() {
        // nop ; bx lr
        byte[] code = {0x00, (byte) 0xBF, 0x70, 0x47};
        List<DisasmInsn> insns = CapstoneBridge.decode(0x28, code, 0x4000L, true, 8);
        assertNotNull(insns);
        assertTrue(insns.size() >= 2);
        assertEquals(2, insns.get(0).size);
    }

    @Test
    public void unknownMachineFallsBack() {
        List<DisasmInsn> insns = CapstoneBridge.decode(0x08, new byte[]{1, 2, 3, 4},
                0x5000L, false, 4);
        assertEquals(null, insns);
    }
}

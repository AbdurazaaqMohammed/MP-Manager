package io.github.abdurazaaqmohammed.feature.re.disasm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import io.github.abdurazaaqmohammed.feature.apk.nativelib.InstructionDecoder;
import io.github.abdurazaaqmohammed.feature.re.elf.ElfAnalysis;

import org.junit.Assume;
import org.junit.Test;

import java.io.File;
import java.util.List;

public class NativeAnalyzerTest {

    @Test
    public void parsesA64BlTarget() {
        List<InstructionDecoder.Insn> insns = InstructionDecoder.decode(0xB7,
                new byte[]{0x02, 0x00, 0x00, (byte) 0x94}, 0x1000, 4, 1);
        assertEquals(1, insns.size());
        assertEquals("bl\t0x1008", insns.get(0).text);
        assertEquals(0x1008, NativeAnalyzer.branchTarget(insns.get(0).text));
    }

    @Test
    public void parsesA64ConditionalTarget() {
        List<InstructionDecoder.Insn> insns = InstructionDecoder.decode(0xB7,
                new byte[]{0x40, 0x00, 0x00, 0x54}, 0x2000, 4, 1);
        assertEquals(1, insns.size());
        assertEquals(0x2008, NativeAnalyzer.branchTarget(insns.get(0).text));
        assertTrue(NativeAnalyzer.isDirectBranch(NativeAnalyzer.mnemonic(insns.get(0).text)));
        assertTrue(NativeAnalyzer.endsBlock(NativeAnalyzer.mnemonic(insns.get(0).text)));
    }

    @Test
    public void retHasNoTargetAndEndsBlock() {
        List<InstructionDecoder.Insn> insns = InstructionDecoder.decode(0xB7,
                new byte[]{(byte) 0xC0, 0x03, 0x5F, (byte) 0xD6}, 0x3000, 4, 1);
        assertEquals("ret", insns.get(0).text);
        assertEquals(-1, NativeAnalyzer.branchTarget(insns.get(0).text));
        assertTrue(NativeAnalyzer.endsBlock("ret"));
    }

    @Test
    public void callDoesNotEndBlock() {
        assertTrue(NativeAnalyzer.isCall("bl"));
        assertFalse(NativeAnalyzer.endsBlock("bl"));
        assertTrue(NativeAnalyzer.endsBlock("b"));
        assertTrue(NativeAnalyzer.endsBlock("cbz"));
        assertFalse(NativeAnalyzer.endsBlock("ldr"));
    }

    @Test
    public void arm64LibraryProducesFunctionsAndXrefs() throws Exception {
        File f = findLib("arm64-v8a", "libmp_zstd.so");
        Assume.assumeTrue("fixture missing", f != null);
        try (ElfAnalysis elf = new ElfAnalysis(f)) {
            NativeAnalyzer.Result result = NativeAnalyzer.analyze(elf, null, null);
            assertNotNull(result);
            assertFalse("expected discovered functions", result.functions.isEmpty());
            assertFalse("expected decoded instructions", result.instructionCount == 0);
            assertFalse("expected cross references", result.xrefs.isEmpty());
            boolean sawNamed = false;
            int blockCount = 0;
            for (NativeAnalyzer.Function fn : result.functions) {
                assertNotNull(fn.displayName);
                assertTrue(fn.size >= 0);
                if (!fn.rawName.startsWith("sub_") && !"entry".equals(fn.rawName)) sawNamed = true;
                blockCount += fn.blocks.size();
            }
            assertTrue("expected symbol-named functions", sawNamed);
            assertTrue("expected basic blocks", blockCount > 0);
            assertNotNull(result.byAddress);
        }
    }

    @Test
    public void cancellationReturnsWithoutThrowing() throws Exception {
        File f = findLib("arm64-v8a", "libmp_zstd.so");
        Assume.assumeTrue("fixture missing", f != null);
        NativeAnalyzer.CancelToken token = new NativeAnalyzer.CancelToken();
        token.cancel();
        try (ElfAnalysis elf = new ElfAnalysis(f)) {
            NativeAnalyzer.Result result = NativeAnalyzer.analyze(elf, null, token);
            assertNotNull(result);
        }
    }

    private static File findLib(String abi, String name) {
        String rel = "jniLibs/" + abi + "/" + name;
        String[] prefixes = {"app/src/main/", "src/main/", "../app/src/main/", "../../app/src/main/"};
        for (String prefix : prefixes) {
            File f = new File(prefix + rel);
            if (f.isFile()) return f;
        }
        File dir = new File(System.getProperty("user.dir", "."));
        for (int i = 0; i < 4 && dir != null; i++, dir = dir.getParentFile()) {
            File f = new File(dir, "app/src/main/" + rel);
            if (f.isFile()) return f;
        }
        return null;
    }
}

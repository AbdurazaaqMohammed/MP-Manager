package io.github.abdurazaaqmohammed.feature.re.disasm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import io.github.abdurazaaqmohammed.feature.re.elf.ElfAnalysis;

import org.junit.Assume;
import org.junit.Test;

import java.io.File;
import java.util.List;

public class NativeAnalyzerTest {

    @Test
    public void parsesA64BlTarget() {
        List<DisasmInsn> insns = NativeDisassembler.decode(0xB7,
                new byte[]{0x02, 0x00, 0x00, (byte) 0x94}, 0x1000, false, 1);
        assertEquals(1, insns.size());
        assertEquals(0x1008, NativeAnalyzer.branchTarget(insns.get(0).text));
        assertEquals("bl", NativeAnalyzer.mnemonic(insns.get(0).text));
    }

    @Test
    public void parsesA64ConditionalTarget() {
        List<DisasmInsn> insns = NativeDisassembler.decode(0xB7,
                new byte[]{0x40, 0x00, 0x00, 0x54}, 0x2000, false, 1);
        assertEquals(1, insns.size());
        assertEquals(0x2008, NativeAnalyzer.branchTarget(insns.get(0).text));
        String mnemonic = NativeAnalyzer.mnemonic(insns.get(0).text);
        assertEquals("b.eq", mnemonic);
        assertTrue(NativeAnalyzer.isDirectBranch(mnemonic));
        assertTrue(NativeAnalyzer.endsBlock(mnemonic));
    }

    @Test
    public void retHasNoTargetAndEndsBlock() {
        List<DisasmInsn> insns = NativeDisassembler.decode(0xB7,
                new byte[]{(byte) 0xC0, 0x03, 0x5F, (byte) 0xD6}, 0x3000, false, 1);
        assertEquals("ret", NativeAnalyzer.mnemonic(insns.get(0).text));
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
    public void x86ControlFlowIsClassified() {
        assertTrue(NativeAnalyzer.isCall("call"));
        assertTrue(NativeAnalyzer.isCall("callq"));
        assertTrue(NativeAnalyzer.isDirectBranch("jmp"));
        assertTrue(NativeAnalyzer.isDirectBranch("jne"));
        assertTrue(NativeAnalyzer.isDirectBranch("loop"));
        assertTrue(NativeAnalyzer.endsBlock("jmp"));
        assertTrue(NativeAnalyzer.endsBlock("je"));
        assertTrue(NativeAnalyzer.endsBlock("ret"));
        assertFalse(NativeAnalyzer.endsBlock("call"));
        assertFalse(NativeAnalyzer.endsBlock("bts"));
        assertFalse(NativeAnalyzer.endsBlock("mov"));
    }

    @Test
    public void x86TargetsParseOnlyDirectForms() {
        assertEquals(0x401000L, NativeAnalyzer.branchTarget("call 0x401000"));
        assertEquals(0x402000L, NativeAnalyzer.branchTarget("jne 0x402000"));
        assertEquals(-1, NativeAnalyzer.branchTarget("call rax"));
        assertEquals(-1, NativeAnalyzer.branchTarget("jmp qword ptr [rip + 0x1234]"));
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

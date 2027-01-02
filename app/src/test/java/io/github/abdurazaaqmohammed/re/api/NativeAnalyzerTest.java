package io.github.abdurazaaqmohammed.re.api;

import io.github.abdurazaaqmohammed.re.api.NativeAnalyzer;

import io.github.abdurazaaqmohammed.re.api.DisasmInsn;
import io.github.abdurazaaqmohammed.re.disasm.NativeDisassembler;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import io.github.abdurazaaqmohammed.re.elf.ElfAnalysis;

import org.junit.Assume;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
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

    // ------------------------------------------------- >512KB section regression

    /**
     * Regression: one executable section larger than 512KB must be analysed
     * in full (to the global cap) and must not be reported complete when
     * bytes were omitted. The old decoder read only 512KB per section and
     * still reported the result untruncated.
     */
    @Test
    public void sectionLargerThan512KbIsFullyAnalysedAndComplete() throws Exception {
        int textBytes = 600 * 1024;
        File f = writeElf64Aarch64(textBytes);
        try (ElfAnalysis elf = new ElfAnalysis(f)) {
            NativeAnalyzer.Result result = NativeAnalyzer.analyze(elf, null, null);
            assertNotNull(result);
            assertEquals(textBytes, result.executableBytes);
            assertEquals(textBytes / 4, result.instructionCount);
            assertFalse("600KB section fits the global cap", result.truncated);
            assertTrue(result.limitations.isEmpty());
            boolean sawBeyond512Kb = false;
            for (NativeAnalyzer.Function fn : result.functions) {
                for (NativeAnalyzer.BasicBlock block : fn.blocks) {
                    for (DisasmInsn insn : block.instructions) {
                        if (insn.address >= 0x1000 + 512 * 1024) sawBeyond512Kb = true;
                    }
                }
            }
            assertTrue("expected decoded instructions beyond 512KB", sawBeyond512Kb);
        }
    }

    // ------------------------------------------------------- ARM/Thumb regressions

    private static byte[] armMovR0One(int count) {
        byte[] out = new byte[count * 4];
        for (int i = 0; i < count; i++) {
            out[i * 4] = 0x01;
            out[i * 4 + 1] = 0x00;
            out[i * 4 + 2] = (byte) 0xA0;
            out[i * 4 + 3] = (byte) 0xE3; // MOV r0, #1 (ARM mode)
        }
        return out;
    }

    private static byte[] thumbMovsR0One(int count) {
        byte[] out = new byte[count * 2];
        for (int i = 0; i < count; i++) {
            out[i * 2] = 0x01;
            out[i * 2 + 1] = 0x20; // MOVS r0, #1 (Thumb)
        }
        return out;
    }

    private static NativeAnalyzer.Function functionNamed(NativeAnalyzer.Result r, String name) {
        for (NativeAnalyzer.Function fn : r.functions) {
            if (name.equals(fn.rawName)) return fn;
        }
        return null;
    }

    private static String firstMnemonic(NativeAnalyzer.Function fn) {
        if (fn == null || fn.blocks.isEmpty() || fn.blocks.get(0).instructions.isEmpty()) return null;
        return NativeAnalyzer.mnemonic(fn.blocks.get(0).instructions.get(0).text);
    }

    @Test
    public void armModeCodeIsDecodedAsArmNotThumb() throws Exception {
        // Even function address + no mapping symbols: ARM mode (the old code
        // decoded every EM_ARM section as Thumb).
        List<Sym> syms = new ArrayList<>();
        syms.add(new Sym("arm_func", 0x1000, 8, 2));
        File f = writeElf32Arm(armMovR0One(2), 0, syms);
        try (ElfAnalysis elf = new ElfAnalysis(f)) {
            NativeAnalyzer.Result result = NativeAnalyzer.analyze(elf, null, null);
            assertFalse(result.truncated);
            assertTrue(result.limitations.isEmpty());
            NativeAnalyzer.Function fn = functionNamed(result, "arm_func");
            assertNotNull(fn);
            assertEquals(2, fn.instructionCount);
            assertEquals("mov", firstMnemonic(fn));
        }
    }

    @Test
    public void thumbCodeIsDecodedAsThumb() throws Exception {
        List<Sym> syms = new ArrayList<>();
        syms.add(new Sym("thumb_func", 0x1001, 4, 2));
        File f = writeElf32Arm(thumbMovsR0One(2), 0, syms);
        try (ElfAnalysis elf = new ElfAnalysis(f)) {
            NativeAnalyzer.Result result = NativeAnalyzer.analyze(elf, null, null);
            assertFalse(result.truncated);
            assertTrue(result.limitations.isEmpty());
            NativeAnalyzer.Function fn = functionNamed(result, "thumb_func");
            assertNotNull(fn);
            assertEquals("movs", firstMnemonic(fn));
        }
    }

    @Test
    public void mixedArmThumbWithMappingSymbolsDecodesBothModes() throws Exception {
        byte[] text = new byte[12];
        System.arraycopy(armMovR0One(2), 0, text, 0, 8);
        System.arraycopy(thumbMovsR0One(2), 0, text, 8, 4);
        List<Sym> syms = new ArrayList<>();
        syms.add(new Sym("arm_func", 0x1000, 8, 2));
        syms.add(new Sym("thumb_func", 0x1009, 4, 2));
        syms.add(new Sym("$a", 0x1000, 0, 0));
        syms.add(new Sym("$t", 0x1008, 0, 0));
        File f = writeElf32Arm(text, 0, syms);
        try (ElfAnalysis elf = new ElfAnalysis(f)) {
            NativeAnalyzer.Result result = NativeAnalyzer.analyze(elf, null, null);
            assertFalse(result.truncated);
            assertTrue("mapping symbols determine the modes: " + result.limitations,
                    result.limitations.isEmpty());
            NativeAnalyzer.Function arm = functionNamed(result, "arm_func");
            NativeAnalyzer.Function thumb = functionNamed(result, "thumb_func");
            assertNotNull(arm);
            assertNotNull(thumb);
            assertEquals("mov", firstMnemonic(arm));
            assertEquals("movs", firstMnemonic(thumb));
        }
    }

    @Test
    public void mixedArmThumbWithoutMappingSymbolsIsFlagged() throws Exception {
        byte[] text = new byte[12];
        System.arraycopy(armMovR0One(2), 0, text, 0, 8);
        System.arraycopy(thumbMovsR0One(2), 0, text, 8, 4);
        List<Sym> syms = new ArrayList<>();
        syms.add(new Sym("arm_func", 0x1000, 8, 2));
        syms.add(new Sym("thumb_func", 0x1009, 4, 2));
        File f = writeElf32Arm(text, 0, syms);
        try (ElfAnalysis elf = new ElfAnalysis(f)) {
            NativeAnalyzer.Result result = NativeAnalyzer.analyze(elf, null, null);
            assertTrue("mixed modes without mapping symbols must be flagged",
                    result.armModeUncertain);
            assertFalse(result.limitations.isEmpty());
            boolean mentionsMixed = false;
            for (String note : result.limitations) {
                if (note.contains("mixed ARM/Thumb")) mentionsMixed = true;
            }
            assertTrue(mentionsMixed);
        }
    }

    @Test
    public void armSectionWithoutAnyModeEvidenceIsFlagged() throws Exception {
        File f = writeElf32Arm(armMovR0One(2), 0, new ArrayList<Sym>());
        try (ElfAnalysis elf = new ElfAnalysis(f)) {
            NativeAnalyzer.Result result = NativeAnalyzer.analyze(elf, null, null);
            assertTrue("undeterminable ARM mode must be reported, not hidden",
                    result.armModeUncertain);
        }
    }

    // ------------------------------------------------------------- ELF builders

    private static final class Sym {
        final String name;
        final long value;
        final long size;
        final int type;

        Sym(String name, long value, long size, int type) {
            this.name = name;
            this.value = value;
            this.size = size;
            this.type = type;
        }
    }

    private static File tempElf(byte[] bytes) throws Exception {
        File f = File.createTempFile("native-analyzer-test", ".elf");
        f.deleteOnExit();
        try (FileOutputStream os = new FileOutputStream(f)) {
            os.write(bytes);
        }
        return f;
    }

    private static void put(ByteBuffer b, int off, int v) {
        b.putInt(off, v);
    }

    private static File writeElf64Aarch64(int textBytes) throws Exception {
        byte[] text = new byte[textBytes];
        for (int i = 0; i + 4 <= textBytes; i += 4) {
            text[i] = 0x1F;
            text[i + 1] = 0x20;
            text[i + 2] = 0x03;
            text[i + 3] = (byte) 0xD5; // AArch64 NOP
        }
        byte[] shstr = new byte[]{0, '.', 't', 'e', 'x', 't', 0,
                '.', 's', 'h', 's', 't', 'r', 't', 'a', 'b', 0};
        int textOff = 64;
        int shstrOff = textOff + textBytes;
        int shoff = (shstrOff + shstr.length + 7) & ~7;
        int shnum = 3;
        ByteBuffer b = ByteBuffer.allocate(shoff + shnum * 64).order(ByteOrder.LITTLE_ENDIAN);
        b.put(0, (byte) 0x7F);
        b.put(1, (byte) 'E');
        b.put(2, (byte) 'L');
        b.put(3, (byte) 'F');
        b.put(4, (byte) 2); // ELF64
        b.put(5, (byte) 1); // little-endian
        b.put(6, (byte) 1);
        b.putShort(16, (short) 3); // ET_DYN
        b.putShort(18, (short) 0xB7); // EM_AARCH64
        put(b, 20, 1);
        b.putLong(24, 0x1000); // entry
        b.putLong(32, 0); // phoff
        b.putLong(40, shoff);
        put(b, 48, 0);
        b.putShort(52, (short) 64);
        b.putShort(54, (short) 0);
        b.putShort(56, (short) 0);
        b.putShort(58, (short) 64);
        b.putShort(60, (short) shnum);
        b.putShort(62, (short) 2); // shstrndx
        b.position(textOff);
        b.put(text);
        b.position(shstrOff);
        b.put(shstr);
        writeSection64(b, shoff, 1, 1, 1, 6, 0x1000, textOff, textBytes, 0, 0, 16, 0);
        writeSection64(b, shoff, 2, 7, 3, 0, 0, shstrOff, shstr.length, 0, 0, 1, 0);
        return tempElf(b.array());
    }

    private static void writeSection64(ByteBuffer b, int shoff, int index, int name, int type,
                                       long flags, long addr, long offset, long size,
                                       long link, long info, long align, long entsize) {
        int base = shoff + index * 64;
        put(b, base, name);
        put(b, base + 4, type);
        b.putLong(base + 8, flags);
        b.putLong(base + 16, addr);
        b.putLong(base + 24, offset);
        b.putLong(base + 32, size);
        put(b, base + 40, (int) link);
        put(b, base + 44, (int) info);
        b.putLong(base + 48, align);
        b.putLong(base + 56, entsize);
    }

    private static File writeElf32Arm(byte[] text, long entry, List<Sym> syms) throws Exception {
        // .strtab content and name offsets (symbol 0 is the null symbol).
        StringBuilder str = new StringBuilder("\0");
        int[] nameOffs = new int[syms.size()];
        for (int i = 0; i < syms.size(); i++) {
            nameOffs[i] = str.length();
            str.append(syms.get(i).name).append('\0');
        }
        byte[] strtab = str.toString().getBytes(StandardCharsets.US_ASCII);
        byte[] shstr = new byte[]{0, '.', 't', 'e', 'x', 't', 0,
                '.', 's', 'y', 'm', 't', 'a', 'b', 0,
                '.', 's', 't', 'r', 't', 'a', 'b', 0,
                '.', 's', 'h', 's', 't', 'r', 't', 'a', 'b', 0};
        int shText = 1;
        int shSymtab = 7;
        int shStrtab = 15;
        int shShstrtab = 23;
        int textOff = 52;
        int strOff = textOff + text.length;
        int symOff = (strOff + strtab.length + 3) & ~3;
        int symCount = syms.size() + 1;
        int shstrOff = symOff + symCount * 16;
        int shoff = (shstrOff + shstr.length + 3) & ~3;
        int shnum = 5;
        ByteBuffer b = ByteBuffer.allocate(shoff + shnum * 40).order(ByteOrder.LITTLE_ENDIAN);
        b.put(0, (byte) 0x7F);
        b.put(1, (byte) 'E');
        b.put(2, (byte) 'L');
        b.put(3, (byte) 'F');
        b.put(4, (byte) 1); // ELF32
        b.put(5, (byte) 1); // little-endian
        b.put(6, (byte) 1);
        b.putShort(16, (short) 3); // ET_DYN
        b.putShort(18, (short) 0x28); // EM_ARM
        put(b, 20, 1);
        put(b, 24, (int) entry);
        put(b, 28, 0); // phoff
        put(b, 32, shoff);
        put(b, 36, 0);
        b.putShort(40, (short) 52);
        b.putShort(42, (short) 0);
        b.putShort(44, (short) 0);
        b.putShort(46, (short) 40);
        b.putShort(48, (short) shnum);
        b.putShort(50, (short) 4); // shstrndx
        b.position(textOff);
        b.put(text);
        b.position(strOff);
        b.put(strtab);
        for (int i = 0; i < syms.size(); i++) {
            Sym s = syms.get(i);
            int base = symOff + (i + 1) * 16;
            put(b, base, nameOffs[i]);
            put(b, base + 4, (int) s.value);
            put(b, base + 8, (int) s.size);
            b.put(base + 12, (byte) ((1 << 4) | s.type)); // GLOBAL, type
            b.put(base + 13, (byte) 0);
            b.putShort(base + 14, (short) 1); // shndx = .text
        }
        b.position(shstrOff);
        b.put(shstr);
        writeSection32(b, shoff, 1, shText, 1, 6, 0x1000, textOff, text.length, 0, 0, 4, 0);
        writeSection32(b, shoff, 2, shSymtab, 2, 0, 0, symOff, symCount * 16, 3, 1, 4, 16);
        writeSection32(b, shoff, 3, shStrtab, 3, 0, 0, strOff, strtab.length, 0, 0, 1, 0);
        writeSection32(b, shoff, 4, shShstrtab, 3, 0, 0, shstrOff, shstr.length, 0, 0, 1, 0);
        return tempElf(b.array());
    }

    private static void writeSection32(ByteBuffer b, int shoff, int index, int name, int type,
                                       int flags, int addr, int offset, int size,
                                       int link, int info, int align, int entsize) {
        int base = shoff + index * 40;
        put(b, base, name);
        put(b, base + 4, type);
        put(b, base + 8, flags);
        put(b, base + 12, addr);
        put(b, base + 16, offset);
        put(b, base + 20, size);
        put(b, base + 24, link);
        put(b, base + 28, info);
        put(b, base + 32, align);
        put(b, base + 36, entsize);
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

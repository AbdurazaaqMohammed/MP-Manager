package io.github.abdurazaaqmohammed.re.arm64;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.util.Arrays;

import io.github.abdu.re.api.ElfPatch;
import io.github.abdu.re.api.ElfPatchQueue;
import io.github.abdu.re.elf.ElfSavePipeline;
import io.github.abdu.re.arm64.Arm64Assembler;

public class Arm64AssemblerTest {

    private static String hex(long pc, String text) throws Exception {
        byte[] code = Arm64Assembler.assemble(pc, text);
        StringBuilder sb = new StringBuilder();
        for (int i = code.length - 1; i >= 0; i--) {
            sb.append(String.format("%02x", code[i] & 0xFF));
        }
        return sb.toString();
    }

    private static long word(long pc, String text) throws Exception {
        byte[] code = Arm64Assembler.assemble(pc, text);
        assertEquals(4, code.length);
        return ((code[3] & 0xFFL) << 24) | ((code[2] & 0xFFL) << 16)
                | ((code[1] & 0xFFL) << 8) | (code[0] & 0xFFL);
    }

    private static void assertFails(String text, String messagePart) {
        try {
            Arm64Assembler.assemble(0, text);
            fail("Expected AssemblyException for: " + text);
        } catch (Arm64Assembler.AssemblyException e) {
            assertNotNull(e.getMessage());
            assertTrue(e.getMessage(), e.getMessage().contains(messagePart));
        }
    }

    @Test
    public void encodesCommonIntegerAndBranchInstructions() throws Exception {
        assertEquals(0xD503201FL, word(0, "nop"));
        assertEquals(0xD65F03C0L, word(0, "ret"));
        assertEquals(0xD65F0280L, word(0, "ret x20"));
        assertEquals(0xD61F0100L, word(0, "br x8"));
        assertEquals(0xD63F0120L, word(0, "blr x9"));
        assertEquals(0x14000404L, word(0, "b 4112"));
        assertEquals(0x94000408L, word(0, "bl 0x1020"));
        assertEquals(0x54008040L, word(0, "b.eq 0x1008"));
        assertEquals(0xB4008040L, word(0, "cbz x0, 0x1008"));
        assertEquals(0x36288042L, word(0, "tbz w2, #5, 0x1008"));
        assertEquals(0x10008040L, word(0, "adr x0, 0x1008"));
        assertEquals(0xD0000001L, word(0, "adrp x1, 0x2000"));
    }

    @Test
    public void encodesMoveAndImmediateForms() throws Exception {
        assertEquals(0xD2824680L, word(0, "mov x0, #4660"));
        assertEquals(0xD2824680L, word(0, "mov x0, #0x1234"));
        assertEquals(0x92824682L, word(0, "mov x2, #-4661"));
        assertEquals(0xF2F579A3L, word(0, "movk x3, #43981, lsl #48"));
        assertEquals(0x92800006L, word(0, "mov x6, #-1"));
        assertEquals(0xAA0803E7L, word(0, "mov x7, x8"));
        assertEquals(0x9100017FL, word(0, "mov sp, x11"));
        assertEquals(0x910003ECL, word(0, "mov x12, sp"));
        assertEquals(0x91048C20L, word(0, "add x0, x1, #291"));
        assertEquals(0x916AF062L, word(0, "add x2, x3, #2748, lsl #12"));
        assertEquals(0xF100119FL, word(0, "cmp x12, #4"));
        assertEquals(0x910043FFL, word(0, "add sp, sp, #16"));
        assertEquals(0x8B020020L, word(0, "add x0, x1, x2"));
        assertEquals(0x8B2B4949L, word(0, "add x9, x10, w11, uxtw #2"));
        assertEquals(0xCB2D63ECL, word(0, "sub x12, sp, x13"));
        assertEquals(0xEB2E63FFL, word(0, "cmp sp, x14"));
        assertEquals(0x6B2143FFL, word(0, "cmp wsp, w1"));
    }

    @Test
    public void encodesLogicalAndBitfieldForms() throws Exception {
        assertEquals(0x92401C20L, word(0, "and x0, x1, #0xff"));
        assertEquals(0xB2103C62L, word(0, "orr x2, x3, #0xffff0000ffff0000"));
        assertEquals(0xD200CCA4L, word(0, "eor x4, x5, #0xf0f0f0f0f0f0f0f"));
        assertEquals(0x720100E6L, word(0, "ands w6, w7, #0x80000000"));
        assertEquals(0xF240051FL, word(0, "tst x8, #0x3"));
        assertEquals(0x8A2E01ACL, word(0, "bic x12, x13, x14"));
        assertEquals(0x2A31020FL, word(0, "orn w15, w16, w17"));
        assertEquals(0xD37DF020L, word(0, "lsl x0, x1, #3"));
        assertEquals(0x53047C62L, word(0, "lsr w2, w3, #4"));
        assertEquals(0x9346FCA4L, word(0, "asr x4, x5, #6"));
        assertEquals(0xD3431DACL, word(0, "ubfx x12, x13, #3, #5"));
        assertEquals(0x130225EEL, word(0, "sbfx w14, w15, #2, #8"));
        assertEquals(0xB37826F6L, word(0, "bfi x22, x23, #8, #10"));
        assertEquals(0xB3442A30L, word(0, "bfxil x16, x17, #4, #7"));
        assertEquals(0x93407D6AL, word(0, "sxtw x10, w11"));
        assertEquals(0x53001C20L, word(0, "uxtb w0, w1"));
    }

    @Test
    public void encodesConditionalAndMultiplyForms() throws Exception {
        assertEquals(0x9A820020L, word(0, "csel x0, x1, x2, eq"));
        assertEquals(0x9A9F17ECL, word(0, "cset x12, eq"));
        assertEquals(0x9A8FD5EEL, word(0, "cinc x14, x15, gt"));
        assertEquals(0xDA933672L, word(0, "cneg x18, x19, hs"));
        assertEquals(0xFA410002L, word(0, "ccmp x0, x1, #2, eq"));
        assertEquals(0x7A431844L, word(0, "ccmp w2, #3, #4, ne"));
        assertEquals(0x9B027C20L, word(0, "mul x0, x1, x2"));
        assertEquals(0x9B0824E6L, word(0, "madd x6, x7, x8, x9"));
        assertEquals(0x9B10FDEEL, word(0, "mneg x14, x15, x16"));
        assertEquals(0x9AC20C20L, word(0, "sdiv x0, x1, x2"));
        assertEquals(0x9B287CE6L, word(0, "smull x6, w7, w8"));
        assertEquals(0x9B2E3DACL, word(0, "smaddl x12, w13, w14, x15"));
        assertEquals(0x9B567EB4L, word(0, "smulh x20, x21, x22"));
    }

    @Test
    public void encodesLoadsStoresAndPairs() throws Exception {
        assertEquals(0xF9400020L, word(0, "ldr x0, [x1]"));
        assertEquals(0xB9400462L, word(0, "ldr w2, [x3, #4]"));
        assertEquals(0xF94080A4L, word(0, "ldr x4, [x5, #256]"));
        assertEquals(0x394004E6L, word(0, "ldrb w6, [x7, #1]"));
        assertEquals(0x398001ACL, word(0, "ldrsb x12, [x13]"));
        assertEquals(0xB980056AL, word(0, "ldrsw x10, [x11, #4]"));
        assertEquals(0xF85F8128L, word(0, "ldur x8, [x9, #-8]"));
        assertEquals(0xF8408DACL, word(0, "ldr x12, [x13, #8]!"));
        assertEquals(0xB84045EEL, word(0, "ldr w14, [x15], #4"));
        assertEquals(0xF8766AB4L, word(0, "ldr x20, [x21, x22]"));
        assertEquals(0xB8795B17L, word(0, "ldr w23, [x24, w25, uxtw #2]"));
        assertEquals(0xF8207BDDL, word(0, "str x29, [x30, x0, lsl #3]"));
        assertEquals(0x58008041L, word(0, "ldr x1, 0x1008"));
        assertEquals(0x98008043L, word(0, "ldrsw x3, 0x1008"));
        assertEquals(0xA9BF7BFDL, word(0, "stp x29, x30, [sp, #-16]!"));
        assertEquals(0xA8C17BFDL, word(0, "ldp x29, x30, [sp], #16"));
        assertEquals(0x69411D06L, word(0, "ldpsw x6, x7, [x8, #8]"));
        assertEquals(0xB8404862L, word(0, "ldtr w2, [x3, #4]"));
        assertEquals(0xF9800400L, word(0, "prfm pldl1keep, [x0, #8]"));
    }

    @Test
    public void acceptsDartModeRegisterAliases() throws Exception {
        assertEquals(word(0, "mov x29, x1"), word(0, "mov xFP, x1"));
        assertEquals(word(0, "mov x30, x2"), word(0, "mov xLR, x2"));
        assertEquals(word(0, "add x15, x15, #16"), word(0, "add xSP, xSP, #16"));
        assertEquals(word(0, "ldr x26, [x27]"), word(0, "ldr xTHR, [xPP]"));
        assertEquals(word(0, "mov x21, x28"), word(0, "mov xDT, xHEAP"));
        assertEquals(word(0, "mov x22, x0"), word(0, "mov xNULL, x0"));
    }

    @Test
    public void assemblesCaseInsensitiveAndHexForms() throws Exception {
        assertEquals(0x8B2B4949L, word(0, "ADD X9, X10, W11, UXTW #0x2"));
        assertEquals(0x91048C20L, word(0, "ADD X0, X1, #0x123"));
        assertEquals(0xF85F8128L, word(0, "LDUR X8, [X9, #-0x8]"));
        assertEquals(0x916AF062L, word(0, "add x2, x3, #0xabc, lsl #0xc"));
    }

    @Test
    public void assemblesDataDirectivesAndRawHex() throws Exception {
        byte[] data = Arm64Assembler.assemble(0, ".word 0x11223344\n.inst 0x55667788\n");
        assertArrayEquals(new byte[]{0x44, 0x33, 0x22, 0x11, (byte) 0x88, 0x77, 0x66, 0x55}, data);
        byte[] raw = Arm64Assembler.assemble(0, "01 02 03 04\nde ad be ef");
        assertArrayEquals(new byte[]{1, 2, 3, 4, (byte) 0xDE, (byte) 0xAD, (byte) 0xBE, (byte) 0xEF}, raw);
        byte[] arm32 = Arm64Assembler.assembleData(".word 0xe12fff1e", 8, true);
        assertEquals(8, arm32.length);
        assertEquals(0x1E, arm32[0] & 0xFF);
        assertEquals(0x1F, arm32[4] & 0xFF);
        assertEquals(0x20, arm32[5] & 0xFF);
        assertEquals(0x03, arm32[6] & 0xFF);
        assertEquals(0xD5, arm32[7] & 0xFF);
    }

    @Test
    public void fillsWithNopsToBudgetAndRejectsOversize() throws Exception {
        byte[] filled = Arm64Assembler.assemble(0x1000, "ret", 12, true);
        assertEquals(12, filled.length);
        assertArrayEquals(new byte[]{(byte) 0xC0, 0x03, 0x5F, (byte) 0xD6,
                0x1F, 0x20, 0x03, (byte) 0xD5, 0x1F, 0x20, 0x03, (byte) 0xD5}, filled);
        try {
            Arm64Assembler.assemble(0, "nop\nnop", 4, true);
            fail("Expected size limit failure");
        } catch (Arm64Assembler.AssemblyException e) {
            assertTrue(e.getMessage().contains("limit"));
        }
    }

    @Test
    public void assembledInstructionPersistsThroughPatchQueue() throws Exception {
        File dir = new File(System.getProperty("java.io.tmpdir"),
                "asm-patch-test-" + System.nanoTime());
        assertTrue(dir.mkdirs());
        File target = new File(dir, "sample.so");
        byte[] original = new byte[32];
        original[0] = 0x7F;
        original[1] = 'E';
        original[2] = 'L';
        original[3] = 'F';
        Arrays.fill(original, 16, 20, (byte) 0x1F);
        try (FileOutputStream out = new FileOutputStream(target)) {
            out.write(original);
        }
        byte[] code = Arm64Assembler.assemble(0x1000, "mov x0, #4660");
        ElfPatchQueue queue = new ElfPatchQueue();
        ElfPatch patch = queue.add(target, 16, code, "test edit");
        assertEquals(1, queue.enabled().size());
        ElfSavePipeline.Result result =
                ElfSavePipeline.saveWithBackup(target, queue.enabled(), dir);
        assertNotNull(result.backup);
        assertEquals(1, result.appliedCount);
        byte[] saved = new byte[code.length];
        try (RandomAccessFile raf = new RandomAccessFile(target, "r")) {
            raf.seek(patch.offset);
            raf.readFully(saved);
        }
        assertArrayEquals(code, saved);
        assertEquals(0xD2824680, ((saved[3] & 0xFF) << 24) | ((saved[2] & 0xFF) << 16)
                | ((saved[1] & 0xFF) << 8) | (saved[0] & 0xFF));
        byte[] backup = new byte[original.length];
        try (RandomAccessFile raf = new RandomAccessFile(result.backup, "r")) {
            raf.readFully(backup);
        }
        assertArrayEquals(original, backup);
    }

    @Test
    public void reportsErrorsWithLineNumbers() {
        assertFails("mov x0, #0x12345678", "cannot be encoded");
        assertFails("nop\nfrobnicate x0", "Line 2");
        assertFails("add x0, x1, #4096", "out of range");
        assertFails("b 0x1002", "aligned");
        assertFails("ldr x0, [x1, #32768]", "out of range");
        assertFails("", "Enter");
        try {
            Arm64Assembler.assembleData("add x0, x1, #1", 4, true);
            fail("Expected data fallback error");
        } catch (Arm64Assembler.AssemblyException e) {
            assertTrue(e.getMessage().contains("raw hex"));
        }
    }
}

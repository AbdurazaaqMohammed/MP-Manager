package io.github.abdurazaaqmohammed.re.arm64;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.github.abdu.re.api.Arm64Function;
import io.github.abdu.re.arm64.decoder.Arm32DisasmDecoder;
import io.github.abdu.re.arm64.decoder.ArmDisasmDecoder;
import io.github.abdu.re.arm64.decoder.AsmStatement;
import io.github.abdu.re.arm64.Arm64Instruction;
import io.github.abdu.re.arm64.Elf32DisasmSupport;

/**
 * Unit tests for the pure-Java ARMv7 (A32 / Thumb / Thumb-2) disassembler and ELF32 patch helpers.
 */
public class Arm32DisasmDecoderTest {

    private final Arm32DisasmDecoder arm32 = new Arm32DisasmDecoder();
    private final ArmDisasmDecoder arm64 = new ArmDisasmDecoder();

    @Test
    public void thumb32PrefixDetectionMatchesArmArchitectureManual() {
        assertFalse(Arm32DisasmDecoder.isThumb32Prefix(0x2001)); // MOVS R0, #1
        assertFalse(Arm32DisasmDecoder.isThumb32Prefix(0x4770)); // BX LR
        assertFalse(Arm32DisasmDecoder.isThumb32Prefix(0xB510)); // PUSH {R4, LR}
        assertFalse(Arm32DisasmDecoder.isThumb32Prefix(0xE000)); // B (16-bit unconditional)
        assertFalse(Arm32DisasmDecoder.isThumb32Prefix(0xE7FF)); // B (16-bit unconditional)

        assertTrue(Arm32DisasmDecoder.isThumb32Prefix(0xE800));
        assertTrue(Arm32DisasmDecoder.isThumb32Prefix(0xE92D)); // PUSH.W
        assertTrue(Arm32DisasmDecoder.isThumb32Prefix(0xF000)); // BL / Thumb-2
        assertTrue(Arm32DisasmDecoder.isThumb32Prefix(0xF240)); // MOVW
        assertTrue(Arm32DisasmDecoder.isThumb32Prefix(0xF8D0)); // LDR.W
        assertTrue(Arm32DisasmDecoder.isThumb32Prefix(0xFFFF));
    }

    @Test
    public void decodeArm32CoversCoreInstructionsAndPresets() {
        assertEquals("MOV R0, #1", arm32.decodeArm32(0x1000L, 0xE3A00001).format());
        assertEquals("MOV R0, #0", arm32.decodeArm32(0x1000L, 0xE3A00000).format());
        assertEquals("MOV R0, #0x1000", arm32.decodeArm32(0x1000L, 0xE3A00A01).format());
        assertEquals("BX LR", arm32.decodeArm32(0x1000L, 0xE12FFF1E).format());
        assertEquals("NOP", arm32.decodeArm32(0x1000L, 0xE320F000).format());
        assertEquals("NOP", arm32.decodeArm32(0x1000L, 0xE1A00000).format());
        assertEquals("BL 0x1018", arm32.decodeArm32(0x1000L, 0xEB000004).format());
        assertEquals("PUSH {R4, LR}", arm32.decodeArm32(0x1000L, 0xE92D4010).format());
        assertEquals("POP {R4, PC}", arm32.decodeArm32(0x1000L, 0xE8BD8010).format());
        assertEquals("LDR R1, [R0, #0x10]", arm32.decodeArm32(0x1000L, 0xE5901010).format());
        assertEquals("MOVW R0, #0x1234", arm32.decodeArm32(0x1000L, 0xE3010234).format());
        assertEquals("MOVT R0, #0xABCD", arm32.decodeArm32(0x1000L, 0xE34A0BCD).format());
    }

    @Test
    public void decodeThumb16AndThumb32CoverCommonAndroidProloguesAndBranches() {
        assertEquals("MOVS R0, #1", arm32.decodeThumb16(0x2000L, 0x2001).format());
        assertEquals("MOVS R0, #0", arm32.decodeThumb16(0x2000L, 0x2000).format());
        assertEquals("BX LR", arm32.decodeThumb16(0x2000L, 0x4770).format());
        assertEquals("NOP", arm32.decodeThumb16(0x2000L, 0xBF00).format());
        assertEquals("PUSH {R4, LR}", arm32.decodeThumb16(0x2000L, 0xB510).format());
        assertEquals("POP {R4, PC}", arm32.decodeThumb16(0x2000L, 0xBD10).format());
        assertEquals("BEQ 0x2008", arm32.decodeThumb16(0x2000L, 0xD002).format());
        assertEquals("B 0x2008", arm32.decodeThumb16(0x2000L, 0xE002).format());
        assertEquals("CBZ R0, 0x200C", arm32.decodeThumb16(0x2000L, 0xB120).format());

        assertEquals("MOV.W R0, #1", arm32.decodeThumb32(0x3000L, 0xF04F, 0x0001).format());
        assertEquals("MOV.W R0, #0", arm32.decodeThumb32(0x3000L, 0xF04F, 0x0000).format());
        assertEquals("NOP.W", arm32.decodeThumb32(0x3000L, 0xF3AF, 0x8000).format());
        assertEquals("PUSH.W {R4, R5, LR}", arm32.decodeThumb32(0x3000L, 0xE92D, 0x4030).format());
        assertEquals("POP.W {R4, R5, PC}", arm32.decodeThumb32(0x3000L, 0xE8BD, 0x8030).format());
        assertEquals("MOVW R3, #0x1234", arm32.decodeThumb32(0x3000L, 0xF241, 0x2334).format());
        assertEquals("BL 0x1008", arm32.decodeThumb32(0x1000L, 0xF000, 0xF802).format());
        assertEquals("LDR.W R0, [SP, #0x10]", arm32.decodeThumb32(0x3000L, 0xF8DD, 0x0010).format());
    }

    @Test
    public void elf32SupportHandlesBit0NormalizationMixedSteppingAndPresets() {
        assertTrue(Elf32DisasmSupport.isSupportedElf(true, 0xB7));
        assertTrue(Elf32DisasmSupport.isSupportedElf(false, 0x28));
        assertFalse(Elf32DisasmSupport.isSupportedElf(false, 0xB7));
        assertFalse(Elf32DisasmSupport.isSupportedElf(false, 0x03));

        assertTrue(Elf32DisasmSupport.isThumbAddress(0x1235L));
        assertFalse(Elf32DisasmSupport.isThumbAddress(0x1234L));
        assertEquals(0x1234L, Elf32DisasmSupport.normalizeSymbolAddress(0x1235L, false));
        assertEquals(0x1235L, Elf32DisasmSupport.normalizeSymbolAddress(0x1235L, true));

        // Mixed Thumb stream: PUSH {R4, LR} (2B) + BL 0x1008 (4B) + BX LR (2B)
        byte[] stream = new byte[]{
                0x10, (byte) 0xB5,
                0x00, (byte) 0xF0, 0x02, (byte) 0xF8,
                0x70, 0x47
        };
        assertEquals(2, Elf32DisasmSupport.stepLength(true, stream, 0, stream.length, false));
        assertEquals(4, Elf32DisasmSupport.stepLength(true, stream, 2, stream.length, false));
        assertEquals(2, Elf32DisasmSupport.stepLength(true, stream, 6, stream.length, false));
        // Split Thumb-32 across chunk limit returns 0 unless final trailing bytes
        assertEquals(0, Elf32DisasmSupport.stepLength(true, stream, 2, 4, false));
        assertEquals(2, Elf32DisasmSupport.stepLength(true, stream, 2, 4, true));

        // 4-byte Return 1 combined preset decodes as MOVS R0, #1; BX LR
        byte[] thumbReturnOne = Elf32DisasmSupport.parseHexInput("01207047", 4);
        assertNotNull(thumbReturnOne);
        AsmStatement combined = Elf32DisasmSupport.decode(false, true, 0x4000L, thumbReturnOne, arm64, arm32);
        assertEquals("MOVS R0, #1; BX LR", combined.format());

        // Return preset plan fits into single 4-byte Thumb-32 slot
        Elf32DisasmSupport.ReturnPatchPlan t32Plan = Elf32DisasmSupport.buildReturnPlan(false, true, 4, 2, true);
        assertTrue(t32Plan.possible);
        assertFalse(t32Plan.usesSecondSlot);
        assertArrayEquals(thumbReturnOne, t32Plan.firstSlotBytes);

        // Return preset plan on 2-byte Thumb-16 followed by 4-byte Thumb-32 keeps alignment with BX LR; NOP
        Elf32DisasmSupport.ReturnPatchPlan t16ToT32Plan = Elf32DisasmSupport.buildReturnPlan(false, true, 2, 4, false);
        assertTrue(t16ToT32Plan.possible);
        assertTrue(t16ToT32Plan.usesSecondSlot);
        assertArrayEquals(new byte[]{0x00, 0x20}, t16ToT32Plan.firstSlotBytes);
        assertArrayEquals(new byte[]{0x70, 0x47, 0x00, (byte) 0xBF}, t16ToT32Plan.secondSlotBytes);

        // Branch/return mnemonic classification
        assertTrue(Elf32DisasmSupport.isBranchMnemonic("BNE.W"));
        assertTrue(Elf32DisasmSupport.isBranchMnemonic("BLX"));
        assertFalse(Elf32DisasmSupport.isBranchMnemonic("BIC"));
        assertFalse(Elf32DisasmSupport.isBranchMnemonic("BKPT"));
        assertTrue(Elf32DisasmSupport.isReturnMnemonic("BX", "BX LR"));
        assertTrue(Elf32DisasmSupport.isReturnMnemonic("POP", "POP {R4, PC}"));
        assertFalse(Elf32DisasmSupport.isReturnMnemonic("POP", "POP {R4, R5}"));

        // BL target discovery preserves Thumb vs A32 bit-0 hint
        assertEquals(0x1018L, Elf32DisasmSupport.decodeArm32BlTarget(0x1000L, 0xEB000004));
        assertEquals(0x1009L, Elf32DisasmSupport.decodeThumbBlTarget(0x1000L, 0xF000, 0xF802));
        assertEquals(0x1008L, Elf32DisasmSupport.decodeThumbBlTarget(0x1000L, 0xF000, 0xE802));
    }

    @Test
    public void arm64ModelsHandleThumbInstructionLengthsAndSubtitles() {
        Arm64Function fn = new Arm64Function();
        fn.name = "Java_com_example_check";
        fn.vaddr = 0x1234L;
        fn.fileOffset = 0x1234L;
        fn.size = 10L;
        fn.isArm32 = true;
        fn.isThumb = true;
        fn.bindName = "GLOBAL";
        assertEquals(5, fn.getInstructionCount());
        assertTrue(fn.getSubtitle().contains("Thumb"));

        Arm64Instruction inst = new Arm64Instruction();
        inst.isThumb = true;
        inst.originalBytes = new byte[]{0x10, (byte) 0xB5};
        inst.rawBytes = new byte[]{0x01, 0x20};
        assertEquals("01 20", inst.getHexBytes());
        assertEquals("10 B5", inst.getOriginalHexBytes());
        assertTrue(inst.hasPendingChanges());
    }
}

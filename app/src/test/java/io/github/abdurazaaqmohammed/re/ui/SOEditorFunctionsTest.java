package io.github.abdurazaaqmohammed.re.ui;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Collections;
import java.util.List;

import io.github.abdurazaaqmohammed.feature.apk.nativelib.ElfParser;
import io.github.abdurazaaqmohammed.re.arm64.Arm64Function;
import io.github.abdurazaaqmohammed.re.arm64.Arm64Instruction;
import io.github.abdurazaaqmohammed.re.arm64.ArmFunctionDiscovery;
import io.github.abdurazaaqmohammed.re.arm64.ArmFunctionDisassembler;
import io.github.abdurazaaqmohammed.re.arm64.decoder.Arm32DisasmDecoder;
import io.github.abdurazaaqmohammed.re.arm64.decoder.ArmDisasmDecoder;

public class SOEditorFunctionsTest {

    private static int passed = 0;
    private static int failed = 0;

    private static void check(String name, boolean condition) {
        if (condition) {
            passed++;
            System.out.println("PASS: " + name);
        } else {
            failed++;
            System.out.println("FAIL: " + name);
        }
    }

    private static void checkEq(String name, Object expected, Object actual) {
        boolean ok = (expected == null && actual == null)
                || (expected != null && expected.equals(actual));
        if (ok) {
            passed++;
            System.out.println("PASS: " + name);
        } else {
            failed++;
            System.out.println("FAIL: " + name + " (expected=" + expected + ", actual=" + actual + ")");
        }
    }

    private static void putU32(ByteBuffer buf, int pos, int value) {
        buf.putInt(pos, value);
    }

    private static void putU64(ByteBuffer buf, int pos, long value) {
        buf.putLong(pos, value);
    }

    private static void putSectionHeader(ByteBuffer buf, int pos, int name, int type,
                                          long flags, long addr, long offset, long size,
                                          int link, int info, long align, long entsize) {
        buf.putInt(pos, name);
        buf.putInt(pos + 4, type);
        buf.putLong(pos + 8, flags);
        buf.putLong(pos + 16, addr);
        buf.putLong(pos + 24, offset);
        buf.putLong(pos + 32, size);
        buf.putInt(pos + 40, link);
        buf.putInt(pos + 44, info);
        buf.putLong(pos + 48, align);
        buf.putLong(pos + 56, entsize);
    }

    private static File buildSyntheticElf64() throws Exception {
        int fileSize = 0x340;
        ByteBuffer buf = ByteBuffer.allocate(fileSize).order(ByteOrder.LITTLE_ENDIAN);
        // ELF header
        buf.put(0, (byte) 0x7F);
        buf.put(1, (byte) 'E');
        buf.put(2, (byte) 'L');
        buf.put(3, (byte) 'F');
        buf.put(4, (byte) 2); // ELFCLASS64
        buf.put(5, (byte) 1); // little endian
        buf.put(6, (byte) 1); // version
        buf.putShort(16, (short) 3); // ET_DYN
        buf.putShort(18, (short) 0xB7); // EM_AARCH64
        putU32(buf, 20, 1);
        putU64(buf, 24, 0L); // entry
        putU64(buf, 32, 0L); // phoff
        putU64(buf, 40, 0x200L); // shoff
        putU32(buf, 48, 0);
        buf.putShort(52, (short) 64);
        buf.putShort(54, (short) 56);
        buf.putShort(56, (short) 0); // phnum
        buf.putShort(58, (short) 64); // shentsize
        buf.putShort(60, (short) 5); // shnum
        buf.putShort(62, (short) 4); // shstrndx

        // .text code at file offset 0x100, VA 0x1000.
        int[] code = {
                0xD503201F, // 0x1000 NOP
                0xD65F03C0, // 0x1004 RET
                0xD65F03C0, // 0x1008 RET
                0xD65F03C0, // 0x100c RET
                0x94000008, // 0x1010 BL 0x1030
                0xD503201F, 0xD503201F, 0xD503201F,
                0xD65F03C0, // 0x1020 RET (epilogue boundary)
                0xD503201F, 0xD503201F, 0xD503201F,
                0xD65F03C0, // 0x1030 RET (BL target)
                0xD503201F, 0xD503201F, 0xD503201F
        };
        for (int i = 0; i < code.length; i++) {
            putU32(buf, 0x100 + i * 4, code[i]);
        }

        // .dynstr at 0x140: "\0named_fn\0helper_fn\0"
        int strPos = 0x140;
        buf.put(strPos++, (byte) 0);
        for (byte b : "named_fn".getBytes("US-ASCII")) buf.put(strPos++, b);
        buf.put(strPos++, (byte) 0);
        for (byte b : "helper_fn".getBytes("US-ASCII")) buf.put(strPos++, b);
        buf.put(strPos++, (byte) 0);

        // .dynsym at 0x160: null entry + named_fn.
        int symPos = 0x160;
        // null symbol entry stays zero
        symPos += 24;
        putU32(buf, symPos, 1); // st_name -> "named_fn"
        buf.put(symPos + 4, (byte) 0x12); // GLOBAL FUNC
        buf.put(symPos + 5, (byte) 0);
        buf.putShort(symPos + 6, (short) 1); // st_shndx .text
        putU64(buf, symPos + 8, 0x1000L);
        putU64(buf, symPos + 16, 8L);

        // .shstrtab at 0x1b0.
        int shPos = 0x1b0;
        buf.put(shPos++, (byte) 0);
        int textName = 1;
        for (byte b : ".text".getBytes("US-ASCII")) buf.put(shPos++, b);
        buf.put(shPos++, (byte) 0);
        int dynstrName = 7;
        for (byte b : ".dynstr".getBytes("US-ASCII")) buf.put(shPos++, b);
        buf.put(shPos++, (byte) 0);
        int dynsymName = 15;
        for (byte b : ".dynsym".getBytes("US-ASCII")) buf.put(shPos++, b);
        buf.put(shPos++, (byte) 0);
        int shstrtabName = 23;
        for (byte b : ".shstrtab".getBytes("US-ASCII")) buf.put(shPos++, b);
        buf.put(shPos++, (byte) 0);

        // Section headers at 0x200.
        putSectionHeader(buf, 0x200, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
        putSectionHeader(buf, 0x240, textName, 1, 6, 0x1000L, 0x100L, 0x40L, 0, 0, 4, 0);
        putSectionHeader(buf, 0x280, dynstrName, 3, 2, 0L, 0x140L, 0x14L, 0, 0, 1, 0);
        putSectionHeader(buf, 0x2C0, dynsymName, 11, 2, 0L, 0x160L, 0x30L, 2, 1, 8, 24);
        putSectionHeader(buf, 0x300, shstrtabName, 3, 0, 0L, 0x1B0L, 0x21L, 0, 0, 1, 0);

        File file = File.createTempFile("functions", ".so");
        file.deleteOnExit();
        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(buf.array());
        }
        return file;
    }

    public static void testSyntheticDiscoveryAndDecode() throws Exception {
        File file = buildSyntheticElf64();
        try (RandomAccessFile raf = new RandomAccessFile(file, "r");
             ElfParser elf = new ElfParser(raf)) {
            check("synthetic_isArm64", ArmFunctionDiscovery.isArm64Elf(elf));
            check("synthetic_supported",
                    io.github.abdurazaaqmohammed.re.arm64.Elf32DisasmSupport
                            .isSupportedElf(elf.is64, elf.machine));

            List<Arm64Function> list = ArmFunctionDiscovery.discover(raf, elf);
            check("synthetic_has_functions", list.size() > 1);
            Arm64Function named = ArmFunctionDiscovery.findExact(list, 0x1000L);
            check("synthetic_named_exists", named != null);
            if (named != null) {
                checkEq("synthetic_named_name", "named_fn", named.name);
                checkEq("synthetic_named_display", "named_fn", named.getDisplayName());
                checkEq("synthetic_named_offset", 0x100L, named.fileOffset);
                checkEq("synthetic_named_size", 8L, named.size);
                checkEq("synthetic_named_bind", "GLOBAL", named.bindName);
                check("synthetic_named_symbol", named.hasSymbol);
                check("synthetic_named_arm64", !named.isArm32);
            }

            Arm64Function heuristic = ArmFunctionDiscovery.findExact(list, 0x1030L);
            check("synthetic_heuristic_exists", heuristic != null);
            if (heuristic != null) {
                checkEq("synthetic_heuristic_name", "Fun_1030", heuristic.name);
                checkEq("synthetic_heuristic_offset", 0x130L, heuristic.fileOffset);
                check("synthetic_heuristic_no_symbol", !heuristic.hasSymbol);
                check("synthetic_heuristic_local", "LOCAL".equals(heuristic.bindName));
            }

            check("synthetic_find_exact_missing",
                    ArmFunctionDiscovery.findExact(list, 0x1002L) == null);
            Arm64Function containing = ArmFunctionDiscovery.findContaining(list, 0x1002L);
            check("synthetic_find_containing_named",
                    containing != null && "named_fn".equals(containing.name));
            Arm64Function forAddress = ArmFunctionDiscovery.findForAddress(list, 0x1002L);
            check("synthetic_find_for_address_named",
                    forAddress != null && "named_fn".equals(forAddress.name));

            ArmDisasmDecoder arm64Decoder = new ArmDisasmDecoder();
            Arm32DisasmDecoder arm32Decoder = new Arm32DisasmDecoder();
            int[] consumed = new int[1];
            List<Arm64Instruction> insns = ArmFunctionDisassembler.decodeFunction(
                    raf, named, true, Collections.emptyMap(),
                    arm64Decoder, arm32Decoder, 65536, consumed);
            checkEq("decode_named_count", 2, insns.size());
            checkEq("decode_named_consumed", 8, consumed[0]);
            if (insns.size() == 2) {
                checkEq("decode_named_first_addr", 0x1000L, insns.get(0).address);
                checkEq("decode_named_first_offset", 0x100L, insns.get(0).fileOffset);
                checkEq("decode_named_first_mnemonic", "NOP", insns.get(0).mnemonic);
                checkEq("decode_named_second_addr", 0x1004L, insns.get(1).address);
                checkEq("decode_named_second_mnemonic", "RET", insns.get(1).mnemonic);
                check("decode_named_hex", insns.get(0).getHexBytes().contains("1F 20 03 D5"));
                checkEq("decode_named_nop_branch", -1L,
                        ArmFunctionDisassembler.branchTarget(insns.get(0)));
                checkEq("decode_named_ret_branch", -1L,
                        ArmFunctionDisassembler.branchTarget(insns.get(1)));
            }

            // Decode the raw BL instruction and check target extraction.
            List<Arm64Instruction> bl = ArmFunctionDisassembler.decodeChunk(
                    raf, 0x110L, 0x1010L, 4, true, false, true,
                    Collections.emptyMap(), arm64Decoder, arm32Decoder, consumed);
            checkEq("decode_bl_count", 1, bl.size());
            if (!bl.isEmpty()) {
                checkEq("decode_bl_mnemonic", "BL", bl.get(0).mnemonic);
                checkEq("decode_bl_target", 0x1030L,
                        ArmFunctionDisassembler.branchTarget(bl.get(0)));
            }

            if (heuristic != null) {
                List<Arm64Instruction> hInsns = ArmFunctionDisassembler.decodeFunction(
                        raf, heuristic, true, Collections.emptyMap(),
                        arm64Decoder, arm32Decoder, 65536, consumed);
                check("decode_heuristic_nonempty", !hInsns.isEmpty());
                if (!hInsns.isEmpty()) {
                    checkEq("decode_heuristic_first_addr", 0x1030L, hInsns.get(0).address);
                    checkEq("decode_heuristic_first_mnemonic", "RET", hInsns.get(0).mnemonic);
                }
            }
        }
    }

    public static void testFlutterLibraryIfPresent() throws Exception {
        File flutter = new File("/storage/emulated/0/libflutter.so");
        if (!flutter.isFile()) {
            System.out.println("SKIP: libflutter.so not present");
            return;
        }
        try (RandomAccessFile raf = new RandomAccessFile(flutter, "r");
             ElfParser elf = new ElfParser(raf)) {
            long start = System.currentTimeMillis();
            List<Arm64Function> list = ArmFunctionDiscovery.discover(raf, elf);
            long ms = System.currentTimeMillis() - start;
            check("flutter_discovery_large", list.size() > 40000);
            check("flutter_discovery_sorted", isSorted(list));
            Arm64Function jni = ArmFunctionDiscovery.findExact(list, 0x4C7B4CL);
            check("flutter_jni_exists", jni != null);
            if (jni != null) {
                checkEq("flutter_jni_name", "JNI_OnLoad", jni.getDisplayName());
                checkEq("flutter_jni_size", 504L, jni.size);
                checkEq("flutter_jni_offset", 0x4C7B4CL, jni.fileOffset);
                check("flutter_jni_has_symbol", jni.hasSymbol);
                int[] consumed = new int[1];
                List<Arm64Instruction> insns = ArmFunctionDisassembler.decodeFunction(
                        raf, jni, true, Collections.emptyMap(),
                        new ArmDisasmDecoder(), new Arm32DisasmDecoder(), 65536, consumed);
                checkEq("flutter_jni_decoded_count", 126, insns.size());
                checkEq("flutter_jni_consumed", 504, consumed[0]);
                if (!insns.isEmpty()) {
                    checkEq("flutter_jni_first_mnemonic", "SUB", insns.get(0).mnemonic);
                    check("flutter_jni_first_asm",
                            insns.get(0).fullAsm.contains("SP, SP, #0x150"));
                }
                Arm64Function exactAgain = ArmFunctionDiscovery.findExact(list, 0x4C7B4CL);
                check("flutter_jni_exact_roundtrip",
                        exactAgain != null && "JNI_OnLoad".equals(exactAgain.name));
                Arm64Function containing = ArmFunctionDiscovery.findContaining(list, 0x4C7B50L);
                check("flutter_jni_containing_same",
                        containing != null && containing.vaddr == 0x4C7B4CL);
            }
            long heuristics = list.stream().filter(f -> !f.hasSymbol && !f.isPltStub).count();
            long plt = list.stream().filter(f -> f.isPltStub).count();
            long named = list.stream().filter(f -> f.hasSymbol).count();
            checkEq("flutter_named_count", 46L, named);
            checkEq("flutter_plt_count", 369L, plt);
            checkEq("flutter_fde_count", 44287L, (long) list.size() - plt);
            checkEq("flutter_unnamed_fde_count", 44241L, heuristics);
            checkEq("flutter_total_count", 44656, list.size());
            System.out.println("flutter discovery: total=" + list.size()
                    + " named=" + named + " plt=" + plt + " fde=" + heuristics + " ms=" + ms);
        }
    }

    public static void testHookLibraryIfPresent() throws Exception {
        File hook = new File("/storage/emulated/0/libhook.so");
        if (!hook.isFile()) {
            System.out.println("SKIP: libhook.so not present");
            return;
        }
        try (RandomAccessFile raf = new RandomAccessFile(hook, "r");
             ElfParser elf = new ElfParser(raf)) {
            List<Arm64Function> list = ArmFunctionDiscovery.discover(raf, elf);
            long plt = list.stream().filter(f -> f.isPltStub).count();
            long symbols = list.stream().filter(f -> !f.isPltStub && f.hasSymbol).count();
            long noSymbols = list.stream().filter(f -> !f.isPltStub && !f.hasSymbol).count();
            checkEq("hook_total", 602, list.size());
            checkEq("hook_without_plt", 536L, (long) list.size() - plt);
            checkEq("hook_with_symbols", 4L, symbols);
            checkEq("hook_without_symbols", 532L, noSymbols);
            checkEq("hook_plt_stubs", 66L, plt);

            Arm64Function sub = ArmFunctionDiscovery.findExact(list, 0x38decL);
            check("hook_sub_38dec_exists", sub != null);
            if (sub != null) {
                checkEq("hook_sub_38dec_name", "sub_38dec", sub.name);
                checkEq("hook_sub_38dec_size", 48L, sub.size);
                checkEq("hook_sub_38dec_offset", 0x38decL, sub.fileOffset);
                check("hook_sub_38dec_has_symbol", !sub.hasSymbol);
            }
            Arm64Function jni = ArmFunctionDiscovery.findExact(list, 0x14b3cL);
            check("hook_jni_exists", jni != null);
            if (jni != null) {
                checkEq("hook_jni_name", "JNI_OnLoad", jni.name);
                checkEq("hook_jni_size", 660L, jni.size);
                check("hook_jni_has_symbol", jni.hasSymbol);
            }
            Arm64Function javaHook = ArmFunctionDiscovery.findExact(list, 0x14b10L);
            check("hook_java_doHook_exists", javaHook != null);
            if (javaHook != null) {
                checkEq("hook_java_doHook_name",
                        "Java_org_lsposed_lsplant_Hooker_doHook", javaHook.name);
                checkEq("hook_java_doHook_size", 16L, javaHook.size);
            }
            Arm64Function firstPlt = ArmFunctionDiscovery.findExact(list, 0x39090L);
            check("hook_plt_first_exists", firstPlt != null);
            if (firstPlt != null) {
                checkEq("hook_plt_first_name", "__cxa_finalize@plt", firstPlt.name);
                checkEq("hook_plt_first_size", 16L, firstPlt.size);
                check("hook_plt_first_flag", firstPlt.isPltStub);
                check("hook_plt_first_no_symbol", !firstPlt.hasSymbol);
            }
            Arm64Function lastPlt = ArmFunctionDiscovery.findExact(list, 0x394a0L);
            check("hook_plt_last_exists", lastPlt != null);
            if (lastPlt != null) {
                checkEq("hook_plt_last_name", "pthread_rwlock_rdlock@plt", lastPlt.name);
                checkEq("hook_plt_last_size", 16L, lastPlt.size);
            }
        }
    }

    private static boolean isSorted(List<Arm64Function> list) {
        for (int i = 1; i < list.size(); i++) {
            if (list.get(i - 1).vaddr > list.get(i).vaddr) return false;
        }
        return true;
    }

    public static void main(String[] args) throws Exception {
        testSyntheticDiscoveryAndDecode();
        testHookLibraryIfPresent();
        testFlutterLibraryIfPresent();

        System.out.println("\n=== Function Test Results: " + passed + " passed, " + failed + " failed ===");
        if (failed > 0) System.exit(1);
    }
}

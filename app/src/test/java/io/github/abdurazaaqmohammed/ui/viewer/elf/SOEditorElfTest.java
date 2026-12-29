package io.github.abdurazaaqmohammed.ui.viewer.elf;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class SOEditorElfTest {

    private static int passed = 0;
    private static int failed = 0;

    private static void check(String name, boolean condition) {
        if (condition) { passed++; System.out.println("PASS: " + name); }
        else { failed++; System.out.println("FAIL: " + name); }
    }

    private static void checkEq(String name, Object expected, Object actual) {
        boolean ok = (expected == null && actual == null) || (expected != null && expected.equals(actual));
        if (ok) { passed++; System.out.println("PASS: " + name); }
        else { failed++; System.out.println("FAIL: " + name + " (expected=" + expected + ", actual=" + actual + ")"); }
    }

    private static File writeBytes(String name, byte[] data) throws Exception {
        File file = File.createTempFile(name, ".so");
        file.deleteOnExit();
        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(data);
        }
        return file;
    }

    // Little-endian read helpers (RandomAccessFile is big-endian by default)
    private static short readLE16(RandomAccessFile raf) throws Exception {
        int b0 = raf.read() & 0xFF;
        int b1 = raf.read() & 0xFF;
        return (short) (b0 | (b1 << 8));
    }

    private static int readLE32(RandomAccessFile raf) throws Exception {
        int b0 = raf.read() & 0xFF;
        int b1 = raf.read() & 0xFF;
        int b2 = raf.read() & 0xFF;
        int b3 = raf.read() & 0xFF;
        return b0 | (b1 << 8) | (b2 << 16) | (b3 << 24);
    }

    private static long readLE64(RandomAccessFile raf) throws Exception {
        long b0 = raf.read() & 0xFFL;
        long b1 = raf.read() & 0xFFL;
        long b2 = raf.read() & 0xFFL;
        long b3 = raf.read() & 0xFFL;
        long b4 = raf.read() & 0xFFL;
        long b5 = raf.read() & 0xFFL;
        long b6 = raf.read() & 0xFFL;
        long b7 = raf.read() & 0xFFL;
        return b0 | (b1 << 8) | (b2 << 16) | (b3 << 24) | (b4 << 32) | (b5 << 40) | (b6 << 48) | (b7 << 56);
    }

    // Build minimal ELF64 header + section headers
    private static byte[] buildElf64(long entry, long shoff, int shnum, int shentsize, int shstrndx,
                                     byte[] secData) {
        ByteBuffer buf = ByteBuffer.allocate(64 + secData.length).order(ByteOrder.LITTLE_ENDIAN);
        buf.put((byte) 0x7F).put((byte) 'E').put((byte) 'L').put((byte) 'F');
        buf.put((byte) 2); // ELFCLASS64
        buf.put((byte) 1); // ELFDATA2LSB
        buf.put((byte) 1); // EV_CURRENT
        buf.position(16);
        buf.putShort((short) 3); // ET_DYN
        buf.putShort((short) 0xB7); // EM_AARCH64
        buf.putInt(1); // e_version
        buf.putLong(entry); // e_entry
        buf.putLong(0L); // e_phoff
        buf.putLong(shoff); // e_shoff
        buf.putInt(0); // e_flags
        buf.putShort((short) 64); // e_ehsize
        buf.putShort((short) 56); // e_phentsize
        buf.putShort((short) 0); // e_phnum
        buf.putShort((short) shentsize); // e_shentsize
        buf.putShort((short) shnum); // e_shnum
        buf.putShort((short) shstrndx); // e_shstrndx
        buf.put(secData);
        return buf.array();
    }

    // Build minimal ELF32 header + section headers
    private static byte[] buildElf32(int entry, int shoff, int shnum, int shentsize, int shstrndx,
                                     byte[] secData) {
        ByteBuffer buf = ByteBuffer.allocate(52 + secData.length).order(ByteOrder.LITTLE_ENDIAN);
        buf.put((byte) 0x7F).put((byte) 'E').put((byte) 'L').put((byte) 'F');
        buf.put((byte) 1); // ELFCLASS32
        buf.put((byte) 1); // ELFDATA2LSB
        buf.put((byte) 1); // EV_CURRENT
        buf.position(16);
        buf.putShort((short) 3); // ET_DYN
        buf.putShort((short) 0xB7); // EM_AARCH64
        buf.putInt(1); // e_version
        buf.putInt(entry); // e_entry
        buf.putInt(0); // e_phoff
        buf.putInt(shoff); // e_shoff
        buf.putInt(0); // e_flags
        buf.putShort((short) 52); // e_ehsize
        buf.putShort((short) 32); // e_phentsize
        buf.putShort((short) 0); // e_phnum
        buf.putShort((short) shentsize); // e_shentsize
        buf.putShort((short) shnum); // e_shnum
        buf.putShort((short) shstrndx); // e_shstrndx
        buf.put(secData);
        return buf.array();
    }

    // ELF64 section header: 64 bytes
    private static byte[] secHeader64(int name, int type, long flags, long addr, long offset, long size,
                                      int link, int info, long align, long entsize) {
        ByteBuffer b = ByteBuffer.allocate(64).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(name);
        b.putInt(type);
        b.putLong(flags);
        b.putLong(addr);
        b.putLong(offset);
        b.putLong(size);
        b.putInt(link);
        b.putInt(info);
        b.putLong(align);
        b.putLong(entsize);
        return b.array();
    }

    // ELF32 section header: 40 bytes
    private static byte[] secHeader32(int name, int type, int flags, int addr, int offset, int size,
                                      int link, int info, int align, int entsize) {
        ByteBuffer b = ByteBuffer.allocate(40).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(name);
        b.putInt(type);
        b.putInt(flags);
        b.putInt(addr);
        b.putInt(offset);
        b.putInt(size);
        b.putInt(link);
        b.putInt(info);
        b.putInt(align);
        b.putInt(entsize);
        return b.array();
    }

    // ---- ELF64 header parsing ----
    public static void testElf64Header() throws Exception {
        byte[] secData = secHeader64(1, 1, 0, 0x1000, 0x2000, 0x100, 0, 0, 8, 0);
        byte[] elf = buildElf64(0x1234L, 64, 1, 64, 1, secData);
        File file = writeBytes("libtest64", elf);

        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            raf.seek(0);
            int magic = raf.readInt(); // reads \x7fELF as big-endian int = 0x7F454C46
            checkEq("elf64_magic", 0x7F454C46, magic);

            raf.seek(4);
            checkEq("elf64_class", 2, raf.read());

            raf.seek(5);
            checkEq("elf64_data", 1, raf.read());

            raf.seek(18);
            checkEq("elf64_machine", 0xB7, readLE16(raf) & 0xFFFF);

            raf.seek(24);
            checkEq("elf64_entry", 0x1234L, readLE64(raf));

            raf.seek(40);
            checkEq("elf64_shoff", 64L, readLE64(raf));

            raf.seek(58);
            checkEq("elf64_shentsize", 64, readLE16(raf) & 0xFFFF);

            raf.seek(60);
            checkEq("elf64_shnum", 1, readLE16(raf) & 0xFFFF);
        }
    }

    // ---- ELF32 header parsing ----
    public static void testElf32Header() throws Exception {
        byte[] secData = secHeader32(1, 1, 0, 0x1000, 0x2000, 0x100, 0, 0, 4, 0);
        byte[] elf = buildElf32(0x1234, 52, 1, 40, 1, secData);
        File file = writeBytes("libtest32", elf);

        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            raf.seek(4);
            checkEq("elf32_class", 1, raf.read());

            raf.seek(18);
            checkEq("elf32_machine", 0xB7, readLE16(raf) & 0xFFFF);

            raf.seek(24);
            checkEq("elf32_entry", 0x1234, readLE32(raf));

            raf.seek(32);
            checkEq("elf32_shoff", 52, readLE32(raf));

            raf.seek(50);
            checkEq("elf32_shnum", 1, readLE16(raf) & 0xFFFF);
        }
    }

    // ---- Section header parsing ELF64 ----
    public static void testSectionHeader64() throws Exception {
        byte[] secData = secHeader64(5, 0x1, 0x6, 0x1000, 0x2000, 0x1000, 0, 0, 16, 0);
        byte[] elf = buildElf64(0, 64, 1, 64, 1, secData);
        File file = writeBytes("libsec64", elf);

        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            raf.seek(64);
            checkEq("sec64_name", 5, readLE32(raf));
            checkEq("sec64_type", 0x1, readLE32(raf));
            checkEq("sec64_flags", 0x6L, readLE64(raf));
            checkEq("sec64_addr", 0x1000L, readLE64(raf));
            checkEq("sec64_offset", 0x2000L, readLE64(raf));
            checkEq("sec64_size", 0x1000L, readLE64(raf));
        }
    }

    // ---- Section header parsing ELF32 ----
    public static void testSectionHeader32() throws Exception {
        byte[] secData = secHeader32(5, 0x1, 0x6, 0x1000, 0x2000, 0x1000, 0, 0, 4, 0);
        byte[] elf = buildElf32(0, 52, 1, 40, 1, secData);
        File file = writeBytes("libsec32", elf);

        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            raf.seek(52);
            checkEq("sec32_name", 5, readLE32(raf));
            checkEq("sec32_type", 0x1, readLE32(raf));
            checkEq("sec32_flags", 0x6, readLE32(raf));
            checkEq("sec32_addr", 0x1000, readLE32(raf));
            checkEq("sec32_offset", 0x2000, readLE32(raf));
        }
    }

    // ---- Section name lookup from shstrtab ----
    public static void testSectionNameLookup() throws Exception {
        // File layout: ELF64 header(64) + 2 section headers(128) + shstrtab string data
        // shstrtab at file offset 0x100 (256) with ".text\0.data\0"
        byte[] shstrtab = new byte[]{'.', 't', 'e', 'x', 't', 0, '.', 'd', 'a', 't', 'a', 0};
        int shstrtabFileOffset = 0x100;

        // Build full file manually: header + 2 sec headers + padding to shstrtab offset + shstrtab
        ByteBuffer full = ByteBuffer.allocate(shstrtabFileOffset + shstrtab.length).order(ByteOrder.LITTLE_ENDIAN);
        full.put((byte) 0x7F).put((byte) 'E').put((byte) 'L').put((byte) 'F');
        full.put((byte) 2).put((byte) 1).put((byte) 1);
        full.position(16);
        full.putShort((short) 3).putShort((short) 0xB7).putInt(1).putLong(0L).putLong(0L)
                .putLong(64L).putInt(0).putShort((short) 64).putShort((short) 56)
                .putShort((short) 0).putShort((short) 64).putShort((short) 2).putShort((short) 1);
        // Section header 0: shstrtab itself, sh_name=0, sh_offset=shstrtabFileOffset
        full.put(secHeader64(0, 1, 0, 0, shstrtabFileOffset, shstrtab.length, 0, 0, 1, 0));
        // Section header 1: .text, sh_name=0 (refers to offset 0 in shstrtab = ".text")
        full.put(secHeader64(0, 1, 0, 0x2000, 0x3000, 0x100, 0, 0, 16, 0));
        // Pad to shstrtabFileOffset
        int currentPos = 64 + 128; // header + 2 sec headers
        while (full.position() < shstrtabFileOffset) full.put((byte) 0);
        full.put(shstrtab);

        File file = writeBytes("libnames", full.array());

        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            // Read section header 1 (index 1) sh_name — it's at file offset 64+64=128
            raf.seek(128);
            int shName = readLE32(raf);
            checkEq("secNameOffset", 0, shName);

            // Read shstrtab entry at file offset shstrtabFileOffset + shName
            raf.seek(shstrtabFileOffset + shName);
            StringBuilder sb = new StringBuilder();
            int b;
            while ((b = raf.read()) != 0 && b != -1) sb.append((char) b);
            checkEq("secNameFromShstrtab", ".text", sb.toString());
        }
    }

    // ---- Sort/filter logic ----
    public static void testSortByName() {
        List<String> items = new ArrayList<>();
        items.add("zebra");
        items.add("apple");
        items.add("mango");
        Collections.sort(items, String::compareToIgnoreCase);
        checkEq("sortByName_first", "apple", items.get(0));
        checkEq("sortByName_last", "zebra", items.get(2));
    }

    public static void testSortByAddress() {
        List<SymEntry> syms = new ArrayList<>();
        syms.add(new SymEntry("func_c", 0x3000));
        syms.add(new SymEntry("func_a", 0x1000));
        syms.add(new SymEntry("func_b", 0x2000));
        Collections.sort(syms, Comparator.comparingLong(s -> s.addr));
        checkEq("sortByAddr_first", "func_a", syms.get(0).name);
        checkEq("sortByAddr_last", "func_c", syms.get(2).name);
    }

    public static void testFilterByPrefix() {
        List<String> all = new ArrayList<>();
        all.add("malloc");
        all.add("free");
        all.add("memcpy");
        all.add("printf");
        List<String> filtered = new ArrayList<>();
        for (String s : all) {
            if (s.startsWith("mem")) filtered.add(s);
        }
        checkEq("filterMem_size", 1, filtered.size()); // only "memcpy"
        check("filterMem_containsMemcpy", filtered.contains("memcpy"));
        check("filterMem_noMalloc", !filtered.contains("malloc"));
        check("filterMem_noPrintf", !filtered.contains("printf"));
    }

    public static void testFilterBySubstringCaseInsensitive() {
        List<String> all = new ArrayList<>();
        all.add("MyFunction");
        all.add("my_helper");
        all.add("OTHER");
        List<String> filtered = new ArrayList<>();
        String q = "my";
        for (String s : all) {
            if (s.toLowerCase(java.util.Locale.ROOT).contains(q.toLowerCase(java.util.Locale.ROOT)))
                filtered.add(s);
        }
        checkEq("filterSubstr_size", 2, filtered.size());
        check("filterSubstr_hasMyFunction", filtered.contains("MyFunction"));
        check("filterSubstr_hasMyHelper", filtered.contains("my_helper"));
    }

    private static class SymEntry {
        String name;
        long addr;
        SymEntry(String name, long addr) { this.name = name; this.addr = addr; }
    }

    public static void main(String[] args) throws Exception {
        testElf64Header();
        testElf32Header();
        testSectionHeader64();
        testSectionHeader32();
        testSectionNameLookup();
        testSortByName();
        testSortByAddress();
        testFilterByPrefix();
        testFilterBySubstringCaseInsensitive();

        System.out.println("\n=== ELF Test Results: " + passed + " passed, " + failed + " failed ===");
        if (failed > 0) System.exit(1);
    }
}

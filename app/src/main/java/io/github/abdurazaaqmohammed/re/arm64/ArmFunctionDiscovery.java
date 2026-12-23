package io.github.abdurazaaqmohammed.re.arm64;

import io.github.abdurazaaqmohammed.feature.apk.nativelib.ElfParser;
import io.github.abdurazaaqmohammed.re.arm64.decoder.Arm32DisasmDecoder;
import io.github.abdurazaaqmohammed.re.arm64.util.CppDemangler;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Shared ELF function discovery for the ARM64/ARM32 disassembler and the SO editor.
 *
 * <p>The discovery logic is the same as the ARM64 Disassembler implementation:
 * symbol tables first, then heuristic branch, call and prologue detection,
 * entry point, size synthesis and a .text fallback.
 */
public final class ArmFunctionDiscovery {

    private ArmFunctionDiscovery() {
    }

    public static boolean isArm64Elf(ElfParser elf) {
        return elf.is64 && elf.machine == Elf32DisasmSupport.ELF_MACHINE_AARCH64;
    }

    public static List<Arm64Function> discover(RandomAccessFile raf, ElfParser elf) throws IOException {
        boolean isArm64 = isArm64Elf(elf);
        ElfParser.Section textSec = elf.section(".text");

        Map<Long, Arm64Function> funcMap = new TreeMap<>();
        boolean usedEhFrame = isArm64 && discoverArm64EhFrame(elf, funcMap);

        if (!usedEhFrame) {
            List<ElfParser.Symbol> rawSymbols = new ArrayList<>();
            try {
                List<ElfParser.Symbol> dynsym = elf.symbols(".dynsym");
                if (dynsym != null) rawSymbols.addAll(dynsym);
            } catch (Exception ignored) {
            }
            try {
                List<ElfParser.Symbol> symtab = elf.symbols(".symtab");
                if (symtab != null) rawSymbols.addAll(symtab);
            } catch (Exception ignored) {
            }

            for (ElfParser.Symbol s : rawSymbols) {
                if (s == null || s.name == null || s.name.isEmpty() || s.value == 0) continue;
                boolean symThumb = !isArm64 && Elf32DisasmSupport.isThumbAddress(s.value);
                long symAddr = Elf32DisasmSupport.normalizeSymbolAddress(s.value, isArm64);
                boolean isFunc = (s.type == 2 || s.type == 10);
                boolean inText = (textSec != null && symAddr >= textSec.addr
                        && symAddr < textSec.addr + textSec.size);
                if (isFunc || inText) {
                    long offset = elf.addrToOffset(symAddr);
                    if (offset >= 0) {
                        Arm64Function f = funcMap.get(symAddr);
                        if (f == null) {
                            f = new Arm64Function();
                            f.vaddr = symAddr;
                            f.fileOffset = offset;
                            f.name = s.name;
                            f.demangledName = CppDemangler.demangle(s.name);
                            f.size = s.size;
                            f.bindName = s.bindName();
                            f.isExported = s.name.startsWith("Java_") || s.name.contains("JNI_")
                                    || "GLOBAL".equals(f.bindName);
                            f.isArm32 = !isArm64;
                            f.isThumb = symThumb;
                            f.hasSymbol = true;
                            funcMap.put(symAddr, f);
                        } else {
                            f.isThumb |= symThumb;
                            f.hasSymbol = true;
                            if (s.size > f.size) f.size = s.size;
                            if (s.name.startsWith("Java_") || !f.name.startsWith("Java_")) {
                                f.name = s.name;
                                f.demangledName = CppDemangler.demangle(s.name);
                            }
                        }
                    }
                }
            }
        }

        ElfParser.ProgramHeader[] phs = elf.segments();
        List<long[]> execSegments = new ArrayList<>();
        if (phs != null) {
            for (ElfParser.ProgramHeader ph : phs) {
                if (ph.type == 1 && (ph.flags & 1) != 0 && ph.filesz > 0) {
                    execSegments.add(new long[]{ph.offset, ph.vaddr, ph.filesz});
                }
            }
        }
        if (execSegments.isEmpty() && textSec != null && textSec.size > 0 && textSec.offset >= 0) {
            execSegments.add(new long[]{textSec.offset, textSec.addr, textSec.size});
        }

        if (!usedEhFrame && Elf32DisasmSupport.isSupportedElf(elf.is64, elf.machine)
                && !execSegments.isEmpty()) {
            if (!isArm64) {
                discoverArm32Functions(raf, elf, execSegments, funcMap);
            } else {
                discoverArm64Functions(raf, elf, execSegments, funcMap);
            }
        }

        long entryAddr = Elf32DisasmSupport.normalizeSymbolAddress(elf.entry, isArm64);
        boolean entryThumb = !isArm64 && Elf32DisasmSupport.isThumbAddress(elf.entry);
        if (entryAddr > 0 && !funcMap.containsKey(entryAddr)) {
            long entryOffset = elf.addrToOffset(entryAddr);
            if (entryOffset >= 0) {
                Arm64Function entryFunc = new Arm64Function();
                entryFunc.vaddr = entryAddr;
                entryFunc.fileOffset = entryOffset;
                entryFunc.name = "_start";
                entryFunc.demangledName = "_start";
                entryFunc.bindName = "GLOBAL";
                entryFunc.isExported = true;
                entryFunc.isArm32 = !isArm64;
                entryFunc.isThumb = entryThumb;
                entryFunc.hasSymbol = false;
                funcMap.put(entryAddr, entryFunc);
            }
        }

        List<Arm64Function> list = new ArrayList<>(funcMap.values());
        for (int i = 0; i < list.size(); i++) {
            Arm64Function f = list.get(i);
            if (f.size <= 0) {
                if (i + 1 < list.size()) {
                    long nextAddr = list.get(i + 1).vaddr;
                    f.size = Math.min(65536, Math.max(16, nextAddr - f.vaddr));
                } else if (textSec != null) {
                    f.size = Math.min(65536,
                            Math.max(16, (textSec.addr + textSec.size) - f.vaddr));
                } else {
                    f.size = 128;
                }
            }
        }

        if (list.isEmpty() && textSec != null && textSec.size > 0) {
            Arm64Function f = new Arm64Function();
            f.name = ".text (Code Section)";
            f.demangledName = f.name;
            f.vaddr = textSec.addr;
            f.fileOffset = textSec.offset;
            f.size = textSec.size;
            f.bindName = "SECTION";
            f.isExported = true;
            f.isArm32 = !isArm64;
            f.isThumb = !isArm64 && Elf32DisasmSupport.isThumbAddress(elf.entry);
            f.hasSymbol = false;
            list.add(f);
        }
        return list;
    }

    /**
     * Discovers native ARM64 functions from .eh_frame_hdr FDE starts and PLT
     * stubs. The symbol table only provides names for functions with a
     * matching FDE start. The method returns false when a usable .eh_frame_hdr
     * table is absent, so the caller falls back to heuristic discovery.
     */
    private static boolean discoverArm64EhFrame(ElfParser elf,
                                                Map<Long, Arm64Function> funcMap) {
        ElfParser.Section hdr;
        try {
            hdr = elf.section(".eh_frame_hdr");
        } catch (IOException e) {
            return false;
        }
        if (hdr == null || hdr.size < 8 || hdr.size > 16L * 1024 * 1024) return false;

        long[] starts;
        Map<Long, Long> ranges = new TreeMap<>();
        try {
            byte[] hb = elf.readBytes(hdr.offset, (int) hdr.size);
            if (hb.length < 8 || (hb[0] & 0xFF) != 1) return false;
            int ehPtrEnc = hb[1] & 0xFF;
            int countEnc = hb[2] & 0xFF;
            int tableEnc = hb[3] & 0xFF;
            Cursor c = new Cursor(hb, 4);
            decodeEncoded(c, ehPtrEnc, hdr.addr, hdr.addr + c.pos);
            long fdeCount = decodeEncoded(c, countEnc, hdr.addr, hdr.addr + c.pos);
            if (fdeCount <= 0 || fdeCount > 2_000_000L) return false;
            starts = new long[(int) fdeCount];
            for (int i = 0; i < starts.length; i++) {
                long loc = decodeEncoded(c, tableEnc, hdr.addr, hdr.addr + c.pos);
                decodeEncoded(c, tableEnc, hdr.addr, hdr.addr + c.pos);
                starts[i] = loc;
            }
        } catch (RuntimeException | IOException e) {
            return false;
        }

        try {
            parseEhFrameRanges(elf, hdr.addr, ranges);
        } catch (RuntimeException | IOException ignored) {
        }

        Map<Long, ElfParser.Symbol> symByAddr = new TreeMap<>();
        try {
            List<ElfParser.Symbol> dynsym = elf.symbols(".dynsym");
            if (dynsym != null) {
                for (ElfParser.Symbol s : dynsym) {
                    if (s == null || s.value == 0 || s.name == null || s.name.isEmpty()) continue;
                    if ((s.type != 2 && s.type != 10) || s.shndx == 0) continue;
                    ElfParser.Symbol prev = symByAddr.get(s.value);
                    if (prev == null || s.name.startsWith("Java_") || !prev.name.startsWith("Java_")) {
                        symByAddr.put(s.value, s);
                    }
                }
            }
        } catch (IOException ignored) {
        }

        boolean added = false;
        for (long start : starts) {
            if (start == 0 || funcMap.containsKey(start)) continue;
            long offset;
            try {
                offset = elf.addrToOffset(start);
            } catch (IOException e) {
                offset = -1;
            }
            if (offset < 0) continue;
            Arm64Function f = new Arm64Function();
            f.vaddr = start;
            f.fileOffset = offset;
            Long range = ranges.get(start);
            f.size = range != null ? range : 0L;
            ElfParser.Symbol sym = symByAddr.get(start);
            if (sym != null) {
                f.name = sym.name;
                f.demangledName = CppDemangler.demangle(sym.name);
                f.bindName = sym.bindName();
                f.isExported = sym.name.startsWith("Java_") || sym.name.contains("JNI_")
                        || "GLOBAL".equals(f.bindName);
                f.hasSymbol = true;
                if (f.size <= 0) f.size = sym.size;
            } else {
                f.name = "sub_" + Long.toHexString(start);
                f.demangledName = f.name;
                f.bindName = "LOCAL";
                f.isExported = false;
                f.hasSymbol = false;
            }
            f.isArm32 = false;
            f.isThumb = false;
            f.isPltStub = false;
            funcMap.put(start, f);
            added = true;
        }

        try {
            addPltStubs(elf, funcMap);
        } catch (IOException ignored) {
        }
        return added;
    }

    private static void parseEhFrameRanges(ElfParser elf, long datarelBase,
                                           Map<Long, Long> ranges) throws IOException {
        ElfParser.Section eh = elf.section(".eh_frame");
        if (eh == null || eh.size <= 0 || eh.size > 64L * 1024 * 1024) return;
        byte[] data = elf.readBytes(eh.offset, (int) eh.size);
        Map<Integer, CieInfo> cies = new TreeMap<>();
        Cursor c = new Cursor(data, 0);
        while (c.pos + 4 <= data.length) {
            int recStart = c.pos;
            long len = c.u32();
            if (len == 0) break;
            if (len == 0xFFFFFFFFL) len = c.u64();
            if (len < 4) break;
            long recEndLong = (long) c.pos + len;
            if (recEndLong > data.length) break;
            int recEnd = (int) recEndLong;
            int idPos = c.pos;
            long cieId = c.u32();
            if (cieId == 0) {
                int version = c.u8();
                String aug = c.cstring();
                c.uleb();
                c.sleb();
                if (version == 1) c.u8();
                else c.uleb();
                int fdeEnc = 0x00;
                boolean hasZ = aug.startsWith("z");
                if (hasZ) {
                    long augLen = c.uleb();
                    long augEndLong = (long) c.pos + augLen;
                    if (augEndLong > recEnd) break;
                    int augEnd = (int) augEndLong;
                    for (int i = 1; i < aug.length() && c.pos < augEnd; i++) {
                        char ch = aug.charAt(i);
                        if (ch == 'L') {
                            c.u8();
                        } else if (ch == 'R') {
                            fdeEnc = c.u8();
                        } else if (ch == 'P') {
                            int enc = c.u8();
                            decodeEncoded(c, enc, datarelBase, eh.addr + c.pos);
                        } else if (ch != 'S') {
                            break;
                        }
                    }
                    c.pos = augEnd;
                }
                CieInfo info = new CieInfo();
                info.fdeEncoding = fdeEnc;
                info.hasZ = hasZ;
                cies.put(recStart, info);
            } else {
                int cieStart = idPos - (int) cieId;
                CieInfo info = cies.get(cieStart);
                if (info != null) {
                    long start = decodeEncoded(c, info.fdeEncoding, datarelBase,
                            eh.addr + c.pos);
                    long range = decodeEncoded(c, info.fdeEncoding & 0x0f, 0, 0);
                    if (info.hasZ) {
                        long augLen = c.uleb();
                        long augEnd = (long) c.pos + augLen;
                        if (augEnd <= recEnd) c.pos = (int) augEnd;
                    }
                    if (start != 0 && range > 0) ranges.put(start, range);
                }
            }
            c.pos = recEnd;
        }
    }

    private static void addPltStubs(ElfParser elf, Map<Long, Arm64Function> funcMap)
            throws IOException {
        ElfParser.Section rela = elf.section(".rela.plt");
        ElfParser.Section plt = elf.section(".plt");
        if (rela == null || plt == null || plt.size <= 0x20 || rela.size < 24) return;
        long stubCount = Math.min(rela.size / 24, (plt.size - 0x20) / 16);
        if (stubCount <= 0) return;
        byte[] rb = elf.readBytes(rela.offset,
                (int) Math.min(stubCount * 24, 16L * 1024 * 1024));
        int available = rb.length / 24;
        int limit = (int) Math.min(stubCount, available);
        List<ElfParser.Symbol> dynsym = elf.symbols(".dynsym");
        for (int i = 0; i < limit; i++) {
            long rInfo = readLe64(rb, i * 24 + 8);
            long symIndex = rInfo >>> 32;
            String symName = "";
            if (symIndex > 0 && symIndex < dynsym.size()) {
                ElfParser.Symbol sym = dynsym.get((int) symIndex);
                if (sym != null && sym.name != null) symName = sym.name;
            }
            long va = plt.addr + 0x20 + (long) i * 16;
            long off = elf.addrToOffset(va);
            if (off < 0 || funcMap.containsKey(va)) continue;
            Arm64Function f = new Arm64Function();
            f.vaddr = va;
            f.fileOffset = off;
            f.size = 16;
            String stubName = (symName.isEmpty()
                    ? "sub_" + Long.toHexString(va) : symName) + "@plt";
            f.name = stubName;
            f.demangledName = stubName;
            f.bindName = "PLT";
            f.isExported = false;
            f.isArm32 = false;
            f.isThumb = false;
            f.hasSymbol = false;
            f.isPltStub = true;
            funcMap.put(va, f);
        }
    }

    private static long decodeEncoded(Cursor c, int enc, long datarelBase,
                                      long pcrelFieldVaddr) {
        int fmt = enc & 0x0F;
        int app = enc & 0x70;
        long value;
        switch (fmt) {
            case 0x00:
                value = c.u64();
                break;
            case 0x01:
                value = c.uleb();
                break;
            case 0x02:
                value = c.u16();
                break;
            case 0x03:
                value = c.u32();
                break;
            case 0x04:
                value = c.u64();
                break;
            case 0x09:
                value = c.sleb();
                break;
            case 0x0A:
                value = c.s16();
                break;
            case 0x0B:
                value = c.s32();
                break;
            case 0x0C:
                value = c.s64();
                break;
            default:
                throw new IllegalArgumentException("Unsupported EH pointer encoding: " + enc);
        }
        if (app == 0x10) value += pcrelFieldVaddr;
        else if (app == 0x30) value += datarelBase;
        return value;
    }

    private static final class CieInfo {
        int fdeEncoding;
        boolean hasZ;
    }

    private static final class Cursor {
        final byte[] data;
        int pos;

        Cursor(byte[] data, int pos) {
            this.data = data;
            this.pos = pos;
        }

        private void require(int n) {
            if (pos < 0 || n < 0 || pos + n > data.length) {
                throw new IndexOutOfBoundsException("EH data overflow");
            }
        }

        int u8() {
            require(1);
            return data[pos++] & 0xFF;
        }

        int s8() {
            require(1);
            return data[pos++];
        }

        int u16() {
            require(2);
            int v = (data[pos] & 0xFF) | ((data[pos + 1] & 0xFF) << 8);
            pos += 2;
            return v;
        }

        int s16() {
            require(2);
            int v = (data[pos] & 0xFF) | (data[pos + 1] << 8);
            pos += 2;
            return (short) v;
        }

        long u32() {
            require(4);
            long v = (data[pos] & 0xFFL)
                    | ((data[pos + 1] & 0xFFL) << 8)
                    | ((data[pos + 2] & 0xFFL) << 16)
                    | ((data[pos + 3] & 0xFFL) << 24);
            pos += 4;
            return v;
        }

        int s32() {
            return (int) u32();
        }

        long u64() {
            require(8);
            long v = 0;
            for (int i = 0; i < 8; i++) {
                v |= (data[pos + i] & 0xFFL) << (8 * i);
            }
            pos += 8;
            return v;
        }

        long s64() {
            return u64();
        }

        long uleb() {
            long result = 0;
            int shift = 0;
            while (true) {
                int b = u8();
                result |= (long) (b & 0x7F) << shift;
                if ((b & 0x80) == 0) return result;
                shift += 7;
                if (shift > 63) throw new IllegalArgumentException("ULEB128 overflow");
            }
        }

        long sleb() {
            long result = 0;
            int shift = 0;
            int b;
            do {
                b = u8();
                result |= (long) (b & 0x7F) << shift;
                shift += 7;
                if (shift > 63) throw new IllegalArgumentException("SLEB128 overflow");
            } while ((b & 0x80) != 0);
            if (shift < 64 && (b & 0x40) != 0) {
                result |= (-1L) << shift;
            }
            return result;
        }

        String cstring() {
            int start = pos;
            while (pos < data.length && data[pos] != 0) pos++;
            if (pos >= data.length) throw new IndexOutOfBoundsException("EH string overflow");
            String s = new String(data, start, pos - start, StandardCharsets.US_ASCII);
            pos++;
            return s;
        }
    }

    private static long readLe64(byte[] data, int pos) {
        long v = 0;
        for (int i = 0; i < 8; i++) {
            v |= (data[pos + i] & 0xFFL) << (8 * i);
        }
        return v;
    }

    private static void discoverArm64Functions(RandomAccessFile raf, ElfParser elf,
                                                List<long[]> execSegments,
                                                Map<Long, Arm64Function> funcMap) throws IOException {
        byte[] chunk = new byte[262144];

        // Pass 1: collect internal branch targets (B.cond, CBZ/CBNZ, TBZ/TBNZ).
        Set<Long> branchTargets = new HashSet<>();
        for (long[] seg : execSegments) {
            long segOff = seg[0];
            long segVaddr = seg[1];
            long segLen = seg[2];
            long cur = 0;
            while (cur + 4 <= segLen) {
                int toRead = (int) Math.min(chunk.length, (segLen - cur) & (~3));
                raf.seek(segOff + cur);
                int read = raf.read(chunk, 0, toRead);
                if (read < 4) break;
                for (int i = 0; i + 3 < read; i += 4) {
                    int insn = readLe32(chunk, i);
                    long curVaddr = segVaddr + cur + i;
                    if (((-16777200) & insn) == 1409286144 || (2113929216 & insn) == 872415232) {
                        int imm = signExtend((insn >>> 5) & 524287, 19) << 2;
                        branchTargets.add(curVaddr + imm);
                    } else if ((2113929216 & insn) == 905969664) {
                        int imm = signExtend((insn >>> 5) & 16383, 14) << 2;
                        branchTargets.add(curVaddr + imm);
                    }
                }
                cur += read;
            }
        }

        // Pass 2: collect BL targets and prologue/epilogue boundaries.
        for (long[] seg : execSegments) {
            long segOff = seg[0];
            long segVaddr = seg[1];
            long segLen = seg[2];
            boolean wasEpi = false;
            boolean sawArm32Prologue = false;
            long cur = 0;
            while (cur + 4 <= segLen) {
                int toRead = (int) Math.min(chunk.length, (segLen - cur) & (~3));
                raf.seek(segOff + cur);
                int read = raf.read(chunk, 0, toRead);
                if (read < 4) break;
                for (int i = 0; i + 3 < read; i += 4) {
                    int insn = readLe32(chunk, i);
                    long curInsnOff = segOff + cur + i;
                    long curVaddr = segVaddr + cur + i;
                    boolean isEpi = isArm64Epilogue(insn);
                    boolean newEpiBoundary = isEpi && !wasEpi;
                    boolean isPadding = (insn == 0 || insn == -721215457);
                    boolean startBoundary = (newEpiBoundary || !sawArm32Prologue || isPadding
                            || !isArm64Prologue(insn)) ? newEpiBoundary : true;
                    if (!isPadding) {
                        sawArm32Prologue = ((insn & -993) == -698417152
                                || (insn & -2097121) == -736100352);
                    }

                    if (((-67108864) & insn) == -1811939328) {
                        int imm26 = signExtend(insn & 67108863, 26) << 2;
                        long targetVaddr = curVaddr + imm26;
                        for (long[] s : execSegments) {
                            if (targetVaddr >= s[1] && targetVaddr < s[1] + s[2]
                                    && (targetVaddr & 3) == 0) {
                                if (!funcMap.containsKey(targetVaddr)) {
                                    long targetOffset = elf.addrToOffset(targetVaddr);
                                    if (targetOffset >= 0) {
                                        funcMap.put(targetVaddr,
                                                heuristicFunction(targetVaddr, targetOffset, false));
                                    }
                                }
                                break;
                            }
                        }
                    }

                    if (startBoundary && !branchTargets.contains(curVaddr)) {
                        if (!funcMap.containsKey(curVaddr)) {
                            funcMap.put(curVaddr,
                                    heuristicFunction(curVaddr, curInsnOff, false));
                        }
                    }

                    wasEpi = isEpi;
                }
                cur += read;
            }
        }
    }

    private static void discoverArm32Functions(RandomAccessFile raf, ElfParser elf,
                                                List<long[]> execSegments,
                                                Map<Long, Arm64Function> funcMap) throws IOException {
        ElfParser.Section pltSec = elf.section(".plt");
        long pltStart = pltSec != null ? pltSec.addr : -1L;
        long pltEnd = pltSec != null ? pltSec.addr + pltSec.size : -1L;
        byte[] chunk = new byte[262144];

        for (long[] seg : execSegments) {
            long segOff = seg[0];
            long segVaddr = seg[1];
            long segLen = seg[2];
            long cur = 0;
            boolean wasArmEpi = true;
            boolean wasThumbEpi = true;

            while (cur + 2 <= segLen) {
                int toRead = (int) Math.min(chunk.length, segLen - cur);
                raf.seek(segOff + cur);
                int read = raf.read(chunk, 0, toRead);
                if (read < 2) break;

                for (int i = 0; i + 3 < read; i += 4) {
                    int insn = Elf32DisasmSupport.readLe32(chunk, i);
                    long curVaddr = segVaddr + cur + i;
                    long curInsnOff = segOff + cur + i;

                    long encodedTarget = Elf32DisasmSupport.decodeArm32BlTarget(curVaddr, insn);
                    if (encodedTarget >= 0) {
                        boolean targetThumb = (encodedTarget & 1L) != 0L;
                        registerHeuristicArm32Function(elf, execSegments, funcMap,
                                encodedTarget & ~1L, targetThumb);
                    }
                    if (wasArmEpi && Elf32DisasmSupport.isArm32Prologue(insn)
                            && !funcMap.containsKey(curVaddr)) {
                        addHeuristicArm32Function(funcMap, curVaddr, curInsnOff, false);
                    }
                    wasArmEpi = Elf32DisasmSupport.isArm32Epilogue(insn)
                            || insn == 0 || insn == 0xE1A00000 || insn == 0xE320F000;
                }

                for (int i = 0; i + 1 < read; i += 2) {
                    long curVaddr = segVaddr + cur + i;
                    long curInsnOff = segOff + cur + i;
                    if (pltStart >= 0 && curVaddr >= pltStart && curVaddr < pltEnd) continue;

                    int hw1 = Elf32DisasmSupport.readLe16(chunk, i);
                    int hw2 = (i + 3 < read) ? Elf32DisasmSupport.readLe16(chunk, i + 2) : 0;

                    if (i + 3 < read && Arm32DisasmDecoder.isThumb32Prefix(hw1)) {
                        long encodedTarget = Elf32DisasmSupport.decodeThumbBlTarget(curVaddr, hw1, hw2);
                        if (encodedTarget >= 0) {
                            boolean targetThumb = (encodedTarget & 1L) != 0L;
                            registerHeuristicArm32Function(elf, execSegments, funcMap,
                                    encodedTarget & ~1L, targetThumb);
                        }
                        if (Elf32DisasmSupport.isThumb32Prologue(hw1, hw2)
                                && !funcMap.containsKey(curVaddr)) {
                            addHeuristicArm32Function(funcMap, curVaddr, curInsnOff, true);
                        }
                        wasThumbEpi = (hw1 == 0xE8BD && (hw2 & 0x8000) != 0)
                                || (hw1 == 0xF3AF && hw2 == 0x8000);
                    } else {
                        if (wasThumbEpi && Elf32DisasmSupport.isThumb16Prologue(hw1)
                                && !funcMap.containsKey(curVaddr)) {
                            addHeuristicArm32Function(funcMap, curVaddr, curInsnOff, true);
                        }
                        wasThumbEpi = Elf32DisasmSupport.isThumb16Epilogue(hw1)
                                || hw1 == 0 || hw1 == 0xBF00;
                    }
                }
                cur += read;
            }
        }
    }

    private static void registerHeuristicArm32Function(ElfParser elf, List<long[]> execSegments,
                                                        Map<Long, Arm64Function> funcMap,
                                                        long targetVaddr, boolean isThumbTarget) {
        long alignMask = isThumbTarget ? 1L : 3L;
        if ((targetVaddr & alignMask) != 0 || funcMap.containsKey(targetVaddr)) return;
        for (long[] s : execSegments) {
            if (targetVaddr >= s[1] && targetVaddr < s[1] + s[2]) {
                try {
                    long targetOffset = elf.addrToOffset(targetVaddr);
                    if (targetOffset >= 0) {
                        addHeuristicArm32Function(funcMap, targetVaddr, targetOffset, isThumbTarget);
                    }
                } catch (IOException ignored) {
                }
                break;
            }
        }
    }

    private static void addHeuristicArm32Function(Map<Long, Arm64Function> funcMap,
                                                   long vaddr, long fileOffset, boolean isThumbTarget) {
        if (funcMap.containsKey(vaddr)) return;
        Arm64Function f = heuristicFunction(vaddr, fileOffset, true);
        f.isThumb = isThumbTarget;
        funcMap.put(vaddr, f);
    }

    private static Arm64Function heuristicFunction(long vaddr, long fileOffset, boolean isArm32) {
        Arm64Function f = new Arm64Function();
        f.vaddr = vaddr;
        f.fileOffset = fileOffset;
        f.name = String.format(Locale.ROOT, "Fun_%X", vaddr);
        f.demangledName = f.name;
        f.bindName = "LOCAL";
        f.isExported = false;
        f.isArm32 = isArm32;
        f.hasSymbol = false;
        return f;
    }

    /** Finds a function with an exact start address. The list must be sorted by vaddr. */
    public static Arm64Function findExact(List<Arm64Function> functions, long va) {
        int lo = 0;
        int hi = functions.size() - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            Arm64Function f = functions.get(mid);
            if (f.vaddr == va) return f;
            if (f.vaddr < va) lo = mid + 1;
            else hi = mid - 1;
        }
        return null;
    }

    /**
     * Finds the function that contains the address. Falls back to the nearest
     * function start when no range contains the address. The list must be sorted.
     */
    public static Arm64Function findForAddress(List<Arm64Function> functions, long va) {
        if (functions == null || functions.isEmpty()) return null;
        Arm64Function exact = findExact(functions, va);
        if (exact != null) return exact;
        Arm64Function containing = findContaining(functions, va);
        if (containing != null) return containing;
        Arm64Function nearest = null;
        long best = Long.MAX_VALUE;
        for (Arm64Function f : functions) {
            long d = Math.abs(va - f.vaddr);
            if (d < best) {
                best = d;
                nearest = f;
            }
        }
        return nearest;
    }

    /** Finds a function that contains the address. The list must be sorted by vaddr. */
    public static Arm64Function findContaining(List<Arm64Function> functions, long va) {
        Arm64Function exact = findExact(functions, va);
        if (exact != null) return exact;
        int lo = 0;
        int hi = functions.size() - 1;
        int floor = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            Arm64Function f = functions.get(mid);
            if (f.vaddr <= va) {
                floor = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        if (floor >= 0) {
            Arm64Function f = functions.get(floor);
            if (va >= f.vaddr && va < f.vaddr + Math.max(1L, f.size)) return f;
        }
        return null;
    }

    private static int readLe32(byte[] chunk, int i) {
        return (chunk[i] & 0xFF) | ((chunk[i + 1] & 0xFF) << 8)
                | ((chunk[i + 2] & 0xFF) << 16) | ((chunk[i + 3] & 0xFF) << 24);
    }

    private static int signExtend(int val, int bits) {
        if ((val & (1 << (bits - 1))) != 0) {
            return val | (~((1 << bits) - 1));
        }
        return val;
    }

    private static boolean isArm64Epilogue(int i) {
        if (((-4161537) & i) == -1451197443 || (i & (-8387585)) == -788528129
                || (i & (-8387585)) == -784333825 || (i & (-4193312)) == -1451228192
                || ((-2093088) & i) == -134213664) {
            return true;
        }
        return (((-8388608) & i) == -1476395008 && ((i >>> 23) & 3) == 3)
                || (i & (-4193312)) == 1837106144 || i == -721214657
                || i == -721214369 || i == -721214305;
    }

    private static boolean isArm64Prologue(int i) {
        if (i == 0 || i == -721215457 || (i & (-2097121)) == -736100352
                || (i & (-2097121)) == -738197503 || (i & (-993)) == -698417152
                || ((-67108864) & i) == 335544320 || (i & (-993)) == -702611456) {
            return false;
        }
        return i == -721214657 || (i & (-8388608)) == -1476395008
                || ((-8387585) & i) == -788528129 || ((-2096129) & i) == -1207958530
                || ((-1627389952) & i) == -1879048192 || ((-2031648) & i) == -1442839584
                || (i & (-8388608)) == 1384120320 || (i & (-8388608)) == 310378496
                || (520093696 & i) == 285212672 || (989855744 & i) == 402653184
                || (520093696 & i) == 167772160 || (522190848 & i) == 184549376
                || (i & (-16777216)) == -1862270976
                || (i & (-16777216)) == -788529152;
    }
}

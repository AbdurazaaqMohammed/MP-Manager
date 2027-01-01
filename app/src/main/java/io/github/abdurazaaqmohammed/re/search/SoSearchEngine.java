package io.github.abdurazaaqmohammed.re.search;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.domain.editor.so.SoHexCodec;
import io.github.abdurazaaqmohammed.domain.editor.so.SoNumericRules;
import io.github.abdurazaaqmohammed.nativelib.ElfParser;
import io.github.abdurazaaqmohammed.re.dart.DartObjectPool;

/**
 * Pure-Java search engine for the SO editor Search tab. It scans ELF section
 * bytes for assembly-like text, immediates, text, hex, or integer patterns.
 */
public final class SoSearchEngine {

    public static final int TYPE_ASSEMBLY = 0;
    public static final int TYPE_IMMEDIATE = 1;
    public static final int TYPE_TEXT_BYTES = 2;
    public static final int TYPE_HEX = 3;
    public static final int TYPE_INTEGER = 4;
    public static final int MAX_RESULTS = 1000;
    private static final int MAX_SECTION_BYTES = 16 * 1024 * 1024;

    private SoSearchEngine() {
    }

    public static final class Result {
        public String display;
        public String subtitle;
        public long va;
        public long offset;
        public String section;
        public int type;
    }

    public static List<Result> search(ElfParser elf, String query, int type,
                                      boolean matchOperandsOnly, SoHexCodec hexCodec,
                                      SoNumericRules numericRules,
                                      List<DartObjectPool.DartStringEntry> dartStrings,
                                      String invalidHexMessage) throws Exception {
        switch (type) {
            case TYPE_ASSEMBLY:
                return searchAssembly(elf, query, matchOperandsOnly);
            case TYPE_IMMEDIATE:
                return searchImmediate(elf, query);
            case TYPE_TEXT_BYTES:
                return searchTextBytes(elf, query, hexCodec, dartStrings);
            case TYPE_HEX:
                return searchHex(elf, query, hexCodec, invalidHexMessage);
            case TYPE_INTEGER:
                return searchInteger(elf, query, hexCodec, numericRules);
            default:
                return new ArrayList<>();
        }
    }

    private static List<Result> searchAssembly(ElfParser elf, String query,
                                               boolean matchOperandsOnly) throws Exception {
        List<Result> results = new ArrayList<>();
        String q = query.toLowerCase(Locale.ROOT);
        for (ElfParser.Section sec : elf.sections()) {
            if (sec.name == null) continue;
            if (!sec.name.equals(".text") && !sec.name.equals(".plt")
                    && !sec.name.equals(".plt.sec")) continue;
            byte[] data = readSection(elf, sec);
            if (data == null) continue;
            long secVaddr = sec.addr;
            for (int i = 0; i < data.length - 2; i++) {
                boolean printable = true;
                for (int j = 0; j < 4 && i + j < data.length; j++) {
                    byte b = data[i + j];
                    if (b < 0x20 || b > 0x7E) { printable = false; break; }
                }
                if (!printable) continue;
                int end = i;
                while (end < data.length && end - i < 64) {
                    byte b = data[end];
                    if (b < 0x20 || b > 0x7E) break;
                    end++;
                }
                String candidate = new String(data, i, end - i, StandardCharsets.US_ASCII);
                String lower = candidate.toLowerCase(Locale.ROOT);
                boolean matches;
                if (matchOperandsOnly) {
                    int opIdx = lower.indexOf(' ');
                    if (opIdx < 0) opIdx = lower.indexOf('\t');
                    String operandPart = opIdx >= 0 ? lower.substring(opIdx).trim() : lower;
                    matches = operandPart.contains(q);
                } else {
                    matches = lower.contains(q);
                }
                if (matches) {
                    results.add(result(candidate.trim(), sec, secVaddr, i, TYPE_ASSEMBLY));
                    if (results.size() >= MAX_RESULTS) return results;
                }
                i = end;
            }
        }
        return results;
    }

    private static List<Result> searchImmediate(ElfParser elf, String query) throws Exception {
        List<Result> results = new ArrayList<>();
        String q = query.toLowerCase(Locale.ROOT);
        for (ElfParser.Section sec : elf.sections()) {
            if (sec.name == null || !sec.name.equals(".text")) continue;
            byte[] data = readSection(elf, sec);
            if (data == null) continue;
            long secVaddr = sec.addr;
            for (int i = 0; i < data.length; i++) {
                if (data[i] != '#') continue;
                int end = i + 1;
                while (end < data.length && end - i < 12) {
                    byte b = data[end];
                    if ((b >= '0' && b <= '9') || (b >= 'a' && b <= 'f')
                            || (b >= 'A' && b <= 'F') || b == 'x' || b == 'X'
                            || b == '-') {
                        end++;
                    } else break;
                }
                String imm = new String(data, i + 1, end - i - 1, StandardCharsets.US_ASCII);
                if (imm.toLowerCase(Locale.ROOT).contains(q)) {
                    results.add(result("#" + imm, sec, secVaddr, i, TYPE_IMMEDIATE));
                    if (results.size() >= MAX_RESULTS) return results;
                }
                i = end;
            }
        }
        return results;
    }

    private static List<Result> searchTextBytes(ElfParser elf, String query, SoHexCodec codec,
                                                List<DartObjectPool.DartStringEntry> pool)
            throws Exception {
        List<Result> results = new ArrayList<>();
        byte[] queryBytes = query.getBytes(StandardCharsets.UTF_8);
        if (queryBytes.length == 0) return results;
        if (pool != null && !pool.isEmpty()) {
            String qLower = query.toLowerCase(Locale.ROOT);
            for (int pi = 0; pi < pool.size() && results.size() < MAX_RESULTS; pi++) {
                DartObjectPool.DartStringEntry de = pool.get(pi);
                String ds = de != null ? de.value : null;
                if (ds == null || !ds.toLowerCase(Locale.ROOT).contains(qLower)) continue;
                Result r = new Result();
                r.display = ds.length() > 120 ? ds.substring(0, 120) : ds;
                String srcName = de.isVm ? "dart_vm" : "dart_iso";
                r.subtitle = (de.va >= 0 ? "VA " + formatHex(de.va)
                        : "OFF " + formatHex(de.fileOffset >= 0 ? de.fileOffset : pi))
                        + " · " + srcName
                        + (de.directPoolOffsets.length > 0
                        ? " · pool=" + de.directPoolOffsets.length : "");
                r.va = de.va;
                r.offset = de.fileOffset >= 0 ? de.fileOffset : pi;
                r.section = srcName;
                r.type = TYPE_TEXT_BYTES;
                results.add(r);
            }
        }
        for (ElfParser.Section sec : elf.sections()) {
            if (results.size() >= MAX_RESULTS) break;
            if (sec.name == null || sec.size <= 0) continue;
            byte[] data = readSection(elf, sec);
            if (data == null) continue;
            int idx = 0;
            while ((idx = codec.indexOfBytes(data, queryBytes, idx)) >= 0) {
                int end = Math.min(idx + queryBytes.length + 32, data.length);
                String preview = new String(data, idx, end - idx, StandardCharsets.UTF_8);
                results.add(result(preview.trim(), sec, sec.addr, idx, TYPE_TEXT_BYTES));
                if (results.size() >= MAX_RESULTS) break;
                idx += 1;
            }
        }
        return results;
    }

    private static List<Result> searchHex(ElfParser elf, String query, SoHexCodec codec,
                                          String invalidHexMessage) throws Exception {
        List<Result> results = new ArrayList<>();
        byte[] pattern;
        try {
            pattern = codec.parseHexBytes(query);
        } catch (IllegalArgumentException e) {
            throw new Exception(invalidHexMessage, e);
        }
        for (ElfParser.Section sec : elf.sections()) {
            if (sec.name == null || sec.size <= 0) continue;
            byte[] data = readSection(elf, sec);
            if (data == null) continue;
            int idx = 0;
            while ((idx = codec.indexOfBytes(data, pattern, idx)) >= 0) {
                int end = Math.min(idx + pattern.length, data.length);
                StringBuilder sb = new StringBuilder();
                for (int j = idx; j < end; j++) {
                    sb.append(String.format(Locale.US, "%02X ", data[j] & 0xFF));
                }
                results.add(result(sb.toString().trim(), sec, sec.addr, idx, TYPE_HEX));
                if (results.size() >= MAX_RESULTS) return results;
                idx += 1;
            }
        }
        return results;
    }

    private static List<Result> searchInteger(ElfParser elf, String query, SoHexCodec codec,
                                              SoNumericRules rules) throws Exception {
        List<Result> results = new ArrayList<>();
        long value;
        try {
            value = rules.parseIntegerInRange(query, Long.MIN_VALUE, Long.MAX_VALUE);
        } catch (IllegalArgumentException e) {
            throw new Exception("Invalid integer: " + query);
        }
        int width = rules.integerByteWidth(value);
        byte[] pattern = rules.toLittleEndianBytes(value, width);
        for (ElfParser.Section sec : elf.sections()) {
            if (sec.name == null || sec.size <= 0) continue;
            byte[] data = readSection(elf, sec);
            if (data == null) continue;
            int idx = 0;
            while ((idx = codec.indexOfBytes(data, pattern, idx)) >= 0) {
                int end = Math.min(idx + width, data.length);
                StringBuilder sb = new StringBuilder();
                for (int j = idx; j < end; j++) {
                    sb.append(String.format(Locale.US, "%02X ", data[j] & 0xFF));
                }
                results.add(result(sb.toString().trim() + " (" + value + ")",
                        sec, sec.addr, idx, TYPE_INTEGER));
                if (results.size() >= MAX_RESULTS) return results;
                idx += 1;
            }
        }
        return results;
    }

    private static byte[] readSection(ElfParser elf, ElfParser.Section sec) throws Exception {
        byte[] data = elf.readBytes(sec.offset, (int) Math.min(sec.size, MAX_SECTION_BYTES));
        return data == null || data.length == 0 ? null : data;
    }

    private static Result result(String display, ElfParser.Section sec, long secVaddr,
                                 int idx, int type) {
        Result r = new Result();
        r.display = display;
        r.subtitle = "VA " + formatHex(secVaddr != 0 ? secVaddr + idx : 0) + " · " + sec.name;
        r.va = secVaddr != 0 ? secVaddr + idx : -1;
        r.offset = sec.offset + idx;
        r.section = sec.name;
        r.type = type;
        return r;
    }

    private static String formatHex(long v) {
        return String.format(Locale.US, "%08X", v & 0xFFFFFFFFL);
    }
}

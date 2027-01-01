package io.github.abdurazaaqmohammed.ui.viewer.elf;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsEditor;
import io.github.abdurazaaqmohammed.nativelib.ElfParser;
import io.github.abdurazaaqmohammed.re.api.DartObjectPool;

/**
 * Byte-pattern and text scanners for the SOEditor Search tab.
 * Extracted from SOEditorActivity. W-13 pass 1.
 */
final class SOEditorSearchScan {

    private SOEditorSearchScan() {
    }

    static final int SEARCH_TYPE_ASSEMBLY = 0;
    static final int SEARCH_TYPE_IMMEDIATE = 1;
    static final int SEARCH_TYPE_TEXT_BYTES = 2;
    static final int SEARCH_TYPE_HEX = 3;
    static final int SEARCH_TYPE_INTEGER = 4;

    static final int SEARCH_MAX_RESULTS = 1000;

    static List<SearchResult> searchAssembly(SOEditorActivity activity, ElfParser localElf, String query, boolean matchOperandsOnly) throws Exception {
        List<SearchResult> results = new ArrayList<>();
        String q = query.toLowerCase(Locale.ROOT);
        ElfParser.Section[] sections = localElf.sections();
        for (ElfParser.Section sec : sections) {
            if (sec.name == null) continue;
            if (!sec.name.equals(".text") && !sec.name.equals(".plt")
                    && !sec.name.equals(".plt.sec")) continue;
            byte[] data = localElf.readBytes(sec.offset, (int) Math.min(sec.size, 16 * 1024 * 1024));
            if (data == null || data.length == 0) continue;

            // Simple linear scan for ASCII-printable instruction-like sequences
            // This is a best-effort disassembly-independent search
            long secVaddr = sec.addr;
            for (int i = 0; i < data.length - 2; i++) {
                // Look for printable ASCII sequences that could be disassembly text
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
                String candidate = new String(data, i, end - i,
                        java.nio.charset.StandardCharsets.US_ASCII);
                String lower = candidate.toLowerCase(Locale.ROOT);
                boolean matches;
                if (matchOperandsOnly) {
                    // Match against operand portion (after first space/tab/comma)
                    int opIdx = lower.indexOf(' ');
                    if (opIdx < 0) opIdx = lower.indexOf('\t');
                    String operandPart = opIdx >= 0 ? lower.substring(opIdx).trim() : lower;
                    matches = operandPart.contains(q);
                } else {
                    matches = lower.contains(q);
                }
                if (matches) {
                    SearchResult r = new SearchResult();
                    r.display = candidate.trim();
                    r.subtitle = "VA " + activity.formatHex(secVaddr != 0 ? secVaddr + i : 0)
                            + " · " + sec.name;
                    r.va = secVaddr != 0 ? secVaddr + i : -1;
                    r.offset = sec.offset + i;
                    r.section = sec.name;
                    r.type = SEARCH_TYPE_ASSEMBLY;
                    results.add(r);
                    if (results.size() >= SEARCH_MAX_RESULTS) return results;
                }
                i = end;
            }
        }
        return results;
    }

    static List<SearchResult> searchImmediate(SOEditorActivity activity, ElfParser localElf, String query) throws Exception {
        List<SearchResult> results = new ArrayList<>();
        String q = query.toLowerCase(Locale.ROOT);
        ElfParser.Section[] sections = localElf.sections();
        for (ElfParser.Section sec : sections) {
            if (sec.name == null) continue;
            if (!sec.name.equals(".text")) continue;
            byte[] data = localElf.readBytes(sec.offset, (int) Math.min(sec.size, 16 * 1024 * 1024));
            if (data == null || data.length == 0) continue;

            long secVaddr = sec.addr;
            for (int i = 0; i < data.length; i++) {
                // Scan for #imm patterns in disassembly-like bytes (best effort)
                // Look for hex immediate patterns like #0x10 or #16
                // This is a simplified byte-level scan for common immediate encodings
                if (data[i] == '#') {
                    int end = i + 1;
                    while (end < data.length && end - i < 12) {
                        byte b = data[end];
                        if ((b >= '0' && b <= '9') || (b >= 'a' && b <= 'f')
                                || (b >= 'A' && b <= 'F') || b == 'x' || b == 'X'
                                || b == '-') {
                            end++;
                        } else break;
                    }
                    String imm = new String(data, i + 1, end - i - 1,
                            java.nio.charset.StandardCharsets.US_ASCII);
                    if (imm.toLowerCase(Locale.ROOT).contains(q)) {
                        SearchResult r = new SearchResult();
                        r.display = "#" + imm;
                        r.subtitle = "VA " + activity.formatHex(secVaddr != 0 ? secVaddr + i : 0)
                                + " · " + sec.name;
                        r.va = secVaddr != 0 ? secVaddr + i : -1;
                        r.offset = sec.offset + i;
                        r.section = sec.name;
                        r.type = SEARCH_TYPE_IMMEDIATE;
                        results.add(r);
                        if (results.size() >= SEARCH_MAX_RESULTS) return results;
                    }
                    i = end;
                }
            }
        }
        return results;
    }

    static List<SearchResult> searchTextBytes(SOEditorActivity activity, ElfParser localElf, String query) throws Exception {
        List<SearchResult> results = new ArrayList<>();
        byte[] queryBytes = query.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (queryBytes.length == 0) return results;

        // Include cached Dart snapshot strings (isolate + VM + pool metadata) first when searching text.
        List<DartObjectPool.DartStringEntry> pool = activity.cachedDartStrings;
        if (pool != null && !pool.isEmpty()) {
            String qLower = query.toLowerCase(Locale.ROOT);
            for (int pi = 0; pi < pool.size() && results.size() < SEARCH_MAX_RESULTS; pi++) {
                DartObjectPool.DartStringEntry de = pool.get(pi);
                String ds = de != null ? de.value : null;
                if (ds != null && ds.toLowerCase(Locale.ROOT).contains(qLower)) {
                    SearchResult r = new SearchResult();
                    r.display = ds.length() > 120 ? ds.substring(0, 120) : ds;
                    String srcName = de.isVm ? "dart_vm" : "dart_iso";
                    r.subtitle = (de.va >= 0 ? "VA " + activity.formatHex(de.va) : "OFF " + activity.formatHex(de.fileOffset >= 0 ? de.fileOffset : pi))
                            + " · " + srcName + (de.directPoolOffsets.length > 0 ? " · pool=" + de.directPoolOffsets.length : "");
                    r.va = de.va;
                    r.offset = de.fileOffset >= 0 ? de.fileOffset : pi;
                    r.section = srcName;
                    r.type = SEARCH_TYPE_TEXT_BYTES;
                    results.add(r);
                }
            }
        }

        ElfParser.Section[] sections = localElf.sections();
        for (ElfParser.Section sec : sections) {
            if (results.size() >= SEARCH_MAX_RESULTS) break;
            if (sec.name == null || sec.size <= 0) continue;
            byte[] data = localElf.readBytes(sec.offset, (int) Math.min(sec.size, 16 * 1024 * 1024));
            if (data == null || data.length == 0) continue;

            long secVaddr = sec.addr;
            int idx = 0;
            while ((idx = UiPortsEditor.soHexCodec().indexOfBytes(data, queryBytes, idx)) >= 0) {
                int end = Math.min(idx + queryBytes.length + 32, data.length);
                String preview = new String(data, idx, end - idx,
                        java.nio.charset.StandardCharsets.UTF_8);
                SearchResult r = new SearchResult();
                r.display = preview.trim();
                r.subtitle = "VA " + activity.formatHex(secVaddr != 0 ? secVaddr + idx : 0)
                        + " · " + sec.name;
                r.va = secVaddr != 0 ? secVaddr + idx : -1;
                r.offset = sec.offset + idx;
                r.section = sec.name;
                r.type = SEARCH_TYPE_TEXT_BYTES;
                results.add(r);
                if (results.size() >= SEARCH_MAX_RESULTS) break;
                idx += 1;
            }
        }
        return results;
    }

    static List<SearchResult> searchHex(SOEditorActivity activity, ElfParser localElf, String query) throws Exception {
        byte[] pattern;
        try {
            pattern = UiPortsEditor.soHexCodec().parseHexBytes(query);
        } catch (IllegalArgumentException e) {
            throw new Exception(activity.getString(R.string.so_editor_search_invalid_hex), e);
        }
        return searchPatternCore(activity, localElf, pattern, pattern.length, "", SEARCH_TYPE_HEX);
    }

    static List<SearchResult> searchInteger(SOEditorActivity activity, ElfParser localElf, String query) throws Exception {
        long value;
        try {
            value = UiPortsEditor.soNumericRules().parseIntegerInRange(query, Long.MIN_VALUE, Long.MAX_VALUE);
        } catch (IllegalArgumentException e) {
            throw new Exception("Invalid integer: " + query);
        }

        int width = UiPortsEditor.soNumericRules().integerByteWidth(value);
        byte[] pattern = UiPortsEditor.soNumericRules().toLittleEndianBytes(value, width);
        return searchPatternCore(activity, localElf, pattern, width, " (" + value + ")", SEARCH_TYPE_INTEGER);
    }

    static List<SearchResult> searchPatternCore(SOEditorActivity activity, ElfParser parser, byte[] pattern, int matchWidth, String displaySuffix, int type) throws Exception {
        List<SearchResult> results = new ArrayList<>();
        ElfParser.Section[] sections = parser.sections();
        for (ElfParser.Section sec : sections) {
            if (sec.name == null || sec.size <= 0) continue;
            byte[] data = parser.readBytes(sec.offset, (int) Math.min(sec.size, 16 * 1024 * 1024));
            if (data == null || data.length == 0) continue;

            long secVaddr = sec.addr;
            int idx = 0;
            while ((idx = UiPortsEditor.soHexCodec().indexOfBytes(data, pattern, idx)) >= 0) {
                StringBuilder sb = new StringBuilder();
                int end = Math.min(idx + matchWidth, data.length);
                for (int j = idx; j < end; j++) {
                    sb.append(String.format(Locale.US, "%02X ", data[j] & 0xFF));
                }
                SearchResult r = new SearchResult();
                r.display = sb.toString().trim() + displaySuffix;
                r.subtitle = "VA " + activity.formatHex(secVaddr != 0 ? secVaddr + idx : 0)
                        + " · " + sec.name;
                r.va = secVaddr != 0 ? secVaddr + idx : -1;
                r.offset = sec.offset + idx;
                r.section = sec.name;
                r.type = type;
                results.add(r);
                if (results.size() >= SEARCH_MAX_RESULTS) return results;
                idx += 1;
            }
        }
        return results;
    }

    static final class SearchResult {
        public String display;
        public String subtitle;
        public long va;
        public long offset;
        public String section;
        public int type;
    }
}

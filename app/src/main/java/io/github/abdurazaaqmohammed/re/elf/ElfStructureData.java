package io.github.abdurazaaqmohammed.re.elf;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Common data model shared by the SO editor Structure tab, its Extra section
 * and the SQLite cache. Pure Java so it can be unit tested on the host.
 */
public final class ElfStructureData {

    private ElfStructureData() {
    }

    // ---- Structure categories, in the order required by the editor ----
    public static final int CAT_SECTIONS = 0;
    public static final int CAT_SEGMENTS = 1;
    public static final int CAT_LIBRARIES = 2;
    public static final int CAT_IMPORTS = 3;
    public static final int CAT_SYMBOLS = 4;
    public static final int CAT_RELOCATIONS = 5;
    public static final int CAT_INIT_ARRAY = 6;
    public static final int CAT_FINI_ARRAY = 7;
    public static final int CAT_COUNT = 8;

    public static final String[] CATEGORY_NAMES = {
            "Sections", "Program segments", "Needed libraries", "Imported symbols",
            "Symbol table", "Relocations", "Initialization array", "Finalization array"
    };
    public static final String[] CATEGORY_NAMES_ZH = {
            "节区", "程序段", "依赖库", "导入符号",
            "符号表", "重定位", "初始化数组", "终结数组"
    };

    // ---- Extra section entries ----
    public static final int EXTRA_DYNAMIC = 0;
    public static final int EXTRA_NOTES = 1;
    public static final int EXTRA_UNWIND = 2;
    public static final int EXTRA_SECURITY = 3;
    public static final int EXTRA_FLUTTER = 4;
    public static final int EXTRA_PATCH = 5;
    public static final int EXTRA_COUNT = 6;

    public static final String[] EXTRA_NAMES = {
            "Dynamic tags", "Build ID & Notes", "Unwind/EH Frame",
            "Security/Entropy audit", "Flutter/Dart snapshot detector", "Patch Queue/Diff"
    };

    /** Guided metadata shown under the tab strip. */
    public static final class HeaderInfo {
        public boolean is64;
        public boolean littleEndian = true;
        public int machine;
        public int elfType;
        public int osAbi;
        public long entry;
        public long fileSize;
        public long fileTime;
        public String sha256 = "";
        public String archName = "";
        public String className = "";
        public String endianName = "";
        public String typeName = "";
        public int sectionCount;
        public int segmentCount;
        public int neededCount;
        public int importCount;
        public int symbolCount;
        public int relocationCount;
        public int initCount;
        public int finiCount;

        public String metaStrip() {
            return archName + " \u00b7 " + className + " \u00b7 " + endianName + " \u00b7 " + typeName;
        }

        public int countFor(int category) {
            switch (category) {
                case CAT_SECTIONS: return sectionCount;
                case CAT_SEGMENTS: return segmentCount;
                case CAT_LIBRARIES: return neededCount;
                case CAT_IMPORTS: return importCount;
                case CAT_SYMBOLS: return symbolCount;
                case CAT_RELOCATIONS: return relocationCount;
                case CAT_INIT_ARRAY: return initCount;
                case CAT_FINI_ARRAY: return finiCount;
                default: return 0;
            }
        }
    }

    /** One inspectable row in a Structure category. */
    public static final class Entry {
        public int category;
        public int index;
        public String name = "";
        public String section = "";
        public long va;
        public long offset;
        public long size;
        public boolean hasVa;
        public boolean hasOffset;
        /** Optional compact row subtitle. Null/empty lets the UI format VA/OFF. */
        public String subtitle;
        public LinkedHashMap<String, String> details = new LinkedHashMap<>();

        public Entry detail(String key, String value) {
            if (key != null) details.put(key, value == null ? "" : value);
            return this;
        }

        public String searchText() {
            StringBuilder sb = new StringBuilder();
            sb.append(name == null ? "" : name).append(' ');
            sb.append(section == null ? "" : section).append(' ');
            sb.append(String.format(java.util.Locale.US, "%08X %X %d ", va & 0xFFFFFFFFL, va, offset));
            if (subtitle != null) sb.append(subtitle).append(' ');
            for (Map.Entry<String, String> e : details.entrySet()) {
                sb.append(e.getKey()).append(' ').append(e.getValue()).append(' ');
            }
            return sb.toString().toLowerCase(java.util.Locale.ROOT);
        }

        public void writeTo(DataOutputStream out) throws IOException {
            out.writeInt(category);
            out.writeInt(index);
            writeString(out, name);
            writeString(out, section);
            out.writeLong(va);
            out.writeLong(offset);
            out.writeLong(size);
            out.writeBoolean(hasVa);
            out.writeBoolean(hasOffset);
            writeString(out, subtitle);
            out.writeInt(details.size());
            for (Map.Entry<String, String> e : details.entrySet()) {
                writeString(out, e.getKey());
                writeString(out, e.getValue());
            }
        }

        public static Entry readFrom(DataInputStream in) throws IOException {
            Entry e = new Entry();
            e.category = in.readInt();
            e.index = in.readInt();
            e.name = readString(in);
            e.section = readString(in);
            e.va = in.readLong();
            e.offset = in.readLong();
            e.size = in.readLong();
            e.hasVa = in.readBoolean();
            e.hasOffset = in.readBoolean();
            e.subtitle = readString(in);
            int n = in.readInt();
            e.details = new LinkedHashMap<>();
            for (int i = 0; i < n; i++) {
                e.details.put(readString(in), readString(in));
            }
            return e;
        }
    }

    public static byte[] encodeEntries(List<Entry> entries) throws IOException {
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bos);
        out.writeInt(entries.size());
        for (Entry e : entries) e.writeTo(out);
        out.flush();
        return bos.toByteArray();
    }

    public static List<Entry> decodeEntries(byte[] data) throws IOException {
        DataInputStream in = new DataInputStream(new java.io.ByteArrayInputStream(data));
        int n = in.readInt();
        List<Entry> out = new ArrayList<>(Math.max(0, Math.min(n, 500000)));
        for (int i = 0; i < n; i++) out.add(Entry.readFrom(in));
        return out;
    }

    public static void writeString(DataOutputStream out, String s) throws IOException {
        if (s == null) {
            out.writeInt(-1);
            return;
        }
        byte[] b = s.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        out.writeInt(b.length);
        out.write(b);
    }

    public static String readString(DataInputStream in) throws IOException {
        int n = in.readInt();
        if (n < 0) return null;
        if (n > 64 * 1024 * 1024) throw new IOException("String too large");
        byte[] b = new byte[n];
        in.readFully(b);
        return new String(b, java.nio.charset.StandardCharsets.UTF_8);
    }

    // ---- Extra data holders ----

    public static final class DynamicTag {
        public long tag;
        public String tagName = "";
        public long value;
        public String resolved = "";
        public String offsetHex = "";

        public Entry toEntry(int idx) {
            Entry e = new Entry();
            e.category = 100 + EXTRA_DYNAMIC;
            e.index = idx;
            e.name = tagName;
            e.section = "DYNAMIC";
            e.subtitle = (resolved == null || resolved.isEmpty() ? "" : resolved + " \u00b7 ")
                    + "0x" + Long.toHexString(value);
            e.detail("Dynamic tag", tagName + " (0x" + Long.toHexString(tag) + ")");
            e.detail("Value", "0x" + Long.toHexString(value) + " (" + value + ")");
            if (resolved != null && !resolved.isEmpty()) e.detail("Resolved string", resolved);
            return e;
        }
    }

    public static final class NoteEntry {
        public String section = "";
        public String owner = "";
        public int type;
        public String typeName = "";
        public String description = "";
        public String hex = "";
        public int offset;
        public int size;

        public Entry toEntry(int idx) {
            Entry e = new Entry();
            e.category = 100 + EXTRA_NOTES;
            e.index = idx;
            e.name = typeName;
            e.section = section;
            e.offset = offset;
            e.size = size;
            e.hasOffset = true;
            e.subtitle = (owner == null || owner.isEmpty() ? "" : owner + " \u00b7 ") + description;
            e.detail("Owner", owner);
            e.detail("Section", section);
            e.detail("Type", typeName + " (" + type + ")");
            e.detail("Description", description);
            e.detail("Offset", String.format(java.util.Locale.US, "0x%X", offset));
            e.detail("Size", String.valueOf(size));
            e.detail("Hex", hex);
            return e;
        }
    }

    public static final class UnwindInfo {
        public boolean ehFramePresent;
        public boolean ehFrameHdrPresent;
        public long ehFrameOffset;
        public long ehFrameSize;
        public long ehFrameHdrSize;
        public int headerVersion;
        public String ehFramePtrEnc = "-";
        public String fdeCountEnc = "-";
        public String tableEnc = "-";
        public long tableFdeCount = -1;
        public int cieCount;
        public int fdeCount;

        public String summary() {
            if (!ehFramePresent && !ehFrameHdrPresent) return "No unwind tables";
            StringBuilder sb = new StringBuilder();
            sb.append(fdeCount).append(" FDE, ").append(cieCount).append(" CIE");
            if (ehFrameHdrPresent && tableFdeCount >= 0) {
                sb.append(" \u00b7 .eh_frame_hdr table=").append(tableFdeCount);
            }
            return sb.toString();
        }
    }

    public static final class EntropyRow {
        public String name;
        public long size;
        public double entropy;
        public String flags;
    }

    public static final class SecurityCheck {
        public String name = "";
        public String status = "INFO"; // PASS, WARN, FAIL, INFO
        public String detail = "";
    }

    public static final class SecurityAudit {
        public final List<SecurityCheck> checks = new ArrayList<>();
        public final List<EntropyRow> entropies = new ArrayList<>();
        public double overallEntropy;
        public int score;
        public int passCount;
        public int warnCount;
        public int failCount;

        public String summary() {
            return score + "% \u00b7 " + passCount + " pass, " + warnCount + " warn, " + failCount + " fail \u00b7 entropy "
                    + String.format(java.util.Locale.US, "%.3f", overallEntropy);
        }
    }

    public static final class SnapshotInfo {
        public boolean detected;
        public String kind = "Not detected";
        public String sdkVersion = "";
        public final List<String> evidence = new ArrayList<>();

        public String summary() {
            return detected ? kind + (sdkVersion.isEmpty() ? "" : " \u00b7 " + sdkVersion) : "Not detected";
        }
    }
}

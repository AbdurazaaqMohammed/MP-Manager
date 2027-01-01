package io.github.abdurazaaqmohammed.re.elf;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.re.ElfStructureRules;
import io.github.abdurazaaqmohammed.nativelib.ElfParser;

/**
 * Read and prepare safe in-place patches for ELF dynamic entries.
 *
 * <p>The helper locates the dynamic table through section headers first and
 * falls back to PT_DYNAMIC plus DT_STRTAB/DT_STRSZ for stripped files. String
 * edits only patch bytes inside the original dynstr slot. Numeric edits are
 * limited to tags whose loader meaning is a flag, count, or vendor value.
 * Pure Java so it can be unit tested on the host.
 */
public final class ElfDynamicEditor {

    public static final int DT_NULL = 0;
    public static final int DT_NEEDED = 1;
    public static final int DT_SONAME = 14;
    public static final int DT_RPATH = 15;
    public static final int DT_RUNPATH = 29;
    public static final long DT_AUXILIARY = 0x7ffffffdL;
    public static final long DT_FILTER = 0x7fffffffL;

    private static final long DT_AUDIT = 0x6ffffefcL;
    private static final long DT_DEPAUDIT = 0x6ffffefbL;

    private static final int MAX_DYNAMIC_ENTRIES = 65536;
    private static final int MAX_DYNSTR_BYTES = 64 * 1024 * 1024;

    private ElfDynamicEditor() {
    }

    public static final class Entry {
        public int index;
        public long tag;
        public long value;
        public String tagName = "";
        public long entryOffset;
        public long valueOffset;
        public int entrySize;
        public boolean stringValued;
        public boolean resolvedString;
        public long stringOffset = -1;
        public String stringValue = "";
        public int slotLength;
    }

    public static final class Snapshot {
        public boolean is64;
        public int wordSize;
        public int entrySize;
        public long dynamicOffset;
        public long dynamicSize;
        public long dynstrOffset;
        public long dynstrSize;
        public final List<Entry> entries = new ArrayList<>();
        byte[] dynstrData = new byte[0];

        public Entry entry(int index) {
            if (index < 0 || index >= entries.size()) return null;
            return entries.get(index);
        }

        public List<Entry> neededEntries() {
            List<Entry> out = new ArrayList<>();
            for (Entry e : entries) {
                if (e.tag == DT_NEEDED) out.add(e);
            }
            return out;
        }
    }

    public static final class PreparedPatch {
        public final long offset;
        public final byte[] original;
        public final byte[] replacement;
        public final String label;

        public PreparedPatch(long offset, byte[] original, byte[] replacement, String label) {
            this.offset = offset;
            this.original = original;
            this.replacement = replacement;
            this.label = label;
        }
    }

    /** Reads the dynamic table and dynstr without changing the file. */
    public static Snapshot inspect(File file) throws IOException {
        if (file == null || !file.isFile()) throw new IOException("ELF file is missing");
        Snapshot snap = new Snapshot();
        try (RandomAccessFile raf = new RandomAccessFile(file, "r");
             ElfParser parser = new ElfParser(raf)) {
            snap.is64 = parser.is64;
            snap.wordSize = snap.is64 ? 8 : 4;
            snap.entrySize = snap.wordSize * 2;

            long fileLen = raf.length();
            ElfParser.Section dynamic = parser.section(".dynamic");
            if (dynamic == null) dynamic = findSectionByType(parser, 6);
            ElfParser.Section dynstr = parser.section(".dynstr");
            if (dynstr == null && dynamic != null && dynamic.link > 0) {
                ElfParser.Section linked = parser.sectionByIndex((int) dynamic.link);
                if (linked != null && linked.type == 3) dynstr = linked;
            }

            long dynOff = -1;
            long dynSize = 0;
            if (dynamic != null && dynamic.size >= snap.entrySize
                    && inFile(fileLen, dynamic.offset, dynamic.size)) {
                dynOff = dynamic.offset;
                dynSize = dynamic.size;
            } else {
                ElfParser.ProgramHeader ph = findDynamicSegment(parser, fileLen, snap.entrySize);
                if (ph != null) {
                    dynOff = ph.offset;
                    dynSize = ph.filesz;
                }
            }
            if (dynOff < 0 || dynSize < snap.entrySize) {
                throw new IOException("No dynamic table found");
            }
            if (!inFile(fileLen, dynOff, dynSize)) {
                throw new IOException("Dynamic table is outside the file");
            }
            snap.dynamicOffset = dynOff;
            snap.dynamicSize = dynSize;

            int maxEntries = (int) Math.min(dynSize / snap.entrySize, MAX_DYNAMIC_ENTRIES);
            byte[] table = readRange(file, dynOff, maxEntries * snap.entrySize);
            List<Entry> entries = new ArrayList<>();
            long strtabVa = -1;
            long strtabSize = -1;
            for (int i = 0; i < maxEntries; i++) {
                int pos = i * snap.entrySize;
                long tag = readWord(table, pos, snap.wordSize);
                long value = readWord(table, pos + snap.wordSize, snap.wordSize);
                if (tag == DT_NULL) break;
                Entry e = new Entry();
                e.index = entries.size();
                e.tag = tag;
                e.value = value;
                e.tagName = ElfStructureRules.defaultInstance.dynamicTagName(tag);
                e.entryOffset = dynOff + (long) i * snap.entrySize;
                e.valueOffset = e.entryOffset + snap.wordSize;
                e.entrySize = snap.entrySize;
                e.stringValued = isStringTag(tag);
                if (tag == 5) strtabVa = value;
                else if (tag == 10) strtabSize = value;
                entries.add(e);
            }

            long strOff = -1;
            long strSize = 0;
            if (dynstr != null && dynstr.size > 0 && dynstr.size <= MAX_DYNSTR_BYTES
                    && inFile(fileLen, dynstr.offset, dynstr.size)) {
                strOff = dynstr.offset;
                strSize = dynstr.size;
            }
            if (strOff < 0 && strtabVa >= 0) {
                long candidateOff = vaddrToFileOffset(parser, strtabVa);
                long candidateSize = strtabSize > 0 ? strtabSize
                        : (candidateOff >= 0 ? fileLen - candidateOff : 0);
                if (candidateOff >= 0 && candidateSize > 0
                        && candidateSize <= MAX_DYNSTR_BYTES
                        && inFile(fileLen, candidateOff, candidateSize)) {
                    strOff = candidateOff;
                    strSize = candidateSize;
                }
            }
            if (strOff < 0 || strSize <= 0 || strSize > MAX_DYNSTR_BYTES
                    || !inFile(fileLen, strOff, strSize)) {
                if (hasStringEntries(entries)) {
                    throw new IOException("Dynamic string table is missing or invalid");
                }
                snap.entries.addAll(entries);
                return snap;
            }
            byte[] dynstrBytes = readRange(file, strOff, (int) strSize);
            snap.dynstrOffset = strOff;
            snap.dynstrSize = strSize;
            snap.dynstrData = dynstrBytes;
            for (Entry e : entries) {
                if (!e.stringValued) continue;
                resolveString(e, dynstrBytes, strOff);
            }
            snap.entries.addAll(entries);
        }
        return snap;
    }

    public static boolean isStringTag(long tag) {
        if (tag == DT_NEEDED || tag == DT_SONAME || tag == DT_RPATH || tag == DT_RUNPATH) {
            return true;
        }
        return tag == DT_AUXILIARY || tag == DT_FILTER || tag == DT_AUDIT || tag == DT_DEPAUDIT;
    }

    /** Returns whether a numeric dynamic tag is safe to edit in place. */
    public static boolean isEditableNumericTag(long tag) {
        if (tag < 0 || tag > 0xFFFFFFFFL) return false;
        int tag32 = (int) tag;
        switch (tag32) {
            case 30: // DT_FLAGS
            case 0x6ffffffb: // DT_FLAGS_1
            case 16: // DT_SYMBOLIC
            case 22: // DT_TEXTREL
            case 24: // DT_BIND_NOW
            case 21: // DT_DEBUG
            case 20: // DT_PLTREL
            case 0x6ffffff9: // DT_RELACOUNT
            case 0x6ffffffa: // DT_RELCOUNT
            case 0x6ffffffd: // DT_VERDEFNUM
            case 0x6fffffff: // DT_VERNEEDNUM
                return true;
            default:
                return false;
        }
    }

    public static boolean isEditableTag(long tag) {
        return isStringTag(tag) || isEditableNumericTag(tag);
    }

    /** Prepares a string rename patch that fits the original dynstr slot. */
    public static PreparedPatch renameString(File file, Snapshot snap, int entryIndex,
                                             String newText) throws IOException {
        Entry e = requireEntry(snap, entryIndex);
        if (!e.stringValued) throw new IOException("Dynamic tag is not a string entry");
        if (!e.resolvedString || e.slotLength <= 0) {
            throw new IOException("Dynamic string cannot be edited");
        }
        if (newText == null || newText.isEmpty()) {
            throw new IOException("Replacement text is empty");
        }
        for (int i = 0; i < newText.length(); i++) {
            char c = newText.charAt(i);
            if (c == 0 || c < 0x20 || c == 0x7F) {
                throw new IOException("Replacement text has control characters");
            }
        }
        byte[] text = newText.getBytes(StandardCharsets.UTF_8);
        int patchLen = text.length + 1;
        if (patchLen > e.slotLength) {
            throw new IOException("Replacement needs " + patchLen
                    + " bytes but the string slot holds " + e.slotLength);
        }
        if (newText.equals(e.stringValue)) {
            throw new IOException("Replacement text is unchanged");
        }
        long start = e.stringOffset;
        long end = start + patchLen;
        for (Entry other : snap.entries) {
            if (other == e || !other.resolvedString || other.slotLength <= 0) continue;
            long oStart = other.stringOffset;
            long oEnd = oStart + other.slotLength;
            if (start < oEnd && oStart < end) {
                throw new IOException("String overlaps another dynamic string");
            }
        }
        verifyEntryUnchanged(file, snap, e);
        byte[] slot = slice(snap.dynstrData, start - snap.dynstrOffset, e.slotLength);
        verifyFileRange(file, start, slot);
        byte[] replacement = new byte[patchLen];
        System.arraycopy(text, 0, replacement, 0, text.length);
        byte[] original = Arrays.copyOfRange(slot, 0, patchLen);
        String label = e.tagName + ": " + e.stringValue + " -> " + newText;
        return new PreparedPatch(start, original, replacement, label);
    }

    /** Prepares a numeric value patch after tag-specific validation. */
    public static PreparedPatch setNumericValue(File file, Snapshot snap, int entryIndex,
                                                long newValue) throws IOException {
        Entry e = requireEntry(snap, entryIndex);
        if (e.stringValued) {
            throw new IOException("String-valued tags must be edited as text");
        }
        validateNumericValue(snap, e, newValue);
        if (newValue == e.value) throw new IOException("Value is unchanged");
        verifyEntryUnchanged(file, snap, e);
        byte[] original = encodeWord(e.value, snap.wordSize);
        byte[] replacement = encodeWord(newValue, snap.wordSize);
        String label = e.tagName + ": 0x" + Long.toHexString(e.value)
                + " -> 0x" + Long.toHexString(newValue);
        return new PreparedPatch(e.valueOffset, original, replacement, label);
    }

    /** Parses decimal or 0x-prefixed unsigned input into raw value bits. */
    public static long parseNumericValue(String text) throws IOException {
        if (text == null) throw new IOException("Value is empty");
        String t = text.trim();
        if (t.isEmpty()) throw new IOException("Value is empty");
        if (t.startsWith("-")) throw new IOException("Value must not be negative");
        try {
            if (t.startsWith("0x") || t.startsWith("0X")) {
                String hex = t.substring(2);
                if (hex.isEmpty()) throw new NumberFormatException();
                return Long.parseUnsignedLong(hex, 16);
            }
            return Long.parseUnsignedLong(t, 10);
        } catch (NumberFormatException ex) {
            throw new IOException("Invalid value: " + text);
        }
    }

    public static String formatHexValue(long value) {
        return "0x" + Long.toHexString(value);
    }

    public static String formatUnsignedValue(long value) {
        return Long.toUnsignedString(value);
    }

    private static Entry requireEntry(Snapshot snap, int index) throws IOException {
        if (snap == null) throw new IOException("Dynamic table is not loaded");
        Entry e = snap.entry(index);
        if (e == null) throw new IOException("Dynamic entry does not exist");
        return e;
    }

    private static void validateNumericValue(Snapshot snap, Entry e, long value)
            throws IOException {
        if (!snap.is64 && (value < 0 || value > 0xFFFFFFFFL)) {
            throw new IOException("Value does not fit in 32 bits");
        }
        if (e.tag < 0 || e.tag > 0xFFFFFFFFL) {
            throw new IOException("Dynamic tag cannot be edited in place");
        }
        int tag = (int) e.tag;
        switch (tag) {
            case 30: // DT_FLAGS
                if (value < 0 || (value & ~0x1FL) != 0) {
                    throw new IOException("DT_FLAGS allows bits 0x0 to 0x1F");
                }
                return;
            case 0x6ffffffb: // DT_FLAGS_1
                if (value < 0 || (value & ~0x0FFFFFFFL) != 0) {
                    throw new IOException("DT_FLAGS_1 allows bits 0x0 to 0x0FFFFFFF");
                }
                return;
            case 16: // DT_SYMBOLIC
            case 22: // DT_TEXTREL
            case 24: // DT_BIND_NOW
                if (value != 0 && value != 1) {
                    throw new IOException("Marker tag value must be 0 or 1");
                }
                return;
            case 21: // DT_DEBUG
                if (value != 0) throw new IOException("DT_DEBUG value must be 0 in the file");
                return;
            case 20: // DT_PLTREL
                if (value != 7 && value != 17) {
                    throw new IOException("DT_PLTREL must be 7 (REL) or 17 (RELA)");
                }
                return;
            case 0x6ffffff9: // DT_RELACOUNT
            case 0x6ffffffa: // DT_RELCOUNT
            case 0x6ffffffd: // DT_VERDEFNUM
            case 0x6fffffff: // DT_VERNEEDNUM
                if (value < 0 || value > 0xFFFFFFFFL) {
                    throw new IOException("Count must be between 0 and 4294967295");
                }
                return;
            default:
                throw new IOException("Dynamic tag cannot be edited in place");
        }
    }

    private static void resolveString(Entry e, byte[] dynstr, long dynstrOffset) {
        if (e.value < 0 || e.value >= dynstr.length) return;
        int start = (int) e.value;
        int end = start;
        while (end < dynstr.length && dynstr[end] != 0) end++;
        if (end >= dynstr.length) return;
        e.resolvedString = true;
        e.stringOffset = dynstrOffset + start;
        e.slotLength = end - start + 1;
        e.stringValue = new String(dynstr, start, end - start, StandardCharsets.UTF_8);
    }

    private static void verifyEntryUnchanged(File file, Snapshot snap, Entry e)
            throws IOException {
        byte[] entryBytes = readRange(file, e.entryOffset, snap.entrySize);
        long tag = readWord(entryBytes, 0, snap.wordSize);
        long value = readWord(entryBytes, snap.wordSize, snap.wordSize);
        if (tag != e.tag || value != e.value) {
            throw new IOException("Dynamic table changed since it was loaded");
        }
    }

    private static void verifyFileRange(File file, long offset, byte[] expected)
            throws IOException {
        byte[] current = readRange(file, offset, expected.length);
        if (!Arrays.equals(current, expected)) {
            throw new IOException("File bytes changed since the structure was loaded");
        }
    }

    private static boolean hasStringEntries(List<Entry> entries) {
        for (Entry e : entries) {
            if (e.stringValued) return true;
        }
        return false;
    }

    private static ElfParser.Section findSectionByType(ElfParser parser, int type)
            throws IOException {
        for (ElfParser.Section s : parser.sections()) {
            if (s.type == type && s.size > 0) return s;
        }
        return null;
    }

    private static ElfParser.ProgramHeader findDynamicSegment(ElfParser parser, long fileLen,
                                                              int entrySize) throws IOException {
        for (ElfParser.ProgramHeader ph : parser.segments()) {
            if (ph.type == 2 && ph.filesz >= entrySize
                    && inFile(fileLen, ph.offset, ph.filesz)) {
                return ph;
            }
        }
        return null;
    }

    private static long vaddrToFileOffset(ElfParser parser, long vaddr) throws IOException {
        for (ElfParser.ProgramHeader ph : parser.segments()) {
            if (ph.type == 1 && ph.filesz > 0
                    && vaddr >= ph.vaddr && vaddr - ph.vaddr < ph.filesz) {
                return ph.offset + (vaddr - ph.vaddr);
            }
        }
        return parser.addrToOffset(vaddr);
    }

    private static boolean inFile(long fileLen, long offset, long length) {
        return offset >= 0 && length >= 0 && offset <= fileLen && length <= fileLen - offset;
    }

    private static byte[] readRange(File file, long offset, int length) throws IOException {
        if (offset < 0 || length < 0 || length > MAX_DYNSTR_BYTES) {
            throw new IOException("Invalid read range");
        }
        long fileLen = file.length();
        if (!inFile(fileLen, offset, length)) throw new IOException("Unexpected end of ELF file");
        byte[] out = new byte[length];
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            raf.seek(offset);
            raf.readFully(out);
        }
        return out;
    }

    private static byte[] slice(byte[] src, long offset, int length) throws IOException {
        if (offset < 0 || length < 0 || offset > src.length - length) {
            throw new IOException("Dynamic string range is invalid");
        }
        return Arrays.copyOfRange(src, (int) offset, (int) offset + length);
    }

    private static long readWord(byte[] data, int pos, int wordSize) {
        long v = 0;
        for (int i = 0; i < wordSize; i++) {
            v |= (data[pos + i] & 0xFFL) << (8 * i);
        }
        return v;
    }

    private static byte[] encodeWord(long value, int wordSize) {
        byte[] out = new byte[wordSize];
        for (int i = 0; i < wordSize; i++) {
            out[i] = (byte) (value >>> (8 * i));
        }
        return out;
    }
}

package io.github.abdurazaaqmohammed.re.api;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.re.api.ElfPatch;

/**
 * Ordered queue of byte patches for one ELF file. Pure Java and testable on
 * the host. The queue validates overlap and bounds before any write occurs.
 */
public final class ElfPatchQueue {

    public static final class DiffRow {
        public long offset;
        public String originalHex = "";
        public String replacementHex = "";
        public String ascii = "";
        public String label = "";
    }

    private final List<ElfPatch> patches = new ArrayList<>();
    private long nextId = 1;

    public List<ElfPatch> all() {
        return Collections.unmodifiableList(patches);
    }

    public List<ElfPatch> enabled() {
        List<ElfPatch> out = new ArrayList<>();
        for (ElfPatch p : patches) if (p.enabled) out.add(p);
        return out;
    }

    public boolean hasEnabledPatches() {
        for (ElfPatch p : patches) if (p.enabled && p.replacement.length > 0) return true;
        return false;
    }

    public int size() {
        return patches.size();
    }

    public void clear() {
        patches.clear();
    }

    public ElfPatch add(File source, long offset, byte[] replacement, String label) throws IOException {
        if (source == null || !source.isFile()) throw new IOException("Source file is missing");
        if (offset < 0) throw new IOException("Offset must be zero or greater");
        if (replacement == null || replacement.length == 0) throw new IOException("Patch bytes are empty");
        long length = source.length();
        if (offset > length - replacement.length) throw new IOException("Patch exceeds end of file");
        byte[] original = new byte[replacement.length];
        try (RandomAccessFile raf = new RandomAccessFile(source, "r")) {
            raf.seek(offset);
            raf.readFully(original);
        }
        ElfPatch patch = new ElfPatch(nextId++, offset, original, replacement.clone(),
                label == null || label.trim().isEmpty() ? ("Patch @" + String.format(Locale.US, "0x%X", offset)) : label.trim());
        for (ElfPatch existing : patches) {
            if (existing.enabled && existing.overlaps(patch)) {
                throw new IOException("Patch overlaps existing patch at 0x"
                        + Long.toHexString(existing.offset));
            }
        }
        patches.add(patch);
        sort();
        return patch;
    }

    public boolean remove(long id) {
        for (int i = 0; i < patches.size(); i++) {
            if (patches.get(i).id == id) {
                patches.remove(i);
                return true;
            }
        }
        return false;
    }

    public void setEnabled(long id, boolean enabled) {
        for (ElfPatch p : patches) {
            if (p.id == id) {
                p.enabled = enabled;
                return;
            }
        }
    }

    private void sort() {
        Collections.sort(patches, (a, b) -> Long.compare(a.offset, b.offset));
    }

    /** Throws IOException when the queue cannot be applied safely to this file. */
    public void validate(File source) throws IOException {
        if (source == null || !source.isFile()) throw new IOException("Source file is missing");
        long length = source.length();
        List<ElfPatch> active = enabled();
        if (active.isEmpty()) throw new IOException("No patches to apply");
        List<ElfPatch> sorted = new ArrayList<>(active);
        Collections.sort(sorted, (a, b) -> Long.compare(a.offset, b.offset));
        ElfPatch prev = null;
        try (RandomAccessFile raf = new RandomAccessFile(source, "r")) {
            for (ElfPatch p : sorted) {
                if (p.offset < 0 || p.replacement.length == 0) throw new IOException("Invalid patch bounds");
                if (p.offset > length - p.replacement.length) throw new IOException("Patch exceeds end of file");
                if (prev != null && prev.overlaps(p)) throw new IOException("Patches overlap");
                byte[] current = new byte[p.replacement.length];
                raf.seek(p.offset);
                raf.readFully(current);
                if (!p.matchesOriginal(current)) {
                    throw new IOException("File bytes changed at 0x" + Long.toHexString(p.offset)
                            + " since the patch was queued");
                }
                prev = p;
            }
        }
    }

    public List<DiffRow> diffRows() {
        List<DiffRow> rows = new ArrayList<>();
        for (ElfPatch p : patches) {
            DiffRow row = new DiffRow();
            row.offset = p.offset;
            row.label = p.label;
            row.originalHex = toHex(p.original);
            row.replacementHex = toHex(p.replacement);
            row.ascii = toAscii(p.original) + " -> " + toAscii(p.replacement);
            rows.add(row);
        }
        return rows;
    }

    public static String toHex(byte[] data) {
        if (data == null) return "";
        StringBuilder sb = new StringBuilder(data.length * 3);
        for (int i = 0; i < data.length; i++) {
            if (i > 0) sb.append(' ');
            sb.append(String.format(Locale.US, "%02X", data[i] & 0xFF));
        }
        return sb.toString();
    }

    private static String toAscii(byte[] data) {
        StringBuilder sb = new StringBuilder(data.length);
        for (byte b : data) {
            int c = b & 0xFF;
            sb.append(c >= 0x20 && c < 0x7F ? (char) c : '.');
        }
        return sb.toString();
    }

    /** Parses hex text such as "7F 45 4C 46" or "7f454c46". */
    public static byte[] parseHex(String text) throws IOException {
        if (text == null) throw new IOException("Hex text is empty");
        String clean = text.replaceAll("[\\s,:_-]+", "");
        if (clean.isEmpty()) throw new IOException("Hex text is empty");
        if (clean.length() % 2 != 0) throw new IOException("Hex text needs an even number of digits");
        byte[] out = new byte[clean.length() / 2];
        for (int i = 0; i < out.length; i++) {
            String pair = clean.substring(i * 2, i * 2 + 2);
            try {
                out[i] = (byte) Integer.parseInt(pair, 16);
            } catch (NumberFormatException e) {
                throw new IOException("Invalid hex digit near " + pair);
            }
        }
        return out;
    }

    public static long parseOffset(String text) throws IOException {
        if (text == null) throw new IOException("Offset is empty");
        String t = text.trim().toLowerCase(Locale.ROOT);
        if (t.isEmpty()) throw new IOException("Offset is empty");
        try {
            if (t.startsWith("0x")) return Long.parseLong(t.substring(2), 16);
            if (t.matches("[0-9a-f]+") && (t.matches(".*[a-f].*")
                    || t.length() > 1 && t.startsWith("0") || t.length() >= 6)) {
                return Long.parseLong(t, 16);
            }
            return Long.parseLong(t, 10);
        } catch (NumberFormatException e) {
            throw new IOException("Invalid offset: " + text);
        }
    }

    public static byte[] slice(byte[] src, long offset, int length) throws IOException {
        if (offset < 0 || offset > src.length - length) throw new IOException("Range out of bounds");
        return Arrays.copyOfRange(src, (int) offset, (int) offset + length);
    }
}

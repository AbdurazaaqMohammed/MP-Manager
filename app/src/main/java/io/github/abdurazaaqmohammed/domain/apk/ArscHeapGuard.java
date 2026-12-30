package io.github.abdurazaaqmohammed.domain.apk;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Shared heap guard for full TableBlock parsing. */
public final class ArscHeapGuard {

    // EntryItemList shares one null placeholder for NO_ENTRY slots and
    // OffsetReferenceList stores large 32-bit offset tables in a compact int[].
    // The measured amplification dropped from ~16x to ~4x.
    private static final long MAX_TABLE_BYTES = 64L * 1024 * 1024;
    private static final long HEAP_AMPLIFICATION = 4L;
    private static final String RESOURCES_ARSC = "resources.arsc";

    private ArscHeapGuard() {
    }

    public static boolean canLoadFullTable(long tableBytes) {
        return tableBytes > 0
                && tableBytes <= MAX_TABLE_BYTES
                && tableBytes * HEAP_AMPLIFICATION <= Runtime.getRuntime().maxMemory();
    }

    public static void ensureLoadable(long tableBytes) throws IOException {
        if (!canLoadFullTable(tableBytes)) {
            throw new IOException("resources.arsc is too large for full parsing: "
                    + tableBytes + " bytes, maxHeap=" + Runtime.getRuntime().maxMemory());
        }
    }

    public static void ensureLoadable(File file) throws IOException {
        ensureLoadable(tableBytes(file));
    }

    /** Returns the size of resources.arsc in a plain file or an archive. */
    public static long tableBytes(File file) throws IOException {
        if (file == null || !file.isFile()) {
            throw new IOException("ARSC file does not exist");
        }
        if (!hasZipSignature(file)) {
            return file.length();
        }
        try (ZipFile zip = new ZipFile(file)) {
            ZipEntry entry = zip.getEntry(RESOURCES_ARSC);
            if (entry == null) {
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry candidate = entries.nextElement();
                    if (!candidate.isDirectory()
                            && RESOURCES_ARSC.equalsIgnoreCase(candidate.getName())) {
                        entry = candidate;
                        break;
                    }
                }
            }
            if (entry == null) {
                throw new IOException("No resources.arsc found in " + file.getName());
            }
            return entry.getSize();
        }
    }

    private static boolean hasZipSignature(File file) throws IOException {
        if (file.length() < 4) {
            return false;
        }
        byte[] header = new byte[4];
        try (InputStream in = new FileInputStream(file)) {
            if (in.read(header) != 4) {
                return false;
            }
        }
        return header[0] == 0x50 && header[1] == 0x4b;
    }
}

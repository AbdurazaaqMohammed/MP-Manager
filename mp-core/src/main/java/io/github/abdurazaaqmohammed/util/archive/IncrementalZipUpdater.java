package io.github.abdurazaaqmohammed.util.archive;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

/**
 * Zero-recompression incremental ZIP / APK archive updater.
 *
 * <p>Supports adding, deleting, renaming, and replacing entries while copying untouched
 * compressed payloads verbatim (preserving original compression without decompressing and
 * recompressing the rest of the archive) and rebuilding only the modified entries and the
 * Central Directory.</p>
 */
public final class IncrementalZipUpdater {

    private static final int LFH_SIG = 0x04034B50;
    private static final int CDH_SIG = 0x02014B50;
    private static final int EOCD_SIG = 0x06054B50;

    private static final int FLAG_DATA_DESCRIPTOR = 0x0008;
    private static final int FLAG_UTF8 = 0x0800;

    /** Unicode Path extra field: carries the entry name as UTF-8; stale after a rename. */
    private static final int EXTRA_UNICODE_PATH = 0x7075;

    /** Extra-field header id used for alignment padding (same as zipalign / ApkZipAlignUtil). */
    private static final int ALIGN_EXTRA_ID = 0xD935;
    private static final int ALIGN_STORED = 4;
    private static final int ALIGN_NATIVE = 16384;

    public static final class ZipEntryRecord {
        @NonNull public String name;
        public final int versionMadeBy;
        public final int versionNeeded;
        public final int flags;
        public final int method;
        public final int modTime;
        public final int modDate;
        public final long crc32;
        public final long compressedSize;
        public final long uncompressedSize;
        public final int internalAttrs;
        public final long externalAttrs;
        public final long localHeaderOffset;
        public final long dataOffset;
        /** Central-directory extra field. */
        @NonNull public final byte[] extra;
        /**
         * Local-header extra field of the source entry. Kept separately because
         * writers (zipalign) store alignment padding only here; rebuilding the
         * local header from the central-directory extra would drop it.
         */
        @NonNull public final byte[] localExtra;
        @NonNull public final byte[] comment;

        ZipEntryRecord(@NonNull String name,
                       int versionMadeBy,
                       int versionNeeded,
                       int flags,
                       int method,
                       int modTime,
                       int modDate,
                       long crc32,
                       long compressedSize,
                       long uncompressedSize,
                       int internalAttrs,
                       long externalAttrs,
                       long localHeaderOffset,
                       long dataOffset,
                       @NonNull byte[] extra,
                       @NonNull byte[] localExtra,
                       @NonNull byte[] comment) {
            this.name = name;
            this.versionMadeBy = versionMadeBy;
            this.versionNeeded = versionNeeded;
            this.flags = flags;
            this.method = method;
            this.modTime = modTime;
            this.modDate = modDate;
            this.crc32 = crc32;
            this.compressedSize = compressedSize;
            this.uncompressedSize = uncompressedSize;
            this.internalAttrs = internalAttrs;
            this.externalAttrs = externalAttrs;
            this.localHeaderOffset = localHeaderOffset;
            this.dataOffset = dataOffset;
            this.extra = extra;
            this.localExtra = localExtra;
            this.comment = comment;
        }
    }

    private static final class PendingWrite {
        @NonNull final String name;
        @Nullable final byte[] data;
        @Nullable final File sourceFile;
        /** Temporary pre-compressed copy; deleted after commit/failure. */
        @Nullable final File compressedTemp;
        final int method;
        final long crc32;
        final long uncompressedSize;
        final long compressedSize;

        PendingWrite(@NonNull String name,
                     @Nullable byte[] data,
                     @Nullable File sourceFile,
                     @Nullable File compressedTemp,
                     int method,
                     long crc32,
                     long uncompressedSize,
                     long compressedSize) {
            this.name = name;
            this.data = data;
            this.sourceFile = sourceFile;
            this.compressedTemp = compressedTemp;
            this.method = method;
            this.crc32 = crc32;
            this.uncompressedSize = uncompressedSize;
            this.compressedSize = compressedSize;
        }

        void writePayload(@NonNull OutputStream out) throws IOException {
            if (data != null) {
                out.write(data);
                return;
            }
            File payload = compressedTemp != null ? compressedTemp : sourceFile;
            if (payload == null) throw new IOException("No payload for " + name);
            try (InputStream in = new FileInputStream(payload)) {
                byte[] buffer = new byte[65536];
                int read;
                while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            }
        }

        void deleteTemp() {
            if (compressedTemp != null) {
                //noinspection ResultOfMethodCallIgnored
                compressedTemp.delete();
            }
        }
    }

    private final File sourceZip;
    private final Map<String, ZipEntryRecord> existing = new LinkedHashMap<>();
    private final Set<String> deleted = new LinkedHashSet<>();
    private final Map<String, String> renames = new LinkedHashMap<>();
    private final Map<String, PendingWrite> replacements = new LinkedHashMap<>();
    /**
     * Set when the source central directory repeats a decoded entry name. The
     * name-keyed {@link #existing} map cannot represent both records, so keeping
     * only the last one would silently drop an entry; such archives are rejected
     * (see {@link #isSupported()}) so callers fall back to a writer that can
     * preserve or replace records individually.
     */
    private boolean duplicateEntryNames;
    private String duplicateEntryName;
    /** Set when fewer central-directory records parsed than the EOCD declares. */
    private boolean incompleteCentralDirectory;

    public IncrementalZipUpdater(@NonNull File sourceZip) throws IOException {
        this.sourceZip = sourceZip;
        if (sourceZip.exists() && sourceZip.length() > 0) {
            readCentralDirectory();
        }
    }

    public IncrementalZipUpdater delete(@NonNull String entryName) {
        deleted.add(entryName);
        PendingWrite removed = replacements.remove(entryName);
        if (removed != null) removed.deleteTemp();
        return this;
    }

    public IncrementalZipUpdater rename(@NonNull String oldName, @NonNull String newName) {
        if (!oldName.equals(newName)) {
            renames.put(oldName, newName);
        }
        return this;
    }

    public IncrementalZipUpdater addOrReplace(@NonNull String entryName,
                                              @NonNull byte[] uncompressedData,
                                              boolean compress) {
        deleted.remove(entryName);
        CRC32 crc = new CRC32();
        crc.update(uncompressedData);
        byte[] payload;
        int method;
        if (compress && uncompressedData.length > 0) {
            byte[] deflated = deflateRaw(uncompressedData);
            if (deflated.length < uncompressedData.length) {
                payload = deflated;
                method = 8;
            } else {
                payload = uncompressedData;
                method = 0;
            }
        } else {
            payload = uncompressedData;
            method = 0;
        }
        PendingWrite replaced = replacements.put(entryName, new PendingWrite(
                entryName, payload, null, null, method, crc.getValue(),
                uncompressedData.length, payload.length));
        if (replaced != null) replaced.deleteTemp();
        return this;
    }

    /**
     * File-backed variant that avoids materializing large entries (dex, resources,
     * native libraries) in memory. Compressed payloads are prepared in a temporary
     * file so the local header can carry exact sizes and CRC.
     */
    public IncrementalZipUpdater addOrReplace(@NonNull String entryName,
                                              @NonNull File uncompressedFile,
                                              boolean compress) throws IOException {
        if (!uncompressedFile.isFile()) {
            throw new IOException("Entry source is not a file: " + uncompressedFile);
        }
        long size = uncompressedFile.length();
        if (size > 0xFFFFFFFFL) {
            throw new IOException("ZIP64 entry is not supported: " + entryName);
        }
        deleted.remove(entryName);
        CRC32 crc = new CRC32();
        File temp = null;
        int method = 0;
        long compressedSize = size;
        try {
            if (compress && size > 0) {
                temp = File.createTempFile("inc_entry_", ".tmp",
                        sourceZip.getParentFile() != null ? sourceZip.getParentFile() : null);
                Deflater deflater = new Deflater(Deflater.DEFAULT_COMPRESSION, true);
                try (InputStream in = new FileInputStream(uncompressedFile);
                     OutputStream out = new DeflaterOutputStream(new FileOutputStream(temp), deflater)) {
                    byte[] buffer = new byte[65536];
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        crc.update(buffer, 0, read);
                        out.write(buffer, 0, read);
                    }
                } finally {
                    deflater.end();
                }
                compressedSize = temp.length();
                if (compressedSize >= size) {
                    //noinspection ResultOfMethodCallIgnored
                    temp.delete();
                    temp = null;
                    crc.reset();
                    compressedSize = size;
                } else {
                    method = 8;
                }
            }
            if (temp == null) {
                try (InputStream in = new FileInputStream(uncompressedFile)) {
                    byte[] buffer = new byte[65536];
                    int read;
                    while ((read = in.read(buffer)) != -1) crc.update(buffer, 0, read);
                }
            }
            PendingWrite replaced = replacements.put(entryName, new PendingWrite(
                    entryName, null, uncompressedFile, temp, method, crc.getValue(),
                    size, compressedSize));
            if (replaced != null) replaced.deleteTemp();
            return this;
        } catch (IOException | RuntimeException failure) {
            if (temp != null) {
                //noinspection ResultOfMethodCallIgnored
                temp.delete();
            }
            throw failure;
        }
    }

    /** True when every entry can be copied with classic (non-ZIP64) 32-bit fields. */
    public boolean isSupported() {
        // Duplicate decoded names collapsed in the name-keyed map (and an
        // incomplete central directory) would silently lose entries on commit;
        // reject so the caller falls back before anything is written.
        if (duplicateEntryNames || incompleteCentralDirectory) return false;
        if (hasDuplicateOutputNames()) return false;
        if (sourceZip.length() > 0xFFFFFFFFL || existing.size() > 0xFFFE) return false;
        for (ZipEntryRecord rec : existing.values()) {
            if ((rec.flags & 0x0001) != 0) return false; // encrypted entry
            if (rec.method != 0 && rec.method != 8) return false;
            if (rec.compressedSize == 0xFFFFFFFFL || rec.uncompressedSize == 0xFFFFFFFFL
                    || rec.localHeaderOffset == 0xFFFFFFFFL) return false;
            // A ZIP64 central extra also carries the local-header offset. That
            // offset changes when the archive is rebuilt, and readers prefer
            // the extra over the 32-bit field, so copying it verbatim would
            // corrupt the entry. Let the caller fall back to a full rewrite.
            if (containsZip64Extra(rec.extra)) return false;
            if (!deleted.contains(rec.name)
                    && renames.getOrDefault(rec.name, rec.name)
                            .getBytes(StandardCharsets.UTF_8).length > 0xFFFF) return false;
        }
        for (PendingWrite pw : replacements.values()) {
            if (pw.name.getBytes(StandardCharsets.UTF_8).length > 0xFFFF) return false;
        }
        return true;
    }

    /**
     * True when two retained copied entries would be written under the same
     * effective (post-rename) name. Replacements are exempt: a copied entry
     * whose original or effective name is being replaced is skipped, and the
     * replacement itself is written once from the name-keyed replacements map.
     */
    private boolean hasDuplicateOutputNames() {
        Set<String> seen = new HashSet<>();
        for (ZipEntryRecord rec : existing.values()) {
            if (deleted.contains(rec.name)) continue;
            String effectiveName = renames.getOrDefault(rec.name, rec.name);
            if (replacements.containsKey(effectiveName) || replacements.containsKey(rec.name)) {
                continue;
            }
            if (!seen.add(effectiveName)) return true;
        }
        return false;
    }

    private void validateSupportedForCommit() throws IOException {
        if (duplicateEntryNames) {
            throw new IOException("Duplicate ZIP entry names are not supported: "
                    + duplicateEntryName);
        }
        if (incompleteCentralDirectory) {
            throw new IOException("Incomplete ZIP central directory for: " + sourceZip);
        }
        if (hasDuplicateOutputNames()) {
            throw new IOException("ZIP update would create duplicate entry names");
        }
        int finalCount = replacements.size();
        for (ZipEntryRecord rec : existing.values()) {
            if (deleted.contains(rec.name)) continue;
            String effectiveName = renames.getOrDefault(rec.name, rec.name);
            if (replacements.containsKey(effectiveName) || replacements.containsKey(rec.name)) {
                continue;
            }
            finalCount++;
        }
        validateClassicEntryCount(finalCount);
        for (ZipEntryRecord rec : existing.values()) {
            if (!deleted.contains(rec.name)
                    && renames.getOrDefault(rec.name, rec.name)
                            .getBytes(StandardCharsets.UTF_8).length > 0xFFFF) {
                throw new IOException("ZIP entry name too long: " + rec.name);
            }
        }
        for (PendingWrite pw : replacements.values()) {
            if (pw.name.getBytes(StandardCharsets.UTF_8).length > 0xFFFF) {
                throw new IOException("ZIP entry name too long: " + pw.name);
            }
        }
    }

    /**
     * Rejects entry counts that a classic EOCD cannot express. 0xFFFF is the
     * ZIP64 sentinel in the EOCD entry-count fields, so 0xFFFE is the largest
     * classic count — matching the {@code existing.size() > 0xFFFE} guard in
     * {@link #isSupported()}.
     */
    static void validateClassicEntryCount(int finalCount) throws IOException {
        if (finalCount >= 0xFFFF) {
            throw new IOException("Too many ZIP entries for classic EOCD: " + finalCount);
        }
    }

    /**
     * Data alignment for an entry about to be written at a (possibly new)
     * offset, mirroring {@code ApkZipAlignUtil}: stored entries are aligned to
     * 4 bytes (in particular {@code resources.arsc}, whose data Android
     * requires to be 4-byte aligned), and stored native libraries — including
     * libraries mmap'ed straight out of {@code assets/} — to a 16KB page so
     * they load on 16KB-page devices as well as 4KB ones.
     */
    static int alignmentFor(@NonNull String name, int method) {
        if (method != 0) return 0;
        if (name.startsWith("lib/") && name.endsWith(".so")) return ALIGN_NATIVE;
        if (name.startsWith("assets/") && name.endsWith(".so")) return ALIGN_NATIVE;
        if (name.startsWith("assets/") && name.endsWith("/origin.apk")) return ALIGN_NATIVE;
        return ALIGN_STORED;
    }

    /**
     * Local-header extra for an entry written at {@code localOffset}: any stale
     * zipalign padding block is stripped and fresh padding is appended so the
     * data starts at the next {@code align}-byte boundary from the entry's new
     * offset. Non-alignment extra fields are preserved. When {@code align <= 0}
     * the original extra is returned unchanged.
     */
    private static byte[] alignedLocalExtra(@NonNull byte[] baseExtra, int nameBytesLength,
                                              long localOffset, int align) {
        if (align <= 0) return baseExtra;
        byte[] stripped = stripAlignExtraBlocks(baseExtra);
        long dataOffset0 = localOffset + 30L + nameBytesLength + stripped.length;
        long pad = (align - (dataOffset0 % align)) % align;
        if (pad == 0) return stripped;
        long ext = pad;
        while (ext < 6) ext += align;
        ByteArrayOutputStream out = new ByteArrayOutputStream(stripped.length + (int) ext);
        out.write(stripped, 0, stripped.length);
        out.write(ALIGN_EXTRA_ID & 0xFF);
        out.write((ALIGN_EXTRA_ID >>> 8) & 0xFF);
        int payloadSize = (int) (ext - 4);
        out.write(payloadSize & 0xFF);
        out.write((payloadSize >>> 8) & 0xFF);
        out.write(align & 0xFF);
        out.write((align >>> 8) & 0xFF);
        for (long i = 6; i < ext; i++) out.write(0);
        return out.toByteArray();
    }

    private static boolean isAllZero(@NonNull byte[] b, int from, int to) {
        for (int i = from; i < to; i++) {
            if (b[i] != 0) return false;
        }
        return true;
    }

    /** Removes zipalign padding blocks (0xD935) and legacy zero-byte padding; malformed extras are kept as-is. */
    private static byte[] stripAlignExtraBlocks(@NonNull byte[] extra) {
        if (extra.length == 0) return extra;
        if (isAllZero(extra, 0, extra.length)) return new byte[0];
        ByteArrayOutputStream out = new ByteArrayOutputStream(extra.length);
        int offset = 0;
        while (offset + 4 <= extra.length) {
            int id = (extra[offset] & 0xFF) | ((extra[offset + 1] & 0xFF) << 8);
            int size = (extra[offset + 2] & 0xFF) | ((extra[offset + 3] & 0xFF) << 8);
            if (offset + 4 + size > extra.length) {
                if (isAllZero(extra, offset, extra.length)) break;
                return extra;
            }
            if (id != ALIGN_EXTRA_ID && !(id == 0 && size == 0)) {
                out.write(extra, offset, 4 + size);
            }
            offset += 4 + size;
        }
        if (offset < extra.length && !isAllZero(extra, offset, extra.length)) {
            return extra;
        }
        return out.toByteArray();
    }

    /** Removes every extra block with {@code strippedId}; malformed extras are kept as-is. */
    private static byte[] stripExtraBlocks(@NonNull byte[] extra, int strippedId) {
        if (extra.length < 4) return extra;
        ByteArrayOutputStream out = new ByteArrayOutputStream(extra.length);
        int offset = 0;
        while (offset + 4 <= extra.length) {
            int id = (extra[offset] & 0xFF) | ((extra[offset + 1] & 0xFF) << 8);
            int size = (extra[offset + 2] & 0xFF) | ((extra[offset + 3] & 0xFF) << 8);
            if (offset + 4 + size > extra.length) return extra; // malformed: keep as is
            if (id != strippedId) out.write(extra, offset, 4 + size);
            offset += 4 + size;
        }
        if (offset != extra.length) return extra; // trailing garbage: keep as is
        return out.toByteArray();
    }

    /** True when an extra-field block contains a ZIP64 extended-information field (0x0001). */
    static boolean containsZip64Extra(@NonNull byte[] extra) {
        int offset = 0;
        while (offset + 4 <= extra.length) {
            int id = (extra[offset] & 0xFF) | ((extra[offset + 1] & 0xFF) << 8);
            int size = (extra[offset + 2] & 0xFF) | ((extra[offset + 3] & 0xFF) << 8);
            if (id == 0x0001) return true;
            offset += 4 + size;
        }
        return false;
    }

    /**
     * Writes the incrementally updated ZIP/APK to {@code targetZip} (can be a different file or
     * atomically swapped into {@code sourceZip}), copying untouched compressed payloads verbatim
     * without decompressing or recompressing them.
     */
    public void commitTo(@NonNull File targetZip) throws IOException {
        // Reject unsupported archives (duplicate names, incomplete directory,
        // colliding renames) before truncating or creating any output, so the
        // caller can fall back with the source archive untouched.
        try {
            validateSupportedForCommit();
        } catch (IOException failure) {
            for (PendingWrite pw : replacements.values()) pw.deleteTemp();
            throw failure;
        }

        File tempOut = targetZip.equals(sourceZip)
                ? File.createTempFile("inc_zip_", ".tmp", targetZip.getParentFile())
                : targetZip;

        List<ZipEntryRecord> finalDirectory = new ArrayList<>();
        boolean committed = false;
        try {
            try (RandomAccessFile srcRaf = sourceZip.exists() ? new RandomAccessFile(sourceZip, "r") : null;
                 FileOutputStream fos = new FileOutputStream(tempOut)) {
                long cursor = 0L;
                byte[] copyBuf = new byte[65536];

                for (ZipEntryRecord rec : existing.values()) {
                    if (deleted.contains(rec.name)) continue;
                    String effectiveName = renames.getOrDefault(rec.name, rec.name);
                    if (replacements.containsKey(effectiveName) || replacements.containsKey(rec.name)) {
                        continue;
                    }
                    if (srcRaf == null) continue;

                    byte[] nameBytes = effectiveName.getBytes(StandardCharsets.UTF_8);
                    // Names are always written as UTF-8 (decoded via ZipCharset
                    // at read time), so the UTF-8 flag must be set alongside the
                    // UTF-8 bytes in both headers; strip the data-descriptor
                    // bit since the LFH carries exact sizes.
                    int cleanFlags = (rec.flags & ~FLAG_DATA_DESCRIPTOR) | FLAG_UTF8;
                    // A renamed entry's Unicode Path extra still carries the old
                    // name; drop it so no header disagrees with the new name.
                    boolean renamed = !effectiveName.equals(rec.name);
                    byte[] centralExtra = renamed
                            ? stripExtraBlocks(rec.extra, EXTRA_UNICODE_PATH) : rec.extra;
                    byte[] sourceLocalExtra = renamed
                            ? stripExtraBlocks(rec.localExtra, EXTRA_UNICODE_PATH) : rec.localExtra;
                    // Entries can land at a new offset (an earlier entry was
                    // deleted/replaced, or this entry was renamed), so any
                    // alignment padding copied from the source local extra may
                    // now be the wrong size: strip and recompute it.
                    byte[] localExtra = alignedLocalExtra(sourceLocalExtra, nameBytes.length,
                            cursor, alignmentFor(effectiveName, rec.method));
                    byte[] lfh = buildLocalFileHeader(
                            rec.versionNeeded, cleanFlags, rec.method, rec.modTime, rec.modDate,
                            rec.crc32, rec.compressedSize, rec.uncompressedSize, nameBytes, localExtra);
                    long newLocalOffset = cursor;
                    fos.write(lfh);
                    cursor += lfh.length;

                    srcRaf.seek(rec.dataOffset);
                    long remaining = rec.compressedSize;
                    while (remaining > 0) {
                        int toRead = (int) Math.min(copyBuf.length, remaining);
                        int n = srcRaf.read(copyBuf, 0, toRead);
                        if (n < 0) throw new IOException("Unexpected EOF copying ZIP entry: " + rec.name);
                        fos.write(copyBuf, 0, n);
                        cursor += n;
                        remaining -= n;
                    }

                    finalDirectory.add(new ZipEntryRecord(
                            effectiveName, rec.versionMadeBy, rec.versionNeeded, cleanFlags,
                            rec.method, rec.modTime, rec.modDate, rec.crc32,
                            rec.compressedSize, rec.uncompressedSize, rec.internalAttrs,
                            rec.externalAttrs, newLocalOffset, newLocalOffset + lfh.length,
                            centralExtra, localExtra, rec.comment));
                }

                for (PendingWrite pw : replacements.values()) {
                    byte[] nameBytes = pw.name.getBytes(StandardCharsets.UTF_8);
                    int flags = FLAG_UTF8;
                    byte[] localExtra = alignedLocalExtra(new byte[0], nameBytes.length,
                            cursor, alignmentFor(pw.name, pw.method));
                    byte[] lfh = buildLocalFileHeader(
                            20, flags, pw.method, 0, 0x5421,
                            pw.crc32, pw.compressedSize, pw.uncompressedSize, nameBytes, localExtra);
                    long newLocalOffset = cursor;
                    fos.write(lfh);
                    cursor += lfh.length;
                    pw.writePayload(fos);
                    cursor += pw.compressedSize;

                    finalDirectory.add(new ZipEntryRecord(
                            pw.name, 20, 20, flags, pw.method, 0, 0x5421, pw.crc32,
                            pw.compressedSize, pw.uncompressedSize, 0, 0L,
                            newLocalOffset, newLocalOffset + lfh.length, new byte[0], localExtra, new byte[0]));
                }

                long cdOffset = cursor;
                long cdSize = 0L;
                for (ZipEntryRecord rec : finalDirectory) {
                    byte[] cdh = buildCentralDirHeader(rec);
                    fos.write(cdh);
                    cdSize += cdh.length;
                }
                byte[] eocd = buildEocd(finalDirectory.size(), cdSize, cdOffset);
                fos.write(eocd);
            }

            if (!tempOut.equals(targetZip)) replaceTarget(tempOut, targetZip);
            committed = true;
        } finally {
            for (PendingWrite pw : replacements.values()) pw.deleteTemp();
            if (!committed && !tempOut.equals(targetZip)) {
                // Never leave a half-written archive behind; the source archive is
                // still intact and the caller can fall back to another writer.
                //noinspection ResultOfMethodCallIgnored
                tempOut.delete();
            }
        }
    }

    /**
     * Replaces {@code target} with {@code newFile} without deleting the only copy first: the
     * existing archive is moved aside, the replacement is renamed into place, and the backup is
     * restored if the second rename fails.
     */
    private static void replaceTarget(@NonNull File newFile, @NonNull File target) throws IOException {
        if (!newFile.exists()) throw new IOException("Updated ZIP was not written: " + newFile);
        if (!target.exists()) {
            if (!newFile.renameTo(target)) {
                throw new IOException("Failed to rename temp ZIP to: " + target);
            }
            return;
        }
        File backup = File.createTempFile(target.getName() + "_", ".bak", target.getParentFile());
        //noinspection ResultOfMethodCallIgnored
        backup.delete();
        if (!target.renameTo(backup)) {
            throw new IOException("Failed to move aside existing ZIP: " + target);
        }
        if (!newFile.renameTo(target)) {
            //noinspection ResultOfMethodCallIgnored
            backup.renameTo(target);
            throw new IOException("Failed to rename temp ZIP to: " + target);
        }
        //noinspection ResultOfMethodCallIgnored
        backup.delete();
    }

    @NonNull
    public Map<String, ZipEntryRecord> getExistingEntries() {
        return existing;
    }

    private void readCentralDirectory() throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(sourceZip, "r")) {
            long fileLen = raf.length();
            if (fileLen < 22) throw new IOException("Not a valid ZIP file");

            long searchStart = Math.max(0L, fileLen - 65557L);
            int bufLen = (int) (fileLen - searchStart);
            byte[] tail = new byte[bufLen];
            raf.seek(searchStart);
            raf.readFully(tail);

            int eocdPos = -1;
            for (int i = bufLen - 22; i >= 0; i--) {
                if ((tail[i] & 0xFF) == 0x50
                        && (tail[i + 1] & 0xFF) == 0x4B
                        && (tail[i + 2] & 0xFF) == 0x05
                        && (tail[i + 3] & 0xFF) == 0x06) {
                    eocdPos = i;
                    break;
                }
            }
            if (eocdPos < 0) throw new IOException("EOCD record not found");

            ByteBuffer eocdBuf = ByteBuffer.wrap(tail, eocdPos, 22).slice().order(ByteOrder.LITTLE_ENDIAN);
            eocdBuf.position(10);
            int totalEntries = eocdBuf.getShort() & 0xFFFF;
            long cdSize = eocdBuf.getInt() & 0xFFFFFFFFL;
            long cdOffset = eocdBuf.getInt() & 0xFFFFFFFFL;

            byte[] cdBytes = new byte[(int) cdSize];
            raf.seek(cdOffset);
            raf.readFully(cdBytes);

            ByteBuffer cd = ByteBuffer.wrap(cdBytes).order(ByteOrder.LITTLE_ENDIAN);
            int parsedEntries = 0;
            for (int i = 0; i < totalEntries && cd.remaining() >= 46; i++) {
                int sig = cd.getInt();
                if (sig != CDH_SIG) break;
                int vMade = cd.getShort() & 0xFFFF;
                int vNeed = cd.getShort() & 0xFFFF;
                int flags = cd.getShort() & 0xFFFF;
                int method = cd.getShort() & 0xFFFF;
                int modTime = cd.getShort() & 0xFFFF;
                int modDate = cd.getShort() & 0xFFFF;
                long crc = cd.getInt() & 0xFFFFFFFFL;
                long compSize = cd.getInt() & 0xFFFFFFFFL;
                long uncompSize = cd.getInt() & 0xFFFFFFFFL;
                int nameLen = cd.getShort() & 0xFFFF;
                int extraLen = cd.getShort() & 0xFFFF;
                int commentLen = cd.getShort() & 0xFFFF;
                cd.getShort(); // diskStart
                int intAttrs = cd.getShort() & 0xFFFF;
                long extAttrs = cd.getInt() & 0xFFFFFFFFL;
                long lfhOffset = cd.getInt() & 0xFFFFFFFFL;

                byte[] nameBytes = new byte[nameLen];
                cd.get(nameBytes);
                byte[] extraBytes = new byte[extraLen];
                cd.get(extraBytes);
                byte[] commentBytes = new byte[commentLen];
                cd.get(commentBytes);

                raf.seek(lfhOffset + 26);
                byte[] lfhLens = new byte[4];
                raf.readFully(lfhLens);
                ByteBuffer lb = ByteBuffer.wrap(lfhLens).order(ByteOrder.LITTLE_ENDIAN);
                int lfhNameLen = lb.getShort() & 0xFFFF;
                int lfhExtraLen = lb.getShort() & 0xFFFF;
                long dataOffset = lfhOffset + 30L + lfhNameLen + lfhExtraLen;

                byte[] localExtraBytes = new byte[lfhExtraLen];
                raf.seek(lfhOffset + 30L + lfhNameLen);
                raf.readFully(localExtraBytes);

                // Honour the UTF-8 flag (and the codebase's legacy-charset
                // heuristic for unflagged names) instead of decoding every
                // name as UTF-8, which irreversibly mangles legacy names into
                // U+FFFD. Names are re-encoded as UTF-8 on write, with the
                // UTF-8 flag set in both headers.
                String name = ZipCharset.decodeName(nameBytes, (flags & FLAG_UTF8) != 0);
                ZipEntryRecord record = new ZipEntryRecord(
                        name, vMade, vNeed, flags, method, modTime, modDate,
                        crc, compSize, uncompSize, intAttrs, extAttrs,
                        lfhOffset, dataOffset, extraBytes, localExtraBytes, commentBytes);
                if (existing.put(name, record) != null) {
                    duplicateEntryNames = true;
                    duplicateEntryName = name;
                }
                parsedEntries++;
            }
            if (parsedEntries != totalEntries) incompleteCentralDirectory = true;
        }
    }

    @NonNull
    private static byte[] deflateRaw(@NonNull byte[] input) {
        Deflater deflater = new Deflater(Deflater.DEFAULT_COMPRESSION, true);
        deflater.setInput(input);
        deflater.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream(input.length);
        byte[] buf = new byte[8192];
        while (!deflater.finished()) {
            int n = deflater.deflate(buf);
            if (n > 0) out.write(buf, 0, n);
        }
        deflater.end();
        return out.toByteArray();
    }

    @NonNull
    private static byte[] buildLocalFileHeader(int versionNeeded, int flags, int method,
                                               int modTime, int modDate, long crc32,
                                               long compSize, long uncompSize,
                                               @NonNull byte[] nameBytes, @NonNull byte[] extra) {
        ByteBuffer bb = ByteBuffer.allocate(30 + nameBytes.length + extra.length)
                .order(ByteOrder.LITTLE_ENDIAN);
        bb.putInt(LFH_SIG);
        bb.putShort((short) versionNeeded);
        bb.putShort((short) flags);
        bb.putShort((short) method);
        bb.putShort((short) modTime);
        bb.putShort((short) modDate);
        bb.putInt((int) crc32);
        bb.putInt((int) compSize);
        bb.putInt((int) uncompSize);
        bb.putShort((short) nameBytes.length);
        bb.putShort((short) extra.length);
        bb.put(nameBytes);
        bb.put(extra);
        return bb.array();
    }

    @NonNull
    private static byte[] buildCentralDirHeader(@NonNull ZipEntryRecord r) {
        byte[] nameBytes = r.name.getBytes(StandardCharsets.UTF_8);
        ByteBuffer bb = ByteBuffer.allocate(46 + nameBytes.length + r.extra.length + r.comment.length)
                .order(ByteOrder.LITTLE_ENDIAN);
        bb.putInt(CDH_SIG);
        bb.putShort((short) r.versionMadeBy);
        bb.putShort((short) r.versionNeeded);
        bb.putShort((short) r.flags);
        bb.putShort((short) r.method);
        bb.putShort((short) r.modTime);
        bb.putShort((short) r.modDate);
        bb.putInt((int) r.crc32);
        bb.putInt((int) r.compressedSize);
        bb.putInt((int) r.uncompressedSize);
        bb.putShort((short) nameBytes.length);
        bb.putShort((short) r.extra.length);
        bb.putShort((short) r.comment.length);
        bb.putShort((short) 0);
        bb.putShort((short) r.internalAttrs);
        bb.putInt((int) r.externalAttrs);
        bb.putInt((int) r.localHeaderOffset);
        bb.put(nameBytes);
        bb.put(r.extra);
        bb.put(r.comment);
        return bb.array();
    }

    @NonNull
    private static byte[] buildEocd(int entryCount, long cdSize, long cdOffset) {
        ByteBuffer bb = ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN);
        bb.putInt(EOCD_SIG);
        bb.putShort((short) 0);
        bb.putShort((short) 0);
        bb.putShort((short) entryCount);
        bb.putShort((short) entryCount);
        bb.putInt((int) cdSize);
        bb.putInt((int) cdOffset);
        bb.putShort((short) 0);
        return bb.array();
    }
}

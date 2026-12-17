package io.github.abdurazaaqmohammed.utils;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;

public final class ApkZipAlignUtil {

    private ApkZipAlignUtil() {
    }

    private static final int ALIGN_RES_ARSC = 4;
    /** Extra-field header id used for alignment padding (same as zipalign). */
    private static final int ALIGN_EXTRA_ID = 0xd935;

    private static final int SIG_LOCAL = 0x04034b50;
    private static final int SIG_CENTRAL = 0x02014b50;
    private static final int SIG_EOCD = 0x06054b50;
    private static final long SIG_ZIP64_LOCATOR = 0x07064b50L;
    private static final long SIG_ZIP64_EOCD = 0x06064b50L;
    private static final int EXTRA_ZIP64 = 0x0001;
    private static final int SIG_DATA_DESC = 0x08074b50;
    private static final int FLAG_DESCRIPTOR = 0x08;
    private static final int FLAG_UTF8 = 0x800;

    /**
     * Entries Android actually requires uncompressed: the manifest and the resource
     * table (4-byte aligned, checked separately). res/ payload files follow the same
     * compression rules as any other entry - Play-delivered APKs deflate them too -
     * so the optimizer paths are not forced to inflate them.
     */
    public static boolean mustStore(String name) {
        if (name == null) return false;
        return name.equals("AndroidManifest.xml")
                || name.equals("resources.arsc");
    }

    /**
     * Entries that mmap consumers read straight out of the APK and therefore
     * must stay STORED with 16KB-aligned data (see alignFor). Used by both the
     * aligner and the optimizers so the two sides cannot drift apart.
     */
    public static boolean requiresMmapAlignment(String name) {
        if (name == null) return false;
        return (name.startsWith("lib/") || name.startsWith("assets/"))
                && name.endsWith(".so")
                || name.startsWith("assets/") && name.endsWith("/origin.apk");
    }

    private static int alignFor(String name, int method) {
        if (name.equals("resources.arsc")) return ALIGN_RES_ARSC;
        // Xposed-patcher engines embed their native libs under assets/ and mmap
        // them straight out of the APK (base.apk!/...), which needs 16384-aligned
        // stored entries on Android 15+ 16KB-page devices (also satisfies 4KB devices).
        if (method == 0 && requiresMmapAlignment(name)) return 16384;
        return 0;
    }

    public static boolean ensureInstallable(File apk) throws IOException {
        String issue = installIssue(apk);
        if (issue == null) return false;
        File tmp = new File(apk.getParentFile(), apk.getName() + ".align" + System.nanoTime() + ".tmp");
        try {
            rebuild(apk, tmp);
            String stillBad = installIssue(tmp);
            if (stillBad != null) {
                throw new IOException("Could not make " + apk.getName() + " installable: " + stillBad);
            }
            replaceFile(tmp, apk);
            return true;
        } finally {
            try {
                tmp.delete();
            } catch (Exception ignored) {
            }
        }
    }

    public static String installIssue(File apk) {
        try {
            List<CDEntry> entries = readCentralDirectory(apk);
            try (RandomAccessFile raf = new RandomAccessFile(apk, "r")) {
                for (CDEntry e : entries) {
                    String name = e.name();
                    if (e.isDir) continue;
                    if (mustStore(name) && e.method != 0) {
                        return name + " is compressed, must be STORED";
                    }
                    if (name.equals("resources.arsc")) {
                        if (e.method != 0) return "resources.arsc is compressed, must be STORED";
                        LocalHeader lh = readLocalHeader(raf, e.localOffset);
                        long dataOff = e.localOffset + lh.headerLen;
                        if (dataOff % ALIGN_RES_ARSC != 0) {
                            return "resources.arsc data at offset " + dataOff
                                    + " is not 4-byte aligned";
                        }
                    }
                    // Page-aligned stored native libraries are required when the
                    // installer mmaps them (extractNativeLibs=false); unaligned libs
                    // fail with INSTALL_FAILED_NO_MATCHING_ABIS res=-113.
                    int align = alignFor(name, e.method);
                    if (align > 0 && e.method == 0) {
                        LocalHeader lh = readLocalHeader(raf, e.localOffset);
                        long dataOff = e.localOffset + lh.headerLen;
                        if (dataOff % align != 0) {
                            return name + " data at offset " + dataOff
                                    + " is not " + align + "-byte aligned";
                        }
                    }
                }
            }
            return null;
        } catch (Exception e) {
            return "unreadable zip: " + e.getMessage();
        }
    }

    // ------------------------------------------------------------------
    // rebuild
    // ------------------------------------------------------------------

    private static void rebuild(File src, File dst) throws IOException {
        List<CDEntry> entries = readCentralDirectory(src);
        try (RandomAccessFile raf = new RandomAccessFile(src, "r");
             CountingOut out = new CountingOut(new FileOutputStream(dst))) {
            List<CDEntry> outEntries = new ArrayList<>(entries.size());
            for (CDEntry e : entries) {
                String name = e.name();
                if (e.isDir) {
                    long off = out.pos;
                    copyBytes(raf, e.localOffset, out, e.localHeaderLen(raf));
                    CDEntry n = e.copy();
                    n.localOffset = off;
                    outEntries.add(n);
                    continue;
                }
                boolean wantStore = mustStore(name);
                boolean isStored = e.method == 0;
                int align = alignFor(name, e.method);
                if (wantStore && !isStored) {
                    outEntries.add(convertToStored(raf, e, out));
                } else if (align > 0 && isStored) {
                    outEntries.add(rewriteStored(raf, e, out, align));
                } else {
                    outEntries.add(rawCopyEntry(raf, e, out));
                }
            }
            long cdOffset = out.pos;
            writeCentralDirectory(out, outEntries);
            writeEndOfCentralDirectory(out, outEntries, cdOffset, readArchiveComment(src));
        }
    }

    private static CDEntry rawCopyEntry(RandomAccessFile raf, CDEntry e, CountingOut out) throws IOException {
        LocalHeader lh = readLocalHeader(raf, e.localOffset);
        long off = out.pos;
        int utf8Bit = ((e.flags | lh.flags) & FLAG_UTF8);
        boolean headerMismatch = (lh.flags & FLAG_UTF8) != (e.flags & FLAG_UTF8)
                || !Arrays.equals(lh.name, e.name);
        if (headerMismatch) {
            int lhFlags = (lh.flags & ~FLAG_UTF8) | utf8Bit;
            writeLocalHeader(out, e, lh.method, lh.crc, lh.compSize, lh.uncompSize, lhFlags, e.name, lh.extra);
        } else {
            copyBytes(raf, e.localOffset, out, lh.headerLen);
        }
        long dataLen = e.compSize;
        copyBytes(raf, e.localOffset + lh.headerLen, out, dataLen);
        if ((lh.flags & FLAG_DESCRIPTOR) != 0) {
            copyBytes(raf, e.localOffset + lh.headerLen + dataLen, out, descriptorLen(raf, e.localOffset + lh.headerLen + dataLen));
        }
        CDEntry n = e.copy();
        n.localOffset = off;
        if (headerMismatch) {
            n.flags = (e.flags & ~FLAG_UTF8) | utf8Bit;
        }
        return n;
    }

    private static CDEntry rewriteStored(RandomAccessFile raf, CDEntry e, CountingOut out, int align) throws IOException {
        LocalHeader lh = readLocalHeader(raf, e.localOffset);
        if ((lh.flags & FLAG_DESCRIPTOR) != 0) {
            return materializeStored(e, lh, out, streamOf(raf, e, lh), align);
        }
        byte[] baseExtra = stripAlignBlocks(lh.extra);
        int utf8Bit = ((e.flags | lh.flags) & FLAG_UTF8);
        byte[] nameBytes = e.name;
        long headerLen0 = 30L + nameBytes.length + baseExtra.length;
        long dataOff0 = out.pos + headerLen0;
        long pad = align > 0 ? (align - (dataOff0 % align)) % align : 0;
        byte[] extra = appendAlignBlock(baseExtra, pad, align);
        int flags = (lh.flags & ~(FLAG_DESCRIPTOR | FLAG_UTF8)) | utf8Bit;
        long off = out.pos;
        writeLocalHeader(out, e, 0, lh.crc, e.compSize, e.compSize, flags, nameBytes, extra);
        copyBytes(raf, e.localOffset + lh.headerLen, out, e.compSize);
        assertAligned(dataOff0, extra.length - baseExtra.length, align, e.name());
        CDEntry n = e.copy();
        n.localOffset = off;
        n.flags = flags;
        // Central-directory extra must stay as the ORIGINAL central extra
        // (Gradle leaves it empty for .so; padding belongs only in the local
        // header). Copying the local align blob into central makes malformed
        // (ID=0) central extras and breaks PackageInstaller on some ROMs
        // ("Failed to extract native libraries") + other strict parsers.
        return n;
    }

    private static CDEntry convertToStored(RandomAccessFile raf, CDEntry e, CountingOut out) throws IOException {
        LocalHeader lh = readLocalHeader(raf, e.localOffset);
        CRC32 crc = new CRC32();
        long size = 0;
        try (InputStream in = streamOf(raf, e, lh)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) != -1) {
                crc.update(buf, 0, n);
                size += n;
            }
        }
        if (size > 0xFFFFFFFFL) throw new IOException(e.name() + " too large for STORED");
        byte[] extra = new byte[0];
        long headerLen0 = 30L + lh.name.length;
        long dataOff0 = out.pos + headerLen0;
        int align = alignFor(e.name(), 0);
        long pad = align > 0 ? (align - (dataOff0 % align)) % align : 0;
        extra = appendAlignBlock(extra, pad, align);
        int flags = (lh.flags & ~FLAG_DESCRIPTOR) | FLAG_UTF8;
        long off = out.pos;
        writeLocalHeader(out, e, 0, (int) crc.getValue(), size, size, flags, lh.name, extra);
        try (InputStream in = streamOf(raf, e, lh)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        }
        assertAligned(dataOff0, extra.length, align, e.name());
        CDEntry n = e.copy();
        n.localOffset = off;
        n.method = 0;
        n.needVer = 10;
        n.flags = flags;
        n.crc = (int) crc.getValue();
        n.compSize = size;
        n.uncompSize = size;
        return n;
    }

    private static CDEntry materializeStored(CDEntry e, LocalHeader lh,
                                             CountingOut out, InputStream data, int align) throws IOException {
        CRC32 crc = new CRC32();
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] tmp = new byte[65536];
        int n;
        while ((n = data.read(tmp)) != -1) {
            crc.update(tmp, 0, n);
            buf.write(tmp, 0, n);
        }
        data.close();
        byte[] bytes = buf.toByteArray();
        byte[] baseExtra = stripAlignBlocks(lh.extra);
        long headerLen0 = 30L + lh.name.length + baseExtra.length;
        long dataOff0 = out.pos + headerLen0;
        long pad = align > 0 ? (align - (dataOff0 % align)) % align : 0;
        byte[] extra = appendAlignBlock(baseExtra, pad, align);
        int flags = (lh.flags & ~FLAG_DESCRIPTOR) | FLAG_UTF8;
        long off = out.pos;
        writeLocalHeader(out, e, 0, (int) crc.getValue(), bytes.length, bytes.length, flags, lh.name, extra);
        out.write(bytes);
        assertAligned(dataOff0, extra.length - baseExtra.length, align, e.name());
        CDEntry out_e = e.copy();
        out_e.localOffset = off;
        out_e.method = 0;
        out_e.needVer = 10;
        out_e.flags = flags;
        out_e.crc = (int) crc.getValue();
        out_e.compSize = bytes.length;
        out_e.uncompSize = bytes.length;
        return out_e;
    }

    private static InputStream streamOf(RandomAccessFile raf, CDEntry e, LocalHeader lh) throws IOException {
        long dataPos = e.localOffset + lh.headerLen;
        if (lh.method == 0) {
            return new BoundedRafStream(raf, dataPos, e.compSize);
        }
        if (lh.method == 8) {
            return new InflaterInputStream(new BoundedRafStream(raf, dataPos, e.compSize), new Inflater(true));
        }
        throw new IOException(e.name() + ": unsupported method " + lh.method);
    }

    private static final class CDEntry {
        int madeBy, needVer, flags, method, time, date;
        int crc;
        long compSize, uncompSize, localOffset;
        int internalAttr;
        long externalAttr;
        byte[] name, extra, comment;
        boolean isDir;

        String name() {
            return new String(name, ((flags & FLAG_UTF8) != 0) ? StandardCharsets.UTF_8 : StandardCharsets.US_ASCII);
        }

        CDEntry copy() {
            CDEntry n = new CDEntry();
            n.madeBy = madeBy;
            n.needVer = needVer;
            n.flags = flags;
            n.method = method;
            n.time = time;
            n.date = date;
            n.crc = crc;
            n.compSize = compSize;
            n.uncompSize = uncompSize;
            n.localOffset = localOffset;
            n.internalAttr = internalAttr;
            n.externalAttr = externalAttr;
            n.name = name;
            n.extra = extra;
            n.comment = comment;
            n.isDir = isDir;
            return n;
        }

        long localHeaderLen(RandomAccessFile raf) throws IOException {
            return readLocalHeader(raf, localOffset).headerLen;
        }
    }

    private static final class LocalHeader {
        int flags;
        int method;
        int time;
        int date;
        int crc;
        long compSize;
        long uncompSize;
        byte[] name;
        byte[] extra;
        long headerLen;
    }

    private static LocalHeader readLocalHeader(RandomAccessFile raf, long off) throws IOException {
        raf.seek(off);
        byte[] h = new byte[30];
        raf.readFully(h);
        if (readU32(h, 0) != SIG_LOCAL) throw new IOException("Bad local header at " + off);
        LocalHeader lh = new LocalHeader();
        lh.flags = readU16(h, 6);
        lh.method = readU16(h, 8);
        lh.time = readU16(h, 10);
        lh.date = readU16(h, 12);
        lh.crc = (int) readU32(h, 14);
        lh.compSize = readU32(h, 18);
        lh.uncompSize = readU32(h, 22);
        int nameLen = readU16(h, 26);
        int extraLen = readU16(h, 28);
        // file position is now exactly off+30 where the name starts
        lh.name = new byte[nameLen];
        raf.readFully(lh.name);
        lh.extra = new byte[extraLen];
        raf.readFully(lh.extra);
        lh.headerLen = 30L + nameLen + extraLen;
        if (lh.method != 0 && lh.method != 8 && !(lh.compSize == 0 && lh.uncompSize == 0)) {
            throw new IOException("Unsupported method " + lh.method);
        }
        return lh;
    }

    private static long descriptorLen(RandomAccessFile raf, long pos) throws IOException {
        raf.seek(pos);
        byte[] b = new byte[4];
        raf.readFully(b);
        return readU32(b, 0) == SIG_DATA_DESC ? 16 : 12;
    }

    private static boolean startsWithSig(RandomAccessFile raf, long offset, long sig) throws IOException {
        if (offset < 0 || offset + 4 > raf.length()) return false;
        raf.seek(offset);
        byte[] b = new byte[4];
        raf.readFully(b);
        return readU32(b, 0) == sig;
    }

    private static int findEocdOffset(RandomAccessFile raf, byte[] tail, long searchStart, int searchLen) throws IOException {
        for (int i = searchLen - 22; i >= 0; i--) {
            if (readU32(tail, i) != SIG_EOCD) continue;
            int commentLen = readU16(tail, i + 20);
            if (i + 22 + commentLen != searchLen) continue;
            long cdCount = readU16(tail, i + 10);
            long cdSize = readU32(tail, i + 12);
            long cdOff = readU32(tail, i + 16);
            if (cdCount == 0 || cdOff == 0xFFFFFFFFL || startsWithSig(raf, cdOff, SIG_CENTRAL)) {
                return i;
            }
            long expectedCdOff = (searchStart + i) - cdSize;
            if (expectedCdOff >= 0 && startsWithSig(raf, expectedCdOff, SIG_CENTRAL)) {
                return i;
            }
        }
        // Fallback when extra trailing bytes exist after EOCD comment (ignore fake SIG_EOCD inside comments)
        for (int i = searchLen - 22; i >= 0; i--) {
            if (readU32(tail, i) != SIG_EOCD) continue;
            int commentLen = readU16(tail, i + 20);
            if (i + 22 + commentLen > searchLen) continue;
            long cdCount = readU16(tail, i + 10);
            long cdSize = readU32(tail, i + 12);
            long cdOff = readU32(tail, i + 16);
            if (cdCount == 0 || cdOff == 0xFFFFFFFFL || startsWithSig(raf, cdOff, SIG_CENTRAL)) {
                return i;
            }
            long expectedCdOff = (searchStart + i) - cdSize;
            if (expectedCdOff >= 0 && startsWithSig(raf, expectedCdOff, SIG_CENTRAL)) {
                return i;
            }
        }
        return -1;
    }

    private static void applyZip64ExtraIfNeeded(CDEntry e) {
        boolean needUncomp = e.uncompSize == 0xFFFFFFFFL;
        boolean needComp = e.compSize == 0xFFFFFFFFL;
        boolean needOffset = e.localOffset == 0xFFFFFFFFL;
        if (!needUncomp && !needComp && !needOffset) return;
        byte[] extra = e.extra;
        if (extra == null || extra.length < 4) return;
        int pos = 0;
        while (pos + 4 <= extra.length) {
            int id = readU16(extra, pos);
            int size = readU16(extra, pos + 2);
            pos += 4;
            if (pos + size > extra.length) break;
            if (id == EXTRA_ZIP64) {
                int p = pos;
                if (needUncomp && p + 8 <= pos + size) {
                    e.uncompSize = readU64(extra, p);
                    p += 8;
                }
                if (needComp && p + 8 <= pos + size) {
                    e.compSize = readU64(extra, p);
                    p += 8;
                }
                if (needOffset && p + 8 <= pos + size) {
                    e.localOffset = readU64(extra, p);
                }
                return;
            }
            pos += size;
        }
    }

    private static List<CDEntry> readCentralDirectory(File apk) throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(apk, "r")) {
            long fileLen = raf.length();
            if (fileLen < 22) throw new IOException("EOCD not found (file too small)");
            long searchStart = Math.max(0, fileLen - (22 + 65535 + 256));
            int searchLen = (int) (fileLen - searchStart);
            byte[] tail = new byte[searchLen];
            raf.seek(searchStart);
            raf.readFully(tail);
            int eocd = findEocdOffset(raf, tail, searchStart, searchLen);
            if (eocd < 0) throw new IOException("EOCD not found");
            long eocdAbs = searchStart + eocd;
            long cdCount = readU16(tail, eocd + 10);
            long cdSize = readU32(tail, eocd + 12);
            long cdOff = readU32(tail, eocd + 16);
            long zip64EocdOff = -1L;
            if ((cdCount == 0xFFFF || cdSize == 0xFFFFFFFFL || cdOff == 0xFFFFFFFFL) && eocdAbs >= 20) {
                raf.seek(eocdAbs - 20);
                byte[] loc = new byte[20];
                raf.readFully(loc);
                if (readU32(loc, 0) != SIG_ZIP64_LOCATOR) {
                    throw new IOException("Zip64 locator missing");
                }
                zip64EocdOff = readU64(loc, 8);
                if (zip64EocdOff < 0 || zip64EocdOff + 56 > fileLen) {
                    throw new IOException("Bad Zip64 EOCD offset");
                }
                raf.seek(zip64EocdOff);
                byte[] z64 = new byte[56];
                raf.readFully(z64);
                if (readU32(z64, 0) != SIG_ZIP64_EOCD) {
                    throw new IOException("Bad Zip64 EOCD header");
                }
                cdCount = readU64(z64, 32);
                cdSize = readU64(z64, 40);
                cdOff = readU64(z64, 48);
            }
            long cdEnd = zip64EocdOff >= 0 ? zip64EocdOff : eocdAbs;
            long expectedCdOff = cdEnd - cdSize;
            long delta = expectedCdOff - cdOff;
            long offsetDelta = 0L;
            if (cdCount > 0 && !startsWithSig(raf, cdOff, SIG_CENTRAL)) {
                if (delta != 0 && expectedCdOff >= 0 && startsWithSig(raf, expectedCdOff, SIG_CENTRAL)) {
                    cdOff = expectedCdOff;
                    offsetDelta = delta;
                }
            }
            List<CDEntry> list = new ArrayList<>((int) Math.min(cdCount, 100000));
            long pos = cdOff;
            for (long i = 0; i < cdCount; i++) {
                raf.seek(pos);
                byte[] h = new byte[46];
                raf.readFully(h);
                if (readU32(h, 0) != SIG_CENTRAL) throw new IOException("Bad central entry at " + pos);
                CDEntry e = new CDEntry();
                e.madeBy = readU16(h, 4);
                e.needVer = readU16(h, 6);
                e.flags = readU16(h, 8);
                e.method = readU16(h, 10);
                e.time = readU16(h, 12);
                e.date = readU16(h, 14);
                e.crc = (int) readU32(h, 16);
                e.compSize = readU32(h, 20);
                e.uncompSize = readU32(h, 24);
                int nameLen = readU16(h, 28);
                int extraLen = readU16(h, 30);
                int commentLen = readU16(h, 32);
                e.internalAttr = readU16(h, 36);
                e.externalAttr = readU32(h, 38);
                e.localOffset = readU32(h, 42);
                e.name = new byte[nameLen];
                raf.readFully(e.name);
                e.extra = new byte[extraLen];
                raf.readFully(e.extra);
                e.comment = new byte[commentLen];
                raf.readFully(e.comment);
                applyZip64ExtraIfNeeded(e);
                if (offsetDelta != 0) {
                    e.localOffset += offsetDelta;
                } else if (delta > 0 && !startsWithSig(raf, e.localOffset, SIG_LOCAL)
                        && startsWithSig(raf, e.localOffset + delta, SIG_LOCAL)) {
                    e.localOffset += delta;
                }
                String nm = e.name();
                e.isDir = nm.endsWith("/");
                pos = pos + 46 + nameLen + extraLen + commentLen;
                if (pos > fileLen) throw new IOException("Central directory overruns file");
                list.add(e);
            }
            return list;
        }
    }

    private static byte[] readArchiveComment(File apk) throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(apk, "r")) {
            long fileLen = raf.length();
            if (fileLen < 22) return new byte[0];
            long searchStart = Math.max(0, fileLen - (22 + 65535 + 256));
            int searchLen = (int) (fileLen - searchStart);
            byte[] tail = new byte[searchLen];
            raf.seek(searchStart);
            raf.readFully(tail);
            int eocd = findEocdOffset(raf, tail, searchStart, searchLen);
            if (eocd >= 0) {
                int commentLen = Math.min(readU16(tail, eocd + 20), searchLen - (eocd + 22));
                if (commentLen > 0) {
                    byte[] comment = new byte[commentLen];
                    System.arraycopy(tail, eocd + 22, comment, 0, commentLen);
                    return comment;
                }
            }
        }
        return new byte[0];
    }

    private static void writeLocalHeader(CountingOut out, CDEntry e, int method, int crc,
                                         long compSize, long uncompSize, int flags,
                                         byte[] name, byte[] extra) throws IOException {
        if (compSize > 0xFFFFFFFFL || uncompSize > 0xFFFFFFFFL) {
            throw new IOException(e.name() + ": too large (Zip64 unsupported)");
        }
        writeU32(out, SIG_LOCAL);
        writeU16(out, method == 0 ? 10 : 20);
        writeU16(out, flags);
        writeU16(out, method);
        writeU16(out, e.time);
        writeU16(out, e.date);
        writeU32(out, crc & 0xFFFFFFFFL);
        writeU32(out, compSize);
        writeU32(out, uncompSize);
        writeU16(out, name.length);
        writeU16(out, extra.length);
        out.write(name);
        out.write(extra);
    }

    private static void writeCentralDirectory(CountingOut out, List<CDEntry> entries) throws IOException {
        for (CDEntry e : entries) {
            writeU32(out, SIG_CENTRAL);
            writeU16(out, e.madeBy);
            writeU16(out, e.needVer);
            writeU16(out, e.flags);
            writeU16(out, e.method);
            writeU16(out, e.time);
            writeU16(out, e.date);
            writeU32(out, e.crc & 0xFFFFFFFFL);
            writeU32(out, e.compSize);
            writeU32(out, e.uncompSize);
            writeU16(out, e.name.length);
            writeU16(out, e.extra.length);
            writeU16(out, e.comment.length);
            writeU16(out, 0); // disk start
            writeU16(out, e.internalAttr);
            writeU32(out, e.externalAttr);
            writeU32(out, e.localOffset);
            out.write(e.name);
            out.write(e.extra);
            out.write(e.comment);
        }
    }

    private static void writeEndOfCentralDirectory(CountingOut out, List<CDEntry> entries,
                                                   long cdOffset, byte[] comment) throws IOException {
        if (entries.size() > 0xFFFF) throw new IOException("Too many entries (Zip64 unsupported)");
        long cdSize = out.pos - cdOffset;
        writeU32(out, SIG_EOCD);
        writeU16(out, 0);
        writeU16(out, 0);
        writeU16(out, entries.size());
        writeU16(out, entries.size());
        writeU32(out, cdSize);
        writeU32(out, cdOffset);
        writeU16(out, comment.length);
        out.write(comment);
    }

    private static boolean allZero(byte[] b, int from, int to) {
        for (int i = from; i < to; i++) {
            if (b[i] != 0) return false;
        }
        return true;
    }

    private static byte[] stripAlignBlocks(byte[] extra) {
        if (extra == null || extra.length == 0) return new byte[0];
        if (allZero(extra, 0, extra.length)) return new byte[0];
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream(extra.length);
            int pos = 0;
            while (pos + 4 <= extra.length) {
                int id = readU16(extra, pos);
                int size = readU16(extra, pos + 2);
                if (pos + 4 + size > extra.length) {
                    if (allZero(extra, pos, extra.length)) break;
                    return extra; // malformed: keep as is
                }
                if (id != ALIGN_EXTRA_ID && !(id == 0 && size == 0)) {
                    bos.write(extra, pos, 4 + size);
                }
                pos += 4 + size;
            }
            if (pos < extra.length && !allZero(extra, pos, extra.length)) {
                return extra; // trailing non-zero garbage: keep as is
            }
            return bos.toByteArray();
        } catch (Exception ex) {
            return extra;
        }
    }

    private static byte[] appendAlignBlock(byte[] baseExtra, long pad, int align) throws IOException {
        if (pad == 0) return baseExtra;
        int step = align <= 0 ? 4 : align;
        long ext = pad;
        while (ext < 6) ext += step;
        ByteArrayOutputStream bos = new ByteArrayOutputStream(baseExtra.length + (int) ext);
        bos.write(baseExtra);
        writeU16(bos, ALIGN_EXTRA_ID);
        writeU16(bos, (int) (ext - 4));
        writeU16(bos, step);
        for (long i = 6; i < ext; i++) bos.write(0);
        return bos.toByteArray();
    }

    private static void assertAligned(long dataOff0, long extBytes, int align, String name) throws IOException {
        if (align <= 0) return;
        if ((dataOff0 + extBytes) % align != 0) {
            throw new IOException("Alignment math failed for " + name);
        }
    }

    public interface ProgressCallback {
        void onEntry(int done, int total, String name) throws IOException;
    }

    public static void rebuildApk(File inputApk, File outputApk,
                                  Map<String, File> replacements,
                                  Map<String, Integer> methods,
                                  Map<String, File> additions,
                                  Set<String> skip) throws IOException {
        rebuildApk(inputApk, outputApk, replacements, methods, additions, skip, null);
    }

    public static void rebuildApk(File inputApk, File outputApk,
                                  Map<String, File> replacements,
                                  Map<String, Integer> methods,
                                  Map<String, File> additions,
                                  Set<String> skip,
                                  ProgressCallback progress) throws IOException {
        List<CDEntry> entries = readCentralDirectory(inputApk);
        int totalEntries = entries.size();
        int processed = 0;
        List<File> tmps = new ArrayList<>();
        try (RandomAccessFile raf = new RandomAccessFile(inputApk, "r");
             CountingOut out = new CountingOut(new FileOutputStream(outputApk))) {
            List<CDEntry> outEntries = new ArrayList<>(entries.size()
                    + (additions == null ? 0 : additions.size()));
            for (CDEntry e : entries) {
                processed++;
                String name = e.name();
                if (progress != null) progress.onEntry(processed, totalEntries, name);
                if (e.isDir) continue;
                if (skip != null && skip.contains(name)) continue;
                if (replacements != null && replacements.containsKey(name)) {
                    int method = methods != null && methods.containsKey(name)
                            ? methods.get(name) : e.method;
                    if (method != 0 && method != 8) method = 8;
                    if (mustStore(name)) method = 0;
                    outEntries.add(writeFileEntry(out, name, replacements.get(name), method,
                            e.time, e.date, outputApk.getParentFile(), tmps));
                    continue;
                }
                boolean wantStore = mustStore(name);
                boolean isStored = e.method == 0;
                int align = alignFor(name, e.method);
                if (wantStore && !isStored) {
                    outEntries.add(convertToStored(raf, e, out));
                } else if (align > 0 && isStored) {
                    outEntries.add(rewriteStored(raf, e, out, align));
                } else {
                    outEntries.add(rawCopyEntry(raf, e, out));
                }
            }
            if (additions != null) {
                int[] now = dosTime(System.currentTimeMillis());
                for (Map.Entry<String, File> a : additions.entrySet()) {
                    String name = a.getKey();
                    int method = methods != null && methods.containsKey(name) ? methods.get(name) : 8;
                    if (method != 0 && method != 8) method = 8;
                    if (mustStore(name)) method = 0;
                    outEntries.add(writeFileEntry(out, name, a.getValue(), method,
                            now[0], now[1], outputApk.getParentFile(), tmps));
                }
            }
            long cdOffset = out.pos;
            writeCentralDirectory(out, outEntries);
            writeEndOfCentralDirectory(out, outEntries, cdOffset, readArchiveComment(inputApk));
        } finally {
            for (File t : tmps) {
                try {
                    t.delete();
                } catch (Exception ignored) {
                }
            }
        }
        String issue = installIssue(outputApk);
        if (issue != null) throw new IOException("Rebuilt APK invalid: " + issue);
    }

    private static CDEntry writeFileEntry(CountingOut out, String name, File file, int method,
                                          int time, int date, File tmpDir,
                                          List<File> tmps) throws IOException {
        byte[] nameBytes = name.getBytes(StandardCharsets.UTF_8);
        int flags = 0;
        for (byte b : nameBytes) {
            if ((b & 0x80) != 0) {
                flags = FLAG_UTF8;
                break;
            }
        }
        int align = alignFor(name, method);
        if (method == 0) {
            long size = file.length();
            int crc = crcOfFile(file);
            byte[] extra = new byte[0];
            long dataOff0 = out.pos + 30 + nameBytes.length;
            long pad = align > 0 ? (align - (dataOff0 % align)) % align : 0;
            extra = appendAlignBlock(extra, pad, align);
            assertAligned(dataOff0, extra.length, align, name);
            long off = out.pos;
            CDEntry stub = new CDEntry();
            stub.time = time;
            stub.date = date;
            writeLocalHeader(out, stub, 0, crc, size, size, flags, nameBytes, extra);
            copyFileBytes(file, out);
            CDEntry n = new CDEntry();
            n.madeBy = (3 << 8) | 20;
            n.needVer = 10;
            n.flags = flags;
            n.method = 0;
            n.time = time;
            n.date = date;
            n.crc = crc;
            n.compSize = size;
            n.uncompSize = size;
            n.localOffset = off;
            n.internalAttr = 0;
            n.externalAttr = 0x81A40000L;
            n.name = nameBytes;
            n.extra = new byte[0];
            n.comment = new byte[0];
            n.isDir = false;
            return n;
        }
        File tmp = new File(tmpDir, ".deflate" + System.nanoTime() + ".tmp");
        tmps.add(tmp);
        CRC32 crc = new CRC32();
        try (InputStream in = new FileInputStream(file);
             FileOutputStream fos = new FileOutputStream(tmp);
             DeflaterOutputStream dos = new DeflaterOutputStream(fos,
                     new Deflater(Deflater.DEFAULT_COMPRESSION, true))) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) != -1) {
                crc.update(buf, 0, n);
                dos.write(buf, 0, n);
            }
            dos.finish();
        }
        long compSize = tmp.length();
        long off = out.pos;
        CDEntry stub = new CDEntry();
        stub.time = time;
        stub.date = date;
        writeLocalHeader(out, stub, 8, (int) crc.getValue(), compSize, file.length(), flags, nameBytes, new byte[0]);
        copyFileBytes(tmp, out);
        CDEntry n = new CDEntry();
        n.madeBy = (3 << 8) | 20;
        n.needVer = 20;
        n.flags = flags;
        n.method = 8;
        n.time = time;
        n.date = date;
        n.crc = (int) crc.getValue();
        n.compSize = compSize;
        n.uncompSize = file.length();
        n.localOffset = off;
        n.internalAttr = 0;
        n.externalAttr = 0100644 << 16;
        n.name = nameBytes;
        n.extra = new byte[0];
        n.comment = new byte[0];
        n.isDir = false;
        return n;
    }

    private static int crcOfFile(File file) throws IOException {
        CRC32 crc = new CRC32();
        try (InputStream in = new FileInputStream(file)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) != -1) crc.update(buf, 0, n);
        }
        return (int) crc.getValue();
    }

    private static void copyFileBytes(File file, OutputStream out) throws IOException {
        try (InputStream in = new FileInputStream(file)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        }
    }

    private static int[] dosTime(long millis) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(millis);
        int time = (cal.get(Calendar.HOUR_OF_DAY) << 11)
                | (cal.get(Calendar.MINUTE) << 5)
                | (cal.get(Calendar.SECOND) / 2);
        int date = ((cal.get(Calendar.YEAR) - 1980) << 9)
                | ((cal.get(Calendar.MONTH) + 1) << 5)
                | cal.get(Calendar.DAY_OF_MONTH);
        return new int[]{time, date};
    }

    private static void copyBytes(RandomAccessFile raf, long pos, OutputStream out, long len) throws IOException {
        raf.seek(pos);
        byte[] buf = new byte[65536];
        while (len > 0) {
            int n = raf.read(buf, 0, (int) Math.min(buf.length, len));
            if (n < 0) throw new IOException("Unexpected end of file");
            out.write(buf, 0, n);
            len -= n;
        }
    }

    private static void replaceFile(File tmp, File dst) throws IOException {
        if (dst.delete() || !dst.exists()) {
            if (tmp.renameTo(dst)) return;
        }
        // renameTo fallback: stream copy (Windows rename quirks)
        try (InputStream in = new FileInputStream(tmp);
             OutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        }
        tmp.delete();
    }

    // ------------------------------------------------------------------
    // tiny io helpers
    // ------------------------------------------------------------------

    private static final class CountingOut extends OutputStream {
        final OutputStream wrapped;
        long pos;

        CountingOut(OutputStream wrapped) {
            this.wrapped = wrapped;
        }

        public void write(int b) throws IOException {
            wrapped.write(b);
            pos++;
        }

        public void write(byte[] b, int off, int len) throws IOException {
            wrapped.write(b, off, len);
            pos += len;
        }

        public void flush() throws IOException {
            wrapped.flush();
        }

        public void close() throws IOException {
            wrapped.close();
        }
    }

    private static final class BoundedRafStream extends InputStream {
        private final RandomAccessFile raf;
        private long remaining;

        BoundedRafStream(RandomAccessFile raf, long pos, long len) throws IOException {
            this.raf = raf;
            raf.seek(pos);
            this.remaining = len;
        }

        public int read() throws IOException {
            if (remaining <= 0) return -1;
            int b = raf.read();
            if (b < 0) return -1;
            remaining--;
            return b;
        }

        public int read(byte[] b, int off, int len) throws IOException {
            if (remaining <= 0) return -1;
            int n = raf.read(b, off, (int) Math.min(len, remaining));
            if (n > 0) remaining -= n;
            return n;
        }
    }

    private static int readU16(byte[] b, int off) {
        return (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8);
    }

    private static long readU32(byte[] b, int off) {
        return ((b[off] & 0xFFL)) | ((b[off + 1] & 0xFFL) << 8)
                | ((b[off + 2] & 0xFFL) << 16) | ((b[off + 3] & 0xFFL) << 24);
    }

    private static long readU64(byte[] b, int off) {
        return (readU32(b, off)) | (readU32(b, off + 4) << 32);
    }

    private static void writeU16(OutputStream out, int v) throws IOException {
        out.write(v & 0xFF);
        out.write((v >>> 8) & 0xFF);
    }

    private static void writeU32(OutputStream out, long v) throws IOException {
        out.write((int) (v & 0xFF));
        out.write((int) ((v >>> 8) & 0xFF));
        out.write((int) ((v >>> 16) & 0xFF));
        out.write((int) ((v >>> 24) & 0xFF));
    }
}

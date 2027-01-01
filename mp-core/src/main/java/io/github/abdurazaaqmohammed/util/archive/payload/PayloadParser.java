package io.github.abdurazaaqmohammed.util.archive.payload;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * High-performance, zero-dependency parser for Android OTA payload.bin files.
 * Directly decodes protobuf DeltaArchiveManifest to discover all partitions and operations.
 */
public final class PayloadParser {

    public static final byte[] MAGIC = {'C', 'r', 'A', 'U'};

    private static final Map<String, PayloadInfo> infoCache = Collections.synchronizedMap(
            new LinkedHashMap<String, PayloadInfo>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, PayloadInfo> eldest) {
                    return size() > 16;
                }
            }
    );

    public static void invalidateCache(File file) {
        if (file != null) {
            infoCache.remove(file.getAbsolutePath());
        }
    }

    public static void clearCache() {
        infoCache.clear();
    }

    public static PayloadInfo getCached(String key) {
        return key == null ? null : infoCache.get(key);
    }

    public static void putCached(String key, PayloadInfo info) {
        if (key != null && info != null) {
            infoCache.put(key, info);
        }
    }

    public static class PayloadInfo {
        public final File file;
        public final long version;
        public final int blockSize;
        public final long manifestSize;
        public final long metadataSignatureSize;
        public final long dataOffsetBase;
        public final List<PayloadEntry> partitions;

        public PayloadInfo(File file, long version, int blockSize, long manifestSize,
                           long metadataSignatureSize, long dataOffsetBase, List<PayloadEntry> partitions) {
            this.file = file;
            this.version = version;
            this.blockSize = blockSize;
            this.manifestSize = manifestSize;
            this.metadataSignatureSize = metadataSignatureSize;
            this.dataOffsetBase = dataOffsetBase;
            this.partitions = partitions;
        }

        public long getTotalUncompressedSize() {
            long total = 0;
            for (PayloadEntry entry : partitions) {
                total += entry.size;
            }
            return total;
        }
    }

    private PayloadParser() {
    }

    public static boolean isPayload(byte[] head, int len) {
        return len >= 4 && head[0] == MAGIC[0] && head[1] == MAGIC[1] && head[2] == MAGIC[2] && head[3] == MAGIC[3];
    }

    public static boolean isPayload(InputStream in) {
        if (in == null) return false;
        try {
            byte[] magic = new byte[4];
            int n = in.read(magic);
            return isPayload(magic, n);
        } catch (Exception ignored) {
            return false;
        }
    }

    public static boolean isPayload(File file) {
        if (file == null || !file.isFile() || file.length() < 24) return false;
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            byte[] magic = new byte[4];
            raf.readFully(magic);
            return isPayload(magic, 4);
        } catch (Exception ignored) {
            return false;
        }
    }

    public static PayloadInfo parse(File file) throws IOException {
        if (file == null || !file.isFile()) {
            throw new IOException("File does not exist: " + file);
        }
        String key = file.getAbsolutePath() + ":" + file.lastModified() + ":" + file.length();
        PayloadInfo cached = infoCache.get(key);
        if (cached != null) return cached;

        try (InputStream in = new BufferedInputStream(new FileInputStream(file))) {
            PayloadInfo info = parse(in, file, 0);
            infoCache.put(key, info);
            return info;
        }
    }

    public static PayloadInfo parse(InputStream in, File fileRef) throws IOException {
        return parse(in, fileRef, 0);
    }

    public static PayloadInfo parse(InputStream in, File fileRef, long baseOffsetInContainer) throws IOException {
        byte[] magic = new byte[4];
        readFully(in, magic, 0, 4);
        if (magic[0] != MAGIC[0] || magic[1] != MAGIC[1] || magic[2] != MAGIC[2] || magic[3] != MAGIC[3]) {
            throw new IOException("Not a valid Android OTA payload: invalid CrAU magic");
        }

        byte[] header = new byte[16];
        readFully(in, header, 0, 16);
        long version = readLongBE(header, 0);
        long manifestSize = readLongBE(header, 8);
        long metadataSigSize = 0;
        long headerLen = 4 + 8 + 8;
        if (version >= 2) {
            byte[] sigBytes = new byte[4];
            readFully(in, sigBytes, 0, 4);
            metadataSigSize = readIntBE(sigBytes, 0) & 0xFFFFFFFFL;
            headerLen += 4;
        }

        if (manifestSize <= 0 || manifestSize > 64 * 1024 * 1024) {
            throw new IOException("Invalid manifest size: " + manifestSize);
        }

        byte[] manifestBytes = new byte[(int) manifestSize];
        readFully(in, manifestBytes, 0, (int) manifestSize);

        long dataOffsetBase = baseOffsetInContainer + headerLen + manifestSize + metadataSigSize;

        ByteBuffer buf = ByteBuffer.wrap(manifestBytes);
        int blockSize = 4096;
        List<PayloadEntry> partitions = new ArrayList<>();

        while (buf.hasRemaining()) {
            long tag = readVarint(buf);
            int fieldNum = (int) (tag >>> 3);
            int wireType = (int) (tag & 0x07);

            if (fieldNum == 3 && wireType == 0) { // block_size
                blockSize = (int) readVarint(buf);
            } else if (fieldNum == 13 && wireType == 2) { // repeated PartitionUpdate
                int len = (int) readVarint(buf);
                int limit = buf.position() + len;
                PayloadEntry entry = parsePartitionUpdate(buf, limit);
                if (entry != null) {
                    partitions.add(entry);
                }
                buf.position(limit);
            } else {
                skipField(buf, wireType);
            }
        }

        return new PayloadInfo(fileRef, version, blockSize, manifestSize, metadataSigSize, dataOffsetBase, partitions);
    }

    private static long readLongBE(byte[] b, int off) {
        return (((long) b[off] & 0xFF) << 56)
                | (((long) b[off + 1] & 0xFF) << 48)
                | (((long) b[off + 2] & 0xFF) << 40)
                | (((long) b[off + 3] & 0xFF) << 32)
                | (((long) b[off + 4] & 0xFF) << 24)
                | (((long) b[off + 5] & 0xFF) << 16)
                | (((long) b[off + 6] & 0xFF) << 8)
                | ((long) b[off + 7] & 0xFF);
    }

    private static int readIntBE(byte[] b, int off) {
        return ((b[off] & 0xFF) << 24)
                | ((b[off + 1] & 0xFF) << 16)
                | ((b[off + 2] & 0xFF) << 8)
                | (b[off + 3] & 0xFF);
    }

    private static void readFully(InputStream in, byte[] buf, int off, int len) throws IOException {
        int total = 0;
        while (total < len) {
            int r = in.read(buf, off + total, len - total);
            if (r < 0) throw new IOException("Unexpected end of payload stream");
            total += r;
        }
    }

    private static PayloadEntry parsePartitionUpdate(ByteBuffer buf, int limit) {
        String name = "";
        long size = 0;
        byte[] hash = null;
        List<PayloadEntry.InstallOp> ops = new ArrayList<>();

        while (buf.position() < limit) {
            long tag = readVarint(buf);
            int fieldNum = (int) (tag >>> 3);
            int wireType = (int) (tag & 0x07);

            if (fieldNum == 1 && wireType == 2) { // partition_name
                int len = (int) readVarint(buf);
                byte[] nb = new byte[len];
                buf.get(nb);
                name = new String(nb, StandardCharsets.UTF_8);
            } else if (fieldNum == 7 && wireType == 2) { // new_partition_info
                int len = (int) readVarint(buf);
                int infoLimit = buf.position() + len;
                while (buf.position() < infoLimit) {
                    long itag = readVarint(buf);
                    int ifn = (int) (itag >>> 3);
                    int iwt = (int) (itag & 0x07);
                    if (ifn == 1 && iwt == 0) {
                        size = readVarint(buf);
                    } else if (ifn == 2 && iwt == 2) {
                        int hlen = (int) readVarint(buf);
                        hash = new byte[hlen];
                        buf.get(hash);
                    } else {
                        skipField(buf, iwt);
                    }
                }
                buf.position(infoLimit);
            } else if (fieldNum == 8 && wireType == 2) { // repeated InstallOperation
                int len = (int) readVarint(buf);
                int opLimit = buf.position() + len;
                PayloadEntry.InstallOp op = parseInstallOp(buf, opLimit);
                if (op != null) {
                    ops.add(op);
                }
                buf.position(opLimit);
            } else {
                skipField(buf, wireType);
            }
        }

        if (name.isEmpty()) return null;
        PayloadEntry entry = new PayloadEntry(name, size, hash);
        for (PayloadEntry.InstallOp op : ops) {
            entry.operations.add(op);
            entry.compressionTypes.add(op.getTypeName());
        }
        return entry;
    }

    private static PayloadEntry.InstallOp parseInstallOp(ByteBuffer buf, int limit) {
        int type = 0;
        long dataOffset = 0;
        long dataLength = 0;
        List<PayloadEntry.Extent> extents = new ArrayList<>();

        while (buf.position() < limit) {
            long tag = readVarint(buf);
            int fieldNum = (int) (tag >>> 3);
            int wireType = (int) (tag & 0x07);

            if (fieldNum == 1 && wireType == 0) {
                type = (int) readVarint(buf);
            } else if (fieldNum == 2 && wireType == 0) {
                dataOffset = readVarint(buf);
            } else if (fieldNum == 3 && wireType == 0) {
                dataLength = readVarint(buf);
            } else if (fieldNum == 6 && wireType == 2) { // repeated Extent dst_extents
                int len = (int) readVarint(buf);
                int extLimit = buf.position() + len;
                PayloadEntry.Extent ext = parseExtent(buf, extLimit);
                if (ext != null) {
                    extents.add(ext);
                }
                buf.position(extLimit);
            } else {
                skipField(buf, wireType);
            }
        }

        PayloadEntry.InstallOp op = new PayloadEntry.InstallOp(type, dataOffset, dataLength);
        op.dstExtents.addAll(extents);
        return op;
    }

    private static PayloadEntry.Extent parseExtent(ByteBuffer buf, int limit) {
        long startBlock = 0;
        long numBlocks = 0;

        while (buf.position() < limit) {
            long tag = readVarint(buf);
            int fieldNum = (int) (tag >>> 3);
            int wireType = (int) (tag & 0x07);

            if (fieldNum == 1 && wireType == 0) {
                startBlock = readVarint(buf);
            } else if (fieldNum == 2 && wireType == 0) {
                numBlocks = readVarint(buf);
            } else {
                skipField(buf, wireType);
            }
        }
        return new PayloadEntry.Extent(startBlock, numBlocks);
    }

    private static long readVarint(ByteBuffer buf) {
        long result = 0;
        int shift = 0;
        while (buf.hasRemaining()) {
            byte b = buf.get();
            result |= (long) (b & 0x7F) << shift;
            if ((b & 0x80) == 0) {
                return result;
            }
            shift += 7;
            if (shift > 64) {
                break;
            }
        }
        return result;
    }

    private static void skipField(ByteBuffer buf, int wireType) {
        switch (wireType) {
            case 0: // Varint
                readVarint(buf);
                break;
            case 1: // 64-bit
                buf.position(buf.position() + 8);
                break;
            case 2: // Length-delimited
                int len = (int) readVarint(buf);
                buf.position(buf.position() + len);
                break;
            case 5: // 32-bit
                buf.position(buf.position() + 4);
                break;
            default:
                break;
        }
    }
}

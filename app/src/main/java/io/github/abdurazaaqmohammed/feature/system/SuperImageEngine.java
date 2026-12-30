package io.github.abdurazaaqmohammed.feature.system;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import io.github.abdurazaaqmohammed.util.hash.HashUtil;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/**
 * Pure-Java parser and streaming extractor for Android dynamic partition
 * ({@code super.img} / {@code liblp}) images. Zero native library overhead.
 */
public final class SuperImageEngine {

    public static final long LP_PARTITION_RESERVED_BYTES = 4096L;
    public static final long LP_METADATA_GEOMETRY_SIZE = 4096L;
    public static final long LP_SECTOR_SIZE = 512L;
    public static final int LP_METADATA_GEOMETRY_MAGIC = 0x616c4467;
    public static final int LP_METADATA_HEADER_MAGIC = 0x414C5030;
    public static final int LP_TARGET_TYPE_LINEAR = 0;
    public static final int LP_TARGET_TYPE_ZERO = 1;

    private static final int MIN_GEOMETRY_SIZE = 52;
    private static final int MIN_HEADER_SIZE = 128;
    private static final int MAX_METADATA_SIZE = 64 * 1024 * 1024;
    private static final int MAX_SLOT_COUNT = 16;
    private static final int IO_BUFFER_SIZE = 1024 * 1024;

    public interface ProgressCallback {
        void onProgress(long writtenBytes, long totalBytes);
    }

    public static final class Extent {
        public final long numSectors;
        public final int targetType;
        public final long targetData;
        public final int targetSource;

        public Extent(long numSectors, int targetType, long targetData, int targetSource) {
            this.numSectors = numSectors;
            this.targetType = targetType;
            this.targetData = targetData;
            this.targetSource = targetSource;
        }
    }

    public static final class LogicalPartition {
        public final String name;
        public final int attributes;
        public final int groupIndex;
        public final long sizeBytes;
        public final List<Extent> extents;

        public LogicalPartition(String name, int attributes, int groupIndex,
                                long sizeBytes, List<Extent> extents) {
            this.name = name;
            this.attributes = attributes;
            this.groupIndex = groupIndex;
            this.sizeBytes = sizeBytes;
            this.extents = extents;
        }

        public String getFileName() {
            return name.endsWith(".img") ? name : (name + ".img");
        }
    }

    public static final class SuperInfo {
        public final int majorVersion;
        public final int minorVersion;
        public final int slotIndex;
        public final int slotCount;
        public final int metadataMaxSize;
        public final int logicalBlockSize;
        public final List<LogicalPartition> partitions;

        public SuperInfo(int majorVersion, int minorVersion, int slotIndex, int slotCount,
                         int metadataMaxSize, int logicalBlockSize,
                         List<LogicalPartition> partitions) {
            this.majorVersion = majorVersion;
            this.minorVersion = minorVersion;
            this.slotIndex = slotIndex;
            this.slotCount = slotCount;
            this.metadataMaxSize = metadataMaxSize;
            this.logicalBlockSize = logicalBlockSize;
            this.partitions = partitions;
        }

        public long getTotalUncompressedSize() {
            long total = 0L;
            for (LogicalPartition p : partitions) total += p.sizeBytes;
            return total;
        }
    }

    private static final class Geometry {
        final int metadataMaxSize;
        final int slotCount;
        final int logicalBlockSize;

        Geometry(int metadataMaxSize, int slotCount, int logicalBlockSize) {
            this.metadataMaxSize = metadataMaxSize;
            this.slotCount = slotCount;
            this.logicalBlockSize = logicalBlockSize;
        }
    }

    private static final class TableDesc {
        final int offset;
        final int numEntries;
        final int entrySize;

        TableDesc(int offset, int numEntries, int entrySize) {
            this.offset = offset;
            this.numEntries = numEntries;
            this.entrySize = entrySize;
        }
    }

    private SuperImageEngine() {
    }

    /** Returns true when {@code file} starts with a valid liblp geometry magic. */
    public static boolean isSuperImage(File file) {
        if (file == null || !file.isFile()) return false;
        long minLen = LP_PARTITION_RESERVED_BYTES + LP_METADATA_GEOMETRY_SIZE * 2L;
        if (file.length() < minLen) return false;
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            byte[] buf = new byte[4];
            raf.seek(LP_PARTITION_RESERVED_BYTES);
            raf.readFully(buf);
            return readLeInt(buf, 0) == LP_METADATA_GEOMETRY_MAGIC;
        } catch (IOException ignored) {
            return false;
        }
    }

    /** Parses and checksum-verifies the liblp metadata inside a raw super image. */
    public static SuperInfo parse(File superFile) throws IOException {
        if (superFile == null || !superFile.isFile()) {
            throw new IOException("Super image does not exist: " + superFile);
        }
        try (RandomAccessFile raf = new RandomAccessFile(superFile, "r")) {
            Geometry geo = readGeometry(raf, LP_PARTITION_RESERVED_BYTES);
            if (geo == null) {
                geo = readGeometry(raf, LP_PARTITION_RESERVED_BYTES + LP_METADATA_GEOMETRY_SIZE);
            }
            if (geo == null) {
                throw new IOException("Invalid liblp geometry header or checksum");
            }

            long primaryBase = LP_PARTITION_RESERVED_BYTES + (2L * LP_METADATA_GEOMETRY_SIZE);
            long backupBase = primaryBase + ((long) geo.slotCount * geo.metadataMaxSize);
            for (int slot = 0; slot < geo.slotCount; slot++) {
                long slotOffset = primaryBase + ((long) slot * geo.metadataMaxSize);
                SuperInfo info = tryReadSlot(raf, slotOffset, slot, geo);
                if (info != null) return info;
            }
            for (int slot = 0; slot < geo.slotCount; slot++) {
                long slotOffset = backupBase + ((long) slot * geo.metadataMaxSize);
                SuperInfo info = tryReadSlot(raf, slotOffset, slot, geo);
                if (info != null) return info;
            }
            throw new IOException("No valid liblp metadata slot found in super image");
        }
    }

    /** Extracts one logical partition from a raw super image to {@code outFile}. */
    public static File extractPartition(File superFile, LogicalPartition partition, File outFile,
                                        ProgressCallback cb, TransferControl control) throws IOException {
        if (!validName(partition.name) || partition.sizeBytes <= 0) {
            throw new IOException("Invalid logical partition");
        }
        try (ImageOutput output = new ImageOutput(outFile)) {
            writePartition(superFile, partition, output.stage, cb, control);
            if (output.stage.length() != partition.sizeBytes) throw new IOException("Incomplete partition image");
            if (control != null) control.checkpoint();
            output.publish(outFile);
            return outFile;
        }
    }

    private static boolean validName(String name) {
        return name != null && !name.isEmpty() && name.indexOf('/') < 0 && name.indexOf('\\') < 0
                && name.indexOf(':') < 0 && name.indexOf('\0') < 0;
    }

    private static void writePartition(File superFile, LogicalPartition partition, File stage,
                                       ProgressCallback cb, TransferControl control) throws IOException {
        byte[] copyBuf = new byte[IO_BUFFER_SIZE];
        byte[] zeroBuf = new byte[IO_BUFFER_SIZE];
        long written = 0L;
        long total = partition.sizeBytes;
        long lastReport = 0L;

        try (RandomAccessFile src = new RandomAccessFile(superFile, "r");
             RandomAccessFile dst = new RandomAccessFile(stage, "rw")) {
            for (Extent ext : partition.extents) {
                if (control != null) control.checkpoint();
                if (ext.numSectors < 0 || ext.numSectors > (total - written) / LP_SECTOR_SIZE) {
                    throw new IOException("Invalid extent size for partition " + partition.name);
                }
                long byteCount = ext.numSectors * LP_SECTOR_SIZE;
                if (ext.targetType == LP_TARGET_TYPE_ZERO) {
                    long rem = byteCount;
                    while (rem > 0L) {
                        if (control != null) control.checkpoint();
                        int chunk = (int) Math.min(zeroBuf.length, rem);
                        dst.write(zeroBuf, 0, chunk);
                        rem -= chunk;
                        written += chunk;
                        if (cb != null && (written - lastReport >= IO_BUFFER_SIZE || written == total)) {
                            lastReport = written;
                            cb.onProgress(written, total);
                        }
                    }
                } else if (ext.targetType == LP_TARGET_TYPE_LINEAR) {
                    if (ext.targetSource != 0) {
                        throw new IOException("Multi-device super images are not supported "
                                + "(block device index " + ext.targetSource + ")");
                    }
                    if (ext.targetData < 0 || ext.targetData > Long.MAX_VALUE / LP_SECTOR_SIZE) {
                        throw new IOException("Invalid extent offset");
                    }
                    long srcOffset = ext.targetData * LP_SECTOR_SIZE;
                    if (srcOffset > src.length() - byteCount) {
                        throw new IOException("Extent out of bounds for partition " + partition.name);
                    }
                    src.seek(srcOffset);
                    long rem = byteCount;
                    while (rem > 0L) {
                        if (control != null) control.checkpoint();
                        int want = (int) Math.min(copyBuf.length, rem);
                        int r = src.read(copyBuf, 0, want);
                        if (r <= 0) {
                            throw new IOException("Unexpected EOF while extracting " + partition.name);
                        }
                        dst.write(copyBuf, 0, r);
                        rem -= r;
                        written += r;
                        if (cb != null && (written - lastReport >= IO_BUFFER_SIZE || written == total)) {
                            lastReport = written;
                            cb.onProgress(written, total);
                        }
                    }
                } else {
                    throw new IOException("Unknown liblp extent target type: " + ext.targetType);
                }
            }
            if (written != total) throw new IOException("Incomplete partition image");
        }
    }

    private static Geometry readGeometry(RandomAccessFile raf, long offset) {
        try {
            if (offset + LP_METADATA_GEOMETRY_SIZE > raf.length()) return null;
            byte[] block = new byte[(int) LP_METADATA_GEOMETRY_SIZE];
            raf.seek(offset);
            raf.readFully(block);
            if (readLeInt(block, 0) != LP_METADATA_GEOMETRY_MAGIC) return null;
            int structSize = readLeInt(block, 4);
            if (structSize < MIN_GEOMETRY_SIZE || structSize > LP_METADATA_GEOMETRY_SIZE) return null;

            byte[] expected = Arrays.copyOfRange(block, 8, 40);
            byte[] hashedInput = Arrays.copyOfRange(block, 0, structSize);
            Arrays.fill(hashedInput, 8, 40, (byte) 0);
            if (!Arrays.equals(expected, sha256(hashedInput))) return null;

            int maxSize = readLeInt(block, 40);
            int slotCount = readLeInt(block, 44);
            int logicalBlockSize = readLeInt(block, 48);
            if (maxSize <= MIN_HEADER_SIZE || maxSize > MAX_METADATA_SIZE) return null;
            if (slotCount <= 0 || slotCount > MAX_SLOT_COUNT) return null;
            return new Geometry(maxSize, slotCount, logicalBlockSize);
        } catch (IOException ignored) {
            return null;
        }
    }

    private static SuperInfo tryReadSlot(RandomAccessFile raf, long slotOffset,
                                         int slotIndex, Geometry geo) {
        try {
            if (slotOffset + MIN_HEADER_SIZE > raf.length()) return null;
            raf.seek(slotOffset);
            byte[] head = new byte[MIN_HEADER_SIZE];
            raf.readFully(head);
            if (readLeInt(head, 0) != LP_METADATA_HEADER_MAGIC) return null;

            ByteBuffer hb = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN);
            int major = hb.getShort(4) & 0xFFFF;
            int minor = hb.getShort(6) & 0xFFFF;
            int headerSize = hb.getInt(8);
            int tablesSize = hb.getInt(44);
            if (major != 10 || headerSize < MIN_HEADER_SIZE || headerSize > geo.metadataMaxSize) {
                return null;
            }
            if (tablesSize < 0 || (long) headerSize + tablesSize > geo.metadataMaxSize) {
                return null;
            }
            if (slotOffset + headerSize + tablesSize > raf.length()) return null;

            byte[] fullHeader = new byte[headerSize];
            raf.seek(slotOffset);
            raf.readFully(fullHeader);
            byte[] expectedHeaderHash = Arrays.copyOfRange(fullHeader, 12, 44);
            Arrays.fill(fullHeader, 12, 44, (byte) 0);
            if (!Arrays.equals(expectedHeaderHash, sha256(fullHeader))) return null;

            byte[] tables = new byte[tablesSize];
            raf.seek(slotOffset + headerSize);
            raf.readFully(tables);
            byte[] expectedTablesHash = Arrays.copyOfRange(head, 48, 80);
            if (!Arrays.equals(expectedTablesHash, sha256(tables))) return null;

            TableDesc partDesc = readDesc(hb, 80);
            TableDesc extDesc = readDesc(hb, 92);
            if (!descFits(partDesc, tables.length, 48) || !descFits(extDesc, tables.length, 24)) {
                return null;
            }

            List<Extent> allExtents = readExtents(tables, extDesc);
            List<LogicalPartition> partitions = readPartitions(tables, partDesc, allExtents);
            return new SuperInfo(major, minor, slotIndex, geo.slotCount,
                    geo.metadataMaxSize, geo.logicalBlockSize, partitions);
        } catch (IOException | ArithmeticException ignored) {
            return null;
        }
    }

    private static List<Extent> readExtents(byte[] tables, TableDesc desc) {
        List<Extent> out = new ArrayList<>(desc.numEntries);
        ByteBuffer bb = ByteBuffer.wrap(tables).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < desc.numEntries; i++) {
            int pos = desc.offset + (i * desc.entrySize);
            long numSectors = bb.getLong(pos);
            int targetType = bb.getInt(pos + 8);
            long targetData = bb.getLong(pos + 12);
            int targetSource = bb.getInt(pos + 20);
            out.add(new Extent(numSectors, targetType, targetData, targetSource));
        }
        return out;
    }

    private static List<LogicalPartition> readPartitions(byte[] tables, TableDesc desc,
                                                         List<Extent> allExtents) {
        List<LogicalPartition> out = new ArrayList<>();
        ByteBuffer bb = ByteBuffer.wrap(tables).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < desc.numEntries; i++) {
            int pos = desc.offset + (i * desc.entrySize);
            String name = readNullTermAscii(tables, pos, 36);
            int attrs = bb.getInt(pos + 36);
            int firstExt = bb.getInt(pos + 40);
            int numExt = bb.getInt(pos + 44);
            int groupIndex = desc.entrySize >= 52 ? bb.getInt(pos + 48) : 0;
            if (!validName(name) || firstExt < 0 || numExt < 0
                    || (long) firstExt + numExt > allExtents.size()) {
                continue;
            }
            List<Extent> extents = new ArrayList<>(numExt);
            long totalBytes = 0L;
            for (int e = 0; e < numExt; e++) {
                Extent ext = allExtents.get(firstExt + e);
                extents.add(ext);
                totalBytes = Math.addExact(totalBytes,
                        Math.multiplyExact(ext.numSectors, LP_SECTOR_SIZE));
            }
            if (totalBytes > 0L) {
                out.add(new LogicalPartition(name, attrs, groupIndex, totalBytes, extents));
            }
        }
        return out;
    }

    private static TableDesc readDesc(ByteBuffer bb, int offset) {
        return new TableDesc(bb.getInt(offset), bb.getInt(offset + 4), bb.getInt(offset + 8));
    }

    private static boolean descFits(TableDesc d, int tablesLen, int minEntrySize) {
        if (d.offset < 0 || d.numEntries < 0) return false;
        if (d.numEntries == 0) return true;
        if (d.entrySize < minEntrySize) return false;
        long end = (long) d.offset + ((long) d.numEntries * d.entrySize);
        return end <= tablesLen;
    }

    private static String readNullTermAscii(byte[] buf, int offset, int maxLen) {
        int end = offset;
        int limit = Math.min(buf.length, offset + maxLen);
        while (end < limit && buf[end] != 0) end++;
        return new String(buf, offset, end - offset, StandardCharsets.US_ASCII).trim();
    }

    private static int readLeInt(byte[] buf, int off) {
        return (buf[off] & 0xFF)
                | ((buf[off + 1] & 0xFF) << 8)
                | ((buf[off + 2] & 0xFF) << 16)
                | ((buf[off + 3] & 0xFF) << 24);
    }

    private static byte[] sha256(byte[] data) {
        MessageDigest md = HashUtil.newSha256();
        return md.digest(data);
    }
}

/** Stage image data beside the destination. Never replace an existing directory entry. */
final class ImageOutput implements AutoCloseable {
    final File stage;
    private boolean published;

    ImageOutput(File target) throws IOException {
        requireNew(target);
        File parent = target.getAbsoluteFile().getParentFile();
        if (parent == null || (!parent.isDirectory() && !parent.mkdirs())) {
            throw new IOException("Cannot create output directory: " + parent);
        }
        stage = File.createTempFile(".mp_image_", ".tmp", parent);
    }

    static void requireNew(File target) throws IOException {
        if (Files.exists(target.toPath(), LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Output already exists: " + target);
        }
    }

    void publish(File target) throws IOException {
        publish(stage, target);
        published = true;
    }

    static void publish(File file, File target) throws IOException {
        if (!Files.isRegularFile(file.toPath(), LinkOption.NOFOLLOW_LINKS) || file.length() == 0) {
            throw new IOException("Missing or empty image: " + file);
        }
        Files.move(file.toPath(), target.toPath());
    }

    @Override public void close() throws IOException {
        if (!published) Files.deleteIfExists(stage.toPath());
    }
}

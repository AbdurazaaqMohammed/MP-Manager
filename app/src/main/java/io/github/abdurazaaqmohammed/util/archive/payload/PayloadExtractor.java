package io.github.abdurazaaqmohammed.util.archive.payload;

import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream;
import org.tukaani.xz.XZInputStream;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;

import io.github.abdurazaaqmohammed.util.archive.MpZstdInputStream;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;

/**
 * Extracts partition images (.img) from Android OTA payload.bin.
 * Handles RAW (REPLACE), XZ, BZIP2, ZSTD, and ZERO block operations.
 */
public final class PayloadExtractor {

    private PayloadExtractor() {
    }

    public static File extractPartition(File payloadFile, PayloadParser.PayloadInfo info,
                                        PayloadEntry entry, File outputDir,
                                        ProgressManager pm) throws IOException {
        if (!outputDir.exists()) {
            outputDir.mkdirs();
        }
        File outFile = new File(outputDir, entry.getFileName());
        return extractPartitionToFile(payloadFile, info, entry, outFile, pm);
    }

    public static File extractPartitionToFile(File payloadFile, PayloadParser.PayloadInfo info,
                                              PayloadEntry entry, File outFile,
                                              ProgressManager pm) throws IOException {
        File parent = outFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }

        try (RandomAccessFile src = new RandomAccessFile(payloadFile, "r");
             RandomAccessFile dst = new RandomAccessFile(outFile, "rw")) {
            extractPartitionCore(src, dst, info.blockSize, info.dataOffsetBase, entry, pm);
        } catch (IOException | RuntimeException e) {
            if (TransferCancelledException.isCancellation(e) || (pm != null && pm.isCancelling())) {
                //noinspection ResultOfMethodCallIgnored
                if (outFile.exists()) outFile.delete();
            }
            throw e;
        }
        return outFile;
    }

    public static File extractPartitionFromZip(File zipFile, String payloadZipEntryPath,
                                               PayloadParser.PayloadInfo info, PayloadEntry entry,
                                               File outFile, ProgressManager pm) throws IOException {
        File parent = outFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }

        String cleanPath = payloadZipEntryPath.startsWith("/") ? payloadZipEntryPath.substring(1) : payloadZipEntryPath;
        net.lingala.zip4j.model.FileHeader fh = null;
        try (net.lingala.zip4j.ZipFile zf = ZipCompat.openZip(zipFile)) {
            fh = zf.getFileHeader(cleanPath);
        }

        try {
            if (fh != null && fh.getCompressionMethod() == net.lingala.zip4j.model.enums.CompressionMethod.STORE) {
                long localHeaderOffset = fh.getOffsetLocalHeader();
                long payloadDataStartInZip;
                try (RandomAccessFile raf = new RandomAccessFile(zipFile, "r")) {
                    raf.seek(localHeaderOffset);
                    byte[] lhdr = new byte[30];
                    raf.readFully(lhdr);
                    int nameLen = (lhdr[26] & 0xFF) | ((lhdr[27] & 0xFF) << 8);
                    int extraLen = (lhdr[28] & 0xFF) | ((lhdr[29] & 0xFF) << 8);
                    payloadDataStartInZip = localHeaderOffset + 30 + nameLen + extraLen;
                }

                try (RandomAccessFile src = new RandomAccessFile(zipFile, "r");
                     RandomAccessFile dst = new RandomAccessFile(outFile, "rw")) {
                    extractPartitionCore(src, dst, info.blockSize, payloadDataStartInZip + info.dataOffsetBase, entry, pm);
                }
            } else {
                extractPartitionFromZipStream(zipFile, cleanPath, info, entry, outFile, pm);
            }
            return outFile;
        } catch (IOException | RuntimeException e) {
            if (TransferCancelledException.isCancellation(e) || (pm != null && pm.isCancelling())) {
                //noinspection ResultOfMethodCallIgnored
                if (outFile.exists()) outFile.delete();
            }
            throw e;
        }
    }

    private static void extractPartitionCore(RandomAccessFile src, RandomAccessFile dst,
                                             int blockSize, long dataOffsetBase,
                                             PayloadEntry entry, ProgressManager pm) throws IOException {
        dst.setLength(0);
        if (blockSize <= 0) blockSize = 4096;
        long totalOps = entry.operations.size();
        long processedOps = 0;
        byte[] zeroBlock = new byte[blockSize];

        for (PayloadEntry.InstallOp op : entry.operations) {
            if (pm != null) pm.control().checkpoint();

            if (op.type == PayloadEntry.InstallOp.TYPE_ZERO) {
                for (PayloadEntry.Extent ext : op.dstExtents) {
                    dst.seek(ext.startBlock * blockSize);
                    for (long b = 0; b < ext.numBlocks; b++) {
                        dst.write(zeroBlock);
                    }
                }
            } else if (op.dataLength > 0) {
                long fileOffset = dataOffsetBase + op.dataOffset;
                src.seek(fileOffset);
                byte[] data = new byte[(int) op.dataLength];
                src.readFully(data);

                byte[] decompressed = decompress(op.type, data);

                int offset = 0;
                for (PayloadEntry.Extent ext : op.dstExtents) {
                    dst.seek(ext.startBlock * blockSize);
                    int bytesToWrite = (int) Math.min(ext.numBlocks * blockSize, decompressed.length - offset);
                    if (bytesToWrite > 0) {
                        dst.write(decompressed, offset, bytesToWrite);
                        offset += bytesToWrite;
                    }
                }
            }

            processedOps++;
            if (pm != null && totalOps > 0) {
                pm.setProgress((int) processedOps, (int) totalOps);
            }
        }

        if (entry.size > 0) {
            dst.setLength(entry.size);
        }
    }

    private static void extractPartitionFromZipStream(File zipFile, String cleanPath,
                                                      PayloadParser.PayloadInfo info, PayloadEntry entry,
                                                      File outFile, ProgressManager pm) throws IOException {
        int blockSize = info.blockSize > 0 ? info.blockSize : 4096;
        long totalOps = entry.operations.size();
        long processedOps = 0;
        byte[] zeroBlock = new byte[blockSize];

        try (RandomAccessFile dst = new RandomAccessFile(outFile, "rw")) {
            dst.setLength(0);
            InputStream is = null;
            long currentStreamPos = 0;
            try {
                for (PayloadEntry.InstallOp op : entry.operations) {
                    if (pm != null) pm.control().checkpoint();
                    if (op.type == PayloadEntry.InstallOp.TYPE_ZERO) {
                        for (PayloadEntry.Extent ext : op.dstExtents) {
                            dst.seek(ext.startBlock * blockSize);
                            for (long b = 0; b < ext.numBlocks; b++) {
                                dst.write(zeroBlock);
                            }
                        }
                    } else if (op.dataLength > 0) {
                        long targetOffset = info.dataOffsetBase + op.dataOffset;
                        if (is == null || targetOffset < currentStreamPos) {
                            if (is != null) is.close();
                            is = ZipCompat.openEntry(zipFile, cleanPath);
                            currentStreamPos = 0;
                        }
                        long toSkip = targetOffset - currentStreamPos;
                        while (toSkip > 0) {
                            long skipped = is.skip(toSkip);
                            if (skipped <= 0) {
                                if (is.read() == -1) throw new IOException("Premature EOF in payload stream");
                                skipped = 1;
                            }
                            toSkip -= skipped;
                            currentStreamPos += skipped;
                        }
                        byte[] data = new byte[(int) op.dataLength];
                        int r = 0;
                        while (r < data.length) {
                            int n = is.read(data, r, data.length - r);
                            if (n < 0) throw new IOException("Premature EOF in payload stream");
                            r += n;
                        }
                        currentStreamPos += op.dataLength;

                        byte[] decompressed = decompress(op.type, data);
                        int offset = 0;
                        for (PayloadEntry.Extent ext : op.dstExtents) {
                            dst.seek(ext.startBlock * blockSize);
                            int bytesToWrite = (int) Math.min(ext.numBlocks * blockSize, decompressed.length - offset);
                            if (bytesToWrite > 0) {
                                dst.write(decompressed, offset, bytesToWrite);
                                offset += bytesToWrite;
                            }
                        }
                    }
                    processedOps++;
                    if (pm != null && totalOps > 0) {
                        pm.setProgress((int) processedOps, (int) totalOps);
                    }
                }
            } finally {
                if (is != null) is.close();
            }
            if (entry.size > 0) {
                dst.setLength(entry.size);
            }
        }
    }

    private static byte[] decompress(int type, byte[] data) throws IOException {
        switch (type) {
            case PayloadEntry.InstallOp.TYPE_REPLACE:
                return data;
            case PayloadEntry.InstallOp.TYPE_REPLACE_BZ:
                try (InputStream is = new BZip2CompressorInputStream(new ByteArrayInputStream(data))) {
                    return readAllBytes(is);
                }
            case PayloadEntry.InstallOp.TYPE_REPLACE_XZ:
                try (InputStream is = new XZInputStream(new ByteArrayInputStream(data))) {
                    return readAllBytes(is);
                }
            case PayloadEntry.InstallOp.TYPE_REPLACE_ZSTD:
                try (InputStream is = new MpZstdInputStream(new ByteArrayInputStream(data))) {
                    return readAllBytes(is);
                }
            case PayloadEntry.InstallOp.TYPE_DISCARD:
                return new byte[0];
            default:
                throw new IOException("Unsupported incremental OTA operation type: " + type);
        }
    }

    private static byte[] readAllBytes(InputStream is) throws IOException {
        byte[] buf = new byte[64 * 1024];
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        int r;
        while ((r = is.read(buf)) != -1) {
            baos.write(buf, 0, r);
        }
        return baos.toByteArray();
    }
}

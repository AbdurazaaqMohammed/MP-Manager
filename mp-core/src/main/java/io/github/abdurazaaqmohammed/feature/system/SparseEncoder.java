package io.github.abdurazaaqmohammed.feature.system;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

import io.github.abdurazaaqmohammed.util.io.TransferControl;

/**
 * Pure-Java streaming Android Sparse Image v1.0 encoder ({@code 0xED26FF3A}).
 * Emits {@code RAW} and {@code DONT_CARE} chunks so zero-filled regions stay
 * compact and match {@link SystemImageEngine#unsparseToStream}.
 */
public final class SparseEncoder {

    private static final int SPARSE_MAGIC = 0xED26FF3A;
    private static final short MAJOR_VERSION = 1;
    private static final short MINOR_VERSION = 0;
    private static final short FILE_HEADER_SIZE = 28;
    private static final short CHUNK_HEADER_SIZE = 12;
    private static final short CHUNK_RAW = (short) 0xCAC1;
    private static final short CHUNK_DONT_CARE = (short) 0xCAC3;
    private static final long MAX_RAW_CHUNK_BYTES = 64L * 1024L * 1024L;

    public interface ProgressCallback {
        void onProgress(long processedBytes, long totalBytes);
    }

    private SparseEncoder() {
    }

    public static void rawToSparse(File rawFile, File sparseFile, int blockSize,
                                   ProgressCallback cb, TransferControl control) throws IOException {
        if (rawFile == null || !rawFile.isFile()) {
            throw new IOException("Raw image does not exist: " + rawFile);
        }
        if (blockSize <= 0 || blockSize % 4 != 0 || blockSize > 1024 * 1024) {
            throw new IOException("Invalid sparse block size: " + blockSize);
        }

        long rawLen = rawFile.length();
        long totalBlocks = (rawLen + blockSize - 1L) / blockSize;
        if (totalBlocks <= 0L || totalBlocks > 0xFFFFFFFFL) {
            throw new IOException("Unsupported raw image size for sparse format: " + rawLen);
        }

        try (ImageOutput output = new ImageOutput(sparseFile)) {
            encode(rawFile, output.stage, blockSize, rawLen, totalBlocks, cb, control);
            SystemImageEngine.validateSparseImage(output.stage);
            if (control != null) control.checkpoint();
            output.publish(sparseFile);
        }
    }

    private static void encode(File rawFile, File sparseFile, int blockSize, long rawLen,
                               long totalBlocks, ProgressCallback cb, TransferControl control) throws IOException {
        long maxRawBlocks = Math.max(1L, MAX_RAW_CHUNK_BYTES / blockSize);
        byte[] block = new byte[blockSize];
        ByteBuffer hdrBuf = ByteBuffer.allocate(CHUNK_HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN);

        int totalChunks = 0;
        long pendingKind = -1;
        long pendingBlocks = 0;
        long pendingHeaderPos = 0;
        long lastReported = 0;

        try (RandomAccessFile src = new RandomAccessFile(rawFile, "r");
             RandomAccessFile dst = new RandomAccessFile(sparseFile, "rw")) {
            dst.write(new byte[FILE_HEADER_SIZE]);

            for (long blk = 0; blk < totalBlocks; blk++) {
                if (control != null) control.checkpoint();
                long pos = blk * blockSize;
                int toRead = (int) Math.min(blockSize, rawLen - pos);
                if (toRead < blockSize) Arrays.fill(block, (byte) 0);
                src.readFully(block, 0, toRead);

                boolean zero = isAllZero(block);
                long kind = zero ? CHUNK_DONT_CARE : CHUNK_RAW;

                boolean flush = pendingBlocks > 0 && (kind != pendingKind
                        || (pendingKind == CHUNK_RAW && pendingBlocks >= maxRawBlocks));
                if (flush) {
                    if (pendingKind == CHUNK_DONT_CARE) {
                        pendingHeaderPos = dst.getFilePointer();
                        dst.write(new byte[CHUNK_HEADER_SIZE]);
                    }
                    finalizeChunk(dst, hdrBuf, (short) pendingKind, pendingBlocks, blockSize, pendingHeaderPos);
                    totalChunks++;
                    pendingBlocks = 0;
                }

                if (pendingBlocks == 0) {
                    pendingKind = kind;
                    if (kind == CHUNK_RAW) {
                        pendingHeaderPos = dst.getFilePointer();
                        dst.write(new byte[CHUNK_HEADER_SIZE]);
                    }
                }
                if (kind == CHUNK_RAW) {
                    dst.write(block, 0, blockSize);
                }
                pendingBlocks++;

                long done = Math.min(rawLen, pos + blockSize);
                if (cb != null && (done - lastReported >= 4L * 1024L * 1024L || done == rawLen)) {
                    lastReported = done;
                    cb.onProgress(done, rawLen);
                }
            }

            if (pendingBlocks > 0) {
                if (pendingKind == CHUNK_DONT_CARE) {
                    pendingHeaderPos = dst.getFilePointer();
                    dst.write(new byte[CHUNK_HEADER_SIZE]);
                }
                finalizeChunk(dst, hdrBuf, (short) pendingKind, pendingBlocks, blockSize, pendingHeaderPos);
                totalChunks++;
            }

            // Patch the file header with the final chunk count.
            ByteBuffer fileHdr = ByteBuffer.allocate(FILE_HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN);
            fileHdr.putInt(SPARSE_MAGIC);
            fileHdr.putShort(MAJOR_VERSION);
            fileHdr.putShort(MINOR_VERSION);
            fileHdr.putShort(FILE_HEADER_SIZE);
            fileHdr.putShort(CHUNK_HEADER_SIZE);
            fileHdr.putInt(blockSize);
            fileHdr.putInt((int) totalBlocks);
            fileHdr.putInt(totalChunks);
            fileHdr.putInt(0);
            dst.seek(0L);
            dst.write(fileHdr.array());
            if (src.length() != rawLen) throw new IOException("Raw image size changed during encoding");
        }
    }

    private static void finalizeChunk(RandomAccessFile dst, ByteBuffer hdrBuf, short type,
                                      long blocks, int blockSize, long headerPos) throws IOException {
        long endPos = dst.getFilePointer();
        long payload = type == CHUNK_RAW ? blocks * blockSize : 0L;
        hdrBuf.clear();
        hdrBuf.putShort(type);
        hdrBuf.putShort((short) 0);
        hdrBuf.putInt((int) blocks);
        hdrBuf.putInt((int) (CHUNK_HEADER_SIZE + payload));
        dst.seek(headerPos);
        dst.write(hdrBuf.array());
        dst.seek(endPos);
    }

    private static boolean isAllZero(byte[] block) {
        for (byte b : block) {
            if (b != 0) return false;
        }
        return true;
    }
}

package io.github.abdurazaaqmohammed.feature.payload;

import io.github.abdurazaaqmohammed.util.archive.payload.PayloadEntry;
import io.github.abdurazaaqmohammed.util.archive.payload.PayloadParser;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

public class PayloadParserCoreTest {

    @Test
    public void testMagicAndStreamingDetection() throws Exception {
        byte[] validMagic = new byte[]{'C', 'r', 'A', 'U'};
        assertTrue(PayloadParser.isPayload(validMagic, 4));
        assertTrue(PayloadParser.isPayload(new ByteArrayInputStream(validMagic)));

        byte[] invalidMagic = new byte[]{'P', 'K', 3, 4};
        assertFalse(PayloadParser.isPayload(invalidMagic, 4));
        assertFalse(PayloadParser.isPayload(new ByteArrayInputStream(invalidMagic)));
        assertFalse(PayloadParser.isPayload(new byte[0], 0));
        assertFalse(PayloadParser.isPayload((java.io.InputStream) null));
    }

    @Test
    public void testStreamingManifestParsing() throws Exception {
        byte[] bootData = "BOOT_PARTITION_RAW_DATA_12345678".getBytes(StandardCharsets.UTF_8);
        byte[] systemData = "SYSTEM_PARTITION_RAW_DATA_ABCDEFGH".getBytes(StandardCharsets.UTF_8);
        byte[] payloadBytes = buildSyntheticPayloadBytes(bootData, systemData);

        // 1. Parse directly from InputStream without a File!
        ByteArrayInputStream bais = new ByteArrayInputStream(payloadBytes);
        PayloadParser.PayloadInfo info = PayloadParser.parse(bais, null);

        assertNotNull(info);
        assertEquals(2L, info.version);
        assertEquals(4096, info.blockSize);
        assertEquals(2, info.partitions.size());

        PayloadEntry bootEntry = info.partitions.get(0);
        assertEquals("boot", bootEntry.name);
        assertEquals("boot.img", bootEntry.getFileName());
        assertEquals(bootData.length, bootEntry.size);
        assertEquals(1, bootEntry.operations.size());
        assertEquals(PayloadEntry.InstallOp.TYPE_REPLACE, bootEntry.operations.get(0).type);
        assertEquals("RAW", bootEntry.operations.get(0).getTypeName());
        assertEquals(bootData.length, bootEntry.operations.get(0).dataLength);

        PayloadEntry sysEntry = info.partitions.get(1);
        assertEquals("system", sysEntry.name);
        assertEquals("system.img", sysEntry.getFileName());
        assertEquals(systemData.length, sysEntry.size);
        assertEquals(1, sysEntry.operations.size());
        assertEquals(bootData.length, sysEntry.operations.get(0).dataOffset);

        assertEquals(bootData.length + systemData.length, info.getTotalUncompressedSize());
    }

    @Test
    public void testFileParsingAndCaching() throws Exception {
        byte[] bootData = "BOOT_BYTES_999".getBytes(StandardCharsets.UTF_8);
        byte[] systemData = "SYSTEM_BYTES_888".getBytes(StandardCharsets.UTF_8);
        byte[] payloadBytes = buildSyntheticPayloadBytes(bootData, systemData);

        File tmp = File.createTempFile("payload_test_", ".bin");
        try {
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                fos.write(payloadBytes);
            }

            assertTrue(PayloadParser.isPayload(tmp));

            PayloadParser.PayloadInfo info1 = PayloadParser.parse(tmp);
            assertNotNull(info1);
            assertEquals(2, info1.partitions.size());

            // Second call must return the cached instance
            PayloadParser.PayloadInfo info2 = PayloadParser.parse(tmp);
            assertSame(info1, info2);

            // Manual cache operations
            String customKey = "custom:key";
            PayloadParser.putCached(customKey, info1);
            assertSame(info1, PayloadParser.getCached(customKey));

            PayloadParser.invalidateCache(tmp);
        } finally {
            tmp.delete();
        }
    }

    private byte[] buildSyntheticPayloadBytes(byte[] bootData, byte[] systemData) throws IOException {
        ByteArrayOutputStream manifest = new ByteArrayOutputStream();
        // block_size = 4096 (field 3, wire 0)
        writeVarint(manifest, (3 << 3));
        writeVarint(manifest, 4096);

        long dataOffset = 0;

        // Partition 1: "boot"
        byte[] part1 = buildPartitionUpdate("boot", bootData.length, dataOffset, bootData.length);
        writeVarint(manifest, (13 << 3) | 2);
        writeVarint(manifest, part1.length);
        manifest.write(part1);
        dataOffset += bootData.length;

        // Partition 2: "system"
        byte[] part2 = buildPartitionUpdate("system", systemData.length, dataOffset, systemData.length);
        writeVarint(manifest, (13 << 3) | 2);
        writeVarint(manifest, part2.length);
        manifest.write(part2);
        dataOffset += systemData.length;

        byte[] manifestBytes = manifest.toByteArray();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        // Magic
        out.write(new byte[]{'C', 'r', 'A', 'U'});
        // Version = 2 (8 bytes BE)
        out.write(new byte[]{0, 0, 0, 0, 0, 0, 0, 2});
        // Manifest size (8 bytes BE)
        long mlen = manifestBytes.length;
        out.write(new byte[]{
                (byte) ((mlen >>> 56) & 0xFF), (byte) ((mlen >>> 48) & 0xFF),
                (byte) ((mlen >>> 40) & 0xFF), (byte) ((mlen >>> 32) & 0xFF),
                (byte) ((mlen >>> 24) & 0xFF), (byte) ((mlen >>> 16) & 0xFF),
                (byte) ((mlen >>> 8) & 0xFF), (byte) (mlen & 0xFF)
        });
        // Metadata signature size = 0 (4 bytes BE)
        out.write(new byte[]{0, 0, 0, 0});

        // Manifest protobuf
        out.write(manifestBytes);

        // Partition data
        out.write(bootData);
        out.write(systemData);

        return out.toByteArray();
    }

    private byte[] buildPartitionUpdate(String name, long size, long dataOffset, long dataLength) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        // partition_name (field 1, wire 2)
        byte[] nameBytes = name.getBytes(StandardCharsets.UTF_8);
        writeVarint(baos, (1 << 3) | 2);
        writeVarint(baos, nameBytes.length);
        baos.write(nameBytes);

        // new_partition_info (field 7, wire 2)
        ByteArrayOutputStream info = new ByteArrayOutputStream();
        // size (field 1, wire 0)
        writeVarint(info, (1 << 3));
        writeVarint(info, size);
        byte[] infoBytes = info.toByteArray();
        writeVarint(baos, (7 << 3) | 2);
        writeVarint(baos, infoBytes.length);
        baos.write(infoBytes);

        // InstallOperation (field 8, wire 2)
        ByteArrayOutputStream op = new ByteArrayOutputStream();
        // type = 0 (REPLACE) (field 1, wire 0)
        writeVarint(op, (1 << 3));
        writeVarint(op, 0);
        // data_offset (field 2, wire 0)
        writeVarint(op, (2 << 3));
        writeVarint(op, dataOffset);
        // data_length (field 3, wire 0)
        writeVarint(op, (3 << 3));
        writeVarint(op, dataLength);
        // dst_extents (field 6, wire 2)
        ByteArrayOutputStream ext = new ByteArrayOutputStream();
        // start_block = 0 (field 1, wire 0)
        writeVarint(ext, (1 << 3));
        writeVarint(ext, 0);
        // num_blocks = 1 (field 2, wire 0)
        writeVarint(ext, (2 << 3));
        writeVarint(ext, 1);
        byte[] extBytes = ext.toByteArray();
        writeVarint(op, (6 << 3) | 2);
        writeVarint(op, extBytes.length);
        op.write(extBytes);

        byte[] opBytes = op.toByteArray();
        writeVarint(baos, (8 << 3) | 2);
        writeVarint(baos, opBytes.length);
        baos.write(opBytes);

        return baos.toByteArray();
    }

    private void writeVarint(ByteArrayOutputStream out, long value) {
        while ((value & ~0x7FL) != 0) {
            out.write((int) ((value & 0x7F) | 0x80));
            value >>>= 7;
        }
        out.write((int) (value & 0x7F));
    }
}

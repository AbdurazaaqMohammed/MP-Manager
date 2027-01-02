package io.github.abdurazaaqmohammed.domain.crypto;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.GZIPOutputStream;
import io.github.abdu.domain.crypto.CryptoAnalysis;
import io.github.abdu.domain.crypto.CryptoCiphers;
import io.github.abdu.domain.crypto.CryptoPipeline;

public class CryptoPipelineTest {

    @Test
    public void base64Text() {
        byte[] data = "SGVsbG8gV29ybGQ=".getBytes(StandardCharsets.US_ASCII);
        CryptoAnalysis.Finding f = CryptoPipeline.analyzeBytes(data, "data.bin", "data.bin", "");
        assertEquals(CryptoAnalysis.Kind.ENCODING, f.kind);
        assertEquals("Base64", f.encoding);
        assertEquals(CryptoAnalysis.Status.ENCODED_DECODABLE, f.status);
    }

    @Test
    public void base64DecodeSuccess() {
        byte[] data = "SGVsbG8gV29ybGQ=".getBytes(StandardCharsets.US_ASCII);
        CryptoAnalysis.Finding f = CryptoPipeline.analyzeBytes(data, "data.bin", "data.bin", "");
        CryptoAnalysis.Result r = CryptoPipeline.decrypt(f, data, "", "", "");
        assertTrue(r.success);
        assertTrue(r.text.contains("Hello World"));
    }

    @Test
    public void gzipMagic() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(out)) {
            gzip.write("compressed text".getBytes(StandardCharsets.UTF_8));
        }
        byte[] data = out.toByteArray();
        CryptoAnalysis.Finding f = CryptoPipeline.analyzeBytes(data, "data.gz", "data.gz", "");
        assertEquals(CryptoAnalysis.Kind.COMPRESSION, f.kind);
        assertEquals(CryptoAnalysis.Status.COMPRESSED_DECODABLE, f.status);
    }

    @Test
    public void xorHexKey() {
        byte[] plain = "secret xor payload".getBytes(StandardCharsets.UTF_8);
        byte[] data = CryptoCiphers.xor(plain, new byte[]{0x5A});
        CryptoAnalysis.Finding f = new CryptoAnalysis.Finding();
        f.kind = CryptoAnalysis.Kind.ENCRYPTION;
        f.encrypted = true;
        f.needsKey = true;
        CryptoAnalysis.Result r = CryptoPipeline.decrypt(f, data, "", "5A", "");
        assertTrue(r.success);
        assertTrue(r.method.contains("XOR"));
        assertTrue(r.text.contains("secret xor payload"));
    }

    @Test
    public void aesCbcKeyIv() throws Exception {
        byte[] plain = "aes protected text".getBytes(StandardCharsets.UTF_8);
        byte[] key = "0123456789abcdef".getBytes(StandardCharsets.UTF_8);
        byte[] iv = "abcdef0123456789".getBytes(StandardCharsets.UTF_8);
        byte[] data = CryptoCiphers.aes(plain, key, iv, true, true);
        CryptoAnalysis.Finding f = new CryptoAnalysis.Finding();
        f.kind = CryptoAnalysis.Kind.ENCRYPTION;
        f.encrypted = true;
        f.needsKey = true;
        CryptoAnalysis.Result r = CryptoPipeline.decrypt(f, data, "",
                "0123456789abcdef", "abcdef0123456789");
        assertTrue(r.success);
        assertTrue(r.text.contains("aes protected text"));
    }

    @Test
    public void unknownBinary() {
        // SB.md case 6 mirrors FileCryptoEngineTest.java:93 input: 64B
        // arithmetic pattern, entropy 6.0 -> UNENCRYPTED_BINARY.
        byte[] data = new byte[64];
        for (int i = 0; i < data.length; i++) data[i] = (byte) (i * 37 + 11);
        CryptoAnalysis.Finding f = CryptoPipeline.analyzeBytes(data, "unknown.bin", "unknown.bin", "");
        assertTrue(f.status == CryptoAnalysis.Status.DENSE_UNKNOWN
                || f.status == CryptoAnalysis.Status.UNENCRYPTED_BINARY);
        assertTrue(f.kind == CryptoAnalysis.Kind.UNKNOWN
                || f.kind == CryptoAnalysis.Kind.BINARY);
    }

    @Test
    public void plainTextStatus() {
        byte[] data = "Hello plain text".getBytes(StandardCharsets.UTF_8);
        CryptoAnalysis.Finding f = CryptoPipeline.analyzeBytes(data, "readme.txt", "readme.txt", "");
        assertEquals(CryptoAnalysis.Kind.TEXT, f.kind);
        assertEquals(CryptoAnalysis.Status.PLAIN_TEXT, f.status);
    }

    @Test
    public void encryptedZip() throws Exception {
        File zip = File.createTempFile("crypto-bake", ".zip");
        try {
            net.lingala.zip4j.ZipFile zf = new net.lingala.zip4j.ZipFile(zip, "pw".toCharArray());
            net.lingala.zip4j.model.ZipParameters p = new net.lingala.zip4j.model.ZipParameters();
            p.setEncryptFiles(true);
            p.setEncryptionMethod(net.lingala.zip4j.model.enums.EncryptionMethod.ZIP_STANDARD);
            p.setFileNameInZip("assets/secret.txt");
            zf.addStream(new ByteArrayInputStream("zip entry payload".getBytes(StandardCharsets.UTF_8)), p);
            CryptoAnalysis.Finding f = new CryptoAnalysis.Finding();
            f.archivePath = zip.getAbsolutePath();
            f.entryName = "assets/secret.txt";
            CryptoAnalysis.Result rEmpty = CryptoPipeline.decryptZipEntry(f, "");
            assertFalse(rEmpty.success);
            assertTrue(rEmpty.needsKey);
            CryptoAnalysis.Result rWrong = CryptoPipeline.decryptZipEntry(f, "wrong");
            assertFalse(rWrong.success);
            assertTrue(rWrong.needsKey);
            CryptoAnalysis.Result rOk = CryptoPipeline.decryptZipEntry(f, "pw");
            assertTrue(rOk.success);
            assertTrue(Arrays.equals(rOk.data, "zip entry payload".getBytes(StandardCharsets.UTF_8)));
        } finally {
            zip.delete();
        }
    }
}

package io.github.abdurazaaqmohammed.domain.crypto;

import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream;
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import net.lingala.zip4j.model.FileHeader;

import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.domain.crypto.CryptoAnalysis.Finding;
import io.github.abdurazaaqmohammed.domain.crypto.CryptoAnalysis.Kind;
import io.github.abdurazaaqmohammed.domain.crypto.CryptoAnalysis.Result;
import io.github.abdurazaaqmohammed.domain.crypto.CryptoAnalysis.Status;
import io.github.abdurazaaqmohammed.domain.crypto.CryptoDetectors.EncodingCandidate;
import io.github.abdurazaaqmohammed.domain.crypto.CryptoDetectors.XorGuess;

/**
 * Pipeline shell (SB.md row 29). Later pipeline methods land in CRYPTO-1a2.
 */
public final class CryptoPipeline {

    private CryptoPipeline() {}

    /** Moved from FileCryptoEngine.java:936-958 (SB.md row 29). */
    public static Result decompress(byte[] data, String type) {
        try {
            InputStream in;
            if ("GZIP".equals(type)) in = new GzipCompressorInputStream(new ByteArrayInputStream(data));
            else if ("BZIP2".equals(type)) in = new BZip2CompressorInputStream(new ByteArrayInputStream(data));
            else if ("XZ".equals(type)) in = new XZCompressorInputStream(new ByteArrayInputStream(data));
            else return null;
            byte[] out = CryptoBytes.readLimited(in, CryptoAnalysis.MAX_DECRYPT_BYTES);
            in.close();
            if (out.length == 0) return null;
            // STOP (row 6): bare resultFrom call. CRYPTO-1a2 must add resultFrom to this class.
            Result r = resultFrom(type + " (Decompressed)", out, false);
            if (r == null) {
                r = new Result();
                r.success = true;
                r.method = type + " (Decompressed)";
                r.data = out;
                r.outputType = CryptoDetectors.detectType(out, "");
                r.text = CryptoDetectors.previewText(out, 12000);
                r.message = "Decompressed successfully (binary data).";
            } else {
                r.message = "Decompressed successfully (compressed, not encrypted).";
            }
            return r;
        } catch (Exception e) {
            return null;
        }
    }

    /** Moved from FileCryptoEngine.java:204-314 (SB.md row 3). */
    public static Finding analyzeBytes(byte[] data, String name, String path, String container) {
        Finding f = new Finding();
        f.name = name == null ? "Unnamed" : name;
        f.path = path == null ? f.name : path;
        f.container = container == null ? "" : container;
        f.size = data == null ? 0 : data.length;
        if (data == null || data.length == 0) {
            f.status = Status.EMPTY_FILE;
            return f;
        }
        f.entropy = CryptoDetectors.entropy(data);
        f.type = CryptoDetectors.detectType(data, f.name);
        f.textPreview = CryptoDetectors.previewText(data, 4096);

        EncodingCandidate encoded = CryptoDetectors.detectEncoding(data);
        if (encoded != null && (CryptoDetectors.meaningful(encoded.data) || encoded.confidence >= 80)) {
            f.kind = Kind.ENCODING;
            f.encoding = encoded.name;
            f.encoded = true;
            f.confidence = encoded.confidence;
            f.status = Status.ENCODED_DECODABLE;
            f.detail = "Detected encoding from content. "
                    + "Expected output: " + CryptoDetectors.detectType(encoded.data, "") + ".";
            f.type = "Encoded text (" + encoded.name + ")";
            if (encoded.uncertain) f.detail += "\nHeuristic result; requires confirmation.";
            return f;
        }

        if (CryptoDetectors.isZipType(f.type)) {
            f.kind = Kind.ARCHIVE;
            f.status = Status.ARCHIVE_INSPECTABLE;
            f.confidence = 90;
            f.detail = "ZIP/APK archive. Entries can be inspected and extracted.";
            return f;
        }
        if (CryptoDetectors.isCompressionType(f.type)) {
            f.kind = Kind.COMPRESSION;
            f.compressed = true;
            f.status = Status.COMPRESSED_DECODABLE;
            f.confidence = 90;
            f.detail = "Known compression signature. Does not require key.";
            return f;
        }
        if (f.type.startsWith("AES/OpenSSL") || f.type.startsWith("Encrypted PEM")) {
            f.kind = Kind.ENCRYPTION;
            f.encrypted = true;
            f.needsKey = true;
            f.cipher = f.type;
            f.confidence = 85;
            f.status = Status.ENCRYPTED_REQUIRES_KEY;
            f.detail = "Detected cryptographic wrapper. Requires correct password/key and IV.";
            return f;
        }
        if (CryptoDetectors.isKnownBinaryType(f.type)) {
            f.kind = Kind.BINARY;
            f.status = Status.KNOWN_UNENCRYPTED;
            f.confidence = 80;
            f.detail = "Identified type from magic header signature.";
            return f;
        }
        if (CryptoDetectors.isPlainText(data)) {
            f.kind = Kind.TEXT;
            f.status = Status.PLAIN_TEXT;
            f.confidence = 75;
            f.detail = "Readable plain text content without detected encryption.";
            String transformed = CryptoDetectors.likelyTransform(data);
            if (transformed != null) {
                f.kind = Kind.ENCODING;
                f.encoding = transformed;
                f.encoded = true;
                f.status = Status.TRANSFORM_POTENTIAL;
                f.confidence = 55;
                f.detail = "Possible lightweight transform. Use decoding to confirm.";
            }
            return f;
        }
        XorGuess xor = CryptoDetectors.guessSingleByteXor(data);
        if (xor != null) {
            f.kind = Kind.ENCODING;
            f.encoding = "XOR";
            f.cipher = "XOR (Key " + xor.key + ")";
            f.encoded = true;
            f.confidence = xor.score;
            f.status = Status.XOR_HEURISTIC;
            f.detail = "Best candidate key: " + xor.key + ". Requires verification.";
            return f;
        }
        if (f.entropy >= 7.4) {
            f.kind = Kind.ENCRYPTION;
            f.encrypted = true;
            f.needsKey = true;
            f.cipher = "Unknown (high entropy)";
            f.confidence = 60;
            f.status = Status.ENCRYPTION_POTENTIAL;
            f.detail = "Entropy: " + String.format(Locale.US, "%.2f", f.entropy)
                    + "/8.0. May be encrypted or compressed.";
            return f;
        }
        if (f.entropy >= 6.8) {
            f.kind = Kind.UNKNOWN;
            f.status = Status.DENSE_UNKNOWN;
            f.confidence = 40;
            f.detail = "May be compressed, encrypted, or proprietary format.";
            return f;
        }
        f.kind = Kind.BINARY;
        f.status = Status.UNENCRYPTED_BINARY;
        f.confidence = 35;
        f.detail = "No known signature or cryptographic indicator.";
        return f;
    }

    /** Moved from FileCryptoEngine.java:321-395 (SB.md row 4). */
    public static Result decrypt(Finding f, byte[] data, String password, String keyText, String ivText) {
        if (f == null) return Result.fail("No file selected.", false);
        if (f.zipEncrypted) return decryptZipEntry(f, password);
        if (data == null || data.length == 0) return Result.fail("No processable data.", false);
        if (data.length > CryptoAnalysis.MAX_DECRYPT_BYTES) {
            return Result.fail("File exceeds safe decrypt limit (" + CryptoBytes.formatSize(CryptoAnalysis.MAX_DECRYPT_BYTES) + ").", false);
        }

        if (f.kind == Kind.TEXT && f.encoding.isEmpty()) {
            return Result.fail("File is plain text without detected encryption.", false);
        }
        List<Result> candidates = new ArrayList<>();
        if (!f.encoding.isEmpty() && !"XOR".equalsIgnoreCase(f.encoding)) {
            DecodeEncoding encoding = DecodeEncoding.fromLabelOrNull(f.encoding);
            if (encoding != null) {
                Result r = decodeByName(data, encoding);
                if (r != null) candidates.add(r);
            }
        }
        for (DecodeEncoding enc : DecodeEncoding.bruteForceOrder()) {
            Result r = decodeByName(data, enc);
            if (r != null) candidates.add(r);
        }
        for (String type : new String[]{"GZIP", "BZIP2", "XZ"}) {
            Result r = decompress(data, type);
            if (r != null) candidates.add(r);
        }
        byte[] key = CryptoDecoders.parseKey(keyText);
        byte[] iv = CryptoDecoders.parseKey(ivText);
        if (key.length > 0) {
            List<byte[]> inputs = new ArrayList<>();
            inputs.add(data);
            byte[] b64Input = CryptoDecoders.decodeBase64(data);
            if (b64Input != null && b64Input.length > 0 && !Arrays.equals(b64Input, data)) {
                inputs.add(b64Input);
            }
            byte[] hexInput = CryptoDecoders.decodeHex(data);
            if (hexInput != null && hexInput.length > 0 && !Arrays.equals(hexInput, data)) {
                inputs.add(hexInput);
            }
            for (int i = 0; i < inputs.size(); i++) {
                byte[] in = inputs.get(i);
                String prefix = i == 0 ? "" : (i == 1 ? "Base64 → " : "Hex → ");
                addKeyed(candidates, in, key, iv, prefix + "XOR", () -> CryptoCiphers.xor(in, key));
                addKeyed(candidates, in, key, iv, prefix + "RC4", () -> CryptoCiphers.rc4(in, key));
                addKeyed(candidates, in, key, iv, prefix + "AES/ECB", () -> CryptoCiphers.aes(in, key, null, false, false));
                addKeyed(candidates, in, key, iv, prefix + "AES/CBC", () -> CryptoCiphers.aes(in, key, iv, false, true));
                addKeyed(candidates, in, key, iv, prefix + "AES/GCM", () -> CryptoCiphers.aesGcm(in, key, iv));
                addKeyed(candidates, in, key, iv, prefix + "DES/ECB", () -> CryptoCiphers.des(in, key, null, false, false));
                addKeyed(candidates, in, key, iv, prefix + "DES/CBC", () -> CryptoCiphers.des(in, key, iv, false, true));
                addKeyed(candidates, in, key, iv, prefix + "3DES/ECB", () -> CryptoCiphers.desede(in, key, null, false, false));
                addKeyed(candidates, in, key, iv, prefix + "3DES/CBC", () -> CryptoCiphers.desede(in, key, iv, false, true));
            }
        }
        if (key.length == 0) {
            CryptoDetectors.XorGuess xor = CryptoDetectors.guessSingleByteXor(data);
            if (xor != null && xor.data != null) {
                Result r = resultFrom("XOR (Key " + xor.key + ")", xor.data, true);
                if (r != null) {
                    r.uncertain = true;
                    r.message = "Heuristic result: Best XOR key is " + xor.key
                            + ". Review output.";
                    candidates.add(r);
                }
            }
        }

        Result best = choose(candidates);
        if (best != null) return best;

        if (f.kind == Kind.ENCRYPTION || f.encrypted || f.needsKey) {
            String msg = f.detail == null || f.detail.isEmpty()
                    ? "Cannot decrypt without key, password, or cipher info."
                    : f.detail;
            return Result.fail(msg, true);
        }
        return Result.fail("No valid decoding method found. Data may be raw binary or unsupported.", false);
    }

    /** Moved from FileCryptoEngine.java:397 (SB.md row 5). */
    private interface BytesSupplier { byte[] get() throws Exception; }

    /** Moved from FileCryptoEngine.java:399-409 (SB.md row 5). */
    private static void addKeyed(List<Result> out, byte[] data, byte[] key, byte[] iv,
                                 String method, BytesSupplier supplier) {
        try {
            byte[] result = supplier.get();
            if (result != null && result.length > 0) {
                Result r = resultFrom(method, result, false);
                if (r != null) out.add(r);
            }
        } catch (Exception ignored) {
        }
    }

    /** Moved from FileCryptoEngine.java:411-426 (SB.md row 5). */
    private static Result choose(List<Result> candidates) {
        Result best = null;
        int bestScore = -1;
        for (Result r : candidates) {
            if (r == null || !r.success || r.data == null) continue;
            int score = r.uncertain ? 55 : 90;
            if (CryptoDetectors.isPlainText(r.data)) score += 5;
            if (CryptoDetectors.isKnownBinary(r.data)) score += 10;
            if (r.data.length > 0) score += 1;
            if (score > bestScore) {
                bestScore = score;
                best = r;
            }
        }
        return best;
    }

    /** Moved from FileCryptoEngine.java:428-452 (SB.md row 6). */
    private static Result resultFrom(String method, byte[] data, boolean uncertain) {
        if (data == null || data.length == 0) return null;
        Result r = new Result();
        r.method = method;
        r.data = data;
        r.outputType = CryptoDetectors.detectType(data, "");
        r.text = CryptoDetectors.previewText(data, 12000);
        if (CryptoDetectors.isPlainText(data)) {
            r.success = true;
            r.message = "Produced readable plain text.";
        } else if (CryptoDetectors.isKnownBinary(data)) {
            r.success = true;
            r.message = "Produced recognized data: " + r.outputType + ".";
        } else if (CryptoDetectors.isZipType(r.outputType) || CryptoDetectors.isCompressionType(r.outputType)) {
            r.success = true;
            r.message = "Produced container: " + r.outputType + ".";
        } else if (CryptoDetectors.printableRatio(data) > 0.55) {
            r.success = true;
            r.message = "Binary result with printable text ratio.";
        } else {
            return null;
        }
        r.uncertain = uncertain;
        return r;
    }

    /** Typed decode-encoding contract. Replaces the display-name equals chain. */
    private enum DecodeEncoding {
        BASE64("Base64"), HEX("Hex"), BASE32("Base32"), URL("URL"),
        HTML("HTML"), UNICODE("Unicode"), ROT13("ROT13");

        private final String label;

        DecodeEncoding(String label) {
            this.label = label;
        }

        String label() {
            return label;
        }

        static DecodeEncoding fromLabelOrNull(String label) {
            for (DecodeEncoding enc : values()) {
                if (enc.label.equals(label)) return enc;
            }
            return null;
        }

        static List<DecodeEncoding> bruteForceOrder() {
            return Arrays.asList(BASE64, HEX, BASE32, URL, HTML, UNICODE);
        }
    }

    /** Moved from FileCryptoEngine.java:454-478 (SB.md row 7). */
    private static Result decodeByName(byte[] data, DecodeEncoding enc) {
        try {
            byte[] out = null;
            switch (enc) {
                case BASE64: out = CryptoDecoders.decodeBase64(data); break;
                case HEX: out = CryptoDecoders.decodeHex(data); break;
                case BASE32: out = CryptoDecoders.decodeBase32(data); break;
                case URL: out = CryptoDecoders.decodeUrl(data); break;
                case HTML: out = CryptoDecoders.decodeHtml(data); break;
                case UNICODE: out = CryptoDecoders.decodeUnicode(data); break;
                case ROT13: out = CryptoDecoders.rot13(data).getBytes(StandardCharsets.UTF_8); break;
            }
            if (out == null || out.length == 0 || Arrays.equals(out, data)) return null;
            Result r = resultFrom(enc.label(), out, false);
            if (r != null && CryptoDetectors.isCompressionType(r.outputType)) {
                String type = r.outputType;
                Result expanded = decompress(out, type);
                if (expanded != null) {
                    expanded.method = enc.label() + " → " + expanded.method;
                    return expanded;
                }
            }
            return r;
        } catch (Exception ignored) {
            return null;
        }
    }

    /** Moved from FileCryptoEngine.java:480-516 (SB.md row 8). */
    public static Result decryptZipEntry(Finding f, String password) {
        if (f.archivePath == null || f.archivePath.isEmpty()) {
            return Result.fail("Archive path not available.", false);
        }
        if (password == null || password.isEmpty()) {
            return Result.fail("ZIP entry is encrypted. Enter password first.", true);
        }
        try {
            net.lingala.zip4j.ZipFile z = new net.lingala.zip4j.ZipFile(new File(f.archivePath));
            z.setPassword(password.toCharArray());
            FileHeader header = null;
            for (FileHeader h : z.getFileHeaders()) {
                if (f.entryName.equals(h.getFileName())) {
                    header = h;
                    break;
                }
            }
            if (header == null) return Result.fail("Entry not found inside archive.", false);
            byte[] data;
            try (InputStream in = z.getInputStream(header)) {
                data = CryptoBytes.readLimited(in, CryptoAnalysis.MAX_DECRYPT_BYTES);
            }
            Result r = resultFrom("ZIP/Extract", data, false);
            if (r == null) {
                r = new Result();
                r.success = true;
                r.method = "ZIP/Extract";
                r.data = data;
                r.outputType = CryptoDetectors.detectType(data, "");
                r.text = CryptoDetectors.previewText(data, 12000);
                r.message = "Entry extracted successfully (binary data).";
            }
            return r;
        } catch (Exception e) {
            return Result.fail("ZIP extraction failed: " + (Exceptions.briefMessage(e)), true);
        }
    }
}
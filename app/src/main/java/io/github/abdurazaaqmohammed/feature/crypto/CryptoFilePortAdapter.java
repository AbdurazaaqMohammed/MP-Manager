package io.github.abdurazaaqmohammed.feature.crypto;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.crypto.CryptoAnalysis;
import io.github.abdurazaaqmohammed.domain.crypto.CryptoBytes;
import io.github.abdurazaaqmohammed.domain.crypto.CryptoExtractResult;
import io.github.abdurazaaqmohammed.domain.crypto.CryptoFilePort;
import io.github.abdurazaaqmohammed.domain.crypto.CryptoFinding;
import io.github.abdurazaaqmohammed.domain.crypto.CryptoProgress;
import io.github.abdurazaaqmohammed.domain.crypto.CryptoResult;
import io.github.abdurazaaqmohammed.feature.crypto.FileCryptoEngine;
import io.github.abdurazaaqmohammed.util.Exceptions;
import net.lingala.zip4j.model.FileHeader;

/** Storage and stream adapter delegating crypto algorithms to {@link FileCryptoEngine}. */
public final class CryptoFilePortAdapter implements CryptoFilePort {

    public CryptoFilePortAdapter() {
    }

    @Override
    public int maxScanBytes() {
        return FileCryptoEngine.MAX_SCAN_BYTES;
    }

    @Override
    public int maxDecryptBytes() {
        return FileCryptoEngine.MAX_DECRYPT_BYTES;
    }

    @Override
    public List<CryptoFinding> scan(File source, boolean includeAll, CryptoProgress progress) {
        CryptoAnalysis.Progress engineProgress = progress == null
                ? null : progress::onProgress;
        List<CryptoAnalysis.Finding> raw = FileCryptoEngine.scan(source, includeAll, engineProgress);
        List<CryptoFinding> out = new ArrayList<>(raw == null ? 0 : raw.size());
        if (raw != null) {
            for (CryptoAnalysis.Finding f : raw) {
                out.add(new FindingView(f));
            }
        }
        return out;
    }

    @Override
    public CryptoFinding analyzeFile(File file, String container) {
        return wrap(FileCryptoEngine.analyzeFile(file, container));
    }

    @Override
    public CryptoFinding analyzeBytes(byte[] content, String name, String path, String container) {
        return wrap(FileCryptoEngine.analyzeBytes(content, name, path, container));
    }

    @Override
    public byte[] readFindingData(CryptoFinding finding) throws IOException {
        CryptoAnalysis.Finding f = toEngineFinding(finding);
        if (f == null) throw new IOException("No file selected.");
        if (f.archivePath != null && !f.archivePath.isEmpty()
                && f.entryName != null && !f.entryName.isEmpty()) {
            return readZipEntry(new File(f.archivePath), f.entryName, FileCryptoEngine.MAX_SCAN_BYTES);
        }
        if (f.path == null || f.path.isEmpty()) throw new IOException("File path not available.");
        return CryptoBytes.readFile(new File(f.path));
    }

    @Override
    public byte[] readStream(InputStream in, int maxBytes) throws IOException {
        return CryptoBytes.readLimited(in, maxBytes);
    }

    @Override
    public byte[] readFile(File file) throws IOException {
        return CryptoBytes.readFile(file);
    }

    @Override
    public byte[] readZipEntry(File archive, String entryName, int maxBytes) throws IOException {
        if (archive == null) throw new IOException("Archive path not available.");
        net.lingala.zip4j.ZipFile z = new net.lingala.zip4j.ZipFile(archive);
        for (FileHeader h : z.getFileHeaders()) {
            if (h != null && entryName != null && entryName.equals(h.getFileName())) {
                try (InputStream in = z.getInputStream(h)) {
                    return CryptoBytes.readLimited(in, maxBytes);
                }
            }
        }
        throw new IOException(io.github.abdurazaaqmohammed.app.ServiceLocator.get().appContext().getString(io.github.abdurazaaqmohammed.MPManager.R.string.crypto_entry_not_found));
    }

    @Override
    public CryptoResult decrypt(CryptoFinding finding, byte[] content,
                                String password, String keyText, String ivText) {
        return new ResultView(FileCryptoEngine.decrypt(
                toEngineFinding(finding), content, password, keyText, ivText));
    }

    @Override
    public CryptoResult decryptZipEntry(CryptoFinding finding, String password) {
        CryptoAnalysis.Finding target = toEngineFinding(finding);
        if (target == null) {
            return new ResultView(CryptoAnalysis.Result.fail("No file selected.", false));
        }
        return new ResultView(FileCryptoEngine.decryptZipEntry(target, password));
    }

    @Override
    public CryptoResult decryptFinding(CryptoFinding finding,
                                       String password, String keyText, String ivText) {
        if (finding == null) {
            return decrypt(null, null, password, keyText, ivText);
        }
        try {
            byte[] content = finding.zipEncrypted() ? null : readFindingData(finding);
            return decrypt(finding, content, password, keyText, ivText);
        } catch (Exception e) {
            return new ResultView(CryptoAnalysis.Result.fail(Exceptions.briefMessage(e), false));
        }
    }

    @Override
    public File writeDecryptedResult(CryptoFinding finding, CryptoResult result, File outDir) {
        if (finding == null || result == null || result.data() == null || outDir == null) return null;
        try {
            if (!outDir.exists() && !outDir.mkdirs()) return null;
            String base = finding.name() == null || finding.name().isEmpty()
                    ? "result" : finding.name();
            base = base.replaceAll("[^A-Za-z0-9._-]", "_");
            String ext = extensionFor(result.outputType(), result.data());
            String method = result.method() == null ? "out" : result.method();
            File out = new File(outDir, base + "." + method.replaceAll("[^A-Za-z0-9_-]", "_") + ext);
            try (FileOutputStream fos = new FileOutputStream(out)) {
                fos.write(result.data());
            }
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public String extensionFor(String type, byte[] content) {
        String t = type == null ? "" : type;
        if (t.contains("PNG")) return ".png";
        if (t.contains("JPEG")) return ".jpg";
        if (t.contains("GIF")) return ".gif";
        if (t.contains("WEBP")) return ".webp";
        if (t.contains("PDF")) return ".pdf";
        if (t.contains("ZIP")) return ".zip";
        if (t.contains("GZIP")) return ".gz";
        if (t.contains("DEX")) return ".dex";
        if (t.contains("ELF")) return ".so";
        if (t.contains("SQLite")) return ".db";
        if (FileCryptoEngine.isPlainText(content)) return ".txt";
        return ".bin";
    }

    @Override
    public CryptoExtractResult extractArchive(File archive, File outDir,
                                              String password, CryptoProgress progress) {
        if (archive == null || !archive.isFile() || !FileCryptoEngine.isZip(archive)) {
            return new ExtractResultView(false, 0, "Not a zip archive.");
        }
        if (outDir == null || (!outDir.exists() && !outDir.mkdirs())) {
            return new ExtractResultView(false, 0, "Cannot create output folder.");
        }
        int count = 0;
        String error = "";
        try {
            String canonicalOut = outDir.getCanonicalPath();
            if (!canonicalOut.endsWith(File.separator)) canonicalOut += File.separator;
            net.lingala.zip4j.ZipFile z = new net.lingala.zip4j.ZipFile(archive);
            if (password != null && !password.isEmpty()) z.setPassword(password.toCharArray());
            List<FileHeader> headers = z.getFileHeaders();
            int total = headers == null ? 0 : headers.size();
            if (headers != null) {
                for (FileHeader h : headers) {
                    if (h == null || h.isDirectory()) continue;
                    String safe = h.getFileName().replace('\\', '/');
                    while (safe.startsWith("/")) safe = safe.substring(1);
                    if (safe.isEmpty()) continue;
                    File target = new File(outDir, safe);
                    if (!target.getCanonicalPath().startsWith(canonicalOut)) {
                        throw new IOException(io.github.abdurazaaqmohammed.app.ServiceLocator.get().appContext().getString(io.github.abdurazaaqmohammed.MPManager.R.string.crypto_extract_blocked_entry, h.getFileName()));
                    }
                    File parent = target.getParentFile();
                    if (parent != null) parent.mkdirs();
                    try (InputStream in = z.getInputStream(h);
                         FileOutputStream fos = new FileOutputStream(target)) {
                        byte[] buf = new byte[16384];
                        int n;
                        while ((n = in.read(buf)) != -1) {
                            if (n > 0) fos.write(buf, 0, n);
                        }
                    }
                    count++;
                    if (progress != null) progress.onProgress(safe, count, total);
                }
            }
        } catch (Exception e) {
            error = Exceptions.briefMessage(e);
        }
        return new ExtractResultView(error.isEmpty(), count, error);
    }

    @Override
    public boolean isZip(File file) {
        return FileCryptoEngine.isZip(file);
    }

    @Override
    public boolean isPlainText(byte[] content) {
        return FileCryptoEngine.isPlainText(content);
    }

    @Override
    public String detectType(byte[] content, String name) {
        return FileCryptoEngine.detectType(content, name);
    }

    @Override
    public String formatSize(long bytes) {
        return FileCryptoEngine.formatSize(bytes);
    }

    @Override
    public String sha256(byte[] content) {
        return FileCryptoEngine.sha256(content);
    }

    @Override
    public String previewText(byte[] content, int maxChars) {
        return FileCryptoEngine.previewText(content, maxChars);
    }

    @Override
    public String hexDump(byte[] content, int maxBytes) {
        return FileCryptoEngine.hexDump(content, maxBytes);
    }

    @Override
    public double entropy(byte[] content) {
        return FileCryptoEngine.entropy(content);
    }

    @Override
    public String baseName(String path) {
        return CryptoBytes.baseName(path);
    }

    @Override
    public byte[] parseKey(String text) {
        return FileCryptoEngine.parseKey(text);
    }

    @Override
    public byte[] hexToBytes(String hex) {
        return FileCryptoEngine.hexToBytes(hex);
    }

    /** Assembles the legacy status prose from a typed engine status code. */
    private static String statusText(CryptoAnalysis.Status status, String encoding, String type) {
        if (status == null) return "Unknown";
        switch (status) {
            case ENCRYPTED_ZIP_PASSWORD: return "Encrypted ZIP - Password required";
            case SCAN_LIMIT_EXCEEDED: return "Exceeds scan limit";
            case ENTRY_READ_FAILED: return "Failed to read entry";
            case ARCHIVE_OPEN_FAILED: return "Failed to open archive";
            case SCAN_FAILED: return "Scan failed";
            case EMPTY_FILE: return "Empty file";
            case ENCODED_DECODABLE: return "Encoded (" + encoding + ") - Decodable";
            case ARCHIVE_INSPECTABLE: return "Inspectable archive";
            case COMPRESSED_DECODABLE: return "Compressed (" + type + ") - Decodable";
            case ENCRYPTED_REQUIRES_KEY: return "Encrypted - Requires key";
            case KNOWN_UNENCRYPTED: return "Known unencrypted file";
            case PLAIN_TEXT: return "Plain text";
            case TRANSFORM_POTENTIAL: return "Potential text transform (" + encoding + ")";
            case XOR_HEURISTIC: return "Potential XOR - Heuristic guess";
            case ENCRYPTION_POTENTIAL: return "Potential encryption - Requires key/info";
            case DENSE_UNKNOWN: return "Dense unknown data";
            case UNENCRYPTED_BINARY: return "Unencrypted binary data";
            default: return "Unknown";
        }
    }

    /** Maps restored prose back to a typed engine status code. */
    private static CryptoAnalysis.Status statusFromProse(String prose) {
        if (prose == null) return CryptoAnalysis.Status.UNKNOWN;
        switch (prose) {
            case "Encrypted ZIP - Password required": return CryptoAnalysis.Status.ENCRYPTED_ZIP_PASSWORD;
            case "Exceeds scan limit": return CryptoAnalysis.Status.SCAN_LIMIT_EXCEEDED;
            case "Failed to read entry": return CryptoAnalysis.Status.ENTRY_READ_FAILED;
            case "Failed to open archive": return CryptoAnalysis.Status.ARCHIVE_OPEN_FAILED;
            case "Scan failed": return CryptoAnalysis.Status.SCAN_FAILED;
            case "Empty file": return CryptoAnalysis.Status.EMPTY_FILE;
            case "Inspectable archive": return CryptoAnalysis.Status.ARCHIVE_INSPECTABLE;
            case "Encrypted - Requires key": return CryptoAnalysis.Status.ENCRYPTED_REQUIRES_KEY;
            case "Known unencrypted file": return CryptoAnalysis.Status.KNOWN_UNENCRYPTED;
            case "Plain text": return CryptoAnalysis.Status.PLAIN_TEXT;
            case "Potential XOR - Heuristic guess": return CryptoAnalysis.Status.XOR_HEURISTIC;
            case "Potential encryption - Requires key/info": return CryptoAnalysis.Status.ENCRYPTION_POTENTIAL;
            case "Dense unknown data": return CryptoAnalysis.Status.DENSE_UNKNOWN;
            case "Unencrypted binary data": return CryptoAnalysis.Status.UNENCRYPTED_BINARY;
            default: break;
        }
        if (prose.startsWith("Encoded (")) return CryptoAnalysis.Status.ENCODED_DECODABLE;
        if (prose.startsWith("Compressed (")) return CryptoAnalysis.Status.COMPRESSED_DECODABLE;
        if (prose.startsWith("Potential text transform (")) return CryptoAnalysis.Status.TRANSFORM_POTENTIAL;
        return CryptoAnalysis.Status.UNKNOWN;
    }

    private static CryptoFinding wrap(CryptoAnalysis.Finding f) {
        return f == null ? null : new FindingView(f);
    }

    private static CryptoAnalysis.Finding toEngineFinding(CryptoFinding f) {
        if (f == null) return null;
        if (f instanceof FindingView) return ((FindingView) f).engine;
        CryptoAnalysis.Finding out = new CryptoAnalysis.Finding();
        out.path = f.path();
        out.name = f.name();
        out.container = f.container();
        out.type = f.type();
        out.encoding = f.encoding();
        out.cipher = f.cipher();
        out.status = statusFromProse(f.status());
        out.detail = f.detail();
        out.archivePath = f.archivePath();
        out.entryName = f.entryName();
        out.textPreview = f.textPreview();
        try {
            out.kind = f.kind() == null ? CryptoAnalysis.Kind.UNKNOWN
                    : CryptoAnalysis.Kind.valueOf(f.kind());
        } catch (IllegalArgumentException e) {
            out.kind = CryptoAnalysis.Kind.UNKNOWN;
        }
        out.size = f.size();
        out.entropy = f.entropy();
        out.confidence = f.confidence();
        out.encoded = f.encoded();
        out.compressed = f.compressed();
        out.encrypted = f.encrypted();
        out.needsKey = f.needsKey();
        out.zipEncrypted = f.zipEncrypted();
        out.tooLarge = f.tooLarge();
        return out;
    }

    private static final class FindingView implements CryptoFinding {
        private final CryptoAnalysis.Finding engine;

        FindingView(CryptoAnalysis.Finding engine) {
            this.engine = engine;
        }

        @Override
        public String path() {
            return engine.path;
        }

        @Override
        public String name() {
            return engine.name;
        }

        @Override
        public String container() {
            return engine.container;
        }

        @Override
        public String type() {
            return engine.type;
        }

        @Override
        public String encoding() {
            return engine.encoding;
        }

        @Override
        public String cipher() {
            return engine.cipher;
        }

        @Override
        public String status() {
            return statusText(engine.status, engine.encoding, engine.type);
        }

        @Override
        public String detail() {
            return engine.detail;
        }

        @Override
        public String archivePath() {
            return engine.archivePath;
        }

        @Override
        public String entryName() {
            return engine.entryName;
        }

        @Override
        public String textPreview() {
            return engine.textPreview;
        }

        @Override
        public String kind() {
            return engine.kind == null ? "UNKNOWN" : engine.kind.name();
        }

        @Override
        public long size() {
            return engine.size;
        }

        @Override
        public double entropy() {
            return engine.entropy;
        }

        @Override
        public int confidence() {
            return engine.confidence;
        }

        @Override
        public boolean encoded() {
            return engine.encoded;
        }

        @Override
        public boolean compressed() {
            return engine.compressed;
        }

        @Override
        public boolean encrypted() {
            return engine.encrypted;
        }

        @Override
        public boolean needsKey() {
            return engine.needsKey;
        }

        @Override
        public boolean zipEncrypted() {
            return engine.zipEncrypted;
        }

        @Override
        public boolean tooLarge() {
            return engine.tooLarge;
        }

        @Override
        public boolean interesting() {
            return engine.interesting();
        }

        @Override
        public String shortLabel() {
            return engine.name + "  ·  " + engine.type + "  ·  "
                    + statusText(engine.status, engine.encoding, engine.type);
        }
    }

    private static final class ResultView implements CryptoResult {
        private final CryptoAnalysis.Result engine;

        ResultView(CryptoAnalysis.Result engine) {
            this.engine = engine;
        }

        @Override
        public boolean success() {
            return engine.success;
        }

        @Override
        public boolean uncertain() {
            return engine.uncertain;
        }

        @Override
        public boolean needsKey() {
            return engine.needsKey;
        }

        @Override
        public String method() {
            return engine.method;
        }

        @Override
        public String message() {
            return engine.message;
        }

        @Override
        public String outputType() {
            return engine.outputType;
        }

        @Override
        public byte[] data() {
            return engine.data;
        }

        @Override
        public String text() {
            return engine.text;
        }
    }

    private static final class ExtractResultView implements CryptoExtractResult {
        private final boolean success;
        private final int extractedCount;
        private final String errorMessage;

        ExtractResultView(boolean success, int extractedCount, String errorMessage) {
            this.success = success;
            this.extractedCount = extractedCount;
            this.errorMessage = errorMessage == null ? "" : errorMessage;
        }

        @Override
        public boolean success() {
            return success;
        }

        @Override
        public int extractedCount() {
            return extractedCount;
        }

        @Override
        public String errorMessage() {
            return errorMessage;
        }
    }
}

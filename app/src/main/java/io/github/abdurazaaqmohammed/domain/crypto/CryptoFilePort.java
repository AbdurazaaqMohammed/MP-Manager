package io.github.abdurazaaqmohammed.domain.crypto;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/** Port for content scanning, stream reading, decryption and result export. */
public interface CryptoFilePort {

    int maxScanBytes();

    int maxDecryptBytes();

    List<CryptoFinding> scan(File source, boolean includeAll, CryptoProgress progress);

    CryptoFinding analyzeFile(File file, String container);

    CryptoFinding analyzeBytes(byte[] content, String name, String path, String container);

    /** Reads a finding from its archive entry stream or plain file, honouring the scan byte limit. */
    byte[] readFindingData(CryptoFinding finding) throws IOException;

    byte[] readStream(InputStream in, int maxBytes) throws IOException;

    byte[] readFile(File file) throws IOException;

    byte[] readZipEntry(File archive, String entryName, int maxBytes) throws IOException;

    CryptoResult decrypt(CryptoFinding finding, byte[] content,
                         String password, String keyText, String ivText);

    CryptoResult decryptZipEntry(CryptoFinding finding, String password);

    /** Reads the finding (unless zip-encrypted) and runs decryption in one step. */
    CryptoResult decryptFinding(CryptoFinding finding,
                                String password, String keyText, String ivText);

    /** Writes decrypted bytes using the sanitized base name, method and detected extension, or null when unsuccessful. */
    File writeDecryptedResult(CryptoFinding finding, CryptoResult result, File outDir);

    String extensionFor(String type, byte[] content);

    CryptoExtractResult extractArchive(File archive, File outDir,
                                       String password, CryptoProgress progress);

    boolean isZip(File file);

    boolean isPlainText(byte[] content);

    String detectType(byte[] content, String name);

    String formatSize(long bytes);

    String sha256(byte[] content);

    String previewText(byte[] content, int maxChars);

    String hexDump(byte[] content, int maxBytes);

    double entropy(byte[] content);

    String baseName(String path);

    byte[] parseKey(String text);

    byte[] hexToBytes(String hex);
}

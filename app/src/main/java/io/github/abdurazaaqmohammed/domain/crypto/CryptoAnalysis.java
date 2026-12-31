package io.github.abdurazaaqmohammed.domain.crypto;

/**
 * Shared analysis model and size limits for file crypto.
 * Origin: FileCryptoEngine.java:43-44 (limits) and FileCryptoEngine.java:51-110 (model block).
 */
public class CryptoAnalysis {

    /** Origin: FileCryptoEngine.java:43. */
    public static final int MAX_SCAN_BYTES = 16 * 1024 * 1024;
    /** Origin: FileCryptoEngine.java:44. */
    public static final int MAX_DECRYPT_BYTES = 64 * 1024 * 1024;

    /** Origin: FileCryptoEngine.java:51. */
    public enum Kind { TEXT, ENCODING, COMPRESSION, ENCRYPTION, ARCHIVE, BINARY, UNKNOWN }

    /** Origin: FileCryptoEngine.java:53-56. */
    public enum Status { UNKNOWN, EMPTY_FILE, SCAN_FAILED, ARCHIVE_OPEN_FAILED, ENTRY_READ_FAILED,
        SCAN_LIMIT_EXCEEDED, ENCRYPTED_ZIP_PASSWORD, ENCODED_DECODABLE, ARCHIVE_INSPECTABLE,
        COMPRESSED_DECODABLE, ENCRYPTED_REQUIRES_KEY, KNOWN_UNENCRYPTED, PLAIN_TEXT, TRANSFORM_POTENTIAL,
        XOR_HEURISTIC, ENCRYPTION_POTENTIAL, DENSE_UNKNOWN, UNENCRYPTED_BINARY }
    /** Origin: FileCryptoEngine.java:57-59. */
    public interface Progress {
        void onProgress(String message, int done, int total);
    }

    /** Origin: FileCryptoEngine.java:61-92. */
    public static final class Finding {
        public String path = "";
        public String name = "";
        public String container = "";
        public String type = "Unknown";
        public String encoding = "";
        public String cipher = "";
        public Status status = Status.UNKNOWN;
        public String detail = "";
        public String archivePath = "";
        public String entryName = "";
        public String textPreview = "";
        public Kind kind = Kind.UNKNOWN;
        public long size;
        public double entropy;
        public int confidence;
        public boolean encoded;
        public boolean compressed;
        public boolean encrypted;
        public boolean needsKey;
        public boolean zipEncrypted;
        public boolean tooLarge;

        public boolean interesting() {
            return encoded || compressed || encrypted || needsKey || zipEncrypted
                    || kind == Kind.ENCRYPTION || kind == Kind.ENCODING
                    || kind == Kind.COMPRESSION || kind == Kind.ARCHIVE;
        }

        public Finding() {
        }
    }

    /** Origin: FileCryptoEngine.java:94-110. */
    public static final class Result {
        public boolean success;
        public boolean uncertain;
        public boolean needsKey;
        public String method = "";
        public String message = "";
        public String outputType = "";
        public byte[] data;
        public String text = "";

        public static Result fail(String message, boolean needsKey) {
            Result r = new Result();
            r.message = message;
            r.needsKey = needsKey;
            return r;
        }
    }
}
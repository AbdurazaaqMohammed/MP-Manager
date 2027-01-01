package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

/** File-level hashes and byte entropy for a native binary. */
public final class NativeFileFacts {
    public final long size;
    public final String md5;
    public final String sha1;
    public final String sha256;
    public final double entropy;
    private final String entropyText;

    public NativeFileFacts(long size, String md5, String sha1, String sha256,
                           double entropy, String entropyText) {
        this.size = size;
        this.md5 = md5;
        this.sha1 = sha1;
        this.sha256 = sha256;
        this.entropy = entropy;
        this.entropyText = entropyText == null ? "" : entropyText;
    }

    public String entropyText() {
        return entropyText;
    }
}

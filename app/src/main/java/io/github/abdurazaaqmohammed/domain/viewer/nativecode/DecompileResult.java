package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

/** Output of the structural decompiler engine. */
public final class DecompileResult {
    public final String code;
    public final String language;
    public final int instructionCount;
    public final int blockCount;
    public final long elapsedMs;
    public final boolean fallback;

    public DecompileResult(String code, String language, int instructionCount,
                           int blockCount, long elapsedMs, boolean fallback) {
        this.code = code == null ? "" : code;
        this.language = language;
        this.instructionCount = instructionCount;
        this.blockCount = blockCount;
        this.elapsedMs = elapsedMs;
        this.fallback = fallback;
    }
}

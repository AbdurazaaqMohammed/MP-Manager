package io.github.abdurazaaqmohammed.domain.editor.dex;

/** Progress callback for DEX save and image compilation. */
public interface DexSaveProgress {
    void onProgress(int progress, int total);

    void onMessage(String name);

    void onTitle(String title);

    /**
     * Called once, on the saving thread, after every dex file has been written.
     *
     * @param totalMs     wall-clock time of the whole save/compile/write run
     * @param compileMs   time spent assembling and interning classes
     * @param writeFileMs time spent serializing dexes and writing them to disk
     */
    default void onFinished(long totalMs, long compileMs, long writeFileMs) {
    }
}

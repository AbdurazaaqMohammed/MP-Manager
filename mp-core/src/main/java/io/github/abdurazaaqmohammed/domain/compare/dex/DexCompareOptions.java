package io.github.abdurazaaqmohammed.domain.compare.dex;

/** Compare-time tolerances applied both to class matching and per-class smali diffs. */
public final class DexCompareOptions {
    public final boolean ignoreDebugInfo;
    public final boolean ignoreOptimizations;
    public final boolean ignoreRegisterCount;
    public final boolean ignoreNopInstructions;

    public DexCompareOptions() {
        this(false, false, false, false);
    }

    public DexCompareOptions(boolean ignoreDebugInfo, boolean ignoreOptimizations,
                             boolean ignoreRegisterCount, boolean ignoreNopInstructions) {
        this.ignoreDebugInfo = ignoreDebugInfo;
        this.ignoreOptimizations = ignoreOptimizations;
        this.ignoreRegisterCount = ignoreRegisterCount;
        this.ignoreNopInstructions = ignoreNopInstructions;
    }

    public boolean any() {
        return ignoreDebugInfo || ignoreOptimizations || ignoreRegisterCount || ignoreNopInstructions;
    }
}

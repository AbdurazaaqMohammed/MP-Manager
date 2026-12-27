package io.github.abdurazaaqmohammed.domain.compare.arsc;

/** Options selected before comparing two resource tables. */
public final class ArscCompareOptions {
    public final boolean ignoreResourceIds;
    public final boolean includeTypeInfo;
    public final boolean includeStringPool;

    public ArscCompareOptions() {
        this(true, true, false);
    }

    public ArscCompareOptions(boolean ignoreResourceIds, boolean includeTypeInfo,
                              boolean includeStringPool) {
        this.ignoreResourceIds = ignoreResourceIds;
        this.includeTypeInfo = includeTypeInfo;
        this.includeStringPool = includeStringPool;
    }
}

package io.github.abdurazaaqmohammed.domain.perf;

/** Pure rules for the smali text cache budget. */
public final class SmaliMemoryRules {

    public static final SmaliMemoryRules defaultInstance = new SmaliMemoryRules();

    private static final long FLOOR_BYTES = 8L * 1024 * 1024;
    private static final long CAP_BYTES = 256L * 1024 * 1024;

    private SmaliMemoryRules() {
    }

    public long smaliCacheBudget(long maxBytes) {
        long budgetBytes = Math.min(256L * 1024 * 1024, Math.max(8L * 1024 * 1024, maxBytes / 3));
        return budgetBytes / 2;
    }
}

package io.github.abdurazaaqmohammed.domain.files;

public enum SplitPreset {
    DISCORD(10L * 1024 * 1024, "10 MB (Discord / Chat)"),
    EMAIL(25L * 1024 * 1024, "25 MB (Email)"),
    MB_50(50L * 1024 * 1024, "50 MB"),
    MB_100(100L * 1024 * 1024, "100 MB"),
    MB_250(250L * 1024 * 1024, "250 MB"),
    MB_500(500L * 1024 * 1024, "500 MB"),
    GB_1(1024L * 1024 * 1024, "1 GB"),
    GB_2(2048L * 1024 * 1024, "2 GB (FAT32 limit)"),
    CUSTOM(-1L, "Custom size…");

    private final long byteSize;
    private final String label;

    SplitPreset(long byteSize, String label) {
        this.byteSize = byteSize;
        this.label = label;
    }

    public long byteSize() {
        return byteSize;
    }

    public String label() {
        return label;
    }

    public boolean isCustom() {
        return this == CUSTOM;
    }

    public static int indexOf(SplitPreset target) {
        SplitPreset[] values = values();
        for (int i = 0; i < values.length; i++) {
            if (values[i] == target) return i;
        }
        return 0;
    }

    /** Returns labels in the exact order of {@link #values()}. */
    public static String[] labels() {
        SplitPreset[] values = values();
        String[] labels = new String[values.length];
        for (int i = 0; i < values.length; i++) {
            labels[i] = values[i].label();
        }
        return labels;
    }
}

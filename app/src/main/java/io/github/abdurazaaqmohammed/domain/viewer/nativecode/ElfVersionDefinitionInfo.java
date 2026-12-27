package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

/** One version node defined by the inspected binary. */
public final class ElfVersionDefinitionInfo {
    public final int index;
    public final String name;
    public final boolean base;
    private final String summary;

    public ElfVersionDefinitionInfo(int index, String name, boolean base, String summary) {
        this.index = index;
        this.name = name;
        this.base = base;
        this.summary = summary == null ? "" : summary;
    }

    @Override
    public String toString() {
        return summary;
    }
}

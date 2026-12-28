package io.github.abdurazaaqmohammed.domain.compare.elf;

/** ELF symbol metadata snapshot. */
public final class ElfSymbolInfo {
    public static final String IMPORT = "IMPORT";
    public static final String EXPORT = "EXPORT";

    public final String name;
    public final String kind;
    public final String type;
    public final String bind;
    public final long value;
    public final long size;

    public ElfSymbolInfo(String name, String kind, String type, String bind, long value, long size) {
        this.name = name == null ? "" : name;
        this.kind = kind == null ? "" : kind;
        this.type = type == null ? "" : type;
        this.bind = bind == null ? "" : bind;
        this.value = value;
        this.size = size;
    }
}

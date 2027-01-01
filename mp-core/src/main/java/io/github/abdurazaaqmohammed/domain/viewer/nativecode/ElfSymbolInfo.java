package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

/** Read-only ELF symbol table entry. */
public final class ElfSymbolInfo {
    public final String name;
    public final long value;
    public final long size;
    public final int type;
    public final int bind;
    public final int shndx;
    public final String typeName;
    public final String bindName;

    public ElfSymbolInfo(String name, long value, long size, int type, int bind,
                         int shndx, String typeName, String bindName) {
        this.name = name;
        this.value = value;
        this.size = size;
        this.type = type;
        this.bind = bind;
        this.shndx = shndx;
        this.typeName = typeName == null ? "" : typeName;
        this.bindName = bindName == null ? "" : bindName;
    }

    public String typeName() {
        return typeName;
    }

    public String bindName() {
        return bindName;
    }
}

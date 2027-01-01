package io.github.abdurazaaqmohammed.domain.editor.database;

public enum ColumnParseMode {
    AUTO(0),
    TEXT(1),
    INTEGER(2),
    REAL(3),
    NULL(4);

    private final int id;

    ColumnParseMode(int id) {
        this.id = id;
    }

    public int id() {
        return id;
    }

    public static ColumnParseMode fromId(int mode) {
        for (ColumnParseMode m : values()) {
            if (m.id == mode) return m;
        }
        return AUTO;
    }
}

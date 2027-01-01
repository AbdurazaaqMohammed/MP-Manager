package io.github.abdurazaaqmohammed.domain.editor.database;


public interface CellValueRules {
    int MODE_AUTO = 0;
    int MODE_TEXT = 1;
    int MODE_INTEGER = 2;
    int MODE_REAL = 3;
    int MODE_NULL = 4;
    Object parseSqliteCell(String typeLabel, String text, ColumnParseMode mode);
    Object parseSqliteCell(String typeLabel, String text, int mode);
    Object autoValue(String typeLabel, String text);
    Object parseH2Value(String columnType, String value);
    String quoteIdentifier(String name);
    String quoteStringLiteral(String value);
}

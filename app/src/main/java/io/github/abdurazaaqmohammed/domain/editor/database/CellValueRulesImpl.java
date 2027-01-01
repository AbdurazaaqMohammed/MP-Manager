package io.github.abdurazaaqmohammed.domain.editor.database;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Time;
import java.sql.Timestamp;
import java.util.Locale;

public final class CellValueRulesImpl implements CellValueRules {

    public CellValueRulesImpl() {}

    @Override
        public Object parseSqliteCell(String typeLabel, String text, ColumnParseMode mode) {
            switch (mode) {
                case TEXT:
                    return text;
                case INTEGER:
                    if (text == null) throw new IllegalArgumentException("text == null");
                    return Long.parseLong(text.trim());
                case REAL:
                    if (text == null) throw new IllegalArgumentException("text == null");
                    return Double.parseDouble(text.trim());
                case NULL:
                    return null;
                case AUTO:
                default:
                    return autoValue(typeLabel, text);
            }
        }

    @Override
        public Object parseSqliteCell(String typeLabel, String text, int mode) {
            return parseSqliteCell(typeLabel, text, ColumnParseMode.fromId(mode));
        }

    @Override
        public Object autoValue(String typeLabel, String text) {
            if (text == null) return null;
            String type = typeLabel == null ? "" : typeLabel.toUpperCase(Locale.ROOT);
            if (type.contains("INT")) {
                try {
                    return Long.parseLong(text.trim());
                } catch (NumberFormatException ignored) {
                }
            }
            if (type.contains("REAL") || type.contains("FLOA") || type.contains("DOUB")) {
                try {
                    return Double.parseDouble(text.trim());
                } catch (NumberFormatException ignored) {
                }
            }
            if (type.contains("NUM") || type.contains("DEC")) {
                try {
                    return Long.parseLong(text.trim());
                } catch (NumberFormatException ignored) {
                }
                try {
                    return Double.parseDouble(text.trim());
                } catch (NumberFormatException ignored) {
                }
            }
            return text;
        }

    @Override
        public Object parseH2Value(String columnType, String value) {
            String type = columnType == null ? "" : columnType.toUpperCase(Locale.ROOT);
            try {
                if (type.contains("INT")) return Long.parseLong(value.trim());
                if (type.contains("DECIMAL") || type.contains("NUMERIC")) {
                    return new BigDecimal(value.trim());
                }
                if (type.contains("DOUBLE") || type.contains("REAL") || type.contains("FLOAT")) {
                    return Double.parseDouble(value.trim());
                }
                if (type.contains("BOOL")) return Boolean.parseBoolean(value.trim());
                if (type.contains("TIMESTAMP")) return Timestamp.valueOf(value.trim());
                if (type.equals("DATE")) return Date.valueOf(value.trim());
                if (type.equals("TIME")) return Time.valueOf(value.trim());
            } catch (Exception ignored) {
                // Fall back to raw text; the database engine reports the error.
            }
            return value;
        }

    @Override
        public String quoteIdentifier(String name) {
            if (name == null) throw new IllegalArgumentException("name == null");
            return '"' + name.replace("\"", "\"\"") + '"';
        }

    @Override
        public String quoteStringLiteral(String value) {
            if (value == null) return "NULL";
            return '\'' + value.replace("'", "''") + '\'';
        }

}

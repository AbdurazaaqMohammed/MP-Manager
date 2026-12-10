package io.github.abdurazaaqmohammed.feature.database;

import java.io.Closeable;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

/**
 * Small RFC-4180 style CSV reader.
 *
 * <p>Handles quoted fields, doubled quotes, CRLF/LF line endings, a configurable
 * delimiter and a final row without a trailing newline. The streaming
 * {@link CsvReader} keeps memory flat for large imports; {@link #parse(String)}
 * is the convenience wrapper used by tests and previews.</p>
 */
public final class CsvCodec {

    private CsvCodec() {
    }

    public static List<List<String>> parse(String text) {
        return parse(text, ',');
    }

    public static List<List<String>> parse(String text, char delimiter) {
        List<List<String>> rows = new ArrayList<>();
        if (text == null || text.isEmpty()) return rows;
        try (CsvReader reader = new CsvReader(new StringReader(text), delimiter)) {
            List<String> row;
            while ((row = reader.readRow()) != null) rows.add(row);
        } catch (IOException e) {
            // A StringReader cannot fail; keep the method signature simple.
            throw new IllegalStateException("Could not read CSV text", e);
        }
        return rows;
    }

    /** Escapes one value for a CSV line; quotes only when required. */
    public static String field(String value) {
        return field(value, ',');
    }

    public static String field(String value, char delimiter) {
        if (value == null) return "";
        boolean needsQuotes = value.indexOf(delimiter) >= 0 || value.indexOf('"') >= 0
                || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0;
        String escaped = value.replace("\"", "\"\"");
        return needsQuotes ? '"' + escaped + '"' : escaped;
    }

    /**
     * One row at a time from any {@link Reader}. Caller closes it; closing the
     * reader closes the underlying stream.
     */
    public static final class CsvReader implements Closeable {

        private final Reader in;
        private final char delimiter;
        private int pending = -1;

        public CsvReader(Reader in, char delimiter) {
            this.in = in;
            this.delimiter = delimiter;
        }

        /** @return the next row, or null at end of input */
        public List<String> readRow() throws IOException {
            List<String> row = new ArrayList<>();
            StringBuilder field = new StringBuilder();
            boolean quoted = false;
            boolean consumed = false;

            while (true) {
                int value = read();
                if (value < 0) {
                    if (!consumed && row.isEmpty() && field.length() == 0) return null;
                    row.add(field.toString());
                    return row;
                }
                char c = (char) value;
                consumed = true;

                if (quoted) {
                    if (c == '"') {
                        int next = read();
                        if (next == '"') {
                            field.append('"');
                        } else {
                            quoted = false;
                            if (next >= 0) pending = next;
                        }
                    } else {
                        field.append(c);
                    }
                    continue;
                }

                if (c == '"' && field.length() == 0) {
                    quoted = true;
                } else if (c == delimiter) {
                    row.add(field.toString());
                    field.setLength(0);
                } else if (c == '\n' || c == '\r') {
                    if (c == '\r') {
                        int next = read();
                        if (next >= 0 && next != '\n') pending = next;
                    }
                    row.add(field.toString());
                    return row;
                } else {
                    field.append(c);
                }
            }
        }

        private int read() throws IOException {
            if (pending >= 0) {
                int value = pending;
                pending = -1;
                return value;
            }
            return in.read();
        }

        @Override
        public void close() throws IOException {
            in.close();
        }
    }
}

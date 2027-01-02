package io.github.abdurazaaqmohammed.domain.database.graph;

import java.io.Closeable;

/** Minimal read-only query surface shared by Android and JVM adapters. */
public interface SchemaSource {

    /** Runs one read-only query and returns a forward-only cursor. */
    Cursor query(String sql);

    /** Minimal cursor contract used by the schema extractor. */
    interface Cursor extends Closeable {
        boolean moveToNext();

        /** Returns the column index or -1 when the column is absent. */
        int columnIndex(String name);

        /** Returns the number of columns in the current result row. */
        int columnCount();

        /** Returns the column name at a zero-based position. */
        String columnName(int column);

        String getString(int column);

        int getInt(int column);

        boolean isNull(int column);

        @Override
        void close();
    }
}

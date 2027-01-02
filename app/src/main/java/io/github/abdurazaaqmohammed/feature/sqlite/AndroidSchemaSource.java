package io.github.abdurazaaqmohammed.feature.sqlite;

import io.github.abdurazaaqmohammed.domain.database.graph.SchemaSource;

/** Read-only Android adapter for the shared schema graph extractor. */
public final class AndroidSchemaSource implements SchemaSource {

    private final SqliteSession session;

    public AndroidSchemaSource(SqliteSession session) {
        if (session == null) throw new IllegalArgumentException("session == null");
        this.session = session;
    }

    @Override
    public SchemaSource.Cursor query(String sql) {
        if (!session.isOpen()) throw new IllegalStateException("Database is closed");
        android.database.Cursor cursor = session.rawQuery(sql, null);
        if (cursor == null) throw new IllegalStateException("Query returned no cursor");
        return new CursorAdapter(cursor);
    }

    private static final class CursorAdapter implements SchemaSource.Cursor {
        private final android.database.Cursor cursor;

        CursorAdapter(android.database.Cursor cursor) {
            this.cursor = cursor;
        }

        @Override
        public boolean moveToNext() {
            return cursor.moveToNext();
        }

        @Override
        public int columnIndex(String name) {
            return cursor.getColumnIndex(name);
        }

        @Override
        public int columnCount() {
            return cursor.getColumnCount();
        }

        @Override
        @SuppressWarnings("deprecation")
        public String columnName(int column) {
            return cursor.getColumnName(column);
        }

        @Override
        public String getString(int column) {
            return cursor.getString(column);
        }

        @Override
        public int getInt(int column) {
            return cursor.getInt(column);
        }

        @Override
        public boolean isNull(int column) {
            return cursor.isNull(column);
        }

        @Override
        public void close() {
            cursor.close();
        }
    }
}

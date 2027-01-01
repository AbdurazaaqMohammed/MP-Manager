package io.github.abdurazaaqmohammed.feature.sqlite;

import android.database.Cursor;

import java.io.Closeable;

/**
 * The small slice of the SQLite API the editor needs. Two implementations
 * exist: the platform SQLite used for plain files, and SQLCipher for encrypted
 * ones. Both return android Cursors, which keeps the rest of the editor
 * unchanged.
 */
public interface SqliteSession extends Closeable {

    Cursor rawQuery(String sql, String[] args);

    void execSQL(String sql);

    void execSQL(String sql, Object[] args);

    Statement compile(String sql);

    void beginTransaction();

    void setTransactionSuccessful();

    void endTransaction();

    boolean isOpen();

    boolean isReadOnly();

    void close();

    /** A compiled statement with the binding methods the editor uses. */
    interface Statement extends Closeable {
        void bindNull(int index);

        void bindLong(int index, long value);

        void bindDouble(int index, double value);

        void bindBlob(int index, byte[] value);

        void bindString(int index, String value);

        long executeInsert();

        void execute();

        int executeUpdateDelete();

        void close();
    }
}

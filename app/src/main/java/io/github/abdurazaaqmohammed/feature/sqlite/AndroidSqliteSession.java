package io.github.abdurazaaqmohammed.feature.sqlite;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteStatement;

import java.io.File;

/** Platform SQLite; no key, no native libraries beyond the OS. */
public final class AndroidSqliteSession implements SqliteSession {

    private final SQLiteDatabase db;

    private AndroidSqliteSession(SQLiteDatabase db) {
        this.db = db;
    }

    /** Opens read-write when possible and falls back to read-only inspection. */
    public static SqliteSession open(File file) {
        try {
            return new AndroidSqliteSession(
                    SQLiteDatabase.openDatabase(file.getPath(), null, SQLiteDatabase.OPEN_READWRITE));
        } catch (Exception first) {
            return new AndroidSqliteSession(
                    SQLiteDatabase.openDatabase(file.getPath(), null, SQLiteDatabase.OPEN_READONLY));
        }
    }

    @Override
    public Cursor rawQuery(String sql, String[] args) {
        return db.rawQuery(sql, args);
    }

    @Override
    public void execSQL(String sql) {
        db.execSQL(sql);
    }

    @Override
    public void execSQL(String sql, Object[] args) {
        db.execSQL(sql, args);
    }

    @Override
    public Statement compile(String sql) {
        return new Handle(db.compileStatement(sql));
    }

    @Override
    public void beginTransaction() {
        db.beginTransaction();
    }

    @Override
    public void setTransactionSuccessful() {
        db.setTransactionSuccessful();
    }

    @Override
    public void endTransaction() {
        db.endTransaction();
    }

    @Override
    public boolean isOpen() {
        return db.isOpen();
    }

    @Override
    public boolean isReadOnly() {
        return db.isReadOnly();
    }

    @Override
    public void close() {
        db.close();
    }

    private static final class Handle implements Statement {
        private final SQLiteStatement statement;

        Handle(SQLiteStatement statement) {
            this.statement = statement;
        }

        @Override
        public void bindNull(int index) {
            statement.bindNull(index);
        }

        @Override
        public void bindLong(int index, long value) {
            statement.bindLong(index, value);
        }

        @Override
        public void bindDouble(int index, double value) {
            statement.bindDouble(index, value);
        }

        @Override
        public void bindBlob(int index, byte[] value) {
            statement.bindBlob(index, value);
        }

        @Override
        public void bindString(int index, String value) {
            statement.bindString(index, value);
        }

        @Override
        public long executeInsert() {
            return statement.executeInsert();
        }

        @Override
        public void execute() {
            statement.execute();
        }

        @Override
        public int executeUpdateDelete() {
            return statement.executeUpdateDelete();
        }

        @Override
        public void close() {
            statement.close();
        }
    }
}

package io.github.abdurazaaqmohammed.feature.sqlite;

import android.content.Context;
import android.database.Cursor;

import net.zetetic.database.sqlcipher.SQLiteDatabase;
import net.zetetic.database.sqlcipher.SQLiteStatement;

import java.io.File;

import io.github.abdurazaaqmohammed.util.io.TransferControl;

/**
 * SQLCipher session. The native library is not packaged in the APK; it is
 * provisioned on first use by {@link SqlCipherLibraries}, which downloads,
 * verifies and caches the pinned build. The returned cursors are still the
 * platform android.database.Cursor type.
 */
public final class CipherSqliteSession implements SqliteSession {

    private final SQLiteDatabase db;

    private CipherSqliteSession(SQLiteDatabase db) {
        this.db = db;
    }

    public static SqliteSession open(Context context, File file, String key,
                                     SqlCipherLibraries.Progress progress) {
        return open(context, file, key, progress, null);
    }

    public static SqliteSession open(Context context, File file, String key,
                                     SqlCipherLibraries.Progress progress,
                                     TransferControl control) {
        if (key == null || key.isEmpty()) {
            throw new IllegalArgumentException("A passphrase is required for this database");
        }
        SqlCipherLibraries.ensureLoaded(context, progress, control);
        try {
            return new CipherSqliteSession(SQLiteDatabase.openDatabase(
                    file.getPath(), key, null, SQLiteDatabase.OPEN_READWRITE, null));
        } catch (Exception first) {
            return new CipherSqliteSession(SQLiteDatabase.openDatabase(
                    file.getPath(), key, null, SQLiteDatabase.OPEN_READONLY, null));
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

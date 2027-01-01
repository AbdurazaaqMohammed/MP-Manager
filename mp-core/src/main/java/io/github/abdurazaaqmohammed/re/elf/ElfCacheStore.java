package io.github.abdurazaaqmohammed.re.elf;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.List;

import io.github.abdurazaaqmohammed.re.api.ElfStructureData;
import io.github.abdurazaaqmohammed.re.api.ElfStructureReader;

/**
 * SQLite-backed lazy cache for parsed SO editor structure data. The key
 * includes the absolute path, file size and modification time, so any edit to
 * the ELF file invalidates its cached rows automatically.
 */
public final class ElfCacheStore {

    private static final String DB_NAME = "so_editor_cache.db";
    private static final int DB_VERSION = 1;
    private static final int MAX_CACHED_FILES = 12;

    private static volatile ElfCacheStore instance;

    private final Helper helper;

    private ElfCacheStore(Context context) {
        this.helper = new Helper(context.getApplicationContext());
    }

    public static ElfCacheStore get(Context context) {
        if (instance == null) {
            synchronized (ElfCacheStore.class) {
                if (instance == null) instance = new ElfCacheStore(context);
            }
        }
        return instance;
    }

    public synchronized ElfStructureData.HeaderInfo getHeader(File file) {
        String key = ElfStructureReader.cacheKey(file);
        try (Cursor c = helper.getReadableDatabase().query("files", new String[]{"header"},
                "file_key=?", new String[]{key}, null, null, null)) {
            if (!c.moveToFirst()) return null;
            return decodeHeader(c.getBlob(0));
        } catch (Exception e) {
            return null;
        }
    }

    public synchronized void putHeader(File file, ElfStructureData.HeaderInfo header) {
        if (file == null || header == null) return;
        String key = ElfStructureReader.cacheKey(file);
        try {
            ContentValues cv = new ContentValues();
            cv.put("file_key", key);
            cv.put("path", file.getAbsolutePath());
            cv.put("size", file.length());
            cv.put("mtime", file.lastModified());
            cv.put("header", encodeHeader(header));
            cv.put("updated_at", System.currentTimeMillis());
            SQLiteDatabase db = helper.getWritableDatabase();
            db.insertWithOnConflict("files", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
            trimCache(db);
        } catch (Exception ignored) {
        }
    }

    public synchronized List<ElfStructureData.Entry> getEntries(File file, int category) {
        String key = ElfStructureReader.cacheKey(file);
        try (Cursor c = helper.getReadableDatabase().query("categories", new String[]{"data"},
                "file_key=? AND category=?", new String[]{key, String.valueOf(category)},
                null, null, null)) {
            if (!c.moveToFirst()) return null;
            byte[] data = c.getBlob(0);
            List<ElfStructureData.Entry> entries = ElfStructureData.decodeEntries(data);
            for (ElfStructureData.Entry e : entries) e.category = category;
            return entries;
        } catch (Exception e) {
            return null;
        }
    }

    public synchronized void putEntries(File file, int category, List<ElfStructureData.Entry> entries) {
        if (file == null || entries == null) return;
        String key = ElfStructureReader.cacheKey(file);
        try {
            byte[] data = ElfStructureData.encodeEntries(entries);
            ContentValues cv = new ContentValues();
            cv.put("file_key", key);
            cv.put("category", category);
            cv.put("count", entries.size());
            cv.put("data", data);
            cv.put("updated_at", System.currentTimeMillis());
            helper.getWritableDatabase().insertWithOnConflict("categories", null, cv,
                    SQLiteDatabase.CONFLICT_REPLACE);
        } catch (Exception ignored) {
        }
    }

    private void trimCache(SQLiteDatabase db) {
        try (Cursor c = db.rawQuery(
                "SELECT file_key FROM files ORDER BY updated_at DESC LIMIT -1 OFFSET " + MAX_CACHED_FILES,
                null)) {
            while (c.moveToNext()) {
                String stale = c.getString(0);
                db.delete("categories", "file_key=?", new String[]{stale});
                db.delete("files", "file_key=?", new String[]{stale});
            }
        } catch (Exception ignored) {
        }
    }

    public synchronized void clear() {
        try {
            SQLiteDatabase db = helper.getWritableDatabase();
            db.delete("categories", null, null);
            db.delete("files", null, null);
        } catch (Exception ignored) {
        }
    }

    static byte[] encodeHeader(ElfStructureData.HeaderInfo h) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bos);
        out.writeBoolean(h.is64);
        out.writeBoolean(h.littleEndian);
        out.writeInt(h.machine);
        out.writeInt(h.elfType);
        out.writeInt(h.osAbi);
        out.writeLong(h.entry);
        out.writeLong(h.fileSize);
        out.writeLong(h.fileTime);
        ElfStructureData.writeString(out, h.sha256);
        ElfStructureData.writeString(out, h.archName);
        ElfStructureData.writeString(out, h.className);
        ElfStructureData.writeString(out, h.endianName);
        ElfStructureData.writeString(out, h.typeName);
        out.writeInt(h.sectionCount);
        out.writeInt(h.segmentCount);
        out.writeInt(h.neededCount);
        out.writeInt(h.importCount);
        out.writeInt(h.symbolCount);
        out.writeInt(h.relocationCount);
        out.writeInt(h.initCount);
        out.writeInt(h.finiCount);
        out.flush();
        return bos.toByteArray();
    }

    static ElfStructureData.HeaderInfo decodeHeader(byte[] data) throws IOException {
        if (data == null) return null;
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        ElfStructureData.HeaderInfo h = new ElfStructureData.HeaderInfo();
        h.is64 = in.readBoolean();
        h.littleEndian = in.readBoolean();
        h.machine = in.readInt();
        h.elfType = in.readInt();
        h.osAbi = in.readInt();
        h.entry = in.readLong();
        h.fileSize = in.readLong();
        h.fileTime = in.readLong();
        h.sha256 = ElfStructureData.readString(in);
        h.archName = ElfStructureData.readString(in);
        h.className = ElfStructureData.readString(in);
        h.endianName = ElfStructureData.readString(in);
        h.typeName = ElfStructureData.readString(in);
        h.sectionCount = in.readInt();
        h.segmentCount = in.readInt();
        h.neededCount = in.readInt();
        h.importCount = in.readInt();
        h.symbolCount = in.readInt();
        h.relocationCount = in.readInt();
        h.initCount = in.readInt();
        h.finiCount = in.readInt();
        return h;
    }

    private static final class Helper extends SQLiteOpenHelper {
        Helper(Context context) {
            super(context, DB_NAME, null, DB_VERSION);
        }

        @Override
        public void onCreate(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE files ("
                    + "file_key TEXT PRIMARY KEY,"
                    + "path TEXT,"
                    + "size INTEGER,"
                    + "mtime INTEGER,"
                    + "header BLOB,"
                    + "updated_at INTEGER)");
            db.execSQL("CREATE TABLE categories ("
                    + "file_key TEXT NOT NULL,"
                    + "category INTEGER NOT NULL,"
                    + "count INTEGER NOT NULL,"
                    + "data BLOB NOT NULL,"
                    + "updated_at INTEGER NOT NULL,"
                    + "PRIMARY KEY(file_key, category))");
        }

        @Override
        public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            db.execSQL("DROP TABLE IF EXISTS categories");
            db.execSQL("DROP TABLE IF EXISTS files");
            onCreate(db);
        }
    }
}

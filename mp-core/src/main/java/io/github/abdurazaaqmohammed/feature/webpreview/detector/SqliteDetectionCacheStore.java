package io.github.abdurazaaqmohammed.feature.webpreview.detector;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * Lightweight SQLite-backed persistent cache for Web Project Detection and ZIP Archive Inspection.
 * Uses WAL mode and indexed canonical paths for non-blocking incremental cache lookup and updates.
 */
public final class SqliteDetectionCacheStore extends SQLiteOpenHelper implements DetectionCacheStore {

    private static final String DB_NAME = "web_preview_detection_cache.db";
    // Bump whenever dependency detection changes meaning, so previously cached
    // reports (for example false "missing dependency" warnings) are discarded.
    private static final int DB_VERSION = 3;

    private static final String TABLE_DETECTIONS = "detection_cache";
    private static final String TABLE_ARCHIVES = "archive_cache";

    private static final String COL_CANONICAL_PATH = "canonical_path";
    private static final String COL_ITEM_TYPE = "item_type";
    private static final String COL_STATUS = "detection_status";
    private static final String COL_SELECTED_ENTRY = "selected_entry";
    private static final String COL_DISPLAY_TITLE = "display_title";
    private static final String COL_ROOT_PATH = "root_path";
    private static final String COL_ENTRY_POINTS_JSON = "entry_points_json";
    private static final String COL_MISSING_DEPS_JSON = "missing_deps_json";
    private static final String COL_ALL_FILES_JSON = "all_files_json";
    private static final String COL_HTML_COUNT = "html_count";
    private static final String COL_CSS_COUNT = "css_count";
    private static final String COL_JS_COUNT = "js_count";
    private static final String COL_IMAGE_COUNT = "image_count";
    private static final String COL_FONT_COUNT = "font_count";
    private static final String COL_OTHER_COUNT = "other_asset_count";
    private static final String COL_FILE_SIZE = "file_size";
    private static final String COL_LAST_MODIFIED = "last_modified";
    private static final String COL_PARENT_LAST_MODIFIED = "parent_last_modified";
    private static final String COL_ENTRY_LAST_MODIFIED = "entry_last_modified";
    private static final String COL_ENTRY_FILE_SIZE = "entry_file_size";
    private static final String COL_UPDATED_AT = "updated_at";

    private static final String COL_HAS_ZIP_SLIP = "has_zip_slip";
    private static final String COL_ERROR_MESSAGE = "error_message";
    private static final String COL_OVERALL_REPORT_JSON = "overall_report_json";
    private static final String COL_SUBPROJECTS_JSON = "subprojects_json";

    public SqliteDetectionCacheStore(Context context) {
        super(context.getApplicationContext(), DB_NAME, null, DB_VERSION);
        setWriteAheadLoggingEnabled(true);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_DETECTIONS + " ("
                + COL_CANONICAL_PATH + " TEXT PRIMARY KEY NOT NULL,"
                + COL_ITEM_TYPE + " TEXT NOT NULL,"
                + COL_STATUS + " TEXT NOT NULL,"
                + COL_SELECTED_ENTRY + " TEXT,"
                + COL_DISPLAY_TITLE + " TEXT,"
                + COL_ROOT_PATH + " TEXT,"
                + COL_ENTRY_POINTS_JSON + " TEXT,"
                + COL_MISSING_DEPS_JSON + " TEXT,"
                + COL_ALL_FILES_JSON + " TEXT,"
                + COL_HTML_COUNT + " INTEGER NOT NULL DEFAULT 0,"
                + COL_CSS_COUNT + " INTEGER NOT NULL DEFAULT 0,"
                + COL_JS_COUNT + " INTEGER NOT NULL DEFAULT 0,"
                + COL_IMAGE_COUNT + " INTEGER NOT NULL DEFAULT 0,"
                + COL_FONT_COUNT + " INTEGER NOT NULL DEFAULT 0,"
                + COL_OTHER_COUNT + " INTEGER NOT NULL DEFAULT 0,"
                + COL_FILE_SIZE + " INTEGER NOT NULL DEFAULT 0,"
                + COL_LAST_MODIFIED + " INTEGER NOT NULL DEFAULT 0,"
                + COL_PARENT_LAST_MODIFIED + " INTEGER NOT NULL DEFAULT 0,"
                + COL_ENTRY_LAST_MODIFIED + " INTEGER NOT NULL DEFAULT 0,"
                + COL_ENTRY_FILE_SIZE + " INTEGER NOT NULL DEFAULT 0,"
                + COL_UPDATED_AT + " INTEGER NOT NULL DEFAULT 0"
                + ")");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_detection_updated_at ON "
                + TABLE_DETECTIONS + "(" + COL_UPDATED_AT + " DESC)");

        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_ARCHIVES + " ("
                + COL_CANONICAL_PATH + " TEXT PRIMARY KEY NOT NULL,"
                + COL_FILE_SIZE + " INTEGER NOT NULL DEFAULT 0,"
                + COL_LAST_MODIFIED + " INTEGER NOT NULL DEFAULT 0,"
                + COL_HAS_ZIP_SLIP + " INTEGER NOT NULL DEFAULT 0,"
                + COL_ERROR_MESSAGE + " TEXT,"
                + COL_OVERALL_REPORT_JSON + " TEXT,"
                + COL_SUBPROJECTS_JSON + " TEXT,"
                + COL_UPDATED_AT + " INTEGER NOT NULL DEFAULT 0"
                + ")");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_archive_updated_at ON "
                + TABLE_ARCHIVES + "(" + COL_UPDATED_AT + " DESC)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_DETECTIONS);
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_ARCHIVES);
        onCreate(db);
    }

    @Override
    public synchronized CachedDetectionRecord getDetection(String canonicalPath) {
        if (canonicalPath == null || canonicalPath.isEmpty()) return null;
        try (Cursor c = getReadableDatabase().query(
                TABLE_DETECTIONS,
                null,
                COL_CANONICAL_PATH + " = ?",
                new String[]{canonicalPath},
                null,
                null,
                null,
                "1")) {
            if (c != null && c.moveToFirst()) {
                return readDetectionCursor(c);
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    @Override
    public synchronized List<CachedDetectionRecord> loadAllDetections(int limit) {
        List<CachedDetectionRecord> out = new ArrayList<>();
        String limitStr = limit > 0 ? String.valueOf(limit) : null;
        try (Cursor c = getReadableDatabase().query(
                TABLE_DETECTIONS,
                null,
                null,
                null,
                null,
                null,
                COL_UPDATED_AT + " DESC",
                limitStr)) {
            if (c != null) {
                while (c.moveToNext()) {
                    out.add(readDetectionCursor(c));
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    @Override
    public synchronized void upsertDetection(CachedDetectionRecord record) {
        if (record == null || record.canonicalPath == null || record.canonicalPath.isEmpty()) return;
        try {
            ContentValues cv = new ContentValues();
            cv.put(COL_CANONICAL_PATH, record.canonicalPath);
            cv.put(COL_ITEM_TYPE, record.itemType);
            cv.put(COL_STATUS, record.detectionStatus);
            cv.put(COL_SELECTED_ENTRY, record.selectedEntry);
            cv.put(COL_DISPLAY_TITLE, record.displayTitle);
            cv.put(COL_ROOT_PATH, record.rootPath);
            cv.put(COL_ENTRY_POINTS_JSON, record.entryPointsJson);
            cv.put(COL_MISSING_DEPS_JSON, record.missingDepsJson);
            cv.put(COL_ALL_FILES_JSON, record.allFilesJson);
            cv.put(COL_HTML_COUNT, record.htmlCount);
            cv.put(COL_CSS_COUNT, record.cssCount);
            cv.put(COL_JS_COUNT, record.jsCount);
            cv.put(COL_IMAGE_COUNT, record.imageCount);
            cv.put(COL_FONT_COUNT, record.fontCount);
            cv.put(COL_OTHER_COUNT, record.otherAssetCount);
            cv.put(COL_FILE_SIZE, record.fileSize);
            cv.put(COL_LAST_MODIFIED, record.lastModified);
            cv.put(COL_PARENT_LAST_MODIFIED, record.parentLastModified);
            cv.put(COL_ENTRY_LAST_MODIFIED, record.entryLastModified);
            cv.put(COL_ENTRY_FILE_SIZE, record.entryFileSize);
            cv.put(COL_UPDATED_AT, record.updatedAt);
            getWritableDatabase().insertWithOnConflict(
                    TABLE_DETECTIONS, null, cv, SQLiteDatabase.CONFLICT_REPLACE);
        } catch (Exception ignored) {
        }
    }

    /** Deletes one row by canonical path; failures are ignored (best effort). */
    private synchronized void deleteByPath(String canonicalPath, String table) {
        if (canonicalPath == null || canonicalPath.isEmpty()) return;
        try {
            getWritableDatabase().delete(table,
                    COL_CANONICAL_PATH + " = ?", new String[]{canonicalPath});
        } catch (Exception ignored) {
        }
    }

    /** Deletes every row of one table; failures are ignored (best effort). */
    private synchronized void clearTable(String table) {
        try {
            getWritableDatabase().delete(table, null, null);
        } catch (Exception ignored) {
        }
    }

    @Override
    public synchronized void deleteDetection(String canonicalPath) {
        deleteByPath(canonicalPath, TABLE_DETECTIONS);
    }

    @Override
    public synchronized void clearDetections() {
        clearTable(TABLE_DETECTIONS);
    }

    @Override
    public synchronized CachedArchiveRecord getArchive(String canonicalPath) {
        if (canonicalPath == null || canonicalPath.isEmpty()) return null;
        try (Cursor c = getReadableDatabase().query(
                TABLE_ARCHIVES,
                null,
                COL_CANONICAL_PATH + " = ?",
                new String[]{canonicalPath},
                null,
                null,
                null,
                "1")) {
            if (c != null && c.moveToFirst()) {
                CachedArchiveRecord rec = new CachedArchiveRecord();
                rec.canonicalPath = c.getString(c.getColumnIndexOrThrow(COL_CANONICAL_PATH));
                rec.fileSize = c.getLong(c.getColumnIndexOrThrow(COL_FILE_SIZE));
                rec.lastModified = c.getLong(c.getColumnIndexOrThrow(COL_LAST_MODIFIED));
                rec.hasZipSlipViolation = c.getInt(c.getColumnIndexOrThrow(COL_HAS_ZIP_SLIP)) != 0;
                rec.errorMessage = c.getString(c.getColumnIndexOrThrow(COL_ERROR_MESSAGE));
                rec.overallReportJson = c.getString(c.getColumnIndexOrThrow(COL_OVERALL_REPORT_JSON));
                rec.subProjectsJson = c.getString(c.getColumnIndexOrThrow(COL_SUBPROJECTS_JSON));
                rec.updatedAt = c.getLong(c.getColumnIndexOrThrow(COL_UPDATED_AT));
                return rec;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    @Override
    public synchronized void upsertArchive(CachedArchiveRecord record) {
        if (record == null || record.canonicalPath == null || record.canonicalPath.isEmpty()) return;
        try {
            ContentValues cv = new ContentValues();
            cv.put(COL_CANONICAL_PATH, record.canonicalPath);
            cv.put(COL_FILE_SIZE, record.fileSize);
            cv.put(COL_LAST_MODIFIED, record.lastModified);
            cv.put(COL_HAS_ZIP_SLIP, record.hasZipSlipViolation ? 1 : 0);
            cv.put(COL_ERROR_MESSAGE, record.errorMessage);
            cv.put(COL_OVERALL_REPORT_JSON, record.overallReportJson);
            cv.put(COL_SUBPROJECTS_JSON, record.subProjectsJson);
            cv.put(COL_UPDATED_AT, record.updatedAt);
            getWritableDatabase().insertWithOnConflict(
                    TABLE_ARCHIVES, null, cv, SQLiteDatabase.CONFLICT_REPLACE);
        } catch (Exception ignored) {
        }
    }

    @Override
    public synchronized void deleteArchive(String canonicalPath) {
        deleteByPath(canonicalPath, TABLE_ARCHIVES);
    }

    @Override
    public synchronized void clearArchives() {
        clearTable(TABLE_ARCHIVES);
    }

    private static CachedDetectionRecord readDetectionCursor(Cursor c) {
        CachedDetectionRecord r = new CachedDetectionRecord();
        r.canonicalPath = c.getString(c.getColumnIndexOrThrow(COL_CANONICAL_PATH));
        r.itemType = c.getString(c.getColumnIndexOrThrow(COL_ITEM_TYPE));
        r.detectionStatus = c.getString(c.getColumnIndexOrThrow(COL_STATUS));
        r.selectedEntry = c.getString(c.getColumnIndexOrThrow(COL_SELECTED_ENTRY));
        r.displayTitle = c.getString(c.getColumnIndexOrThrow(COL_DISPLAY_TITLE));
        r.rootPath = c.getString(c.getColumnIndexOrThrow(COL_ROOT_PATH));
        r.entryPointsJson = c.getString(c.getColumnIndexOrThrow(COL_ENTRY_POINTS_JSON));
        r.missingDepsJson = c.getString(c.getColumnIndexOrThrow(COL_MISSING_DEPS_JSON));
        r.allFilesJson = c.getString(c.getColumnIndexOrThrow(COL_ALL_FILES_JSON));
        r.htmlCount = c.getInt(c.getColumnIndexOrThrow(COL_HTML_COUNT));
        r.cssCount = c.getInt(c.getColumnIndexOrThrow(COL_CSS_COUNT));
        r.jsCount = c.getInt(c.getColumnIndexOrThrow(COL_JS_COUNT));
        r.imageCount = c.getInt(c.getColumnIndexOrThrow(COL_IMAGE_COUNT));
        r.fontCount = c.getInt(c.getColumnIndexOrThrow(COL_FONT_COUNT));
        r.otherAssetCount = c.getInt(c.getColumnIndexOrThrow(COL_OTHER_COUNT));
        r.fileSize = c.getLong(c.getColumnIndexOrThrow(COL_FILE_SIZE));
        r.lastModified = c.getLong(c.getColumnIndexOrThrow(COL_LAST_MODIFIED));
        r.parentLastModified = c.getLong(c.getColumnIndexOrThrow(COL_PARENT_LAST_MODIFIED));
        r.entryLastModified = c.getLong(c.getColumnIndexOrThrow(COL_ENTRY_LAST_MODIFIED));
        r.entryFileSize = c.getLong(c.getColumnIndexOrThrow(COL_ENTRY_FILE_SIZE));
        r.updatedAt = c.getLong(c.getColumnIndexOrThrow(COL_UPDATED_AT));
        return r;
    }
}

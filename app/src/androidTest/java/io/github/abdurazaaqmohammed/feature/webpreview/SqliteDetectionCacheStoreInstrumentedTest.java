package io.github.abdurazaaqmohammed.feature.webpreview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import android.content.Context;
import android.content.ContextWrapper;
import android.database.DatabaseErrorHandler;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import java.io.File;

import io.github.abdurazaaqmohammed.feature.webpreview.detector.DetectionCacheStore;
import io.github.abdurazaaqmohammed.feature.webpreview.detector.SqliteDetectionCacheStore;

public class SqliteDetectionCacheStoreInstrumentedTest {

    private static final String DB_NAME = "web_preview_detection_cache.db";

    @Test
    public void upgradesVersionTwoAndDiscardsBothPersistedReportCaches() {
        Context context = new IsolatedDatabaseContext(
                InstrumentationRegistry.getInstrumentation().getTargetContext());
        try {
            // Versions 2 and 3 share a schema. Seed that schema on disk with a
            // version-2 header, without opening the current helper first.
            try (SqliteDetectionCacheStore schema = new SqliteDetectionCacheStore(context);
                 SQLiteDatabase oldDb = context.openOrCreateDatabase(DB_NAME, Context.MODE_PRIVATE, null)) {
                schema.onCreate(oldDb);
                oldDb.execSQL("INSERT INTO detection_cache (canonical_path, item_type, detection_status, missing_deps_json) "
                        + "VALUES ('stale-page', 'HTML_FILE', 'SUPPORTED', '[]')");
                oldDb.execSQL("INSERT INTO archive_cache (canonical_path, overall_report_json) "
                        + "VALUES ('stale-archive', '{\"status\":\"SUPPORTED\"}')");
                oldDb.setVersion(2);
                assertEquals(2, oldDb.getVersion());
                assertEquals(1L, DatabaseUtils.queryNumEntries(oldDb, "detection_cache"));
                assertEquals(1L, DatabaseUtils.queryNumEntries(oldDb, "archive_cache"));
            }

            try (SqliteDetectionCacheStore upgraded = new SqliteDetectionCacheStore(context)) {
                SQLiteDatabase db = upgraded.getWritableDatabase();
                assertEquals(3, db.getVersion());
                // Query the real tables too: cache getters deliberately swallow SQL failures.
                assertEquals(0L, DatabaseUtils.queryNumEntries(db, "detection_cache"));
                assertEquals(0L, DatabaseUtils.queryNumEntries(db, "archive_cache"));
                assertNull(upgraded.getDetection("stale-page"));
                assertNull(upgraded.getArchive("stale-archive"));

                DetectionCacheStore.CachedDetectionRecord detection = new DetectionCacheStore.CachedDetectionRecord();
                detection.canonicalPath = "fresh-page";
                detection.itemType = "HTML_FILE";
                detection.detectionStatus = "PARTIALLY_SUPPORTED";
                detection.missingDepsJson = "[\"page_files/app.js\"]";
                upgraded.upsertDetection(detection);
                DetectionCacheStore.CachedArchiveRecord archive = new DetectionCacheStore.CachedArchiveRecord();
                archive.canonicalPath = "fresh-archive";
                archive.overallReportJson = "{\"status\":\"PARTIALLY_SUPPORTED\"}";
                upgraded.upsertArchive(archive);
            }

            try (SqliteDetectionCacheStore reopened = new SqliteDetectionCacheStore(context)) {
                DetectionCacheStore.CachedDetectionRecord detection = reopened.getDetection("fresh-page");
                DetectionCacheStore.CachedArchiveRecord archive = reopened.getArchive("fresh-archive");
                assertNotNull(detection);
                assertNotNull(archive);
                assertEquals("[\"page_files/app.js\"]", detection.missingDepsJson);
                assertEquals("{\"status\":\"PARTIALLY_SUPPORTED\"}", archive.overallReportJson);
            }
        } finally {
            context.deleteDatabase(DB_NAME);
        }
    }

    private static final class IsolatedDatabaseContext extends ContextWrapper {
        private final String prefix = "webpreview-upgrade-" + System.nanoTime() + "-";

        IsolatedDatabaseContext(Context base) {
            super(base);
        }

        @Override
        public Context getApplicationContext() {
            return this;
        }

        @Override
        public File getDatabasePath(String name) {
            return super.getDatabasePath(prefix + name);
        }

        @Override
        public SQLiteDatabase openOrCreateDatabase(String name, int mode, SQLiteDatabase.CursorFactory factory) {
            return super.openOrCreateDatabase(prefix + name, mode, factory);
        }

        @Override
        public SQLiteDatabase openOrCreateDatabase(String name, int mode, SQLiteDatabase.CursorFactory factory,
                                                  DatabaseErrorHandler errorHandler) {
            return super.openOrCreateDatabase(prefix + name, mode, factory, errorHandler);
        }

        @Override
        public boolean deleteDatabase(String name) {
            return super.deleteDatabase(prefix + name);
        }
    }
}

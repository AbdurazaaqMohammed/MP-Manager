package io.github.abdurazaaqmohammed.ui.database;

import android.content.Context;
import android.content.Intent;
import android.text.TextUtils;

import androidx.annotation.Nullable;

import java.io.File;
import java.util.Locale;

import io.github.abdurazaaqmohammed.feature.database.DatabaseFiles;
import io.github.abdurazaaqmohammed.feature.database.DatabaseFormat;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.database.H2ViewerActivity;
import io.github.abdurazaaqmohammed.ui.database.KeyValueViewerActivity;
import io.github.abdurazaaqmohammed.ui.database.RealmViewerActivity;
import io.github.abdurazaaqmohammed.ui.database.SqliteViewerActivity;

/**
 * Sends a database file to the editor that can actually handle it.
 *
 * <p>Detection is content-first, so an extensionless app database still opens
 * correctly and a misnamed file does not fool the router. Formats with a
 * working engine open their editor; the rest get a clear inspector dialog
 * instead of a silent failure or a false claim of support.</p>
 */
public final class DatabaseOpen {

    private DatabaseOpen() {
    }

    private static final String[] SQLITE_SIDECAR_SUFFIXES = {"-wal", "-shm", "-journal"};

    public static boolean isSqliteSidecarName(@Nullable String name) {
        if (name == null) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        for (String suffix : SQLITE_SIDECAR_SUFFIXES) {
            if (lower.endsWith(suffix)) return true;
        }
        return false;
    }

    /**
     * Returns the companion main database file for a {@code -wal}, {@code -shm},
     * or {@code -journal} sidecar, without checking that it exists. Returns
     * {@code null} when {@code sidecar} is not a sidecar file or has no parent.
     * Callers that can see elevated listings should check existence themselves.
     */
    @Nullable
    public static File mainDatabaseCandidateForSidecar(@Nullable File sidecar) {
        if (sidecar == null) return null;
        String name = sidecar.getName();
        String lower = name.toLowerCase(Locale.ROOT);
        for (String suffix : SQLITE_SIDECAR_SUFFIXES) {
            if (lower.endsWith(suffix) && name.length() > suffix.length()) {
                File parent = sidecar.getParentFile();
                if (parent == null) return null;
                String mainName = name.substring(0, name.length() - suffix.length());
                return new File(parent, mainName);
            }
        }
        return null;
    }

    /**
     * When {@code sidecar} is a {@code -wal}, {@code -shm}, or {@code -journal}
     * file whose companion main database exists in the same directory, returns
     * that main file; otherwise {@code null}.
     */
    @Nullable
    public static File resolveMainDatabaseForSidecar(@Nullable File sidecar) {
        File mainFile = mainDatabaseCandidateForSidecar(sidecar);
        if (mainFile != null && mainFile.isFile()) return mainFile;
        return null;
    }

    /**
     * @param readable staged copy that can be read by the editor
     * @param original the path the save must land on
     */
    public static void openFile(Context context, File readable, File original) {
        if (readable == null || !readable.isFile()) {
            showMessage(context, context.getString(R.string.cannot_open_item));
            return;
        }
        DatabaseFormat format = DatabaseFormat.detect(readable);
        Intent intent;
        switch (format.kind) {
            case SQLITE:
                intent = new Intent(context, SqliteViewerActivity.class)
                        .putExtra(SqliteViewerActivity.EXTRA_DB_PATH, readable.getAbsolutePath())
                        .putExtra(SqliteViewerActivity.EXTRA_ORIGINAL_PATH, pathOf(original, readable))
                        .putExtra(SqliteViewerActivity.EXTRA_ENCRYPTED, false);
                context.startActivity(intent);
                return;
            case SQLCIPHER:
                intent = new Intent(context, SqliteViewerActivity.class)
                        .putExtra(SqliteViewerActivity.EXTRA_DB_PATH, readable.getAbsolutePath())
                        .putExtra(SqliteViewerActivity.EXTRA_ORIGINAL_PATH, pathOf(original, readable))
                        .putExtra(SqliteViewerActivity.EXTRA_ENCRYPTED, true);
                context.startActivity(intent);
                return;
            case H2:
                intent = new Intent(context, H2ViewerActivity.class)
                        .putExtra(H2ViewerActivity.EXTRA_DB_PATH, readable.getAbsolutePath())
                        .putExtra(H2ViewerActivity.EXTRA_ORIGINAL_PATH, pathOf(original, readable));
                context.startActivity(intent);
                return;
            case REALM:
                openRealm(context, readable, original);
                return;
            case LEVELDB:
            case ROCKSDB:
                openKeyValue(context, readable, original);
                return;
            default:
                showInspector(context, format, pathOf(original, readable));
        }
    }

    /** Entry point for a directory-format database (LevelDB, RocksDB, Realm). */
    public static void openDirectory(Context context, File directory) {
        if (directory == null || !directory.isDirectory()) {
            showMessage(context, context.getString(R.string.cannot_open_item));
            return;
        }
        DatabaseFormat format = DatabaseFormat.detect(directory);
        switch (format.kind) {
            case REALM:
                openRealm(context, directory, directory);
                return;
            case LEVELDB:
            case ROCKSDB:
                openKeyValue(context, directory, directory);
                return;
            default:
                showInspector(context, format, directory.getAbsolutePath());
        }
    }

    private static void openRealm(Context context, File readable, File original) {
        Intent intent = new Intent(context, RealmViewerActivity.class)
                .putExtra(RealmViewerActivity.EXTRA_DB_PATH, readable.getAbsolutePath())
                .putExtra(RealmViewerActivity.EXTRA_ORIGINAL_PATH, pathOf(original, readable));
        context.startActivity(intent);
    }

    private static void openKeyValue(Context context, File readable, File original) {
        Intent intent = new Intent(context, KeyValueViewerActivity.class)
                .putExtra(KeyValueViewerActivity.EXTRA_DB_PATH, readable.getAbsolutePath())
                .putExtra(KeyValueViewerActivity.EXTRA_ORIGINAL_PATH, pathOf(original, readable));
        context.startActivity(intent);
    }

    private static String pathOf(@Nullable File original, File readable) {
        return original != null ? original.getAbsolutePath() : readable.getAbsolutePath();
    }

    /** Explains a detected format that has no editor yet, without overclaiming. */
    public static void showInspector(Context context, DatabaseFormat format, String path) {
        StringBuilder body = new StringBuilder();
        body.append(format.label()).append('\n')
                .append(format.description()).append('\n');
        if (!TextUtils.isEmpty(format.detail)) {
            body.append(format.detail).append('\n');
        }
        body.append('\n').append(path).append('\n');
        File file = format.file;
        if (file != null && file.isFile()) {
            body.append(formatSize(file.length()));
        } else if (file != null && file.isDirectory()) {
            body.append(context.getString(R.string.database_folder_size,
                    formatSize(DatabaseFiles.sizeOf(file))));
        }
        if (!format.editable()) {
            body.append('\n').append(context.getString(R.string.database_read_only_format));
        }
        DialogUtil.showStyled(BaseDialog.builder(context)
                .setTitle(R.string.database_inspector_title)
                .setMessage(body.toString())
                .setPositiveButton(android.R.string.ok, null));
    }

    private static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        double value = bytes;
        String[] units = {"KB", "MB", "GB", "TB"};
        for (String unit : units) {
            value /= 1024.0;
            if (value < 1024.0) return String.format(Locale.ROOT, "%.1f %s", value, unit);
        }
        return String.format(Locale.ROOT, "%.1f PB", value / 1024.0);
    }

    private static void showMessage(Context context, String message) {
        DialogUtil.showStyled(BaseDialog.builder(context)
                .setTitle(R.string.database_inspector_title)
                .setMessage(message)
                .setPositiveButton(android.R.string.ok, null));
    }
}

package io.github.abdurazaaqmohammed.ui.database.graph;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;

import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.database.graph.GraphSvgExporter;
import io.github.abdurazaaqmohammed.domain.database.graph.LayoutResult;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.editor.dex.GraphDot.GraphImageExporter;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Exports the current graph layout as a shared SVG or PNG file. */
public final class GraphExportController {

    private static final AtomicBoolean IN_FLIGHT = new AtomicBoolean(false);
    private static final String CACHE_SUBDIR = "graphs";

    private GraphExportController() {
    }

    /** Shows the export format dialog for one laid-out graph. */
    public static void showDialog(Activity activity, LayoutResult layout,
                                 @Nullable String focusTable) {
        if (layout == null || layout.boxes.isEmpty()) {
            MpFeedback.show(activity,
                    activity.getString(R.string.sqlite_graph_export_not_ready), null);
            return;
        }
        boolean records = layout.graph != null && layout.graph.isRecordGraph();
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        builder.setTitle(R.string.sqlite_graph_export_title);
        builder.setMessage(R.string.sqlite_graph_export_message);
        builder.setPositiveButton(R.string.drawable_preview_share_png,
                (dialog, which) -> export(activity, layout, records, focusTable, true));
        builder.setNeutralButton(R.string.sqlite_graph_export_svg,
                (dialog, which) -> export(activity, layout, records, focusTable, false));
        builder.setNegativeButton(R.string.cancel, null);
        DialogUtil.showHorizontal(builder);
    }

    private static void export(Activity activity, LayoutResult layout, boolean records,
                               @Nullable String focusTable, boolean png) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        if (!IN_FLIGHT.compareAndSet(false, true)) return;
        GraphSvgExporter.Options options = new GraphSvgExporter.Options(
                activity.getString(records
                        ? R.string.sqlite_graph_title_records : R.string.sqlite_graph_canvas));
        options.legendPrimaryKey = activity.getString(R.string.database_field_primary);
        options.legendForeignKey = activity.getString(R.string.sqlite_graph_legend_fk);
        options.legendMany = activity.getString(R.string.sqlite_graph_legend_many);
        options.legendOne = activity.getString(R.string.sqlite_graph_legend_one);
        options.legendInferred = activity.getString(R.string.sqlite_graph_legend_inferred);
        AppExecutors.io().execute(() -> {
            Bitmap bitmap = null;
            try {
                String svg = GraphSvgExporter.toSvg(layout, options);
                File dir = new File(activity.getApplicationContext().getCacheDir(),
                        CACHE_SUBDIR);
                String base = fileName(records, focusTable);
                File output;
                String mime;
                if (png) {
                    bitmap = GraphImageExporter.renderToBitmap(svg,
                            GraphImageExporter.MAX_LONG_EDGE);
                    output = new File(dir, base + ".png");
                    GraphImageExporter.savePng(bitmap, output);
                    mime = "image/png";
                } else {
                    ensureDirectory(dir);
                    output = new File(dir, base + ".svg");
                    try (FileOutputStream stream = new FileOutputStream(output)) {
                        stream.write(svg.getBytes(StandardCharsets.UTF_8));
                    }
                    mime = "image/svg+xml";
                }
                final File shared = output;
                final String sharedMime = mime;
                AppExecutors.runOnUiIfAlive(activity,
                        () -> share(activity, shared, sharedMime));
            } catch (Throwable error) {
                final String message = error.getMessage() == null
                        ? error.getClass().getSimpleName() : error.getMessage();
                AppExecutors.runOnUiIfAlive(activity, () -> MpFeedback.show(activity,
                        activity.getString(R.string.sqlite_graph_export_failed, message),
                        null));
            } finally {
                if (bitmap != null) bitmap.recycle();
                IN_FLIGHT.set(false);
            }
        });
    }

    private static void share(Activity activity, File file, String mime) {
        Uri uri = FileProvider.getUriForFile(activity,
                activity.getPackageName() + ".provider", file);
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType(mime)
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        activity.startActivity(Intent.createChooser(send,
                activity.getString(R.string.share)));
    }

    private static void ensureDirectory(File dir) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
            throw new IOException("Cannot create " + dir);
        }
    }

    private static String fileName(boolean records, @Nullable String focusTable) {
        StringBuilder out = new StringBuilder(records ? "mp_db_records_" : "mp_db_schema_");
        if (records && focusTable != null) {
            for (int i = 0; i < focusTable.length() && out.length() < 48; i++) {
                char c = focusTable.charAt(i);
                boolean allowed = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                        || (c >= '0' && c <= '9') || c == '_' || c == '-';
                out.append(allowed ? Character.toLowerCase(c) : '_');
            }
            out.append('_');
        }
        out.append(System.currentTimeMillis());
        return out.toString().toLowerCase(Locale.ROOT);
    }
}

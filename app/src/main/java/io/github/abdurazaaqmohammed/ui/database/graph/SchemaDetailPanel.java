package io.github.abdurazaaqmohammed.ui.database.graph;

import android.app.Activity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.database.graph.SchemaColumn;
import io.github.abdurazaaqmohammed.domain.database.graph.SchemaForeignKey;
import io.github.abdurazaaqmohammed.domain.database.graph.SchemaIndex;
import io.github.abdurazaaqmohammed.domain.database.graph.SchemaNode;
import io.github.abdurazaaqmohammed.domain.database.graph.SchemaPreview;
import io.github.abdurazaaqmohammed.domain.database.graph.SchemaSource;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Bottom detail card for the selected schema graph node. */
public final class SchemaDetailPanel {

    /** Opens a table or view in the Data tab. */
    public interface OpenTableListener {
        void onOpenTable(String name);
    }

    private final Activity activity;
    private final View root;
    private final TextView title;
    private final TextView meta;
    private final TextView columnsHeader;
    private final TextView columnsText;
    private final TextView indexesHeader;
    private final TextView indexesText;
    private final TextView fksHeader;
    private final TextView fksText;
    private final View previewHeaderRow;
    private final TextView previewStatus;
    private final TextView previewText;
    private final MaterialButton previewButton;
    private final MaterialButton openDataButton;
    private final OpenTableListener openTableListener;
    private SchemaNode node;
    private SchemaSource source;
    private long previewToken;
    private boolean disposed;
    private Runnable dismissListener;

    public SchemaDetailPanel(Activity activity, View root, OpenTableListener openTableListener) {
        this.activity = activity;
        this.root = root;
        this.openTableListener = openTableListener;
        title = root.findViewById(R.id.graphDetailTitle);
        meta = root.findViewById(R.id.graphDetailMeta);
        columnsHeader = root.findViewById(R.id.graphDetailColumnsHeader);
        columnsText = root.findViewById(R.id.graphDetailColumnsText);
        indexesHeader = root.findViewById(R.id.graphDetailIndexesHeader);
        indexesText = root.findViewById(R.id.graphDetailIndexesText);
        fksHeader = root.findViewById(R.id.graphDetailFksHeader);
        fksText = root.findViewById(R.id.graphDetailFksText);
        previewHeaderRow = root.findViewById(R.id.graphDetailPreviewRow);
        previewStatus = root.findViewById(R.id.graphDetailPreviewStatus);
        previewText = root.findViewById(R.id.graphDetailPreviewText);
        previewButton = root.findViewById(R.id.graphDetailPreviewButton);
        openDataButton = root.findViewById(R.id.graphDetailOpenData);
        AppFont.applyTo(title);
        AppFont.applyTo(meta);
        AppFont.applyTo(previewStatus);
        AppFont.applyTo(openDataButton);
        FrameLayout closeSlot = root.findViewById(R.id.graphDetailCloseSlot);
        MaterialButton close = UiButtons.createIcon(activity, R.drawable.ic_close, R.string.close);
        close.setOnClickListener(v -> closeAndNotify());
        closeSlot.addView(close, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        previewButton.setOnClickListener(v -> loadPreview());
        openDataButton.setOnClickListener(v -> {
            if (node == null || openTableListener == null) return;
            String target = node.queryName();
            hide();
            openTableListener.onOpenTable(target);
        });
    }

    public void setDismissListener(@Nullable Runnable listener) {
        dismissListener = listener;
    }

    public boolean isShowing() {
        return root.getVisibility() == View.VISIBLE;
    }

    public void show(SchemaNode node, @Nullable SchemaSource source) {
        if (disposed) return;
        this.node = node;
        this.source = source;
        previewToken++;
        title.setText(node.displayTitle());
        meta.setText(buildMeta(node));
        columnsHeader.setText(node.record ? R.string.sqlite_fields : R.string.sqlite_graph_columns);
        columnsText.setText(buildColumns(node));
        previewStatus.setText("");
        previewText.setText("");
        previewButton.setEnabled(true);
        if (node.record) {
            showSections(false);
        } else {
            showSections(true);
            indexesText.setText(buildIndexes(node));
            fksText.setText(buildForeignKeys(node));
        }
        root.setVisibility(View.VISIBLE);
    }

    private void showSections(boolean schemaSections) {
        int visibility = schemaSections ? View.VISIBLE : View.GONE;
        indexesHeader.setVisibility(visibility);
        indexesText.setVisibility(visibility);
        fksHeader.setVisibility(visibility);
        fksText.setVisibility(visibility);
        previewHeaderRow.setVisibility(visibility);
        previewStatus.setVisibility(visibility);
        previewText.setVisibility(visibility);
    }

    public void hide() {
        previewToken++;
        node = null;
        source = null;
        previewButton.setEnabled(true);
        previewStatus.setText("");
        previewText.setText("");
        root.setVisibility(View.GONE);
    }

    public void dispose() {
        disposed = true;
        previewToken++;
        previewButton.setOnClickListener(null);
        openDataButton.setOnClickListener(null);
        root.setVisibility(View.GONE);
    }

    private void closeAndNotify() {
        hide();
        if (dismissListener != null) dismissListener.run();
    }

    private void loadPreview() {
        if (node == null || source == null || disposed || node.record) return;
        final long token = ++previewToken;
        final String name = node.queryName();
        final SchemaSource activeSource = source;
        previewButton.setEnabled(false);
        previewStatus.setText(R.string.sqlite_schema_loading);
        previewText.setText("");
        AppExecutors.io().execute(() -> {
            try {
                final SchemaPreview.Result result = SchemaPreview.load(activeSource, name);
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (disposed || token != previewToken) return;
                    previewButton.setEnabled(true);
                    previewStatus.setText(R.string.sqlite_graph_preview_limit);
                    previewText.setText(formatPreview(result));
                });
            } catch (Exception e) {
                final String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (disposed || token != previewToken) return;
                    previewButton.setEnabled(true);
                    previewStatus.setText(activity.getString(R.string.sqlite_query_error, message));
                    previewText.setText("");
                });
            }
        });
    }

    private String buildMeta(SchemaNode node) {
        StringBuilder out = new StringBuilder(node.badge());
        if (node.record) {
            out.append(" · ").append(node.tableName);
            return out.toString();
        }
        if (node.withoutRowId) out.append(" · WITHOUT ROWID");
        if (node.compositePrimaryKey()) {
            out.append(" · PK (").append(join(node.primaryKeyColumns, ", ")).append(')');
        }
        return out.toString();
    }

    private String buildColumns(SchemaNode node) {
        if (node.columns.isEmpty()) return activity.getString(R.string.sqlite_graph_none);
        StringBuilder out = new StringBuilder();
        if (node.record) {
            for (SchemaColumn column : node.columns) {
                if (out.length() > 0) out.append('\n');
                out.append(column.name).append("  ").append(column.displayValue());
            }
            return out.toString();
        }
        for (SchemaColumn column : node.columns) {
            if (out.length() > 0) out.append('\n');
            out.append(column.name).append("  ").append(column.typeLabel());
            List<String> indicators = column.indicators();
            if (!indicators.isEmpty()) {
                out.append("  [").append(join(indicators, " · ")).append(']');
            }
            if (column.defaultValue != null && !column.defaultValue.isEmpty()) {
                out.append("  DEFAULT ").append(column.defaultValue);
            }
        }
        return out.toString();
    }

    private String buildIndexes(SchemaNode node) {
        if (node.indexes.isEmpty()) return activity.getString(R.string.sqlite_graph_none);
        StringBuilder out = new StringBuilder();
        for (SchemaIndex index : node.indexes) {
            if (out.length() > 0) out.append('\n');
            out.append(index.name).append(" (")
                    .append(index.columns.isEmpty()
                            ? activity.getString(R.string.sqlite_graph_none)
                            : join(index.columns, ", "))
                    .append(')');
            if (index.unique) {
                out.append(" · ").append(activity.getString(R.string.sqlite_index_unique_yes));
            }
            if (index.partial) {
                out.append(" · ").append(activity.getString(R.string.sqlite_index_partial));
            }
        }
        return out.toString();
    }

    private String buildForeignKeys(SchemaNode node) {
        if (node.foreignKeys.isEmpty()) return activity.getString(R.string.sqlite_graph_none);
        StringBuilder out = new StringBuilder();
        for (SchemaForeignKey fk : node.foreignKeys) {
            if (out.length() > 0) out.append('\n');
            out.append(join(fk.fromColumns, ", ")).append(" → ").append(fk.toTable);
            if (!fk.toColumns.isEmpty()) {
                out.append(" (").append(join(fk.toColumns, ", ")).append(')');
            }
            if (fk.onUpdate != null && !fk.onUpdate.isEmpty()
                    && !"NO ACTION".equalsIgnoreCase(fk.onUpdate)) {
                out.append(" · ON UPDATE ").append(fk.onUpdate);
            }
            if (fk.onDelete != null && !fk.onDelete.isEmpty()
                    && !"NO ACTION".equalsIgnoreCase(fk.onDelete)) {
                out.append(" · ON DELETE ").append(fk.onDelete);
            }
        }
        return out.toString();
    }

    private String formatPreview(SchemaPreview.Result result) {
        if (result.rows.isEmpty()) return activity.getString(R.string.sqlite_empty_table);
        StringBuilder out = new StringBuilder(join(result.columns, " | "));
        for (List<String> row : result.rows) {
            out.append('\n');
            for (int i = 0; i < row.size(); i++) {
                if (i > 0) out.append(" | ");
                out.append(tail(row.get(i)));
            }
        }
        return out.toString();
    }

    private static String tail(String value) {
        if (value == null) return "NULL";
        if (value.length() <= 160) return value;
        return value.substring(0, 159) + "…";
    }

    private static String join(List<String> values, String separator) {
        List<String> kept = new ArrayList<>();
        for (String value : values) {
            if (value != null) kept.add(value);
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < kept.size(); i++) {
            if (i > 0) out.append(separator);
            out.append(kept.get(i));
        }
        return out.toString();
    }
}

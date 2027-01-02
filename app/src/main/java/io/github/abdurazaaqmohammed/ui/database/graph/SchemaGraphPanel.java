package io.github.abdurazaaqmohammed.ui.database.graph;

import android.app.Activity;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.database.graph.GraphLayout;
import io.github.abdurazaaqmohammed.domain.database.graph.LayoutResult;
import io.github.abdurazaaqmohammed.domain.database.graph.RecordGraphBuilder;
import io.github.abdurazaaqmohammed.domain.database.graph.SchemaExtractor;
import io.github.abdurazaaqmohammed.domain.database.graph.SchemaGraph;
import io.github.abdurazaaqmohammed.domain.database.graph.SchemaNode;
import io.github.abdurazaaqmohammed.domain.database.graph.SchemaSource;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Lazy graph page with schema and record modes, filters, and export. */
public final class SchemaGraphPanel {

    private static final long SEARCH_DEBOUNCE_MS = 180L;
    private static final float ZOOM_STEP = 1.35f;

    private final Activity activity;
    private final View root;
    private final SchemaGraphView canvas;
    private final TextInputLayout searchLayout;
    private final TextInputEditText searchInput;
    private final MaterialButtonToggleGroup modeToggle;
    private final View schemaFilters;
    private final View focusRow;
    private final MaterialButton focusButton;
    private final MaterialCheckBox showViewsBox;
    private final MaterialCheckBox showInternalBox;
    private final TextView summary;
    private final TextView status;
    private final TextView empty;
    private final SchemaDetailPanel detailPanel;

    private SqliteEditor editor;
    private SchemaSource source;
    private SchemaGraph fullGraph;
    private SchemaGraph recordGraph;
    private String recordFocusTable;
    private String focusTable;
    private LayoutResult currentLayout;
    private String query = "";
    private boolean showViews = true;
    private boolean recordsMode;
    private boolean loading;
    private boolean disposed;
    private long loadToken;
    private long recordToken;
    private long layoutToken;
    private Runnable pendingFilter;

    public SchemaGraphPanel(Activity activity,
                            @Nullable SchemaDetailPanel.OpenTableListener openTableListener) {
        this.activity = activity;
        LayoutInflater inflater = LayoutInflater.from(activity);
        root = inflater.inflate(R.layout.page_sqlite_graph, null, false);
        canvas = root.findViewById(R.id.graphCanvas);
        summary = root.findViewById(R.id.graphSummary);
        status = root.findViewById(R.id.graphStatus);
        empty = root.findViewById(R.id.graphEmpty);
        schemaFilters = root.findViewById(R.id.graphSchemaFilters);
        focusRow = root.findViewById(R.id.graphFocusRow);
        focusButton = root.findViewById(R.id.graphFocusButton);
        modeToggle = root.findViewById(R.id.graphModeToggle);
        showViewsBox = root.findViewById(R.id.graphShowViews);
        showInternalBox = root.findViewById(R.id.graphShowInternal);
        AppFont.applyTo(summary);
        AppFont.applyTo(status);
        AppFont.applyTo(empty);
        AppFont.applyTo(focusButton);
        AppFont.applyTo(showViewsBox);
        AppFont.applyTo(showInternalBox);

        searchLayout = root.findViewById(R.id.graphSearchLayout);
        searchLayout.setHint(R.string.sqlite_graph_search);
        searchLayout.setExpandedHintEnabled(false);
        searchLayout.setPlaceholderText(activity.getString(R.string.sqlite_graph_search));
        searchInput = searchLayout.findViewById(R.id.mp_search_input);
        searchInput.setSingleLine(true);
        AppFont.applyTo(searchInput);
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                query = s == null ? "" : s.toString();
                scheduleFilter();
            }
        });

        showViews = showViewsBox.isChecked();
        showViewsBox.setOnCheckedChangeListener((button, checked) -> {
            showViews = checked;
            applyFilterAndLayout();
        });
        showInternalBox.setOnCheckedChangeListener((button, checked) -> applyFilterAndLayout());

        modeToggle.check(R.id.graphModeSchema);
        modeToggle.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            boolean next = checkedId == R.id.graphModeRecords;
            if (next == recordsMode) return;
            setRecordsMode(next);
        });
        focusButton.setOnClickListener(v -> openFocusPicker());
        updateModeUi();

        addIconButton(R.id.graphExportSlot, R.drawable.ic_export_24,
                R.string.sqlite_graph_export_title, v -> exportCurrent());
        addIconButton(R.id.graphFitSlot, R.drawable.reset_focus_24px,
                R.string.sqlite_graph_fit, v -> canvas.fit());
        addIconButton(R.id.graphZoomOutSlot, R.drawable.zoom_out_24px,
                R.string.sqlite_graph_zoom_out, v -> canvas.zoomBy(1f / ZOOM_STEP));
        addIconButton(R.id.graphZoomInSlot, R.drawable.zoom_in_24px,
                R.string.sqlite_graph_zoom_in, v -> canvas.zoomBy(ZOOM_STEP));

        FrameLayout detailHost = root.findViewById(R.id.graphDetailHost);
        View detailView = inflater.inflate(R.layout.view_schema_detail, detailHost, false);
        detailHost.addView(detailView);
        detailPanel = new SchemaDetailPanel(activity, detailView, name -> {
            canvas.clearSelection();
            if (openTableListener != null) openTableListener.onOpenTable(name);
        });
        detailPanel.setDismissListener(() -> canvas.clearSelection());
        canvas.setNodeTapListener(node -> {
            if (node == null) detailPanel.hide();
            else detailPanel.show(node, source);
        });
    }

    public View view() {
        return root;
    }

    public void showFor(@Nullable SqliteEditor active) {
        if (disposed) return;
        if (active == null) {
            reset(null, false);
            return;
        }
        if (active != editor) {
            reset(active, true);
        } else if (fullGraph == null && !loading) {
            reload();
        }
    }

    public void reset(@Nullable SqliteEditor active, boolean loadNow) {
        if (disposed) return;
        loadToken++;
        recordToken++;
        layoutToken++;
        loading = false;
        fullGraph = null;
        recordGraph = null;
        recordFocusTable = null;
        focusTable = null;
        currentLayout = null;
        source = null;
        editor = active;
        canvas.setLayoutResult(null);
        detailPanel.hide();
        summary.setText("");
        status.setVisibility(View.GONE);
        empty.setVisibility(View.GONE);
        updateFocusButton();
        if (loadNow && active != null) reload();
    }

    public void onHidden() {
        if (disposed) return;
        searchInput.clearFocus();
    }

    public void reload() {
        if (disposed) return;
        SqliteEditor active = editor;
        if (active == null) return;
        final long token = ++loadToken;
        recordToken++;
        layoutToken++;
        loading = true;
        fullGraph = null;
        recordGraph = null;
        recordFocusTable = null;
        focusTable = null;
        currentLayout = null;
        source = null;
        canvas.setLayoutResult(null);
        detailPanel.hide();
        summary.setText("");
        empty.setVisibility(View.GONE);
        status.setText(R.string.sqlite_schema_loading);
        status.setVisibility(View.VISIBLE);
        updateFocusButton();

        final SchemaSource created;
        try {
            created = active.schemaSource();
        } catch (Exception e) {
            loading = false;
            showLoadError(Exceptions.briefMessage(e));
            return;
        }
        source = created;
        AppExecutors.io().execute(() -> {
            SchemaGraph extracted = null;
            String failure = null;
            try {
                extracted = SchemaExtractor.extract(created);
            } catch (Exception e) {
                failure = Exceptions.briefMessage(e);
            }
            final SchemaGraph graph = extracted;
            final String error = failure;
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (disposed || token != loadToken) return;
                loading = false;
                if (graph == null) {
                    fullGraph = null;
                    showLoadError(error == null ? "" : error);
                    return;
                }
                fullGraph = graph;
                focusTable = RecordGraphBuilder.defaultFocusTable(graph);
                updateFocusButton();
                if (recordsMode) ensureRecordGraphThenLayout();
                else applyFilterAndLayout();
            });
        });
    }

    public void dispose() {
        if (disposed) return;
        disposed = true;
        loadToken++;
        recordToken++;
        layoutToken++;
        loading = false;
        fullGraph = null;
        recordGraph = null;
        recordFocusTable = null;
        focusTable = null;
        currentLayout = null;
        source = null;
        if (pendingFilter != null) {
            AppExecutors.mainHandler().removeCallbacks(pendingFilter);
            pendingFilter = null;
        }
        detailPanel.dispose();
        canvas.setNodeTapListener(null);
        canvas.setLayoutResult(null);
    }

    private void setRecordsMode(boolean records) {
        if (disposed || recordsMode == records) return;
        recordsMode = records;
        recordToken++;
        layoutToken++;
        currentLayout = null;
        updateModeUi();
        canvas.clearSelection();
        detailPanel.hide();
        if (fullGraph == null) return;
        if (records) ensureRecordGraphThenLayout();
        else applyFilterAndLayout();
    }

    private void updateModeUi() {
        schemaFilters.setVisibility(recordsMode ? View.GONE : View.VISIBLE);
        focusRow.setVisibility(recordsMode ? View.VISIBLE : View.GONE);
        int hint = recordsMode
                ? R.string.sqlite_graph_search_records : R.string.sqlite_graph_search;
        searchLayout.setHint(hint);
        searchLayout.setPlaceholderText(activity.getString(hint));
        updateFocusButton();
    }

    private void updateFocusButton() {
        boolean hasFocus = focusTable != null && !focusTable.isEmpty();
        focusButton.setEnabled(hasFocus);
        focusButton.setText(activity.getString(R.string.sqlite_graph_focus_button,
                hasFocus ? focusTable : activity.getString(R.string.sqlite_graph_none)));
    }

    private void ensureRecordGraphThenLayout() {
        if (disposed || !recordsMode || fullGraph == null) return;
        if (focusTable == null || focusTable.isEmpty()) {
            focusTable = RecordGraphBuilder.defaultFocusTable(fullGraph);
            updateFocusButton();
        }
        if (focusTable == null || focusTable.isEmpty()) {
            recordGraph = null;
            recordFocusTable = null;
            currentLayout = null;
            layoutToken++;
            canvas.setLayoutResult(null);
            detailPanel.hide();
            summary.setText("");
            status.setVisibility(View.GONE);
            empty.setText(R.string.sqlite_no_tables);
            empty.setVisibility(View.VISIBLE);
            return;
        }
        if (recordGraph != null && focusTable.equals(recordFocusTable)) {
            applyFilterAndLayout();
            return;
        }
        final SchemaSource activeSource = source;
        if (activeSource == null) return;
        final SchemaGraph schema = fullGraph;
        final String focus = focusTable;
        final long token = ++recordToken;
        layoutToken++;
        currentLayout = null;
        canvas.setLayoutResult(null);
        detailPanel.hide();
        summary.setText("");
        empty.setVisibility(View.GONE);
        status.setText(R.string.sqlite_graph_records_loading);
        status.setVisibility(View.VISIBLE);
        AppExecutors.io().execute(() -> {
            SchemaGraph sampled = null;
            String failure = null;
            try {
                sampled = RecordGraphBuilder.build(schema, activeSource, focus);
            } catch (Exception e) {
                failure = Exceptions.briefMessage(e);
            }
            final SchemaGraph built = sampled;
            final String error = failure;
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (disposed || token != recordToken) return;
                if (built == null) {
                    showLoadError(error == null ? "" : error);
                    return;
                }
                recordGraph = built;
                recordFocusTable = focus;
                applyFilterAndLayout();
            });
        });
    }

    private void openFocusPicker() {
        if (disposed || fullGraph == null) return;
        List<String> tables = new ArrayList<>(RecordGraphBuilder.selectableTables(fullGraph));
        if (tables.isEmpty()) {
            MpFeedback.show(activity, activity.getString(R.string.sqlite_no_tables), null);
            return;
        }
        tables.sort(String::compareToIgnoreCase);
        final String[] items = tables.toArray(new String[0]);
        int checked = -1;
        for (int i = 0; i < items.length; i++) {
            if (items[i].equals(focusTable)) {
                checked = i;
                break;
            }
        }
        DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.sqlite_graph_focus_title)
                .setSingleChoiceItems(items, checked, (dialog, which) -> {
                    dialog.dismiss();
                    String selected = items[which];
                    if (selected.equals(focusTable)) return;
                    focusTable = selected;
                    recordGraph = null;
                    recordFocusTable = null;
                    updateFocusButton();
                    if (recordsMode) ensureRecordGraphThenLayout();
                })
                .setNegativeButton(R.string.cancel, null));
    }

    private void exportCurrent() {
        if (currentLayout == null || currentLayout.boxes.isEmpty()) {
            MpFeedback.show(activity,
                    activity.getString(R.string.sqlite_graph_export_not_ready), null);
            return;
        }
        GraphExportController.showDialog(activity, currentLayout,
                recordsMode ? focusTable : null);
    }

    private void addIconButton(int slotId, int iconRes, int labelRes,
                               View.OnClickListener listener) {
        FrameLayout slot = root.findViewById(slotId);
        MaterialButton button = UiButtons.createIcon(activity, iconRes, labelRes);
        button.setOnClickListener(listener);
        AppFont.applyTo(button);
        slot.addView(button, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
    }

    private void scheduleFilter() {
        if (disposed) return;
        if (pendingFilter != null) {
            AppExecutors.mainHandler().removeCallbacks(pendingFilter);
        }
        pendingFilter = () -> {
            pendingFilter = null;
            applyFilterAndLayout();
        };
        AppExecutors.mainHandler().postDelayed(pendingFilter, SEARCH_DEBOUNCE_MS);
    }

    private void applyFilterAndLayout() {
        if (disposed) return;
        SchemaGraph base = recordsMode ? recordGraph : fullGraph;
        if (base == null) return;
        SchemaGraph visible = recordsMode
                ? base.filter(query)
                : base.visible(showViews, showInternalBox.isChecked()).filter(query);
        updateSummary(visible);
        if (visible.nodes.isEmpty()) {
            layoutToken++;
            currentLayout = null;
            canvas.setLayoutResult(null);
            detailPanel.hide();
            status.setVisibility(View.GONE);
            if (recordsMode) {
                if (base.nodes.isEmpty()) {
                    String focus = focusTable == null
                            ? activity.getString(R.string.sqlite_graph_none) : focusTable;
                    empty.setText(activity.getString(
                            R.string.sqlite_graph_records_empty, focus));
                } else {
                    empty.setText(R.string.sqlite_graph_no_match);
                }
            } else {
                empty.setText(base.nodes.isEmpty()
                        ? R.string.sqlite_no_tables : R.string.sqlite_graph_no_match);
            }
            empty.setVisibility(View.VISIBLE);
            return;
        }
        empty.setVisibility(View.GONE);
        canvas.clearSelection();
        detailPanel.hide();
        currentLayout = null;
        status.setText(R.string.sqlite_schema_loading);
        status.setVisibility(View.VISIBLE);
        final long token = ++layoutToken;
        final SchemaGraph target = visible;
        final float density = activity.getResources().getDisplayMetrics().density;
        AppExecutors.cpu().execute(() -> {
            LayoutResult result = GraphLayout.layout(target, density);
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (disposed || token != layoutToken) return;
                status.setVisibility(View.GONE);
                detailPanel.hide();
                currentLayout = result;
                canvas.setLayoutResult(result);
            });
        });
    }

    private void updateSummary(SchemaGraph visible) {
        if (recordsMode) {
            String focus = focusTable == null
                    ? activity.getString(R.string.sqlite_graph_none) : focusTable;
            summary.setText(activity.getString(R.string.sqlite_graph_summary_records,
                    focus, visible.nodes.size(), visible.relations.size()));
            return;
        }
        int tables = 0;
        int views = 0;
        for (SchemaNode node : visible.nodes) {
            if (node.view) views++;
            else tables++;
        }
        summary.setText(activity.getString(R.string.sqlite_graph_summary,
                tables, views, visible.relations.size()));
    }

    private void showLoadError(String message) {
        status.setText(activity.getString(R.string.sqlite_query_error, message));
        status.setVisibility(View.VISIBLE);
    }
}

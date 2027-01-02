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
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.database.graph.GraphLayout;
import io.github.abdurazaaqmohammed.domain.database.graph.LayoutResult;
import io.github.abdurazaaqmohammed.domain.database.graph.SchemaExtractor;
import io.github.abdurazaaqmohammed.domain.database.graph.SchemaGraph;
import io.github.abdurazaaqmohammed.domain.database.graph.SchemaNode;
import io.github.abdurazaaqmohammed.domain.database.graph.SchemaSource;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Lazy schema graph page with search, filters, canvas controls, and detail card. */
public final class SchemaGraphPanel {

    private static final long SEARCH_DEBOUNCE_MS = 180L;
    private static final float ZOOM_STEP = 1.35f;

    private final Activity activity;
    private final View root;
    private final SchemaGraphView canvas;
    private final TextInputEditText searchInput;
    private final MaterialCheckBox showViewsBox;
    private final MaterialCheckBox showInternalBox;
    private final TextView summary;
    private final TextView status;
    private final TextView empty;
    private final SchemaDetailPanel detailPanel;

    private SqliteEditor editor;
    private SchemaSource source;
    private SchemaGraph fullGraph;
    private String query = "";
    private boolean showViews = true;
    private boolean loading;
    private boolean disposed;
    private long loadToken;
    private long layoutToken;
    private Runnable pendingFilter;

    public SchemaGraphPanel(Activity activity, @Nullable SchemaDetailPanel.OpenTableListener openTableListener) {
        this.activity = activity;
        LayoutInflater inflater = LayoutInflater.from(activity);
        root = inflater.inflate(R.layout.page_sqlite_graph, null, false);
        canvas = root.findViewById(R.id.graphCanvas);
        summary = root.findViewById(R.id.graphSummary);
        status = root.findViewById(R.id.graphStatus);
        empty = root.findViewById(R.id.graphEmpty);
        showViewsBox = root.findViewById(R.id.graphShowViews);
        showInternalBox = root.findViewById(R.id.graphShowInternal);
        AppFont.applyTo(summary);
        AppFont.applyTo(status);
        AppFont.applyTo(empty);
        AppFont.applyTo(showViewsBox);
        AppFont.applyTo(showInternalBox);

        TextInputLayout searchLayout = root.findViewById(R.id.graphSearchLayout);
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
        layoutToken++;
        loading = false;
        fullGraph = null;
        source = null;
        editor = active;
        canvas.setLayoutResult(null);
        detailPanel.hide();
        summary.setText("");
        status.setVisibility(View.GONE);
        empty.setVisibility(View.GONE);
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
        layoutToken++;
        loading = true;
        fullGraph = null;
        source = null;
        canvas.setLayoutResult(null);
        detailPanel.hide();
        summary.setText("");
        empty.setVisibility(View.GONE);
        status.setText(R.string.sqlite_schema_loading);
        status.setVisibility(View.VISIBLE);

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
                applyFilterAndLayout();
            });
        });
    }

    public void dispose() {
        if (disposed) return;
        disposed = true;
        loadToken++;
        layoutToken++;
        loading = false;
        fullGraph = null;
        source = null;
        if (pendingFilter != null) {
            AppExecutors.mainHandler().removeCallbacks(pendingFilter);
            pendingFilter = null;
        }
        detailPanel.dispose();
        canvas.setNodeTapListener(null);
        canvas.setLayoutResult(null);
    }

    private void addIconButton(int slotId, int iconRes, int labelRes, View.OnClickListener listener) {
        FrameLayout slot = root.findViewById(slotId);
        MaterialButton button = UiButtons.createIcon(activity, iconRes, labelRes);
        button.setOnClickListener(listener);
        AppFont.applyTo(button);
        slot.addView(button, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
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
        if (disposed || fullGraph == null) return;
        SchemaGraph visible = fullGraph
                .visible(showViews, showInternalBox.isChecked())
                .filter(query);
        updateSummary(visible);
        if (visible.nodes.isEmpty()) {
            layoutToken++;
            canvas.setLayoutResult(null);
            detailPanel.hide();
            status.setVisibility(View.GONE);
            empty.setText(fullGraph.nodes.isEmpty()
                    ? R.string.sqlite_no_tables : R.string.sqlite_graph_no_match);
            empty.setVisibility(View.VISIBLE);
            return;
        }
        empty.setVisibility(View.GONE);
        canvas.clearSelection();
        detailPanel.hide();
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
                canvas.setLayoutResult(result);
            });
        });
    }

    private void updateSummary(SchemaGraph visible) {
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

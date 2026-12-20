package io.github.ratul.topactivity.ui;

import android.content.Context;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.ratul.topactivity.analysis.UiAction;
import io.github.ratul.topactivity.analysis.UiActions;
import io.github.ratul.topactivity.analysis.UiBounds;
import io.github.ratul.topactivity.analysis.UiMeasurements;
import io.github.ratul.topactivity.analysis.UiNode;
import io.github.ratul.topactivity.analysis.UiSnapshot;
import io.github.ratul.topactivity.analysis.UiText;

/**
 * Builds grouped attribute rows for a selected node.
 */
public final class UiNodeAttributes {

    private static final int MAX_RESOURCE_CACHE = 256;
    private static final String[] MISSING_RESOURCE = new String[0];
    private static final Map<String, String[]> RESOURCE_CACHE = Collections.synchronizedMap(
            new LinkedHashMap<String, String[]>(MAX_RESOURCE_CACHE, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, String[]> eldest) {
                    return size() > MAX_RESOURCE_CACHE;
                }
            });

    private UiNodeAttributes() {
    }

    public static final class Row {
        public final String label;
        public final String value;
        public final boolean notable;

        Row(String label, String value, boolean notable) {
            this.label = label;
            this.value = value == null ? "" : value;
            this.notable = notable;
        }
    }

    public static final class Group {
        public final String title;
        public final List<Row> rows;

        Group(String title, List<Row> rows) {
            this.title = title;
            this.rows = rows;
        }
    }

    public static List<Group> build(Context context, UiSnapshot snapshot, UiNode node,
                                    boolean showEmpty) {
        List<Group> groups = new ArrayList<>();
        if (node == null) return groups;
        String none = context.getString(R.string.ui_analysis_value_none);
        float density = snapshot == null ? 1f : snapshot.density;

        List<Row> nodeRows = new ArrayList<>();
        addAlways(nodeRows, context.getString(R.string.ui_analysis_attr_index), String.valueOf(node.index));
        addAlways(nodeRows, context.getString(R.string.ui_analysis_attr_path), formatPath(node.path));
        addAlways(nodeRows, context.getString(R.string.ui_analysis_attr_depth), String.valueOf(node.depth));
        addAlways(nodeRows, context.getString(R.string.ui_analysis_attr_sibling), String.valueOf(node.siblingIndex));
        addAlways(nodeRows, context.getString(R.string.view_class), node.className);
        addText(nodeRows, context.getString(R.string.view_package), node.packageName, none);
        addText(nodeRows, context.getString(R.string.ui_analysis_attr_parent),
                node.parent == null ? "" : node.parent.className, none);
        addText(nodeRows, context.getString(R.string.view_id), node.resourceId, none);
        addText(nodeRows, context.getString(R.string.view_text), node.text, none);
        addText(nodeRows, context.getString(R.string.view_content_desc), node.contentDescription, none);
        addText(nodeRows, context.getString(R.string.ui_analysis_attr_hint), node.hintText, none);
        addText(nodeRows, context.getString(R.string.ui_analysis_attr_pane_title), node.paneTitle, none);
        addText(nodeRows, context.getString(R.string.ui_analysis_attr_tooltip), node.tooltipText, none);
        addText(nodeRows, context.getString(R.string.ui_analysis_attr_state_desc), node.stateDescription, none);
        addText(nodeRows, context.getString(R.string.ui_analysis_attr_container_title), node.containerTitle, none);
        addText(nodeRows, context.getString(R.string.ui_analysis_attr_supplemental_desc),
                node.supplementalDescription, none);
        addText(nodeRows, context.getString(R.string.ui_analysis_attr_error), node.error, none);
        addText(nodeRows, context.getString(R.string.ui_analysis_attr_unique_id), node.uniqueId, none);
        addAlways(nodeRows, context.getString(R.string.view_children_count), String.valueOf(node.children.size()));
        addAlways(nodeRows, context.getString(R.string.ui_analysis_attr_declared_children), String.valueOf(node.declaredChildCount));
        addAlways(nodeRows, context.getString(R.string.ui_analysis_attr_descendants), String.valueOf(countDescendants(node)));
        String[] resourceInt = resolveResourceId(context, node.resourceId);
        addText(nodeRows, context.getString(R.string.view_id_int), resourceInt == null ? "" : resourceInt[0], none);
        addText(nodeRows, context.getString(R.string.view_id_hex), resourceInt == null ? "" : resourceInt[1], none);
        groups.add(new Group(context.getString(R.string.ui_analysis_group_node), nodeRows));

        List<Row> geometry = new ArrayList<>();
        addAlways(geometry, context.getString(R.string.view_bounds), node.bounds.toString());
        addAlways(geometry, context.getString(R.string.view_location), node.bounds.left + ", " + node.bounds.top);
        addAlways(geometry, context.getString(R.string.view_size), context.getString(
                R.string.ui_analysis_size_px, node.bounds.width(), node.bounds.height()));
        addAlways(geometry, context.getString(R.string.ui_analysis_attr_size_dp), context.getString(
                R.string.ui_analysis_size_dp_format,
                Math.round(node.bounds.width() / density), Math.round(node.bounds.height() / density)));
        addAlways(geometry, context.getString(R.string.ui_analysis_attr_center),
                node.bounds.centerX() + ", " + node.bounds.centerY());
        addText(geometry, context.getString(R.string.ui_analysis_attr_bounds_in_parent),
                node.boundsInParent == null ? "" : node.boundsInParent.toString(), none);
        addText(geometry, context.getString(R.string.ui_analysis_attr_bounds_in_window),
                node.boundsInWindow == null ? "" : node.boundsInWindow.toString(), none);
        groups.add(new Group(context.getString(R.string.ui_analysis_group_geometry), geometry));

        List<Row> measurements = new ArrayList<>();
        if (snapshot != null) {
            UiMeasurements.Edges screen = UiMeasurements.marginsToScreen(
                    node, snapshot.screenWidth, snapshot.screenHeight);
            addAlways(measurements, context.getString(R.string.ui_analysis_attr_screen_margins),
                    formatEdges(context, screen, density));
        }
        UiMeasurements.Edges parentGaps = UiMeasurements.gapsToParent(node);
        if (parentGaps != null) {
            addAlways(measurements, context.getString(R.string.ui_analysis_attr_parent_gaps),
                    formatEdges(context, parentGaps, density));
        }
        UiMeasurements.Gap previousGap = UiMeasurements.gapToPreviousSibling(node);
        addText(measurements, context.getString(R.string.ui_analysis_attr_prev_gap),
                previousGap == null ? "" : formatGap(context, previousGap, density), none);
        UiMeasurements.Gap nextGap = UiMeasurements.gapToNextSibling(node);
        addText(measurements, context.getString(R.string.ui_analysis_attr_next_gap),
                nextGap == null ? "" : formatGap(context, nextGap, density), none);
        groups.add(new Group(context.getString(R.string.ui_analysis_group_measurements), measurements));

        List<Row> state = new ArrayList<>();
        addBool(state, context.getString(R.string.ui_analysis_attr_visible_to_user),
                node.visibleToUser);
        addBool(state, context.getString(R.string.view_enabled), node.enabled);
        addBool(state, context.getString(R.string.view_focusable), node.focusable);
        addBool(state, context.getString(R.string.view_focused), node.focused);
        addBool(state, context.getString(R.string.ui_analysis_attr_accessibility_focused),
                node.accessibilityFocused);
        addBool(state, context.getString(R.string.view_clickable), node.clickable);
        addBool(state, context.getString(R.string.view_long_clickable), node.longClickable);
        addBool(state, context.getString(R.string.ui_analysis_attr_checkable), node.checkable);
        addBool(state, context.getString(R.string.ui_analysis_attr_checked), node.checked);
        addBool(state, context.getString(R.string.view_selected), node.selected);
        addBool(state, context.getString(R.string.ui_analysis_attr_scrollable), node.scrollable);
        addBool(state, context.getString(R.string.ui_analysis_attr_granular_scroll),
                node.granularScrollingSupported);
        addBool(state, context.getString(R.string.ui_analysis_attr_password), node.password);
        addBool(state, context.getString(R.string.ui_analysis_attr_editable), node.editable);
        addBool(state, context.getString(R.string.ui_analysis_attr_text_selectable), node.textSelectable);
        addBool(state, context.getString(R.string.ui_analysis_attr_multiline), node.multiLine);
        addBool(state, context.getString(R.string.ui_analysis_attr_heading), node.heading);
        addBool(state, context.getString(R.string.ui_analysis_attr_dismissable), node.dismissable);
        addBool(state, context.getString(R.string.ui_analysis_attr_context_clickable), node.contextClickable);
        addBool(state, context.getString(R.string.ui_analysis_attr_can_open_popup), node.canOpenPopup);
        addBool(state, context.getString(R.string.ui_analysis_attr_content_invalid), node.contentInvalid);
        addBool(state, context.getString(R.string.ui_analysis_attr_showing_hint_text),
                node.showingHintText);
        addBool(state, context.getString(R.string.ui_analysis_attr_text_entry_key), node.textEntryKey);
        addBool(state, context.getString(R.string.ui_analysis_attr_field_required), node.fieldRequired);
        addBool(state, context.getString(R.string.ui_analysis_attr_screen_reader_focusable),
                node.screenReaderFocusable);
        addBool(state, context.getString(R.string.ui_analysis_attr_initial_focus),
                node.requestInitialAccessibilityFocus);
        addBool(state, context.getString(R.string.ui_analysis_attr_data_sensitive),
                node.accessibilityDataSensitive);
        addBool(state, context.getString(R.string.ui_analysis_attr_important), node.importantForAccessibility);
        addText(state, context.getString(R.string.ui_analysis_attr_input_type),
                node.inputType == 0 ? "" : UiActions.inputType(node.inputType), none);
        addText(state, context.getString(R.string.ui_analysis_attr_live_region),
                node.liveRegion == 0 ? "" : UiActions.liveRegion(node.liveRegion), none);
        addText(state, context.getString(R.string.ui_analysis_attr_movement),
                node.movementGranularities == 0 ? "" : UiActions.movementGranularities(node.movementGranularities), none);
        addText(state, context.getString(R.string.ui_analysis_attr_text_selection),
                node.textSelectionStart < 0 && node.textSelectionEnd < 0 ? ""
                        : node.textSelectionStart + ", " + node.textSelectionEnd, none);
        addText(state, context.getString(R.string.ui_analysis_attr_max_text_length),
                node.maxTextLength < 0 ? "" : String.valueOf(node.maxTextLength), none);
        addAlways(state, context.getString(R.string.ui_analysis_attr_window_id), String.valueOf(node.windowId));
        addAlways(state, context.getString(R.string.ui_analysis_attr_drawing_order), String.valueOf(node.drawingOrder));
        groups.add(new Group(context.getString(R.string.ui_analysis_group_state), state));

        List<Row> actions = new ArrayList<>();
        if (node.actions.isEmpty()) {
            actions.add(new Row(context.getString(R.string.ui_analysis_attr_actions),
                    context.getString(R.string.ui_analysis_no_actions), true));
        } else {
            for (UiAction action : node.actions) {
                actions.add(new Row(UiActions.actionName(action.id), UiActions.describe(action), true));
            }
        }
        groups.add(new Group(context.getString(R.string.ui_analysis_group_actions), actions));

        List<Row> collection = new ArrayList<>();
        addText(collection, context.getString(R.string.ui_analysis_attr_range), node.rangeInfo, none);
        addText(collection, context.getString(R.string.ui_analysis_attr_collection), node.collectionInfo, none);
        addText(collection, context.getString(R.string.ui_analysis_attr_collection_item), node.collectionItemInfo, none);
        groups.add(new Group(context.getString(R.string.ui_analysis_group_collection), collection));

        List<Row> relations = new ArrayList<>();
        addText(relations, context.getString(R.string.ui_analysis_attr_label_for), node.labelForRef, none);
        addText(relations, context.getString(R.string.ui_analysis_attr_labeled_by), node.labeledByRef, none);
        addText(relations, context.getString(R.string.ui_analysis_attr_traversal_before),
                node.traversalBeforeRef, none);
        addText(relations, context.getString(R.string.ui_analysis_attr_traversal_after),
                node.traversalAfterRef, none);
        groups.add(new Group(context.getString(R.string.ui_analysis_group_relations), relations));

        List<Row> extras = new ArrayList<>();
        addText(extras, context.getString(R.string.ui_analysis_attr_available_extra_data),
                node.availableExtraData, none);
        addText(extras, context.getString(R.string.ui_analysis_attr_extra_rendering),
                node.extraRenderingInfo, none);
        addText(extras, context.getString(R.string.ui_analysis_attr_extras), node.extras, none);
        groups.add(new Group(context.getString(R.string.ui_analysis_group_extras), extras));

        if (!showEmpty) {
            List<Group> filtered = new ArrayList<>();
            for (Group group : groups) {
                List<Row> rows = new ArrayList<>();
                for (Row row : group.rows) {
                    if (row.notable) rows.add(row);
                }
                if (!rows.isEmpty()) filtered.add(new Group(group.title, rows));
            }
            return filtered;
        }
        return groups;
    }

    private static void addAlways(List<Row> rows, String label, String value) {
        rows.add(new Row(label, value, true));
    }

    private static void addText(List<Row> rows, String label, String value, String none) {
        boolean notable = !UiText.isBlank(value);
        rows.add(new Row(label, notable ? value : none, notable));
    }

    private static void addBool(List<Row> rows, String label, boolean value) {
        rows.add(new Row(label, String.valueOf(value), value));
    }

    private static String formatEdges(Context context, UiMeasurements.Edges edges, float density) {
        String px = context.getString(R.string.ui_analysis_measure_edges_px_format,
                edges.left, edges.top, edges.right, edges.bottom);
        String dp = context.getString(R.string.ui_analysis_measure_edges_dp_format,
                UiMeasurements.pxToDp(edges.left, density),
                UiMeasurements.pxToDp(edges.top, density),
                UiMeasurements.pxToDp(edges.right, density),
                UiMeasurements.pxToDp(edges.bottom, density));
        return px + "\n" + dp;
    }

    private static String formatGap(Context context, UiMeasurements.Gap gap, float density) {
        String px = context.getString(R.string.ui_analysis_measure_gap_px_format,
                gap.horizontalPx, gap.verticalPx);
        String dp = context.getString(R.string.ui_analysis_measure_gap_dp_format,
                UiMeasurements.pxToDp(gap.horizontalPx, density),
                UiMeasurements.pxToDp(gap.verticalPx, density));
        return px + "\n" + dp;
    }

    private static String formatPath(int[] path) {
        if (path == null || path.length == 0) return "[]";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < path.length; i++) {
            if (i > 0) out.append('/');
            out.append(path[i]);
        }
        return out.toString();
    }

    private static int countDescendants(UiNode node) {
        int count = 0;
        for (UiNode child : node.children) {
            count += 1 + countDescendants(child);
        }
        return count;
    }

    private static String[] resolveResourceId(Context context, String resourceId) {
        if (UiText.isBlank(resourceId)) return null;
        String[] cached = RESOURCE_CACHE.get(resourceId);
        if (cached != null) return cached.length == 0 ? null : cached;
        try {
            int colon = resourceId.indexOf(':');
            int slash = resourceId.indexOf('/', colon + 1);
            if (colon <= 0 || slash <= colon + 1 || slash + 1 >= resourceId.length()) return null;
            String pkg = resourceId.substring(0, colon);
            String type = resourceId.substring(colon + 1, slash);
            String name = resourceId.substring(slash + 1);
            Context target = pkg.equals(context.getPackageName())
                    ? context : context.createPackageContext(pkg, Context.CONTEXT_IGNORE_SECURITY);
            int id = target.getResources().getIdentifier(name, type, pkg);
            if (id == 0) {
                RESOURCE_CACHE.put(resourceId, MISSING_RESOURCE);
                return null;
            }
            String[] result = new String[]{String.valueOf(id),
                    "0x" + String.format(Locale.ROOT, "%08X", id)};
            RESOURCE_CACHE.put(resourceId, result);
            return result;
        } catch (Exception e) {
            return null;
        }
    }
}

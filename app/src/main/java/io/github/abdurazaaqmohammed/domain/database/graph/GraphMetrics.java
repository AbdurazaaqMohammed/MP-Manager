package io.github.abdurazaaqmohammed.domain.database.graph;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Deterministic card, edge-label, and spacing measurements shared by layout, UI, and SVG. */
public final class GraphMetrics {

    public static final float MIN_CARD_WIDTH_DP = 220f;
    public static final float CARD_PADDING_H_DP = 14f;
    public static final float HEADER_HEIGHT_DP = 42f;
    public static final float COLUMN_ROW_HEIGHT_DP = 22f;
    public static final float CARD_PADDING_BOTTOM_DP = 10f;
    public static final float NAME_TEXT_SP = 14f;
    public static final float BADGE_TEXT_SP = 10f;
    public static final float COLUMN_TEXT_SP = 12f;
    public static final float TYPE_TEXT_SP = 10f;
    public static final float RECORD_VALUE_TEXT_SP = 11f;
    public static final float INDICATOR_TEXT_SP = 8.5f;
    public static final float BADGE_PADDING_H_DP = 7f;
    public static final float BADGE_HEIGHT_DP = 17f;
    public static final float BADGE_GAP_DP = 10f;
    public static final float COLUMN_GAP_DP = 8f;
    public static final float INDICATOR_PADDING_H_DP = 3.5f;
    public static final float INDICATOR_GAP_DP = 4f;
    public static final float INDICATOR_HEIGHT_DP = 14f;
    public static final int MAX_SCHEMA_KEY_ROWS = 6;
    public static final int MAX_RECORD_FIELDS = 4;
    public static final int RECORD_VALUE_MAX_CHARS = 30;
    public static final int MAX_EDGE_LABEL_CHARS = 34;
    public static final float EDGE_LABEL_TEXT_SP = 9.5f;
    public static final float EDGE_LABEL_HEIGHT_DP = 18f;
    public static final float EDGE_LABEL_PADDING_H_DP = 6f;
    public static final float EDGE_LABEL_MARGIN_DP = 4f;
    public static final float CROWS_FOOT_SIZE_DP = 9f;
    public static final float CROWS_FOOT_SPREAD_DP = 5f;
    public static final float ONE_BAR_OFFSET_DP = 4f;
    public static final float ONE_BAR_HALF_DP = 5f;
    public static final float H_GAP_DP = 110f;
    public static final float V_GAP_DP = 56f;
    public static final float COMPONENT_GAP_DP = 72f;
    public static final float CANVAS_PAD_DP = 48f;
    public static final float EDGE_MARGIN_DP = 18f;
    public static final float EDGE_STROKE_DP = 1.8f;
    public static final float ARROW_LENGTH_DP = 10f;
    public static final float ARROW_WIDTH_DP = 7f;
    public static final float CORNER_RADIUS_DP = 8f;

    private GraphMetrics() {
    }

    /**
     * Columns drawn on a schema card or record card. Wide schema tables keep
     * key columns first; smaller tables show all columns; concise overflow
     * text keeps cards readable at fit zoom.
     */
    public static List<SchemaColumn> displayColumns(SchemaNode node) {
        List<SchemaColumn> all = node.columns;
        if (node.record) {
            int limit = Math.min(MAX_RECORD_FIELDS, all.size());
            return new ArrayList<>(all.subList(0, limit));
        }
        if (all.size() <= MAX_SCHEMA_KEY_ROWS) return new ArrayList<>(all);
        Set<String> chosen = new LinkedHashSet<>();
        for (SchemaColumn column : all) {
            if ((column.primaryKey() || column.foreignKey)
                    && chosen.size() < MAX_SCHEMA_KEY_ROWS) {
                chosen.add(column.name);
            }
        }
        if (chosen.size() < 4) {
            for (SchemaColumn column : all) {
                if (chosen.size() >= 4) break;
                chosen.add(column.name);
            }
        }
        List<SchemaColumn> out = new ArrayList<>();
        for (SchemaColumn column : all) {
            if (chosen.contains(column.name)) out.add(column);
        }
        return out;
    }

    public static int overflowCount(SchemaNode node) {
        return Math.max(0, node.columns.size() - displayColumns(node).size());
    }

    public static String overflowLabel(SchemaNode node) {
        int count = overflowCount(node);
        if (count <= 0) return null;
        return "+" + count + " more " + (node.record ? "fields" : "columns");
    }

    public static String cardValue(SchemaColumn column) {
        return truncate(column.displayValue(), RECORD_VALUE_MAX_CHARS);
    }

    public static String edgeLabel(SchemaRelation relation) {
        return truncate(relation.edgeLabel(), MAX_EDGE_LABEL_CHARS);
    }

    public static float edgeLabelWidth(SchemaRelation relation, float density) {
        return textWidth(edgeLabel(relation), EDGE_LABEL_TEXT_SP, density)
                + dp(EDGE_LABEL_PADDING_H_DP * 2f, density);
    }

    public static float edgeLabelHeight(float density) {
        return dp(EDGE_LABEL_HEIGHT_DP, density);
    }

    public static float cardWidth(SchemaNode node, float density) {
        String title = node.displayTitle();
        float header = textWidth(title, NAME_TEXT_SP, density)
                + dp(BADGE_GAP_DP, density)
                + badgeWidth(node.badge(), density);
        float columns;
        if (node.record) {
            columns = recordLabelWidth(node, density) + dp(COLUMN_GAP_DP, density)
                    + recordValueWidth(node, density);
        } else {
            float nameWidth = maxColumnNameWidth(node, density);
            float typeWidth = maxColumnTypeWidth(node, density);
            float indicatorWidth = maxIndicatorWidth(node, density);
            columns = nameWidth + dp(COLUMN_GAP_DP, density) + typeWidth;
            if (indicatorWidth > 0f) {
                columns += dp(COLUMN_GAP_DP, density) + indicatorWidth;
            }
        }
        String overflow = overflowLabel(node);
        if (overflow != null) {
            columns = Math.max(columns, textWidth(overflow, COLUMN_TEXT_SP, density));
        }
        float content = Math.max(header, columns);
        if (node.columns.isEmpty()) content = header;
        float width = dp(CARD_PADDING_H_DP * 2f, density) + content;
        return Math.max(dp(MIN_CARD_WIDTH_DP, density), width);
    }

    public static float cardHeight(SchemaNode node, float density) {
        int rows = displayColumns(node).size();
        if (overflowLabel(node) != null) rows++;
        rows = Math.max(1, rows);
        return dp(HEADER_HEIGHT_DP, density)
                + rows * dp(COLUMN_ROW_HEIGHT_DP, density)
                + dp(CARD_PADDING_BOTTOM_DP, density);
    }

    public static float badgeWidth(String label, float density) {
        return textWidth(label, BADGE_TEXT_SP, density)
                + dp(BADGE_PADDING_H_DP * 2f, density);
    }

    public static float indicatorChipWidth(String label, float density) {
        return textWidth(label, INDICATOR_TEXT_SP, density)
                + dp(INDICATOR_PADDING_H_DP * 2f, density);
    }

    public static float indicatorRowWidth(List<String> labels, float density) {
        float total = 0f;
        for (int i = 0; i < labels.size(); i++) {
            if (i > 0) total += dp(INDICATOR_GAP_DP, density);
            total += indicatorChipWidth(labels.get(i), density);
        }
        return total;
    }

    public static float maxColumnNameWidth(SchemaNode node, float density) {
        float max = 0f;
        for (SchemaColumn column : displayColumns(node)) {
            max = Math.max(max, textWidth(column.name, COLUMN_TEXT_SP, density));
        }
        return max;
    }

    public static float maxColumnTypeWidth(SchemaNode node, float density) {
        float max = 0f;
        for (SchemaColumn column : displayColumns(node)) {
            max = Math.max(max, textWidth(column.typeLabel(), TYPE_TEXT_SP, density));
        }
        return max;
    }

    public static float maxIndicatorWidth(SchemaNode node, float density) {
        float max = 0f;
        for (SchemaColumn column : displayColumns(node)) {
            max = Math.max(max, indicatorRowWidth(column.indicators(), density));
        }
        return max;
    }

    public static float recordLabelWidth(SchemaNode node, float density) {
        float max = 0f;
        for (SchemaColumn column : displayColumns(node)) {
            max = Math.max(max, textWidth(column.name, COLUMN_TEXT_SP, density));
        }
        return max;
    }

    public static float recordValueWidth(SchemaNode node, float density) {
        float max = 0f;
        for (SchemaColumn column : displayColumns(node)) {
            max = Math.max(max,
                    textWidth(cardValue(column), RECORD_VALUE_TEXT_SP, density));
        }
        return max;
    }

    /** Truncates text with an ellipsis so cards and labels stay bounded. */
    public static String truncate(String text, int maxChars) {
        if (text == null) return "";
        if (maxChars <= 0 || text.length() <= maxChars) return text;
        if (maxChars == 1) return "\u2026";
        return text.substring(0, maxChars - 1).trim() + "\u2026";
    }

    /**
     * Deterministic text width estimate. The estimate is deliberately slightly
     * wide so real sans-serif text fits without clipping.
     */
    public static float textWidth(String text, float sizeDp, float density) {
        if (text == null || text.isEmpty()) return 0f;
        float em = 0f;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == ' ') em += 0.30f;
            else if ("iljtfI1.,:;'|!()[]".indexOf(c) >= 0) em += 0.36f;
            else if ("mwMW@%".indexOf(c) >= 0) em += 0.86f;
            else if (Character.isUpperCase(c) || Character.isDigit(c)) em += 0.68f;
            else em += 0.58f;
        }
        return em * sizeDp * density;
    }

    public static float dp(float value, float density) {
        return value * density;
    }
}

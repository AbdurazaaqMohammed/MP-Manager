package io.github.abdurazaaqmohammed.domain.database.graph;

import java.util.List;

/** Deterministic card and spacing measurements shared by layout, UI, and SVG. */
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
    public static final float INDICATOR_TEXT_SP = 8.5f;
    public static final float BADGE_PADDING_H_DP = 7f;
    public static final float BADGE_HEIGHT_DP = 17f;
    public static final float BADGE_GAP_DP = 10f;
    public static final float COLUMN_GAP_DP = 8f;
    public static final float INDICATOR_PADDING_H_DP = 3.5f;
    public static final float INDICATOR_GAP_DP = 4f;
    public static final float INDICATOR_HEIGHT_DP = 14f;
    public static final float H_GAP_DP = 100f;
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

    public static float cardWidth(SchemaNode node, float density) {
        float header = textWidth(node.name, NAME_TEXT_SP, density)
                + dp(BADGE_GAP_DP, density)
                + badgeWidth(node.badge(), density);
        float nameWidth = maxColumnNameWidth(node, density);
        float typeWidth = maxColumnTypeWidth(node, density);
        float indicatorWidth = maxIndicatorWidth(node, density);
        float columns = nameWidth + dp(COLUMN_GAP_DP, density) + typeWidth;
        if (indicatorWidth > 0f) {
            columns += dp(COLUMN_GAP_DP, density) + indicatorWidth;
        }
        float content = Math.max(header, columns);
        if (node.columns.isEmpty()) content = header;
        float width = dp(CARD_PADDING_H_DP * 2f, density) + content;
        return Math.max(dp(MIN_CARD_WIDTH_DP, density), width);
    }

    public static float cardHeight(SchemaNode node, float density) {
        int rows = Math.max(1, node.columns.size());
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
        for (SchemaColumn column : node.columns) {
            max = Math.max(max, textWidth(column.name, COLUMN_TEXT_SP, density));
        }
        return max;
    }

    public static float maxColumnTypeWidth(SchemaNode node, float density) {
        float max = 0f;
        for (SchemaColumn column : node.columns) {
            max = Math.max(max, textWidth(column.typeLabel(), TYPE_TEXT_SP, density));
        }
        return max;
    }

    public static float maxIndicatorWidth(SchemaNode node, float density) {
        float max = 0f;
        for (SchemaColumn column : node.columns) {
            max = Math.max(max, indicatorRowWidth(column.indicators(), density));
        }
        return max;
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

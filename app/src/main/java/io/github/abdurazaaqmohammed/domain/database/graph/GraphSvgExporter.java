package io.github.abdurazaaqmohammed.domain.database.graph;

import java.util.List;
import java.util.Locale;

/** Renders a layout result to a standalone SVG document for previews and tests. */
public final class GraphSvgExporter {

    private static final String BACKGROUND = "#F4F7FB";
    private static final String CARD_FILL = "#FFFFFF";
    private static final String CARD_STROKE = "#CBD5E1";
    private static final String HEADER_FILL = "#EEF3F9";
    private static final String ROW_ALT = "#F8FAFC";
    private static final String TEXT = "#17212B";
    private static final String MUTED = "#64748B";
    private static final String EDGE = "#5B6B82";
    private static final String INFERRED = "#B45309";
    private static final String[] BADGE_COLORS = {"#2563EB", "#7C3AED", "#D97706", "#0F766E"};
    private static final String[] INDICATOR_COLORS = {"#B45309", "#1D4ED8", "#475569", "#047857"};

    private GraphSvgExporter() {
    }

    public static String toSvg(LayoutResult layout) {
        float d = layout.density <= 0f ? 1f : layout.density;
        float pad = 18f * d;
        float minX = layout.minX - pad;
        float minY = layout.minY - pad;
        float width = Math.max(1f, layout.width() + pad * 2f);
        float height = Math.max(1f, layout.height() + pad * 2f);
        StringBuilder out = new StringBuilder(32768);
        out.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        out.append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"")
                .append(fmt(width)).append("\" height=\"").append(fmt(height))
                .append("\" viewBox=\"").append(fmt(minX)).append(' ').append(fmt(minY))
                .append(' ').append(fmt(width)).append(' ').append(fmt(height)).append("\">\n");
        out.append("<rect x=\"").append(fmt(minX)).append("\" y=\"").append(fmt(minY))
                .append("\" width=\"").append(fmt(width)).append("\" height=\"")
                .append(fmt(height)).append("\" fill=\"").append(BACKGROUND).append("\"/>\n");
        out.append("<g id=\"cards\">\n");
        for (NodeBox box : layout.boxes) drawCard(out, box, d);
        out.append("</g>\n<g id=\"edges\">\n");
        for (EdgeRoute route : layout.edges) drawEdge(out, route, d);
        out.append("</g>\n</svg>\n");
        return out.toString();
    }

    private static void drawCard(StringBuilder out, NodeBox box, float d) {
        SchemaNode node = box.node;
        float radius = 10f * d;
        out.append("<g>\n");
        out.append("<rect x=\"").append(fmt(box.x)).append("\" y=\"").append(fmt(box.y))
                .append("\" width=\"").append(fmt(box.width)).append("\" height=\"")
                .append(fmt(box.height)).append("\" rx=\"").append(fmt(radius))
                .append("\" fill=\"").append(CARD_FILL).append("\" stroke=\"")
                .append(CARD_STROKE).append("\" stroke-width=\"")
                .append(fmt(1.4f * d)).append("\"/>\n");
        float headerH = GraphMetrics.dp(GraphMetrics.HEADER_HEIGHT_DP, d);
        out.append("<path d=\"M ").append(fmt(box.x + radius)).append(' ').append(fmt(box.y))
                .append(" H ").append(fmt(box.right() - radius))
                .append(" Q ").append(fmt(box.right())).append(' ').append(fmt(box.y))
                .append(' ').append(fmt(box.right())).append(' ').append(fmt(box.y + radius))
                .append(" V ").append(fmt(box.y + headerH))
                .append(" H ").append(fmt(box.left()))
                .append(" V ").append(fmt(box.y + radius))
                .append(" Q ").append(fmt(box.left())).append(' ').append(fmt(box.y))
                .append(' ').append(fmt(box.left() + radius)).append(' ').append(fmt(box.y))
                .append(" Z\" fill=\"").append(HEADER_FILL).append("\"/>\n");
        out.append("<line x1=\"").append(fmt(box.left())).append("\" y1=\"")
                .append(fmt(box.y + headerH)).append("\" x2=\"").append(fmt(box.right()))
                .append("\" y2=\"").append(fmt(box.y + headerH)).append("\" stroke=\"")
                .append(CARD_STROKE).append("\" stroke-width=\"").append(fmt(d)).append("\"/>\n");
        float padH = GraphMetrics.dp(GraphMetrics.CARD_PADDING_H_DP, d);
        float nameSize = GraphMetrics.NAME_TEXT_SP * d;
        float nameBaseline = box.y + headerH * 0.64f;
        out.append("<text x=\"").append(fmt(box.left() + padH)).append("\" y=\"")
                .append(fmt(nameBaseline)).append("\" font-family=\"sans-serif\" font-size=\"")
                .append(fmt(nameSize)).append("\" font-weight=\"600\" fill=\"")
                .append(TEXT).append("\">").append(escape(node.name)).append("</text>\n");

        String badge = node.badge();
        float badgeW = GraphMetrics.badgeWidth(badge, d);
        float badgeH = GraphMetrics.dp(GraphMetrics.BADGE_HEIGHT_DP, d);
        float badgeX = box.right() - padH - badgeW;
        float badgeY = box.y + (headerH - badgeH) / 2f;
        int badgeIndex = node.fts ? 3 : node.view ? 1 : node.junction ? 2 : 0;
        out.append("<rect x=\"").append(fmt(badgeX)).append("\" y=\"").append(fmt(badgeY))
                .append("\" width=\"").append(fmt(badgeW)).append("\" height=\"")
                .append(fmt(badgeH)).append("\" rx=\"").append(fmt(badgeH / 2f))
                .append("\" fill=\"").append(BADGE_COLORS[badgeIndex]).append("\"/>\n");
        out.append("<text x=\"").append(fmt(badgeX + badgeW / 2f)).append("\" y=\"")
                .append(fmt(badgeY + badgeH * 0.68f))
                .append("\" text-anchor=\"middle\" font-family=\"sans-serif\" font-size=\"")
                .append(fmt(GraphMetrics.BADGE_TEXT_SP * d)).append("\" fill=\"#FFFFFF\">")
                .append(escape(badge)).append("</text>\n");

        float rowH = GraphMetrics.dp(GraphMetrics.COLUMN_ROW_HEIGHT_DP, d);
        float maxName = GraphMetrics.maxColumnNameWidth(node, d);
        float maxType = GraphMetrics.maxColumnTypeWidth(node, d);
        float gap = GraphMetrics.dp(GraphMetrics.COLUMN_GAP_DP, d);
        float typeX = box.left() + padH + maxName + gap;
        float indicatorX = typeX + maxType + gap;
        float columnSize = GraphMetrics.COLUMN_TEXT_SP * d;
        float typeSize = GraphMetrics.TYPE_TEXT_SP * d;
        float indicatorH = GraphMetrics.dp(GraphMetrics.INDICATOR_HEIGHT_DP, d);
        for (int i = 0; i < node.columns.size(); i++) {
            SchemaColumn column = node.columns.get(i);
            float rowTop = box.y + headerH + i * rowH;
            if (i % 2 == 1) {
                out.append("<rect x=\"").append(fmt(box.left() + 1f)).append("\" y=\"")
                        .append(fmt(rowTop)).append("\" width=\"")
                        .append(fmt(box.width - 2f)).append("\" height=\"")
                        .append(fmt(rowH)).append("\" fill=\"").append(ROW_ALT).append("\"/>\n");
            }
            float baseline = rowTop + rowH * 0.68f;
            out.append("<text x=\"").append(fmt(box.left() + padH)).append("\" y=\"")
                    .append(fmt(baseline)).append("\" font-family=\"sans-serif\" font-size=\"")
                    .append(fmt(columnSize)).append("\" fill=\"").append(TEXT).append("\">")
                    .append(escape(column.name)).append("</text>\n");
            out.append("<text x=\"").append(fmt(typeX)).append("\" y=\"")
                    .append(fmt(baseline)).append("\" font-family=\"sans-serif\" font-size=\"")
                    .append(fmt(typeSize)).append("\" fill=\"").append(MUTED).append("\">")
                    .append(escape(column.typeLabel())).append("</text>\n");
            float chipX = indicatorX;
            float chipY = rowTop + (rowH - indicatorH) / 2f;
            List<String> indicators = column.indicators();
            for (int j = 0; j < indicators.size(); j++) {
                String label = indicators.get(j);
                float chipW = GraphMetrics.indicatorChipWidth(label, d);
                out.append("<rect x=\"").append(fmt(chipX)).append("\" y=\"")
                        .append(fmt(chipY)).append("\" width=\"").append(fmt(chipW))
                        .append("\" height=\"").append(fmt(indicatorH)).append("\" rx=\"")
                        .append(fmt(indicatorH / 2f)).append("\" fill=\"")
                        .append(indicatorColor(label, column)).append("\"/>\n");
                out.append("<text x=\"").append(fmt(chipX + chipW / 2f)).append("\" y=\"")
                        .append(fmt(chipY + indicatorH * 0.70f))
                        .append("\" text-anchor=\"middle\" font-family=\"sans-serif\" font-size=\"")
                        .append(fmt(GraphMetrics.INDICATOR_TEXT_SP * d))
                        .append("\" fill=\"#FFFFFF\">").append(escape(label)).append("</text>\n");
                chipX += chipW + GraphMetrics.dp(GraphMetrics.INDICATOR_GAP_DP, d);
            }
        }
        if (node.columns.isEmpty()) {
            out.append("<text x=\"").append(fmt(box.left() + padH)).append("\" y=\"")
                    .append(fmt(box.y + headerH + rowH * 0.68f))
                    .append("\" font-family=\"sans-serif\" font-size=\"").append(fmt(columnSize))
                    .append("\" fill=\"").append(MUTED).append("\">No columns</text>\n");
        }
        out.append("</g>\n");
    }

    private static String indicatorColor(String label, SchemaColumn column) {
        if ("PK".equals(label)) return INDICATOR_COLORS[0];
        if ("FK".equals(label)) return INDICATOR_COLORS[1];
        if ("UNIQUE".equals(label)) return INDICATOR_COLORS[3];
        return INDICATOR_COLORS[2];
    }

    private static void drawEdge(StringBuilder out, EdgeRoute route, float d) {
        String color = route.relation.inferred ? INFERRED : EDGE;
        out.append("<path d=\"");
        for (int i = 0; i < route.points.size(); i++) {
            EdgeRoute.Point point = route.points.get(i);
            out.append(i == 0 ? "M " : " L ").append(fmt(point.x)).append(' ')
                    .append(fmt(point.y));
        }
        out.append("\" fill=\"none\" stroke=\"").append(color)
                .append("\" stroke-width=\"")
                .append(fmt(2f * d)).append("\" stroke-linejoin=\"round\" stroke-linecap=\"round\"");
        if (route.relation.inferred) out.append(" stroke-dasharray=\"6 5\"");
        out.append("/>\n");
        float length = GraphMetrics.dp(GraphMetrics.ARROW_LENGTH_DP, d);
        float halfWidth = GraphMetrics.dp(GraphMetrics.ARROW_WIDTH_DP, d) / 2f;
        float baseX = route.arrowX - route.arrowDirX * length;
        float baseY = route.arrowY - route.arrowDirY * length;
        float perpX = -route.arrowDirY;
        float perpY = route.arrowDirX;
        out.append("<polygon points=\"")
                .append(fmt(route.arrowX)).append(',').append(fmt(route.arrowY)).append(' ')
                .append(fmt(baseX + perpX * halfWidth)).append(',')
                .append(fmt(baseY + perpY * halfWidth)).append(' ')
                .append(fmt(baseX - perpX * halfWidth)).append(',')
                .append(fmt(baseY - perpY * halfWidth))
                .append("\" fill=\"").append(color).append("\"/>\n");
    }

    private static String fmt(float value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static String escape(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}

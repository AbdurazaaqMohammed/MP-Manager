package io.github.abdurazaaqmohammed.domain.database.graph;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Renders a layout result to a standalone SVG document for export and previews. */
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

    /** Localized title and legend labels supplied by the caller. */
    public static final class Options {
        public String title;
        public String legendPrimaryKey = "Primary key";
        public String legendForeignKey = "Foreign key";
        public String legendMany = "Many";
        public String legendOne = "One";
        public String legendInferred = "Inferred";

        public Options(String title) {
            this.title = title;
        }

        public static Options defaults(LayoutResult layout) {
            boolean records = layout != null && layout.graph != null
                    && layout.graph.isRecordGraph();
            return new Options(records ? "Database records" : "Database schema");
        }
    }

    private GraphSvgExporter() {
    }

    public static String toSvg(LayoutResult layout) {
        return toSvg(layout, Options.defaults(layout));
    }

    public static String toSvg(LayoutResult layout, Options options) {
        Options opt = options == null ? Options.defaults(layout) : options;
        float d = layout.density <= 0f ? 1f : layout.density;
        float pad = 18f * d;
        float headerPad = 12f * d;
        float titleSize = 15f * d;
        float titleRow = text(opt.title) ? 24f * d : 0f;
        float legendH = 18f * d;
        float headerH = headerPad + titleRow + (titleRow > 0f ? 6f * d : 0f)
                + legendH + 8f * d;
        float legendWidth = measureLegend(opt, d);
        List<EdgeAnnotations.LabelPlacement> placements = EdgeAnnotations.placeLabels(layout);
        float contentMinX = layout.minX;
        float contentMinY = layout.minY;
        float contentMaxX = layout.maxX;
        float contentMaxY = layout.maxY;
        for (EdgeAnnotations.LabelPlacement placement : placements) {
            contentMinX = Math.min(contentMinX, placement.left());
            contentMinY = Math.min(contentMinY, placement.top());
            contentMaxX = Math.max(contentMaxX, placement.right());
            contentMaxY = Math.max(contentMaxY, placement.bottom());
        }
        float contentWidth = Math.max(1f, contentMaxX - contentMinX);
        float contentHeight = Math.max(1f, contentMaxY - contentMinY);
        float minX = contentMinX - pad;
        float minY = contentMinY - pad - headerH;
        float width = Math.max(1f, Math.max(contentWidth + pad * 2f,
                legendWidth + headerPad * 2f));
        float height = Math.max(1f, contentHeight + pad * 2f + headerH);
        StringBuilder out = new StringBuilder(49152);
        out.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        out.append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"")
                .append(fmt(width)).append("\" height=\"").append(fmt(height))
                .append("\" viewBox=\"").append(fmt(minX)).append(' ').append(fmt(minY))
                .append(' ').append(fmt(width)).append(' ').append(fmt(height)).append("\">\n");
        out.append("<rect x=\"").append(fmt(minX)).append("\" y=\"").append(fmt(minY))
                .append("\" width=\"").append(fmt(width)).append("\" height=\"")
                .append(fmt(height)).append("\" fill=\"").append(BACKGROUND).append("\"/>\n");
        out.append("<g id=\"header\">\n");
        float headerLeft = minX + headerPad;
        float cursorY = minY + headerPad;
        if (text(opt.title)) {
            out.append("<text x=\"").append(fmt(headerLeft)).append("\" y=\"")
                    .append(fmt(cursorY + titleSize * 0.85f))
                    .append("\" font-family=\"sans-serif\" font-size=\"")
                    .append(fmt(titleSize)).append("\" font-weight=\"600\" fill=\"")
                    .append(TEXT).append("\">").append(escape(opt.title)).append("</text>\n");
            cursorY += titleRow + 6f * d;
        }
        drawLegend(out, opt, headerLeft, cursorY + legendH / 2f, d);
        out.append("</g>\n<g id=\"edges\">\n");
        for (int i = 0; i < layout.edges.size(); i++) {
            EdgeRoute route = layout.edges.get(i);
            drawEdge(out, route, d);
            EdgeAnnotations.LabelPlacement placement =
                    i < placements.size() ? placements.get(i) : null;
            if (placement != null) drawEdgeLabel(out, route, placement, d);
        }
        out.append("</g>\n<g id=\"cards\">\n");
        for (NodeBox box : layout.boxes) drawCard(out, box, d);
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
        out.append("<text x=\"").append(fmt(box.left() + padH)).append("\" y=\"")
                .append(fmt(box.y + headerH * 0.64f))
                .append("\" font-family=\"sans-serif\" font-size=\"")
                .append(fmt(nameSize)).append("\" font-weight=\"600\" fill=\"")
                .append(TEXT).append("\">").append(escape(node.displayTitle()))
                .append("</text>\n");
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
        if (node.record) drawRecordRows(out, box, node, d, headerH, padH);
        else drawSchemaRows(out, box, node, d, headerH, padH);
        out.append("</g>\n");
    }

    private static void drawSchemaRows(StringBuilder out, NodeBox box, SchemaNode node,
                                       float d, float headerH, float padH) {
        float rowH = GraphMetrics.dp(GraphMetrics.COLUMN_ROW_HEIGHT_DP, d);
        float maxName = GraphMetrics.maxColumnNameWidth(node, d);
        float maxType = GraphMetrics.maxColumnTypeWidth(node, d);
        float gap = GraphMetrics.dp(GraphMetrics.COLUMN_GAP_DP, d);
        float typeX = box.left() + padH + maxName + gap;
        float indicatorX = typeX + maxType + gap;
        float columnSize = GraphMetrics.COLUMN_TEXT_SP * d;
        float typeSize = GraphMetrics.TYPE_TEXT_SP * d;
        float indicatorH = GraphMetrics.dp(GraphMetrics.INDICATOR_HEIGHT_DP, d);
        List<SchemaColumn> columns = GraphMetrics.displayColumns(node);
        for (int i = 0; i < columns.size(); i++) {
            SchemaColumn column = columns.get(i);
            float rowTop = box.y + headerH + i * rowH;
            drawRowStripe(out, box, rowTop, rowH, i, d);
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
                        .append(indicatorColor(label)).append("\"/>\n");
                out.append("<text x=\"").append(fmt(chipX + chipW / 2f)).append("\" y=\"")
                        .append(fmt(chipY + indicatorH * 0.70f))
                        .append("\" text-anchor=\"middle\" font-family=\"sans-serif\" font-size=\"")
                        .append(fmt(GraphMetrics.INDICATOR_TEXT_SP * d))
                        .append("\" fill=\"#FFFFFF\">").append(escape(label)).append("</text>\n");
                chipX += chipW + GraphMetrics.dp(GraphMetrics.INDICATOR_GAP_DP, d);
            }
        }
        String overflow = GraphMetrics.overflowLabel(node);
        if (overflow != null) {
            drawOverflowRow(out, box, overflow, columns.size(), headerH, rowH, padH, d);
        } else if (node.columns.isEmpty()) {
            out.append("<text x=\"").append(fmt(box.left() + padH)).append("\" y=\"")
                    .append(fmt(box.y + headerH + rowH * 0.68f))
                    .append("\" font-family=\"sans-serif\" font-size=\"").append(fmt(columnSize))
                    .append("\" fill=\"").append(MUTED).append("\">No columns</text>\n");
        }
    }

    private static void drawRecordRows(StringBuilder out, NodeBox box, SchemaNode node,
                                       float d, float headerH, float padH) {
        float rowH = GraphMetrics.dp(GraphMetrics.COLUMN_ROW_HEIGHT_DP, d);
        float maxLabel = GraphMetrics.recordLabelWidth(node, d);
        float gap = GraphMetrics.dp(GraphMetrics.COLUMN_GAP_DP, d);
        float valueX = box.left() + padH + maxLabel + gap;
        float labelSize = GraphMetrics.COLUMN_TEXT_SP * d;
        float valueSize = GraphMetrics.RECORD_VALUE_TEXT_SP * d;
        List<SchemaColumn> columns = GraphMetrics.displayColumns(node);
        for (int i = 0; i < columns.size(); i++) {
            SchemaColumn column = columns.get(i);
            float rowTop = box.y + headerH + i * rowH;
            drawRowStripe(out, box, rowTop, rowH, i, d);
            float baseline = rowTop + rowH * 0.68f;
            out.append("<text x=\"").append(fmt(box.left() + padH)).append("\" y=\"")
                    .append(fmt(baseline)).append("\" font-family=\"sans-serif\" font-size=\"")
                    .append(fmt(labelSize)).append("\" fill=\"").append(MUTED).append("\">")
                    .append(escape(column.name)).append("</text>\n");
            out.append("<text x=\"").append(fmt(valueX)).append("\" y=\"")
                    .append(fmt(baseline)).append("\" font-family=\"sans-serif\" font-size=\"")
                    .append(fmt(valueSize)).append("\" fill=\"").append(TEXT).append("\">")
                    .append(escape(GraphMetrics.cardValue(column))).append("</text>\n");
        }
        String overflow = GraphMetrics.overflowLabel(node);
        if (overflow != null) {
            drawOverflowRow(out, box, overflow, columns.size(), headerH, rowH, padH, d);
        } else if (node.columns.isEmpty()) {
            out.append("<text x=\"").append(fmt(box.left() + padH)).append("\" y=\"")
                    .append(fmt(box.y + headerH + rowH * 0.68f))
                    .append("\" font-family=\"sans-serif\" font-size=\"").append(fmt(labelSize))
                    .append("\" fill=\"").append(MUTED).append("\">No columns</text>\n");
        }
    }

    private static void drawRowStripe(StringBuilder out, NodeBox box, float rowTop,
                                      float rowH, int index, float d) {
        if (index % 2 == 1) {
            out.append("<rect x=\"").append(fmt(box.left() + 1f)).append("\" y=\"")
                    .append(fmt(rowTop)).append("\" width=\"")
                    .append(fmt(box.width - 2f)).append("\" height=\"")
                    .append(fmt(rowH)).append("\" fill=\"").append(ROW_ALT).append("\"/>\n");
        }
    }

    private static void drawOverflowRow(StringBuilder out, NodeBox box, String label,
                                        int rowIndex, float headerH, float rowH,
                                        float padH, float d) {
        float rowTop = box.y + headerH + rowIndex * rowH;
        drawRowStripe(out, box, rowTop, rowH, rowIndex, d);
        out.append("<text x=\"").append(fmt(box.left() + padH)).append("\" y=\"")
                .append(fmt(rowTop + rowH * 0.68f))
                .append("\" font-family=\"sans-serif\" font-size=\"")
                .append(fmt(GraphMetrics.COLUMN_TEXT_SP * d)).append("\" fill=\"")
                .append(MUTED).append("\">").append(escape(label)).append("</text>\n");
    }

    private static String indicatorColor(String label) {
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
                .append("\" stroke-width=\"").append(fmt(2f * d))
                .append("\" stroke-linejoin=\"round\" stroke-linecap=\"round\"");
        if (route.relation.inferred) out.append(" stroke-dasharray=\"6 5\"");
        out.append("/>\n");
        drawEdgeMarkers(out, route, color, d);
    }

    private static void drawEdgeMarkers(StringBuilder out, EdgeRoute route, String color,
                                        float d) {
        float stroke = 1.8f * d;
        EdgeRoute.Point start = route.points.get(0);
        float[] outward = EdgeAnnotations.sourceOutward(route);
        float size = GraphMetrics.dp(GraphMetrics.CROWS_FOOT_SIZE_DP, d);
        float spread = GraphMetrics.dp(GraphMetrics.CROWS_FOOT_SPREAD_DP, d);
        float baseX = start.x + outward[0] * size;
        float baseY = start.y + outward[1] * size;
        float nx = -outward[1];
        float ny = outward[0];
        out.append("<path d=\"M ").append(fmt(baseX)).append(' ').append(fmt(baseY))
                .append(" L ").append(fmt(start.x)).append(' ').append(fmt(start.y))
                .append(" M ").append(fmt(baseX)).append(' ').append(fmt(baseY))
                .append(" L ").append(fmt(start.x + nx * spread)).append(' ')
                .append(fmt(start.y + ny * spread))
                .append(" M ").append(fmt(baseX)).append(' ').append(fmt(baseY))
                .append(" L ").append(fmt(start.x - nx * spread)).append(' ')
                .append(fmt(start.y - ny * spread))
                .append("\" fill=\"none\" stroke=\"").append(color)
                .append("\" stroke-width=\"").append(fmt(stroke))
                .append("\" stroke-linecap=\"round\"/>\n");
        EdgeRoute.Point target = route.points.get(route.points.size() - 1);
        float[] inward = EdgeAnnotations.targetInward(route);
        float offset = GraphMetrics.dp(GraphMetrics.ONE_BAR_OFFSET_DP, d);
        float half = GraphMetrics.dp(GraphMetrics.ONE_BAR_HALF_DP, d);
        float cx = target.x + inward[0] * offset;
        float cy = target.y + inward[1] * offset;
        float px = -inward[1];
        float py = inward[0];
        out.append("<line x1=\"").append(fmt(cx + px * half)).append("\" y1=\"")
                .append(fmt(cy + py * half)).append("\" x2=\"")
                .append(fmt(cx - px * half)).append("\" y2=\"")
                .append(fmt(cy - py * half)).append("\" stroke=\"").append(color)
                .append("\" stroke-width=\"").append(fmt(stroke))
                .append("\" stroke-linecap=\"round\"/>\n");
    }

    private static void drawEdgeLabel(StringBuilder out, EdgeRoute route,
                                      EdgeAnnotations.LabelPlacement placement, float d) {
        String color = route.relation.inferred ? INFERRED : EDGE;
        float radius = placement.height / 2f;
        out.append("<rect x=\"").append(fmt(placement.left())).append("\" y=\"")
                .append(fmt(placement.top())).append("\" width=\"")
                .append(fmt(placement.width)).append("\" height=\"")
                .append(fmt(placement.height)).append("\" rx=\"").append(fmt(radius))
                .append("\" fill=\"").append(CARD_FILL).append("\" stroke=\"")
                .append(color).append("\" stroke-width=\"").append(fmt(1.2f * d))
                .append("\"/>\n");
        out.append("<text x=\"").append(fmt(placement.centerX)).append("\" y=\"")
                .append(fmt(placement.centerY + GraphMetrics.EDGE_LABEL_TEXT_SP * d * 0.35f))
                .append("\" text-anchor=\"middle\" font-family=\"sans-serif\" font-size=\"")
                .append(fmt(GraphMetrics.EDGE_LABEL_TEXT_SP * d)).append("\" fill=\"")
                .append(TEXT).append("\">")
                .append(escape(GraphMetrics.edgeLabel(route.relation))).append("</text>\n");
    }

    private static float itemGap(float d) {
        return 12f * d;
    }

    private static float legendPillWidth(String label, float d) {
        return GraphMetrics.indicatorChipWidth(label, d);
    }

    private static float legendTextWidth(String label, float d) {
        return GraphMetrics.textWidth(label, 9.5f, d);
    }

    private static float measureLegend(Options opt, float d) {
        float cursor = 0f;
        cursor += legendPillWidth("PK", d) + 5f * d + legendTextWidth(opt.legendPrimaryKey, d);
        cursor += itemGap(d) + legendPillWidth("FK", d) + 5f * d
                + legendTextWidth(opt.legendForeignKey, d);
        cursor += itemGap(d) + 18f * d + 5f * d + legendTextWidth(opt.legendMany, d);
        cursor += itemGap(d) + 18f * d + 5f * d + legendTextWidth(opt.legendOne, d);
        cursor += itemGap(d) + 22f * d + 5f * d + legendTextWidth(opt.legendInferred, d);
        return cursor;
    }

    private static void drawLegend(StringBuilder out, Options opt, float startX, float centerY,
                                   float d) {
        float x = startX;
        x = drawLegendPill(out, "PK", opt.legendPrimaryKey, x, centerY, d,
                INDICATOR_COLORS[0]);
        x += itemGap(d);
        x = drawLegendPill(out, "FK", opt.legendForeignKey, x, centerY, d,
                INDICATOR_COLORS[1]);
        x += itemGap(d);
        drawLegendCrow(out, x, centerY, d);
        out.append("<text x=\"").append(fmt(x + 18f * d + 5f * d)).append("\" y=\"")
                .append(fmt(centerY + 3.4f * d))
                .append("\" font-family=\"sans-serif\" font-size=\"")
                .append(fmt(9.5f * d)).append("\" fill=\"").append(MUTED).append("\">")
                .append(escape(opt.legendMany)).append("</text>\n");
        x += 18f * d + 5f * d + legendTextWidth(opt.legendMany, d) + itemGap(d);
        drawLegendBar(out, x, centerY, d);
        out.append("<text x=\"").append(fmt(x + 18f * d + 5f * d)).append("\" y=\"")
                .append(fmt(centerY + 3.4f * d))
                .append("\" font-family=\"sans-serif\" font-size=\"")
                .append(fmt(9.5f * d)).append("\" fill=\"").append(MUTED).append("\">")
                .append(escape(opt.legendOne)).append("</text>\n");
        x += 18f * d + 5f * d + legendTextWidth(opt.legendOne, d) + itemGap(d);
        out.append("<line x1=\"").append(fmt(x)).append("\" y1=\"").append(fmt(centerY))
                .append("\" x2=\"").append(fmt(x + 22f * d)).append("\" y2=\"")
                .append(fmt(centerY)).append("\" stroke=\"").append(INFERRED)
                .append("\" stroke-width=\"").append(fmt(2f * d))
                .append("\" stroke-dasharray=\"4 3\"/>\n");
        out.append("<text x=\"").append(fmt(x + 22f * d + 5f * d)).append("\" y=\"")
                .append(fmt(centerY + 3.4f * d))
                .append("\" font-family=\"sans-serif\" font-size=\"")
                .append(fmt(9.5f * d)).append("\" fill=\"").append(MUTED).append("\">")
                .append(escape(opt.legendInferred)).append("</text>\n");
    }

    private static float drawLegendPill(StringBuilder out, String chip, String label, float x,
                                        float centerY, float d, String color) {
        float chipW = legendPillWidth(chip, d);
        float chipH = GraphMetrics.dp(GraphMetrics.INDICATOR_HEIGHT_DP, d);
        float top = centerY - chipH / 2f;
        out.append("<rect x=\"").append(fmt(x)).append("\" y=\"").append(fmt(top))
                .append("\" width=\"").append(fmt(chipW)).append("\" height=\"")
                .append(fmt(chipH)).append("\" rx=\"").append(fmt(chipH / 2f))
                .append("\" fill=\"").append(color).append("\"/>\n");
        out.append("<text x=\"").append(fmt(x + chipW / 2f)).append("\" y=\"")
                .append(fmt(top + chipH * 0.70f))
                .append("\" text-anchor=\"middle\" font-family=\"sans-serif\" font-size=\"")
                .append(fmt(GraphMetrics.INDICATOR_TEXT_SP * d))
                .append("\" fill=\"#FFFFFF\">").append(escape(chip)).append("</text>\n");
        float textX = x + chipW + 5f * d;
        out.append("<text x=\"").append(fmt(textX)).append("\" y=\"")
                .append(fmt(centerY + 3.4f * d))
                .append("\" font-family=\"sans-serif\" font-size=\"")
                .append(fmt(9.5f * d)).append("\" fill=\"").append(MUTED).append("\">")
                .append(escape(label)).append("</text>\n");
        return textX + legendTextWidth(label, d);
    }

    private static void drawLegendCrow(StringBuilder out, float x, float centerY, float d) {
        float baseX = x + 8f * d;
        float endX = x + 18f * d;
        float spread = 4f * d;
        out.append("<path d=\"M ").append(fmt(x)).append(' ').append(fmt(centerY))
                .append(" H ").append(fmt(baseX))
                .append(" M ").append(fmt(baseX)).append(' ').append(fmt(centerY))
                .append(" L ").append(fmt(endX)).append(' ').append(fmt(centerY))
                .append(" M ").append(fmt(baseX)).append(' ').append(fmt(centerY))
                .append(" L ").append(fmt(endX)).append(' ').append(fmt(centerY - spread))
                .append(" M ").append(fmt(baseX)).append(' ').append(fmt(centerY))
                .append(" L ").append(fmt(endX)).append(' ').append(fmt(centerY + spread))
                .append("\" fill=\"none\" stroke=\"").append(EDGE)
                .append("\" stroke-width=\"").append(fmt(1.6f * d))
                .append("\" stroke-linecap=\"round\" stroke-linejoin=\"round\"/>\n");
    }

    private static void drawLegendBar(StringBuilder out, float x, float centerY, float d) {
        float barX = x + 14f * d;
        out.append("<path d=\"M ").append(fmt(x)).append(' ').append(fmt(centerY))
                .append(" H ").append(fmt(x + 18f * d))
                .append(" M ").append(fmt(barX)).append(' ').append(fmt(centerY - 4.5f * d))
                .append(" V ").append(fmt(centerY + 4.5f * d))
                .append("\" fill=\"none\" stroke=\"").append(EDGE)
                .append("\" stroke-width=\"").append(fmt(1.6f * d))
                .append("\" stroke-linecap=\"round\"/>\n");
    }

    private static boolean text(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private static String fmt(float value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static String escape(String value) {
        if (value == null) return "";
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < 0x20) out.append(' ');
            else if (c == '&') out.append("&amp;");
            else if (c == '<') out.append("&lt;");
            else if (c == '>') out.append("&gt;");
            else if (c == '"') out.append("&quot;");
            else out.append(c);
        }
        return out.toString();
    }
}

package io.github.abdurazaaqmohammed.domain.database.graph;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import javax.xml.parsers.DocumentBuilderFactory;

/** Covers compact card metrics, edge labels, annotation placement, and SVG export. */
public class GraphExportTest {

    @Test
    public void compactDisplayColumnsAndOverflowLabels() {
        List<SchemaColumn> wide = new ArrayList<>();
        wide.add(col("id", "INTEGER", 1, false));
        for (int i = 1; i <= 4; i++) wide.add(col("fk" + i, "INTEGER", 0, true));
        for (int i = 1; i <= 16; i++) wide.add(col("plain" + i, "TEXT", 0, false));
        SchemaNode wideNode = table("wide", wide);
        assertEquals(5, GraphMetrics.displayColumns(wideNode).size());
        assertEquals(16, GraphMetrics.overflowCount(wideNode));
        assertEquals("+16 more columns", GraphMetrics.overflowLabel(wideNode));

        List<SchemaColumn> small = Arrays.asList(
                col("id", "INTEGER", 1, false), col("name", "TEXT", 0, false),
                col("note", "TEXT", 0, false));
        SchemaNode smallNode = table("small", small);
        assertEquals(3, GraphMetrics.displayColumns(smallNode).size());
        assertEquals(0, GraphMetrics.overflowCount(smallNode));
        assertNull(GraphMetrics.overflowLabel(smallNode));

        List<SchemaColumn> sparseKey = new ArrayList<>();
        sparseKey.add(col("id", "INTEGER", 1, false));
        for (int i = 1; i <= 9; i++) sparseKey.add(col("c" + i, "TEXT", 0, false));
        SchemaNode sparseNode = table("sparse", sparseKey);
        List<SchemaColumn> sparseShown = GraphMetrics.displayColumns(sparseNode);
        assertEquals(4, sparseShown.size());
        assertEquals(Arrays.asList("id", "c1", "c2", "c3"), names(sparseShown));
        assertEquals("+6 more columns", GraphMetrics.overflowLabel(sparseNode));

        List<SchemaColumn> manyKeys = new ArrayList<>();
        for (int i = 1; i <= 8; i++) manyKeys.add(col("k" + i, "INTEGER", i, i <= 3));
        manyKeys.add(col("p1", "TEXT", 0, false));
        manyKeys.add(col("p2", "TEXT", 0, false));
        SchemaNode manyNode = table("many_keys", manyKeys);
        assertEquals(6, GraphMetrics.displayColumns(manyNode).size());
        assertEquals("+4 more columns", GraphMetrics.overflowLabel(manyNode));

        List<SchemaColumn> fields = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            String value = i == 0 ? repeat('a', 50) : "value" + i;
            fields.add(recordField("field" + i, value));
        }
        SchemaNode recordNode = record("questions", "questions #1", fields);
        assertEquals(4, GraphMetrics.displayColumns(recordNode).size());
        assertEquals(3, GraphMetrics.overflowCount(recordNode));
        assertEquals("+3 more fields", GraphMetrics.overflowLabel(recordNode));
        String cardValue = GraphMetrics.cardValue(recordNode.columns.get(0));
        assertEquals(GraphMetrics.RECORD_VALUE_MAX_CHARS, cardValue.length());
        assertTrue(cardValue.endsWith("\u2026"));
    }

    @Test
    public void cardMetricsAreFiniteAndMatchRows() {
        List<SchemaColumn> fields = new ArrayList<>();
        for (int i = 0; i < 7; i++) fields.add(recordField("f" + i, "v" + i));
        SchemaNode recordNode = record("questions", "questions #1", fields);
        float height = GraphMetrics.cardHeight(recordNode, 2f);
        float expected = (GraphMetrics.HEADER_HEIGHT_DP
                + 5f * GraphMetrics.COLUMN_ROW_HEIGHT_DP
                + GraphMetrics.CARD_PADDING_BOTTOM_DP) * 2f;
        assertEquals(expected, height, 0.01f);
        assertEquals(324f, height, 0.01f);
        assertTrue(GraphMetrics.cardWidth(recordNode, 2f)
                >= GraphMetrics.MIN_CARD_WIDTH_DP * 2f);
        assertTrue(Float.isFinite(GraphMetrics.cardWidth(recordNode, 2f)));

        SchemaNode small = table("small", Collections.singletonList(
                col("id", "INTEGER", 1, false)));
        assertEquals((GraphMetrics.HEADER_HEIGHT_DP
                + GraphMetrics.COLUMN_ROW_HEIGHT_DP
                + GraphMetrics.CARD_PADDING_BOTTOM_DP) * 2f,
                GraphMetrics.cardHeight(small, 2f), 0.01f);
        assertTrue(GraphMetrics.cardWidth(small, 2f)
                >= GraphMetrics.MIN_CARD_WIDTH_DP * 2f);
        assertEquals(0f, GraphMetrics.textWidth("", 12f, 2f), 0.0001f);
        assertTrue(GraphMetrics.textWidth("abcdef", 12f, 2f) > 0f);
    }

    @Test
    public void edgeLabelsUseSchemaColumnsOrExplicitDisplayLabels() {
        SchemaRelation relation = new SchemaRelation("r1", "questions",
                Collections.singletonList("subject_id"), "subjects",
                Collections.singletonList("id"), false, "", "");
        assertEquals("subject_id \u2192 id", relation.columnLabel());
        assertEquals("subject_id \u2192 id", relation.edgeLabel());
        assertEquals("subject_id \u2192 id", GraphMetrics.edgeLabel(relation));
        assertTrue(GraphMetrics.edgeLabelWidth(relation, 2f)
                > GraphMetrics.edgeLabelWidth(relation, 1f));

        SchemaRelation recordLink = new SchemaRelation("r2", "q", Arrays.asList("topic_id"),
                "t", Collections.singletonList("id"), false, "", "", "topic_id = 42");
        assertEquals("topic_id = 42", recordLink.edgeLabel());

        SchemaRelation longLabel = new SchemaRelation("r3", "a",
                Collections.singletonList("column_one"), "b",
                Collections.singletonList("column_two"), false, "", "",
                repeat('x', 80));
        assertEquals(GraphMetrics.MAX_EDGE_LABEL_CHARS,
                GraphMetrics.edgeLabel(longLabel).length());
        assertTrue(GraphMetrics.edgeLabel(longLabel).endsWith("\u2026"));
        assertEquals("column_one \u2192 column_two",
                new SchemaRelation("r4", "a", Collections.singletonList("column_one"), "b",
                        Collections.singletonList("column_two"), false, "", "").edgeLabel());
    }

    @Test
    public void annotationsPlaceOneLabelPerEdgeAndUnitMarkers() {
        SchemaGraph graph = new SchemaGraph(
                Arrays.asList(
                        table("alpha", Arrays.asList(col("id", "INTEGER", 1, false),
                                col("beta_id", "INTEGER", 0, true))),
                        table("beta", Collections.singletonList(col("id", "INTEGER", 1, false)))),
                Collections.singletonList(new SchemaRelation("r1", "alpha",
                        Collections.singletonList("beta_id"), "beta",
                        Collections.singletonList("id"), false, "", "")));
        LayoutResult layout = GraphLayout.layout(graph, 2f);
        List<EdgeAnnotations.LabelPlacement> placements =
                EdgeAnnotations.placeLabels(layout);
        assertEquals(layout.edges.size(), placements.size());
        for (EdgeAnnotations.LabelPlacement placement : placements) {
            assertTrue(Float.isFinite(placement.centerX));
            assertTrue(Float.isFinite(placement.centerY));
            assertTrue(placement.width > 0f);
            assertTrue(placement.height > 0f);
            assertEquals(placement.width,
                    GraphMetrics.edgeLabelWidth(layout.edges.get(0).relation, 2f), 0.01f);
            assertEquals(placement.height, GraphMetrics.edgeLabelHeight(2f), 0.01f);
            for (NodeBox box : layout.boxes) {
                boolean overlaps = placement.left() < box.right()
                        && placement.right() > box.left()
                        && placement.top() < box.bottom()
                        && placement.bottom() > box.top();
                assertFalse("Label overlaps a card", overlaps);
            }
        }
        for (EdgeRoute edge : layout.edges) {
            float[] outward = EdgeAnnotations.sourceOutward(edge);
            float[] inward = EdgeAnnotations.targetInward(edge);
            assertEquals(1f, Math.hypot(outward[0], outward[1]), 0.01f);
            assertEquals(1f, Math.hypot(inward[0], inward[1]), 0.01f);
        }
        assertTrue(EdgeAnnotations.placeLabels(GraphLayout.layout(
                new SchemaGraph(Collections.emptyList(), Collections.emptyList()), 2f))
                .isEmpty());
    }

    @Test
    public void svgExportIncludesTitleLegendLabelsAndEscapesXml() throws Exception {
        SchemaGraph graph = new SchemaGraph(
                Arrays.asList(
                        table("alpha", Arrays.asList(col("id", "INTEGER", 1, false),
                                col("beta_id", "INTEGER", 0, true))),
                        table("beta", Collections.singletonList(col("id", "INTEGER", 1, false)))),
                Collections.singletonList(new SchemaRelation("r1", "alpha",
                        Collections.singletonList("beta_id"), "beta",
                        Collections.singletonList("id"), false, "", "")));
        LayoutResult layout = GraphLayout.layout(graph, 2f);
        assertEquals("Database schema", GraphSvgExporter.Options.defaults(layout).title);

        GraphSvgExporter.Options options =
                new GraphSvgExporter.Options("Title <&> \"quoted\"");
        options.legendPrimaryKey = "PK <key>";
        options.legendForeignKey = "FK & key";
        options.legendMany = "Many > 1";
        options.legendOne = "One";
        options.legendInferred = "Inferred";
        String svg = GraphSvgExporter.toSvg(layout, options);

        assertTrue(svg.contains("Title &lt;&amp;&gt; &quot;quoted&quot;"));
        assertFalse(svg.contains("Title <&>"));
        assertTrue(svg.contains("PK &lt;key&gt;"));
        assertTrue(svg.contains("FK &amp; key"));
        assertTrue(svg.contains("Many &gt; 1"));
        assertTrue(svg.contains("Inferred"));
        assertTrue(svg.contains("beta_id \u2192 id"));
        assertTrue(svg.contains("stroke-dasharray=\"4 3\""));

        Document document = parse(svg);
        assertEquals("svg", document.getDocumentElement().getTagName());
        NodeList texts = document.getElementsByTagName("text");
        boolean sawTitle = false;
        boolean sawEdgeLabel = false;
        for (int i = 0; i < texts.getLength(); i++) {
            String content = texts.item(i).getTextContent();
            if ("Title <&> \"quoted\"".equals(content)) sawTitle = true;
            if ("beta_id \u2192 id".equals(content)) sawEdgeLabel = true;
        }
        assertTrue("Title text round-trips", sawTitle);
        assertTrue("Edge label text present", sawEdgeLabel);

        String viewBox = svg.replaceAll("(?s).*?viewBox=\"([^\"]+)\".*", "$1");
        String[] parts = viewBox.trim().split("\\s+");
        assertEquals(4, parts.length);
        float minX = Float.parseFloat(parts[0]);
        float minY = Float.parseFloat(parts[1]);
        float width = Float.parseFloat(parts[2]);
        float height = Float.parseFloat(parts[3]);
        assertTrue(width > 0f && height > 0f);
        assertTrue(minX <= layout.minX + 0.01f);
        assertTrue(minY <= layout.minY + 0.01f);
        assertTrue(minX + width >= layout.maxX - 0.01f);
        assertTrue(minY + height >= layout.maxY - 0.01f);
        for (EdgeAnnotations.LabelPlacement placement :
                EdgeAnnotations.placeLabels(layout)) {
            assertTrue(placement.left() >= minX - 0.01f);
            assertTrue(placement.right() <= minX + width + 0.01f);
            assertTrue(placement.top() >= minY - 0.01f);
            assertTrue(placement.bottom() <= minY + height + 0.01f);
        }
    }

    @Test
    public void svgExportRecordGraphAndInferredEdge() throws Exception {
        List<SchemaColumn> fields = new ArrayList<>();
        fields.add(recordField("prompt", "<b>&\"x\""));
        fields.add(recordField("explanation", "plain"));
        fields.add(recordField("created_at", "2024-01-01"));
        fields.add(recordField("score", "10"));
        fields.add(recordField("id", "1"));
        fields.add(recordField("topic_id", "7"));
        fields.add(recordField("extra", "value"));
        SchemaNode question = record("questions", "questions #1", fields);
        SchemaNode topic = record("topics", "topics #7",
                Collections.singletonList(recordField("id", "7")));
        SchemaGraph recordGraph = new SchemaGraph(
                Arrays.asList(question, topic),
                Collections.singletonList(new SchemaRelation("r1", question.name,
                        Collections.singletonList("topic_id"), topic.name,
                        Collections.singletonList("id"), false, "", "", "topic_id = 7")));
        assertEquals("Database records",
                GraphSvgExporter.Options.defaults(GraphLayout.layout(recordGraph, 1f)).title);
        LayoutResult recordLayout = GraphLayout.layout(recordGraph, 1f);
        String recordSvg = GraphSvgExporter.toSvg(recordLayout);
        assertTrue(recordSvg.contains("Database records"));
        assertTrue(recordSvg.contains("Row"));
        assertTrue(recordSvg.contains("questions #1"));
        assertTrue(recordSvg.contains("+3 more fields"));
        assertTrue(recordSvg.contains("&lt;b&gt;&amp;&quot;x&quot;"));
        assertTrue(recordSvg.contains("topic_id = 7"));
        assertTrue(recordSvg.contains("stroke-dasharray=\"4 3\""));
        assertFalse(recordSvg.contains("stroke-dasharray=\"6 5\""));
        parse(recordSvg);

        SchemaGraph inferredGraph = new SchemaGraph(
                Arrays.asList(
                        table("alpha", Collections.singletonList(col("id", "INTEGER", 1, false))),
                        table("beta", Collections.singletonList(col("id", "INTEGER", 1, false)))),
                Collections.singletonList(new SchemaRelation("r2", "alpha",
                        Collections.singletonList("id"), "beta",
                        Collections.singletonList("id"), true, "", "")));
        LayoutResult inferredLayout = GraphLayout.layout(inferredGraph, 2f);
        GraphSvgExporter.Options custom = new GraphSvgExporter.Options("Inferred map");
        String inferredSvg = GraphSvgExporter.toSvg(inferredLayout, custom);
        assertTrue(inferredSvg.contains("stroke-dasharray=\"6 5\""));
        assertTrue(inferredSvg.contains("stroke-dasharray=\"4 3\""));
        assertTrue(inferredSvg.contains("#B45309"));
        parse(inferredSvg);
    }

    private static Document parse(String svg) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        return factory.newDocumentBuilder().parse(
                new ByteArrayInputStream(svg.getBytes(StandardCharsets.UTF_8)));
    }

    private static SchemaColumn col(String name, String type, int pkOrder, boolean fk) {
        return new SchemaColumn(name, type, false, pkOrder, null, false, fk);
    }

    private static SchemaColumn recordField(String name, String value) {
        return new SchemaColumn(name, "", false, 0, null, false, false, value);
    }

    private static SchemaNode table(String name, List<SchemaColumn> columns) {
        List<String> pk = new ArrayList<>();
        for (SchemaColumn column : columns) {
            if (column.primaryKey()) pk.add(column.name);
        }
        return new SchemaNode(name, "", false, false, false, false, false, columns, pk,
                Collections.emptyList(), Collections.emptyList());
    }

    private static SchemaNode record(String table, String title, List<SchemaColumn> fields) {
        return new SchemaNode("record:" + table + ":" + title, "", false, false, false, false,
                false, fields, Collections.emptyList(), Collections.emptyList(),
                Collections.emptyList(), true, title, table);
    }

    private static List<String> names(List<SchemaColumn> columns) {
        List<String> out = new ArrayList<>();
        for (SchemaColumn column : columns) out.add(column.name);
        return out;
    }

    private static String repeat(char value, int count) {
        char[] chars = new char[count];
        Arrays.fill(chars, value);
        return new String(chars);
    }
}

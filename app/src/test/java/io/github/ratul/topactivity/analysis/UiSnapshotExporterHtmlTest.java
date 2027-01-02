package io.github.ratul.topactivity.analysis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.Test;
import io.github.abdu.ui.main.MainActivity;

public class UiSnapshotExporterHtmlTest {

    private static UiSnapshot snapshot(UiNode root, String packageName, String windowClass) {
        return new UiSnapshot(root, 1700000000000L, 17L, 9L, packageName, windowClass,
                320, 640, 2.0f, 1, false, 0);
    }

    private static UiNode.Builder node(int left, int top, int right, int bottom,
                                       String className, String packageName) {
        return new UiNode.Builder(new UiBounds(left, top, right, bottom), className,
                packageName);
    }

    @Test
    public void htmlIsSelfContainedEscapedAndCarriesEmbeddedJson() {
        String hostilePackage = "com.example\"><img src=x onerror=alert(1)>";
        String hostileClass = "com.example.Main</title><script>alert(1)</script>";
        String hostileText = "</script><script>alert('x')</script> & \"quoted\"";
        UiNode button = node(20, 40, 140, 120, "android.widget.Button", hostilePackage)
                .resourceId("com.example:id/go")
                .text(hostileText)
                .contentDescription("Go button")
                .clickable(true)
                .action(new UiAction(16, "Tap", "Click"))
                .build();
        UiNode image = node(20, 160, 90, 230, "android.widget.ImageView", hostilePackage)
                .build();
        UiNode root = node(0, 0, 320, 640, "android.widget.FrameLayout", hostilePackage)
                .child(button)
                .child(image)
                .build();
        UiSnapshot snapshot = snapshot(root, hostilePackage, hostileClass);
        UiAnalysis analysis = UiAnalysisEngine.analyze(snapshot);

        String html = UiSnapshotExporter.toHtml(snapshot, analysis);
        assertTrue(html.startsWith("<!doctype html>"));
        assertTrue(html.endsWith("</html>\n"));
        assertTrue(html.contains("<meta charset=\"utf-8\">"));
        assertTrue(html.contains("<style>"));
        assertTrue(html.contains("id=\"ui-data\""));
        assertTrue(html.contains("id=\"stage\""));
        assertTrue(html.contains("id=\"tree\""));
        assertTrue(html.contains("id=\"detail\""));
        assertTrue(html.contains("id=\"search\""));
        assertTrue(html.contains("id=\"show-invisible\""));
        assertTrue(html.contains("id=\"clickable-only\""));
        assertTrue(html.contains("UI Analysis report"));
        assertTrue(html.contains("&lt;img src=x onerror=alert(1)&gt;"));
        assertFalse(html.contains("<img src=x"));
        assertFalse(html.contains("<script>alert(1)</script>"));
        assertFalse(html.contains("text/javascript\" src="));
        assertFalse(html.contains("rel=\"stylesheet\""));

        int opening = html.indexOf("id=\"ui-data\">");
        assertTrue(opening >= 0);
        int jsonStart = opening + "id=\"ui-data\">".length();
        int jsonEnd = html.indexOf("</script>", jsonStart);
        assertTrue(jsonEnd > jsonStart);
        String embedded = html.substring(jsonStart, jsonEnd);
        assertFalse(embedded.contains("</script>"));
        assertTrue(embedded.contains("\\u003c/script\\u003e"));
        JsonObject parsed = JsonParser.parseString(embedded).getAsJsonObject();
        assertEquals(hostilePackage, parsed.get("package").getAsString());
        assertEquals(hostileClass, parsed.get("windowClass").getAsString());
        JsonObject parsedRoot = parsed.getAsJsonObject("root");
        assertEquals(hostileText, parsedRoot.getAsJsonArray("children").get(0)
                .getAsJsonObject().get("text").getAsString());
        assertTrue(parsed.getAsJsonArray("findings").size() > 0);
        assertTrue(html.contains("image_without_label"));

        String plain = UiSnapshotExporter.toTextReport(snapshot, analysis);
        assertTrue(plain.contains("UI Analysis report"));
        assertTrue(plain.contains("image_without_label"));
    }

    @Test
    public void htmlContainsInteractiveControlsAndNoNetworkResources() {
        UiNode button = node(10, 10, 100, 70, "android.widget.Button", "com.example")
                .text("OK")
                .clickable(true)
                .build();
        UiNode root = node(0, 0, 200, 400, "android.widget.FrameLayout", "com.example")
                .child(button)
                .build();
        UiSnapshot snapshot = snapshot(root, "com.example", "MainActivity");
        UiAnalysis analysis = UiAnalysisEngine.analyze(snapshot);
        String html = UiSnapshotExporter.toHtml(snapshot, analysis);

        assertTrue(html.contains("function buildTree()"));
        assertTrue(html.contains("function buildBoxes()"));
        assertTrue(html.contains("function applyFilter()"));
        assertTrue(html.contains("function renderDetail("));
        assertTrue(html.contains("function structuralXPath("));
        assertTrue(html.contains("Copy XPath"));
        assertTrue(html.contains("addEventListener(\"input\", applyFilter)"));
        assertTrue(html.contains("prefers-color-scheme: dark"));
        assertTrue(html.contains("@media (max-width: 920px)"));
        assertFalse(html.contains("http://"));
        assertFalse(html.contains("https://"));
        assertFalse(html.contains("fetch("));
        assertFalse(html.contains("XMLHttpRequest"));

        String empty = UiSnapshotExporter.toHtml(snapshot(root, "", ""),
                UiAnalysisEngine.analyze(snapshot(root, "", "")));
        assertTrue(empty.contains("<!doctype html>"));
    }
}

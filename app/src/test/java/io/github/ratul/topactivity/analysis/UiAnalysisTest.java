package io.github.ratul.topactivity.analysis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class UiAnalysisTest {

    private static UiSnapshot snapshot(UiNode root) {
        return snapshot(root, 200, 200, 2.0f, false, 0);
    }

    private static UiSnapshot snapshot(UiNode root, int width, int height, float density,
                                       boolean truncated, int skipped) {
        return new UiSnapshot(root, 1000L, 12L, 7L, "com.example.app",
                "com.example.app.MainActivity", width, height, density, 1,
                truncated, skipped);
    }

    private static UiNode.Builder node(int left, int top, int right, int bottom,
                                       String className) {
        return new UiNode.Builder(new UiBounds(left, top, right, bottom), className,
                "com.example.app");
    }

    @Test
    public void boundsOperationsWork() {
        UiBounds bounds = new UiBounds(10, 20, 110, 220);
        assertEquals(100, bounds.width());
        assertEquals(200, bounds.height());
        assertEquals(20000, bounds.area());
        assertTrue(bounds.contains(10, 20));
        assertTrue(bounds.contains(109, 219));
        assertFalse(bounds.contains(110, 220));
        assertTrue(bounds.intersects(new UiBounds(0, 0, 20, 30)));
        assertTrue(bounds.intersects(50, 50));
        assertFalse(bounds.intersects(new UiBounds(110, 0, 200, 200)));
        assertTrue(UiBounds.empty().isEmpty());
        assertEquals("10, 20, 110, 220", bounds.toString());
        assertTrue(bounds.offsetBy(0, 0) == bounds);
        UiBounds moved = bounds.offsetBy(-5, 10);
        assertEquals(5, moved.left);
        assertEquals(30, moved.top);
        assertEquals(105, moved.right);
        assertEquals(230, moved.bottom);
        assertTrue(moved.sameAs(new UiBounds(5, 30, 105, 230)));
        assertEquals("10, 20, 110, 220", bounds.toString());
    }

    @Test
    public void snapshotIndexesTreeInPreOrder() {
        UiNode leaf = node(1, 2, 3, 4, "Leaf").build();
        UiNode branch = node(0, 0, 10, 10, "Branch").child(leaf).build();
        UiNode second = node(0, 0, 5, 5, "Second").build();
        UiSnapshot snapshot = snapshot(node(0, 0, 100, 100, "Root")
                .child(branch).child(second).build());

        assertEquals(4, snapshot.nodeCount());
        assertEquals(2, snapshot.maxDepth());
        UiNode root = snapshot.nodeAt(0);
        UiNode branchNode = snapshot.nodeAt(1);
        UiNode leafNode = snapshot.nodeAt(2);
        UiNode secondNode = snapshot.nodeAt(3);
        assertEquals(0, root.index);
        assertEquals(-1, root.parentIndex);
        assertEquals(1, branchNode.index);
        assertTrue(branchNode.parent == root);
        assertEquals(0, branchNode.siblingIndex);
        assertEquals(2, leafNode.index);
        assertEquals(1, leafNode.parentIndex);
        assertTrue(leafNode.parent == branchNode);
        assertEquals(2, leafNode.depth);
        assertEquals("[0, 0]", Arrays.toString(leafNode.path));
        assertEquals("[1]", Arrays.toString(secondNode.path));
        assertEquals(1, secondNode.siblingIndex);
        assertTrue(snapshot.navigate(new int[]{0}) == branchNode);
        assertTrue(snapshot.navigate(new int[]{0, 0}) == leafNode);
        assertNull(snapshot.navigate(new int[]{1, 5}));
    }

    @Test
    public void hitTesterPrefersDeepestAndKeepsCoveredNodes() {
        // The accessibility visible-to-user flag reads false while the
        // inspection overlay covers the screen, so a bounded node stays a
        // candidate even when the flag is false.
        UiNode hidden = node(0, 0, 60, 60, "Hidden").visibleToUser(false)
                .clickable(true).build();
        UiNode leaf = node(0, 0, 60, 60, "Leaf").build();
        UiNode left = node(0, 0, 60, 100, "Left").child(leaf).clickable(true).build();
        UiNode root = node(0, 0, 100, 100, "Root").child(left).child(hidden).build();
        UiSnapshot snapshot = snapshot(root);

        List<UiNode> candidates = UiHitTester.findCandidates(snapshot, 30, 30);
        assertEquals(4, candidates.size());
        assertEquals("Leaf", candidates.get(0).className);
        assertEquals("Hidden", candidates.get(1).className);
        assertEquals("Left", candidates.get(2).className);
        assertEquals("Root", candidates.get(3).className);
        assertTrue(UiHitTester.findBest(snapshot, 30, 80) == left);
        assertNull(UiHitTester.findBest(snapshot, 500, 500));
    }

    @Test
    public void treeFlattenerExpandsAndSearches() {
        UiNode deep = node(0, 0, 20, 20, "TextView").text("Deep target").build();
        UiNode branch = node(0, 0, 40, 40, "FrameLayout").child(deep).build();
        UiNode root = node(0, 0, 100, 100, "RootLayout")
                .resourceId("com.example.app:id/root").child(branch).build();
        UiSnapshot snapshot = snapshot(root);

        Set<Integer> expanded = UiTreeFlattener.defaultExpanded(snapshot);
        UiTreeFlattener.Result collapsed = UiTreeFlattener.flatten(snapshot, new HashSet<>(), "");
        assertEquals(1, collapsed.rows.size());
        assertFalse(collapsed.rows.get(0).expanded);
        assertTrue(collapsed.rows.get(0).toggleVisible);
        assertEquals(3, UiTreeFlattener.flatten(snapshot, expanded, "").rows.size());

        UiTreeFlattener.Result search = UiTreeFlattener.flatten(snapshot, collapsedSet(), "deep target");
        assertEquals(1, search.matchCount);
        assertEquals(3, search.rows.size());
        assertFalse(search.rows.get(0).toggleVisible);
        assertTrue(search.rows.get(2).searchMatch);
        assertEquals(0, search.rows.get(0).node.index);

        UiTreeFlattener.Result byId = UiTreeFlattener.flatten(snapshot, collapsedSet(), "id/root");
        assertEquals(1, byId.matchCount);
        assertEquals(1, byId.rows.size());

        UiTreeFlattener.Result none = UiTreeFlattener.flatten(snapshot, collapsedSet(), "missing");
        assertEquals(0, none.matchCount);
        assertTrue(none.rows.isEmpty());
    }

    private static Set<Integer> collapsedSet() {
        return new HashSet<>();
    }

    @Test
    public void engineDetectsIssuesAndComputesMetrics() {
        UiNode unlabeled = node(20, 20, 60, 60, "Button").clickable(true).enabled(false).build();
        UiNode labeledChild = node(0, 0, 20, 20, "TextView").text("OK").build();
        UiNode labeledParent = node(0, 0, 60, 40, "FrameLayout")
                .clickable(true).child(labeledChild).build();
        UiNode zero = node(0, 0, 0, 0, "Empty").visibleToUser(true).build();
        UiNode offscreen = node(300, 300, 340, 340, "Far").build();
        UiNode password = node(20, 80, 80, 120, "EditText").password(true)
                .text("secret").build();
        UiNode hidden = node(0, 0, 10, 10, "Hidden").visibleToUser(false).clickable(true).build();
        UiNode root = node(0, 0, 200, 200, "Root")
                .child(unlabeled).child(labeledParent).child(zero)
                .child(offscreen).child(password).child(hidden).build();
        UiSnapshot snapshot = snapshot(root, 200, 200, 2.0f, true, 4);
        UiAnalysis analysis = UiAnalysisEngine.analyze(snapshot);

        assertEquals(8, analysis.metrics.totalNodes);
        // Every node with screen bounds counts as visible: the accessibility
        // flag is false under the inspection overlay. Only the zero-size node
        // is excluded.
        assertEquals(7, analysis.metrics.visibleNodes);
        assertEquals(3, analysis.metrics.clickableNodes);
        assertEquals(2, analysis.metrics.textNodes);
        assertTrue(analysis.metrics.issueCount() > 0);
        assertTrue(analysis.findings.stream().anyMatch(f -> f.type == UiFinding.Type.SMALL_TOUCH_TARGET
                && f.nodeIndex == unlabeled.index));
        assertTrue(analysis.findings.stream().anyMatch(f -> f.type == UiFinding.Type.DISABLED_CLICKABLE
                && f.nodeIndex == unlabeled.index));
        assertTrue(analysis.findings.stream().anyMatch(f -> f.type == UiFinding.Type.UNLABELED_CLICKABLE
                && f.nodeIndex == unlabeled.index));
        assertFalse(analysis.findings.stream().anyMatch(f -> f.type == UiFinding.Type.UNLABELED_CLICKABLE
                && f.nodeIndex == labeledParent.index));
        assertTrue(analysis.findings.stream().anyMatch(f -> f.type == UiFinding.Type.ZERO_SIZE_VISIBLE
                && f.nodeIndex == zero.index));
        assertTrue(analysis.findings.stream().anyMatch(f -> f.type == UiFinding.Type.OFFSCREEN_VISIBLE
                && f.nodeIndex == offscreen.index));
        assertTrue(analysis.findings.stream().anyMatch(f -> f.type == UiFinding.Type.PASSWORD_FIELD
                && f.nodeIndex == password.index));
        assertTrue(analysis.findings.stream().anyMatch(f -> f.type == UiFinding.Type.TRUNCATED_SNAPSHOT
                && f.value1 == 8 && f.value2 == 4));
        // The covered node is analyzed like any bounded node now: it is
        // clickable without a label.
        assertTrue(analysis.findings.stream().anyMatch(
                f -> f.type == UiFinding.Type.UNLABELED_CLICKABLE
                        && f.nodeIndex == hidden.index));
        assertTrue(analysis.findings.get(0).severity == UiFinding.Severity.WARNING);
    }

    @Test
    public void engineDetectsDeepNesting() {
        UiNode current = node(0, 0, 10, 10, "Leaf").build();
        for (int i = 0; i < 25; i++) {
            current = node(0, 0, 10, 10, "Level" + i).child(current).build();
        }
        UiAnalysis analysis = UiAnalysisEngine.analyze(snapshot(current));
        assertEquals(25, analysis.metrics.maxDepth);
        assertTrue(analysis.findings.stream().anyMatch(f -> f.type == UiFinding.Type.DEEP_NESTING));
    }

    @Test
    public void exporterProducesStructuredJsonAndText() {
        UiNode child = node(10, 20, 60, 70, "android.widget.Button")
                .resourceId("com.example.app:id/go")
                .text("Say \"go\"\nnow\\please")
                .contentDescription("Go button")
                .clickable(true)
                .action(new UiAction(16, "Tap", "description"))
                .build();
        UiNode root = node(0, 0, 100, 100, "RootLayout").child(child).build();
        UiSnapshot snapshot = snapshot(root);
        UiAnalysis analysis = UiAnalysisEngine.analyze(snapshot);

        String json = UiSnapshotExporter.toJson(snapshot, analysis);
        JsonParser.parseString(json).getAsJsonObject();
        assertTrue(json.contains("\"tool\": \"UI Analysis\""));
        assertTrue(json.contains("\"package\": \"com.example.app\""));
        assertTrue(json.contains("\"totalNodes\": 2"));
        assertTrue(json.contains("\"name\": \"ACTION_CLICK\""));
        assertTrue(json.contains("\"text\": \"Say \\\"go\\\"\\nnow\\\\please\""));
        assertTrue(json.contains("\"findings\": ["));
        assertTrue(json.contains("\"code\": \"small_touch_target\""));

        String nodeJson = UiSnapshotExporter.nodeToJson(snapshot, child);
        JsonParser.parseString(nodeJson).getAsJsonObject();
        assertTrue(nodeJson.startsWith("{"));
        assertTrue(nodeJson.contains("\"className\": \"android.widget.Button\""));
        assertTrue(nodeJson.contains("\"children\": ["));

        String report = UiSnapshotExporter.toTextReport(snapshot, analysis);
        assertTrue(report.contains("UI Analysis report"));
        assertTrue(report.contains("Package: com.example.app"));
        assertTrue(report.contains("Findings"));
        assertTrue(report.contains("small_touch_target"));
        assertTrue(report.contains("Button id=go"));
    }

    @Test
    public void exporterIncludesExpandedAccessibilityAttributes() {
        UiNode node = node(0, 0, 100, 100, "android.widget.Button")
                .accessibilityFocused(true)
                .canOpenPopup(true)
                .contentInvalid(true)
                .showingHintText(true)
                .screenReaderFocusable(true)
                .textSelectable(true)
                .textEntryKey(true)
                .accessibilityDataSensitive(true)
                .granularScrollingSupported(true)
                .requestInitialAccessibilityFocus(true)
                .fieldRequired(true)
                .containerTitle("Container")
                .supplementalDescription("Help text")
                .availableExtraData("android.view.accessibility.extra.DATA_TEXT_CHARACTER_LOCATION_KEY")
                .extraRenderingInfo("layout=100x40, alpha=1.00")
                .labelForRef("windowId=1, id=label")
                .labeledByRef("windowId=1, id=input")
                .traversalBeforeRef("windowId=1, id=before")
                .traversalAfterRef("windowId=1, id=after")
                .build();
        UiSnapshot snapshot = snapshot(node);
        JsonObject json = JsonParser.parseString(
                UiSnapshotExporter.nodeToJson(snapshot, node)).getAsJsonObject();

        assertTrue(json.get("accessibilityFocused").getAsBoolean());
        assertTrue(json.get("canOpenPopup").getAsBoolean());
        assertTrue(json.get("contentInvalid").getAsBoolean());
        assertTrue(json.get("showingHintText").getAsBoolean());
        assertTrue(json.get("screenReaderFocusable").getAsBoolean());
        assertTrue(json.get("textSelectable").getAsBoolean());
        assertTrue(json.get("textEntryKey").getAsBoolean());
        assertTrue(json.get("accessibilityDataSensitive").getAsBoolean());
        assertTrue(json.get("granularScrollingSupported").getAsBoolean());
        assertTrue(json.get("requestInitialAccessibilityFocus").getAsBoolean());
        assertTrue(json.get("fieldRequired").getAsBoolean());
        assertEquals("Container", json.get("containerTitle").getAsString());
        assertEquals("Help text", json.get("supplementalDescription").getAsString());
        assertEquals("android.view.accessibility.extra.DATA_TEXT_CHARACTER_LOCATION_KEY",
                json.get("availableExtraData").getAsString());
        assertEquals("layout=100x40, alpha=1.00", json.get("extraRenderingInfo").getAsString());
        assertEquals("windowId=1, id=label", json.get("labelForRef").getAsString());
        assertEquals("windowId=1, id=input", json.get("labeledByRef").getAsString());
        assertEquals("windowId=1, id=before", json.get("traversalBeforeRef").getAsString());
        assertEquals("windowId=1, id=after", json.get("traversalAfterRef").getAsString());
    }

    @Test
    public void textAndActionHelpersFormatValues() {
        assertEquals("ab\u2026", UiText.sanitize("abcdef", 3));
        assertEquals("\u2026", UiText.sanitize("abcdef", 1));
        assertEquals("a\u2026", UiText.sanitize("a\uD83D\uDE00b", 2));
        assertEquals("a\uFFFDb", UiText.sanitize("a\u0001b", 10));
        assertEquals("Button", UiText.shortClassName("android.widget.Button"));
        assertEquals("Inner", UiText.shortClassName("com.example.Outer$Inner"));
        assertEquals("", UiText.shortClassName(""));
        assertEquals("go", UiText.shortResourceId("com.example.app:id/go"));
        assertEquals("Hello \u2026", UiText.preview("Hello world", 7));
        assertEquals("\u2026", UiText.preview("Hello world", 1));
        assertEquals("a\u2026", UiText.preview("a\uD83D\uDE00b", 2));
        assertTrue(UiText.isBlank("  \n"));
        assertEquals("ACTION_CLICK", UiActions.actionName(16));
        assertEquals("0x10", UiActions.hexId(16));
        assertEquals("CHARACTER | WORD (0x3)", UiActions.movementGranularities(3));
        assertEquals("POLITE", UiActions.liveRegion(1));
        assertTrue(UiActions.inputType(1).contains("TYPE_CLASS_TEXT"));
        assertEquals("portrait", UiSnapshotExporter.orientationName(1));
        assertEquals("landscape", UiSnapshotExporter.orientationName(2));
    }

    @Test
    public void findingCodesAreStable() {
        UiFinding finding = new UiFinding(UiFinding.Type.SMALL_TOUCH_TARGET,
                UiFinding.Severity.WARNING, 3, 20, 30);
        assertEquals("small_touch_target", finding.code());
        assertNotNull(finding);
    }
}

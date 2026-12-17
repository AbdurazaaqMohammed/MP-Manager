package io.github.ratul.topactivity.analysis;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * Converts UI snapshots and analysis results to JSON and text reports.
 */
public final class UiSnapshotExporter {

    private UiSnapshotExporter() {
    }

    public static String toJson(UiSnapshot snapshot, UiAnalysis analysis) {
        JsonWriter w = new JsonWriter();
        w.startObject();
        w.field("tool", "UI Analysis");
        w.field("format", 1);
        w.field("capturedAtMillis", snapshot.capturedAtMillis);
        w.field("captureDurationMs", snapshot.captureDurationMs);
        w.field("contentVersion", snapshot.contentVersion);
        w.field("package", snapshot.packageName);
        w.field("windowClass", snapshot.windowClass);
        w.name("screen").startObject();
        w.field("width", snapshot.screenWidth);
        w.field("height", snapshot.screenHeight);
        w.field("density", snapshot.density);
        w.field("orientation", orientationName(snapshot.orientation));
        w.endObject();
        w.field("truncated", snapshot.truncated);
        w.field("skippedChildren", snapshot.skippedChildren);
        w.name("metrics").startObject();
        UiMetrics m = analysis.metrics;
        w.field("totalNodes", m.totalNodes);
        w.field("visibleNodes", m.visibleNodes);
        w.field("clickableNodes", m.clickableNodes);
        w.field("focusableNodes", m.focusableNodes);
        w.field("textNodes", m.textNodes);
        w.field("leafNodes", m.leafNodes);
        w.field("maxDepth", m.maxDepth);
        w.field("maxChildren", m.maxChildren);
        w.field("issues", m.issueCount());
        w.field("errors", m.errorCount);
        w.field("warnings", m.warningCount);
        w.field("infos", m.infoCount);
        w.endObject();
        w.name("findings").startArray();
        for (UiFinding finding : analysis.findings) {
            w.element().startObject();
            w.field("code", finding.code());
            w.field("severity", finding.severity.name());
            w.field("nodeIndex", finding.nodeIndex);
            w.field("value1", finding.value1);
            w.field("value2", finding.value2);
            w.endObject();
        }
        w.endArray();
        w.name("root");
        writeNode(w, snapshot.root);
        w.endObject();
        return w.toString();
    }

    public static String nodeToJson(UiSnapshot snapshot, UiNode node) {
        if (node == null) return "{}";
        JsonWriter w = new JsonWriter();
        writeNode(w, node);
        return w.toString();
    }

    private static void writeNode(JsonWriter w, UiNode node) {
        w.startObject();
        w.field("index", node.index);
        w.field("parentIndex", node.parentIndex);
        w.field("depth", node.depth);
        w.name("path").startArray();
        for (int p : node.path) w.value(p);
        w.endArray();
        w.field("siblingIndex", node.siblingIndex);
        w.field("className", node.className);
        w.field("packageName", node.packageName);
        w.field("resourceId", node.resourceId);
        w.field("text", node.text);
        w.field("contentDescription", node.contentDescription);
        w.field("hintText", node.hintText);
        w.field("paneTitle", node.paneTitle);
        w.field("tooltipText", node.tooltipText);
        w.field("stateDescription", node.stateDescription);
        w.field("error", node.error);
        w.field("uniqueId", node.uniqueId);
        writeBounds(w, "bounds", node.bounds);
        if (node.boundsInParent != null) writeBounds(w, "boundsInParent", node.boundsInParent);
        if (node.boundsInWindow != null) writeBounds(w, "boundsInWindow", node.boundsInWindow);
        w.field("visibleToUser", node.visibleToUser);
        w.field("enabled", node.enabled);
        w.field("focusable", node.focusable);
        w.field("focused", node.focused);
        w.field("accessibilityFocused", node.accessibilityFocused);
        w.field("clickable", node.clickable);
        w.field("longClickable", node.longClickable);
        w.field("checkable", node.checkable);
        w.field("checked", node.checked);
        w.field("selected", node.selected);
        w.field("scrollable", node.scrollable);
        w.field("password", node.password);
        w.field("editable", node.editable);
        w.field("multiLine", node.multiLine);
        w.field("heading", node.heading);
        w.field("dismissable", node.dismissable);
        w.field("contextClickable", node.contextClickable);
        w.field("canOpenPopup", node.canOpenPopup);
        w.field("contentInvalid", node.contentInvalid);
        w.field("showingHintText", node.showingHintText);
        w.field("screenReaderFocusable", node.screenReaderFocusable);
        w.field("textSelectable", node.textSelectable);
        w.field("textEntryKey", node.textEntryKey);
        w.field("accessibilityDataSensitive", node.accessibilityDataSensitive);
        w.field("granularScrollingSupported", node.granularScrollingSupported);
        w.field("requestInitialAccessibilityFocus", node.requestInitialAccessibilityFocus);
        w.field("fieldRequired", node.fieldRequired);
        w.field("importantForAccessibility", node.importantForAccessibility);
        w.field("inputType", node.inputType);
        w.field("liveRegion", node.liveRegion);
        w.field("movementGranularities", node.movementGranularities);
        w.field("textSelectionStart", node.textSelectionStart);
        w.field("textSelectionEnd", node.textSelectionEnd);
        w.field("maxTextLength", node.maxTextLength);
        w.field("declaredChildCount", node.declaredChildCount);
        w.field("windowId", node.windowId);
        w.field("drawingOrder", node.drawingOrder);
        w.field("containerTitle", node.containerTitle);
        w.field("supplementalDescription", node.supplementalDescription);
        w.field("availableExtraData", node.availableExtraData);
        w.field("extraRenderingInfo", node.extraRenderingInfo);
        w.field("labelForRef", node.labelForRef);
        w.field("labeledByRef", node.labeledByRef);
        w.field("traversalBeforeRef", node.traversalBeforeRef);
        w.field("traversalAfterRef", node.traversalAfterRef);
        w.field("rangeInfo", node.rangeInfo);
        w.field("collectionInfo", node.collectionInfo);
        w.field("collectionItemInfo", node.collectionItemInfo);
        w.field("extras", node.extras);
        w.name("actions").startArray();
        for (UiAction action : node.actions) {
            w.element().startObject();
            w.field("id", action.id);
            w.field("hexId", UiActions.hexId(action.id));
            w.field("name", UiActions.actionName(action.id));
            w.field("label", action.label);
            w.field("description", action.description);
            w.endObject();
        }
        w.endArray();
        w.name("children").startArray();
        for (UiNode child : node.children) {
            w.element();
            writeNode(w, child);
        }
        w.endArray();
        w.endObject();
    }

    private static void writeBounds(JsonWriter w, String name, UiBounds bounds) {
        w.name(name).startObject();
        w.field("left", bounds.left);
        w.field("top", bounds.top);
        w.field("right", bounds.right);
        w.field("bottom", bounds.bottom);
        w.field("width", bounds.width());
        w.field("height", bounds.height());
        w.endObject();
    }

    public static String toTextReport(UiSnapshot snapshot, UiAnalysis analysis) {
        StringBuilder out = new StringBuilder();
        out.append("UI Analysis report\n");
        out.append("==================\n");
        out.append("Package: ").append(snapshot.packageName).append('\n');
        out.append("Window class: ").append(snapshot.windowClass).append('\n');
        out.append("Screen: ").append(snapshot.screenWidth).append("x")
                .append(snapshot.screenHeight).append(" px, density ")
                .append(String.format(Locale.ROOT, "%.2f", snapshot.density)).append('\n');
        out.append("Orientation: ").append(orientationName(snapshot.orientation)).append('\n');
        out.append("Captured at: ").append(snapshot.capturedAtMillis).append(" ms\n");
        out.append("Capture time: ").append(snapshot.captureDurationMs).append(" ms\n");
        out.append("Nodes: ").append(analysis.metrics.totalNodes)
                .append(", max depth: ").append(analysis.metrics.maxDepth).append('\n');
        out.append("Issues: ").append(analysis.metrics.issueCount())
                .append(" (errors ").append(analysis.metrics.errorCount)
                .append(", warnings ").append(analysis.metrics.warningCount)
                .append(", info ").append(analysis.metrics.infoCount).append(")\n");
        if (snapshot.truncated) {
            out.append("WARNING: The snapshot is partial. Skipped children: ")
                    .append(snapshot.skippedChildren).append('\n');
        }
        out.append('\n');
        out.append("Findings\n--------\n");
        if (analysis.findings.isEmpty()) {
            out.append("No issues found.\n");
        } else {
            for (UiFinding finding : analysis.findings) {
                out.append('[').append(finding.severity.name()).append("] ")
                        .append(finding.code()).append(" node #").append(finding.nodeIndex);
                if (finding.value1 != 0 || finding.value2 != 0) {
                    out.append(" (").append(finding.value1).append(", ")
                            .append(finding.value2).append(')');
                }
                UiNode node = snapshot.nodeAt(finding.nodeIndex);
                if (node != null) {
                    out.append(" ").append(UiText.shortClassName(node.className));
                    if (!UiText.isBlank(node.contentDescription)) {
                        out.append(" desc=\"").append(UiText.preview(node.contentDescription, 40)).append('"');
                    } else if (!UiText.isBlank(node.text)) {
                        out.append(" text=\"").append(UiText.preview(node.text, 40)).append('"');
                    }
                }
                out.append('\n');
            }
        }
        out.append('\n');
        out.append("Tree\n----\n");
        for (UiNode node : snapshot.nodes()) {
            out.append("#").append(node.index).append(' ');
            for (int i = 0; i < node.depth; i++) out.append("  ");
            out.append(UiText.shortClassName(node.className));
            String shortId = UiText.shortResourceId(node.resourceId);
            if (!shortId.isEmpty()) out.append(" id=").append(shortId);
            if (!UiText.isBlank(node.text)) {
                out.append(" text=\"").append(UiText.preview(node.text, 60)).append('"');
            }
            if (!UiText.isBlank(node.contentDescription)) {
                out.append(" desc=\"").append(UiText.preview(node.contentDescription, 60)).append('"');
            }
            out.append(" bounds=[").append(node.bounds).append(']');
            if (node.clickable) out.append(" clickable");
            if (!node.visibleToUser) out.append(" invisible");
            if (!node.actions.isEmpty()) {
                out.append(" actions=[");
                for (int i = 0; i < node.actions.size(); i++) {
                    if (i > 0) out.append(", ");
                    out.append(UiActions.actionName(node.actions.get(i).id));
                }
                out.append(']');
            }
            out.append('\n');
        }
        return out.toString();
    }

    public static String orientationName(int orientation) {
        if (orientation == 1) return "portrait";
        if (orientation == 2) return "landscape";
        return "unknown";
    }

    private static final class JsonWriter {
        private final StringBuilder sb = new StringBuilder(4096);
        private final Deque<Boolean> stack = new ArrayDeque<>();
        private int depth;
        private boolean first = true;

        JsonWriter element() {
            prefix();
            return this;
        }

        JsonWriter startObject() {
            sb.append('{');
            stack.push(first);
            first = true;
            depth++;
            return this;
        }

        JsonWriter endObject() {
            boolean empty = first;
            depth--;
            if (!empty) {
                sb.append('\n');
                indent();
            }
            sb.append('}');
            first = stack.pop();
            first = false;
            return this;
        }

        JsonWriter startArray() {
            sb.append('[');
            stack.push(first);
            first = true;
            depth++;
            return this;
        }

        JsonWriter endArray() {
            boolean empty = first;
            depth--;
            if (!empty) {
                sb.append('\n');
                indent();
            }
            sb.append(']');
            first = stack.pop();
            first = false;
            return this;
        }

        JsonWriter name(String name) {
            prefix();
            quote(name);
            sb.append(": ");
            return this;
        }

        JsonWriter field(String name, String value) {
            name(name);
            if (value == null) sb.append("null");
            else quote(value);
            return this;
        }

        JsonWriter field(String name, long value) {
            name(name);
            sb.append(value);
            return this;
        }

        JsonWriter field(String name, boolean value) {
            name(name);
            sb.append(value);
            return this;
        }

        JsonWriter field(String name, double value) {
            name(name);
            sb.append(String.format(Locale.ROOT, "%.4f", value));
            return this;
        }

        JsonWriter value(int value) {
            prefix();
            sb.append(value);
            return this;
        }

        private void prefix() {
            if (!first) sb.append(',');
            sb.append('\n');
            indent();
            first = false;
        }

        private void indent() {
            for (int i = 0; i < depth; i++) sb.append("  ");
        }

        private void quote(String value) {
            sb.append('"');
            for (int i = 0; i < value.length(); i++) {
                char c = value.charAt(i);
                switch (c) {
                    case '"': sb.append("\\\""); break;
                    case '\\': sb.append("\\\\"); break;
                    case '\b': sb.append("\\b"); break;
                    case '\f': sb.append("\\f"); break;
                    case '\n': sb.append("\\n"); break;
                    case '\r': sb.append("\\r"); break;
                    case '\t': sb.append("\\t"); break;
                    default:
                        if (c < 0x20) {
                            sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                        } else {
                            sb.append(c);
                        }
                        break;
                }
            }
            sb.append('"');
        }

        @Override
        public String toString() {
            return sb.toString();
        }
    }
}

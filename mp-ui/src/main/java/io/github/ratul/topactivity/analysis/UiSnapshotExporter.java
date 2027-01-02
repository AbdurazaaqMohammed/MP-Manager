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

    public static String toHtml(UiSnapshot snapshot, UiAnalysis analysis) {
        String json = safeEmbeddedJson(toJson(snapshot, analysis));
        StringBuilder out = new StringBuilder(json.length() + HTML_CSS.length() + HTML_JS.length() + 2048);
        out.append("<!doctype html>\n<html lang=\"en\">\n<head>\n")
                .append("<meta charset=\"utf-8\">\n")
                .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n")
                .append("<title>UI Analysis - ").append(escapeHtml(snapshot.packageName)).append("</title>\n")
                .append("<style>\n").append(HTML_CSS).append("\n</style>\n</head>\n<body>\n")
                .append("<header class=\"top\">\n")
                .append("<div><h1>UI Analysis report</h1>\n")
                .append("<p class=\"summary\">")
                .append("Package <b>").append(escapeHtml(snapshot.packageName)).append("</b>")
                .append(" &middot; Window <b>").append(escapeHtml(snapshot.windowClass)).append("</b>")
                .append(" &middot; Screen <b>").append(snapshot.screenWidth).append(" &times; ")
                .append(snapshot.screenHeight).append(" px</b>")
                .append(" &middot; Density <b>").append(String.format(Locale.ROOT, "%.2f", snapshot.density))
                .append("</b> &middot; Nodes <b>").append(analysis.metrics.totalNodes).append("</b>")
                .append(" &middot; Issues <b>").append(analysis.metrics.issueCount()).append("</b>")
                .append("</p></div>\n")
                .append("<div class=\"counts\"><span class=\"badge err\">Errors ")
                .append(analysis.metrics.errorCount).append("</span>")
                .append("<span class=\"badge warn\">Warnings ").append(analysis.metrics.warningCount).append("</span>")
                .append("<span class=\"badge info\">Info ").append(analysis.metrics.infoCount).append("</span></div>\n")
                .append("</header>\n")
                .append("<div class=\"toolbar\">\n")
                .append("<input id=\"search\" type=\"search\" placeholder=\"Search class, id, text, description\" autocomplete=\"off\">\n")
                .append("<label><input id=\"show-invisible\" type=\"checkbox\"> Show invisible</label>\n")
                .append("<label><input id=\"clickable-only\" type=\"checkbox\"> Clickable only</label>\n")
                .append("<span id=\"match-count\" class=\"match-count\"></span>\n")
                .append("</div>\n")
                .append("<main class=\"layout\">\n")
                .append("<section class=\"pane tree-pane\" aria-label=\"Node tree\"><div id=\"tree\"></div></section>\n")
                .append("<section class=\"pane preview-pane\" aria-label=\"Layout preview\">\n")
                .append("<div class=\"preview-wrap\"><div id=\"stage\" role=\"img\" aria-label=\"Node bounds preview\"></div></div>\n")
                .append("<p class=\"hint\">Tap a box or a tree row to view details. Box colors mark clickable and editable nodes.</p>\n")
                .append("</section>\n")
                .append("<aside class=\"pane detail-pane\" id=\"detail\" aria-live=\"polite\"></aside>\n")
                .append("</main>\n")
                .append("<script type=\"application/json\" id=\"ui-data\">").append(json).append("</script>\n")
                .append("<script>\n").append(HTML_JS).append("\n</script>\n")
                .append("</body>\n</html>\n");
        return out.toString();
    }

    private static String safeEmbeddedJson(String json) {
        return json.replace("&", "\\u0026")
                .replace("<", "\\u003c")
                .replace(">", "\\u003e")
                .replace("\u2028", "\\u2028")
                .replace("\u2029", "\\u2029");
    }

    private static String escapeHtml(String value) {
        if (value == null) return "";
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '&': out.append("&amp;"); break;
                case '<': out.append("&lt;"); break;
                case '>': out.append("&gt;"); break;
                case '"': out.append("&quot;"); break;
                case '\'': out.append("&#39;"); break;
                default: out.append(c); break;
            }
        }
        return out.toString();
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

    private static final String HTML_CSS = """
            :root {
              color-scheme: light dark;
              --bg: #f2f4f7; --panel: #ffffff; --text: #16212c; --muted: #5a6775;
              --line: #d3dbe4; --accent: #0969da; --accent-soft: rgba(9,105,218,.12);
              --err-bg: #ffebe9; --err-text: #a40e26; --warn-bg: #fff8c5; --warn-text: #7d4e00;
              --info-bg: #ddf4ff; --info-text: #0550ae; --stage: #e8edf2;
              --box: rgba(33,150,243,.55); --click: #00966e; --edit: #8d4bd1;
              --select: #ffad00; --mono: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
            }
            @media (prefers-color-scheme: dark) {
              :root {
                --bg: #11151b; --panel: #1a2029; --text: #e6edf3; --muted: #9aa8b8;
                --line: #303946; --accent: #58a6ff; --accent-soft: rgba(88,166,255,.16);
                --err-bg: #3c1518; --err-text: #ff9da4; --warn-bg: #3b2d0b; --warn-text: #ffd97a;
                --info-bg: #102a43; --info-text: #8ecbff; --stage: #0d1117;
                --box: rgba(88,166,255,.55); --click: #3fd3a8; --edit: #c69bff;
                --select: #ffd257;
              }
            }
            * { box-sizing: border-box; }
            html, body { margin: 0; padding: 0; background: var(--bg); color: var(--text);
              font: 14px/1.45 system-ui, -apple-system, "Segoe UI", Roboto, sans-serif; }
            .top { display: flex; flex-wrap: wrap; gap: 8px 16px; align-items: center;
              justify-content: space-between; padding: 12px 14px; background: var(--panel);
              border-bottom: 1px solid var(--line); }
            h1 { margin: 0 0 3px; font-size: 18px; }
            .summary { margin: 0; color: var(--muted); font-size: 12px; overflow-wrap: anywhere; }
            .summary b { color: var(--text); font-weight: 600; }
            .counts { display: flex; flex-wrap: wrap; gap: 6px; }
            .badge { display: inline-block; padding: 2px 8px; border-radius: 999px; font-size: 12px; font-weight: 600; }
            .badge.err { background: var(--err-bg); color: var(--err-text); }
            .badge.warn { background: var(--warn-bg); color: var(--warn-text); }
            .badge.info { background: var(--info-bg); color: var(--info-text); }
            .toolbar { display: flex; flex-wrap: wrap; gap: 8px 12px; align-items: center;
              padding: 8px 14px; background: var(--panel); border-bottom: 1px solid var(--line); }
            .toolbar input[type="search"] { flex: 1 1 240px; min-width: 150px; padding: 7px 10px;
              border-radius: 8px; border: 1px solid var(--line); background: var(--bg); color: var(--text); font: inherit; }
            .toolbar label { display: inline-flex; align-items: center; gap: 5px; color: var(--muted); font-size: 12px; }
            .match-count { color: var(--muted); font-size: 12px; white-space: nowrap; }
            .layout { display: grid; grid-template-columns: minmax(210px, 27%) minmax(260px, 1fr) minmax(280px, 34%);
              gap: 8px; padding: 8px; align-items: start; }
            .pane { background: var(--panel); border: 1px solid var(--line); border-radius: 10px; padding: 8px; }
            .tree-pane, .detail-pane { max-height: calc(100vh - 136px); overflow: auto; }
            .preview-pane { display: flex; flex-direction: column; align-items: center; max-height: calc(100vh - 136px); overflow: auto; }
            .preview-wrap { width: 100%; display: flex; justify-content: center; }
            #stage { position: relative; overflow: hidden; flex: 0 0 auto; background-color: var(--stage);
              background-image: linear-gradient(45deg, rgba(127,127,127,.08) 25%, transparent 25%),
                linear-gradient(-45deg, rgba(127,127,127,.08) 25%, transparent 25%),
                linear-gradient(45deg, transparent 75%, rgba(127,127,127,.08) 75%),
                linear-gradient(-45deg, transparent 75%, rgba(127,127,127,.08) 75%);
              background-size: 16px 16px; background-position: 0 0, 0 8px, 8px -8px, -8px 0;
              border: 1px solid var(--line); border-radius: 8px; }
            .box { position: absolute; display: block; margin: 0; padding: 0; border: 1px solid var(--box);
              background: transparent; border-radius: 2px; cursor: pointer; }
            .box.clickable { border-color: var(--click); border-width: 1.5px; }
            .box.editable { border-color: var(--edit); border-width: 1.5px; }
            .box.invisible { border-style: dashed; opacity: .55; }
            .box:hover { background: var(--accent-soft); }
            .box.dim { opacity: .15; }
            .box.selected { outline: 2px solid var(--select); outline-offset: -1px; z-index: 2147483000;
              background: rgba(255,173,0,.18); opacity: 1; }
            .hint { margin: 7px 2px 0; color: var(--muted); font-size: 11px; text-align: center; }
            .tree-row { display: flex; width: 100%; align-items: baseline; gap: 5px; text-align: left;
              padding: 4px 6px; margin: 0 0 1px; border: 0; border-radius: 5px; background: transparent;
              color: var(--text); font: 12px/1.35 var(--mono); cursor: pointer; }
            .tree-row:hover { background: var(--accent-soft); }
            .tree-row.selected { background: var(--accent-soft); box-shadow: inset 2px 0 0 var(--accent); }
            .tree-row[hidden] { display: none; }
            .tree-type { color: var(--accent); flex: 0 0 auto; }
            .tree-label { color: var(--muted); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; flex: 1 1 auto; }
            .tree-tag { flex: 0 0 auto; padding: 0 5px; border-radius: 4px; background: var(--warn-bg);
              color: var(--warn-text); font-size: 10px; }
            .tree-tag.click { background: var(--info-bg); color: var(--info-text); }
            .tree-tag.hidden { background: var(--err-bg); color: var(--err-text); }
            .detail-title { margin: 2px 2px 8px; }
            .detail-title h2 { margin: 0 0 2px; font-size: 16px; overflow-wrap: anywhere; }
            .detail-title code { display: block; color: var(--muted); font: 11px/1.4 var(--mono); overflow-wrap: anywhere; }
            .detail-section { border-top: 1px solid var(--line); padding: 8px 2px 4px; }
            .detail-section h3 { margin: 0 0 6px; font-size: 12px; text-transform: uppercase;
              letter-spacing: .04em; color: var(--muted); }
            .pair { display: grid; grid-template-columns: minmax(100px, 34%) 1fr; gap: 6px;
              padding: 3px 0; border-bottom: 1px dashed var(--line); font-size: 12px; }
            .pair:last-child { border-bottom: 0; }
            .pair-label { color: var(--muted); }
            .pair-value { font-family: var(--mono); overflow-wrap: anywhere; white-space: pre-wrap; }
            .chips { display: flex; flex-wrap: wrap; gap: 5px; }
            .chip { display: inline-block; padding: 2px 7px; border-radius: 5px; font: 11px/1.4 var(--mono);
              background: var(--accent-soft); color: var(--accent); }
            .chip.off { background: var(--bg); color: var(--muted); }
            .chip.err { background: var(--err-bg); color: var(--err-text); }
            .chip.warn { background: var(--warn-bg); color: var(--warn-text); }
            .chip.info { background: var(--info-bg); color: var(--info-text); }
            .link-btn { border: 1px solid var(--line); border-radius: 6px; background: var(--bg);
              color: var(--text); padding: 4px 8px; margin: 2px 4px 2px 0; font: 11px/1.4 var(--mono); cursor: pointer; }
            .link-btn:hover { border-color: var(--accent); color: var(--accent); }
            .xpath-row { display: flex; flex-wrap: wrap; gap: 6px; align-items: center; margin: 4px 0 2px; }
            .xpath-code { flex: 1 1 180px; padding: 4px 6px; border-radius: 5px; background: var(--bg);
              font: 11px/1.4 var(--mono); overflow-wrap: anywhere; }
            .finding-row { padding: 4px 0; border-bottom: 1px dashed var(--line); font-size: 12px; }
            .finding-row:last-child { border-bottom: 0; }
            .finding-code { font-family: var(--mono); overflow-wrap: anywhere; }
            .actions-list { margin: 0; padding: 0; list-style: none; }
            .actions-list li { padding: 2px 0; font: 11px/1.4 var(--mono); overflow-wrap: anywhere; }
            .empty { color: var(--muted); font-size: 12px; }
            .clip-helper { position: fixed; left: -9999px; top: 0; opacity: 0; }
            @media (max-width: 920px) {
              .layout { display: block; }
              .pane { margin-bottom: 8px; max-height: none; }
              .tree-pane { max-height: 34vh; }
              .detail-pane { max-height: none; }
            }
            """;

    private static final String HTML_JS = """
            (() => {
              "use strict";
              const data = JSON.parse(document.getElementById("ui-data").textContent);
              const nodes = [];
              const byIndex = new Map();
              function flatten(node, parent) {
                node.__parent = parent;
                nodes.push(node);
                byIndex.set(node.index, node);
                for (const child of node.children) flatten(child, node);
              }
              flatten(data.root, null);
              const findingsByNode = new Map();
              for (const finding of data.findings) {
                if (!findingsByNode.has(finding.nodeIndex)) findingsByNode.set(finding.nodeIndex, []);
                findingsByNode.get(finding.nodeIndex).push(finding);
              }
              const density = data.screen.density > 0 ? data.screen.density : 1;
              const screenW = data.screen.width > 0 ? data.screen.width : 1;
              const screenH = data.screen.height > 0 ? data.screen.height : 1;
              const stage = document.getElementById("stage");
              const detail = document.getElementById("detail");
              const tree = document.getElementById("tree");
              const search = document.getElementById("search");
              const showInvisible = document.getElementById("show-invisible");
              const clickableOnly = document.getElementById("clickable-only");
              const matchCount = document.getElementById("match-count");
              const boxes = new Map();
              const rows = new Map();
              let selectedIndex = data.root.index;

              function el(tag, className, text) {
                const node = document.createElement(tag);
                if (className) node.className = className;
                if (text !== undefined && text !== null) node.textContent = String(text);
                return node;
              }
              function shortClass(name) {
                const value = String(name || "");
                let out = value;
                const dot = out.lastIndexOf(".");
                if (dot >= 0) out = out.slice(dot + 1);
                const dollar = out.lastIndexOf("$");
                if (dollar >= 0) out = out.slice(dollar + 1);
                return out || "node";
              }
              function shortId(id) {
                const value = String(id || "");
                const slash = value.lastIndexOf("/");
                return slash >= 0 ? value.slice(slash + 1) : value;
              }
              function preview(value, max) {
                if (!value) return "";
                let text = String(value).split("\\r").join(" ").split("\\n").join(" ").split("\\t").join(" ");
                if (text.length > max) text = text.slice(0, Math.max(0, max - 1)) + "…";
                return text;
              }
              function labelOf(node) {
                if (node.contentDescription) return preview(node.contentDescription, 64);
                if (node.text) return preview(node.text, 64);
                if (node.hintText) return preview(node.hintText, 64);
                const id = shortId(node.resourceId);
                return id || shortClass(node.className);
              }
              function dp(px) { return Math.round(px / density); }
              function boundsText(b) {
                return b.left + ", " + b.top + " → " + b.right + ", " + b.bottom;
              }
              function addPair(parent, label, value) {
                if (value === null || value === undefined || value === "") return;
                const row = el("div", "pair");
                row.appendChild(el("span", "pair-label", label));
                row.appendChild(el("span", "pair-value", value));
                parent.appendChild(row);
              }
              function section(title) {
                const sec = el("section", "detail-section");
                sec.appendChild(el("h3", "", title));
                detail.appendChild(sec);
                return sec;
              }
              function xmlName(value) {
                if (!value) return "node";
                let out = "";
                for (let i = 0; i < value.length; i++) {
                  const c = value.charAt(i);
                  const code = value.charCodeAt(i);
                  const letter = (code >= 65 && code <= 90) || (code >= 97 && code <= 122) || code >= 128;
                  const digit = code >= 48 && code <= 57;
                  let ok = letter || digit || c === "." || c === "_" || c === "-";
                  if (i === 0 && !(letter || c === "_")) ok = false;
                  out += ok ? c : "_";
                }
                return out || "node";
              }
              function structuralXPath(node) {
                const parts = [];
                let current = node;
                while (current) {
                  const test = xmlName(shortClass(current.className));
                  let position = 1;
                  const parent = current.__parent;
                  if (parent) {
                    position = 0;
                    for (const sibling of parent.children) {
                      if (xmlName(shortClass(sibling.className)) === test) position++;
                      if (sibling.index === current.index) break;
                    }
                    if (position < 1) position = 1;
                  }
                  parts.unshift(test + "[" + position + "]");
                  current = parent;
                }
                return "/" + parts.join("/");
              }
              function haystack(node) {
                return [node.className, node.resourceId, node.text, node.contentDescription, node.hintText,
                  node.paneTitle, node.tooltipText, node.stateDescription, node.packageName,
                  node.uniqueId, node.containerTitle, node.supplementalDescription].join(" ").toLowerCase();
              }
              function nodeMatches(node) {
                if (clickableOnly.checked && !(node.clickable || node.longClickable)) return false;
                if (!showInvisible.checked && !node.visibleToUser) return false;
                const q = search.value.trim().toLowerCase();
                if (!q) return true;
                if (q.charAt(0) === "#") {
                  let digits = q.length > 1;
                  for (let i = 1; i < q.length; i++) {
                    const c = q.charCodeAt(i);
                    if (c < 48 || c > 57) { digits = false; break; }
                  }
                  if (digits) return node.index === Number(q.slice(1));
                }
                return haystack(node).includes(q);
              }
              function buildTree() {
                for (const node of nodes) {
                  const btn = el("button", "tree-row");
                  btn.type = "button";
                  btn.style.paddingLeft = (8 + node.depth * 14) + "px";
                  btn.appendChild(el("span", "tree-type", shortClass(node.className)));
                  const label = labelOf(node);
                  if (label) btn.appendChild(el("span", "tree-label", label));
                  const id = shortId(node.resourceId);
                  if (id) btn.appendChild(el("span", "tree-tag", "#" + id));
                  if (!node.visibleToUser) btn.appendChild(el("span", "tree-tag hidden", "hidden"));
                  if (node.clickable || node.longClickable) btn.appendChild(el("span", "tree-tag click", "click"));
                  btn.addEventListener("click", () => select(node.index));
                  tree.appendChild(btn);
                  rows.set(node.index, btn);
                }
              }
              function buildBoxes() {
                for (const node of nodes) {
                  const b = node.bounds;
                  if (!b || b.right <= b.left || b.bottom <= b.top) continue;
                  const box = el("button", "box");
                  box.type = "button";
                  box.title = shortClass(node.className) + " · " + labelOf(node);
                  box.style.left = (b.left / screenW * 100) + "%";
                  box.style.top = (b.top / screenH * 100) + "%";
                  box.style.width = (b.width / screenW * 100) + "%";
                  box.style.height = (b.height / screenH * 100) + "%";
                  if (!node.visibleToUser) box.classList.add("invisible");
                  if (node.clickable || node.longClickable) box.classList.add("clickable");
                  if (node.editable) box.classList.add("editable");
                  if (node.contentDescription || node.text) box.setAttribute("aria-label", labelOf(node));
                  box.addEventListener("click", (event) => {
                    event.stopPropagation();
                    select(node.index);
                  });
                  stage.appendChild(box);
                  boxes.set(node.index, box);
                }
              }
              function applyFilter() {
                let matches = 0;
                for (const node of nodes) {
                  const match = nodeMatches(node);
                  if (match) matches++;
                  const row = rows.get(node.index);
                  if (row) row.hidden = !match;
                  const box = boxes.get(node.index);
                  if (box) {
                    box.classList.toggle("dim", !match);
                    if (!node.visibleToUser && !showInvisible.checked) {
                      box.hidden = true;
                    } else {
                      box.hidden = false;
                    }
                  }
                }
                matchCount.textContent = matches + " / " + nodes.length + " nodes";
                const selectedRow = rows.get(selectedIndex);
                if (selectedRow && !selectedRow.hidden) selectedRow.scrollIntoView({ block: "nearest" });
              }
              function copyText(text, button) {
                const done = () => {
                  const old = button.textContent;
                  button.textContent = "Copied";
                  window.setTimeout(() => { button.textContent = old; }, 1200);
                };
                const fallback = () => {
                  const area = el("textarea", "clip-helper");
                  area.value = text;
                  area.setAttribute("readonly", "");
                  document.body.appendChild(area);
                  area.select();
                  try { document.execCommand("copy"); } catch (err) { /* ignore */ }
                  document.body.removeChild(area);
                  done();
                };
                try {
                  if (navigator.clipboard && navigator.clipboard.writeText) {
                    navigator.clipboard.writeText(text).then(done, fallback);
                  } else {
                    fallback();
                  }
                } catch (err) {
                  fallback();
                }
              }
              function renderDetail(node) {
                detail.replaceChildren();
                const title = el("div", "detail-title");
                title.appendChild(el("h2", "", shortClass(node.className) + " · #" + node.index));
                title.appendChild(el("code", "", node.className || "(empty class)"));
                detail.appendChild(title);

                const xpath = structuralXPath(node);
                const loc = section("Locator");
                const xpathRow = el("div", "xpath-row");
                xpathRow.appendChild(el("span", "xpath-code", xpath));
                const copyButton = el("button", "link-btn", "Copy XPath");
                copyButton.type = "button";
                copyButton.addEventListener("click", () => copyText(xpath, copyButton));
                xpathRow.appendChild(copyButton);
                loc.appendChild(xpathRow);
                const nav = el("div");
                if (node.__parent) {
                  const parentBtn = el("button", "link-btn", "Parent #" + node.parentIndex);
                  parentBtn.type = "button";
                  parentBtn.addEventListener("click", () => select(node.parentIndex));
                  nav.appendChild(parentBtn);
                }
                nav.appendChild(el("span", "empty", "depth " + node.depth + " · sibling " + node.siblingIndex));
                loc.appendChild(nav);

                const identity = section("Identity");
                addPair(identity, "Package", node.packageName);
                addPair(identity, "Resource id", node.resourceId);
                addPair(identity, "Text", node.text);
                addPair(identity, "Description", node.contentDescription);
                addPair(identity, "Hint", node.hintText);
                addPair(identity, "Pane title", node.paneTitle);
                addPair(identity, "Tooltip", node.tooltipText);
                addPair(identity, "State description", node.stateDescription);
                addPair(identity, "Error", node.error);
                addPair(identity, "Unique id", node.uniqueId);
                addPair(identity, "Container title", node.containerTitle);
                addPair(identity, "Supplemental description", node.supplementalDescription);

                const bounds = section("Bounds");
                addPair(bounds, "Screen px", boundsText(node.bounds));
                addPair(bounds, "Size px", node.bounds.width + " × " + node.bounds.height);
                addPair(bounds, "Size dp", dp(node.bounds.width) + " × " + dp(node.bounds.height));
                if (node.boundsInParent) {
                  addPair(bounds, "In parent px", boundsText(node.boundsInParent) + " · " +
                    dp(node.boundsInParent.width) + " × " + dp(node.boundsInParent.height) + " dp");
                }
                if (node.boundsInWindow) addPair(bounds, "In window px", boundsText(node.boundsInWindow));

                const states = section("States");
                const chips = el("div", "chips");
                const stateNames = ["clickable", "longClickable", "checkable", "checked", "selected",
                  "scrollable", "password", "editable", "multiLine", "heading", "dismissable",
                  "focusable", "focused", "accessibilityFocused", "contextClickable", "canOpenPopup",
                  "showingHintText", "screenReaderFocusable", "textSelectable", "textEntryKey",
                  "accessibilityDataSensitive", "granularScrollingSupported",
                  "requestInitialAccessibilityFocus", "fieldRequired"];
                for (const name of stateNames) {
                  if (node[name] === true) chips.appendChild(el("span", "chip", name));
                }
                if (!node.enabled) chips.appendChild(el("span", "chip off", "enabled=false"));
                if (!node.visibleToUser) chips.appendChild(el("span", "chip off", "visibleToUser=false"));
                if (!node.importantForAccessibility) chips.appendChild(el("span", "chip off", "important=false"));
                if (!chips.childNodes.length) chips.appendChild(el("span", "empty", "No active state flags"));
                states.appendChild(chips);

                const actions = section("Actions (" + node.actions.length + ")");
                if (!node.actions.length) {
                  actions.appendChild(el("p", "empty", "No actions reported"));
                } else {
                  const list = el("ul", "actions-list");
                  for (const action of node.actions) {
                    let line = action.name + " · " + action.id + " (" + action.hexId + ")";
                    if (action.label) line += " · " + action.label;
                    if (action.description) line += " · " + action.description;
                    list.appendChild(el("li", "", line));
                  }
                  actions.appendChild(list);
                }

                const findings = findingsByNode.get(node.index) || [];
                const issueSection = section("Findings (" + findings.length + ")");
                if (!findings.length) {
                  issueSection.appendChild(el("p", "empty", "No findings on this node"));
                } else {
                  for (const finding of findings) {
                    const row = el("div", "finding-row");
                    const sev = String(finding.severity || "INFO").toLowerCase();
                    row.appendChild(el("span", "chip " + sev, finding.severity));
                    row.appendChild(document.createTextNode(" "));
                    let details = finding.code;
                    if (finding.value1 !== 0 || finding.value2 !== 0) {
                      details += " (" + finding.value1 + ", " + finding.value2 + ")";
                    }
                    row.appendChild(el("span", "finding-code", details));
                    issueSection.appendChild(row);
                  }
                }

                const children = section("Children (" + node.children.length + ")");
                if (!node.children.length) {
                  children.appendChild(el("p", "empty", "Leaf node"));
                } else {
                  for (const child of node.children) {
                    const btn = el("button", "link-btn", "#" + child.index + " " + shortClass(child.className));
                    btn.type = "button";
                    btn.addEventListener("click", () => select(child.index));
                    children.appendChild(btn);
                  }
                }

                const meta = section("Metadata");
                addPair(meta, "Window id", node.windowId);
                addPair(meta, "Drawing order", node.drawingOrder);
                addPair(meta, "Declared children", node.declaredChildCount);
                addPair(meta, "Input type", node.inputType);
                addPair(meta, "Live region", node.liveRegion);
                addPair(meta, "Movement granularities", node.movementGranularities);
                addPair(meta, "Extras", node.extras);
                addPair(meta, "Range", node.rangeInfo);
                addPair(meta, "Collection", node.collectionInfo);
                addPair(meta, "Collection item", node.collectionItemInfo);
                addPair(meta, "Captured at", new Date(data.capturedAtMillis).toLocaleString());
                addPair(meta, "Capture duration", data.captureDurationMs + " ms");
                if (data.truncated) {
                  addPair(meta, "Snapshot truncated", "Skipped children: " + data.skippedChildren);
                }
              }
              function select(index) {
                const node = byIndex.get(index);
                if (!node) return;
                selectedIndex = index;
                for (const [nodeIndex, row] of rows) {
                  row.classList.toggle("selected", nodeIndex === selectedIndex);
                }
                for (const [nodeIndex, box] of boxes) {
                  box.classList.toggle("selected", nodeIndex === selectedIndex);
                }
                const selectedRow = rows.get(index);
                if (selectedRow && !selectedRow.hidden) selectedRow.scrollIntoView({ block: "nearest" });
                renderDetail(node);
              }
              function fitStage() {
                const wrap = stage.parentElement;
                const availableWidth = Math.max(160, wrap.clientWidth - 4);
                let width = availableWidth;
                if (window.innerWidth > 920) {
                  const availableHeight = Math.max(220, window.innerHeight - 250);
                  width = Math.min(availableWidth, availableHeight * screenW / screenH);
                }
                stage.style.width = Math.round(width) + "px";
                stage.style.height = Math.round(width * screenH / screenW) + "px";
              }
              buildTree();
              buildBoxes();
              search.addEventListener("input", applyFilter);
              showInvisible.addEventListener("change", applyFilter);
              clickableOnly.addEventListener("change", applyFilter);
              window.addEventListener("resize", fitStage);
              fitStage();
              applyFilter();
              select(data.root.index);
            })();
            """;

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

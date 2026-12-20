package io.github.ratul.topactivity.analysis;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure analysis engine for UI snapshots.
 */
public final class UiAnalysisEngine {

    private static final int MIN_TOUCH_TARGET_DP = 48;
    private static final int DEEP_NESTING_LIMIT = 24;

    private UiAnalysisEngine() {
    }

    public static UiAnalysis analyze(UiSnapshot snapshot) {
        List<UiNode> nodes = snapshot.nodes();
        int count = nodes.size();
        boolean[] labeled = new boolean[count];
        for (int i = count - 1; i >= 0; i--) {
            UiNode node = nodes.get(i);
            boolean hasLabel = node.hasOwnLabel();
            if (!hasLabel) {
                for (UiNode child : node.children) {
                    if (labeled[child.index]) {
                        hasLabel = true;
                        break;
                    }
                }
            }
            labeled[i] = hasLabel;
        }

        List<UiFinding> findings = new ArrayList<>();
        Map<String, Integer> visibleIdCounts = new LinkedHashMap<>();
        Map<String, Integer> visibleIdFirstIndex = new LinkedHashMap<>();
        int visibleNodes = 0;
        int clickableNodes = 0;
        int focusableNodes = 0;
        int textNodes = 0;
        int leafNodes = 0;
        int maxChildren = 0;
        int maxDepthNode = 0;
        float minTargetPx = MIN_TOUCH_TARGET_DP * snapshot.density;

        for (UiNode node : nodes) {
            if (node.children.size() > maxChildren) maxChildren = node.children.size();
            if (node.depth >= snapshot.maxDepth() && node.index >= maxDepthNode) {
                maxDepthNode = node.index;
            }
            // The accessibility "visible to user" flag reads false while the
            // inspection overlay covers the screen, so count by screen bounds.
            if (node.bounds.isEmpty()) {
                if (node.visibleToUser) {
                    findings.add(new UiFinding(UiFinding.Type.ZERO_SIZE_VISIBLE,
                            UiFinding.Severity.WARNING, node.index, 0, 0));
                }
                continue;
            }
            visibleNodes++;
            if (!node.hasChildren()) leafNodes++;
            if (node.clickable) clickableNodes++;
            if (node.focusable) focusableNodes++;
            if (!UiText.isBlank(node.text)) textNodes++;

            if (!UiText.isBlank(node.resourceId)) {
                Integer idCount = visibleIdCounts.get(node.resourceId);
                if (idCount == null) {
                    visibleIdCounts.put(node.resourceId, 1);
                    visibleIdFirstIndex.put(node.resourceId, node.index);
                } else {
                    visibleIdCounts.put(node.resourceId, idCount + 1);
                }
            }
            UiBounds bounds = node.bounds;
            int widthPx = bounds.width();
            int heightPx = bounds.height();
            if (snapshot.screenWidth > 0 && snapshot.screenHeight > 0
                    && !bounds.intersects(snapshot.screenWidth, snapshot.screenHeight)) {
                findings.add(new UiFinding(UiFinding.Type.OFFSCREEN_VISIBLE,
                        UiFinding.Severity.WARNING, node.index, 0, 0));
            }
            if (node.clickable || node.longClickable) {
                if (widthPx < minTargetPx || heightPx < minTargetPx) {
                    int widthDp = Math.round(widthPx / snapshot.density);
                    int heightDp = Math.round(heightPx / snapshot.density);
                    findings.add(new UiFinding(UiFinding.Type.SMALL_TOUCH_TARGET,
                            UiFinding.Severity.WARNING, node.index, widthDp, heightDp));
                }
            }
            if (node.clickable && !labeled[node.index]) {
                findings.add(new UiFinding(UiFinding.Type.UNLABELED_CLICKABLE,
                        UiFinding.Severity.WARNING, node.index, 0, 0));
            }
            if (node.clickable && !node.enabled) {
                findings.add(new UiFinding(UiFinding.Type.DISABLED_CLICKABLE,
                        UiFinding.Severity.INFO, node.index, 0, 0));
            }
            if (node.password) {
                findings.add(new UiFinding(UiFinding.Type.PASSWORD_FIELD,
                        UiFinding.Severity.INFO, node.index, 0, 0));
            }
            if (isImageLike(node) && !node.isLabeledInSubtree()) {
                findings.add(new UiFinding(UiFinding.Type.IMAGE_WITHOUT_LABEL,
                        UiFinding.Severity.WARNING, node.index, 0, 0));
            }
            if (node.editable && UiText.isBlank(node.hintText) && UiText.isBlank(node.text)) {
                findings.add(new UiFinding(UiFinding.Type.EMPTY_EDITABLE,
                        UiFinding.Severity.INFO, node.index, 0, 0));
            }
        }

        for (Map.Entry<String, Integer> entry : visibleIdCounts.entrySet()) {
            if (entry.getValue() > 1) {
                Integer first = visibleIdFirstIndex.get(entry.getKey());
                findings.add(new UiFinding(UiFinding.Type.DUPLICATE_ID,
                        UiFinding.Severity.WARNING, first == null ? 0 : first, entry.getValue(), 0));
            }
        }

        if (snapshot.maxDepth() > DEEP_NESTING_LIMIT) {
            findings.add(new UiFinding(UiFinding.Type.DEEP_NESTING,
                    UiFinding.Severity.INFO, maxDepthNode, snapshot.maxDepth(), 0));
        }
        if (snapshot.truncated) {
            findings.add(new UiFinding(UiFinding.Type.TRUNCATED_SNAPSHOT,
                    UiFinding.Severity.WARNING, snapshot.root.index,
                    snapshot.nodeCount(), snapshot.skippedChildren));
        }

        Collections.sort(findings, new Comparator<UiFinding>() {
            @Override
            public int compare(UiFinding a, UiFinding b) {
                int sev = Integer.compare(a.severity.ordinal(), b.severity.ordinal());
                if (sev != 0) return sev;
                int node = Integer.compare(a.nodeIndex, b.nodeIndex);
                if (node != 0) return node;
                return Integer.compare(a.type.ordinal(), b.type.ordinal());
            }
        });

        int errors = 0;
        int warnings = 0;
        int infos = 0;
        for (UiFinding finding : findings) {
            switch (finding.severity) {
                case ERROR: errors++; break;
                case WARNING: warnings++; break;
                default: infos++; break;
            }
        }
        UiMetrics metrics = new UiMetrics(count, visibleNodes, clickableNodes, focusableNodes,
                textNodes, leafNodes, snapshot.maxDepth(), maxChildren, errors, warnings, infos);
        return new UiAnalysis(metrics, findings);
    }

    private static boolean isImageLike(UiNode node) {
        String className = node.className.toLowerCase(Locale.ROOT);
        return className.contains("imageview") || className.contains("imagebutton");
    }
}

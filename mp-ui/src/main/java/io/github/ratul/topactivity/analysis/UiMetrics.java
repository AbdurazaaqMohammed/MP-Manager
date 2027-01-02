package io.github.ratul.topactivity.analysis;

/**
 * Aggregate counters for one UI snapshot.
 */
public final class UiMetrics {

    public final int totalNodes;
    public final int visibleNodes;
    public final int clickableNodes;
    public final int focusableNodes;
    public final int textNodes;
    public final int leafNodes;
    public final int maxDepth;
    public final int maxChildren;
    public final int errorCount;
    public final int warningCount;
    public final int infoCount;

    public UiMetrics(int totalNodes, int visibleNodes, int clickableNodes, int focusableNodes,
                     int textNodes, int leafNodes, int maxDepth, int maxChildren,
                     int errorCount, int warningCount, int infoCount) {
        this.totalNodes = totalNodes;
        this.visibleNodes = visibleNodes;
        this.clickableNodes = clickableNodes;
        this.focusableNodes = focusableNodes;
        this.textNodes = textNodes;
        this.leafNodes = leafNodes;
        this.maxDepth = maxDepth;
        this.maxChildren = maxChildren;
        this.errorCount = errorCount;
        this.warningCount = warningCount;
        this.infoCount = infoCount;
    }

    public int issueCount() {
        return errorCount + warningCount + infoCount;
    }
}

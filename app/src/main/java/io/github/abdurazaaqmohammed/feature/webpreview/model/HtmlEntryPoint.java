package io.github.abdurazaaqmohammed.feature.webpreview.model;

/** Represents a discovered HTML/HTM entry point inside a web project. */
public final class HtmlEntryPoint {
    public String relativePath;
    public String displayName;
    public int priorityScore;
    public boolean isIndex;

    public HtmlEntryPoint() {}

    public HtmlEntryPoint(String relativePath, String displayName, int priorityScore, boolean isIndex) {
        this.relativePath = relativePath;
        this.displayName = displayName;
        this.priorityScore = priorityScore;
        this.isIndex = isIndex;
    }
}

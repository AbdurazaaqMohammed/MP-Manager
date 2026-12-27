package io.github.abdurazaaqmohammed.domain.viewer.image;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Result of converting an SVG document into Android vector XML. */
public final class SvgVectorInfo {
    private final String vectorXml;
    private final float widthDp;
    private final float heightDp;
    private final int pathCount;
    private final List<String> warnings;

    public SvgVectorInfo(String vectorXml, float widthDp, float heightDp,
                         int pathCount, List<String> warnings) {
        this.vectorXml = vectorXml;
        this.widthDp = widthDp;
        this.heightDp = heightDp;
        this.pathCount = pathCount;
        this.warnings = warnings == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(warnings));
    }

    public String vectorXml() {
        return vectorXml;
    }

    public float widthDp() {
        return widthDp;
    }

    public float heightDp() {
        return heightDp;
    }

    public int pathCount() {
        return pathCount;
    }

    public List<String> warnings() {
        return warnings;
    }

    public boolean hasPaths() {
        return pathCount > 0;
    }
}

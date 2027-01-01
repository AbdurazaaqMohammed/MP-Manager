package io.github.abdurazaaqmohammed.domain.files;

public final class PathNameRules {

    public static final PathNameRules defaultInstance = new PathNameRules();

    private PathNameRules() {}

    public String baseName(String pathOrCmd) {
        if (pathOrCmd == null) return "";
        int idx = pathOrCmd.lastIndexOf('/');
        return idx >= 0 ? pathOrCmd.substring(idx + 1) : pathOrCmd;
    }

    public String absoluteOperand(String rawPath) {
        return rawPath.startsWith("/") ? rawPath : "/" + rawPath;
    }
}

package io.github.abdurazaaqmohammed.domain.files;

public final class OriginPathRules {

    public static final OriginPathRules defaultInstance = new OriginPathRules();

    private OriginPathRules() {
    }

    public String normalizeOriginPath(String path) {
        if (path == null || path.isEmpty()) return null;
        String p = path.startsWith("/saf:") ? path.substring(1) : path;
        while (p.length() > 1 && p.endsWith("/")) {
            p = p.substring(0, p.length() - 1);
        }
        return p;
    }
}

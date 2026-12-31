package io.github.abdurazaaqmohammed.domain.apk.endpoints;

import java.util.Locale;

/** Kind of network string extracted from an APK. */
public enum EndpointCategory {
    URL("url"),
    ENDPOINT("endpoint");

    private final String apiName;

    EndpointCategory(String apiName) {
        this.apiName = apiName;
    }

    /** Stable lower-case value used by MCP filters and JSON output. */
    public String apiName() {
        return apiName;
    }

    public static EndpointCategory fromApiName(String value) {
        if (value == null) return null;
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty() || "all".equals(normalized)) return null;
        if ("url".equals(normalized) || "urls".equals(normalized)) return URL;
        if ("endpoint".equals(normalized) || "endpoints".equals(normalized)) return ENDPOINT;
        throw new IllegalArgumentException("Unknown endpoint category: " + value);
    }
}

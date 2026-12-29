package io.github.abdurazaaqmohammed.domain.perf2;

import java.util.Locale;

public final class StringNormRules {

    public static final StringNormRules defaultInstance = new StringNormRules();

    private StringNormRules() {
    }

    public String normalize(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim().toLowerCase(Locale.ROOT);
        return trimmed.isEmpty() ? null : trimmed;
    }
}

package io.github.abdurazaaqmohammed.domain.settings;

import java.util.Locale;

public final class LocaleTagRules {

    public static final LocaleTagRules defaultInstance = new LocaleTagRules();

    private LocaleTagRules() {
    }

    public int matchLocaleTagIndex(String[] langTags, String current) {
        if (current == null || current.trim().isEmpty()) return 0;
        String first = current.split(",", -1)[0].trim().replace('_', '-');
        if (first.isEmpty()) return 0;
        String lower = first.toLowerCase(Locale.US);
        if (lower.startsWith("zh-hans") || "zh-cn".equals(lower) || "zh-sg".equals(lower)) {
            first = "zh-CN";
        } else if ("in".equals(lower) || lower.startsWith("in-")) {
            first = "id";
        }
        for (int i = 1; i < langTags.length; i++) {
            if (langTags[i].equalsIgnoreCase(first)) return i;
        }
        String primary = first.split("-", -1)[0];
        if ("in".equalsIgnoreCase(primary)) primary = "id";
        for (int i = 1; i < langTags.length; i++) {
            if (langTags[i].equalsIgnoreCase(primary)) return i;
        }
        return 0;
    }
}

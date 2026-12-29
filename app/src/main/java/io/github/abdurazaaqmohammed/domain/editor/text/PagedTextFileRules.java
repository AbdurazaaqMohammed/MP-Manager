package io.github.abdurazaaqmohammed.domain.editor.text;

public final class PagedTextFileRules {
    public static final PagedTextFileRules defaultInstance = new PagedTextFileRules();

    private PagedTextFileRules() {}

    public int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value);
        } catch (Exception e) {
            return fallback;
        }
    }

    public long parseLong(String value, long fallback) {
        try {
            return Long.parseLong(value);
        } catch (Exception e) {
            return fallback;
        }
    }
}
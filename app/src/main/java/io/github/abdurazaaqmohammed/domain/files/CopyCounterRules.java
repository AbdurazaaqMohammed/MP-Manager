package io.github.abdurazaaqmohammed.domain.files;

public final class CopyCounterRules {

    public static final CopyCounterRules defaultInstance = new CopyCounterRules();

    private CopyCounterRules() {
    }

    public long counter(String line, String key) {
        for (String part : line.split("\\s+")) {
            if (part.startsWith(key)) {
                try {
                    return Long.parseLong(part.substring(key.length()));
                } catch (NumberFormatException ignored) {
                    return -1L;
                }
            }
        }
        return -1L;
    }
}

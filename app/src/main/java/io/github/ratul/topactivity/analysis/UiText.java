package io.github.ratul.topactivity.analysis;

/**
 * Text cleanup and display helpers for UI snapshots.
 */
public final class UiText {

    private UiText() {
    }

    public static String sanitize(CharSequence value, int maxChars) {
        if (value == null) return "";
        String input = value.toString();
        int limit = Math.max(1, maxChars);
        boolean willTruncate = input.length() > limit;
        int contentLimit = willTruncate ? limit - 1 : limit;
        StringBuilder out = new StringBuilder(Math.min(input.length(), limit + 1));
        int i = 0;
        while (i < input.length() && out.length() < contentLimit) {
            char c = input.charAt(i);
            if (Character.isHighSurrogate(c)) {
                if (i + 1 < input.length() && Character.isLowSurrogate(input.charAt(i + 1))) {
                    if (out.length() + 2 > contentLimit) break;
                    out.append(c).append(input.charAt(i + 1));
                    i += 2;
                    continue;
                }
                out.append('\uFFFD');
                i++;
                continue;
            }
            if (Character.isLowSurrogate(c)) {
                out.append('\uFFFD');
                i++;
                continue;
            }
            if (c == '\n' || c == '\t' || c == '\r') {
                out.append(c);
            } else if (c < 0x20 || c == 0x7F) {
                out.append('\uFFFD');
            } else {
                out.append(c);
            }
            i++;
        }
        if (i < input.length()) {
            out.append('\u2026');
        }
        return out.toString();
    }

    public static String sanitize(CharSequence value) {
        return sanitize(value, 8192);
    }

    public static String shortClassName(String className) {
        if (className == null || className.isEmpty()) return "";
        String name = className;
        int dot = name.lastIndexOf('.');
        if (dot >= 0 && dot + 1 < name.length()) name = name.substring(dot + 1);
        int dollar = name.lastIndexOf('$');
        if (dollar >= 0 && dollar + 1 < name.length()) name = name.substring(dollar + 1);
        return name;
    }

    public static String shortResourceId(String resourceId) {
        if (resourceId == null || resourceId.isEmpty()) return "";
        int slash = resourceId.lastIndexOf('/');
        if (slash >= 0 && slash + 1 < resourceId.length()) return resourceId.substring(slash + 1);
        return resourceId;
    }

    public static String preview(String value, int maxChars) {
        if (value == null) return "";
        String singleLine = value.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ');
        if (singleLine.length() <= maxChars) return singleLine;
        if (maxChars <= 0) return "";
        if (maxChars == 1) return "\u2026";
        int end = maxChars - 1;
        if (Character.isHighSurrogate(singleLine.charAt(end - 1))
                && Character.isLowSurrogate(singleLine.charAt(end))) {
            end--;
        }
        return singleLine.substring(0, end) + "\u2026";
    }

    public static boolean isBlank(CharSequence value) {
        if (value == null) return true;
        for (int i = 0; i < value.length(); i++) {
            if (!Character.isWhitespace(value.charAt(i))) return false;
        }
        return true;
    }
}

package io.github.abdurazaaqmohammed.ui.editor.dex.views;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Java extraction and capability gating for the floating editor toolbar's {@code >>} jump action.
 */
public final class TextActionGoToHelper {

    /** Scope of semantic jump / trace actions supported by the hosting editor. */
    public enum GoToCapability {
        NONE,
        LABELS_ONLY,
        FULL_DEX
    }

    public static final int MAX_DESCRIPTOR_SCAN = 512;

    private static final Pattern TYPE_DESCRIPTOR =
            Pattern.compile("(L(?:[^;L]|L(?!\\w*/))+(?:/[^;L]|L(?!\\w*/))*;)");
    private static final Pattern INVOKE_SIGNATURE =
            Pattern.compile(";->([^:()]+):|;->([^()]+)\\(([^)]*)\\)");
    private static final Pattern LABEL_DECLARATION = Pattern.compile("(:[a-zA-Z_0-9]+)");
    private static final Pattern GETTER_OR_SETTER = Pattern.compile("^[is]?[gp]et(-\\w+)?\\s.*");
    private static final Pattern INVOKE_LINE = Pattern.compile("^\\s*L[^;]+;->\\w+:");

    private TextActionGoToHelper() {
    }

    /**
     * Resolves the jump / trace target for the active cursor or selection according to {@code capability}.
     * Returns {@code "NotAvailable"} when the host does not support semantic jumps or nothing matches.
     */
    public static String resolveGoToTarget(GoToCapability capability, String lineText,
                                           int column, String selectedText) {
        if (capability == null || capability == GoToCapability.NONE) {
            return "NotAvailable";
        }
        if (capability == GoToCapability.LABELS_ONLY) {
            if (lineText == null || lineText.isEmpty() || lineText.length() > MAX_DESCRIPTOR_SCAN) {
                return "NotAvailable";
            }
            int pos = column != 1 ? Math.max(0, column - 1) : column;
            return extractSmaliLabel(lineText, pos);
        }

        String extracted = "NotAvailable";
        if (lineText != null && lineText.length() <= MAX_DESCRIPTOR_SCAN) {
            extracted = extractSmaliDescriptorOrMember(lineText, column);
            if ("NotAvailable".equals(extracted)) {
                extracted = extractSmaliLabel(lineText, column != 1 ? Math.max(0, column - 1) : column);
            }
            if ("NotAvailable".equals(extracted)) {
                extracted = extractStringLiteral(lineText, column);
            }
        }
        if ("NotAvailable".equals(extracted) && selectedText != null) {
            String trimmedSel = selectedText.trim();
            if (trimmedSel.startsWith("\"") && trimmedSel.endsWith("\"") && trimmedSel.length() >= 2) {
                extracted = trimmedSel;
            } else if (!trimmedSel.isEmpty() && !trimmedSel.contains("\n") && trimmedSel.length() <= 200) {
                extracted = "\"" + trimmedSel + "\"";
            }
        }
        return extracted;
    }

    public static String extractSmaliDescriptorOrMember(String text, int position) {
        if (text == null || text.length() > MAX_DESCRIPTOR_SCAN) return "NotAvailable";
        Matcher matcher = TYPE_DESCRIPTOR.matcher(text);
        while (matcher.find()) {
            if (matcher.start() <= position && position < matcher.end()) {
                return matcher.group();
            }
        }

        Matcher matcher2 = INVOKE_SIGNATURE.matcher(text);
        if (matcher2.find()) {
            if ((matcher2.start(1) == -1 || matcher2.start(1) - 2 > position || position >= matcher2.end(1))
                    && (matcher2.start(2) == -1 || matcher2.start(2) - 2 > position || position >= matcher2.end(2))) {
                return (matcher2.start(3) == -1 || text.charAt(matcher2.start(3) - 1) == '('
                        || text.charAt(matcher2.start(3) - 1) == ':' || position != matcher2.start(3) - 1)
                        ? "NotAvailable"
                        : matcher2.group(3);
            }
            int lastSpaceIndex = text.lastIndexOf(32, Math.max(matcher2.start(1), matcher2.start(2)) - 2);
            return lastSpaceIndex != -1 ? text.substring(lastSpaceIndex + 1) : "NotAvailable";
        }
        return "NotAvailable";
    }

    public static String extractStringLiteral(String lineText, int position) {
        if (lineText == null || lineText.isEmpty() || lineText.length() > MAX_DESCRIPTOR_SCAN
                || position < 0 || position > lineText.length()) {
            return "NotAvailable";
        }
        int quote1 = -1;
        for (int i = 0; i < lineText.length(); i++) {
            char c = lineText.charAt(i);
            if (c == '\\' && i + 1 < lineText.length()) {
                i++;
                continue;
            }
            if (c == '"') {
                if (quote1 == -1) {
                    quote1 = i;
                } else {
                    if (position >= quote1 && position <= i + 1) {
                        return lineText.substring(quote1, i + 1);
                    }
                    quote1 = -1;
                }
            }
        }
        return "NotAvailable";
    }

    public static String extractSmaliLabel(String text, int position) {
        if (text == null || text.isEmpty() || text.length() > MAX_DESCRIPTOR_SCAN
                || position < 0 || position >= text.length()) {
            return "NotAvailable";
        }

        int lineStart = position;
        while (lineStart > 0 && text.charAt(lineStart - 1) != '\n') lineStart--;
        int lineEnd = position;
        while (lineEnd < text.length() && text.charAt(lineEnd) != '\n') lineEnd++;
        String currentLine = text.substring(lineStart, lineEnd).trim();

        if (currentLine.startsWith(".field")
                || GETTER_OR_SETTER.matcher(currentLine).matches()
                || INVOKE_LINE.matcher(currentLine).matches()) {
            return "NotAvailable";
        }

        Matcher matcher = LABEL_DECLARATION.matcher(text);
        while (matcher.find()) {
            int start = matcher.start();
            int end = matcher.end();
            while (end < text.length() && !Character.isWhitespace(text.charAt(end))) {
                end++;
            }
            if (position >= start && position < end) {
                return text.substring(start, Math.min(end, text.length()));
            }
        }

        Matcher lineMatcher = LABEL_DECLARATION.matcher(currentLine);
        if (lineMatcher.find()) {
            return lineMatcher.group();
        }
        return "NotAvailable";
    }
}

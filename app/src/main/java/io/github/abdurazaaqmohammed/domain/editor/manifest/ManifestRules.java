package io.github.abdurazaaqmohammed.domain.editor.manifest;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure string rules for AndroidManifest values edited by the manifest screen:
 * installLocation mapping, inline XML attribute text and disabled-name prefixing.
 */
public final class ManifestRules {

    /** Prefix marking a permission or component name ineffective while keeping it declared. */
    public static final String DISABLED_PREFIX = "__DISABLED__";

    private static final Pattern BARE_AMP = Pattern.compile(
            "&(?!(?:amp|lt|gt|quot|apos|#\\d+|#x[0-9a-fA-F]+);)");

    private ManifestRules() {
    }

    /**
     * Maps an {@code android:installLocation} value to its dropdown index:
     * 0 auto, 1 internal, 2 preferExternal, 3 unspecified or numeric position.
     */
    public static int installLocationIndex(String installLoc) {
        if (installLoc == null || installLoc.isEmpty()) return 3;
        try {
            return Integer.parseInt(installLoc.trim());
        } catch (Exception ignored) {
            String l = installLoc.trim().toLowerCase(Locale.ROOT);
            if (l.startsWith("auto")) return 0;
            if (l.startsWith("internal")) return 1;
            if (l.startsWith("prefer")) return 2;
            return 3;
        }
    }

    /** Escapes bare ampersands, quotes and angle brackets for an XML attribute value. */
    public static String escapeXmlAttr(String value) {
        if (value == null || value.isEmpty()) return "";
        return BARE_AMP.matcher(value).replaceAll("&amp;")
                .replace("\"", "&quot;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }

    /** Value of {@code name="..."} inside an inlined element line, or null when absent. */
    public static String inlineAttrValue(String line, String name) {
        if (line == null || name == null) return null;
        Matcher m = Pattern.compile("(?:^|\\s)" + Pattern.quote(name) + "=\"([^\"]*)\"")
                .matcher(line);
        return m.find() ? m.group(1) : null;
    }

    /**
     * Replaces an existing {@code name="..."} in an inlined tag line, escaping the new
     * value. Returns the line unchanged when the attribute is absent.
     */
    public static String replaceInlineAttr(String tag, String attrName, String newValue) {
        if (tag == null || attrName == null) return tag;
        Matcher m = attrPattern(attrName).matcher(tag);
        if (!m.find()) return tag;
        return tag.substring(0, m.start()) + m.group(1) + attrName + "=\""
                + escapeXmlAttr(newValue) + '"' + tag.substring(m.end());
    }

    /** Inserts or updates {@code name="..."} inside an inlined element line. */
    public static String withInlineAttr(String tag, String attrName, String newValue) {
        if (tag == null || attrName == null) return tag;
        String safeValue = escapeXmlAttr(newValue);
        Matcher m = attrPattern(attrName).matcher(tag);
        if (m.find()) {
            return tag.substring(0, m.start()) + m.group(1) + attrName + "=\"" + safeValue + '"'
                    + tag.substring(m.end());
        }
        String addition = ' ' + attrName + "=\"" + safeValue + '"';
        int selfClose = tag.lastIndexOf("/>");
        if (selfClose >= 0) {
            return tag.substring(0, selfClose) + addition + tag.substring(selfClose);
        }
        int close = tag.lastIndexOf('>');
        if (close >= 0) {
            return tag.substring(0, close) + addition + tag.substring(close);
        }
        return tag + addition;
    }

    /** Deletes {@code name="..."} (with its leading whitespace) from an inlined element line. */
    public static String withoutInlineAttr(String tag, String attrName) {
        if (tag == null || attrName == null) return tag;
        Matcher m = Pattern.compile("\\s+" + Pattern.quote(attrName) + "=\"[^\"]*\"").matcher(tag);
        if (!m.find()) return tag;
        return tag.substring(0, m.start()) + tag.substring(m.end());
    }

    /** True when a declared name carries the non-destructive disabled prefix. */
    public static boolean isDisabledName(String value) {
        return value != null && value.startsWith(DISABLED_PREFIX);
    }

    /** Removes the disabled prefix when present; otherwise returns the value unchanged. */
    public static String stripDisabledPrefix(String value) {
        if (!isDisabledName(value)) return value;
        return value.substring(DISABLED_PREFIX.length());
    }

    private static Pattern attrPattern(String attrName) {
        return Pattern.compile("(^|\\s)" + Pattern.quote(attrName) + "=\"[^\"]*\"");
    }
}

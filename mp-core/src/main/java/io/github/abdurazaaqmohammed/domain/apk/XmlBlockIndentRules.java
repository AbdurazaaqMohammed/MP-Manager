package io.github.abdurazaaqmohammed.domain.apk;

/**
 * Plain string helpers for XML row indent and blank handling.
 * Extracted word for word from ApkManifestEditor. No behavior changes.
 */
public class XmlBlockIndentRules {

    public static final XmlBlockIndentRules defaultInstance = new XmlBlockIndentRules();

    /**
     * Checks whether a tag text carries an inlined attribute assignment.
     * Original: ApkManifestEditor#isInlinedElement, lines 120-123.
     */
    public boolean isInlinedElement(String tag, String middleTag) {
        return !"=\"".equals(middleTag) && tag != null && tag.contains("=\"");
    }

    /**
     * Checks whether one raw XML row is a complete single-line tag.
     * Original: ApkManifestEditor#isSingleLineTag, lines 163-168.
     */
    public boolean isSingleLineTag(String raw, String middleTag) {
        if (raw == null || "=\"".equals(middleTag)) return false;
        String t = raw.trim();
        return isInlinedElement(raw, middleTag) || t.endsWith("/>") || (t.startsWith("<application ") && t.endsWith(">"));
    }

    /**
     * Reads the leading indent of one attribute row tag.
     * Original: ApkManifestEditor#upsertApplicationAttr, lines 200-202.
     * The original code keeps a preset indent when this method yields "".
     */
    public String indentPrefixOf(String rawTag) {
        int trimStart = 0;
        while (trimStart < rawTag.length() && Character.isWhitespace(rawTag.charAt(trimStart))) trimStart++;
        if (trimStart > 0) return rawTag.substring(0, trimStart);
        return "";
    }
}

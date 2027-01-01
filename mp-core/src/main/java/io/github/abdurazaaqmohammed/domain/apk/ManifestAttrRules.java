package io.github.abdurazaaqmohammed.domain.apk;

/**
 * Pure string helpers for manifest attribute and tag text.
 * Extracted verbatim from ApkManifestEditor. No behavior changes.
 */
public class ManifestAttrRules {

    public static final ManifestAttrRules defaultInstance = new ManifestAttrRules();

    /**
     * Appends a disabled marker to an attribute tag fragment.
     * Original: ApkManifestEditor#appendDisabled, line 1993.
     */
    public String appendDisabled(String middleTag) {
        int eqIdx = middleTag.lastIndexOf('=');
        if (eqIdx > 0) {
            return middleTag.substring(0, eqIdx) + "_disabled" + middleTag.substring(eqIdx);
        }
        return middleTag.trim().isEmpty() ? middleTag : middleTag + "_disabled";
    }

    /**
     * Converts an icon xml path to the bitmap path.
     * Original: ApkManifestEditor#toBitmapPath, line 867.
     */
    public String toBitmapPath(String xmlPath) {
        return xmlPath.substring(0, xmlPath.length() - 4) + ".png";
    }

    /**
     * Checks one file extension against the icon image formats.
     * Original: ApkManifestEditor#isIconImageExt, line 1089.
     */
    public boolean isIconImageExt(String ext) {
        return "png".equals(ext) || "webp".equals(ext) || "jpg".equals(ext) || "jpeg".equals(ext);
    }
}

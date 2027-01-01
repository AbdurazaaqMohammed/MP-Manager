package io.github.abdurazaaqmohammed.domain.editor.manifest;


public interface ManifestRules {
    String DISABLED_PREFIX = "__DISABLED__";
    int installLocationIndex(String installLoc);
    String escapeXmlAttr(String value);
    String inlineAttrValue(String line, String name);
    String replaceInlineAttr(String tag, String attrName, String newValue);
    String withInlineAttr(String tag, String attrName, String newValue);
    String withoutInlineAttr(String tag, String attrName);
    boolean isDisabledName(String value);
    String stripDisabledPrefix(String value);
}

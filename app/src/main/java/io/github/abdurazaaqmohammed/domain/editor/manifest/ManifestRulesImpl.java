package io.github.abdurazaaqmohammed.domain.editor.manifest;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ManifestRulesImpl implements ManifestRules {

    public ManifestRulesImpl() {}

    private static final Pattern BARE_AMP = Pattern.compile(
                    "&(?!(?:amp|lt|gt|quot|apos|#\\d+|#x[0-9a-fA-F]+);)");

    @Override
        public int installLocationIndex(String installLoc) {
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

    @Override
        public String escapeXmlAttr(String value) {
            if (value == null || value.isEmpty()) return "";
            return BARE_AMP.matcher(value).replaceAll("&amp;")
                    .replace("\"", "&quot;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;");
        }

    @Override
        public String inlineAttrValue(String line, String name) {
            if (line == null || name == null) return null;
            Matcher m = Pattern.compile("(?:^|\\s)" + Pattern.quote(name) + "=\"([^\"]*)\"")
                    .matcher(line);
            return m.find() ? m.group(1) : null;
        }

    @Override
        public String replaceInlineAttr(String tag, String attrName, String newValue) {
            if (tag == null || attrName == null) return tag;
            Matcher m = attrPattern(attrName).matcher(tag);
            if (!m.find()) return tag;
            return tag.substring(0, m.start()) + m.group(1) + attrName + "=\""
                    + escapeXmlAttr(newValue) + '"' + tag.substring(m.end());
        }

    @Override
        public String withInlineAttr(String tag, String attrName, String newValue) {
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

    @Override
        public String withoutInlineAttr(String tag, String attrName) {
            if (tag == null || attrName == null) return tag;
            Matcher m = Pattern.compile("\\s+" + Pattern.quote(attrName) + "=\"[^\"]*\"").matcher(tag);
            if (!m.find()) return tag;
            return tag.substring(0, m.start()) + tag.substring(m.end());
        }

    @Override
        public boolean isDisabledName(String value) {
            return value != null && value.startsWith(DISABLED_PREFIX);
        }

    @Override
        public String stripDisabledPrefix(String value) {
            if (!isDisabledName(value)) return value;
            return value.substring(DISABLED_PREFIX.length());
        }

    private static Pattern attrPattern(String attrName) {
                return Pattern.compile("(^|\\s)" + Pattern.quote(attrName) + "=\"[^\"]*\"");
            }

}

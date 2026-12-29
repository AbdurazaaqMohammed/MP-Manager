package io.github.abdurazaaqmohammed.domain.apk;

import java.util.Locale;

public final class ArscCompareEngineRules {
    public static final ArscCompareEngineRules defaultInstance = new ArscCompareEngineRules();

    private ArscCompareEngineRules() {}

    public boolean isValidXmlTagName(String name) {
        if (name == null || name.isEmpty()) return false;
        char first = name.charAt(0);
        if (!(Character.isLetter(first) || first == '_')) return false;
        for (int i = 1; i < name.length(); i++) {
            char c = name.charAt(i);
            if (!(Character.isLetterOrDigit(c) || c == '-' || c == '_' || c == '.')) {
                return false;
            }
        }
        return true;
    }

    public String appendHexIdIfMissing(String text, int id) {
        String hexLower = String.format(Locale.US, "%08x", id);
        if (text.toLowerCase(Locale.US).contains(hexLower)) {
            return text;
        }
        return text + " (0x" + hexLower + ")";
    }
}

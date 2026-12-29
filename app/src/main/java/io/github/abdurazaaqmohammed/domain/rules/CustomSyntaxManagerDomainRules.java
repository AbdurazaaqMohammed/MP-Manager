package io.github.abdurazaaqmohammed.domain.rules;

import java.math.*;
import java.nio.charset.*;
import java.util.*;
import java.util.regex.*;

public final class CustomSyntaxManagerDomainRules {
    public static final CustomSyntaxManagerDomainRules defaultInstance = new CustomSyntaxManagerDomainRules();

    private CustomSyntaxManagerDomainRules() {}

    public String mapMtsxColorToTextMateScope(String mtsxColor, String slug) {
        String c = mtsxColor.toLowerCase(Locale.ROOT);
        if (c.contains("comment")) return "comment.line." + slug;
        if (c.contains("string")) return "string.quoted.double." + slug;
        if (c.contains("keyword2")) return "keyword.control." + slug;
        if (c.contains("keyword")) return "keyword.other." + slug;
        if (c.contains("variable")) return "variable.parameter." + slug;
        if (c.contains("number")) return "constant.numeric." + slug;
        if (c.contains("type")) return "entity.name.type." + slug;
        if (c.contains("operator")) return "keyword.operator." + slug;
        if (c.contains("label")) return "entity.name.label." + slug;
        return "entity.name." + c + "." + slug;
    }

    public int findClosingSlash(String s, int start) {
        for (int i = start; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\') i++;
            else if (c == '/') return i;
            else if (c == '\n') return -1;
        }
        return -1;
    }

    public String inferLineCommentPrefix(String match) {
        String clean = match.replace("\\s*", "").replace("^[ \\t]*", "").replace("^", "");
        for (String candidate : new String[]{"//", "#", "--", ";"}) {
            if (clean.startsWith(candidate) || clean.startsWith(Pattern.quote(candidate))) {
                return candidate;
            }
        }
        return null;
    }

    public String normalizeMtsxHex(String rawHex) {
        if (rawHex == null) return null;
        String upper = rawHex.toUpperCase(Locale.ROOT);
        if (upper.length() == 6) return "#" + upper;
        if (upper.length() == 8) return "#" + upper.substring(2) + upper.substring(0, 2);
        return null;
    }
}

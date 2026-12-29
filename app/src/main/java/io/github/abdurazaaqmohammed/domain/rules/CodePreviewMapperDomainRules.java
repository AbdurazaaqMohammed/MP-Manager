package io.github.abdurazaaqmohammed.domain.rules;

import java.math.*;
import java.nio.charset.*;
import java.util.*;
import java.util.regex.*;

public final class CodePreviewMapperDomainRules {
    public static final CodePreviewMapperDomainRules defaultInstance = new CodePreviewMapperDomainRules();

    private CodePreviewMapperDomainRules() {}

    public int skipQuoted(String s, int quoteStart) {
        char q = s.charAt(quoteStart);
        int i = quoteStart + 1;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == '\\') {
                i += 2;
                continue;
            }
            if (c == q) return i + 1;
            i++;
        }
        return s.length();
    }

    public int findTagEnd(String html, int openPos) {
        char quote = 0;
        for (int i = openPos + 1; i < html.length(); i++) {
            char c = html.charAt(i);
            if (quote != 0) {
                if (c == quote) quote = 0;
            } else {
                if (c == '"' || c == '\'') quote = c;
                else if (c == '>') return i;
            }
        }
        return -1;
    }

    public String extractLineAtOffset(String text, int offset) {
        int clamped = Math.max(0, Math.min(text.length(), offset));
        int start = text.lastIndexOf('\n', Math.max(0, clamped - 1));
        start = start < 0 ? 0 : start + 1;
        int end = text.indexOf('\n', clamped);
        if (end < 0) end = text.length();
        return text.substring(start, end);
    }

    public int offsetToLine1Based(String text, int offset) {
        int limit = Math.max(0, Math.min(text.length(), offset));
        int line = 1;
        for (int i = 0; i < limit; i++) {
            if (text.charAt(i) == '\n') line++;
        }
        return line;
    }
}

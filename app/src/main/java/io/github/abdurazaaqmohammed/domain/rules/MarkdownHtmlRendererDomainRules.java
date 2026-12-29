package io.github.abdurazaaqmohammed.domain.rules;

import java.math.*;
import java.nio.charset.*;
import java.util.*;
import java.util.regex.*;

public final class MarkdownHtmlRendererDomainRules {
    public static final MarkdownHtmlRendererDomainRules defaultInstance = new MarkdownHtmlRendererDomainRules();

    private MarkdownHtmlRendererDomainRules() {}

    public int findMatchingBracket(String s, int openIdx) {
        int depth = 0;
        for (int i = openIdx; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\') {
                i++;
            } else if (c == '[') {
                depth++;
            } else if (c == ']') {
                depth--;
                if (depth == 0) return i;
            }
        }
        return -1;
    }

    public String stripLinkTitle(String raw) {
        if (raw.startsWith("<") && raw.endsWith(">") && raw.length() > 2) {
            return raw.substring(1, raw.length() - 1).trim();
        }
        int sp = raw.indexOf(' ');
        if (sp > 0) {
            String rest = raw.substring(sp + 1).trim();
            if ((rest.startsWith("\"") && rest.endsWith("\""))
                    || (rest.startsWith("'") && rest.endsWith("'"))) {
                return raw.substring(0, sp).trim();
            }
        }
        return raw;
    }

    public boolean isSetextUnderline(String line) {
        String t = line.trim();
        if (t.length() < 2) return false;
        char ch = t.charAt(0);
        if (ch != '=' && ch != '-') return false;
        for (int i = 1; i < t.length(); i++) {
            if (t.charAt(i) != ch) return false;
        }
        return true;
    }

    public String stripBlockquotePrefix(String line) {
        int i = 0;
        while (i < line.length() && i < 3 && line.charAt(i) == ' ') i++;
        if (i < line.length() && line.charAt(i) == '>') {
            i++;
            if (i < line.length() && line.charAt(i) == ' ') i++;
        }
        return line.substring(i);
    }

    public boolean hasScheme(String lower) {
        int colon = lower.indexOf(':');
        if (colon <= 0) return false;
        int slash = lower.indexOf('/');
        if (slash >= 0 && slash < colon) return false;
        int q = lower.indexOf('?');
        if (q >= 0 && q < colon) return false;
        return true;
    }

    public String escapeHtmlChar(char c) {
        return switch (c) {
            case '&' -> "&amp;";
            case '<' -> "&lt;";
            case '>' -> "&gt;";
            case '"' -> "&quot;";
            default -> String.valueOf(c);
        };
    }

    public boolean isBlank(String s) {
        if (s == null) return true;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != ' ' && c != '\t' && c != '\r' && c != '\n') return false;
        }
        return true;
    }

    public int leadingWidth(String ws) {
        int w = 0;
        for (int i = 0; i < ws.length(); i++) {
            w += ws.charAt(i) == '\t' ? 4 : 1;
        }
        return w;
    }
}

package io.github.abdurazaaqmohammed.domain.rules;

import java.math.*;
import java.nio.charset.*;
import java.util.*;
import java.util.regex.*;

public final class SmaliIndentFormatterDomainRules {
    public static final SmaliIndentFormatterDomainRules defaultInstance = new SmaliIndentFormatterDomainRules();

    private SmaliIndentFormatterDomainRules() {}

    public int indexOutsideQuotesAndComment(String t, String needle) {
        boolean inString = false;
        boolean escaped = false;
        int len = t.length();
        int nLen = needle.length();
        for (int i = 0; i < len; i++) {
            char c = t.charAt(i);
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }
            if (c == '#') {
                return -1;
            }
            if (c == '"') {
                inString = true;
                continue;
            }
            if (i + nLen <= len && t.regionMatches(i, needle, 0, nLen)) {
                return i;
            }
        }
        return -1;
    }

    public int countNetOpenBracesOutsideQuotes(String t) {
        int balance = 0;
        boolean inString = false;
        boolean escaped = false;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }
            if (c == '#') {
                break;
            }
            if (c == '"') {
                inString = true;
            } else if (c == '{') {
                balance++;
            } else if (c == '}') {
                balance--;
            }
        }
        return balance;
    }

    public boolean isEndDirective(String trimmed, String name) {
        if (!trimmed.startsWith(".end")) {
            return false;
        }
        int i = 4;
        int n = trimmed.length();
        if (i >= n || !Character.isWhitespace(trimmed.charAt(i))) {
            return false;
        }
        while (i < n && Character.isWhitespace(trimmed.charAt(i))) {
            i++;
        }
        if (!trimmed.regionMatches(i, name, 0, name.length())) {
            return false;
        }
        int after = i + name.length();
        return after == n || Character.isWhitespace(trimmed.charAt(after)) || trimmed.charAt(after) == '#';
    }

    public String extractLabelName(String t) {
        if (!t.startsWith(":")) {
            return null;
        }
        int end = 1;
        int len = t.length();
        while (end < len) {
            char c = t.charAt(end);
            if (Character.isWhitespace(c) || c == '#') {
                break;
            }
            end++;
        }
        return end > 1 ? t.substring(1, end) : null;
    }

    public int countLeadingClosingBraces(String t) {
        int count = 0;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c == '}') {
                count++;
            } else if (!Character.isWhitespace(c)) {
                break;
            }
        }
        return count;
    }
}

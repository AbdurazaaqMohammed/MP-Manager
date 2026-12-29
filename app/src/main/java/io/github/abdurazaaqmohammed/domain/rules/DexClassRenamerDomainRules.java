package io.github.abdurazaaqmohammed.domain.rules;

import java.math.*;
import java.nio.charset.*;
import java.util.*;
import java.util.regex.*;

public final class DexClassRenamerDomainRules {
    public static final DexClassRenamerDomainRules defaultInstance = new DexClassRenamerDomainRules();

    private DexClassRenamerDomainRules() {}

    public int findClosingQuote(String line, int openQuotePos) {
        boolean escaped = false;
        for (int i = openQuotePos + 1; i < line.length(); i++) {
            char c = line.charAt(i);
            if (escaped) {
                escaped = false;
            } else if (c == '\\') {
                escaped = true;
            } else if (c == '"') {
                return i;
            }
        }
        return -1;
    }

    public int scanTypeVarEnd(String s, int tPos) {
        int len = s.length();
        for (int i = tPos + 1; i < len; i++) {
            char c = s.charAt(i);
            if (c == ';') {
                return i > tPos + 1 ? i : -1;
            }
            if (c == ':' || c == '/' || c == '<' || c == '>' || c == '(' || c == ')') {
                return -1;
            }
        }
        return -1;
    }

    public boolean canStartDescriptor(String line, int pos) {
        if (pos == 0) return true;
        char prev = line.charAt(pos - 1);
        return switch (prev) {
            case ' ', '\t', '[', ':', ',', '=', '{', ')', ';', '@' -> true;
            default -> false;
        };
    }

    public boolean canStartSignatureType(String s, int pos) {
        if (pos == 0) return true;
        char prev = s.charAt(pos - 1);
        return switch (prev) {
            case ';', '[', '(', ')', '<', '>', ':', '+', '-', '*', ',', '^' -> true;
            default -> false;
        };
    }

    public boolean isDescriptorNameChar(char c) {
        if (Character.isWhitespace(c) || c < 0x20 || c == 0x7f) return false;
        return switch (c) {
            case ';', '[', '(', ')', ':', '"', '\'', '\\', '#', '{', '}', ',', '<', '>' -> false;
            default -> true;
        };
    }
}

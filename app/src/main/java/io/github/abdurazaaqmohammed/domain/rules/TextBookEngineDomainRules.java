package io.github.abdurazaaqmohammed.domain.rules;

import java.math.*;
import java.nio.charset.*;
import java.util.*;
import java.util.regex.*;

public final class TextBookEngineDomainRules {
    public static final TextBookEngineDomainRules defaultInstance = new TextBookEngineDomainRules();

    private TextBookEngineDomainRules() {}

    public int classifyNumericEntity(String entity) {
        int len = entity.length();
        if (len < 4 || entity.charAt(1) != '#') return 0;
        boolean hex = entity.charAt(2) == 'x';
        int digitsStart = hex ? 3 : 2;
        if (digitsStart >= len - 1) return 0;
        int cp = 0;
        for (int i = digitsStart; i < len - 1; i++) {
            char c = entity.charAt(i);
            int d;
            if (c >= '0' && c <= '9') d = c - '0';
            else if (hex && c >= 'a' && c <= 'f') d = 10 + (c - 'a');
            else if (hex && c >= 'A' && c <= 'F') d = 10 + (c - 'A');
            else return 0;
            cp = cp * (hex ? 16 : 10) + d;
            if (cp > 0x10FFFF) return -1;
        }
        boolean legal = cp == 0x9 || cp == 0xA || cp == 0xD
                || (cp >= 0x20 && cp <= 0xD7FF)
                || (cp >= 0xE000 && cp <= 0xFFFD)
                || (cp >= 0x10000 && cp <= 0x10FFFF);
        return legal ? 1 : -1;
    }

    public int findBinaryCloseTagEnd(String xml, int from, int len) {
        int i = from;
        while (i < len) {
            int lt = xml.indexOf("</", i);
            if (lt < 0) return -1;
            int p = lt + 2;
            while (p < len && Character.isWhitespace(xml.charAt(p))) p++;
            int localStart = p;
            while (p < len) {
                char c = xml.charAt(p);
                if (c == '>' || Character.isWhitespace(c)) break;
                if (c == ':') localStart = p + 1;
                p++;
            }
            if (p - localStart == 6 && xml.regionMatches(true, localStart, "binary", 0, 6)) {
                int gt = xml.indexOf('>', p);
                if (gt >= 0) return gt;
            }
            i = lt + 2;
        }
        return -1;
    }

    public String normalizeCharsetName(String raw) {
        String s = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        switch (s) {
            case "win-1251":
            case "windows1251":
                return "windows-1251";
            case "utf8":
                return "UTF-8";
            case "koi8r":
                return "KOI8-R";
            case "latin1":
                return "ISO-8859-1";
            default:
                return raw.trim();
        }
    }

    public int matchBinaryOpenTagEnd(String xml, int lt, int len) {
        int p = lt + 1;
        if (p >= len || xml.charAt(p) == '/' || xml.charAt(p) == '!' || xml.charAt(p) == '?') return -1;
        int localStart = p;
        while (p < len) {
            char c = xml.charAt(p);
            if (c == '>' || c == '/' || Character.isWhitespace(c)) break;
            if (c == ':') localStart = p + 1;
            p++;
        }
        if (p - localStart != 6 || !xml.regionMatches(true, localStart, "binary", 0, 6)) return -1;
        return xml.indexOf('>', p);
    }

    public String firstLineTitle(String text, int index) {
        if (text == null) return "";
        for (String line : text.split("\n")) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty() && trimmed.length() <= 80) return trimmed;
            if (!trimmed.isEmpty()) return trimmed.substring(0, 80);
        }
        return "Chapter " + (index + 1);
    }
}

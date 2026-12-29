package io.github.abdurazaaqmohammed.domain.rules;

import java.math.*;
import java.nio.charset.*;
import java.util.*;
import java.util.regex.*;

public final class FileCryptoEngineDomainRules {
    public static final FileCryptoEngineDomainRules defaultInstance = new FileCryptoEngineDomainRules();

    private FileCryptoEngineDomainRules() {}

    public int scoreEnglish(String s) {
        if (s == null) return 0;
        String lower = s.toLowerCase(Locale.US);
        int score = 0;
        for (String w : new String[]{" the ", " and ", " to ", " of ", " is ",
                " in ", " this ", " that ", " for ", " you "}) {
            int idx = 0;
            while ((idx = lower.indexOf(w, idx)) >= 0) {
                score += 3;
                idx += w.length();
            }
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == ' ' || c == '\n' || c == '\r' || c == '\t') score += 1;
        }
        return score;
    }

    public boolean isKnownBinaryType(String type) {
        return "PDF".equals(type) || "PNG".equals(type) || "JPEG".equals(type)
                || "GIF".equals(type) || "WEBP".equals(type) || "BMP".equals(type)
                || "DEX".equals(type) || "ELF".equals(type) || "SQLite".equals(type)
                || "Java Serialized".equals(type) || "PEM".equals(type);
    }
}
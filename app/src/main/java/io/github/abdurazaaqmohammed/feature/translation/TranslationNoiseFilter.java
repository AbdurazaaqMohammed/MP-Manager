package io.github.abdurazaaqmohammed.feature.translation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Filters out non-translatable strings in Translation Mode (empty/whitespace-only values,
 * pure punctuation/symbols, Dalvik/JNI signatures, package/class identifiers, URLs, paths,
 * hex colors/literals, MIME types, ISO-8601 durations, and format-specifier-only templates),
 * matching MT Manager's automatic noise filtering.
 */
public final class TranslationNoiseFilter {

    public enum Mode {
        DEX,
        ARSC,
        JSON
    }

    private static final Pattern PRINTF_TOKEN_PATTERN = Pattern.compile(
            "%(?:\\d+\\$)?[-#+ 0,(<]*\\d*(?:\\.\\d+)?(?:[tT][a-zA-Z]|[bBhHsScCdoxXeEfgGaAn])|%%");

    private static final Pattern DALVIK_TYPE_PATTERN = Pattern.compile(
            "^\\[*L[a-zA-Z0-9_/$]+;$");
    private static final Pattern DALVIK_METHOD_PATTERN = Pattern.compile(
            "^\\([a-zA-Z0-9_/$;\\[]*\\)[VZBSCIJFDL\\[][a-zA-Z0-9_/$;\\[]*$");
    private static final Pattern DALVIK_ARRAY_PRIM_PATTERN = Pattern.compile(
            "^\\[+[VZBSCIJFD]$");
    private static final Pattern MIME_TYPE_PATTERN = Pattern.compile(
            "^(application|audio|font|image|message|model|multipart|text|video)/[a-zA-Z0-9.+_-]+$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern HEX_PATTERN = Pattern.compile(
            "^(?:#[0-9a-fA-F]{3,8}|0[xX][0-9a-fA-F]+)$");
    private static final Pattern ISO_DURATION_PATTERN = Pattern.compile(
            "^(?:P(?:\\d+[YMWD])+(?:T(?:\\d+[HMS])+)?|PT(?:\\d+[HMS])+)$");
    private static final Pattern DOTTED_IDENT_PATTERN = Pattern.compile(
            "^[a-zA-Z_$][a-zA-Z0-9_$]*(?:\\.[a-zA-Z0-9_$-]+)+$");
    private static final Pattern UPPER_SNAKE_PATTERN = Pattern.compile(
            "^[A-Z][A-Z0-9]*(?:_[A-Z0-9]+)+$");

    private static final Set<String> TECHNICAL_CHARSETS = new HashSet<>(Arrays.asList(
            "UTF-8", "UTF-16", "UTF-16LE", "UTF-16BE", "US-ASCII",
            "ISO-8859-1", "GBK", "GB2312", "GB18030", "BIG5", "SHIFT_JIS"));

    private static final String[] URL_SCHEMES = {
            "http://", "https://", "content://", "file://", "android.resource://",
            "market://", "mailto:", "tel:", "geo:", "data:", "ws://", "wss://",
            "ftp://", "jar:", "asset:"
    };

    private static final String[] CODE_PACKAGE_PREFIXES = {
            "android.", "androidx.", "java.", "javax.", "kotlin.", "kotlinx.",
            "dalvik.", "sun.", "com.", "org.", "io.", "net."
    };

    private static final String[] TECH_EXTENSIONS = {
            ".class", ".java", ".kt", ".smali", ".so", ".dex", ".xml", ".json",
            ".png", ".jpg", ".jpeg", ".webp", ".svg", ".ttf", ".otf",
            ".arsc", ".apk", ".zip", ".pro", ".properties"
    };

    private TranslationNoiseFilter() {
    }

    /** Returns true when {@code text} looks like human-translatable content under {@code mode}. */
    public static boolean isTranslatable(String text, Mode mode) {
        if (text == null) return false;
        String trimmed = text.trim();
        if (trimmed.isEmpty()) return false;

        boolean hasLetter = false;
        boolean hasNonAsciiLetter = false;
        int len = text.length();
        for (int i = 0; i < len; ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if ((cp < 0x20 && cp != '\n' && cp != '\r' && cp != '\t') || cp == 0x7F) {
                return false;
            }
            if (Character.isLetter(cp)) {
                hasLetter = true;
                if (cp >= 128) {
                    hasNonAsciiLetter = true;
                }
            }
        }
        if (!hasLetter) return false;
        if (hasNonAsciiLetter) return true;
        if (mode != Mode.DEX) return true;

        // Additional precision rules for DEX ASCII-only strings
        if (trimmed.length() == 1) return false;

        String withoutFormatTokens = PRINTF_TOKEN_PATTERN.matcher(trimmed).replaceAll("");
        boolean hasRemainingLetter = false;
        for (int i = 0; i < withoutFormatTokens.length(); i++) {
            if (Character.isLetter(withoutFormatTokens.charAt(i))) {
                hasRemainingLetter = true;
                break;
            }
        }
        if (!hasRemainingLetter) return false;

        if (!containsWhitespace(trimmed)) {
            if (DALVIK_TYPE_PATTERN.matcher(trimmed).matches()
                    || DALVIK_METHOD_PATTERN.matcher(trimmed).matches()
                    || DALVIK_ARRAY_PRIM_PATTERN.matcher(trimmed).matches()) {
                return false;
            }
            String lower = trimmed.toLowerCase(Locale.ROOT);
            for (String scheme : URL_SCHEMES) {
                if (lower.startsWith(scheme)) return false;
            }
            if (trimmed.startsWith("/") || trimmed.startsWith("./") || trimmed.startsWith("../")
                    || trimmed.startsWith("META-INF/") || trimmed.startsWith("res/")
                    || trimmed.startsWith("assets/") || trimmed.startsWith("lib/")) {
                return false;
            }
            if (MIME_TYPE_PATTERN.matcher(trimmed).matches()
                    || HEX_PATTERN.matcher(trimmed).matches()
                    || ISO_DURATION_PATTERN.matcher(trimmed).matches()
                    || UPPER_SNAKE_PATTERN.matcher(trimmed).matches()) {
                return false;
            }
            if (TECHNICAL_CHARSETS.contains(trimmed.toUpperCase(Locale.ROOT))) {
                return false;
            }
            if (DOTTED_IDENT_PATTERN.matcher(trimmed).matches() && isTechnicalDottedIdentifier(trimmed, lower)) {
                return false;
            }
        }

        return true;
    }

    private static boolean containsWhitespace(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isWhitespace(s.charAt(i))) return true;
        }
        return false;
    }

    private static boolean isTechnicalDottedIdentifier(String s, String lower) {
        int dots = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == '.') dots++;
        }
        if (dots >= 2) return true;
        for (String prefix : CODE_PACKAGE_PREFIXES) {
            if (lower.startsWith(prefix)) return true;
        }
        for (String ext : TECH_EXTENSIONS) {
            if (lower.endsWith(ext)) return true;
        }
        return false;
    }

    /** Returns the filtered list while preserving any string matched by {@code alwaysKeep}. */
    public static List<String> filter(List<String> all, Mode mode, Predicate<String> alwaysKeep) {
        List<String> out = new ArrayList<>();
        if (all == null) return out;
        for (String s : all) {
            if (s == null) continue;
            if ((alwaysKeep != null && alwaysKeep.test(s)) || isTranslatable(s, mode)) {
                out.add(s);
            }
        }
        return out;
    }
}

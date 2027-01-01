package io.github.abdurazaaqmohammed.domain.files;

import java.util.Locale;

/**
 * Parser for the size expressions used by the secondary search inside search
 * results. Kept pure so it can be unit tested and reused by other dialogs.
 *
 * <p>Accepted forms: {@code 10K}, {@code >1M}, {@code >=500kb},
 * {@code <2G}, {@code =1.5MB}, {@code 10K-2M}. Units are binary
 * (B, K, M, G). A bare number is an exact match.
 */
public final class SizeFilter {

    /** Sentinel meaning "no bound on this side". */
    public static final long UNBOUNDED = -1L;

    private SizeFilter() {
    }

    public record Range(long minBytes, long maxBytes) {
        public boolean matches(long length) {
            if (length < 0) return false;
            if (minBytes != UNBOUNDED && length < minBytes) return false;
            if (maxBytes != UNBOUNDED && length > maxBytes) return false;
            return true;
        }
    }

    /**
     * @throws IllegalArgumentException when the expression cannot be parsed
     */
    public static Range parse(String expression) {
        if (expression == null) throw new IllegalArgumentException("empty size expression");
        String s = expression.trim().toLowerCase(Locale.ROOT).replace(" ", "");
        if (s.isEmpty()) throw new IllegalArgumentException("empty size expression");

        if (s.startsWith(">=")) return new Range(parseSize(s.substring(2)), UNBOUNDED);
        if (s.startsWith("<=")) return new Range(UNBOUNDED, parseSize(s.substring(2)));
        if (s.startsWith(">")) return new Range(parseSize(s.substring(1)) + 1, UNBOUNDED);
        if (s.startsWith("<")) {
            long bound = parseSize(s.substring(1));
            if (bound == 0) return new Range(0L, -2L);
            return new Range(UNBOUNDED, bound - 1);
        }
        if (s.startsWith("=")) {
            long exact = parseSize(s.substring(1));
            return new Range(exact, exact);
        }

        int dash = s.indexOf('-');
        if (dash > 0 && dash < s.length() - 1) {
            long a = parseSize(s.substring(0, dash));
            long b = parseSize(s.substring(dash + 1));
            return new Range(Math.min(a, b), Math.max(a, b));
        }

        long exact = parseSize(s);
        return new Range(exact, exact);
    }

    static long parseSize(String token) {
        if (token == null || token.isEmpty()) throw new IllegalArgumentException("empty size");
        int cut = token.length();
        while (cut > 0) {
            char c = token.charAt(cut - 1);
            if (c >= '0' && c <= '9' || c == '.') break;
            cut--;
        }
        String number = token.substring(0, cut);
        String unit = token.substring(cut).trim();
        if (number.isEmpty()) throw new IllegalArgumentException("missing number: " + token);
        double value;
        try {
            value = Double.parseDouble(number);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("bad number: " + token, e);
        }
        if (value < 0 || Double.isNaN(value) || Double.isInfinite(value)) {
            throw new IllegalArgumentException("bad number: " + token);
        }
        long multiplier;
        switch (unit) {
            case "":
            case "b":
                multiplier = 1L;
                break;
            case "k":
            case "kb":
            case "kib":
                multiplier = 1024L;
                break;
            case "m":
            case "mb":
            case "mib":
                multiplier = 1024L * 1024L;
                break;
            case "g":
            case "gb":
            case "gib":
                multiplier = 1024L * 1024L * 1024L;
                break;
            default:
                throw new IllegalArgumentException("unknown unit: " + unit);
        }
        return Math.round(value * multiplier);
    }
}

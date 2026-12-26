package io.github.abdurazaaqmohammed.ui.common.util;

import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;

/**
 * Truncates long file names in the middle before the extension so users can
 * still read the file extension (for example, {@code prefix….apk} or
 * {@code prefix….tar.gz}).
 */
public final class FileNameEllipsizer {

    private static final String ELLIPSIS = "\u2026";
    private static final String[] COMPOUND_SUFFIXES = {
            ".fb2.zip", ".d.ts", ".apk.bak", ".so.bak"
    };

    /** Base name and extension pair (extension includes the leading dot). */
    public record Split(@NonNull String base, @NonNull String ext) {
    }

    /** Predicate that reports whether a candidate string fits the available space. */
    @FunctionalInterface
    public interface FitPredicate {
        boolean fits(@NonNull String candidate);
    }

    private FileNameEllipsizer() {
    }

    /**
     * Splits {@code name} into base name and extension, preserving original
     * extension casing. Returns {@code null} when the name has no valid
     * extension to preserve (for example, dotfiles, {@code .}, {@code ..},
     * trailing dots, or overly long/invalid suffixes).
     */
    @Nullable
    public static Split splitExtension(@Nullable String name) {
        if (name == null || name.isEmpty() || ".".equals(name) || "..".equals(name)) {
            return null;
        }
        String lower = name.toLowerCase(Locale.ROOT);

        // Check .tar.<2..4 ASCII alnum> compound archives first.
        int lastDot = name.lastIndexOf('.');
        if (lastDot > 0 && lastDot < name.length() - 1) {
            int prevDot = name.lastIndexOf('.', lastDot - 1);
            if (prevDot > 0) {
                String mid = lower.substring(prevDot, lastDot);
                String tail = name.substring(lastDot + 1);
                if (".tar".equals(mid) && tail.length() >= 2 && tail.length() <= 4 && isAsciiAlnum(tail)) {
                    String base = name.substring(0, prevDot);
                    if (!".".equals(base)) {
                        return new Split(base, name.substring(prevDot));
                    }
                }
            }
        }

        // Check fixed compound extensions.
        for (String suffix : COMPOUND_SUFFIXES) {
            if (lower.endsWith(suffix)) {
                int idx = name.length() - suffix.length();
                if (idx > 0) {
                    String base = name.substring(0, idx);
                    if (!".".equals(base)) {
                        return new Split(base, name.substring(idx));
                    }
                }
            }
        }

        if (lastDot <= 0 || lastDot >= name.length() - 1) {
            return null;
        }
        String base = name.substring(0, lastDot);
        if (".".equals(base)) {
            return null;
        }
        String body = name.substring(lastDot + 1);
        if (body.length() > 10 || !isValidExtensionBody(body)) {
            return null;
        }
        return new Split(base, name.substring(lastDot));
    }

    /**
     * Shortens {@code fullName} while keeping its extension visible, choosing
     * the longest prefix that satisfies {@code fits}. Returns {@code fullName}
     * unchanged when truncation is disabled, already fits, has no valid
     * extension, or cannot fit even one base character with the ellipsis and
     * extension.
     */
    @NonNull
    public static String ellipsize(
            @Nullable String fullName,
            boolean preserveExtension,
            @NonNull FitPredicate fits) {
        if (fullName == null || fullName.isEmpty() || !preserveExtension || fits.fits(fullName)) {
            return fullName == null ? "" : fullName;
        }
        Split split = splitExtension(fullName);
        if (split == null) {
            return fullName;
        }
        String base = split.base();
        String ext = split.ext();
        int minEnd = firstCodePointEnd(base);
        if (!fits.fits(buildCandidate(base, minEnd, minEnd, ext))) {
            return fullName;
        }

        int lo = minEnd;
        int hi = base.length() - 1;
        int best = minEnd;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            int cut = safeCut(base, mid);
            if (cut < minEnd) {
                cut = minEnd;
            }
            if (fits.fits(buildCandidate(base, cut, minEnd, ext))) {
                best = cut;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        return buildCandidate(base, best, minEnd, ext);
    }

    /**
     * Computes an extension-preserving display string measured with {@code tv}'s
     * paint, width, line limit, and text-wrapping settings.
     */
    @NonNull
    public static String ellipsizeForTextView(
            @Nullable TextView tv,
            @Nullable String fullName,
            int availableWidthPx,
            int maxLines,
            boolean preserveExtension) {
        if (fullName == null || fullName.isEmpty()) {
            return "";
        }
        if (tv == null || !preserveExtension || availableWidthPx <= 0
                || maxLines <= 0 || maxLines == Integer.MAX_VALUE) {
            return fullName;
        }
        TextPaint paint = tv.getPaint();
        if (fullName.indexOf('\n') < 0 && paint.measureText(fullName) <= availableWidthPx) {
            return fullName;
        }
        if (maxLines == 1) {
            return ellipsize(fullName, true,
                    candidate -> candidate.indexOf('\n') < 0 && paint.measureText(candidate) <= availableWidthPx);
        }
        return ellipsize(fullName, true, candidate -> {
            if (candidate.indexOf('\n') < 0 && paint.measureText(candidate) <= availableWidthPx) {
                return true;
            }
            StaticLayout layout = StaticLayout.Builder
                    .obtain(candidate, 0, candidate.length(), paint, availableWidthPx)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(tv.getLineSpacingExtra(), tv.getLineSpacingMultiplier())
                    .setIncludePad(tv.getIncludeFontPadding())
                    .setBreakStrategy(tv.getBreakStrategy())
                    .setHyphenationFrequency(tv.getHyphenationFrequency())
                    .setMaxLines(maxLines + 1)
                    .build();
            int count = layout.getLineCount();
            return count <= maxLines && layout.getLineEnd(count - 1) >= candidate.length();
        });
    }

    private static String buildCandidate(String base, int cut, int minEnd, String ext) {
        int trimmed = Math.min(Math.max(cut, minEnd), base.length());
        while (trimmed > minEnd) {
            char ch = base.charAt(trimmed - 1);
            if (ch == ' ' || ch == '\t' || ch == '.') {
                trimmed--;
            } else {
                break;
            }
        }
        return base.substring(0, trimmed) + ELLIPSIS + ext;
    }

    private static int firstCodePointEnd(String s) {
        if (s.length() >= 2 && Character.isHighSurrogate(s.charAt(0))) {
            return 2;
        }
        return Math.min(1, s.length());
    }

    private static int safeCut(String s, int idx) {
        if (idx > 0 && idx <= s.length() && Character.isHighSurrogate(s.charAt(idx - 1))) {
            return idx - 1;
        }
        return idx;
    }

    private static boolean isAsciiAlnum(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean alnum = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9');
            if (!alnum) {
                return false;
            }
        }
        return true;
    }

    private static boolean isValidExtensionBody(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z')
                    || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9')
                    || c == '_'
                    || c == '-';
            if (!ok) {
                return false;
            }
        }
        return true;
    }
}

package io.github.abdurazaaqmohammed.re.apk;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import io.github.abdurazaaqmohammed.re.api.ReHostHolder;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Inserts concise explanatory XML comments directly above {@code <uses-permission>}
 * entries in decoded {@code AndroidManifest.xml} text while preserving exact line
 * indentation and remaining idempotent across repeated runs.
 */
public final class ManifestPermissionCommenter {

    @FunctionalInterface
    public interface PermissionResolver {
        @Nullable
        String resolve(@NonNull String permissionName);
    }

    private static final Pattern ATTR_NAME_PATTERN =
            Pattern.compile("\\bandroid:name\\s*=\\s*\"([^\"]+)\"");

    private ManifestPermissionCommenter() {
    }

    @Nullable
    public static String annotate(@NonNull Context context,
                                  @Nullable String xml,
                                  @Nullable String fileNameOrPath) {
        return annotate(xml, fileNameOrPath, perm -> {
            io.github.abdurazaaqmohammed.re.api.ReHost host = ReHostHolder.host();
            return host != null ? host.resolvePermissionShortComment(perm) : null;
        });
    }

    @Nullable
    public static String annotate(@Nullable String xml,
                                  @Nullable String fileNameOrPath,
                                  @NonNull PermissionResolver resolver) {
        if (xml == null || xml.isEmpty()) return xml;

        boolean looksLikeManifestName = false;
        if (fileNameOrPath != null) {
            String lowerName = fileNameOrPath.toLowerCase(Locale.ROOT);
            looksLikeManifestName = lowerName.endsWith("androidmanifest.xml");
        }
        if (!looksLikeManifestName && !(xml.contains("<manifest") && xml.contains("<uses-permission"))) {
            return xml;
        }
        if (!xml.contains("<uses-permission")) {
            return xml;
        }

        String lineSep = xml.contains("\r\n") ? "\r\n" : "\n";
        String[] lines = xml.split("\r?\n", -1);
        List<String> out = new ArrayList<>(lines.length + 16);
        String lastNonBlankLine = "";

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            String trimmed = line.trim();
            if (isUsesPermissionLine(trimmed) && !lastNonBlankLine.endsWith("-->")) {
                String permName = extractPermissionName(lines, i);
                if (permName != null) {
                    String resolved = resolver.resolve(permName);
                    String clean = sanitizeComment(resolved);
                    if (clean != null) {
                        String indent = leadingWhitespace(line);
                        String commentLine = indent + "<!-- " + clean + " -->";
                        out.add(commentLine);
                        lastNonBlankLine = commentLine.trim();
                    }
                }
            }
            out.add(line);
            if (!trimmed.isEmpty()) {
                lastNonBlankLine = trimmed;
            }
        }

        return String.join(lineSep, out);
    }

    private static boolean isUsesPermissionLine(@NonNull String trimmed) {
        if (!trimmed.startsWith("<uses-permission")) return false;
        if (trimmed.equals("<uses-permission")
                || trimmed.equals("<uses-permission-sdk-23")
                || trimmed.equals("<uses-permission-sdk-m")) {
            return true;
        }
        return isTagBoundary(trimmed, "<uses-permission".length())
                || (trimmed.startsWith("<uses-permission-sdk-23")
                && isTagBoundary(trimmed, "<uses-permission-sdk-23".length()))
                || (trimmed.startsWith("<uses-permission-sdk-m")
                && isTagBoundary(trimmed, "<uses-permission-sdk-m".length()));
    }

    private static boolean isTagBoundary(@NonNull String s, int idx) {
        if (idx >= s.length()) return true;
        char c = s.charAt(idx);
        return Character.isWhitespace(c) || c == '>' || c == '/';
    }

    @Nullable
    private static String extractPermissionName(@NonNull String[] lines, int startIndex) {
        StringBuilder snippet = new StringBuilder();
        int limit = Math.min(lines.length, startIndex + 12);
        for (int j = startIndex; j < limit; j++) {
            if (j > startIndex) snippet.append(' ');
            String part = lines[j];
            snippet.append(part);
            if (part.indexOf('>') >= 0) break;
        }
        Matcher m = ATTR_NAME_PATTERN.matcher(snippet);
        if (m.find()) {
            String value = m.group(1);
            return value == null || value.trim().isEmpty() ? null : value.trim();
        }
        return null;
    }

    @NonNull
    private static String leadingWhitespace(@NonNull String line) {
        int i = 0;
        while (i < line.length()) {
            char c = line.charAt(i);
            if (c != ' ' && c != '\t') break;
            i++;
        }
        return line.substring(0, i);
    }

    @Nullable
    private static String sanitizeComment(@Nullable String raw) {
        if (raw == null) return null;
        String clean = raw.replace('\r', ' ').replace('\n', ' ').replace('\t', ' ')
                .replaceAll(" {2,}", " ")
                .trim();
        while (clean.contains("--")) {
            clean = clean.replace("--", "- -");
        }
        while (clean.endsWith("-")) {
            clean = clean.substring(0, clean.length() - 1).trim();
        }
        return clean.isEmpty() ? null : clean;
    }
}

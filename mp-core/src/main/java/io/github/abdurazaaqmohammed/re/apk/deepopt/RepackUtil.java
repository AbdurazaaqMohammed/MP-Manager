package io.github.abdurazaaqmohammed.re.apk.deepopt;

import com.reandroid.apk.APKLogger;

import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Fast repack: single-pass raw copy through {@link ApkZipAlignUtil#rebuildApk} that drops
 * signature files and the junk-file set while enforcing installer-required STORED entries
 * and alignment. No extraction, no re-deflation (deep optimize owns compression), so it
 * runs in seconds even on huge APKs.
 */
public final class RepackUtil {

    private RepackUtil() {
    }

    public static void repack(File inputApk, File outFile, Set<String> filesToDelete,
                              APKLogger logger) throws IOException {
        repack(inputApk, outFile, filesToDelete, logger, null, null);
    }

    public static void repack(File inputApk, File outFile, Set<String> filesToDelete,
                              APKLogger logger, TransferControl control,
                              ApkZipAlignUtil.ProgressCallback progress) throws IOException {
        Set<String> skip = computeSkip(inputApk, filesToDelete, control);
        if (logger != null && !skip.isEmpty())
            logger.logMessage("Repack: dropping " + skip.size() + " entries");
        boolean ok = false;
        try {
            ApkZipAlignUtil.rebuildApk(inputApk, outFile, null, null, null, skip,
                    (done, total, name) -> {
                        if (control != null) control.checkpoint();
                        if (progress != null) progress.onEntry(done, total, name);
                    });
            if (control != null) control.checkpoint();
            ok = true;
        } finally {
            if (!ok && outFile != null && outFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                outFile.delete();
            }
        }
    }

    private static Set<String> computeSkip(File inputApk, Set<String> filesToDelete,
                                           TransferControl control) throws IOException {
        Set<String> skip = new HashSet<>();
        List<Pattern> rules = compileRules(filesToDelete);
        try (ZipFile zip = new ZipFile(inputApk)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                if (control != null) control.checkpoint();
                String name = entries.nextElement().getName();
                if (isSignatureFile(name)
                        || isExplicitAssetRule(name, filesToDelete)
                        || (!isProtectedPath(name) && matchesAnyRule(name, rules))) {
                    skip.add(name);
                }
            }
        }
        return skip;
    }

    static boolean isSignatureFile(String name) {
        if (!name.startsWith("META-INF/")) return false;
        String entry = name.substring("META-INF/".length());
        return entry.endsWith(".SF") || entry.endsWith(".RSA") || entry.endsWith(".DSA")
                || entry.endsWith(".EC") || entry.equalsIgnoreCase("MANIFEST.MF");
    }

    public static boolean isJunk(String name, Set<String> filesToDelete) {
        if (name == null || filesToDelete == null || filesToDelete.isEmpty()) return false;
        if (name.startsWith("assets/")) return isExplicitAssetRule(name, filesToDelete);
        return !isProtectedPath(name) && matchesAnyRule(name, compileRules(filesToDelete));
    }

    static boolean isProtectedPath(String name) {
        return name.startsWith("res/") || name.startsWith("assets/") || name.startsWith("lib/")
                || name.startsWith("META-INF/services/") || name.startsWith("r/")
                || name.endsWith(".dex") || name.equals("AndroidManifest.xml")
                || name.equals("resources.arsc");
    }

    static boolean isExplicitAssetRule(String name, Set<String> filesToDelete) {
        if (name == null || !name.startsWith("assets/") || filesToDelete == null) return false;
        for (String fd : filesToDelete) {
            if (fd != null && fd.startsWith("assets/") && name.equals(fd)) return true;
        }
        return false;
    }

    /**
     * Rules are literal filename suffixes unless the entry uses {@code re:} prefix, leading
     * glob wildcard ({@code *.ext}), or regex metacharacters ({@code \[](){}*+?|^$}).
     * Plain filenames match only on whole-path or {@code /} boundaries so dots never act as wildcards.
     */
    static List<Pattern> compileRules(Set<String> filesToDelete) {
        List<Pattern> rules = new ArrayList<>();
        if (filesToDelete == null) return rules;
        for (String fd : filesToDelete) {
            if (fd == null || fd.trim().isEmpty() || fd.startsWith("assets/")) continue;
            if (fd.startsWith("re:")) {
                try {
                    rules.add(Pattern.compile(fd.substring(3)));
                } catch (PatternSyntaxException ignored) {
                }
                continue;
            }
            if (fd.startsWith("*") && !hasNonStarRegexSyntax(fd)) {
                rules.add(Pattern.compile(globToRegex(fd)));
                continue;
            }
            if (containsRegexSyntax(fd)) {
                try {
                    rules.add(Pattern.compile(fd));
                } catch (PatternSyntaxException ignored) {
                }
            }
            rules.add(Pattern.compile("(?:^|(?s:.*)/)" + Pattern.quote(fd) + "$"));
        }
        return rules;
    }

    private static boolean containsRegexSyntax(String fd) {
        for (int i = 0; i < fd.length(); i++) {
            if ("\\[](){}*+?|^$".indexOf(fd.charAt(i)) >= 0) return true;
        }
        return false;
    }

    private static boolean hasNonStarRegexSyntax(String fd) {
        for (int i = 0; i < fd.length(); i++) {
            if ("\\[](){}+?|^$".indexOf(fd.charAt(i)) >= 0) return true;
        }
        return false;
    }

    static boolean matchesAnyRule(String name, List<Pattern> rules) {
        for (Pattern rule : rules) {
            if (rule.matcher(name).matches()) return true;
        }
        return false;
    }

    private static String globToRegex(String glob) {
        StringBuilder sb = new StringBuilder();
        int start = 0;
        for (int i = 0; i < glob.length(); i++) {
            if (glob.charAt(i) == '*') {
                if (i > start) sb.append(Pattern.quote(glob.substring(start, i)));
                sb.append("(?s:.*)");
                start = i + 1;
            }
        }
        if (start < glob.length()) sb.append(Pattern.quote(glob.substring(start)));
        sb.append('$');
        return sb.toString();
    }
}

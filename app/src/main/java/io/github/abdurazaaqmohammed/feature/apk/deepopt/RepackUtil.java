package io.github.abdurazaaqmohammed.feature.apk.deepopt;

import com.reandroid.apk.APKLogger;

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

    private static final Pattern JUNK_SAFE = Pattern.compile(
            "^(?!res/|assets/|lib/|META-INF/services/|r/)(?!.*\\.dex$).*$");

    private RepackUtil() {
    }

    public static void repack(File inputApk, File outFile, Set<String> filesToDelete,
                              APKLogger logger) throws IOException {
        Set<String> skip = computeSkip(inputApk, filesToDelete);
        if (logger != null && !skip.isEmpty())
            logger.logMessage("Repack: dropping " + skip.size() + " entries");
        ApkZipAlignUtil.rebuildApk(inputApk, outFile, null, null, null, skip);
    }

    private static Set<String> computeSkip(File inputApk, Set<String> filesToDelete) throws IOException {
        Set<String> skip = new HashSet<>();
        try (ZipFile zip = new ZipFile(inputApk)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                String name = entries.nextElement().getName();
                if (isSignatureFile(name) || isJunk(name, filesToDelete)) {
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

    static boolean isJunk(String name, Set<String> filesToDelete) {
        return !isProtectedPath(name) && matchesAnyRule(name, compileRules(filesToDelete));
    }

    static boolean isProtectedPath(String name) {
        return name.startsWith("res/") || name.startsWith("assets/") || name.startsWith("lib/")
                || name.startsWith("META-INF/services/") || name.startsWith("r/")
                || name.endsWith(".dex") || name.equals("AndroidManifest.xml")
                || name.equals("resources.arsc");
    }

    /**
     * Rules are literal filename suffixes unless the user typed actual regex syntax
     * (* + ? [ ] ( ) | ^ $ \\). Plain filenames containing only dots must not be treated
     * as patterns: as a regex, the dot is a wildcard and a rule like "x-a.properties"
     * would also match "x_a.properties" and delete a file nobody asked for.
     */
    static List<Pattern> compileRules(Set<String> filesToDelete) {
        List<Pattern> rules = new ArrayList<>();
        if (filesToDelete == null) return rules;
        for (String fd : filesToDelete) {
            if (fd == null || fd.isEmpty()) continue;
            if (containsRegexSyntax(fd)) {
                Pattern regex = null;
                try {
                    regex = Pattern.compile(fd);
                } catch (PatternSyntaxException ignored) {
                }
                if (regex != null) {
                    rules.add(regex);
                    rules.add(Pattern.compile(".*" + Pattern.quote(fd) + "$"));
                    continue;
                }
            }
            rules.add(Pattern.compile(".*" + Pattern.quote(fd) + "$"));
        }
        return rules;
    }

    private static boolean containsRegexSyntax(String fd) {
        for (int i = 0; i < fd.length(); i++) {
            char c = fd.charAt(i);
            if (c != '.' && "\\/[](){}*+?|^$".indexOf(c) >= 0) return true;
        }
        return false;
    }

    static boolean matchesAnyRule(String name, List<Pattern> rules) {
        for (Pattern rule : rules) {
            if (rule.matcher(name).matches()) return true;
        }
        return false;
    }
}

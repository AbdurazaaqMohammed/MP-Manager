package io.github.abdurazaaqmohammed.privilege.internal;

import io.github.abdurazaaqmohammed.util.io.PathGuards;
import io.github.abdurazaaqmohammed.util.io.ShizukuTraversablePaths;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import io.github.abdurazaaqmohammed.domain.files.SafeNumberParseRules;

/**
 * Shared single-shell listing helpers used by fallback root and Shizuku paths
 * so symlinks resolve inside the same command as {@code ls -la} without a
 * second process spawn, and Binder {@code dirStat} records parse uniformly.
 */
final class LsListingSupport {

    static final String LINKS_MARKER = "__MP_LINKS__";
    static final String TRAVERSABLE_FALLBACK_MARKER = "__MP_TRAVERSABLE_FALLBACK__";

    static final class ParsedListing {
        final File[] files;
        final boolean traversableFallback;

        ParsedListing(File[] files, boolean traversableFallback) {
            this.files = files;
            this.traversableFallback = traversableFallback;
        }
    }

    private LsListingSupport() {
    }

    /**
     * Builds a single shell script that validates {@code dirPath} as a directory,
     * runs {@code ls -la}, and resolves symlink targets in the same pass only when
     * symlinks are actually present.
     */
    static String buildSingleCallLsCommand(String dirPath) {
        String clean = (dirPath.endsWith("/") && dirPath.length() > 1)
                ? dirPath.substring(0, dirPath.length() - 1) : dirPath;
        String listTarget = clean.endsWith("/") ? clean : clean + "/";
        String cleanArg = ShellQuote.escapeShellArg(clean);
        String targetArg = ShellQuote.escapeShellArg(listTarget);
        return "test -d " + cleanArg + " || exit 4; "
                // ls fails when one entry cannot be read; keep the entries it did print.
                + "__mp_ls=$(LC_ALL=C ls -la -- " + targetArg + ") || "
                + "case \"$__mp_ls\" in *'\n'*) ;; *) exit 1 ;; esac; "
                + "printf '%s\\n' \"$__mp_ls\"; "
                + "printf '" + LINKS_MARKER + "\\n'; "
                + "__mp_nl='\n'; "
                + "case \"$__mp_ls\" in "
                + "l*|*\"$__mp_nl\"l*) "
                + "p=" + cleanArg + "; p=${p%/}; "
                + "for f in \"$p\"/* \"$p\"/.*; do "
                + "[ -L \"$f\" ] || continue; "
                + "n=${f##*/}; "
                + "[ \"$n\" = \".\" ] || [ \"$n\" = \"..\" ] && continue; "
                + "if [ -d \"$f\" ] || [ -d \"$f/\" ]; then printf 'D:%s\\n' \"$n\"; "
                + "elif [ -e \"$f\" ] || [ -L \"$f\" ]; then printf 'F:%s\\n' \"$n\"; fi; "
                + "done ;; esac";
    }

    /**
     * Combines directory listing and traversable-child probing into one shell invocation so
     * traverse-only parents like {@code /data} do not pay a second process launch on failure.
     */
    static String buildSingleCallLsOrProbeCommand(String dirPath) {
        String lsCmd = buildSingleCallLsCommand(dirPath);
        String probeCmd = ShizukuTraversablePaths.buildProbeCommand(dirPath);
        if (probeCmd == null) return lsCmd;
        return "( " + lsCmd + " ) || ( __mp_ec=$?; [ \"$__mp_ec\" -eq 4 ] && exit 4; "
                + "printf '" + TRAVERSABLE_FALLBACK_MARKER + "\\n'; " + probeCmd + " )";
    }

    static ParsedListing parseSinglePassOutput(String dirPath, String stdout, boolean asShizukuFile) {
        if (stdout == null) return new ParsedListing(null, false);
        int markerIdx = stdout.indexOf(TRAVERSABLE_FALLBACK_MARKER);
        if (markerIdx >= 0) {
            String tail = stdout.substring(markerIdx + TRAVERSABLE_FALLBACK_MARKER.length());
            File[] children = parseTraversableProbeOutput(dirPath, tail, asShizukuFile);
            return new ParsedListing((children == null || children.length == 0) ? null : children, true);
        }
        String cleanParent = PathGuards.normalizePath(dirPath);
        if (cleanParent.isEmpty()) cleanParent = dirPath;
        return new ParsedListing(parseLsWithLinksOutput(cleanParent, stdout, asShizukuFile), false);
    }

    static File[] parseLsWithLinksOutput(String cleanParent, String output, boolean asShizukuFile) {
        if (output == null) return null;
        String[] lines = output.split("\\r?\\n");
        List<File> files = new ArrayList<>();
        Map<String, Integer> linkIdxByName = new HashMap<>();
        boolean inLinksSection = false;

        for (String line : lines) {
            String trimmed = line.trim();
            if (!inLinksSection) {
                if (LINKS_MARKER.equals(trimmed)) {
                    inLinksSection = true;
                    continue;
                }
                if (trimmed.isEmpty() || trimmed.startsWith("total ")) continue;
                ParsedLsRow row = parseLsLongLine(line);
                if (row == null) continue;
                if (row.type != '-' && row.type != 'd' && row.type != 'l') continue;
                if (".".equals(row.name) || "..".equals(row.name)) continue;

                if (row.isLink) {
                    linkIdxByName.put(row.name, files.size());
                }
                files.add(makeEntry(cleanParent, row.name, row.isDir, !row.isDir, row.isLink,
                        row.isDir ? 0L : Math.max(0L, row.size), row.mtime, row.mode, asShizukuFile));
            } else {
                if (line.length() < 3) continue;
                if (line.startsWith("D:") || line.startsWith("F:")) {
                    boolean resolvedDir = line.charAt(0) == 'D';
                    String linkName = line.substring(2);
                    Integer idx = linkIdxByName.get(linkName);
                    if (idx != null) {
                        File prev = files.get(idx);
                        String prevMode = prev instanceof RootFile
                                ? ((RootFile) prev).getRootMode()
                                : (prev instanceof ShizukuFile ? ((ShizukuFile) prev).getMode() : null);
                        files.set(idx, makeEntry(cleanParent, prev.getName(), resolvedDir, !resolvedDir,
                                true, resolvedDir ? 0L : prev.length(), prev.lastModified(),
                                prevMode, asShizukuFile));
                    }
                }
            }
        }
        return files.toArray(asShizukuFile ? new ShizukuFile[0] : new File[0]);
    }

    /**
     * Parses Binder {@code dirStat} lines into {@link RootFile} or {@link ShizukuFile}
     * arrays. Supports both legacy 4-field lines and extended 6-field lines carrying
     * symlink and octal permission bits.
     */
    static File[] parseDirStatLines(String dirPath, List<String> lines, boolean asShizukuFile) {
        if (lines == null) return null;
        String cleanParent = (dirPath.endsWith("/") && dirPath.length() > 1)
                ? dirPath.substring(0, dirPath.length() - 1) : dirPath;
        List<File> files = new ArrayList<>(lines.size());
        for (String line : lines) {
            if (line == null || line.isEmpty()) continue;
            String[] parts = line.split("\037", -1);
            if (parts.length < 4) continue;
            String name = parts[0];
            if (name.isEmpty() || ".".equals(name) || "..".equals(name)) continue;
            boolean dir = "1".equals(parts[1].trim());
            long size = Math.max(0L, parseLongSafe(parts[2].trim(), 0L));
            long mtime = Math.max(0L, parseLongSafe(parts[3].trim(), 0L));
            boolean isLink = parts.length > 4 && "1".equals(parts[4].trim());
            String rawMode = parts.length > 5 ? parts[5].trim() : "";
            String mode = rawMode.isEmpty() || "-".equals(rawMode) ? null : rawMode;
            files.add(makeEntry(cleanParent, name, dir, !dir, isLink,
                    dir ? 0L : size, mtime, mode, asShizukuFile));
        }
        return files.toArray(asShizukuFile ? new ShizukuFile[0] : new File[0]);
    }

    /** Parses probed traversable children from {@link ShizukuTraversablePaths}. */
    static File[] parseTraversableProbeOutput(String dirPath, String stdout, boolean asShizukuFile) {
        List<ShizukuTraversablePaths.ProbedChild> records = ShizukuTraversablePaths.parseProbeRecords(stdout);
        if (records.isEmpty()) return null;
        String cleanParent = PathGuards.normalizePath(dirPath);
        List<File> files = new ArrayList<>(records.size());
        for (ShizukuTraversablePaths.ProbedChild record : records) {
            ParsedLsRow meta = record.lsLine != null ? parseLsLongLine(record.lsLine) : null;
            boolean isLink = meta != null && meta.isLink;
            long mtime = meta != null ? meta.mtime : 0L;
            String mode = meta != null ? meta.mode : null;
            files.add(makeEntry(cleanParent, record.name, true, false, isLink,
                    0L, mtime, mode, asShizukuFile));
        }
        return files.toArray(asShizukuFile ? new ShizukuFile[0] : new File[0]);
    }

    private static ParsedLsRow parseLsLongLine(String line) {
        if (line == null) return null;
        Matcher matcher = RootManager.LS_LONG_LINE.matcher(line);
        if (!matcher.matches()) return null;
        String rawMode = matcher.group(1);
        char type = rawMode.charAt(0);
        String name = matcher.group(4);
        int arrow = name.indexOf(" -> ");
        if (arrow > 0) name = name.substring(0, arrow);
        if (name.isEmpty()) return null;
        long size = parseLongSafe(matcher.group(2), 0L);
        long mtime = RootManager.parseLsDateTimeFlexible(matcher.group(3));
        String mode = rawMode.length() > 1 ? rawMode.substring(1) : null;
        return new ParsedLsRow(type, name, size, mtime, mode, type == 'd', type == 'l');
    }

    private static final class ParsedLsRow {
        final char type;
        final String name;
        final long size;
        final long mtime;
        final String mode;
        final boolean isDir;
        final boolean isLink;

        ParsedLsRow(char type, String name, long size, long mtime, String mode,
                    boolean isDir, boolean isLink) {
            this.type = type;
            this.name = name;
            this.size = size;
            this.mtime = mtime;
            this.mode = mode;
            this.isDir = isDir;
            this.isLink = isLink;
        }
    }

    private static File makeEntry(String cleanParent, String name, boolean isDir, boolean isFile,
                                  boolean isLink, long size, long mtime, String mode,
                                  boolean asShizukuFile) {
        if (asShizukuFile) {
            String fullPath = cleanParent.endsWith("/") ? cleanParent + name : cleanParent + "/" + name;
            return new ShizukuFile(fullPath, isDir, size, mtime, isLink, mode, true);
        }
        return new RootFile(cleanParent, name, true, isDir, isFile, size, mtime, mode, isLink);
    }
    private static long parseLongSafe(String value, long fallback) {
        return SafeNumberParseRules.defaultInstance.parseLongSafe(value, fallback);
    }
}

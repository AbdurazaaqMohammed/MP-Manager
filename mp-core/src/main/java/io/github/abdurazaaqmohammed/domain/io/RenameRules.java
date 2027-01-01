package io.github.abdurazaaqmohammed.domain.io;

import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;

import org.apache.commons.io.FilenameUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure rename rules extracted from util/io/RenameUtil.java.
 * Bodies moved verbatim; see each method's origin citation.
 */
public class RenameRules {

    /**
     * Moved verbatim from util/io/RenameUtil.java:730-737 (row 1).
     */
    public static String applyFindReplace(String name, String find, String replace,
                                          boolean regex, boolean caseSensitive, Pattern compiledFind) {
        if (find == null || find.isEmpty()) return name;
        String replacement = replace == null ? "" : replace;
        if (!regex) return name.replace(find, replacement);
        Pattern pattern = compiledFind != null ? compiledFind
                : Pattern.compile(find, caseSensitive ? 0 : Pattern.CASE_INSENSITIVE);
        return pattern.matcher(name).replaceAll(replacement);
    }

    /**
     * Moved verbatim from util/io/RenameUtil.java:304-315 (row 4), renamed
     * buildRenamePlan -> buildPlans. Row 11 dedup: the inline name split at
     * origin :309 now calls itemNameOf.
     */
    public static List<RenamePlan> buildPlans(List<Object> items, String pattern, String find,
                                              String replace, boolean regex, boolean caseSensitive,
                                              Pattern compiledFind) {
        List<RenamePlan> plans = new ArrayList<>();
        int startNumber = extractStartNumber(pattern);
        for (int i = 0; i < items.size(); i++) {
            Object item = items.get(i);
            String original = itemNameOf(item);
            String processed = applyFindReplace(original, find, replace, regex, caseSensitive, compiledFind);
            String newName = applyRenameTemplate(pattern, processed, i, startNumber, items.size());
            plans.add(new RenamePlan(item, original, newName));
        }
        return plans;
    }

    /**
     * Moved verbatim from util/io/RenameUtil.java:739-782 (row 6).
     */
    public static String applyRenameTemplate(String pattern, String name, int index, int startNumber, int total) {
        if (pattern == null || pattern.isEmpty()) return name;
        String prefix = FilenameUtils.getBaseName(name);
        String ext = FilenameUtils.getExtension(name);
        String suffix = ext.isEmpty() ? "" : "." + ext;
        StringBuilder sb = new StringBuilder();
        int i = 0, len = pattern.length();
        while (i < len) {
            char c = pattern.charAt(i);
            if (c == '{') {
                int close = pattern.indexOf('}', i + 1);
                if (close > i) {
                    String token = pattern.substring(i + 1, close);
                    if (token.equals("P")) {
                        sb.append(prefix);
                        i = close + 1;
                        continue;
                    }
                    if (token.equals("S")) {
                        sb.append(suffix);
                        i = close + 1;
                        continue;
                    }
                    if (token.startsWith("z") && token.length() > 1 && isDigits(token.substring(1))) {
                        int start = Integer.parseInt(token.substring(1));
                        int num = start + index;
                        int width = Math.max(2, String.valueOf(start + total - 1).length());
                        sb.append(String.format(Locale.US, "%0" + width + "d", num));
                        i = close + 1;
                        continue;
                    }
                    if (isDigits(token)) {
                        int start = Integer.parseInt(token);
                        sb.append(start + index);
                        i = close + 1;
                        continue;
                    }
                }
            }
            sb.append(c);
            i++;
        }
        if (pattern.contains("{P}") && !pattern.contains("{S}")) sb.append(suffix);
        return sb.toString();
    }

    /**
     * Moved verbatim from util/io/RenameUtil.java:784-788 (row 7).
     */
    public static int extractStartNumber(String pattern) {
        if (pattern == null) return 0;
        Matcher m = Pattern.compile("\\{(z?)(\\d+)\\}").matcher(pattern);
        return m.find() ? Integer.parseInt(m.group(2)) : 0;
    }

    /**
     * Moved verbatim from util/io/RenameUtil.java:790-797 (row 8);
     * moves with applyRenameTemplate.
     */
    public static boolean isDigits(String s) {
        if (s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    /**
     * Moved verbatim from util/io/RenameUtil.java:574-577 and :625-628
     * (rows 9-10, duplicate split collapsed to this one home).
     */
    public static String splitParentPath(String fullPath) {
        String cleanPath = fullPath.replaceAll("/+$", "");
        String parentPath = "";
        int slash = cleanPath.lastIndexOf('/');
        if (slash >= 0) parentPath = cleanPath.substring(0, slash + 1);
        return parentPath;
    }

    /**
     * Moved verbatim from util/io/RenameUtil.java:578-579 (row 9).
     */
    public static String joinEntryPath(String parentPath, String newName, boolean isDir) {
        return parentPath + newName + (isDir ? "/" : "");
    }

    /**
     * Moved verbatim from util/io/RenameUtil.java:943-945 (row 11);
     * duplicate logic at origin :309 collapsed here.
     */
    public static String itemNameOf(Object item) {
        return item instanceof File ? ((File) item).getName() : ((ZipEntryInfo) item).getName();
    }
}
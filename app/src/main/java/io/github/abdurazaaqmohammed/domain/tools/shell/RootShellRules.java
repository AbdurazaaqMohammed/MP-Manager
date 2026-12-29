package io.github.abdurazaaqmohammed.domain.tools.shell;

import java.util.regex.Pattern;

/**
 * Extracted shell output parsing rules from RootManager.
 * Each method is extracted verbatim from the source file.
 */
public class RootShellRules {

    public static final RootShellRules defaultInstance = new RootShellRules();

    /**
     * Original method: isChmodModeValid — RootManager.java line 271
     */
    public boolean isChmodModeValid(String mode) {
        if (mode == null || mode.isEmpty()) return false;
        return mode.matches("^[0-7]{3,4}$");
    }

    /**
     * Original method: isChownOwnerValid — RootManager.java line 276
     */
    public boolean isChownOwnerValid(String owner) {
        if (owner == null || owner.isEmpty()) return false;
        return owner.matches("^[a-zA-Z0-9_]+(:[a-zA-Z0-9_]+)?$");
    }

    /**
     * Original method: isRebootModeValid — RootManager.java line 281
     */
    public boolean isRebootModeValid(String mode) {
        if (mode == null || mode.isEmpty()) return true;
        return mode.equals("recovery") || mode.equals("bootloader") || mode.equals("-p");
    }

    /**
     * Original method: parseSessionId — RootManager.java line 1588
     */
    public String parseSessionId(String output) {
        if (output == null) return null;
        int bracketStart = output.lastIndexOf('[');
        int bracketEnd = output.lastIndexOf(']');
        if (bracketStart < 0 || bracketEnd <= bracketStart) return null;
        String id = output.substring(bracketStart + 1, bracketEnd).trim();
        return id.matches("\\d+") ? id : null;
    }

    /**
     * Original method: findUidInDump — RootManager.java line 1696
     */
    public String findUidInDump(String dump) {
        // Avoid regex escapes: scan for userId=/appId= digit runs manually.
        for (String key : new String[]{"userId=", "appId="}) {
            int from = 0;
            while (true) {
                int idx = dump.indexOf(key, from);
                if (idx < 0) break;
                int s = idx + key.length();
                int e = s;
                while (e < dump.length() && Character.isDigit(dump.charAt(e))) e++;
                if (e > s) return dump.substring(s, e);
                from = s;
            }
        }
        return null;
    }

    /**
     * Original method: isStaticSystemDir — RootManager.java line 1923
     */
    public boolean isStaticSystemDir(String dir) {
        if (dir == null) return false;
        return dir.startsWith("/system") || dir.startsWith("/vendor")
                || dir.startsWith("/apex") || dir.startsWith("/product")
                || dir.startsWith("/odm") || dir.startsWith("/system_ext");
    }

    /**
     * Original method: trimTrailingSlash — RootManager.java line 2001
     */
    public String trimTrailingSlash(String path) {
        String p = path;
        while (p.endsWith("/") && p.length() > 1) p = p.substring(0, p.length() - 1);
        return p;
    }

    /**
     * Original method: parentOfPath — RootManager.java line 2007
     */
    public String parentOfPath(String norm) {
        if (norm == null || norm.isEmpty() || "/".equals(norm)) return null;
        int last = norm.lastIndexOf('/');
        if (last <= 0) return "/";
        return norm.substring(0, last);
    }

    /**
     * Original method: isAppDataDir — RootManager.java line 2168
     */
    public boolean isAppDataDir(String dirPath) {
        if (dirPath == null || dirPath.isEmpty()) return false;
        String n = dirPath.endsWith("/") && dirPath.length() > 1
                ? dirPath.substring(0, dirPath.length() - 1) : dirPath;
        if (n.equals("/data/data")) return true;
        return n.matches("^/data/user(_de)?/\\d+$");
    }
}

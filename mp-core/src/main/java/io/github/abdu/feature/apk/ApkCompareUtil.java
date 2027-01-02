package io.github.abdu.feature.apk;

import android.content.Context;
import android.content.pm.PackageInfo;

import net.lingala.zip4j.model.FileHeader;

import java.io.File;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import io.github.abdu.util.archive.ZipCompat;
import io.github.abdu.util.text.FileSize;
import io.github.abdurazaaqmohammed.utils.CertUtil;
import io.github.abdurazaaqmohammed.utils.CertUtil;

/**
 * Computes metadata, entry, permission, and signer diffs between two APK files.
 */
public class ApkCompareUtil {

    public static final class Result {
        public final String reportText;
        public final boolean hasDex1;
        public final boolean hasDex2;
        public final boolean hasArsc1;
        public final boolean hasArsc2;

        Result(String reportText, boolean hasDex1, boolean hasDex2, boolean hasArsc1, boolean hasArsc2) {
            this.reportText = reportText;
            this.hasDex1 = hasDex1;
            this.hasDex2 = hasDex2;
            this.hasArsc1 = hasArsc1;
            this.hasArsc2 = hasArsc2;
        }
    }

    public static String compare(Context context, File apk1, File apk2) {
        return analyze(context, apk1, apk2).reportText;
    }

    public static Result analyze(Context context, File apk1, File apk2) {
        StringBuilder sb = new StringBuilder();
        boolean hasDex1 = false;
        boolean hasDex2 = false;
        boolean hasArsc1 = false;
        boolean hasArsc2 = false;
        try {
            PackageInfo p1 = ApkInfoUtil.getPackageInfo(context, apk1);
            PackageInfo p2 = ApkInfoUtil.getPackageInfo(context, apk2);

            String pkg1 = p1 == null || p1.packageName == null ? "?" : p1.packageName;
            String pkg2 = p2 == null || p2.packageName == null ? "?" : p2.packageName;
            sb.append("Package:\n");
            if (pkg1.equals(pkg2)) {
                sb.append("  ").append(pkg1).append('\n');
            } else {
                sb.append("  ").append(pkg1).append("  vs  ").append(pkg2).append('\n');
                sb.append("  ⚠ Different package names!\n");
            }
            sb.append('\n');

            sb.append("Version code:\n");
            sb.append("  ").append(p1 == null ? "?" : ApkInfoUtil.getVersionCode(p1))
                    .append("  vs  ").append(p2 == null ? "?" : ApkInfoUtil.getVersionCode(p2)).append('\n');
            sb.append('\n');

            sb.append("Version name:\n");
            sb.append("  ").append(p1 == null || p1.versionName == null ? "?" : p1.versionName)
                    .append("  vs  ").append(p2 == null || p2.versionName == null ? "?" : p2.versionName).append('\n');
            sb.append('\n');

            sb.append("Min SDK:\n");
            sb.append("  ").append(p1 == null ? "?" : ApkInfoUtil.getMinSdk(p1))
                    .append("  vs  ").append(p2 == null ? "?" : ApkInfoUtil.getMinSdk(p2)).append('\n');
            sb.append('\n');

            sb.append("Target SDK:\n");
            sb.append("  ").append(p1 == null || p1.applicationInfo == null ? "?" : p1.applicationInfo.targetSdkVersion)
                    .append("  vs  ").append(p2 == null || p2.applicationInfo == null ? "?" : p2.applicationInfo.targetSdkVersion).append('\n');
            sb.append('\n');

            long fileSize1 = apk1 != null ? apk1.length() : 0L;
            long fileSize2 = apk2 != null ? apk2.length() : 0L;
            sb.append("APK file size:\n");
            sb.append("  ").append(FileSize.getHumanReadableFileSize(fileSize1))
                    .append("  vs  ").append(FileSize.getHumanReadableFileSize(fileSize2))
                    .append(" (").append(formatSignedDelta(fileSize2 - fileSize1)).append(")\n\n");

            Map<String, long[]> entries1 = getEntries(apk1);
            Map<String, long[]> entries2 = getEntries(apk2);
            long uncomp1 = sumUncompressedSizes(entries1);
            long uncomp2 = sumUncompressedSizes(entries2);
            sb.append("Size (uncompressed):\n");
            sb.append("  ").append(FileSize.getHumanReadableFileSize(uncomp1))
                    .append("  vs  ").append(FileSize.getHumanReadableFileSize(uncomp2))
                    .append(" (").append(formatSignedDelta(uncomp2 - uncomp1)).append(")\n\n");

            if (entries1 != null) {
                for (String name : entries1.keySet()) {
                    String lower = name.toLowerCase(Locale.ROOT);
                    // Root entries only: a .dex in a subdirectory is not a dex of this APK.
                    if (lower.endsWith(".dex") && lower.indexOf('/') < 0) hasDex1 = true;
                    if ("resources.arsc".equals(lower)) hasArsc1 = true;
                }
            }
            if (entries2 != null) {
                for (String name : entries2.keySet()) {
                    String lower = name.toLowerCase(Locale.ROOT);
                    if (lower.endsWith(".dex") && lower.indexOf('/') < 0) hasDex2 = true;
                    if ("resources.arsc".equals(lower)) hasArsc2 = true;
                }
            }
            compareEntries(entries1, entries2, sb);

            comparePermissions(p1, p2, sb);

            sb.append("Signer SHA-256:\n");
            try {
                List<X509Certificate> c1 = CertUtil.getCertificates(apk1);
                List<X509Certificate> c2 = CertUtil.getCertificates(apk2);
                String f1 = c1.isEmpty() ? "?" : CertUtil.getSha256(c1.get(0));
                String f2 = c2.isEmpty() ? "?" : CertUtil.getSha256(c2.get(0));
                sb.append("  ").append(f1).append('\n');
                sb.append("  ").append(f2).append('\n');
                if (!"?".equals(f1) && !"?".equals(f2)) {
                    sb.append(f1.equals(f2) ? "  ✓ Same signer" : "  ⚠ Different signers").append('\n');
                }
            } catch (Exception e) {
                sb.append("  Failed to read signatures: ").append(e.getMessage()).append('\n');
            }
        } catch (Exception e) {
            sb.append("Error: ").append(e.getMessage());
        }
        return new Result(sb.toString().trim(), hasDex1, hasDex2, hasArsc1, hasArsc2);
    }

    private static String formatSignedDelta(long delta) {
        if (delta == 0) return "0 B";
        return (delta > 0 ? "+" : "-") + FileSize.getHumanReadableFileSize(Math.abs(delta));
    }

    private static void compareEntries(Map<String, long[]> entries1, Map<String, long[]> entries2, StringBuilder sb) {
        if (entries1 == null || entries2 == null) return;

        int same = 0;
        List<String> modified = new ArrayList<>();
        List<String> added = new ArrayList<>();
        List<String> removed = new ArrayList<>();
        for (Map.Entry<String, long[]> e : entries2.entrySet()) {
            String name = e.getKey();
            long[] v2 = e.getValue();
            long[] v1 = entries1.get(name);
            if (v1 == null) added.add(name);
            else if (v1[1] != v2[1] || v1[0] != v2[0]) modified.add(name);
            else same++;
        }
        for (String name : entries1.keySet()) {
            if (!entries2.containsKey(name)) removed.add(name);
        }
        Collections.sort(modified, String.CASE_INSENSITIVE_ORDER);
        Collections.sort(added, String.CASE_INSENSITIVE_ORDER);
        Collections.sort(removed, String.CASE_INSENSITIVE_ORDER);

        sb.append("Entries:\n");
        sb.append("  Identical: ").append(same).append('\n');
        sb.append("  Modified: ").append(modified.size()).append('\n');
        sb.append("  Added: ").append(added.size()).append('\n');
        sb.append("  Removed: ").append(removed.size()).append('\n');
        if (!modified.isEmpty()) {
            sb.append("\nModified entries:\n");
            appendCapped(sb, modified, 20);
        }
        if (!added.isEmpty()) {
            sb.append("\nAdded entries:\n");
            appendCapped(sb, added, 20);
        }
        if (!removed.isEmpty()) {
            sb.append("\nRemoved entries:\n");
            appendCapped(sb, removed, 20);
        }
        sb.append('\n');
    }

    private static void appendCapped(StringBuilder sb, List<String> list, int cap) {
        for (int i = 0; i < list.size() && i < cap; i++) sb.append("  ").append(list.get(i)).append('\n');
        if (list.size() > cap) sb.append("  … and ").append(list.size() - cap).append(" more\n");
    }

    private static long sumUncompressedSizes(Map<String, long[]> entries) {
        if (entries == null) return 0L;
        long sum = 0L;
        for (long[] v : entries.values()) sum += v[0];
        return sum;
    }

    private static Map<String, long[]> getEntries(File apk) {
        if (apk == null || !apk.isFile()) return null;
        Map<String, long[]> map = new HashMap<>();
        try {
            List<FileHeader> headers = ZipCompat.listHeaders(apk);
            if (headers == null) return null;
            for (FileHeader h : headers) {
                if (h == null || h.isDirectory()) continue;
                map.put(h.getFileName(), new long[]{h.getUncompressedSize(), h.getCrc()});
            }
            return map;
        } catch (Exception e) {
            return null;
        }
    }

    private static void comparePermissions(PackageInfo p1, PackageInfo p2, StringBuilder sb) {
        if (p1 == null && p2 == null) return;
        String[] perms1 = p1 != null && p1.requestedPermissions != null ? p1.requestedPermissions : new String[0];
        String[] perms2 = p2 != null && p2.requestedPermissions != null ? p2.requestedPermissions : new String[0];

        Set<String> set1 = new HashSet<>();
        for (String p : perms1) if (p != null) set1.add(p);
        Set<String> set2 = new HashSet<>();
        for (String p : perms2) if (p != null) set2.add(p);

        List<String> only1 = new ArrayList<>();
        List<String> only2 = new ArrayList<>();
        for (String p : set1) if (!set2.contains(p)) only1.add(p);
        for (String p : set2) if (!set1.contains(p)) only2.add(p);
        Collections.sort(only1, String.CASE_INSENSITIVE_ORDER);
        Collections.sort(only2, String.CASE_INSENSITIVE_ORDER);

        if (only1.isEmpty() && only2.isEmpty()) return;
        sb.append("Permissions:\n");
        if (!only1.isEmpty()) {
            sb.append("  Removed (only in #1):\n");
            for (String p : only1) sb.append("    ").append(p).append('\n');
        }
        if (!only2.isEmpty()) {
            sb.append("  Added (only in #2):\n");
            for (String p : only2) sb.append("    ").append(p).append('\n');
        }
        sb.append('\n');
    }
}

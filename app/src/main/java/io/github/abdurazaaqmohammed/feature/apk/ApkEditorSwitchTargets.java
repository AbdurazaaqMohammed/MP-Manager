package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Intent;
import android.text.TextUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import io.github.abdurazaaqmohammed.feature.api.FeaturePortsHolder;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;

/**
 * Companion-editor target resolution for the DEX and ARSC editor pair.
 * Extracted verbatim from ui/apk/ApkEditorSwitcher so the UI keeps only
 * launch and styling concerns.
 */
public final class ApkEditorSwitchTargets {

    private static final Pattern DEX_ENTRY_PATTERN = Pattern.compile("^classes(\\d*)\\.dex$");
    private static final String ARSC_SWITCH_CACHE_PREFIX = "arsc_switch_";

    private ApkEditorSwitchTargets() {
    }

    public static final class Target {
        public final File archiveFile;
        public final File directSiblingFile;
        public final List<String> dexEntryNames;
        public final String scopeKey;
        public final String displayName;

        public Target(File archiveFile, File directSiblingFile, List<String> dexEntryNames,
               String scopeKey, String displayName) {
            this.archiveFile = archiveFile;
            this.directSiblingFile = directSiblingFile;
            this.dexEntryNames = Collections.unmodifiableList(new ArrayList<>(dexEntryNames));
            this.scopeKey = scopeKey;
            this.displayName = displayName;
        }
    }

    /**
     * Resolves a companion {@code resources.arsc} target for a {@code DexEditorActivity} launch intent,
     * or {@code null} when no companion resource table exists.
     */
    public static Target resolveArscFromDex(Intent dexIntent) {
        if (dexIntent == null) return null;
        ArrayList<String> dexPaths = dexIntent.getStringArrayListExtra("SelectedDexFiles");
        String firstDexPath = (dexPaths != null && !dexPaths.isEmpty()) ? dexPaths.get(0) : null;

        File archive = firstExistingFile(
                dexIntent.getStringExtra("zipFilePath"),
                dexIntent.getStringExtra("apkPath"));
        if (archive == null && !TextUtils.isEmpty(firstDexPath)) {
            archive = io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway()
                    .archiveForStagedFile(firstDexPath);
        }
        if (archive != null && archive.isFile() && archive.canRead()) {
            try (ZipFile zf = new ZipFile(archive)) {
                if (zf.getEntry("resources.arsc") != null) {
                    return new Target(archive, null, Collections.emptyList(),
                            "apk:" + canonicalPath(archive), archive.getName());
                }
            } catch (Exception ignored) {
            }
            return null;
        }

        if (!TextUtils.isEmpty(firstDexPath)) {
            File dexFile = new File(firstDexPath);
            if (FeaturePortsHolder.get().dexWorkspaceRepository().workspaceFor(dexFile) != null) return null;
            File parent = dexFile.getParentFile();
            if (parent != null) {
                File arsc = findLocalArscCandidate(parent);
                if (arsc == null && "dex".equals(parent.getName()) && parent.getParentFile() != null) {
                    arsc = findLocalArscCandidate(parent.getParentFile());
                }
                if (arsc != null && arsc.getParentFile() != null) {
                    File scopeDir = arsc.getParentFile();
                    return new Target(null, arsc, Collections.emptyList(),
                            "dir:" + canonicalPath(scopeDir), scopeDir.getName());
                }
            }
        }
        return null;
    }

    /**
     * Resolves companion DEX entries/files for an {@code ArscEditorPlusActivity} session,
     * or {@code null} when no companion DEX files exist.
     */
    public static Target resolveDexFromArsc(Intent arscIntent, File arscFile, File apkFile) {
        File archive = apkFile;
        if (archive == null && arscIntent != null) {
            archive = firstExistingFile(
                    arscIntent.getStringExtra("apkPath"),
                    arscIntent.getStringExtra("zipFilePath"));
        }
        if (archive != null && archive.isFile() && archive.canRead()) {
            List<String> dexEntries = new ArrayList<>();
            try (ZipFile zf = new ZipFile(archive)) {
                Enumeration<? extends ZipEntry> entries = zf.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    if (entry.isDirectory()) continue;
                    String name = entry.getName();
                    if (DEX_ENTRY_PATTERN.matcher(name).matches()) {
                        dexEntries.add(name);
                    }
                }
            } catch (Exception ignored) {
                return null;
            }
            if (dexEntries.isEmpty()) return null;
            dexEntries.sort(Comparator.comparingInt(ApkEditorSwitchTargets::dexOrderIndex));
            return new Target(archive, null, dexEntries,
                    "apk:" + canonicalPath(archive), archive.getName());
        }

        if (arscFile != null && arscFile.getParentFile() != null) {
            File parent = arscFile.getParentFile();
            if (parent.getName().startsWith(ARSC_SWITCH_CACHE_PREFIX)) return null;
            List<File> localDex = new ArrayList<>();
            collectLocalDexFiles(parent, localDex);
            File dexSubdir = new File(parent, "dex");
            if (dexSubdir.isDirectory()) {
                collectLocalDexFiles(dexSubdir, localDex);
            }
            if (!localDex.isEmpty()) {
                localDex.sort(Comparator.comparingInt(f -> dexOrderIndex(f.getName())));
                List<String> dexPaths = new ArrayList<>(localDex.size());
                for (File f : localDex) {
                    dexPaths.add(f.getAbsolutePath());
                }
                return new Target(null, parent, dexPaths,
                        "dir:" + canonicalPath(parent), parent.getName());
            }
        }
        return null;
    }

    private static File findLocalArscCandidate(File dir) {
        if (dir == null || !dir.isDirectory()) return null;
        File arsc = new File(dir, "resources.arsc");
        return arsc.isFile() && arsc.canRead() ? arsc : null;
    }

    private static void collectLocalDexFiles(File dir, List<File> out) {
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child != null && child.isFile() && child.canRead()
                    && DEX_ENTRY_PATTERN.matcher(child.getName()).matches()) {
                out.add(child);
            }
        }
    }

    private static int dexOrderIndex(String name) {
        if (name == null) return Integer.MAX_VALUE;
        Matcher m = DEX_ENTRY_PATTERN.matcher(name);
        if (!m.matches()) return Integer.MAX_VALUE;
        String num = m.group(1);
        if (num == null || num.isEmpty()) return 1;
        try {
            return Integer.parseInt(num);
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }

    private static File firstExistingFile(String... candidates) {
        for (String path : candidates) {
            if (TextUtils.isEmpty(path)) continue;
            File f = new File(path);
            if (f.isFile() && f.canRead()) return f;
        }
        return null;
    }

    private static String canonicalPath(File file) {
        try {
            return file.getCanonicalPath();
        } catch (Exception e) {
            return file.getAbsolutePath();
        }
    }
}

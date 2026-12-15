package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;

import com.reandroid.apk.APKLogger;
import com.reandroid.apkeditor.compile.BuildOptions;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.re.apk.FastDexPatch;
import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.util.archive.Aapt2Jni;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

/**
 * Compiles a decompiled APK folder with AAPT2 instead of REAndroid's
 * resource encoder: {@code aapt2 compile} the res directory, {@code aapt2
 * link} it with the text manifest against a downloaded framework, assemble
 * smali with the bundled smali assembler, then merge everything into the
 * output APK. The folder must carry text resources (xml decode type or an
 * AAPT2 resource decode); dump-text XML from {@code aapt2 dump xmltree} is
 * not compilable source and aapt2 will say so in the build log.
 */
public final class Aapt2ApkBuilder {
    private Aapt2ApkBuilder() {
    }

    static final Pattern MIN_SDK_PATTERN = Pattern.compile("android:minSdkVersion\\s*=\\s*\"(\\d+)\"");
    static final Pattern TARGET_SDK_PATTERN = Pattern.compile("android:targetSdkVersion\\s*=\\s*\"(\\d+)\"");

    static Integer parseSdkVersion(File manifest, Pattern pattern) {
        try (InputStream in = new FileInputStream(manifest)) {
            byte[] buffer = new byte[262144];
            int read = in.read(buffer);
            if (read <= 0) return null;
            String text = new String(buffer, 0, read, StandardCharsets.UTF_8);
            Matcher m = pattern.matcher(text);
            return m.find() ? Integer.valueOf(m.group(1)) : null;
        } catch (Exception e) {
            return null;
        }
    }

    public static File build(Context context, BuildOptions options, APKLogger logger,
                             TransferControl control) throws Exception {
        File binary = Aapt2BinaryManager.binary(context);
        if (binary == null) {
            if (Aapt2BinaryManager.is16KbPageDevice()) {
                throw new IOException("AAPT2 requires a 16KB-aligned binary on 16KB page-size devices");
            }
            throw new IOException("AAPT2 is not installed on this device");
        }
        File folder = options.inputFile;
        File manifest = new File(folder, "AndroidManifest.xml");
        if (!manifest.isFile()) {
            throw new IOException("AAPT2 build needs a text AndroidManifest.xml in the decompiled "
                    + "folder; re-decompile with xml or aapt2 decode type");
        }
        File resDir = resolveResDir(folder, options.resDirName);
        if (!resDir.isDirectory()) {
            throw new IOException("Resources folder not found: " + resDir.getPath());
        }
        File output = options.outputFile;
        if (output.exists() && !output.delete()) {
            throw new IOException("Cannot replace existing output: " + output.getPath());
        }
        long offset = Aapt2BinaryManager.mainOffset(context);
        File work = new File(context.getCacheDir(), "aapt2-build-" + UUID.randomUUID());
        if (!work.mkdirs() && !work.isDirectory()) {
            throw new IOException("Cannot create AAPT2 build workspace");
        }
        List<File> tempFiles = new ArrayList<>();
        boolean complete = false;
        try {
            if (control != null) control.checkpoint();
            if (logger != null) logger.logMessage("Compiling resources with AAPT2 ...");
            File resZip = new File(work, "res.zip");
            runAapt2(binary, offset, work, logger, "compile",
                    "aapt2", "compile", "--dir", resDir.getAbsolutePath(), "-o", resZip.getAbsolutePath());
            if (!resZip.isFile() || resZip.length() == 0) {
                throw new IOException("AAPT2 produced no compiled resources");
            }

            Integer minSdk = parseSdkVersion(manifest, MIN_SDK_PATTERN);
            Integer targetSdk = parseSdkVersion(manifest, TARGET_SDK_PATTERN);
            File baseApk = new File(work, "base.apk");
            List<File> frameworks = frameworkCandidates(context, targetSdk != null ? targetSdk : minSdk);
            IOException linkFailure = null;
            boolean linked = false;
            for (File framework : frameworks) {
                if (logger != null) logger.logMessage("Linking with framework " + framework.getName() + " ...");
                List<String> link = new ArrayList<>();
                link.add("aapt2");
                link.add("link");
                link.add("-o");
                link.add(baseApk.getAbsolutePath());
                link.add("--manifest");
                link.add(manifest.getAbsolutePath());
                link.add("-I");
                link.add(framework.getAbsolutePath());
                if (minSdk != null) {
                    link.add("--min-sdk-version");
                    link.add(String.valueOf(minSdk));
                }
                if (targetSdk != null) {
                    link.add("--target-sdk-version");
                    link.add(String.valueOf(targetSdk));
                }
                File assets = assetsDir(folder);
                if (assets.isDirectory()) {
                    link.add("-A");
                    link.add(assets.getAbsolutePath());
                }
                link.add(resZip.getAbsolutePath());
                try {
                    runAapt2(binary, offset, work, logger, "link", link.toArray(new String[0]));
                    linked = true;
                    break;
                } catch (IOException e) {
                    linkFailure = e;
                    // Some downloaded framework tables have unaligned entries
                    // aapt2 rejects outright; an older framework usually links.
                    String msg = String.valueOf(e.getMessage());
                    if (!msg.contains("failed to load include path")
                            && !msg.contains("Failed to load resources table")) {
                        throw e;
                    }
                    if (logger != null) {
                        logger.logMessage("Framework " + framework.getName()
                                + " rejected by AAPT2; trying an older framework");
                    }
                    if (baseApk.exists()) baseApk.delete();
                }
            }
            if (!linked) {
                throw linkFailure != null ? linkFailure : new IOException("AAPT2 link produced no APK");
            }
            if (!baseApk.isFile() || baseApk.length() == 0) {
                throw new IOException("AAPT2 link produced no APK");
            }

            if (control != null) control.checkpoint();
            Map<String, File> additions = new LinkedHashMap<>();
            collectDexAdditions(folder, minSdk != null ? minSdk : 24, logger, additions, tempFiles);
            collectLibAdditions(folder, additions);
            ApkZipAlignUtil.rebuildApk(baseApk, output, null, null, additions, null);
            ApkZipAlignUtil.ensureInstallable(output);
            complete = true;
            if (logger != null) logger.logMessage("Saved to: " + output.getName());
            return output;
        } finally {
            for (File t : tempFiles) t.delete();
            deleteTree(work);
            if (!complete && output.exists() && output.length() == 0) output.delete();
        }
    }

    /**
     * Locates the compile-ready res directory. REAndroid xml decodes nest
     * it as {@code resources/package_1/res} (with assets under
     * {@code root/assets}); AAPT2 decodes and plain unzips use {@code res}.
     */
    static File resolveResDir(File folder, String resDirName) {
        if (resDirName != null) return new File(folder, resDirName);
        File res = new File(folder, "res");
        if (res.isDirectory()) return res;
        File nested = new File(folder, "resources/package_1/res");
        if (nested.isDirectory()) return nested;
        return new File(folder, "resources");
    }

    static File assetsDir(File folder) {
        File assets = new File(folder, "assets");
        if (assets.isDirectory()) return assets;
        return new File(folder, "root/assets");
    }

    /**
     * Link candidates in order: the preferred API framework (when already
     * downloaded and verified), then downloaded frameworks newest-first.
     * Newer REAndroid framework tables can carry unaligned entries aapt2
     * rejects, so the caller retries down this list on include-path errors.
     */
    static List<File> frameworkCandidates(Context context, Integer preferredApi) throws IOException {
        int api = preferredApi != null ? preferredApi : 34;
        List<File> candidates = new ArrayList<>();
        try {
            candidates.add(FrameworkExtractor.ensureFrameworkExtracted(context, api));
        } catch (IOException missing) {
            // Fall through to whatever frameworks are already downloaded.
        }
        File dir = UiPrefs.frameworkDir(context);
        File[] files = dir.listFiles();
        List<File> downloaded = new ArrayList<>();
        if (files != null) {
            for (File f : files) {
                if (parseFrameworkApi(f.getName()) != null && !candidates.contains(f)) {
                    downloaded.add(f);
                }
            }
        }
        downloaded.sort((a, b) -> Integer.compare(parseFrameworkApi(b.getName()),
                parseFrameworkApi(a.getName())));
        for (File f : downloaded) {
            if (candidates.size() >= 5) break;
            candidates.add(f);
        }
        if (candidates.isEmpty()) {
            // Throws the precise not-downloaded error for the preferred API.
            FrameworkExtractor.ensureFrameworkExtracted(context, api);
        }
        return candidates;
    }

    static Integer parseFrameworkApi(String fileName) {
        // android_<api>.apk framework entries.
        if (fileName == null || !fileName.startsWith("android_") || !fileName.endsWith(".apk")) return null;
        try {
            return Integer.valueOf(fileName.substring("android_".length(), fileName.length() - 4));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static void collectDexAdditions(File folder, int apiLevel, APKLogger logger,
                                            Map<String, File> additions, List<File> tempFiles) throws Exception {
        List<File> smaliDirs = new ArrayList<>();
        for (File child : folder.listFiles()) {
            if (child == null || !child.isDirectory()) continue;
            if ("smali".equals(child.getName()) || child.getName().startsWith("smali_classes")) {
                smaliDirs.add(child);
            }
        }
        smaliDirs.sort((a, b) -> a.getName().compareTo(b.getName()));
        for (File smaliDir : smaliDirs) {
            String dexName = "smali".equals(smaliDir.getName())
                    ? "classes.dex"
                    : "classes" + smaliDir.getName().substring("smali_classes".length()) + ".dex";
            File miniDex = FastDexPatch.assembleMiniDex(null, smaliDir, apiLevel, logger);
            tempFiles.add(miniDex);
            additions.put(dexName, miniDex);
        }
        if (!smaliDirs.isEmpty()) return;
        File rawDex = new File(folder, "classes.dex");
        if (rawDex.isFile()) additions.put("classes.dex", rawDex);
        File dexDir = new File(folder, "dex");
        if (dexDir.isDirectory()) {
            File[] dexFiles = dexDir.listFiles();
            if (dexFiles != null) {
                for (File f : dexFiles) {
                    if (f.isFile() && f.getName().toLowerCase().endsWith(".dex")) {
                        additions.put(f.getName(), f);
                    }
                }
            }
        }
        if (additions.isEmpty() && logger != null) {
            logger.logMessage("No smali or dex found; building a resources-only APK");
        }
    }

    private static void collectLibAdditions(File folder, Map<String, File> additions) {
        File libDir = new File(folder, "lib");
        File entryRoot = folder;
        if (!libDir.isDirectory()) {
            // REAndroid decodes keep non-res root files under root/.
            libDir = new File(folder, "root/lib");
            entryRoot = new File(folder, "root");
        }
        if (!libDir.isDirectory()) return;
        collectNested(libDir, entryRoot, additions);
    }

    private static void collectNested(File dir, File root, Map<String, File> additions) {
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.isDirectory()) {
                collectNested(child, root, additions);
            } else if (child.isFile()) {
                String rel = root.toURI().relativize(child.toURI()).getPath();
                additions.put(rel, child);
            }
        }
    }

    static void runAapt2(File binary, long offset, File work, APKLogger logger,
                                 String stage, String... command) throws Exception {
        File log = File.createTempFile("aapt2-" + stage + "-", ".log", work);
        try {
            int exit = Aapt2Jni.run(binary, command, log, work, offset);
            String output = readLog(log);
            if (exit == 0) {
                if (logger != null && !output.isEmpty()) logger.logMessage(output);
                return;
            }
            String detail = output.isEmpty() ? "no output" : output;
            if (exit == -100) throw new IOException("AAPT2 " + stage + ": runner could not load the binary: " + detail);
            if (exit == -101) throw new IOException("AAPT2 " + stage + ": entry point was not found: " + detail);
            if (exit < 0) throw new IOException("AAPT2 " + stage + " failed (" + exit + "): " + detail);
            throw new IOException("AAPT2 " + stage + " failed (exit " + exit + "): " + detail);
        } finally {
            log.delete();
        }
    }

    private static String readLog(File log) {
        try (InputStream in = new FileInputStream(log)) {
            byte[] buffer = new byte[65536];
            int read = in.read(buffer);
            return read > 0 ? new String(buffer, 0, read, StandardCharsets.UTF_8).trim() : "";
        } catch (Exception e) {
            return "";
        }
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        file.delete();
    }
}

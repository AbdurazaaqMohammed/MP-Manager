package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;

import com.reandroid.apk.APKLogger;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import io.github.abdurazaaqmohammed.re.apk.FastDexPatch;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/**
 * Single-folder compiles from a decompiled tree, without a whole-APK build:
 * a {@code res}/{@code resources} folder becomes {@code resources.arsc}
 * (aapt2 compile + link, arsc extracted), a {@code smali} folder becomes
 * {@code classes.dex} (or {@code classes<N>.dex} for {@code smali_classes<N>}).
 */
public final class FolderCompiler {
    private FolderCompiler() {
    }

    public enum Kind {RESOURCES, SMALI}

    public static Kind kindOf(File folder) {
        if (folder == null || !folder.isDirectory()) return null;
        String name = folder.getName();
        if ("res".equals(name) || "resources".equals(name)) return Kind.RESOURCES;
        if (isSmaliFolderName(name)) return Kind.SMALI;
        return null;
    }

    public static boolean isResourceFolder(File folder) {
        return kindOf(folder) == Kind.RESOURCES;
    }

    public static boolean isSmaliFolder(File folder) {
        return kindOf(folder) == Kind.SMALI;
    }

    static boolean isSmaliFolderName(String name) {
        return "smali".equals(name) || name.startsWith("smali_classes");
    }

    /** The dex file name a smali folder assembles to. */
    static String dexNameFor(String smaliDirName) {
        if ("smali".equals(smaliDirName)) return "classes.dex";
        return "classes" + smaliDirName.substring("smali_classes".length()) + ".dex";
    }

    /** Nearest ancestor (including the folder itself, up to 6 levels) with a text manifest. */
    static File findManifest(File folder) {
        File dir = folder;
        for (int i = 0; dir != null && i < 6; i++) {
            File manifest = new File(dir, "AndroidManifest.xml");
            if (manifest.isFile()) return manifest;
            dir = dir.getParentFile();
        }
        return null;
    }

    /**
     * The directory aapt2 should compile for a resources-kind folder:
     * itself when it is a res dir, its {@code package_1/res} when it is a
     * REAndroid {@code resources} root, else its {@code res} child.
     */
    static File resolveCompileResDir(File folder) {
        if ("res".equals(folder.getName())) return folder;
        File nested = new File(folder, "package_1/res");
        if (nested.isDirectory()) return nested;
        File res = new File(folder, "res");
        if (res.isDirectory()) return res;
        return folder;
    }

    public static File compileResources(Context context, File resFolder, APKLogger logger,
                                        TransferControl control) throws Exception {
        File binary = Aapt2BinaryManager.binary(context);
        if (binary == null) {
            if (Aapt2BinaryManager.is16KbPageDevice()) {
                throw new IOException("AAPT2 requires a 16KB-aligned binary on 16KB page-size devices");
            }
            throw new IOException("AAPT2 is not installed on this device");
        }
        File resDir = resolveCompileResDir(resFolder);
        if (!resDir.isDirectory()) {
            throw new IOException("Resources folder not found: " + resDir.getPath());
        }
        File manifest = findManifest(resFolder);
        if (manifest == null) {
            throw new IOException("No AndroidManifest.xml found above " + resFolder.getPath()
                    + "; resources can only link inside a decompiled APK folder");
        }
        File work = new File(context.getCacheDir(), "aapt2-resfolder-" + resFolder.getName() + "-" + System.nanoTime());
        if (!work.mkdirs() && !work.isDirectory()) {
            throw new IOException("Cannot create AAPT2 workspace");
        }
        try {
            if (control != null) control.checkpoint();
            File resZip = new File(work, "res.zip");
            Aapt2ApkBuilder.runAapt2(binary, Aapt2BinaryManager.mainOffset(context), work, logger, "compile",
                    "aapt2", "compile", "--dir", resDir.getAbsolutePath(), "-o", resZip.getAbsolutePath());
            Integer minSdk = Aapt2ApkBuilder.parseSdkVersion(manifest, Aapt2ApkBuilder.MIN_SDK_PATTERN);
            Integer targetSdk = Aapt2ApkBuilder.parseSdkVersion(manifest, Aapt2ApkBuilder.TARGET_SDK_PATTERN);
            File linked = new File(work, "linked.apk");
            IOException linkFailure = null;
            boolean linkedOk = false;
            for (File framework : Aapt2ApkBuilder.frameworkCandidates(context,
                    targetSdk != null ? targetSdk : minSdk)) {
                List<String> link = new ArrayList<>();
                link.add("aapt2");
                link.add("link");
                link.add("-o");
                link.add(linked.getAbsolutePath());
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
                link.add(resZip.getAbsolutePath());
                try {
                    Aapt2ApkBuilder.runAapt2(binary, Aapt2BinaryManager.mainOffset(context), work,
                            logger, "link", link.toArray(new String[0]));
                    linkedOk = true;
                    break;
                } catch (IOException e) {
                    linkFailure = e;
                    String msg = String.valueOf(e.getMessage());
                    if (!msg.contains("failed to load include path")
                            && !msg.contains("Failed to load resources table")) {
                        throw e;
                    }
                    if (linked.exists()) linked.delete();
                }
            }
            if (!linkedOk) {
                throw linkFailure != null ? linkFailure : new IOException("AAPT2 link produced no APK");
            }
            File parent = resDir.getAbsoluteFile().getParentFile();
            File output = FileUtils.getUnusedFile(new File(parent, "resources.arsc"));
            extractEntry(linked, "resources.arsc", output);
            return output;
        } finally {
            deleteTree(work);
        }
    }

    public static File compileSmali(File smaliDir, APKLogger logger) throws Exception {
        if (smaliDir == null || !smaliDir.isDirectory()) {
            throw new IOException("Smali folder not found: " + smaliDir);
        }
        Integer minSdk = null;
        File manifest = findManifest(smaliDir);
        if (manifest != null) {
            minSdk = Aapt2ApkBuilder.parseSdkVersion(manifest, Aapt2ApkBuilder.MIN_SDK_PATTERN);
        }
        File miniDex = FastDexPatch.assembleMiniDex(null, smaliDir, minSdk != null ? minSdk : 24, logger);
        File parent = smaliDir.getAbsoluteFile().getParentFile();
        File output = FileUtils.getUnusedFile(new File(parent, dexNameFor(smaliDir.getName())));
        try (InputStream in = new FileInputStream(miniDex);
             OutputStream out = new FileOutputStream(output)) {
            byte[] buffer = new byte[32768];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
        } finally {
            miniDex.delete();
        }
        return output;
    }

    private static void extractEntry(File apk, String entryName, File output) throws IOException {
        try (ZipFile zip = new ZipFile(apk)) {
            ZipEntry entry = zip.getEntry(entryName);
            if (entry == null) throw new IOException(entryName + " missing from linked APK");
            try (InputStream in = zip.getInputStream(entry);
                 OutputStream out = new FileOutputStream(output)) {
                byte[] buffer = new byte[32768];
                int read;
                while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            }
        }
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        file.delete();
    }
}

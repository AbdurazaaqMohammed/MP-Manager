package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;

import com.reandroid.apk.APKLogger;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Enumeration;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.util.archive.Aapt2Jni;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/**
 * Resource-only decompile with the on-demand AAPT2 binary: every binary XML
 * entry (manifest + {@code res/**}{@code .xml}) is decoded with
 * {@code aapt2 dump xmltree} to a text file at the same relative path, other
 * {@code res/} files and {@code resources.arsc} are copied verbatim, and the
 * resource table / badging dumps are saved alongside. Code, dex and assets
 * are left out; for a full editable project use the REAndroid engine.
 */
public final class Aapt2ResourceDecompiler {
    private Aapt2ResourceDecompiler() {
    }

    public static final class Result {
        public File dir;
        public int xmlFiles;
        public int copiedFiles;
        public int failedXml;
    }

    /** Binary XML entries decode via xmltree; the manifest sits at the root. */
    static boolean isBinaryXmlEntry(String name) {
        return "AndroidManifest.xml".equals(name)
                || (name.startsWith("res/") && name.toLowerCase(Locale.ROOT).endsWith(".xml"));
    }

    /** Non-XML resources are copied byte-for-byte next to the decoded XML. */
    static boolean isCopiedResourceEntry(String name) {
        return "resources.arsc".equals(name)
                || (name.startsWith("res/") && !name.toLowerCase(Locale.ROOT).endsWith(".xml"));
    }

    static File unusedOutputDir(File input) {
        String name = input.getName();
        String base = name.toLowerCase(Locale.ROOT).endsWith(".apk")
                ? name.substring(0, name.length() - 4) : name;
        File parent = input.getAbsoluteFile().getParentFile();
        File dir = new File(parent, base + "_aapt2res");
        int i = 0;
        while (dir.exists()) {
            i++;
            dir = new File(parent, base + "_aapt2res_" + i);
        }
        return dir;
    }

    public static Result decompile(Context context, File input, APKLogger logger,
                                   TransferControl control) throws Exception {
        File binary = Aapt2BinaryManager.binary(context);
        if (binary == null) {
            if (Aapt2BinaryManager.is16KbPageDevice()) {
                throw new IOException("AAPT2 requires a 16KB-aligned binary on 16KB page-size devices");
            }
            throw new IOException("AAPT2 is not installed on this device");
        }
        return decompile(binary, Aapt2BinaryManager.mainOffset(context), context.getCacheDir(),
                input, logger, control, context.getString(R.string.aapt2_decompile_no_resources));
    }

    static Result decompile(File binary, long mainOffset, File cacheDir, File input,
                            APKLogger logger, TransferControl control,
                            String noResourcesMessage) throws Exception {
        if (input == null || !input.isFile()) throw new IOException("Input APK is unavailable");
        if (binary == null || !binary.isFile()) throw new IOException("AAPT2 is unavailable for this device");

        Result result = new Result();
        File outDir = unusedOutputDir(input);
        if (!outDir.mkdirs() && !outDir.isDirectory()) {
            throw new IOException("Cannot create output folder: " + outDir.getPath());
        }
        result.dir = outDir;
        boolean complete = false;
        try (ZipFile zip = new ZipFile(input)) {
            if (zip.getEntry("AndroidManifest.xml") == null) {
                throw new IOException(noResourcesMessage);
            }
            Enumeration<? extends ZipEntry> entries = zip.entries();
            int seen = 0;
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                boolean binaryXml = isBinaryXmlEntry(name);
                boolean copied = !binaryXml && isCopiedResourceEntry(name);
                if (entry.isDirectory() || (!binaryXml && !copied)) continue;
                if (control != null) control.checkpoint();
                File target = new File(outDir, name);
                File parent = target.getParentFile();
                if (parent != null && !parent.mkdirs() && !parent.isDirectory()) {
                    throw new IOException("Cannot create folder for " + name);
                }
                if (binaryXml) {
                    boolean ok = runDump(binary, mainOffset, cacheDir, target,
                            "aapt2", "dump", "xmltree", "--file", name, input.getAbsolutePath());
                    if (ok && target.isFile() && target.length() > 0) {
                        result.xmlFiles++;
                    } else {
                        // The target holds aapt2's error text, not a decode.
                        target.delete();
                        result.failedXml++;
                        if (logger != null) logger.logMessage("AAPT2 could not decode " + name);
                    }
                } else {
                    try (InputStream in = zip.getInputStream(entry);
                         OutputStream out = new FileOutputStream(target)) {
                        byte[] buffer = new byte[32768];
                        int read;
                        while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
                    }
                    result.copiedFiles++;
                }
                seen++;
                if (logger != null && seen % 25 == 0) {
                    logger.logMessage("Decoded " + seen + " resource entries");
                }
            }
            if (result.xmlFiles == 0 && result.copiedFiles == 0) {
                throw new IOException(noResourcesMessage);
            }
            // Whole-table dumps ride along as plain text for reference.
            runDump(binary, mainOffset, cacheDir, new File(outDir, "resources.txt"),
                    "aapt2", "dump", "resources", input.getAbsolutePath());
            runDump(binary, mainOffset, cacheDir, new File(outDir, "badging.txt"),
                    "aapt2", "dump", "badging", input.getAbsolutePath());
            complete = true;
            return result;
        } finally {
            if (!complete) deleteTreeQuietly(outDir);
        }
    }

    private static boolean runDump(File binary, long mainOffset, File cacheDir, File target,
                                   String... command) {
        try {
            int exit = Aapt2Jni.run(binary, command, target, cacheDir, mainOffset);
            return exit == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private static void deleteTreeQuietly(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTreeQuietly(child);
        file.delete();
    }
}

package io.github.abdu.feature.hardening;

import android.content.Context;

import com.apk.axml.ResourceTableParser;
import com.apk.axml.aXMLDecoder;
import com.apk.axml.aXMLEncoder;
import com.apk.axml.aXMLUtils.StringPoolChunk;
import com.apk.axml.serializableItems.ResEntry;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

/**
 * Applies {@link ManifestHardening} to an APK copy: decode the binary
 * manifest, run the policy on its text form, re-encode with the original
 * string-pool encoding and resource table, then rebuild the zip with the new
 * manifest. The source APK is never modified.
 */
public final class ApkHardener {

    public static final String ENTRY_MANIFEST = "AndroidManifest.xml";
    public static final String ENTRY_RESOURCES = "resources.arsc";

    /** {@code output} is null when the plan produced no edits. */
    public record Result(File output, ManifestHardening.Plan plan) {}

    private ApkHardener() {}

    public static Result apply(Context context, File apk, Set<ManifestHardening.Rule> rules,
                               File output) throws Exception {
        if (apk == null || !apk.isFile()) {
            throw new IOException("Not a file: " + apk);
        }
        byte[] manifest;
        List<ResEntry> resources = null;
        Set<String> signatureEntries;
        try (ZipFile zip = new ZipFile(apk)) {
            FileHeader manifestHeader = zip.getFileHeader(ENTRY_MANIFEST);
            if (manifestHeader == null) {
                throw new IOException("APK has no " + ENTRY_MANIFEST);
            }
            try (InputStream in = zip.getInputStream(manifestHeader)) {
                manifest = readAll(in);
            }
            // The manifest bytes change below, so any source signature becomes
            // stale: collect META-INF entries to drop them from the rebuild
            // instead of shipping a hardened APK with an invalid v1 signature.
            // A later signing pass (if requested) regenerates them. (§8.98)
            Set<String> allNames = new HashSet<>();
            for (FileHeader header : zip.getFileHeaders()) {
                if (header.getFileName() != null) allNames.add(header.getFileName());
            }
            signatureEntries = metaInfSkip(allNames);
            FileHeader resHeader = zip.getFileHeader(ENTRY_RESOURCES);
            if (resHeader != null) {
                try (InputStream in = zip.getInputStream(resHeader)) {
                    resources = new ResourceTableParser(in).parse();
                } catch (Exception ignored) {
                    // AAPTs that ship a malformed table still harden; symbolic
                    // references then fall back to raw @refs on encode.
                }
            }
        }

        String decoded = new aXMLDecoder(new ByteArrayInputStream(manifest), resources).decodeAsString();
        if (ManifestHardening.isSplitRequired(decoded)) {
            throw new IOException(
                    "Split APKs (android:isSplitRequired) cannot be hardened as a single APK");
        }
        ManifestHardening.Plan plan = ManifestHardening.plan(decoded, rules);
        if (!plan.hasChanges()) {
            return new Result(null, plan);
        }

        byte[] encoded = new aXMLEncoder().encodeString(
                plan.xml(), context, resources, poolEncoding(manifest));
        File staged = new File(context.getCacheDir(),
                "hardened-manifest-" + System.nanoTime() + ".xml");
        try {
            write(staged, encoded);
            rebuildAtomically(apk, output,
                    Collections.singletonMap(ENTRY_MANIFEST, staged), signatureEntries);
        } finally {
            //noinspection ResultOfMethodCallIgnored
            staged.delete();
        }
        return new Result(output, plan);
    }

    /** Resolves the manifest application class to a DEX type descriptor. */
    public static String applicationClassType(File apk) throws Exception {
        if (apk == null || !apk.isFile()) {
            throw new IOException("Not a file: " + apk);
        }
        byte[] manifest;
        List<ResEntry> resources = null;
        try (ZipFile zip = new ZipFile(apk)) {
            FileHeader manifestHeader = zip.getFileHeader(ENTRY_MANIFEST);
            if (manifestHeader == null) {
                throw new IOException("APK has no " + ENTRY_MANIFEST);
            }
            try (InputStream in = zip.getInputStream(manifestHeader)) {
                manifest = readAll(in);
            }
            FileHeader resHeader = zip.getFileHeader(ENTRY_RESOURCES);
            if (resHeader != null) {
                try (InputStream in = zip.getInputStream(resHeader)) {
                    resources = new ResourceTableParser(in).parse();
                } catch (Exception ignored) {
                    // Symbolic references then decode as raw @refs; the
                    // application name is a literal string in practice.
                }
            }
        }
        String decoded = new aXMLDecoder(new ByteArrayInputStream(manifest), resources)
                .decodeAsString();
        return ManifestHardening.applicationClass(decoded);
    }

    /** Entry names under {@code META-INF/} to skip when rebuilding a hardened copy. */
    static Set<String> metaInfSkip(Set<String> entryNames) {
        Set<String> skip = new HashSet<>();
        for (String name : entryNames) {
            if (name != null && name.startsWith("META-INF/")) skip.add(name);
        }
        return skip;
    }

    /**
     * Rebuilds into a sibling temp file and atomically moves it over
     * {@code output}, so a failed rebuild never leaves a partial APK at the
     * advertised output path (§8.73). The temp file is deleted on failure.
     */
    static void rebuildAtomically(File input, File output,
                                  Map<String, File> replacements,
                                  Set<String> skip) throws IOException {
        File parent = output.getAbsoluteFile().getParentFile();
        File tmp = new File(parent, output.getName() + ".tmp-" + System.nanoTime());
        try {
            ApkZipAlignUtil.rebuildApk(input, tmp, replacements, null, null, skip);
            try {
                Files.move(tmp.toPath(), output.toPath(), StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp.toPath(), output.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException | RuntimeException e) {
            try {
                Files.deleteIfExists(tmp.toPath());
            } catch (IOException ignored) {
            }
            throw e;
        }
    }

    /** String-pool encoding of the existing manifest, so re-encoding keeps its size class. */
    private static StringPoolChunk.Encoding poolEncoding(byte[] manifest) {
        if (manifest.length < 28) return null;
        int flags = (manifest[24] & 0xFF)
                | ((manifest[25] & 0xFF) << 8)
                | ((manifest[26] & 0xFF) << 16)
                | ((manifest[27] & 0xFF) << 24);
        return (flags & 0x100) != 0 ? StringPoolChunk.Encoding.UTF8 : StringPoolChunk.Encoding.UNICODE;
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(8192, in.available()));
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
        return out.toByteArray();
    }

    private static void write(File file, byte[] bytes) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(bytes);
        }
    }
}

package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.tukaani.xz.XZInputStream;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.security.MessageDigest;
import java.util.Locale;

import io.github.abdurazaaqmohammed.feature.api.FeaturePortsHolder;
import io.github.abdurazaaqmohammed.privilege.internal.NativeToolManager;
import io.github.abdurazaaqmohammed.util.archive.Aapt2Jni;
import io.github.abdurazaaqmohammed.util.io.CancellableHttp;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/**
 * Downloads the Android AAPT2 binary on first use instead of shipping it in
 * every APK.
 *
 * <p>The pinned runtime pack is downloaded once. The binary for the
 * device ABI is extracted and verified, and its {@code DF_1_PIE} flag is
 * cleared so {@link Aapt2Jni} can {@code dlopen()} it. The patched file is
 * verified against a hard-coded SHA-256 before every run.</p>
 */
public final class Aapt2BinaryManager {
    private static final String LEGACY_URL =
            "https://github.com/rendiix/termux-aapt/releases/download/termux-sdk-tools-34.0.0/"
                    + "termux-sdk-tools-34.0.0.tar.xz";
    public static final String DEFAULT_URL =
            "https://github.com/AbdurazaaqMohammed/MP-Manager/releases/download/tool-packs-v1/aapt2-16k-v1.tar.xz";
    private static final String BINARY_NAME = "aapt2";
    private static final long MAX_ARCHIVE = 32L * 1024 * 1024;
    private static final long MAX_BINARY = 16L * 1024 * 1024;
    private static final long DF_1_PIE = 0x08000000L;

    public interface Progress {
        void onProgress(long done, long total);
    }

    private static final class Abi {
        final String abi;
        final String archiveDir;
        final String rawSha256;
        final String patchedSha256;
        final long rawSize;
        final long mainOffset;

        Abi(String abi, String archiveDir, String rawSha256, String patchedSha256,
            long rawSize, long mainOffset) {
            this.abi = abi;
            this.archiveDir = archiveDir;
            this.rawSha256 = rawSha256;
            this.patchedSha256 = patchedSha256;
            this.rawSize = rawSize;
            this.mainOffset = mainOffset;
        }

        String entryPath() {
            return "prebuilt-binary/" + archiveDir + "/" + BINARY_NAME;
        }
    }

    // Use the source-built 16 KiB pack for 64-bit devices.
    // Keep the Termux 34 pack for 32-bit devices.
    // Verify each binary before installation and execution.
    private static final Abi[] ABIS = {
            new Abi("arm64-v8a", "arm64",
                    "7d1dd1d3d6e7ff22ba7a6b42c201c915a06746980507f4de857b4c4122fb816e",
                    "846a11a7a9ed25661680dad648faec2907992d4a66f03b082451db9c9e6a4301",
                    5610960L, 0x127614L),
            new Abi("armeabi-v7a", "arm",
                    "7315ad6fc23817b9c72595db3299410ab0f623a5e7fb68675b9344d858cdeb1a",
                    "aabd84b8cb2f04cb1571d16e6f08762ca275cba8ed39f5640f29f08c2bddb2e5",
                    2231168L, 0x72DB9L),
            new Abi("x86", "i686",
                    "709f5e2249617b1c8effe911ecabe2dccb6538aac8a587a2aeb14b9c9508103c",
                    "b0b043d7879bc544b0538e3ce79eca2ca6d691d5d284c75242ee2725bff579d3",
                    3901004L, 0x12FCF5L),
            new Abi("x86_64", "x86-64",
                    "e73c6fd086105628e86fc003cef75198bb747c79b1becd1ead54f311dd2017cb",
                    "e4e36efa5ede80b00ddd237e4be9e8b70c537f6fc193a2e56578f3632abb75c3",
                    5800800L, 0x1092b0L),
    };

    private Aapt2BinaryManager() {
    }

    private static Abi currentAbi() {
        String abi = NativeToolManager.deviceAbi();
        for (Abi candidate : ABIS) {
            if (candidate.abi.equals(abi)) return candidate;
        }
        return null;
    }

    private static String baseUrl(Context context) {
        try {
            String custom = FeaturePortsHolder.get().appSettingsPrefs().getString("aapt2_url", "").trim();
            if (!custom.isEmpty() && !LEGACY_URL.equals(custom)) return custom;
        } catch (Exception ignored) {
        }
        Abi abi = currentAbi();
        return abi != null && ("arm64-v8a".equals(abi.abi) || "x86_64".equals(abi.abi))
                ? DEFAULT_URL : LEGACY_URL;
    }

    public static File baseDir(Context context) {
        return io.github.abdurazaaqmohammed.util.misc.AddonsDir.migrateDir(
                context, "aapt2", new File(context.getNoBackupFilesDir(), "aapt2"));
    }

    private static File cacheFile(Context context, Abi abi) {
        return new File(new File(FeaturePortsHolder.get().filesDirs().noBackupFilesDir(),
                "aapt2/" + abi.abi), BINARY_NAME);
    }

    public static boolean isReady(Context context) {
        return Aapt2Jni.isAvailable() && isDownloaded(context);
    }

    public static boolean isDownloaded(Context context) {
        Abi abi = currentAbi();
        return abi != null && matches(cacheFile(context, abi), abi.patchedSha256);
    }

    /** Returns the verified, executable AAPT2 file, or null when not installed. */
    public static File binary(Context context) {
        Abi abi = currentAbi();
        if (abi == null) return null;
        File file = cacheFile(context, abi);
        return matches(file, abi.patchedSha256) ? file : null;
    }

    public static long mainOffset(Context context) {
        Abi abi = currentAbi();
        return abi == null ? -1 : abi.mainOffset;
    }

    public static String approximateSizeMb() {
        return "~5 MB";
    }

    public static boolean is16KbPageDevice() {
        try {
            return android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE) > 4096L;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static synchronized void download(Context context, Progress progress) throws Exception {
        download(context, progress, null);
    }

    public static synchronized void download(Context context, Progress progress,
                                             TransferControl control) throws Exception {
        Abi abi = currentAbi();
        if (abi == null) throw new IOException("No AAPT2 build for this device architecture");
        if (!Aapt2Jni.isAvailable()) throw new IOException("AAPT2 runner is unavailable in this build");
        if (is16KbPageDevice() && !("arm64-v8a".equals(abi.abi) || "x86_64".equals(abi.abi))) {
            throw new IOException("16KB page-size device detected: bundled AAPT2 uses 4KB ELF alignment and cannot be loaded on 16KB devices.");
        }

        File target = cacheFile(context, abi);
        if (matches(target, abi.patchedSha256)) return;
        File parent = target.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("Cannot create AAPT2 storage directory");
        }

        File archive = File.createTempFile("aapt2-", ".tar.xz", FeaturePortsHolder.get().filesDirs().cacheDir());
        File extracted = File.createTempFile("aapt2-bin-", ".part", FeaturePortsHolder.get().filesDirs().cacheDir());
        try {
            CancellableHttp.download(baseUrl(context), archive, MAX_ARCHIVE, control,
                    progress == null ? null : progress::onProgress);
            if (archive.length() > MAX_ARCHIVE) throw new IOException("Downloaded archive is too large");
            if (control != null) control.checkpoint();

            extract(archive, abi.entryPath(), extracted);
            if (control != null) control.checkpoint();
            if (extracted.length() != abi.rawSize) {
                throw new IOException("Unexpected AAPT2 size (" + extracted.length() + " bytes)");
            }
            if (!abi.rawSha256.equalsIgnoreCase(sha256(extracted))) {
                throw new IOException("Downloaded AAPT2 failed checksum verification");
            }

            clearPieFlag(extracted);
            if (!abi.patchedSha256.equalsIgnoreCase(sha256(extracted))) {
                throw new IOException("Could not prepare AAPT2 for this device");
            }
            extracted.setReadable(true, true);
            extracted.setExecutable(true, true);
            extracted.setWritable(false, false);

            if (target.exists() && !target.delete()) {
                throw new IOException("Cannot replace the existing AAPT2 binary");
            }
            if (!extracted.renameTo(target)) {
                throw new IOException("Cannot install the AAPT2 binary");
            }
        } finally {
            if (archive.exists()) archive.delete();
            if (extracted.exists()) extracted.delete();
        }
    }

    private static void extract(File archive, String wantedEntry, File destination) throws IOException {
        try (InputStream raw = new BufferedInputStream(new FileInputStream(archive));
             XZInputStream xz = new XZInputStream(raw);
             TarArchiveInputStream tar = new TarArchiveInputStream(xz)) {
            TarArchiveEntry entry;
            while ((entry = tar.getNextEntry()) != null) {
                if (entry.isDirectory() || !wantedEntry.equals(entry.getName())) continue;
                if (entry.getSize() > MAX_BINARY) throw new IOException("AAPT2 entry is too large");
                try (OutputStream out = new FileOutputStream(destination)) {
                    byte[] buffer = new byte[65536];
                    long total = 0;
                    int count;
                    while ((count = tar.read(buffer)) != -1) {
                        total += count;
                        if (total > MAX_BINARY) throw new IOException("AAPT2 entry is too large");
                        out.write(buffer, 0, count);
                    }
                }
                return;
            }
        }
        throw new IOException("AAPT2 is missing from the downloaded archive");
    }

    /**
     * Clears DF_1_PIE so Android's dynamic linker allows dlopen() on the PIE
     * executable. Everything else in the ELF stays untouched.
     */
    static void clearPieFlag(File file) throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(file, "rw")) {
            byte[] ident = new byte[16];
            raf.readFully(ident);
            if (ident[0] != 0x7f || ident[1] != 'E' || ident[2] != 'L' || ident[3] != 'F') {
                throw new IOException("Not an ELF file");
            }
            boolean is64 = ident[4] == 2;
            boolean littleEndian = ident[5] == 1;

            long phoff = readInt(raf, is64 ? 0x20 : 0x1c, is64, littleEndian) & 0xffffffffL;
            int phentsize = readShort(raf, is64 ? 0x36 : 0x2a, littleEndian);
            int phnum = readShort(raf, is64 ? 0x38 : 0x2c, littleEndian);

            long dynamicOffset = -1;
            long dynamicSize = 0;
            for (int i = 0; i < phnum; i++) {
                long ph = phoff + (long) i * phentsize;
                long type = readInt(raf, ph, false, littleEndian);
                if (type != 2) continue; // PT_DYNAMIC
                dynamicOffset = is64
                        ? readLong(raf, ph + 8, littleEndian)
                        : readInt(raf, ph + 4, false, littleEndian) & 0xffffffffL;
                dynamicSize = is64
                        ? readLong(raf, ph + 32, littleEndian)
                        : readInt(raf, ph + 16, false, littleEndian) & 0xffffffffL;
                break;
            }
            if (dynamicOffset < 0) throw new IOException("ELF has no dynamic section");

            int entrySize = is64 ? 16 : 8;
            for (long pos = dynamicOffset; pos + entrySize <= dynamicOffset + dynamicSize; pos += entrySize) {
                long tag = is64
                        ? readLong(raf, pos, littleEndian)
                        : readInt(raf, pos, false, littleEndian) & 0xffffffffL;
                if (tag != 0x6ffffffbL) continue; // DT_FLAGS_1
                long value = is64
                        ? readLong(raf, pos + 8, littleEndian)
                        : readInt(raf, pos + 4, false, littleEndian) & 0xffffffffL;
                if ((value & DF_1_PIE) == 0) return;
                long updated = value & ~DF_1_PIE;
                if (is64) {
                    writeLong(raf, pos + 8, updated, littleEndian);
                } else {
                    writeInt(raf, pos + 4, (int) updated, littleEndian);
                }
                return;
            }
            throw new IOException("ELF has no DT_FLAGS_1 entry");
        }
    }

    private static long readLong(RandomAccessFile raf, long offset, boolean littleEndian) throws IOException {
        raf.seek(offset);
        long value = raf.readLong();
        return littleEndian ? Long.reverseBytes(value) : value;
    }

    private static void writeLong(RandomAccessFile raf, long offset, long value,
                                  boolean littleEndian) throws IOException {
        raf.seek(offset);
        raf.writeLong(littleEndian ? Long.reverseBytes(value) : value);
    }

    private static long readInt(RandomAccessFile raf, long offset, boolean is64,
                                boolean littleEndian) throws IOException {
        if (is64) return readLong(raf, offset, littleEndian);
        raf.seek(offset);
        int value = raf.readInt();
        return (littleEndian ? Integer.reverseBytes(value) : value) & 0xffffffffL;
    }

    private static void writeInt(RandomAccessFile raf, long offset, int value,
                                 boolean littleEndian) throws IOException {
        raf.seek(offset);
        raf.writeInt(littleEndian ? Integer.reverseBytes(value) : value);
    }

    private static int readShort(RandomAccessFile raf, long offset, boolean littleEndian)
            throws IOException {
        raf.seek(offset);
        int value = raf.readUnsignedShort();
        return littleEndian ? Integer.reverseBytes(value) >>> 16 : value;
    }

    private static boolean matches(File file, String expectedSha256) {
        if (file == null || !file.isFile() || file.length() == 0) return false;
        try {
            return expectedSha256.equalsIgnoreCase(sha256(file));
        } catch (Exception ignored) {
            return false;
        }
    }

    private static String sha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new BufferedInputStream(new FileInputStream(file))) {
            byte[] buffer = new byte[65536];
            int count;
            while ((count = in.read(buffer)) != -1) digest.update(buffer, 0, count);
        }
        StringBuilder result = new StringBuilder();
        for (byte value : digest.digest()) {
            result.append(String.format(Locale.ROOT, "%02x", value));
        }
        return result.toString();
    }
}

package io.github.abdurazaaqmohammed.domain.apk.flutter;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;
import net.lingala.zip4j.model.FileHeader;

/**
 * Universal Flutter SSL Pinning bypass patcher.
 * Patches BoringSSL's session_verify_cert_chain in libflutter.so to always return 1 (verify success).
 */
public final class FlutterSslPatcher {

    // ARM64 Patch: "mov w0, #1; ret" (0x52800020, 0xD65F03C0)
    private static final byte[] PATCH_ARM64 = {
            (byte) 0x20, (byte) 0x00, (byte) 0x80, (byte) 0x52,
            (byte) 0xC0, (byte) 0x03, (byte) 0x5F, (byte) 0xD6
    };

    // ARMv7 Thumb Patch: "movs r0, #1; bx lr"
    private static final byte[] PATCH_ARM_THUMB = {
            (byte) 0x01, (byte) 0x20, (byte) 0x70, (byte) 0x47
    };

    // x86_64 Patch: "mov eax, 1; ret"
    private static final byte[] PATCH_X86_64 = {
            (byte) 0xB8, (byte) 0x01, (byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0xC3
    };

    // Pattern table for ARM64 session_verify_cert_chain
    private static final byte[][] PATTERNS_ARM64 = {
            // Pattern 1: standard prologue
            new byte[]{(byte) 0xFF, (byte) 0x83, (byte) 0x00, (byte) 0xD1, (byte) 0xF6, (byte) 0x57, (byte) 0x01, (byte) 0xA9, (byte) 0xF4, (byte) 0x4F, (byte) 0x02, (byte) 0xA9, (byte) 0xFD, (byte) 0x7B, (byte) 0x03, (byte) 0xA9},
            // Pattern 2: alternate stack size
            new byte[]{(byte) 0xFF, (byte) 0x43, (byte) 0x01, (byte) 0xD1, (byte) 0xF6, (byte) 0x57, (byte) 0x02, (byte) 0xA9, (byte) 0xF4, (byte) 0x4F, (byte) 0x03, (byte) 0xA9, (byte) 0xFD, (byte) 0x7B, (byte) 0x04, (byte) 0xA9},
            // Pattern 3: newer BoringSSL variant
            new byte[]{(byte) 0xFF, (byte) 0x03, (byte) 0x01, (byte) 0xD1, (byte) 0xF8, (byte) 0x5F, (byte) 0x01, (byte) 0xA9, (byte) 0xF6, (byte) 0x57, (byte) 0x02, (byte) 0xA9, (byte) 0xF4, (byte) 0x4F, (byte) 0x03, (byte) 0xA9},
            // Pattern 4: compact prologue
            new byte[]{(byte) 0xF4, (byte) 0x03, (byte) 0x00, (byte) 0xAA, (byte) 0xFD, (byte) 0x7B, (byte) 0x02, (byte) 0xA9, (byte) 0xFD, (byte) 0x03, (byte) 0x00, (byte) 0x91}
    };

    // Pattern table for ARMv7
    private static final byte[][] PATTERNS_ARM32 = {
            new byte[]{(byte) 0x2D, (byte) 0xE9, (byte) 0xF0, (byte) 0x4F, (byte) 0x85, (byte) 0xB0},
            new byte[]{(byte) 0x2D, (byte) 0xE9, (byte) 0xF8, (byte) 0x4F, (byte) 0x86, (byte) 0xB0}
    };

    // Pattern table for x86_64 session_verify_cert_chain (applied only on unique match)
    private static final byte[][] PATTERNS_X86_64 = {
            new byte[]{0x55, 0x41, 0x57, 0x41, 0x56, 0x41, 0x55, 0x41, 0x54, 0x53, 0x48, (byte) 0x83, (byte) 0xEC},
            new byte[]{0x55, 0x41, 0x57, 0x41, 0x56, 0x41, 0x54, 0x53, 0x48, (byte) 0x83, (byte) 0xEC},
            new byte[]{0x55, 0x48, (byte) 0x89, (byte) 0xE5, 0x41, 0x57, 0x41, 0x56, 0x41, 0x55, 0x41, 0x54}
    };

    /** Machine-readable outcome of one patch attempt. UI layers format the prose. */
    public enum Outcome {
        PATCHED,
        ALREADY_PATCHED,
        FILE_NOT_FOUND,
        FILE_TOO_SMALL,
        NOT_ELF,
        UNSUPPORTED_ARCH,
        SIGNATURE_NOT_FOUND,
        AMBIGUOUS_SIGNATURE
    }

    /**
     * One patch attempt as machine fields only.
     *
     * @param outcome      the typed outcome
     * @param offset       the patch offset, or -1 when the patch did not apply
     * @param architecture the ABI name, or "Unknown" when the machine was not read
     * @param machine      the ELF machine number, or -1 when unknown
     * @param matchCount   the ambiguous signature match count, or 0
     */
    public record PatchResult(Outcome outcome, long offset, String architecture, int machine, int matchCount) {
        public boolean success() {
            return outcome == Outcome.PATCHED || outcome == Outcome.ALREADY_PATCHED;
        }
    }

    private FlutterSslPatcher() {
    }

    /**
     * Patches a standalone libflutter.so file. Creates a .bak backup before modifying.
     */
    public static PatchResult patchLibrary(File libFile) throws IOException {
        return patchLibrary(libFile, true);
    }

    private static PatchResult patchLibrary(File libFile, boolean createBackup) throws IOException {
        if (libFile == null || !libFile.isFile()) {
            return new PatchResult(Outcome.FILE_NOT_FOUND, -1, "Unknown", -1, 0);
        }

        byte[] header = new byte[20];
        try (FileInputStream fis = new FileInputStream(libFile)) {
            if (fis.read(header) < 20) {
                return new PatchResult(Outcome.FILE_TOO_SMALL, -1, "Unknown", -1, 0);
            }
        }
        if (header[0] != 0x7F || header[1] != 'E' || header[2] != 'L' || header[3] != 'F') {
            return new PatchResult(Outcome.NOT_ELF, -1, "Unknown", -1, 0);
        }

        int machine = (header[18] & 0xFF) | ((header[19] & 0xFF) << 8);
        byte[][] targetPatterns;
        byte[] patchOpcodes;
        String archName;

        if (machine == 183) { // EM_AARCH64
            targetPatterns = PATTERNS_ARM64;
            patchOpcodes = PATCH_ARM64;
            archName = "arm64-v8a";
        } else if (machine == 40) { // EM_ARM
            targetPatterns = PATTERNS_ARM32;
            patchOpcodes = PATCH_ARM_THUMB;
            archName = "armeabi-v7a";
        } else if (machine == 62) { // EM_X86_64
            targetPatterns = PATTERNS_X86_64;
            patchOpcodes = PATCH_X86_64;
            archName = "x86_64";
        } else {
            return new PatchResult(Outcome.UNSUPPORTED_ARCH, -1, "Unknown", machine, 0);
        }

        byte[] fileBytes = readFully(libFile);

        long patchOffset = -1;
        int ambiguousCount = 0;
        for (byte[] pattern : targetPatterns) {
            List<Long> matches = findSequence(fileBytes, pattern);
            if (matches.size() == 1) {
                patchOffset = matches.get(0);
                break;
            } else if (matches.size() > 1 && ambiguousCount == 0) {
                ambiguousCount = matches.size();
            }
        }

        if (patchOffset == -1) {
            if (ambiguousCount == 0) {
                for (byte[] pattern : targetPatterns) {
                    if (pattern.length <= patchOpcodes.length || pattern.length < 12) continue;
                    byte[] patchedSig = new byte[pattern.length];
                    System.arraycopy(patchOpcodes, 0, patchedSig, 0, patchOpcodes.length);
                    System.arraycopy(pattern, patchOpcodes.length, patchedSig, patchOpcodes.length,
                            pattern.length - patchOpcodes.length);
                    List<Long> patchedMatches = findSequence(fileBytes, patchedSig);
                    if (patchedMatches.size() == 1) {
                        long off = patchedMatches.get(0);
                        return new PatchResult(Outcome.ALREADY_PATCHED, off, archName, machine, 0);
                    }
                }
                return new PatchResult(Outcome.SIGNATURE_NOT_FOUND, -1, archName, machine, 0);
            }
            return new PatchResult(Outcome.AMBIGUOUS_SIGNATURE, -1, archName, machine, ambiguousCount);
        }

        if (createBackup) {
            File bak = new File(libFile.getParentFile(), libFile.getName() + ".bak");
            if (!bak.exists()) {
                FileUtils.copyFile(libFile, bak);
            }
        }

        try (RandomAccessFile raf = new RandomAccessFile(libFile, "rw")) {
            raf.seek(patchOffset);
            raf.write(patchOpcodes);
        }

        return new PatchResult(Outcome.PATCHED, patchOffset, archName, machine, 0);
    }

    /**
     * Patches all libflutter.so instances inside an APK and writes out the patched APK.
     */
    /** Non-UI progress/cancellation bridge so adapters do not need to pass a UI ProgressManager. */
    public interface Bridge {
        void checkpoint();

        void setText(String text);

        void setProgress(int progress, int max);
    }

    private static Bridge toBridge(final ProgressManager pm) {
        if (pm == null) return null;
        return new Bridge() {
            @Override public void checkpoint() { pm.control().checkpoint(); }

            @Override public void setText(String text) { pm.setText(text); }

            @Override public void setProgress(int progress, int max) { pm.setProgress(progress, max); }
        };
    }

    public static int patchApk(File apkFile, File outputApk, ProgressManager pm) throws Exception {
        return patchApk(apkFile, outputApk, toBridge(pm));
    }

    public static int patchApk(File apkFile, File outputApk, Bridge pm) throws Exception {
        if (apkFile == null || !apkFile.isFile()) throw new IOException("Invalid APK file");
        if (outputApk == null) {
            String outName = apkFile.getName().replaceFirst("(?i)\\.apk$", "_unpinned.apk");
            if (outName.equals(apkFile.getName())) outName = apkFile.getName() + "_unpinned.apk";
            outputApk = new File(apkFile.getParentFile(), outName);
        }

        int patchedCount = 0;
        File tempDir = new File(apkFile.getParentFile(), ".flutter_patch_tmp_" + System.currentTimeMillis());
        tempDir.mkdirs();

        Map<String, File> replacements = new LinkedHashMap<>();

        try {
            List<FileHeader> headers = ZipCompat.listHeaders(apkFile);
            List<String> toPatch = new ArrayList<>();
            for (FileHeader fh : headers) {
                if (fh.getFileName() != null && fh.getFileName().endsWith(FlutterDetector.LIB_FLUTTER)) {
                    toPatch.add(fh.getFileName());
                }
            }

            int totalSteps = Math.max(1, toPatch.size() + 1);
            int step = 0;
            for (String entryPath : toPatch) {
                if (pm != null) pm.checkpoint();
                if (pm != null) pm.setText("Patching " + entryPath + "…");
                File extractedLib = new File(tempDir, entryPath.replace('/', '_'));
                try (InputStream is = ZipCompat.openEntry(apkFile, entryPath);
                     OutputStream os = new FileOutputStream(extractedLib)) {
                    byte[] buf = new byte[64 * 1024];
                    int n;
                    while ((n = is.read(buf)) != -1) {
                        if (pm != null) pm.checkpoint();
                        os.write(buf, 0, n);
                    }
                }

                PatchResult res = patchLibrary(extractedLib, false);
                if (res.success() && res.outcome() != Outcome.ALREADY_PATCHED) {
                    replacements.put(entryPath, extractedLib);
                    patchedCount++;
                }
                if (pm != null) pm.setProgress(++step, totalSteps);
            }

            if (patchedCount > 0) {
                if (pm != null) {
                    pm.checkpoint();
                    pm.setText("Aligning & rebuilding APK…");
                }
                ApkZipAlignUtil.rebuildApk(apkFile, outputApk, replacements, null, null, null);
                if (pm != null) pm.setProgress(totalSteps, totalSteps);
            }
        } catch (Throwable t) {
            if (outputApk != null) {
                //noinspection ResultOfMethodCallIgnored
                outputApk.delete();
            }
            throw t;
        } finally {
            File[] files = tempDir.listFiles();
            if (files != null) {
                for (File f : files) f.delete();
            }
            tempDir.delete();
        }

        return patchedCount;
    }

    private static List<Long> findSequence(byte[] data, byte[] seq) {
        List<Long> results = new ArrayList<>();
        if (data == null || seq == null || data.length < seq.length) return results;

        int limit = data.length - seq.length;
        for (int i = 0; i <= limit; i++) {
            boolean match = true;
            for (int j = 0; j < seq.length; j++) {
                if (data[i + j] != seq[j]) {
                    match = false;
                    break;
                }
            }
            if (match) {
                results.add((long) i);
                i += seq.length - 1;
            }
        }
        return results;
    }

    private static byte[] readFully(File file) throws IOException {
        long len = file.length();
        if (len > 50L * 1024 * 1024) throw new IOException("Library file too large");
        byte[] bytes = new byte[(int) len];
        try (FileInputStream fis = new FileInputStream(file)) {
            int read = 0;
            while (read < bytes.length) {
                int n = fis.read(bytes, read, bytes.length - read);
                if (n < 0) break;
                read += n;
            }
        }
        return bytes;
    }
}

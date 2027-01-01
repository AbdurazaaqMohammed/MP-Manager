package io.github.abdurazaaqmohammed.re.decompile;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.Locale;

import io.github.abdurazaaqmohammed.re.NativeReLibraries;

/**
 * On-device AArch64 decompiler backed by the Ghidra 11.3.2 decompiler native
 * core (Apache-2.0). The shared library and its SLEIGH specs are no longer
 * packaged in the APK: they are downloaded on first use in the native RE hub
 * and loaded by {@link NativeReLibraries} (see the
 * {@code libmp_ghidra.so} exclusion in {@code app/build.gradle}). The core
 * exists for the 64-bit ABIs only, so every entry point reports availability
 * honestly and callers fall back to the structural pseudocode view on 32-bit
 * devices, when the download was declined, and on non-AArch64 files.
 *
 * <p>Static analysis only: the ELF file is parsed and lifted, never executed.
 */
public final class GhidraDecompiler {

    /** Ghidra release whose decompiler sources and language assets are provisioned at runtime. */
    public static final String GHIDRA_VERSION = "11.3.2";
    /** Target language: 64-bit little-endian AArch64, v8A baseline. */
    public static final String LANGUAGE_ID = "AARCH64:LE:64:v8A:default";
    /** Default instruction budget per function. */
    public static final int DEFAULT_MAX_INSTRUCTIONS = 20000;
    public static final int MIN_MAX_INSTRUCTIONS = 64;
    public static final int MAX_MAX_INSTRUCTIONS = 100000;

    private static final String[] SPEC_FILES = {
            "AARCH64.ldefs", "AARCH64.pspec", "AARCH64.cspec", "AARCH64.sla"
    };

    private static volatile boolean available;
    private static volatile String loadError;

    private GhidraDecompiler() {
    }

    /** Loaded-flag check only: never loads, never downloads. */
    public static boolean isAvailable() {
        return available;
    }

    /** Human-readable reason when {@link #isAvailable()} is false. */
    public static String unavailableReason() {
        if (available) return "";
        String error = loadError;
        return error == null ? "native decompiler library is not loaded" : error;
    }

    /**
     * Loads the decompiler core from an already-downloaded (or bundled) copy;
     * never downloads. Delegates to {@link NativeReLibraries}.
     *
     * @return true when the native core is loaded afterwards
     */
    public static boolean ensureLoaded(Context context) {
        return ensureLoaded(context, false);
    }

    /**
     * Ensures the decompiler core is loaded, optionally downloading it first
     * (entry flows that already obtained download consent). Download/load
     * failures are swallowed into {@code false}: callers keep the structural
     * pseudocode fallback.
     */
    public static boolean ensureLoaded(Context context, boolean allowDownload) {
        if (available || context == null) return available;
        try {
            NativeReLibraries.ensureLoaded(context, allowDownload, null);
        } catch (Exception | LinkageError ignored) {
            // Includes the 32-bit ABIs, which ship no Ghidra core at all.
        }
        return available;
    }

    /**
     * Called by {@link NativeReLibraries} right after it loads
     * {@code libmp_ghidra.so} (by name or by absolute path) to publish
     * {@link #isAvailable()} when the core reports a supported API version.
     */
    public static synchronized boolean initAfterLoad() {
        if (available) return true;
        try {
            if (nativeApiVersion() >= 1) {
                available = true;
                loadError = null;
                return true;
            }
            loadError = "native decompiler library reports an unsupported API version";
            return false;
        } catch (Throwable t) {
            // Includes UnsatisfiedLinkError on 32-bit ABIs: the decompiler
            // core is only provisioned for arm64-v8a and x86_64.
            loadError = t.getClass().getSimpleName() + ": " + t.getMessage();
            available = false;
            return false;
        }
    }

    /**
     * True when the file is a little-endian 64-bit AArch64 ELF with program
     * headers. The native loader accepts exactly this shape.
     */
    public static boolean supportsFile(File file) {
        if (file == null || !file.isFile() || file.length() < 64) return false;
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] header = new byte[64];
            int read = in.read(header);
            if (read < 64) return false;
            if (header[0] != 0x7f || header[1] != 'E' || header[2] != 'L'
                    || header[3] != 'F') {
                return false;
            }
            if (header[4] != 2) return false;  // ELFCLASS64
            if (header[5] != 1) return false;  // little-endian
            int machine = (header[18] & 0xff) | ((header[19] & 0xff) << 8);
            if (machine != 0xb7) return false; // EM_AARCH64
            int phnum = (header[56] & 0xff) | ((header[57] & 0xff) << 8);
            return phnum > 0;
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Decompiles one function into C-like pseudocode. The call is synchronous
     * and serialized inside the native core; run it off the UI thread.
     *
     * @param elf             AArch64 ELF file on disk
     * @param name            symbol name for the output header
     * @param address         virtual address of the function entry
     * @param context         app context used to locate language assets
     * @param maxInstructions instruction budget, clamped to a safe range
     * @return decompiler output, never empty
     * @throws IOException           when the provisioned specs or the ELF cannot be read
     * @throws IllegalStateException when the native core is unavailable or rejects the request
     */
    public static String decompile(Context context, File elf, String name, long address,
                                   int maxInstructions) throws IOException {
        if (!available && context != null) {
            // Already-downloaded/bundled copies only: downloading requires the
            // hub's consent dialog, which runs before analysis ever gets here.
            ensureLoaded(context, false);
        }
        if (!available) {
            throw new IllegalStateException(unavailableReason());
        }
        if (elf == null || !elf.isFile()) {
            throw new IOException("ELF file is missing");
        }
        if (!supportsFile(elf)) {
            throw new IllegalStateException(
                    "only 64-bit little-endian AArch64 ELF files can be decompiled");
        }
        int budget = Math.max(MIN_MAX_INSTRUCTIONS,
                Math.min(MAX_MAX_INSTRUCTIONS, maxInstructions));
        String symbol = symbolName(name, address);
        File specs = provisionSpecs(context);
        synchronized (GhidraDecompiler.class) {
            return nativeDecompile(elf.getAbsolutePath(), symbol, address,
                    specs.getAbsolutePath(), budget);
        }
    }

    /** Convenience overload with the default instruction budget. */
    public static String decompile(Context context, File elf, String name, long address)
            throws IOException {
        return decompile(context, elf, name, address, DEFAULT_MAX_INSTRUCTIONS);
    }

    /**
     * Locates the downloaded SLEIGH language assets. Ghidra's architecture
     * loader needs real filesystem paths; {@link NativeReLibraries} installs
     * the four spec files under {@code native-re/<abi>/ghidra/}. Installs from
     * the previous bundled build (extracted under {@code filesDir/ghidra/})
     * are still honoured when complete, so existing users keep decompiling
     * without re-downloading the specs.
     */
    static synchronized File provisionSpecs(Context context) throws IOException {
        if (context == null) {
            throw new IOException("Ghidra language specs are not downloaded yet");
        }
        File dir = NativeReLibraries.ghidraSpecsDirectory(context);
        if (isComplete(dir)) return dir;
        File legacy = new File(new File(context.getFilesDir(), "ghidra"), GHIDRA_VERSION);
        if (isComplete(legacy)) return legacy;
        throw new IOException("Ghidra language specs are not downloaded yet");
    }

    private static boolean isComplete(File dir) {
        if (dir == null || !dir.isDirectory()) return false;
        for (String name : SPEC_FILES) {
            if (!new File(dir, name).isFile()) return false;
        }
        return true;
    }

    private static String symbolName(String name, long address) {
        if (name != null) {
            String trimmed = name.trim();
            if (!trimmed.isEmpty() && trimmed.length() <= 200) {
                StringBuilder sb = new StringBuilder(trimmed.length());
                for (int i = 0; i < trimmed.length(); i++) {
                    char c = trimmed.charAt(i);
                    boolean ok = Character.isLetterOrDigit(c) || c == '_' || c == '$'
                            || c == '.' || c == ':' || c == '@' || c == '-';
                    sb.append(ok ? c : '_');
                }
                return sb.toString();
            }
        }
        return String.format(Locale.US, "FUN_%08x", address);
    }

    private static String nativeDecompile(String path, String name, long address,
                                                 String specsDir, int maxInstructions) {
        return io.github.abdurazaaqmohammed.feature.re.decompile.GhidraDecompiler.nativeDecompile(path, name, address, specsDir, maxInstructions);
    }

    private static int nativeApiVersion() {
        return io.github.abdurazaaqmohammed.feature.re.decompile.GhidraDecompiler.nativeApiVersion();
    }
}

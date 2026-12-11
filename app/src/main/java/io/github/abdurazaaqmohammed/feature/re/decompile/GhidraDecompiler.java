package io.github.abdurazaaqmohammed.feature.re.decompile;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;

/**
 * On-device AArch64 decompiler backed by the Ghidra 11.3.2 decompiler native
 * core (Apache-2.0). The shared library ships per 64-bit ABI only, so every
 * entry point reports availability honestly and callers fall back to the
 * structural pseudocode view on 32-bit devices and non-AArch64 files.
 *
 * <p>Static analysis only: the ELF file is parsed and lifted, never executed.
 */
public final class GhidraDecompiler {

    /** Ghidra release whose decompiler sources and language assets ship here. */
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
    private static final String SPECS_MARKER = ".extracted-" + GHIDRA_VERSION;

    private static final boolean AVAILABLE;
    private static final String LOAD_ERROR;

    static {
        boolean loaded = false;
        String error = null;
        try {
            System.loadLibrary("mp_ghidra");
            loaded = nativeApiVersion() >= 1;
        } catch (Throwable t) {
            // Includes UnsatisfiedLinkError on 32-bit ABIs: the decompiler
            // core is only packaged for arm64-v8a and x86_64.
            error = t.getClass().getSimpleName() + ": " + t.getMessage();
        }
        AVAILABLE = loaded;
        LOAD_ERROR = error;
    }

    private GhidraDecompiler() {
    }

    /** True when the native decompiler core is packaged for this ABI and loads. */
    public static boolean isAvailable() {
        return AVAILABLE;
    }

    /** Human-readable reason when {@link #isAvailable()} is false. */
    public static String unavailableReason() {
        if (AVAILABLE) return "";
        return LOAD_ERROR == null ? "native decompiler library is not packaged for this ABI"
                : LOAD_ERROR;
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
     * @param context         app context used to provision language assets
     * @param maxInstructions instruction budget, clamped to a safe range
     * @return decompiler output, never empty
     * @throws IOException           when assets or the ELF cannot be read
     * @throws IllegalStateException when the native core rejects the request
     */
    public static String decompile(Context context, File elf, String name, long address,
                                   int maxInstructions) throws IOException {
        if (!AVAILABLE) {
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
     * Copies the SLEIGH language assets out of the APK once per version.
     * Ghidra's architecture loader needs real filesystem paths.
     */
    static synchronized File provisionSpecs(Context context) throws IOException {
        File dir = new File(context.getFilesDir(), "ghidra/" + GHIDRA_VERSION);
        File marker = new File(dir, SPECS_MARKER);
        if (marker.isFile() && dir.isDirectory()) {
            boolean complete = true;
            for (String name : SPEC_FILES) {
                if (!new File(dir, name).isFile()) {
                    complete = false;
                    break;
                }
            }
            if (complete) return dir;
        }
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("cannot create " + dir.getAbsolutePath());
        }
        for (String name : SPEC_FILES) {
            File target = new File(dir, name);
            try (InputStream in = context.getAssets().open("ghidra/" + name);
                 OutputStream out = new FileOutputStream(target)) {
                copy(in, out);
            }
        }
        try (OutputStream out = new FileOutputStream(marker)) {
            out.write(GHIDRA_VERSION.getBytes("UTF-8"));
        }
        return dir;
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

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }
        out.flush();
    }

    private static native String nativeDecompile(String path, String name, long address,
                                                 String specsDir, int maxInstructions);

    private static native int nativeApiVersion();
}

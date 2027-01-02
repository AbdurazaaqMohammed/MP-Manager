package io.github.abdu.privilege.internal;

import android.os.ParcelFileDescriptor;

import io.github.abdu.util.io.PathGuards;
import io.github.abdu.util.text.ShellQuote;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.concurrent.TimeUnit;

// RootManager root pipe and stream transfers. Bodies move verbatim from RootManager.
public final class RootPipeStreamOps {

    private RootPipeStreamOps() {
    }

    /**
     * Streams a root-only file into a pipe and hands out the read end.
     *
     * <p>A DocumentsProvider cannot pass on a descriptor it opened with its own
     * uid, so the bytes are produced by {@code su -c cat} in a background pump
     * and the consumer reads them from the pipe. Nothing is buffered in memory,
     * so a multi-gigabyte path behaves exactly like a small one.
     */
    public static ParcelFileDescriptor openReadPipe(RootManager host, String srcPath) throws IOException {
        if (!RootAccessOps.isRootUsable(host)) throw new IOException("Root mode is disabled");
        if (srcPath == null || !srcPath.startsWith("/")) {
            throw new IOException("Refusing to read non-absolute path");
        }
        ParcelFileDescriptor[] pipe;
        try {
            pipe = ParcelFileDescriptor.createPipe();
        } catch (IOException e) {
            throw new IOException("Pipe failed: " + e.getMessage(), e);
        }
        final Process process;
        try {
            process = Runtime.getRuntime().exec(RootExecOps.suCommandForFs(host, "cat -- " + ShellQuote.escapeShellArg(srcPath)));
        } catch (IOException e) {
            closeQuietly(host, pipe[0]);
            closeQuietly(host, pipe[1]);
            throw e;
        }
        Thread pump = new Thread(() -> {
            try (InputStream in = process.getInputStream();
                 OutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])) {
                byte[] buf = new byte[131072];
                int n;
                while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            } catch (Exception ignored) {
                // A reader that closes early surfaces here; the process is reaped
                // below either way.
            } finally {
                process.destroy();
            }
        }, "mp-root-read-pump");
        pump.setDaemon(true);
        pump.start();
        return pipe[0];
    }

    public static void closeQuietly(RootManager host, ParcelFileDescriptor pfd) {
        try {
            if (pfd != null) pfd.close();
        } catch (Exception ignored) {
        }
    }

    public static long streamFromRoot(RootManager host, String srcPath, OutputStream out, long maxBytes) throws IOException {
        if (!RootAccessOps.isRootUsable(host)) throw new IOException("Root mode is disabled");
        if (srcPath == null || !srcPath.startsWith("/")) {
            throw new IOException("Refusing to read non-absolute path");
        }
        // Virtual filesystems report st_size==0 in fstat, so stream regular files via mpio RD first.
        if (!srcPath.startsWith("/proc/") && !srcPath.startsWith("/sys/") && !srcPath.startsWith("/dev/")) {
            long nativeRead = NativeRootManager.rootStreamRead(host.context, srcPath, out, maxBytes);
            if (nativeRead >= 0L) return nativeRead;
        }
        // No upfront stat and no size refusal here: the stat cost one extra su
        // spawn per read, and the cap is enforced while streaming below.
        Process process = null;
        try {
            process = Runtime.getRuntime().exec(RootExecOps.suCommandForFs(host, "cat " + ShellQuote.escapeShellArg(srcPath)));
            InputStream stdout = process.getInputStream();
            byte[] buf = new byte[262144];
            long total = 0;
            int n;
            while ((n = stdout.read(buf)) != -1) {
                total += n;
                if (total > maxBytes) {
                    process.destroyForcibly();
                    throw new IOException("File too large for preview (limit " + maxBytes + " bytes). Copy it instead.");
                }
                out.write(buf, 0, n);
            }
            out.flush();
            boolean finished = process.waitFor(300, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                throw new IOException("Read timed out: " + srcPath);
            }
            if (process.exitValue() != 0) {
                BufferedReader stderr = new BufferedReader(new InputStreamReader(process.getErrorStream()));
                StringBuilder err = new StringBuilder();
                String line;
                while ((line = stderr.readLine()) != null) {
                    if (err.length() > 0) err.append("\n");
                    err.append(line);
                }
                String detail = err.toString();
                // A path that turned out to be a directory (or a listing gone
                // wrong) yields "Is a directory"/"Not a directory" from cat;
                // surface that plainly instead of the raw shell error.
                if (detail.contains("Is a directory") || detail.contains("Not a directory")) {
                    throw new IOException("Cannot open as a file: " + srcPath);
                }
                throw new IOException("Root read failed: " + err);
            }
            return total;
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("Root read failed: " + e.getMessage());
        } finally {
            if (process != null) process.destroy();
        }
    }

    /**
     * Binary-safe root write-back: streams a local staged file into
     * {@code su -c "cat > dst"}. Using {@code cat >} (truncate) preserves the
     * existing inode owner/permissions when overwriting, which is safer than
     * {@code cp} (which could orphan perms). Refuses blocked/critical paths.
     */
    public static void streamToRoot(RootManager host, File localSrc, String dstPath) throws IOException {
        if (!RootAccessOps.isRootUsable(host)) throw new IOException("Root mode is disabled");
        if (dstPath == null || !dstPath.startsWith("/")) {
            throw new IOException("Refusing to write non-absolute path");
        }
        if (PathGuards.isPathBlocked(dstPath)) {
            throw new IOException("Blocked: refusing to write critical path: " + dstPath);
        }
        if (localSrc == null || !localSrc.isFile() || !localSrc.canRead()) {
            throw new IOException("Staged file unreadable");
        }
        if (localSrc.length() > host.MAX_STAGE_BYTES) {
            throw new IOException("File too large to write back (" + localSrc.length() + " bytes)");
        }
        if (NativeRootManager.rootStreamWrite(host.context, localSrc, dstPath)) {
            RootListCacheOps.invalidateListCache(host);
            return;
        }
        Process process = null;
        try {
            String cmd = "cat " + ShellQuote.escapeShellArg(localSrc.getAbsolutePath())
                    + " > " + ShellQuote.escapeShellArg(dstPath);
            process = Runtime.getRuntime().exec(RootExecOps.suCommandForFs(host, cmd));
            boolean finished = process.waitFor(300, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                throw new IOException("Write timed out: " + dstPath);
            }
            if (process.exitValue() != 0) {
                BufferedReader stderr = new BufferedReader(new InputStreamReader(process.getErrorStream()));
                StringBuilder err = new StringBuilder();
                String line;
                while ((line = stderr.readLine()) != null) {
                    if (err.length() > 0) err.append("\n");
                    err.append(line);
                }
                throw new IOException("Root write failed: " + err);
            }
            RootListCacheOps.invalidateListCache(host);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("Root write failed: " + e.getMessage());
        } finally {
            if (process != null) process.destroy();
        }
    }
}

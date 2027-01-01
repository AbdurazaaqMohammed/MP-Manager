package io.github.abdurazaaqmohammed.privilege.internal;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeChannelPrefsPort.Channel;
import io.github.abdurazaaqmohammed.privilege.api.WorkingModePrefsPort;
import io.github.abdurazaaqmohammed.util.misc.CorePortsHolder;
import io.github.abdurazaaqmohammed.privilege.api.FileOpsSession.CopyOp;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession.ShellResult;
import io.github.abdurazaaqmohammed.privilege.internal.PrivilegedInstaller;

import io.github.abdurazaaqmohammed.privilege.internal.RootFile;
import io.github.abdurazaaqmohammed.privilege.internal.ShellBatchControl;
import io.github.abdurazaaqmohammed.privilege.internal.ShellProcess;
import io.github.abdurazaaqmohammed.privilege.api.ShellProgress;
import io.github.abdurazaaqmohammed.privilege.internal.ShizukuManager;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.PathGuards;
import io.github.abdurazaaqmohammed.util.io.SharedStorageCompat;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.text.PackageGuards;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.os.ParcelFileDescriptor;
import androidx.preference.PreferenceManager;
import android.text.TextUtils;
import android.util.LruCache;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.domain.tools.shell.RootPathRules;
import io.github.abdurazaaqmohammed.domain.tools.shell.RootShellRules;

/** W-13 RM chain pass B (R25): root read/write pipes and streams extracted from RootManager. Collaborator holds back-ref {@code rm}. Bodies byte-identical modulo rm.-qualification of shell members. */
final class RootStreamOps {
    private final RootManager rm;

    RootStreamOps(RootManager manager) {
        this.rm = manager;
    }

    /**
     * Streams a root-only file into a pipe and hands out the read end.
     *
     * <p>A DocumentsProvider cannot pass on a descriptor it opened with its own
     * uid, so the bytes are produced by {@code su -c cat} in a background pump
     * and the consumer reads them from the pipe. Nothing is buffered in memory,
     * so a multi-gigabyte path behaves exactly like a small one.
     */
    public ParcelFileDescriptor openReadPipe(String srcPath) throws IOException {
        if (!rm.isRootUsable()) throw new IOException("Root mode is disabled");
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
            process = Runtime.getRuntime().exec(rm.suCommandForFs("cat -- " + ShellQuote.escapeShellArg(srcPath)));
        } catch (IOException e) {
            closeQuietly(pipe[0]);
            closeQuietly(pipe[1]);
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

    private static void closeQuietly(ParcelFileDescriptor pfd) {
        try {
            if (pfd != null) pfd.close();
        } catch (Exception ignored) {
        }
    }

    public long streamFromRoot(String srcPath, OutputStream out, long maxBytes) throws IOException {
        if (!rm.isRootUsable()) throw new IOException("Root mode is disabled");
        if (srcPath == null || !srcPath.startsWith("/")) {
            throw new IOException("Refusing to read non-absolute path");
        }
        // Virtual filesystems report st_size==0 in fstat, so stream regular files via mpio RD first.
        if (!srcPath.startsWith("/proc/") && !srcPath.startsWith("/sys/") && !srcPath.startsWith("/dev/")) {
            long nativeRead = NativeRootManager.rootStreamRead(rm.context, srcPath, out, maxBytes);
            if (nativeRead >= 0L) return nativeRead;
        }
        // No upfront stat and no size refusal here: the stat cost one extra su
        // spawn per read, and the cap is enforced while streaming below.
        Process process = null;
        try {
            process = Runtime.getRuntime().exec(rm.suCommandForFs("cat " + ShellQuote.escapeShellArg(srcPath)));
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
    public void streamToRoot(File localSrc, String dstPath) throws IOException {
        if (!rm.isRootUsable()) throw new IOException("Root mode is disabled");
        if (dstPath == null || !dstPath.startsWith("/")) {
            throw new IOException("Refusing to write non-absolute path");
        }
        if (PathGuards.isPathBlocked(dstPath)) {
            throw new IOException("Blocked: refusing to write critical path: " + dstPath);
        }
        if (localSrc == null || !localSrc.isFile() || !localSrc.canRead()) {
            throw new IOException("Staged file unreadable");
        }
        if (localSrc.length() > RootManager.MAX_STAGE_BYTES) {
            throw new IOException("File too large to write back (" + localSrc.length() + " bytes)");
        }
        if (NativeRootManager.rootStreamWrite(rm.context, localSrc, dstPath)) {
            rm.invalidateListCache();
            return;
        }
        Process process = null;
        try {
            String cmd = "cat " + ShellQuote.escapeShellArg(localSrc.getAbsolutePath())
                    + " > " + ShellQuote.escapeShellArg(dstPath);
            process = Runtime.getRuntime().exec(rm.suCommandForFs(cmd));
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
            rm.invalidateListCache();
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("Root write failed: " + e.getMessage());
        } finally {
            if (process != null) process.destroy();
        }
    }
}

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

/** W-13 RM chain pass B (R11+R15): path mutations and touch/ln/read/write extracted from RootManager. Collaborator holds back-ref {@code rm}. Bodies byte-identical modulo rm.-qualification of shell members. */
final class RootFileMutations {
    private final RootManager rm;

    RootFileMutations(RootManager manager) {
        this.rm = manager;
    }

    public void chmod(String path, String mode) throws IOException {
        if (!RootManager.isChmodModeValid(mode)) {
            throw new IOException("Invalid chmod mode: " + mode + ". Must be 3-4 octal digits (e.g. 755, 0644)");
        }
        if (NativeRootManager.rootChmod(rm.context, path, mode, false)) {
            rm.invalidateListCache();
            return;
        }
        ShellResult result = rm.execute("chmod " + mode + " " + ShellQuote.escapeShellArg(path));
        if (!result.isSuccess()) throw new IOException("chmod failed: " + result.error());
    }

    /**
     * chmod through the mount-namespace probe. Reading a file's mode uses
     * {@link #executeFs} while the old write path used plain {@code execute}, so
     * on devices that need the global namespace the write hit a path the target
     * was not visible at and failed.
     */
    public void chmodFs(String path, String mode) throws IOException {
        if (!RootManager.isChmodModeValid(mode)) {
            throw new IOException("Invalid chmod mode: " + mode + ". Must be 3-4 octal digits (e.g. 755, 0644)");
        }
        if (NativeRootManager.rootChmod(rm.context, path, mode, false)) {
            rm.invalidateListCache();
            return;
        }
        ShellResult result = rm.executeFs("chmod " + mode + " -- " + ShellQuote.escapeShellArg(RootManager.emulatedAlias(path)), 30);
        if (!result.isSuccess()) {
            // Retry without the namespace and alias in case the probe is wrong here.
            result = rm.execute("chmod " + mode + " -- " + ShellQuote.escapeShellArg(path), 30);
            if (!result.isSuccess()) throw new IOException("chmod failed: " + result.error());
        }
        rm.invalidateListCache();
    }

    public void chown(String path, String owner, String group) throws IOException {
        String arg;
        if (group != null) {
            if (!RootManager.isChownOwnerValid(owner + ":" + group)) {
                throw new IOException("Invalid owner/group: " + owner + ":" + group);
            }
            arg = owner + ":" + group;
        } else {
            if (!RootManager.isChownOwnerValid(owner)) {
                throw new IOException("Invalid owner: " + owner);
            }
            arg = owner;
        }
        if (NativeRootManager.rootChown(rm.context, path, owner, group, false)) {
            rm.invalidateListCache();
            return;
        }
        ShellResult result = rm.execute("chown " + arg + " " + ShellQuote.escapeShellArg(path));
        if (!result.isSuccess()) throw new IOException("chown failed: " + result.error());
    }

    public void mkdir(String path) throws IOException {
        if (NativeRootManager.rootMkdir(rm.context, path)) {
            rm.invalidateListCache();
            return;
        }
        ShellResult result = rm.executeFs("mkdir -p " + ShellQuote.escapeShellArg(path), 30);
        if (!result.isSuccess()) throw new IOException("mkdir failed: " + result.error());
        rm.invalidateListCache();
    }

    public void delete(String path) throws IOException {
        if (path == null || path.isEmpty()) {
            throw new IOException("Refusing to delete empty path");
        }
        if (PathGuards.isPathBlocked(path)) {
            throw new IOException("Blocked: refusing to delete critical path: " + path);
        }
        File file = new File(path);
        if (SharedStorageCompat.canDeleteThroughApp(file) && FileUtils.deleteTree(file, null)) {
            rm.invalidateListCache();
            return;
        }
        // The FUSE view of /storage/emulated is frequently unwritable (or not
        // even mounted) for the su shell, while the raw backing directory
        // /data/media/X is - stat/chmod already go through the alias for the
        // same reason. Without it, deletes inside Android/{data,obb,media}
        // failed silently on many ROMs.
        String target = RootManager.emulatedAlias(path);
        String failure = rmProbe("rm -rf", target, 120);
        if (failure != null) {
            // One retry on the raw path, for setups where the alias does not
            // resolve (e.g. secondary users with a different media node).
            failure = rmProbe("rm -rf", path, 120);
        }
        if (failure != null) throw new IOException("delete failed: " + failure);
        rm.invalidateListCache();
    }

    public void deleteFile(String path) throws IOException {
        if (path == null || path.isEmpty()) {
            throw new IOException("Refusing to delete empty path");
        }
        if (PathGuards.isPathBlocked(path)) {
            throw new IOException("Blocked: refusing to delete critical path: " + path);
        }
        File file = new File(path);
        if (SharedStorageCompat.canDeleteThroughApp(file) && file.delete()) {
            rm.invalidateListCache();
            return;
        }
        String target = RootManager.emulatedAlias(path);
        String failure = rmProbe("rm -f", target, 30);
        if (failure != null) failure = rmProbe("rm -f", path, 30);
        if (failure != null) throw new IOException("delete failed: " + failure);
        rm.invalidateListCache();
    }

    /**
     * Runs one {@code rm} followed by an existence probe of the same path.
     *
     * <p>The probe matters because an {@code rm} that silently did nothing (a
     * FUSE denial inside Android/data, a namespace where the target is not
     * visible) still exits 0, so only {@code [ ! -e ]} can tell the two cases
     * apart; the probe reports the @@MPFAIL marker the drain thread forwards.
     *
     * @return null when the path is gone, otherwise the failure detail
     */
    private String rmProbe(String rmKind, String target, int timeoutSeconds) {
        AtomicBoolean probeFailed =
                new AtomicBoolean(false);
        String arg = ShellQuote.escapeShellArg(target);
        ShellResult result = rm.executeFs(rmKind + " -- " + arg
                + " ; [ ! -e " + arg + " ] || echo @@MPFAIL", timeoutSeconds,
                new ShellProgress.Listener() {
                    @Override
                    public void onProgress(int filesDone, long bytesDone) {
                    }

                    @Override
                    public void onFailure() {
                        probeFailed.set(true);
                    }
                });
        if (!result.isSuccess() || probeFailed.get()) {
            return result.error() == null || result.error().isEmpty() ? "path still exists" : result.error();
        }
        return null;
    }

    public void rename(String oldPath, String newPath) throws IOException {
        rename(oldPath, newPath, null);
    }

    /**
     * Moves one path with {@code mv}, with a pause / cancel token attached.
     *
     * <p>The timeout is generous because a cross-filesystem {@code mv} streams
     * the whole payload; the transfer honours {@code control}, so a cancelled
     * move is stopped through the elevated backend instead of waiting for the
     * cap. A non-zero exit after the data landed (a failed preserve step) is
     * not a failure: the filesystem is the truth, not the exit code.
     */
    public void rename(String oldPath, String newPath, TransferControl control) throws IOException {
        if (control != null) control.checkpoint();
        if (NativeRootManager.rootRename(rm.context, oldPath, newPath)) {
            rm.invalidateListCache();
            return;
        }
        ShellResult result = rm.executeFs("mv " + ShellQuote.escapeShellArg(oldPath) + " " + ShellQuote.escapeShellArg(newPath),
                3600, null, control);
        if (!result.isSuccess() && !(isGone(oldPath) && rm.exists(newPath))) {
            throw new IOException("rename failed: " + result.error());
        }
        rm.invalidateListCache();
    }

    /** Single-path existence test that tolerates already-vanished sources. */
    private boolean isGone(String path) {
        return !rm.exists(path);
    }

    public void copyFile(String src, String dest) throws IOException {
        ShellResult result = rm.executeFs("cp -f " + ShellQuote.escapeShellArg(src) + " " + ShellQuote.escapeShellArg(dest), 60);
        if (!result.isSuccess()) throw new IOException("copy failed: " + result.error());
        rm.invalidateListCache();
    }

    /**
     * Copies with mode, ownership and timestamps in one step. Copying and then
     * fixing the timestamps separately costs two extra {@code su} spawns per
     * file, which dominates the runtime for small and empty files.
     */
    public void copyFilePreserving(String src, String dest) throws IOException {
        ShellResult result = rm.executeFs("cp -pf " + ShellQuote.escapeShellArg(src) + " " + ShellQuote.escapeShellArg(dest), 60);
        if (!result.isSuccess()) throw new IOException("copy failed: " + result.error());
        rm.invalidateListCache();
    }

    public void copyDir(String src, String dest) throws IOException {
        ShellResult result = rm.executeFs("cp -rf " + ShellQuote.escapeShellArg(src) + " " + ShellQuote.escapeShellArg(dest), 120);
        if (!result.isSuccess()) throw new IOException("copy failed: " + result.error());
        rm.invalidateListCache();
    }

    public void copyDirPreserving(String src, String dest) throws IOException {
        ShellResult result = rm.executeFs("cp -rpf " + ShellQuote.escapeShellArg(src) + " " + ShellQuote.escapeShellArg(dest), 120);
        if (!result.isSuccess()) throw new IOException("copy failed: " + result.error());
        rm.invalidateListCache();
    }

    public void touch(String path) throws IOException {
        if (NativeRootManager.rootTouch(rm.context, path, -1L)) {
            rm.invalidateListCache();
            return;
        }
        ShellResult result = rm.executeFs("touch " + ShellQuote.escapeShellArg(path), 30);
        if (!result.isSuccess()) throw new IOException("touch failed: " + result.error());
        rm.invalidateListCache();
    }

    public void ln(String target, String link) throws IOException {
        if (NativeRootManager.rootSymlink(rm.context, target, link, true)) {
            rm.invalidateListCache();
            return;
        }
        ShellResult result = rm.executeFs("ln -sf " + ShellQuote.escapeShellArg(target) + " " + ShellQuote.escapeShellArg(link), 30);
        if (!result.isSuccess()) throw new IOException("ln failed: " + result.error());
        rm.invalidateListCache();
    }

    public String readFile(String path) throws IOException {
        ShellResult result = rm.execute("cat " + ShellQuote.escapeShellArg(path));
        if (!result.isSuccess()) throw new IOException("read failed: " + result.error());
        return result.output();
    }

    public void writeFile(String path, String content) throws IOException {
        writeFileCore(path, content, false);
    }

    public void appendFile(String path, String content) throws IOException {
        writeFileCore(path, content, true);
    }

    private void writeFileCore(String path, String content, boolean append) throws IOException {
        String label = append ? "append" : "write";
        if (!rm.isRootUsable()) {
            throw new IOException("Root mode is disabled");
        }
        synchronized (rm.lock) {
            try {
                Process process = Runtime.getRuntime().exec(new String[]{rm.suBinary()});
                DataOutputStream stdin = new DataOutputStream(process.getOutputStream());
                String delimiter = "ENDOFFILE_" + UUID.randomUUID().toString().replace("-", "");
                if (content == null) content = "";
                // UTF-8 bytes, not writeBytes: the path may contain non-ASCII
                // characters that writeBytes would truncate (see executeWithInput).
                stdin.write(("cat " + (append ? ">>" : ">") + " " + ShellQuote.escapeShellArg(path) + " << '" + delimiter + "'\n")
                        .getBytes(StandardCharsets.UTF_8));
                stdin.write(content.getBytes(StandardCharsets.UTF_8));
                stdin.writeBytes("\n" + delimiter + "\n");
                stdin.writeBytes("exit\n");
                stdin.flush();

                boolean finished = process.waitFor(30, TimeUnit.SECONDS);
                if (!finished) {
                    process.destroyForcibly();
                    throw new IOException(label + " timed out");
                }
                if (process.exitValue() != 0) {
                    BufferedReader stderr = new BufferedReader(new InputStreamReader(process.getErrorStream()));
                    StringBuilder err = new StringBuilder();
                    String line;
                    while ((line = stderr.readLine()) != null) {
                        if (err.length() > 0) err.append("\n");
                        err.append(line);
                    }
                    throw new IOException(label + " failed: " + err);
                }
            } catch (IOException e) {
                throw e;
            } catch (Exception e) {
                throw new IOException(label + " failed: " + e.getMessage());
            }
        }
    }
}

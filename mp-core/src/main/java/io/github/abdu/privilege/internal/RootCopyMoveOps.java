package io.github.abdu.privilege.internal;

import io.github.abdu.privilege.api.FileOpsSession.CopyOp;
import io.github.abdu.privilege.api.ShellProgress;
import io.github.abdu.privilege.api.ShellSession.ShellResult;
import io.github.abdu.util.io.PathGuards;
import io.github.abdu.util.io.TransferControl;
import io.github.abdu.util.text.ShellQuote;

import java.io.File;
import java.io.IOException;
import java.util.List;

// RootManager single and batch copy and move commands. Bodies move verbatim from RootManager.
public final class RootCopyMoveOps {

    private RootCopyMoveOps() {
    }

    /** Single-path existence test that tolerates already-vanished sources. */
    public static boolean isGone(RootManager host, String path) {
        return !RootFsInfoOps.exists(host, path);
    }

    public static void copyFile(RootManager host, String src, String dest) throws IOException {
        ShellResult result = RootExecOps.executeFs(host, "cp -f " + ShellQuote.escapeShellArg(src) + " " + ShellQuote.escapeShellArg(dest), 60);
        if (!result.isSuccess()) throw new IOException("copy failed: " + result.error());
        RootListCacheOps.invalidateListCache(host);
    }

    /**
     * Copies with mode, ownership and timestamps in one step. Copying and then
     * fixing the timestamps separately costs two extra {@code su} spawns per
     * file, which dominates the runtime for small and empty files.
     */
    public static void copyFilePreserving(RootManager host, String src, String dest) throws IOException {
        ShellResult result = RootExecOps.executeFs(host, "cp -pf " + ShellQuote.escapeShellArg(src) + " " + ShellQuote.escapeShellArg(dest), 60);
        if (!result.isSuccess()) throw new IOException("copy failed: " + result.error());
        RootListCacheOps.invalidateListCache(host);
    }

    public static void copyDir(RootManager host, String src, String dest) throws IOException {
        ShellResult result = RootExecOps.executeFs(host, "cp -rf " + ShellQuote.escapeShellArg(src) + " " + ShellQuote.escapeShellArg(dest), 120);
        if (!result.isSuccess()) throw new IOException("copy failed: " + result.error());
        RootListCacheOps.invalidateListCache(host);
    }

    public static void copyDirPreserving(RootManager host, String src, String dest) throws IOException {
        ShellResult result = RootExecOps.executeFs(host, "cp -rpf " + ShellQuote.escapeShellArg(src) + " " + ShellQuote.escapeShellArg(dest), 120);
        if (!result.isSuccess()) throw new IOException("copy failed: " + result.error());
        RootListCacheOps.invalidateListCache(host);
    }

    /**
     * Runs every copy in one shell process. Copying item by item cost one
     * {@code su} spawn each, all serialised behind the same lock, so even a
     * handful of small files felt slow.
     *
     * <p>Each op appends a {@link ShellProgress} marker with the running totals,
     * so the batch stays a single process while the UI still gets a number after
     * every item instead of one jump at the end.
     */
    public static void copyAllPreserving(RootManager host, List<CopyOp> ops) throws IOException {
        copyAllPreserving(host, ops, null);
    }

    public static void copyAllPreserving(RootManager host, List<CopyOp> ops, ShellProgress.Listener progress) throws IOException {
        copyAllPreserving(host, ops, progress, null);
    }

    /**
     * Copies a batch, with a pause / cancel token attached to the shell.
     */
    public static void copyAllPreserving(RootManager host, List<CopyOp> ops, ShellProgress.Listener progress,
                                   TransferControl control) throws IOException {
        if (ops == null || ops.isEmpty()) return;
        // The batch reports its own process id first, so the app can signal it
        // while it runs.
        StringBuilder cmd = new StringBuilder(ShellProgress.reportPid());
        int count = 0;
        int timeout = 0;
        int filesDone = 0;
        long bytesDone = 0L;
        for (CopyOp op : ops) {
            String src = op.src;
            String dest = op.dest;
            if (src == null || dest == null || src.isEmpty() || dest.isEmpty() || src.equals(dest)) continue;
            if (op.destExists && op.directory && !PathGuards.isPathBlocked(dest)) {
                cmd.append(" && rm -rf -- ").append(ShellQuote.escapeShellArg(dest));
            }
            String parent = new File(dest).getParent();
            if (parent != null) cmd.append(" && mkdir -p ").append(ShellQuote.escapeShellArg(parent));
            if (op.directory) {
                cmd.append(" && cp -rpf -- ").append(ShellQuote.escapeShellArg(src)).append(' ').append(ShellQuote.escapeShellArg(dest));
            } else {
                cmd.append(" && cp -pf -- ").append(ShellQuote.escapeShellArg(src)).append(' ').append(ShellQuote.escapeShellArg(dest));
            }
            filesDone += Math.max(0, op.files);
            bytesDone += Math.max(0L, op.bytes);
            cmd.append(ShellProgress.report(filesDone, bytesDone));
            count++;
            // The batch is killed when this expires and its work is thrown
            // away, so the budget must cover what the payload really needs:
            // per-item handling plus a conservative 10 MB/s of transfer time.
            timeout += (int) Math.max(op.directory ? 120 : 60, op.bytes / (10L * 1024 * 1024));
        }
        if (count == 0) return;
        ShellResult result = RootExecOps.executeFs(host, cmd.toString(), Math.max(60, timeout), progress, control);
        if (!result.isSuccess()) throw new IOException("copy failed: " + result.error());
        RootListCacheOps.invalidateListCache(host);
    }

    /**
     * Moves a whole selection in one {@code su} round trip.
     *
     * <p>{@code mv} is a rename on the same filesystem — instant, whatever the
     * size of the tree — and falls back to copy+unlink by itself across
     * filesystems, which is exactly move semantics. The previous approach
     * (copy preserving + delete) streamed every byte even for a rename inside
     * one folder.</p>
     */
    public static void moveAll(RootManager host, List<CopyOp> ops, ShellProgress.Listener progress) throws IOException {
        moveAll(host, ops, progress, null);
    }

    /**
     * Moves a batch, with a pause / cancel token attached to the shell.
     */
    public static void moveAll(RootManager host, List<CopyOp> ops, ShellProgress.Listener progress,
                        TransferControl control) throws IOException {
        if (ops == null || ops.isEmpty()) return;
        // The batch reports its own process id first, so the app can signal it.
        StringBuilder cmd = new StringBuilder(ShellProgress.reportPid());
        int count = 0;
        int timeout = 0;
        int filesDone = 0;
        long bytesDone = 0L;
        for (CopyOp op : ops) {
            String src = op.src;
            String dest = op.dest;
            if (src == null || dest == null || src.isEmpty() || dest.isEmpty() || src.equals(dest)) continue;
            if (PathGuards.isPathBlocked(src)) {
                throw new IOException("Blocked: refusing to move critical path: " + src);
            }
            cmd.append(" && ");
            if (op.destExists && op.directory && !PathGuards.isPathBlocked(dest)) {
                cmd.append("rm -rf -- ").append(ShellQuote.escapeShellArg(dest)).append(" && ");
            }
            String parent = new File(dest).getParent();
            if (parent != null) cmd.append("mkdir -p ").append(ShellQuote.escapeShellArg(parent)).append(" && ");
            cmd.append("mv -f -- ").append(ShellQuote.escapeShellArg(src)).append(' ').append(ShellQuote.escapeShellArg(dest));
            filesDone += Math.max(0, op.files);
            bytesDone += Math.max(0L, op.bytes);
            cmd.append(ShellProgress.report(filesDone, bytesDone));
            count++;
            // The batch is killed when this expires and its work is thrown
            // away, so the budget must cover what the payload really needs:
            // per-item handling plus a conservative 10 MB/s of transfer time.
            timeout += (int) Math.max(op.directory ? 120 : 60, op.bytes / (10L * 1024 * 1024));
        }
        if (count == 0) return;
        ShellResult result = RootExecOps.executeFs(host, cmd.toString(), Math.max(60, timeout), progress, control);
        if (!result.isSuccess() && !moveCompletedDespiteError(host, ops)) {
            throw new IOException("move failed: " + result.error());
        }
        RootListCacheOps.invalidateListCache(host);
    }

    /**
     * True when a "failed" {@code mv} batch actually landed.
     *
     * <p>{@code mv} across filesystems copies, unlinks the source and can still
     * exit non-zero afterwards (a failed preserve step, a late stat error), and
     * on a full disk it may fail while a partial destination sits next to an
     * intact source. The exit code alone cannot tell those apart, and treating
     * a completed move as failed makes the caller's fallback recycle the good
     * destination and re-copy from a source that no longer exists — observed as
     * a moved file "disappearing" into the recycle bin. Trusting the filesystem
     * state is the only reliable signal: every source gone and every
     * destination present means the batch succeeded.
     */
    public static boolean moveCompletedDespiteError(RootManager host, List<CopyOp> ops) {
        if (ops == null || ops.isEmpty()) return false;
        for (CopyOp op : ops) {
            String src = op.src;
            String dest = op.dest;
            if (src == null || dest == null || src.isEmpty() || dest.isEmpty() || src.equals(dest)) continue;
            // Complete only when the source is gone AND the destination is there.
            // A partial failure (source intact, partial destination) and a batch
            // that never started both read as "not moved" and stay failures.
            if (RootFsInfoOps.exists(host, src) || !RootFsInfoOps.exists(host, dest)) return false;
        }
        return true;
    }
}

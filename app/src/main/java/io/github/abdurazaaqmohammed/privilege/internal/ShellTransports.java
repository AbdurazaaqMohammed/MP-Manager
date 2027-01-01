package io.github.abdurazaaqmohammed.privilege.internal;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.TimeUnit;

import io.github.abdurazaaqmohammed.privilege.adb.AdbShellProcess;
import io.github.abdurazaaqmohammed.privilege.api.AdbAccess;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;
import rikka.shizuku.ShizukuProcessFactory;
import rikka.shizuku.ShizukuRemoteProcess;

/**
 * Starts shell-uid processes. The built-in ADB connection wins when it is up;
 * Shizuku serves only the users who chose it instead.
 */
final class ShellTransports {

    private ShellTransports() {
    }

    /** @param command a shell command line, or null for an interactive {@code sh} */
    static Process start(String command) throws IOException {
        if (AdbAccess.connected()) return AdbAccess.start(command == null ? "sh" : command);
        String[] argv = command == null ? new String[]{"sh"} : new String[]{"sh", "-c", command};
        return new ShizukuProcessFactory().newProcess(argv, null, "/");
    }

    static boolean waitFor(Process process, long timeout, TimeUnit unit)
            throws InterruptedException {
        if (process instanceof AdbShellProcess) {
            return ((AdbShellProcess) process).waitForTimeout(timeout, unit);
        }
        return ((ShizukuRemoteProcess) process).waitForTimeout(timeout, unit);
    }

    /**
     * Writes {@code source} over {@code target} through stdin, because the shell
     * cannot read app-private files. The data lands in a sibling file first. The
     * target changes only after the size matches, so a lost connection leaves
     * the original intact.
     */
    static void writeAtomic(File source, String target) throws IOException {
        File parent = new File(target).getParentFile();
        String temp = new File(parent, ".mp-tmp-" + System.nanoTime()).getPath();
        String from = ShellQuote.escapeShellArg(temp);
        String to = ShellQuote.escapeShellArg(target);
        long length = source.length();
        try {
            Process upload = start("cat > " + from);
            try (InputStream in = new FileInputStream(source);
                 OutputStream out = upload.getOutputStream()) {
                FileUtils.copyFile(in, out);
            }
            finish(upload, "Upload failed");
            finish(start("[ ! -d " + to + " ] && [ \"$(stat -c %s " + from + ")\" = " + length + " ]"
                    + " && { if [ -L " + to + " ]; then cat " + from + " > " + to + " && rm -f " + from
                    + "; else chmod \"$(stat -c %a " + to + " 2>/dev/null)\" " + from
                    + " 2>/dev/null; mv -f " + from + " " + to + "; fi; }"), "Write not verified");
        } catch (IOException e) {
            try {
                finish(start("rm -f " + from), "Cleanup failed");
            } catch (IOException ignored) {
                // The connection is gone; the temporary file stays beside the target.
            }
            throw e;
        }
    }

    private static void finish(Process process, String what) throws IOException {
        try {
            if (!waitFor(process, 10, TimeUnit.MINUTES)) throw new IOException(what + ": timeout");
            if (process.exitValue() != 0) throw new IOException(what);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(what, e);
        } finally {
            process.destroy();
        }
    }
}

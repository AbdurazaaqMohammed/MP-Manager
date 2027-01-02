package io.github.abdurazaaqmohammed.privilege.api;

import android.content.Context;
import android.os.Build;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.concurrent.TimeUnit;

import io.github.abdurazaaqmohammed.privilege.adb.AdbShellProcess;
import io.github.abdurazaaqmohammed.util.io.FileUtils;

/** A plain text report that shows where folder access over ADB stops. */
public final class AdbDiagnostics {

    private static final String[] FOLDERS = {
            "/storage/emulated/0/Android/data", "/storage/emulated/0/Android/obb"};

    private AdbDiagnostics() {
    }

    /** Blocking. It holds folder names but no key, code or address. */
    public static String report(Context context) {
        StringBuilder out = new StringBuilder();
        out.append("Phone: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(", Android ").append(Build.VERSION.RELEASE)
                .append(" (").append(Build.VERSION.SDK_INT).append(")\n");
        out.append("ADB: ").append(AdbAccess.state()).append(", ").append(AdbAccess.failure()).append('\n');
        out.append("File engine: ").append(PrivilegeManager.Files.fileBackend(context)).append('\n');
        out.append("Last read error: ").append(AdbAccess.readError()).append('\n');
        if (!AdbAccess.connected()) return out.toString();
        out.append("User: ").append(run("id"));
        for (String folder : FOLDERS) {
            out.append('\n').append(folder).append('\n');
            out.append(run("{ ls -la " + folder + "/ >/dev/null; echo ls-exit=$?; ls -A "
                    + folder + "/ | head -n 5; } 2>&1"));
            File[] shown = PrivilegeManager.Shizuku.tryList(context, new File(folder));
            out.append("App reads: ").append(shown == null ? "failed" : shown.length + " items").append('\n');
        }
        return out.toString();
    }

    private static String run(String command) {
        AdbShellProcess process = null;
        try {
            process = AdbAccess.start(command);
            if (!process.waitForTimeout(20, TimeUnit.SECONDS)) return "timeout\n";
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            FileUtils.copyFile(process.getInputStream(), bytes);
            return bytes.toString("UTF-8") + (process.exitValue() == 0 ? "" : "exit=" + process.exitValue() + "\n");
        } catch (IOException e) {
            return "error: " + e.getMessage() + "\n";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "interrupted\n";
        } finally {
            if (process != null) process.destroy();
        }
    }
}

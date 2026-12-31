package io.github.abdurazaaqmohammed.app;

import android.content.Context;

import java.io.IOException;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.apk.extract.ElevatedAppOpsPort;
import io.github.abdurazaaqmohammed.domain.privilege.PrivilegeBackend;
import io.github.abdurazaaqmohammed.domain.privilege.RootShellPort;
import io.github.abdurazaaqmohammed.domain.privilege.RootStatePort;
import io.github.abdurazaaqmohammed.domain.privilege.ShellRunResult;
import io.github.abdurazaaqmohammed.domain.recyclebin.RecycleBinDeleteProgress;
import io.github.abdurazaaqmohammed.domain.recyclebin.RecycleBinElevatedPort;
import io.github.abdurazaaqmohammed.domain.tools.storage.ElevatedDeletePort;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellProgress;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.abdurazaaqmohammed.util.io.DirectoryStats;
import io.github.abdurazaaqmohammed.util.io.RecycleBin;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/** Composition-root bindings for domain privilege ports over PrivilegeManager. */
final class PrivilegePortBindings {

    private PrivilegePortBindings() {
    }

    static RootStatePort rootStatePort(Context context) {
        return new RootStatePort() {
            @Override public boolean rootModeActive() { return PrivilegeManager.Root.isRootMode(context); }
            @Override public boolean rootAvailable() { return PrivilegeManager.Root.isRootAvailable(context); }
            @Override public boolean rootAvailableCached() { return PrivilegeManager.Root.isRootAvailableCached(context); }
            @Override public boolean rootExtractorEnabled() { return PrivilegeManager.Root.isRootExtractorEnabled(context); }
            @Override public boolean shizukuModeActive() { return PrivilegeManager.Root.isShizukuMode(context); }
            @Override public boolean shizukuReady() { return PrivilegeManager.Shizuku.ready(); }
            @Override public boolean rootShellReady() { return PrivilegeManager.Permissions.isRootShellReady(context); }
            @Override public boolean usageAccessGranted() { return PrivilegeManager.Permissions.hasUsageAccess(context); }
        };
    }

    static RootShellPort rootShellPort(Context context) {
        return new RootShellPort() {
            @Override public ShellRunResult execute(String command, int timeoutSeconds) {
                return toResult(PrivilegeManager.Root.execute(context, command, timeoutSeconds));
            }

            @Override public ShellRunResult executeFs(String command, int timeoutSeconds) {
                return toResult(PrivilegeManager.Root.executeFs(context, command, timeoutSeconds));
            }
        };
    }

    static ElevatedAppOpsPort elevatedAppOpsPort(Context context) {
        return new ElevatedAppOpsPort() {
            @Override public boolean shizukuGranted() { return PrivilegeManager.shizuku().isGranted(); }

            @Override public ShellRunResult shizukuExec(String command, int timeoutSeconds) {
                ShellSession.Result r = PrivilegeManager.shizuku().exec(command, timeoutSeconds);
                return new ShellRunResult(r.success, r.exitCode, r.stdout, r.stderr);
            }

            @Override public void clearAppData(String packageName) throws IOException {
                PrivilegeManager.Root.clearAppData(context, packageName);
            }

            @Override public void forceStopApp(String packageName) throws IOException {
                PrivilegeManager.Root.forceStopApp(context, packageName);
            }

            @Override public void setAppEnabled(String packageName, boolean enabled) throws IOException {
                if (enabled) {
                    PrivilegeManager.Root.enableApp(context, packageName);
                } else {
                    PrivilegeManager.Root.disableApp(context, packageName);
                }
            }

            @Override public void uninstallSilent(String packageName) throws IOException {
                PrivilegeManager.Root.uninstallSilent(context, packageName);
            }
        };
    }

    static RecycleBinElevatedPort recycleBinElevatedPort(Context context) {
        return new RecycleBinElevatedPort() {
            @Override public PrivilegeBackend fileBackend() {
                switch (PrivilegeManager.Files.fileBackend(context)) {
                    case ROOT: return PrivilegeBackend.ROOT;
                    case SHIZUKU: return PrivilegeBackend.SHIZUKU;
                    case DHIZUKU: return PrivilegeBackend.DHIZUKU;
                    default: return PrivilegeBackend.NONE;
                }
            }

            @Override public boolean shizukuNativeReady() { return PrivilegeManager.Native.isShizukuNativeReady(context); }

            @Override public List<DirectoryStats> nativeStats(List<String> paths, TransferControl control, long timeoutMs) {
                return PrivilegeManager.Native.stats(context, paths, control, timeoutMs);
            }

            @Override public int deleteBinEntries(List<RecycleBin.Entry> entries, RecycleBinDeleteProgress progress,
                                                 TransferControl control) {
                ShellProgress.Listener listener = new ShellProgress.Listener() {
                    @Override public void onProgress(int filesDone, long bytesDone) {
                        control.checkpoint();
                        progress.onProgress(filesDone, bytesDone, null);
                    }

                    @Override public void onProgress(int filesDone, long bytesDone, String currentItem) {
                        control.checkpoint();
                        progress.onProgress(filesDone, bytesDone, currentItem);
                    }
                };
                return RecycleBin.deleteEntries(context, entries, listener, control);
            }
        };
    }

    static ElevatedDeletePort elevatedDeletePort(Context context) {
        return path -> PrivilegeManager.Files.delete(context, path, true);
    }

    private static ShellRunResult toResult(ShellSession.ShellResult r) {
        return new ShellRunResult(r.isSuccess(), r.exitCode(), r.output(), r.error());
    }
}

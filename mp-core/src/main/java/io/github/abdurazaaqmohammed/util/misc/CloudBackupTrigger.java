package io.github.abdurazaaqmohammed.util.misc;

import android.content.Context;
import android.os.Process;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;

/**
 * Triggers an immediate Android Auto Backup pass for this app via {@code bmgr backupnow}
 * using Root or Shizuku when available. Must be called off the UI thread.
 */
public final class CloudBackupTrigger {

    private static final int TIMEOUT_SECONDS = 60;

    private CloudBackupTrigger() {
    }

    public static CloudBackupParser.Outcome triggerNow(Context context) {
        if (context == null) {
            return CloudBackupParser.Outcome.noPrivilege();
        }
        String pkg = context.getPackageName();
        int userId = Process.myUid() / 100000;
        String cmd = CloudBackupParser.buildCommand(pkg, userId);

        if (PrivilegeManager.Root.isRootMode(context) && PrivilegeManager.Root.isRootAvailable(context)) {
            ShellSession.ShellResult res = PrivilegeManager.Root.execute(context, cmd, TIMEOUT_SECONDS);
            if (res == null) {
                return new CloudBackupParser.Outcome(CloudBackupParser.Status.FAILED, "Empty root shell response");
            }
            return CloudBackupParser.parseBmgrOutput(pkg, res.exitCode(), res.output(), res.error());
        }

        if (PrivilegeManager.Root.isShizukuMode(context) && PrivilegeManager.Shizuku.ready()) {
            ShellSession.Result res = PrivilegeManager.shizukuExplicit().exec(cmd, TIMEOUT_SECONDS);
            if (res == null) {
                return new CloudBackupParser.Outcome(CloudBackupParser.Status.FAILED, "Empty Shizuku shell response");
            }
            return CloudBackupParser.parseBmgrOutput(pkg, res.exitCode, res.stdout, res.stderr);
        }

        return CloudBackupParser.Outcome.noPrivilege();
    }
}

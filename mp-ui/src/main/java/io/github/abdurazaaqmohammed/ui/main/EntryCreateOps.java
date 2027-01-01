package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.codehasan.colorpicker.extensions.Extensions;

import java.io.File;
import java.io.IOException;

/**
 * W-13 pass 1 (R36): local entry creation and write-probe helpers extracted
 * from MainActivity. Bodies byte-identical; instance access goes through
 * {@code main}.
 */
final class EntryCreateOps {
    private EntryCreateOps() {
    }

    static void createLocalEntry(MainActivity main, File parent, String name, boolean directory, boolean pane1) {
        File target = new File(parent, name);
        io.github.abdurazaaqmohammed.ui.common.util.DeadManWarningDialog.confirmFileOp(main, io.github.abdurazaaqmohammed.privilege.api.DeadManProtectionManager.OperationType.WRITE_OR_MODIFY,
                target.getAbsolutePath(), PrivilegeManager.Files.fileOpsOn(main), () -> {
                    boolean success = false;
                    if (directory) success = target.mkdir() || mkdirViaRoot(main, parent, name);
                    else {
                        try { success = FileUtils.createNewFile(target); } catch (IOException ignored) { }
                        if (!success) success = touchViaRoot(main, parent, name);
                    }
                    if (success) main.highlightAndFocusItem(pane1, name);
                    else Extensions.showMessage(main,
                            main.rss.getString(directory ? R.string.failed_to_create_folder : R.string.failed_to_create_file, name),
                            FileUtils.describeWriteProblem(main, target));
                });
    }

    static boolean mkdirViaRoot(MainActivity main, File parent, String name) {
        try {
            if (name == null || name.isEmpty() || name.contains("/") || name.contains("\0")) return false;
            if (!PrivilegeManager.Files.fileOpsOn(main)) return false;
            PrivilegeManager.Files.mkdir(main, new File(parent, name).getAbsolutePath(), true);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static boolean touchViaRoot(MainActivity main, File parent, String name) {
        try {
            if (name == null || name.isEmpty() || name.contains("/") || name.contains("\0")) return false;
            if (!PrivilegeManager.Files.fileOpsOn(main)) return false;
            String target = new File(parent, name).getAbsolutePath();
            if (PrivilegeManager.Files.exists(main, target)) return false;
            PrivilegeManager.Files.touch(main, target, true);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * True when the app uid itself can write to this directory. Read-only corners such as
     * /storage/emulated or /system report false here, which is the signal that an empty
     * listing means "hidden by the OS" and deserves an elevated/Shizuku retry.
     */
    static boolean canWriteNormally(File folder) {
        try {
            return folder != null && folder.canWrite();
        } catch (Exception e) {
            return false;
        }
    }
}
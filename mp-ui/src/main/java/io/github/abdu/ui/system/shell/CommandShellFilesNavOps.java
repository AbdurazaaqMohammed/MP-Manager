// CommandShellActivity files navigation and click actions. Bodies move verbatim from CommandShellActivity.
package io.github.abdu.ui.system.shell;

import android.content.Intent;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.MPManager.R;
import java.io.File;
import java.util.Locale;

public final class CommandShellFilesNavOps {
    private CommandShellFilesNavOps() {}

    public static void updateBreadcrumbs(CommandShellActivity host, String path) {
        host.currentPathSegments.clear();
        String[] parts = path.split("/");
        for (String p : parts) {
            if (!p.trim().isEmpty()) host.currentPathSegments.add(p);
        }
        host.breadcrumbAdapter.setSegments(host.currentPathSegments);
    }

    public static void onBreadcrumbClicked(CommandShellActivity host, int index) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i <= index; i++) {
            sb.append("/").append(host.currentPathSegments.get(i));
        }
        CommandShellFilesOps.loadDirectory(host, sb.toString());
    }

    public static void navigateUpFolder(CommandShellActivity host) {
        File f = new File(host.currentDirectoryPath);
        File parent = f.getParentFile();
        if (parent != null && parent.canRead()) {
            CommandShellFilesOps.loadDirectory(host, parent.getAbsolutePath());
        }
    }

    public static void onFolderClicked(CommandShellActivity host, File folder) {
        CommandShellFilesOps.loadDirectory(host, folder.getAbsolutePath());
    }

    public static void onFileClicked(CommandShellActivity host, File file) {
        String name = file.getName().toLowerCase(Locale.ROOT);
        if (name.endsWith(".sh") || name.endsWith(".bash") || !file.getName().contains(".")) {
            DialogUtil.showStyled(BaseDialog.builder(host)
                    .setTitle(R.string.run_script)
                    .setMessage(host.getString(R.string.run_script_confirm, file.getAbsolutePath()))
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.run_script, (d, w) -> {
                        host.tabLayout.selectTab(host.tabLayout.getTabAt(0));
                        CommandShellLaunchOps.executeCommand(host, "sh " + host.shellCommandPort.quoteShellArg(file.getAbsolutePath()));
                    }));
        } else {
            CommandShellModeOps.feedback(host,  file.getName());
        }
    }

    public static void pickExternalScriptFile(CommandShellActivity host) {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("*/*");
        host.startActivityForResult(Intent.createChooser(intent, host.getString(R.string.pick_file)), host.REQUEST_CODE_PICK_FILE);
    }
}

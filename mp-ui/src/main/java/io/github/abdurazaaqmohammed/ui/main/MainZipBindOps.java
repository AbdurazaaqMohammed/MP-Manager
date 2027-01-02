package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;
import android.view.MenuItem;
import android.view.View;
import androidx.recyclerview.widget.RecyclerView;
import java.io.File;
import java.util.HashSet;
import java.util.Set;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;


public final class MainZipBindOps {
    private final MainActivity main;

    MainZipBindOps(MainActivity activity) {
        this.main = activity;
    }


    void showHiddenFilesMenu(View anchor) {
        UiStorePort.Store prefs = UiPortsPrefs.uiStore()
                        .open(main.getPackageName() + "_preferences");
        RecyclerView.Adapter a = main.getCurrentPane().getAdapter();
        PopupMenus.show(anchor, menu -> {
            MenuItem sysItem = menu.add(0, 1, 0, main.getString(R.string.menu_show_system_hidden));
            sysItem.setCheckable(true).setChecked(prefs.getBoolean("show_system_hidden", false));
            MenuItem manItem = menu.add(0, 2, 0, main.getString(R.string.menu_show_manual_hidden));
            manItem.setCheckable(true).setChecked(prefs.getBoolean("show_manually_hidden", false));
            if (a instanceof MainFilesArrayAdapter adapter) {
                MenuItem hideSel = menu.add(0, 3, 0, main.getString(R.string.menu_hide_selected));
                hideSel.setEnabled(adapter.isMultiSelectMode());
                menu.add(0, 4, 0, main.getString(R.string.edit_hidden_files)).setIcon(R.drawable.baseline_drive_file_rename_outline_24);
            }
        }, item -> {
            switch (item.getItemId()) {
                case 1: {
                    boolean isChecked = !item.isChecked();
                    item.setChecked(isChecked);
                    prefs.edit().putBoolean("show_system_hidden", isChecked).apply();
                    main.reloadCurrentFolder();
                    break;
                }
                case 2: {
                    boolean isChecked = !item.isChecked();
                    item.setChecked(isChecked);
                    prefs.edit().putBoolean("show_manually_hidden", isChecked).apply();
                    main.reloadCurrentFolder();
                    break;
                }
                case 3: {
                    if (a instanceof MainFilesArrayAdapter adapter) {
                        Set<String> manualHidden = new HashSet<>(prefs.getStringSet("manually_hidden_files", new HashSet<>()));
                        for (Object obj : adapter.getSelectedFiles()) {
                            if (obj instanceof File)
                                manualHidden.add(((File) obj).getPath());
                            else if (obj instanceof ZipEntryInfo)
                                manualHidden.add(((ZipEntryInfo) obj).getFullPath());
                        }
                        prefs.edit().putStringSet("manually_hidden_files", manualHidden).apply();
                        adapter.clearSelection();
                        main.reloadCurrentFolder();
                    }
                    break;
                }
                case 4:
                    main.showEditHiddenFilesDialog();
                    break;
            }
            return true;
        });
    }

    public boolean locateZipEntryInPane(File zipFile, String entryFullPath,
                                        boolean targetPane1, boolean selectTargetPane) {
        return main.locateDiffOps.locateZipEntryInPane(zipFile, entryFullPath, targetPane1, selectTargetPane);
    }
}

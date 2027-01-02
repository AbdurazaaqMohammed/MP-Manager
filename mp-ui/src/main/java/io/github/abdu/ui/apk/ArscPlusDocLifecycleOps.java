// ArscEditorPlusActivity document load, save, exit and menu lifecycle. Bodies move verbatim from ArscEditorPlusActivity.
package io.github.abdu.ui.apk;

import android.content.Intent;
import android.net.Uri;

import android.view.MenuItem;
import android.view.View;

import com.reandroid.arsc.model.ResourceEntry;

import io.github.abdu.app.UiPortsEditor;
import io.github.abdu.domain.editor.arsc.ArscDataPort;
import io.github.abdu.re.api.ArscWriteBack;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.common.util.MinimizedEditors;
import io.github.abdu.ui.common.util.PopupMenus;
import io.github.abdu.ui.editor.core.EditorLongPressHints;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;

import io.github.abdurazaaqmohammed.MPManager.R;

import java.io.File;
import java.util.List;

public final class ArscPlusDocLifecycleOps {

    public static void loadAsync(ArscEditorPlusActivity host, File arsc, File apk, String entryPath) {
        ArscPlusFeedbackOps.feedback(host, host.getString(R.string.arsc_loading_resources));
        AppExecutors.io().execute(() -> {
            try {
                ArscDataPort loaded = UiPortsEditor.arscDataLoader().load(arsc, apk, entryPath);
                AppExecutors.runOnUiIfAlive(host, () -> {
                    host.data = loaded;
                    rebuildTree(host);
                    ArscPlusStringIoOps.refreshStrings(host);
                    host.historyAdapter.refresh();
                    if (host.MODE_QUERIER.equals(host.mode)) {
                        ArscQuerier.showDialog(host);
                    } else {
                        EditorLongPressHints.showIfNeeded(host,
                                "arsc_editor_plus", R.string.arsc_editor_plus,
                                EditorLongPressHints.minimizeHint(),
                                EditorLongPressHints.hint(R.string.lp_target_arsc_plus_item, R.string.lp_action_arsc_plus_item));
                    }
                });
            } catch (Exception | OutOfMemoryError e) {
                AppExecutors.runOnUiIfAlive(host, () -> {
                    new ErrorUtil(host).showError(e);
                    host.finish();
                });
            }
        });
    }

    public static void rebuildTree(ArscEditorPlusActivity host) {
        if (host.data == null) return;
        List<ArscDataPort.Node> roots = host.data.buildTree();
        for (ArscDataPort.Node root : roots) {
            if (root.dir) root.expanded = true;
        }
        host.explorerAdapter.setRoots(roots);
    }

    public static void markDirty(ArscEditorPlusActivity host) {
        host.dirty = true;
        host.dirtyVersion++;
        host.toolbar.setSubtitle((host.data != null && host.data.arscFile() != null ? host.data.arscFile().getName() : "") + " *");
    }

    public static void saveNow(ArscEditorPlusActivity host) {
        saveNow(host, null);
    }

    public static void saveNow(ArscEditorPlusActivity host, Runnable onDone) {
        if (host.data == null) {
            if (onDone != null) onDone.run();
            return;
        }
        final long version = host.dirtyVersion;
        ArscPlusFeedbackOps.feedback(host, host.getString(R.string.saving));
        AppExecutors.io().execute(() -> {
            try {
                host.data.save();
                AppExecutors.runOnUiIfAlive(host, () -> {
                    host.savedThisSession = true;
                    rebuildTree(host);
                    ArscPlusStringIoOps.refreshStrings(host);
                    host.historyAdapter.refresh();
                    if (host.dirtyVersion == version) {
                        host.dirty = false;
                        host.toolbar.setSubtitle(host.data.arscFile().getName());
                        ArscPlusFeedbackOps.feedback(host, host.getString(R.string.saved));
                        if (onDone != null) onDone.run();
                    }
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(host, () -> new ErrorUtil(host).showError(e));
            }
        });
    }

    public static void finishWithApkResult(ArscEditorPlusActivity host) {
        if (host.data != null && host.savedThisSession && host.data.arscFile() != null) {
            if (host.data.apkFile() != null) {
                Intent result = new Intent();
                result.setData(Uri.fromFile(host.data.arscFile()));
                result.putExtra("zipFilePath", host.data.apkFile().getAbsolutePath());
                if (host.data.zipEntryPath() != null) result.putExtra("zipEntryPath", host.data.zipEntryPath());
                host.setEditorResult(757, result);
                host.finish();
                return;
            }
            if (host.sourceFilePath != null) {
                // Standalone file opened from the browser: edits live in the
                // staged copy, so write it back over the original on exit.
                // On failure stay open so the user can retry exiting.
                final long version = host.dirtyVersion;
                AppExecutors.io().execute(() -> {
                    try {
                        ArscWriteBack.writeBack(host, host.data.arscFile(), host.sourceFilePath);
                        AppExecutors.runOnUiIfAlive(host, () -> {
                            if (host.dirtyVersion == version) {
                                host.dirty = false;
                                host.finish();
                            }
                        });
                    } catch (Exception e) {
                        AppExecutors.runOnUiIfAlive(host, () -> {
                            markDirty(host);
                            new ErrorUtil(host).showError(e);
                        });
                    }
                });
                return;
            }
        }
        host.finish();
    }

    public static void showMainMenu(ArscEditorPlusActivity host) {
        View anchor = host.toolbar.findViewById(R.id.arsc_menu_more);

        PopupMenus.show(anchor != null ? anchor : host.toolbar, menu -> {
            host.getMenuInflater().inflate(R.menu.arsc_plus_menu, menu);

            if (host.MODE_EDITOR.equals(host.mode)) {
                MenuItem resourceQuerier = menu.findItem(R.id.action_resource_querier);

                if (resourceQuerier != null) resourceQuerier.setVisible(false);
            }

            if (!host.MODE_TRANSLATE.equals(host.mode)) {
                MenuItem translateExport = menu.findItem(R.id.action_export_translation);
                if (translateExport != null) translateExport.setVisible(false);
            }
        }, item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.action_resource_querier) {
                ArscQuerier.toggleFloat(host);
                return true;
            } else if (itemId == R.id.action_search) {
                ArscPlusSearchPageOps.openSearchDialog(host, "");
                return true;
            } else if (itemId == R.id.action_batch_export) {
                ArscPlusBatchOps.enterBatchMode(host, false);
                return true;
            } else if (itemId == R.id.action_batch_import) {
                ArscPlusStringIoOps.batchImport(host, null, null);
                return true;
            } else if (itemId == R.id.action_export_strings) {
                ArscPlusStringIoOps.exportStrings(host);
                return true;
            } else if (itemId == R.id.action_export_translation) {
                ArscPlusStringIoOps.exportForTranslation(host);
                return true;
            } else if (itemId == R.id.action_import_strings) {
                ArscPlusStringIoOps.importStrings(host);
                return true;
            } else if (itemId == R.id.action_backup) {
                backupNow(host);
                return true;
            } else if (itemId == R.id.action_exit) {
                confirmExit(host);
                return true;
            }
            return false;
        });
    }

    public static void backupNow(ArscEditorPlusActivity host) {
        if (host.data == null) return;
        AppExecutors.io().execute(() -> {
            try {
                File bak = host.data.backup();
                AppExecutors.runOnUiIfAlive(host, () -> ArscPlusFeedbackOps.feedback(host, host.getString(R.string.arsc_backup_created, bak.getName())));
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(host, () -> new ErrorUtil(host).showError(e));
            }
        });
    }

    public static void confirmExit(ArscEditorPlusActivity host) {
        confirmExit(host, false);
    }

    public static void confirmExit(ArscEditorPlusActivity host, boolean fromBack) {
        if (!host.dirty) {
            if (fromBack) {
                promptDoublePressExit(host);
            } else {
                finishWithApkResult(host);
            }
            return;
        }
        DialogUtil.showStyled(BaseDialog.builder(host)
                .setTitle(R.string.unsaved_changes)
                .setMessage(R.string.save_before_exit)
                .setPositiveButton(R.string.save, (d, w) -> saveNow(host, () -> finishWithApkResult(host)))
                .setNegativeButton(R.string.discard, (d, w) -> finishWithApkResult(host))
                .setNeutralButton(R.string.minimize, (d, w) -> minimizeThis(host)));
    }

    public static void promptDoublePressExit(ArscEditorPlusActivity host) {
        long currentTime = System.currentTimeMillis();
        if (currentTime - host.lastBackPressTime < host.DOUBLE_PRESS_INTERVAL) {
            finishWithApkResult(host);
        } else {
            host.lastBackPressTime = currentTime;
            ArscPlusFeedbackOps.feedback(host, R.string.press_back_again_to_exit);
        }
    }

    public static void minimizeThis(ArscEditorPlusActivity host) {
        MinimizedEditors.minimize(host, host.getMinimizeTitle());
    }
}

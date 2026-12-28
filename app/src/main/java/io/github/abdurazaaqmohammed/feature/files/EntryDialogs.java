package io.github.abdurazaaqmohammed.feature.files;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.settings.main.UiPrefsPort;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.feature.apk.ApkIconHelper;
import io.github.abdurazaaqmohammed.privilege.api.DeadManProtectionManager;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellProgress;
import io.github.abdurazaaqmohammed.re.apk.SignWrapper;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.DeadManWarningDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.main.CopyConflictDialog;
import io.github.abdurazaaqmohammed.ui.main.FileOperationsHelper;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.util.archive.ArchiveUtil;
import io.github.abdurazaaqmohammed.util.archive.CompressionLevelLabels;
import io.github.abdurazaaqmohammed.util.archive.ZipProgressPump;
import io.github.abdurazaaqmohammed.util.io.DirectoryStats;
import io.github.abdurazaaqmohammed.util.io.FileTreeStats;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.PathGuards;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.RecycleBin;
import io.github.abdurazaaqmohammed.util.io.RenameUtil;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.io.ZipTransferControl;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;


import android.content.ClipboardManager;
import android.content.Context;
import android.app.Activity;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.text.TextUtils;
import android.text.InputType;
import android.text.format.Formatter;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.os.Build;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.PreferenceManager;

import java.io.IOException;
import java.util.Collections;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.reandroid.apkeditor.Util;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.CompressionLevel;
import net.lingala.zip4j.model.enums.CompressionMethod;
import net.lingala.zip4j.model.enums.EncryptionMethod;

import org.apache.commons.io.FilenameUtils;

import io.github.codehasan.colorpicker.extensions.Extensions;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Future;
import java.util.function.Consumer;

/**
 * Rename/delete/compress entry dialogs extracted from MainFilesArrayAdapter.
 */
public class EntryDialogs {

    public interface State {
        Object[] values();

        Set<Integer> selectedPositions();

        boolean isInZip();

        String currentZipPath();

        void clearSelection();
    }

    private final MainActivity context;
    private final DialogUtil dialogUtil;
    private final boolean pane1;
    private final FileOperationsHelper fileOps;
    private final State state;

    public EntryDialogs(MainActivity context, DialogUtil dialogUtil, boolean pane1,
            FileOperationsHelper fileOps, State state) {
        this.context = context;
        this.dialogUtil = dialogUtil;
        this.pane1 = pane1;
        this.fileOps = fileOps;
        this.state = state;
    }

    // Static so both instance and static entry points share the routing;
    // the two details-overload sites and the recycle-bin undo action below
    // deliberately stay on Extensions (MpFeedback has no details/action
    // variants, and those dialogs stay open or need the action visible).
    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private static void feedback(android.app.Activity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private static void feedback(android.app.Activity activity,
                                 @androidx.annotation.StringRes int resId) {
        feedback(activity, activity.getString(resId));
    }

    public CharSequence getFilesToDisplay(boolean multi, int position) {
        Object[] values = state.values();
        if (multi) {
            StringBuilder sb = new StringBuilder();
            int displayed = 0;
            for (int i : state.selectedPositions()) {
                if (i < 0 || i >= values.length) continue;
                if (displayed++ >= 5) break;
                sb.append(',').append(state.isInZip() ? ((ZipEntryInfo) values[i]).getName() : ((File) values[i]).getName());
            }
            if (sb.length() == 0) return "";
            sb.deleteCharAt(0);
            int remaining = state.selectedPositions().size() - Math.min(displayed, 5);
            if (remaining > 0) sb.append(' ').append(context.getString(R.string.plus_n_more, remaining));
            return sb;
        }
        if (position >= 0 && position < values.length) {
            return state.isInZip() ? ((ZipEntryInfo) values[position]).getName() : ((File) values[position]).getName();
        }
        return "";
    }

    public void showRenameDialog(int position, File file, ZipEntryInfo entry, String fileName, boolean multi) {
        Object[] values = state.values();
        boolean isInZip = state.isInZip();
        if (multi) {
            RenameUtil.showMultiRenameDialog(context, state.selectedPositions(), isInZip, values, pane1, state.currentZipPath());
            return;
        }
        MaterialAlertDialogBuilder renameDialog = dialogUtil.getDialogBuilder();
        Context dialogContext = renameDialog.getContext();
        com.google.android.material.textfield.TextInputLayout rnm =
                MpFields.outlinedText(dialogContext, context.getString(R.string.enter_name), null, false);
        rnm.setEndIconMode(com.google.android.material.textfield.TextInputLayout.END_ICON_CLEAR_TEXT);
        EditText renameInput = rnm.getEditText();
        if (renameInput == null) return;
        renameInput.setSingleLine(true);
        renameInput.setText(fileName);
        boolean renameIsFile = isInZip ? (entry != null && !entry.isDirectory()) : (file != null && file.isFile());
        renameInput.setOnLongClickListener(v -> {
            RenameUtil.selectBaseName(renameInput, renameIsFile);
            return true;
        });
        // Renaming an entry rewrites the archive, which breaks the APK's
        // signature. Offer to re-sign when the container being browsed is an
        // APK, the same way the add-to-zip and modified-file dialogs do.
        final File zipFile = isInZip && entry != null ? entry.getZipFile() : null;
        final boolean deferStage = isInZip && ArchiveStagingStore.shouldStage(context, zipFile);
        final boolean zipIsApk = zipFile != null && !deferStage && ApkIconHelper.isApkArchiveName(zipFile.getName());
        final SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(context);
        final boolean[] sign = {zipIsApk && settings.getBoolean("autosign", true)};
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.addView(rnm, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (zipIsApk) {
            View signRow = LayoutInflater.from(dialogContext).inflate(R.layout.dialog_sign_option, container, false);
            MaterialCheckBox autosign = signRow.findViewById(R.id.autosign);
            autosign.setChecked(sign[0]);
            autosign.setOnCheckedChangeListener((buttonView, isChecked) -> {
                sign[0] = isChecked;
                settings.edit().putBoolean("autosign", isChecked).apply();
            });
            signRow.findViewById(R.id.sign_settings).setOnClickListener(context.uiHelper.showSignSettingsDialog());
            container.addView(signRow);
        }
        renameDialog
                .setTitle(context.rss.getString(R.string.rename_1, fileName))
                .setView(container)
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(android.R.string.paste, (dialog1, which) -> {
                    int selectionStart = renameInput.getSelectionStart();
                    int selectionEnd = renameInput.getSelectionEnd();
                    if (selectionStart != selectionEnd) {
                        renameInput.getText().delete(selectionStart, selectionEnd);
                    }
                    CharSequence text = ((ClipboardManager) context
                            .getSystemService(Context.CLIPBOARD_SERVICE)).getText();
                    if (!TextUtils.isEmpty(text))
                        renameInput.getText().insert(selectionStart, text);
                })
                .setPositiveButton(android.R.string.ok, (dialog3, which) -> {
                    String s = renameInput.getText().toString();
                    if (s.isEmpty()) {
                        feedback(context, context.rss.getString(R.string.failed_to_renamex, fileName));
                        return;
                    }
                    if (isInZip) {
                        String target = s;
                        final boolean signIt = zipIsApk && !deferStage && sign[0];
                        Runnable doRename = () -> RenameUtil.renameZipEntry(context, entry, target,
                                state.currentZipPath(), pane1,
                                () -> {
                                    context.flashPaneItem(pane1, target);
                                    if (!deferStage) {
                                        context.offerOuterUpdate(entry.getZipFile(), pane1);
                                    }
                                });
                        if (signIt) {
                            // The rename rewrites the archive; sign it afterwards
                            // so the APK stays installable.
                            SignWrapper.requireAuth(context, sw -> {
                                RenameUtil.renameZipEntry(context, entry, target,
                                        state.currentZipPath(), pane1,
                                        () -> {
                                            context.flashPaneItem(pane1, target);
                                            RenameUtil.signArchiveAfterEdit(context, zipFile, sw,
                                                    state.currentZipPath(), pane1,
                                                    () -> context.offerOuterUpdate(zipFile, pane1));
                                        });
                            });
                        } else doRename.run();
                    } else {
                        File ogFolder = file.getParentFile();
                        if (ogFolder == null) {
                            feedback(context, context.rss.getString(R.string.failed_to_renamex, fileName));
                            return;
                        }
                        File dest = new File(ogFolder, s);
                        Runnable executeRename = () -> {
                            if (dest.exists() && !RenameUtil.sameFile(file, dest)) {
                                RenameUtil.askSwapName(context, dialogUtil, file, dest, s, pane1, null);
                                return;
                            }
                            if (RenameUtil.renameFile(context, file, dest)) {
                                context.refreshPaneAfterChange(pane1, s);
                                context.flashPaneItem(pane1, s);
                            } else {
                                Extensions.showMessage(context,
                                        context.rss.getString(R.string.failed_to_renamex, fileName),
                                        FileUtils.describeWriteProblem(context, dest));
                            }
                        };
                        DeadManWarningDialog.confirmFileOp(context,
                                DeadManProtectionManager.OperationType.RENAME_OR_MOVE,
                                java.util.Arrays.asList(file.getAbsolutePath(), dest.getAbsolutePath()),
                                PrivilegeManager.Files.fileOpsOn(context),
                                executeRename);
                    }
                });
        AlertDialog ad = renameDialog.create();
        ad.setOnShowListener(d -> {
            renameInput.requestFocus();
            RenameUtil.selectBaseName(renameInput, renameIsFile);
            InputMethodManager imm = (InputMethodManager) context.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(renameInput, InputMethodManager.SHOW_IMPLICIT);
        });
        try {
            if (ad.getWindow() != null) ad.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        } catch (Exception ignored) {}
        dialogUtil.styleAlertDialog(ad);
        android.widget.Button pasteBtn = ad.getButton(AlertDialog.BUTTON_NEUTRAL);
        if (pasteBtn != null) {
            pasteBtn.setOnClickListener(v6 -> {
                int selectionStart = renameInput.getSelectionStart();
                int selectionEnd = renameInput.getSelectionEnd();
                if (selectionStart != selectionEnd) {
                    renameInput.getText().delete(selectionStart, selectionEnd);
                }
                ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
                CharSequence text = cm == null ? null : cm.getText();
                if (!TextUtils.isEmpty(text))
                    renameInput.getText().insert(selectionStart, text);
            });
        }
    }

    /**
     * Reports every entry as it is removed, so the dialog advances per file
     * instead of jumping from 0% when the whole tree is gone.
     *
     * @param counter shared across several roots so one dialog keeps one total
     */
    private static FileUtils.TransferListener countingDeleter(ProgressManager pm, int[] counter, int total) {
        return new FileUtils.TransferListener() {
            @Override
            public void onFile(File source, File destination) {
                if (source == null) return;
                pm.setFile(source);
                pm.setPaths(source.getAbsolutePath(), null);
                counter[0]++;
                if (total > 0) pm.setProgress(Math.min(counter[0], total), total);
            }

            @Override
            public void onBytes(long count) {
                // Deleting frees bytes rather than moving them; the counter is
                // the meaningful unit here.
            }

            @Override
            public void checkpoint() {
                // Parks the delete while the user paused it, and unwinds it
                // when they cancelled.
                pm.control().checkpoint();
            }
        };
    }

    public void showDeleteDialog(int position, File file, ZipEntryInfo entry, boolean multi) {
        Object[] values = state.values();
        boolean isInZip = state.isInZip();
        MaterialAlertDialogBuilder deleteDialog = dialogUtil.getDialogBuilder();
        CharSequence filesToDisplay = getFilesToDisplay(multi, position);
        SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(context);
        boolean[] sign = new boolean[1];
        File zipFile = isInZip ? entry.getZipFile() : null;
        TextView customMsgView = null;
        String binMode = RecycleBin.mode(context);
        final MaterialCheckBox recycleCb;
        Context dialogContext = deleteDialog.getContext();
        boolean targetInsideBinCalc = false;
        if (!isInZip) {
            File curDir = context.paneFolder(pane1);
            if (curDir != null && RecycleBin.isInsideBin(context, curDir)) {
                targetInsideBinCalc = true;
            } else if (multi) {
                for (int i : state.selectedPositions()) {
                    if (values[i] instanceof File f && RecycleBin.cannotMoveToBin(context, f)) {
                        targetInsideBinCalc = true;
                        break;
                    }
                }
            } else if (file != null && RecycleBin.cannotMoveToBin(context, file)) {
                targetInsideBinCalc = true;
            }
        }
        final boolean isTargetInsideBin = targetInsideBinCalc;
        final boolean deferStage = isInZip && ArchiveStagingStore.shouldStage(context, zipFile);
        if (isInZip && !deferStage && zipFile.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".apk")) {
            recycleCb = null;
            LinearLayout ll = (LinearLayout) LayoutInflater.from(dialogContext).inflate(R.layout.item_modified_dialog, null);
            customMsgView = ll.findViewById(R.id.modifiedText);
            customMsgView.setText(context.rss.getString(R.string.confirm_delete_f, filesToDisplay));
            MaterialCheckBox autosign = ll.findViewById(R.id.autosign);
            autosign.setChecked(sign[0] = settings.getBoolean("autosign", true));
            autosign.setOnCheckedChangeListener((buttonView, isChecked) -> settings.edit().putBoolean("autosign", sign[0] = isChecked).apply());
            ll.findViewById(R.id.sign_settings).setOnClickListener(context.uiHelper.showSignSettingsDialog());
            deleteDialog.setView(ll);
        } else if (!isInZip && !isTargetInsideBin && RecycleBin.MODE_ASK.equals(binMode)) {
            recycleCb = MpFields.checkBox(dialogContext, context.getString(R.string.recycle_bin),
                    RecycleBin.lastChoiceEnabled(context), null);
            LinearLayout ll = new LinearLayout(dialogContext);
            ll.setOrientation(LinearLayout.VERTICAL);
            int pad = (int) (20 * dialogContext.getResources().getDisplayMetrics().density + 0.5f);
            ll.setPadding(pad, pad / 2, pad, 0);
            TextView msg = customMsgView = new TextView(dialogContext);
            msg.setText(context.rss.getString(R.string.confirm_delete_f, filesToDisplay));
            ll.addView(msg);
            ll.addView(recycleCb);
            deleteDialog.setView(ll);
        } else {
            recycleCb = null;
            deleteDialog.setMessage(context.rss.getString(R.string.confirm_delete_f, filesToDisplay));
        }
        DialogInterface.OnClickListener performDelete = (dialog3, which) -> {
            SignWrapper[] wrapper = new SignWrapper[1];
            final boolean targetInsideBin = isTargetInsideBin;
            Runnable doDelete = () -> {
                // Recycle bin covers plain-file deletes (root/Shizuku
                // paths included - the bin stages them through the
                // elevated backend). In-archive deletes are permanent.
                boolean toBin;
                if (isInZip || targetInsideBin) toBin = false;
                else if (RecycleBin.MODE_ALWAYS.equals(binMode)) toBin = true;
                else if (RecycleBin.MODE_NEVER.equals(binMode)) toBin = false;
                else {
                    toBin = recycleCb != null && recycleCb.isChecked();
                    RecycleBin.setLastChoice(context, toBin);
                }
                // With delete confirmation off, a plain-file permanent delete gets a
                // reversible 5-second window. The files stay on disk during the window;
                // their absolute paths are hidden from listings instead. Undo just stops
                // hiding them; expiry performs the real delete. No bin round-trip.
                boolean undoMode = !uiPrefs().confirmDelete() && !isInZip
                        && !targetInsideBin && !toBin;
                ProgressManager pm = new ProgressManager(context, false);
                pm.showCount(true);
                pm.setShowItemCounterInTitle(true);
                pm.setControllable(true);
                pm.setOperation(R.string.op_deleting);
                // Undo mode deletes nothing yet, so showing a progress dialog
                // here would only flash before the undo bar appears.
                if (!undoMode) pm.show();
                Future<?> future = AppExecutors.io().submit(() -> {
                    try {
                        if (isInZip && !deferStage) {
                            if (uiPrefs().genBackup()) FileUtils.backupOnce(zipFile);
                        }
                        boolean useElevatedForDelete = PrivilegeManager.Files.fileOpsOn(context);
                        long binStartMs = System.currentTimeMillis() - 1000L;
                        List<String> binnedOrigins = new ArrayList<>();
                        List<File> delayedDeleteFiles = new ArrayList<>();
                        if (!isInZip) {
                            List<File> selectedFiles = new ArrayList<>();
                            if (multi) {
                                for (int i : state.selectedPositions()) {
                                    if (i > 0 && i < values.length && values[i] instanceof File f) selectedFiles.add(f);
                                }
                            } else if (file != null) {
                                selectedFiles.add(file);
                            }
                            if (undoMode) {
                                // Hide immediately, but leave the files on disk until the timer expires.
                                delayedDeleteFiles.addAll(selectedFiles);
                                List<String> pendingPaths = new ArrayList<>();
                                for (File sf : selectedFiles) pendingPaths.add(sf.getAbsolutePath());
                                context.addPendingDeletes(pendingPaths);
                                context.handler.post(() -> {
                                    state.clearSelection();
                                    context.refreshPaneAfterChange(pane1, null);
                                });
                            } else {
                                if (toBin) {
                                    for (File sf : selectedFiles) binnedOrigins.add(sf.getAbsolutePath());
                                }
                                deletePlainFiles(pm, selectedFiles, toBin, useElevatedForDelete, filesToDisplay);
                            }
                        } else if (multi) {
                            List<ZipEntryInfo> selected = new ArrayList<>();
                            for (int i : state.selectedPositions()) selected.add((ZipEntryInfo) values[i]);
                            pm.setProgress(0, Math.max(1, selected.size()));
                            if (!selected.isEmpty()) {
                                pm.setFile(selected.get(0).getName());
                                pm.setPaths(zipFile != null ? zipFile.getAbsolutePath() : null,
                                        selected.get(0).getFullPath());
                            }
                            fileOps.deleteZipEntry(pm.control(), selected.toArray(new ZipEntryInfo[0]));
                            boolean willSign = !deferStage && sign[0] && wrapper[0] != null;
                            pm.setProgress(willSign ? 60 : Math.max(1, selected.size()), willSign ? 100 : Math.max(1, selected.size()));
                            if (willSign) {
                                pm.control().checkpoint();
                                pm.setText(context.rss.getString(R.string.signing, zipFile.getName()));
                                wrapper[0].signApk(zipFile, pm, 60, 100);
                            }
                            File changedZip = zipFile != null ? zipFile
                                    : (selected.isEmpty() ? null : selected.get(0).getZipFile());
                            if (!deferStage) context.offerOuterUpdate(changedZip, pane1);
                            context.handler.post(state::clearSelection);
                        } else {
                            pm.setProgress(0, 1);
                            pm.setFile(entry.getName());
                            pm.setPaths(entry.getZipFile() != null ? entry.getZipFile().getAbsolutePath() : null,
                                    entry.getFullPath());
                            fileOps.deleteZipEntry(pm.control(), entry);
                            boolean willSign = !deferStage && sign[0] && wrapper[0] != null;
                            pm.setProgress(willSign ? 60 : 1, willSign ? 100 : 1);
                            if (willSign) {
                                pm.control().checkpoint();
                                pm.setText(context.rss.getString(R.string.signing, zipFile.getName()));
                                wrapper[0].signApk(zipFile, pm, 60, 100);
                            }
                            if (!deferStage) context.offerOuterUpdate(zipFile, pane1);
                            context.handler.post(state::clearSelection);
                        }
                        pm.onFinished();
                        pm.dismiss();
                        if (undoMode && !delayedDeleteFiles.isEmpty()) {
                            // The files were only hidden from the listing; nothing was deleted.
                            // Undo un-hides them; expiry runs the real permanent delete.
                            List<File> filesToDelete = new ArrayList<>(delayedDeleteFiles);
                            List<String> pendingPaths = new ArrayList<>();
                            for (File sf : filesToDelete) pendingPaths.add(sf.getAbsolutePath());
                            int undoCount = filesToDelete.size();
                            CharSequence undoMessage = context.rss.getQuantityString(
                                    R.plurals.deleted_undo_hint, undoCount, undoCount);
                            context.handler.post(() -> Extensions.showUndoCountdown(
                                    context, undoMessage, R.string.undo, 5,
                                    () -> {
                                        // Undo: files never left disk, just stop hiding them.
                                        context.removePendingDeletes(pendingPaths);
                                        context.handler.post(() -> context.refreshPaneAfterChange(pane1, null));
                                    },
                                    () -> AppExecutors.io().execute(() -> {
                                        // Expiry: now actually delete the files for good.
                                        // The grace period already passed, so this silent delete
                                        // offers no UI and cannot be cancelled mid-operation.
                                        ProgressManager deletePm = new ProgressManager(context, false);
                                        deletePm.setCancellable(false);
                                        try {
                                            deletePlainFiles(deletePm, filesToDelete, false,
                                                    useElevatedForDelete, filesToDisplay);
                                        } catch (Exception e) {
                                            context.removePendingDeletes(pendingPaths);
                                            AppExecutors.runOnUiIfAlive(context, () -> {
                                                new ErrorUtil(context).showError(e);
                                                // Deletion failed, so the hidden paths must
                                                // reappear once pendingDeletes is cleared.
                                                context.refreshPaneAfterChange(pane1, null);
                                            });
                                        } finally {
                                            context.removePendingDeletes(pendingPaths);
                                            deletePm.dismiss();
                                        }
                                    })));
                        } else if (toBin && !binnedOrigins.isEmpty()) {
                            context.handler.post(() -> Extensions.showMessageWithAction(
                                    context, R.string.moved_to_recycle_bin, R.string.undo, () ->
                                            AppExecutors.io().execute(() -> {
                                                if (RecycleBin.restoreByOrigins(context, binnedOrigins, binStartMs) > 0) {
                                                    context.handler.post(() -> context.refreshPaneAfterChange(pane1, null));
                                                }
                                            })));
                        } else if (toBin) {
                            context.handler.post(() ->
                                    feedback(context, R.string.moved_to_recycle_bin));
                        }
                    } catch (Exception e) {
                        pm.onFinished();
                        pm.dismiss();
                        // A cancelled delete is the user's own choice, not a
                        // failure worth reporting. What was already removed
                        // still has to leave the list, so the pane is refreshed.
                        context.handler.post(() -> {
                            state.clearSelection();
                            context.refreshPaneAfterChange(pane1, null);
                        });
                        if (!TransferCancelledException.isCancellation(e) && !pm.isCancelling()) {
                            new ErrorUtil(context).showError(e);
                        }
                    }
                });
                pm.bindFuture(future);
            };
            Runnable proceedWithAuth = () -> {
                if (!deferStage && sign[0]) SignWrapper.requireAuth(context, sw -> {
                    wrapper[0] = sw;
                    doDelete.run();
                });
                else doDelete.run();
            };
            Runnable checkAndRun = () -> {
                List<String> targetPaths = new ArrayList<>();
                boolean inKeyDir = false;
                if (!isInZip) {
                    if (multi) {
                        for (int idx : state.selectedPositions()) {
                            if (idx >= 0 && idx < values.length && values[idx] instanceof File f) {
                                String p = f.getAbsolutePath();
                                targetPaths.add(p);
                                if (PathGuards.isPathInKeyDirectory(p)) inKeyDir = true;
                            }
                        }
                    } else if (file != null) {
                        String p = file.getAbsolutePath();
                        targetPaths.add(p);
                        if (PathGuards.isPathInKeyDirectory(p)) inKeyDir = true;
                    }
                }
                boolean elevatedDelete = PrivilegeManager.Files.fileOpsOn(context);
                if (!targetPaths.isEmpty() && DeadManProtectionManager.isEnabled(context)) {
                    DeadManProtectionManager.RiskReport report = DeadManProtectionManager.assessFileOperation(
                            DeadManProtectionManager.OperationType.DELETE, targetPaths, elevatedDelete);
                    if (report.requiresConfirmation) {
                        DeadManWarningDialog.confirmReport(context, report,
                                context.getString(R.string.delete), proceedWithAuth, null);
                        return;
                    }
                }
                if (inKeyDir) {
                    applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(context)
                            .setTitle(R.string.warning_dangerous_directory)
                            .setMessage(R.string.warn_delete_s)
                            .setPositiveButton(R.string.delete, (d, w) -> proceedWithAuth.run())
                            .setNegativeButton(android.R.string.cancel, null)));
                } else {
                    proceedWithAuth.run();
                }
            };
            checkAndRun.run();
        };
        if (!uiPrefs().confirmDelete()) {
            // Confirmation toggled off: run the same guarded delete flow
            // directly. The Dead Man and key-directory checks inside
            // checkAndRun still apply, and the branches above have already
            // seeded the autosign/recycle-bin choices from their prefs.
            performDelete.onClick(null, DialogInterface.BUTTON_POSITIVE);
            return;
        }
        deleteDialog.setTitle(context.rss.getString(R.string.warning))
                .setPositiveButton(context.rss.getString(R.string.yes), performDelete)
                .setNegativeButton(android.R.string.cancel, null);
        AlertDialog shownDelete = deleteDialog.create();
        dialogUtil.styleAlertDialog(shownDelete);
        appendDeleteSize(shownDelete, customMsgView, isInZip, multi, file, values);
    }

    /**
     * Unified plain-file delete confirmation for hosts outside the panes
     * (the image viewer). Mirrors the pane dialog: warning title, size
     * line, and the recycle-bin choice in ask mode. The pane deferred-hide
     * undo mode is not ported here; with confirmation off, the delete runs
     * directly in the configured bin mode.
     */
    public static void confirmDeletePlainFiles(Activity activity, List<File> files,
                                               CharSequence names, Consumer<List<File>> onDeleted) {
        if (activity == null || files == null || files.isEmpty()) return;
        String binMode = RecycleBin.mode(activity);
        boolean insideBin = false;
        for (File f : files) {
            File parent = f.getParentFile();
            if ((parent != null && RecycleBin.isInsideBin(activity, parent))
                    || RecycleBin.cannotMoveToBin(activity, f)) {
                insideBin = true;
                break;
            }
        }
        final boolean targetInsideBin = insideBin;
        final MaterialCheckBox[] recycleCb = {null};
        Runnable runDelete = () -> {
            boolean toBin;
            if (targetInsideBin) {
                toBin = false;
            } else if (RecycleBin.MODE_ALWAYS.equals(binMode)) {
                toBin = true;
            } else if (RecycleBin.MODE_NEVER.equals(binMode)) {
                toBin = false;
            } else {
                toBin = recycleCb[0] != null ? recycleCb[0].isChecked()
                        : RecycleBin.lastChoiceEnabled(activity);
                RecycleBin.setLastChoice(activity, toBin);
            }
            List<String> targetPaths = new ArrayList<>();
            boolean inKeyDir = false;
            for (File f : files) {
                String path = f.getAbsolutePath();
                targetPaths.add(path);
                if (PathGuards.isPathInKeyDirectory(path)) inKeyDir = true;
            }
            boolean elevated = PrivilegeManager.Files.fileOpsOn(activity);
            Runnable proceed = () -> executeDeletePlain(activity, files, names, toBin, elevated, onDeleted);
            if (!targetPaths.isEmpty() && DeadManProtectionManager.isEnabled(activity)) {
                DeadManProtectionManager.RiskReport report = DeadManProtectionManager.assessFileOperation(
                        DeadManProtectionManager.OperationType.DELETE, targetPaths, elevated);
                if (report.requiresConfirmation) {
                    DeadManWarningDialog.confirmReport(activity, report,
                            activity.getString(R.string.delete), proceed, null);
                    return;
                }
            }
            if (inKeyDir) {
                DialogUtil.showHorizontal(BaseDialog.builder(activity)
                        .setTitle(R.string.warning_dangerous_directory)
                        .setMessage(R.string.warn_delete_s)
                        .setPositiveButton(R.string.delete, (d, w) -> proceed.run())
                        .setNegativeButton(android.R.string.cancel, null));
            } else {
                proceed.run();
            }
        };
        if (!uiPrefs().confirmDelete()) {
            runDelete.run();
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        LinearLayout ll = new LinearLayout(dialogContext);
        ll.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * dialogContext.getResources().getDisplayMetrics().density + 0.5f);
        ll.setPadding(pad, pad / 2, pad, 0);
        TextView msg = new TextView(dialogContext);
        msg.setId(android.R.id.message);
        msg.setText(activity.getString(R.string.confirm_delete_f, names));
        AppFont.applyTo(msg);
        ll.addView(msg);
        if (!targetInsideBin && RecycleBin.MODE_ASK.equals(binMode)) {
            recycleCb[0] = MpFields.checkBox(dialogContext, activity.getString(R.string.recycle_bin),
                    RecycleBin.lastChoiceEnabled(activity), null);
            AppFont.applyTo(recycleCb[0]);
            ll.addView(recycleCb[0]);
        }
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.warning)
                .setView(ll)
                .setPositiveButton(R.string.yes, (d, w) -> runDelete.run())
                .setNegativeButton(android.R.string.cancel, null));
        applyDialogFonts(dialog);
        appendPlainDeleteSize(activity, dialog, msg, files);
    }

    private static void applyDialogFonts(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private static void runAfterDelete(Context ctx, Runnable afterDelete) {
        if (afterDelete == null) return;
        if (ctx instanceof Activity activity) {
            AppExecutors.runOnUiIfAlive(activity, afterDelete);
        } else {
            AppExecutors.mainHandler().post(afterDelete);
        }
    }

    private static void executeDeletePlain(Activity activity, List<File> files, CharSequence names,
                                           boolean toBin, boolean elevated, Consumer<List<File>> onDeleted) {
        ProgressManager pm = new ProgressManager(activity, false);
        pm.showCount(true);
        pm.setShowItemCounterInTitle(true);
        pm.setControllable(true);
        pm.setOperation(R.string.op_deleting);
        pm.show();
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                Runnable successCallback = onDeleted != null
                        ? () -> onDeleted.accept(new ArrayList<>(files))
                        : null;
                deletePlainFiles(activity, pm, files, toBin, elevated, names, successCallback);
                pm.onFinished();
                pm.dismiss();
                if (toBin) {
                    AppExecutors.runOnUiIfAlive(activity, () ->
                            MpFeedback.show(activity, activity.getString(R.string.moved_to_recycle_bin),
                                    activity.findViewById(R.id.bottomBar)));
                }
            } catch (Exception e) {
                pm.onFinished();
                pm.dismiss();
                List<File> removed = new ArrayList<>();
                if (onDeleted != null) {
                    for (File f : files) {
                        boolean stillPresent = f.exists();
                        if (!stillPresent && elevated) {
                            stillPresent = PrivilegeManager.Files.exists(activity, f.getAbsolutePath());
                        }
                        if (!stillPresent) removed.add(f);
                    }
                }
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (onDeleted != null && !removed.isEmpty()) onDeleted.accept(removed);
                    if (!TransferCancelledException.isCancellation(e) && !pm.isCancelling()) {
                        new ErrorUtil(activity).showError(e);
                    }
                });
            }
        });
        pm.bindFuture(future);
    }

    private static void appendPlainDeleteSize(Activity activity, AlertDialog shown, TextView msg, List<File> files) {
        CharSequence base = msg.getText();
        msg.setText(base + "\n" + activity.getString(R.string.delete_size_calc));
        TransferControl scanControl = new TransferControl();
        shown.setOnDismissListener(d -> scanControl.cancel());
        AppExecutors.io().execute(() -> {
            try {
                long bytes = 0;
                long items = 0;
                long hidden = 0;
                boolean complete = true;
                for (File t : files) {
                    scanControl.checkpoint();
                    DirectoryStats stats = FileTreeStats.read(activity, t, scanControl, 10_000);
                    bytes += stats.bytes();
                    items += Math.max(0, stats.entries() - (t.isDirectory() ? 1 : 0));
                    hidden += stats.hidden();
                    complete &= stats.complete();
                }
                String info = activity.getString(R.string.delete_size_info,
                        Formatter.formatFileSize(activity, bytes), items, hidden)
                        + (complete ? "" : activity.getString(R.string.property_partial));
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (scanControl.isCancelled()) return;
                    try { msg.setText(base + "\n" + info); } catch (Exception ignored) {}
                });
            } catch (TransferCancelledException ignored) {}
        });
    }

    private void deletePlainFiles(ProgressManager pm, List<File> files, boolean toBin,
                                  boolean elevated, CharSequence names) throws IOException {
        deletePlainFiles(context, pm, files, toBin, elevated, names,
                () -> {
                    state.clearSelection();
                    context.refreshPaneAfterChange(pane1, null);
                });
    }

    static void deletePlainFiles(Context ctx, ProgressManager pm, List<File> files, boolean toBin,
                                 boolean elevated, CharSequence names, Runnable afterDelete) throws IOException {
        if (files.isEmpty()) return;
        for (File file : files) {
            if (!(file instanceof SafFile) && PathGuards.isPathBlocked(file.getAbsolutePath()))
                throw new IOException("Blocked: refusing to delete critical path: " + file.getAbsolutePath());
        }
        pm.setFile(files.get(0));
        pm.setPaths(files.get(0).getAbsolutePath(), null);
        PrivilegeManager.Backend backend = PrivilegeManager.Files.fileBackend(ctx);
        List<String> paths = new ArrayList<>();
        for (File file : files) paths.add(file.getAbsolutePath());
        boolean allLocal = files.stream().noneMatch(file -> file instanceof SafFile);
        if (toBin) {
            int total = files.size();
            pm.setProgress(0, total);
            pm.setText(ctx.getString(R.string.deleting, names));
            int removedCount = 0;
            for (File file : files) {
                pm.control().checkpoint();
                pm.setFile(file);
                pm.setPaths(file.getAbsolutePath(), null);
                if (!RecycleBin.moveToBin(ctx, file)) {
                    // Bin failure is not consent to permanently delete a file.
                    throw new IOException(ctx.getString(R.string.recycle_bin_move_failed, file.getName()));
                }
                removedCount++;
                pm.setProgress(Math.min(removedCount, total), total);
            }
            pm.setProgress(total, total);
            runAfterDelete(ctx, afterDelete);
            return;
        }
        pm.setText(ctx.getString(R.string.calculating));
        long entries = 0;
        boolean exact = true;
        List<DirectoryStats> batch = allLocal && backend == PrivilegeManager.Backend.ROOT
                ? PrivilegeManager.Native.stats(ctx, paths, pm.control(), 120_000) : null;
        for (int i = 0; i < files.size(); i++) {
            pm.control().checkpoint();
            File file = files.get(i);
            DirectoryStats stats = batch != null ? batch.get(i) : FileTreeStats.read(ctx, file, pm.control(), 120_000);
            entries += stats.entries();
            exact &= stats.complete();
        }
        final int total = exact && entries > 0 && entries <= Integer.MAX_VALUE ? (int) entries : 0;
        pm.setProgress(0, total);
        pm.setText(ctx.getString(R.string.deleting, names));
        int[] removed = {0};
        // Legacy Shizuku service reports once per root; native mpio reports every entry.
        boolean entryProgress = backend != PrivilegeManager.Backend.SHIZUKU
                || PrivilegeManager.Native.isShizukuNativeReady(ctx);
        if (allLocal) {
            PrivilegeManager.Files.deleteTree(ctx, paths, elevated, new ShellProgress.Listener() {
                @Override
                public void onProgress(int done, long bytes) {
                    if (entryProgress && total > 0) pm.setProgress(Math.min(done, total), total);
                }

                @Override
                public void onProgress(int done, long bytes, String currentItem) {
                    if (currentItem != null && !currentItem.isEmpty()) {
                        pm.setFile(currentItem);
                    }
                    onProgress(done, bytes);
                }
            }, pm.control());
        } else {
            for (File file : files) {
                pm.control().checkpoint();
                if (file instanceof SafFile saf) {
                    SafFs.delete(saf);
                } else {
                    String abs = file.getAbsolutePath();
                    boolean deleted;
                    try {
                        deleted = FileUtils.deleteTreeParallel(file, countingDeleter(pm, removed, total));
                    } finally {
                        PrivilegeManager.Root.invalidateTree(ctx, abs);
                        PrivilegeManager.Shizuku.invalidateListingTree(abs);
                    }
                    if (!deleted) {
                        throw new IOException(ctx.getString(R.string.delete_failed, file.getName()));
                    } else {
                        PrivilegeManager.Staging.purgeForDeletedPath(ctx, abs);
                    }
                }
            }
        }
        // The delete APIs already verify unlink/rmdir/exit status. Checking
        // 5000 paths again via su was the long unexplained wait at 100%.
        if (total > 0) pm.setProgress(total, total);
        runAfterDelete(ctx, afterDelete);
    }

    public void showMoveDialog(int position, File file, ZipEntryInfo entry, boolean multi) {
        Object[] values = state.values();
        boolean isInZip = state.isInZip();
        File zipFile = isInZip && entry != null ? entry.getZipFile() : null;
        if (isInZip && zipFile == null && multi && values != null) {
            for (int pos : state.selectedPositions()) {
                if (pos >= 0 && pos < values.length && values[pos] instanceof ZipEntryInfo ze) {
                    zipFile = ze.getZipFile();
                    if (zipFile != null) break;
                }
            }
        }
        final File targetZip = zipFile;
        final boolean deferStage = isInZip && ArchiveStagingStore.shouldStage(context, targetZip);
        boolean isApk = isInZip && targetZip != null && !deferStage && ApkIconHelper.isApkArchiveName(targetZip.getName());

        if (!isInZip) {
            // Regular folder move: proceed directly via fileOps without unnecessary dialog
            Object item = multi ? null : (values != null && position >= 0 && position < values.length ? values[position] : file);
            fileOps.moveAsync(item);
            return;
        }

        // Inside archive (especially APK): show single confirmation dialog covering all selected files
        CharSequence filesToDisplay = getFilesToDisplay(multi, position);
        SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(context);
        boolean[] sign = new boolean[1];

        MaterialAlertDialogBuilder moveDialog = dialogUtil.getDialogBuilder();
        if (isApk) {
            Context dialogContext = moveDialog.getContext();
            LinearLayout ll = (LinearLayout) LayoutInflater.from(dialogContext).inflate(R.layout.item_modified_dialog, null);
            TextView customMsgView = ll.findViewById(R.id.modifiedText);
            customMsgView.setText(context.rss.getString(R.string.confirm_move_f, filesToDisplay));
            MaterialCheckBox autosign = ll.findViewById(R.id.autosign);
            autosign.setChecked(sign[0] = settings.getBoolean("autosign", true));
            autosign.setOnCheckedChangeListener((buttonView, isChecked) -> settings.edit().putBoolean("autosign", sign[0] = isChecked).apply());
            ll.findViewById(R.id.sign_settings).setOnClickListener(context.uiHelper.showSignSettingsDialog());
            moveDialog.setView(ll);
        } else {
            moveDialog.setMessage(context.rss.getString(R.string.confirm_move_f, filesToDisplay));
        }

        moveDialog.setTitle(context.rss.getString(R.string.warning))
                .setPositiveButton(context.rss.getString(R.string.yes), (dialog, which) -> {
                    SignWrapper[] wrapper = new SignWrapper[1];
                    Runnable doMove = () -> {
                        Object item = multi ? null : (values != null && position >= 0 && position < values.length ? values[position] : entry);
                        fileOps.moveZipEntryWithSigning(item, targetZip, isApk && sign[0], wrapper[0]);
                    };
                    if (isApk && sign[0]) {
                        SignWrapper.requireAuth(context, sw -> {
                            wrapper[0] = sw;
                            doMove.run();
                        });
                    } else {
                        doMove.run();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null);

        AlertDialog shownMove = moveDialog.create();
        dialogUtil.styleAlertDialog(shownMove);
        shownMove.show();
    }

    public void showRestoreDialog(int position, File file, boolean multi) {
        Object[] values = state.values();
        List<File> targets = new ArrayList<>();
        if (multi) {
            for (int i : state.selectedPositions()) {
                if (values != null && i >= 0 && i < values.length && values[i] instanceof File) {
                    File f = (File) values[i];
                    if (f.getName().toLowerCase(Locale.ROOT).endsWith(".bak")) targets.add(f);
                }
            }
        } else if (file != null && file.getName().toLowerCase(Locale.ROOT).endsWith(".bak")) {
            targets.add(file);
        }
        if (targets.isEmpty()) return;

        AppExecutors.io().execute(() -> {
            boolean applyToAll = false;
            int rememberedAction = -1;
            boolean anyRenamed = false;
            String lastRestoredName = null;
            boolean useElevated = PrivilegeManager.Files.fileOpsOn(context);

            for (File src : targets) {
                File parent = src.getParentFile();
                if (parent == null) continue;
                String srcName = src.getName();
                String destName = srcName.substring(0, srcName.length() - 4);
                File dest = new File(parent, destName);
                boolean replace = false;
                if (parent instanceof SafFile) {
                    File[] children = parent.listFiles();
                    if (children != null) {
                        for (File child : children) {
                            if (destName.equals(child.getName())) {
                                dest = child;
                                break;
                            }
                        }
                    }
                }

                if (dirHasEntry(context, parent, dest.getName(), useElevated) && !RenameUtil.sameFile(src, dest)) {
                    int action;
                    if (applyToAll && rememberedAction != -1) {
                        action = rememberedAction;
                    } else {
                        String suggestedName = getDuplicateRestoreName(context, destName, parent, useElevated);
                        CopyConflictDialog.Conflict conflict = new CopyConflictDialog.Conflict(
                                src, srcName, src.length(), src.lastModified(),
                                dest.getName(), dest.length(), dest.lastModified(),
                                suggestedName
                        );
                        CopyConflictDialog.Decision decision = CopyConflictDialog.askConflict(
                                context, dialogUtil,
                                R.string.copy_conflict_title, R.string.copy_conflict_title_all,
                                Collections.singletonList(conflict), null
                        );
                        action = decision.action;
                        if (decision.applyToAll) {
                            applyToAll = true;
                            rememberedAction = action;
                        }
                    }

                    if (action == CopyConflictDialog.ACTION_CANCEL) {
                        break;
                    } else if (action == CopyConflictDialog.ACTION_SKIP) {
                        continue;
                    } else if (action == CopyConflictDialog.ACTION_KEEP_BOTH) {
                        String newName = getDuplicateRestoreName(context, destName, parent, useElevated);
                        dest = new File(parent, newName);
                    } else if (action == CopyConflictDialog.ACTION_REPLACE) {
                        replace = true;
                    }
                }

                if (RenameUtil.sameFile(src, dest)) continue;
                if (!DeadManWarningDialog.awaitConfirmFileOp(context,
                        DeadManProtectionManager.OperationType.RENAME_OR_MOVE,
                        List.of(src.getAbsolutePath(), dest.getAbsolutePath()), useElevated)) break;
                if (replace) {
                    try {
                        removeTargetForRestoreReplace(context, dest, useElevated);
                        if (dirHasEntry(context, parent, dest.getName(), useElevated)) {
                            throw new java.io.IOException("Cannot replace " + dest.getName());
                        }
                    } catch (Exception e) {
                        String detail = Exceptions.briefMessage(e);
                        context.handler.post(() -> feedback(context, detail));
                        continue;
                    }
                }
                if (RenameUtil.renameFile(context, src, dest)) {
                    anyRenamed = true;
                    lastRestoredName = dest.getName();
                }
            }

            if (anyRenamed) {
                final String highlight = targets.size() == 1 ? lastRestoredName : null;
                context.handler.post(() -> {
                    state.clearSelection();
                    context.refreshPaneAfterChange(pane1, highlight);
                    if (highlight != null) context.flashPaneItem(pane1, highlight);
                });
            }
        });
    }

    private static String getDuplicateRestoreName(Context context, String fileName, File destinationFolder, boolean useElevated) {
        String saved = uiPrefs().conflictNamingStyle();
        io.github.abdurazaaqmohammed.util.io.FileUtils.ConflictStyle style =
                UiPrefsPort.CONFLICT_NAMING_PAREN.equals(saved)
                        ? io.github.abdurazaaqmohammed.util.io.FileUtils.ConflictStyle.PAREN
                        : UiPrefsPort.CONFLICT_NAMING_TIMESTAMP.equals(saved)
                        ? io.github.abdurazaaqmohammed.util.io.FileUtils.ConflictStyle.TIMESTAMP
                        : io.github.abdurazaaqmohammed.util.io.FileUtils.ConflictStyle.UNDERSCORE;
        return io.github.abdurazaaqmohammed.util.io.FileUtils.getUnusedName(fileName, style,
                candidate -> dirHasEntry(context, destinationFolder, candidate, useElevated));
    }

    private static boolean dirHasEntry(Context context, File dir, String name, boolean useElevated) {
        if (dir instanceof SafFile) {
            File[] children = dir.listFiles();
            if (children != null) for (File child : children) if (name.equals(child.getName())) return true;
            return false;
        }
        File f = new File(dir, name);
        if (f.exists()) return true;
        if (useElevated) {
            try {
                return PrivilegeManager.Files.exists(context, f.getAbsolutePath());
            } catch (Exception ignored) {}
        }
        return false;
    }

    /**
     * True when the typed name is a safe destination for a restored backup:
     * non-empty, a plain entry name (no path separators) and not a relative
     * path fragment. Restores are always resolved against the backup's own
     * folder, so this is what keeps a restore inside that folder.
     */
    static boolean isValidRestoreName(String name) {
        if (name == null) return false;
        String trimmed = name.trim();
        if (trimmed.isEmpty() || ".".equals(trimmed) || "..".equals(trimmed)) return false;
        return trimmed.indexOf('/') < 0 && trimmed.indexOf('\\') < 0 && trimmed.indexOf('\0') < 0;
    }

    /** The bulk restore's destination rule: the backup name minus its last ".bak". */
    static String defaultRestoreName(String backupName) {
        if (backupName == null) return "";
        String lower = backupName.toLowerCase(Locale.ROOT);
        return lower.endsWith(".bak") ? backupName.substring(0, backupName.length() - 4) : backupName;
    }

    /**
     * Rename-style restore dialog for one .bak file, exposed for the Restore
     * menu and any other caller that wants the same flow. Prefilled with the
     * default destination (the backup name minus its last ".bak") and offering
     * Restore/Cancel. Tapping Restore only validates the name first — nothing
     * on disk changes there; when the name is taken, the replacement is
     * confirmed through {@link CopyConflictDialog} and failures are reported
     * instead of being swallowed.
     */
    public static void showBackupRestoreDialog(MainActivity context, DialogUtil dialogUtil, boolean pane1, File file) {
        if (context == null || dialogUtil == null || file == null) return;
        String backupName = file.getName();
        if (!backupName.toLowerCase(Locale.ROOT).endsWith(".bak")) return;
        File parent = file.getParentFile();
        if (parent == null) return;

        MaterialAlertDialogBuilder restoreDialog = dialogUtil.getDialogBuilder();
        Context dialogContext = restoreDialog.getContext();
        com.google.android.material.textfield.TextInputLayout nameField = MpFields.outlinedText(
                dialogContext, context.getString(R.string.enter_name), null, false);
        nameField.setEndIconMode(com.google.android.material.textfield.TextInputLayout.END_ICON_CLEAR_TEXT);
        EditText input = nameField.getEditText();
        if (input == null) return;
        input.setSingleLine(true);
        input.setText(defaultRestoreName(backupName));
        restoreDialog
                .setTitle(context.rss.getString(R.string.restore_backup))
                .setView(nameField)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(context.rss.getString(R.string.restore), null);
        AlertDialog ad = restoreDialog.create();
        ad.setOnShowListener(d -> {
            input.requestFocus();
            RenameUtil.selectBaseName(input, true);
        });
        if (ad.getWindow() != null) {
            try {
                ad.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
            } catch (Exception ignored) {}
        }
        dialogUtil.styleAlertDialog(ad);
        // The positive button is overridden instead of using the builder
        // callback so the dialog stays open when the typed name fails
        // validation, letting the user fix it rather than reopening.
        // styleAlertDialog() shows the dialog synchronously only when already
        // on the UI thread, so the hookup goes through the main handler to
        // guarantee the buttons exist by then.
        context.handler.post(() -> ad.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = input.getText() == null ? "" : input.getText().toString().trim();
            if (!isValidRestoreName(name)) {
                feedback(context, context.rss.getString(R.string.restore_invalid_name));
                return;
            }
            ad.dismiss();
            // The conflict-checked rename runs off the UI thread like the
            // rest of the restore code.
            AppExecutors.io().execute(() -> restoreSingleBackup(context, dialogUtil, pane1, file, new File(parent, name)));
        }));
    }

    /**
     * Renames one backup onto {@code dest} on the caller's worker thread,
     * asking through {@link CopyConflictDialog} before replacing an existing
     * file. Mirrors the bulk restore's per-file handling.
     */
    private static void restoreSingleBackup(MainActivity context, DialogUtil dialogUtil, boolean pane1, File src, File dest) {
        try {
            if (!src.exists()) throw new java.io.IOException("Backup no longer exists: " + src.getName());
            File parent = src.getParentFile();
            if (parent instanceof SafFile) {
                File[] children = parent.listFiles();
                if (children != null) for (File child : children) {
                    if (dest.getName().equals(child.getName())) {
                        dest = child;
                        break;
                    }
                }
            }
            boolean useElevated = PrivilegeManager.Files.fileOpsOn(context);
            boolean replace = false;
            if (dirHasEntry(context, parent, dest.getName(), useElevated) && !RenameUtil.sameFile(src, dest)) {
                CopyConflictDialog.Conflict conflict = new CopyConflictDialog.Conflict(
                        src, src.getName(), src.length(), src.lastModified(),
                        dest.getName(), dest.length(), dest.lastModified(),
                        getDuplicateRestoreName(context, dest.getName(), parent, useElevated)
                );
                int action = CopyConflictDialog.askSingle(context, dialogUtil, conflict, null);
                if (action == CopyConflictDialog.ACTION_CANCEL || action == CopyConflictDialog.ACTION_SKIP) return;
                if (action == CopyConflictDialog.ACTION_KEEP_BOTH) {
                    dest = new File(parent, getDuplicateRestoreName(context, dest.getName(), parent, useElevated));
                } else if (action == CopyConflictDialog.ACTION_REPLACE) {
                    replace = true;
                }
            }
            if (RenameUtil.sameFile(src, dest)) return;
            if (!DeadManWarningDialog.awaitConfirmFileOp(context,
                    DeadManProtectionManager.OperationType.RENAME_OR_MOVE,
                    List.of(src.getAbsolutePath(), dest.getAbsolutePath()), useElevated)) return;
            if (replace) {
                removeTargetForRestoreReplace(context, dest, useElevated);
                if (dirHasEntry(context, parent, dest.getName(), useElevated)) {
                    throw new java.io.IOException("Cannot replace " + dest.getName());
                }
            }
            String restoredName = dest.getName();
            File destination = dest;
            if (RenameUtil.renameFile(context, src, destination)) {
                context.handler.post(() -> {
                    context.refreshPaneAfterChange(pane1, restoredName);
                    context.flashPaneItem(pane1, restoredName);
                });
            } else {
                context.handler.post(() -> Extensions.showMessage(context,
                        context.rss.getString(R.string.failed_to_renamex, src.getName()),
                        FileUtils.describeWriteProblem(context, destination)));
            }
        } catch (Exception e) {
            context.handler.post(() -> new ErrorUtil(context).showError(e));
        }
    }

    private static boolean shouldUseRecycleBinOnReplace(Context context, File target) {
        if (target == null || target instanceof SafFile) return false;
        String mode = RecycleBin.mode(context);
        if (RecycleBin.MODE_NEVER.equals(mode)) return false;
        if (RecycleBin.cannotMoveToBin(context, target)) return false;
        return RecycleBin.MODE_ALWAYS.equals(mode) || RecycleBin.lastChoiceEnabled(context);
    }

    private static void removeTargetForRestoreReplace(Context context, File dest, boolean useElevated) throws java.io.IOException {
        if (shouldUseRecycleBinOnReplace(context, dest)) {
            if (!RecycleBin.moveToBin(context, dest, "replace")) {
                throw new java.io.IOException(context.getString(R.string.recycle_bin_move_failed, dest.getName()));
            }
            return;
        }
        if (dest instanceof SafFile saf) {
            SafFs.delete(saf);
            return;
        }
        if (!dest.delete() && useElevated) {
            try {
                PrivilegeManager.Files.delete(context, dest.getAbsolutePath(), true);
            } catch (Exception ignored) {}
        }
    }

    private void appendDeleteSize(AlertDialog shown, TextView customMsg, boolean isInZip,
                                  boolean multi, File file, Object[] values) {
        if (isInZip) return;
        TextView target = customMsg != null ? customMsg
                : (shown == null ? null : shown.findViewById(android.R.id.message));
        if (target == null) return;
        List<File> targets = new ArrayList<>();
        if (multi) {
            for (int i : state.selectedPositions()) {
                if (i < 0 || i >= values.length) continue;
                if (values[i] instanceof File) targets.add((File) values[i]);
            }
        } else if (file != null) targets.add(file);
        if (targets.isEmpty()) return;
        CharSequence base = target.getText();
        target.setText(base + "\n" + context.rss.getString(R.string.delete_size_calc));
        TransferControl scanControl = new TransferControl();
        shown.setOnDismissListener(d -> scanControl.cancel());
        AppExecutors.io().execute(() -> {
            try {
                long bytes = 0;
                long items = 0;
                long hidden = 0;
                List<String> paths = new ArrayList<>();
                for (File t : targets) paths.add(t.getAbsolutePath());
                boolean local = targets.stream().noneMatch(t -> t instanceof SafFile);
                List<DirectoryStats> batch = local && PrivilegeManager.Files.fileBackend(context) == PrivilegeManager.Backend.ROOT
                        ? PrivilegeManager.Native.stats(context, paths, scanControl, 10_000) : null;
                boolean complete = true;
                for (int i = 0; i < targets.size(); i++) {
                    scanControl.checkpoint();
                    File t = targets.get(i);
                    DirectoryStats stats = batch != null ? batch.get(i) : FileTreeStats.read(context, t, scanControl, 10_000);
                    bytes += stats.bytes();
                    items += Math.max(0, stats.entries() - (t.isDirectory() ? 1 : 0));
                    hidden += stats.hidden();
                    complete &= stats.complete();
                }
                String info = context.rss.getString(R.string.delete_size_info,
                        Formatter.formatFileSize(context, bytes), items, hidden)
                        + (complete ? "" : context.getString(R.string.property_partial));
                context.handler.post(() -> {
                    if (scanControl.isCancelled()) return;
                    try { target.setText(base + "\n" + info); } catch (Exception ignored) {}
                });
            } catch (TransferCancelledException ignored) {}
        });
    }

    public void showCompressDialog(File file, String fileName, boolean multi) {
        boolean isInZip = state.isInZip();
        if (isInZip) {
            return;
        }
        File parentFile2 = file.getParentFile();
        String parentFileName = parentFile2.getName();
        MaterialAlertDialogBuilder compressDialog = BaseDialog.builder(context);
        Context dialogContext = compressDialog.getContext();
        compressDialog.setTitle(context.rss.getString(R.string.compress));
        View compressView = BaseDialog.inflate(dialogContext, R.layout.compress_dialog);

        TextInputEditText filenameEditText = compressView.findViewById(R.id.filename_compress_edittext);
        filenameEditText.setText((multi ? parentFileName : FilenameUtils.removeExtension(fileName)) + ".zip");
        SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(context);

        String[] archiveFormats = ArchiveUtil.getSupportedCreateExts();
        AutoCompleteTextView archiveFormatInput = compressView.findViewById(R.id.compress_format);
        View pwContainer = compressView.findViewById(R.id.pw_container);
        TextInputEditText pwEditText = compressView.findViewById(R.id.pw_edittext);
        Consumer<String> updatePwVisibility = currentFormat -> {
            boolean isZip = currentFormat != null && ".zip".equalsIgnoreCase(currentFormat.trim());
            pwContainer.setVisibility(isZip ? View.VISIBLE : View.GONE);
            if (!isZip) pwEditText.setText("");
        };
        archiveFormatInput.setText(archiveFormats[0]);
        updatePwVisibility.accept(archiveFormats[0]);
        archiveFormatInput.setAdapter(new ArrayAdapter<>(dialogContext, R.layout.dropdownitem, archiveFormats));
        // Keep the filename extension in sync with the picked format, so
        // "name.zip" + switching to .7z does not produce "name.zip.7z".
        archiveFormatInput.setOnItemClickListener((parent2, view2, position2, id2) -> {
            String picked = archiveFormats[position2];
            updatePwVisibility.accept(picked);
            String current = filenameEditText.getText().toString().trim();
            String stripped = current;
            for (String ext : archiveFormats) {
                if (stripped.toLowerCase(Locale.ENGLISH).endsWith(ext)) {
                    stripped = stripped.substring(0, stripped.length() - ext.length());
                    break;
                }
            }
            if (!stripped.isEmpty()) filenameEditText.setText(stripped + picked);
        });

        AutoCompleteTextView compressLevelInput = compressView.findViewById(R.id.compress_level);
        List<String> compressionLevels = new ArrayList<>();
        for (CompressionLevel cl : CompressionLevel.values()) compressionLevels.add(cl.name());
        List<String> compressionLabels = new ArrayList<>();
        for (String level : compressionLevels) {
            compressionLabels.add(CompressionLevelLabels.label(dialogContext, level));
        }
        compressLevelInput.setAdapter(new ArrayAdapter<>(dialogContext, R.layout.dropdownitem, compressionLabels));
        String storedCompressLevel = settings.getString("compressLevel", CompressionLevel.NO_COMPRESSION.name());
        int storedCompressIndex = compressionLevels.indexOf(storedCompressLevel);
        compressLevelInput.setText(compressionLabels.get(storedCompressIndex >= 0 ? storedCompressIndex
                : compressionLevels.indexOf(CompressionLevel.NO_COMPRESSION.name())), false);
        compressLevelInput.setOnItemClickListener((parent2, view1, position2, id1) ->
                settings.edit().putString("compressLevel", compressionLevels.get(position2)).apply());
        compressDialog.setView(compressView);
        compressDialog.setNegativeButton(context.rss.getString(android.R.string.cancel), null);
        compressDialog.setPositiveButton(context.rss.getString(R.string.compress), (dialog4, which) -> {
            String name = ((TextInputEditText) compressView.findViewById(R.id.filename_compress_edittext)).getText().toString().trim();
            if (name.isEmpty()) name = multi ? parentFileName : FilenameUtils.removeExtension(fileName);
            String format = ((AutoCompleteTextView) compressView.findViewById(R.id.compress_format)).getText().toString().trim();
            if (!format.startsWith(".")) format = "." + format;
            if (!name.toLowerCase(Locale.ENGLISH).endsWith(format)) name += format;
            File outputZip = new File(parentFile2, name);
            if (outputZip.exists()) {
                File existing = outputZip;
                String existingFormat = format;
                MaterialAlertDialogBuilder outputExistsDialog = BaseDialog.builder(context);
                outputExistsDialog
                        .setTitle(context.rss.getString(R.string.output_exists_title))
                        .setMessage(context.rss.getString(R.string.output_exists_msg, existing.getName()))
                        .setPositiveButton(context.rss.getString(R.string.create_new_file), (d, w) -> runCompress(FileUtils.getUnusedFile(existing), existingFormat, file, fileName, multi, compressView))
                        .setNeutralButton(context.rss.getString(R.string.add_to_existing), (d, w) -> runCompress(existing, existingFormat, file, fileName, multi, compressView))
                        .setNegativeButton(context.rss.getString(android.R.string.cancel), null);
                DialogUtil.showHorizontal(outputExistsDialog);
                return;
            }
            runCompress(outputZip, format, file, fileName, multi, compressView);
        });
        context.handler.post(() -> KeyboardUtil.resizeForIme(DialogUtil.showHorizontal(compressDialog)));
    }

    /** Formats that compress exactly one stream (no container), so they only
     *  make sense for a single selected file. */
    private static boolean isSingleFileFormat(String format) {
        String f = format == null ? "" : format.toLowerCase(Locale.ROOT);
        return f.equals(".gz") || f.equals(".bz2") || f.equals(".xz") || f.equals(".zst");
    }

    private void runCompress(File outputZip, String format, File file, String fileName, boolean multi, View compressView) {
        Object[] values = state.values();
        // Single-file methods cannot represent a multi-selection; stop here
        // with a clear message instead of dying deep inside the archiver.
        if (isSingleFileFormat(format) && multi && state.selectedPositions().size() > 1) {
            feedback(context, context.rss.getString(R.string.compress_single_file_only, format));
            return;
        }
        // Password encryption works only with ZIP archives.
        CharSequence pwText = ((TextView) compressView.findViewById(R.id.pw_edittext)).getText();
        if (!".zip".equalsIgnoreCase(format == null ? "" : format.trim()) && !TextUtils.isEmpty(pwText)) {
            feedback(context, context.rss.getString(R.string.compress_password_zip_only));
            return;
        }
        // Compression honours the pause and cancel buttons.
        ProgressManager pm = new ProgressManager(context, false);
        pm.showCount(true);
        pm.setDualProgress(true);
        pm.setShowItemCounterInTitle(true);
        pm.setIncrementItemsOnFile(true);
        pm.setOperation(R.string.op_compressing);
        pm.setText(context.rss.getString(R.string.compressing));
        pm.setControllable(true);
        pm.show();
        SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(context);
        Future<?> future = AppExecutors.io().submit(() -> {
            final File[] outerStageRef = new File[1];
            try {
                List<File> sources = new ArrayList<>();
                if (multi) {
                    for (int i : state.selectedPositions()) sources.add((File) values[i]);
                } else sources.add(file);
                // Sources may live under /data and be invisible to the app, so
                // the totals have to come from the shell in that case.
                FileUtils.Measure measuredTotal = null;
                if (PrivilegeManager.Files.fileOpsOn(context)) {
                    List<String> sourcePaths = new ArrayList<>(sources.size());
                    for (File s : sources) sourcePaths.add(s.getAbsolutePath());
                    FileUtils.MeasureSet set = PrivilegeManager.Files.measureSetElevated(context, sourcePaths);
                    if (set != null && set.total.files > 1) measuredTotal = set.total;
                }
                final FileUtils.Measure measure = measuredTotal != null
                        ? measuredTotal : FileUtils.measure(sources, 20000);
                final int totalSources = measure.files;
                final long totalBytes = measure.bytes;
                pm.setProgress(0, totalSources);
                pm.setBytes(0L, totalBytes);
                if (sources.size() == 1) {
                    pm.setFile(sources.get(0));
                    pm.setPaths(sources.get(0), outputZip);
                } else {
                    pm.setDestination(outputZip);
                }
                final FileUtils.TransferListener listener = pm.listener();

                boolean compressElevated = PrivilegeManager.Files.fileOpsOn(context);
                File compressStageTmp = null;
                List<File> readableSources = sources;
                File effectiveOutput = outputZip;
                boolean outputToRoot = false;
                boolean outputToSaf = false;
                // Provider documents and root-only files are staged into a
                // real folder either way: the archivers read plain Files.
                boolean anyNeedStage = false;
                for (File s : sources) {
                    if (PrivilegeManager.Staging.needsStaging(context, s)) { anyNeedStage = true; break; }
                }
                if (compressElevated || anyNeedStage) {
                    if (anyNeedStage) {
                        try {
                            compressStageTmp = new File(context.getCacheDir(), "compress_stage_" + System.currentTimeMillis());
                            outerStageRef[0] = compressStageTmp;
                            //noinspection ResultOfMethodCallIgnored
                            compressStageTmp.mkdirs();
                            readableSources = new ArrayList<>();
                            for (File s : sources) {
                                pm.control().checkpoint();
                                if (PrivilegeManager.Staging.needsStaging(context, s)) {
                                    File stagedChild = new File(compressStageTmp, s.getName());
                                    if (s.isDirectory()) PrivilegeManager.Files.stageTree(context, s.getAbsolutePath(), stagedChild);
                                    else PrivilegeManager.Files.stageFile(context, s.getAbsolutePath(), stagedChild);
                                    readableSources.add(stagedChild);
                                } else readableSources.add(s);
                            }
                        } catch (Exception e) {
                            if (outerStageRef[0] != null) Util.deleteDir(outerStageRef[0]);
                            pm.onFinished();
                            pm.dismiss();
                            if (!TransferCancelledException.isCancellation(e)) {
                                new ErrorUtil(context).showError(e);
                            }
                            return;
                        }
                    }
                    File outParent = outputZip.getParentFile();
                    if (outParent != null && !outParent.canWrite()
                            && PrivilegeManager.Files.exists(context, outParent.getAbsolutePath())) {
                        outputToRoot = true;
                        if (compressStageTmp == null) {
                            compressStageTmp = new File(context.getCacheDir(),
                                    "compress_stage_" + System.currentTimeMillis());
                            outerStageRef[0] = compressStageTmp;
                            //noinspection ResultOfMethodCallIgnored
                            compressStageTmp.mkdirs();
                        }
                        effectiveOutput = new File(compressStageTmp, outputZip.getName());
                    }
                }
                if (!outputToRoot && SafFs.isSaf(outputZip.getParentFile())) {
                    // The archive is created in cache and streamed into the
                    // provider folder when done.
                    outputToSaf = true;
                    if (compressStageTmp == null) {
                        compressStageTmp = new File(context.getCacheDir(),
                                "compress_stage_" + System.currentTimeMillis());
                        outerStageRef[0] = compressStageTmp;
                        //noinspection ResultOfMethodCallIgnored
                        compressStageTmp.mkdirs();
                    }
                    effectiveOutput = new File(compressStageTmp, outputZip.getName());
                }
                final List<File> finalSources = readableSources;
                final File finalOutput = effectiveOutput;
                final boolean finalToRoot = outputToRoot;
                final boolean finalToSaf = outputToSaf;
                final File finalStageTmp = compressStageTmp;

                if (format.equals(".zip")) {
                    ZipParameters zipParameters = new ZipParameters();
                    CompressionLevel compressionLevel = CompressionLevel.valueOf(settings.getString("compressLevel", CompressionLevel.NO_COMPRESSION.name()));
                    zipParameters.setCompressionLevel(compressionLevel);
                    if (compressionLevel == CompressionLevel.NO_COMPRESSION)
                        zipParameters.setCompressionMethod(CompressionMethod.STORE);
                    CharSequence pw = ((TextView) compressView.findViewById(R.id.pw_edittext)).getText();

                    ZipProgressPump pump = null;
                    ZipTransferControl zipControl = null;
                    try (ZipFile zf = new ZipFile(finalOutput)) {
                        if (!TextUtils.isEmpty(pw)) {
                            zipParameters.setEncryptFiles(true);
                            zipParameters.setEncryptionMethod(EncryptionMethod.AES);
                            zf.setPassword(pw.toString().toCharArray());
                        }
                        // Attached before the pump starts: the bridge may replace
                        // zip4j's monitor, and the pump has to poll the one zip4j
                        // actually writes through or the dialog would freeze.
                        // It also lets the dialog pause and stop the compression
                        // mid-archive instead of only between sources.
                        zipControl = ZipTransferControl.attach(zf, pm.control());
                        // zip4j reports chunk-level progress through its monitor;
                        // the pump turns that into the live byte rate.
                        pump = new ZipProgressPump(zf.getProgressMonitor(), listener, path -> {
                            File src = new File(path);
                            listener.onFile(src, null);
                            if (src.isFile()) listener.onFileSize(src.length());
                        });
                        pump.start();
                        int compressed = 0;
                        for (File source : finalSources) {
                            pm.setFile(source);
                            pm.setPaths(source, outputZip);
                            if (source.isDirectory())
                                zf.addFolder(source, zipParameters);
                            else zf.addFile(source, zipParameters);
                            compressed += Math.max(1, FileUtils.countFilesForProgress(source, 20000));
                            pm.setItemsAtLeast(Math.min(compressed, totalSources), totalSources);
                        }
                        if (pm.control().isCancelled()) throw new TransferCancelledException();
                        if (finalToRoot) PrivilegeManager.Files.uploadFile(context, finalOutput, outputZip.getAbsolutePath());
                        else if (finalToSaf) SafFs.copyFrom(finalOutput, (SafFile) outputZip.getParentFile(), "application/zip");
                        pm.setProgress(totalSources, totalSources);
                        pm.setBytes(totalBytes, totalBytes);
                        pm.onFinished();
                        pm.dismiss();
                    } catch (Exception e) {
                        pm.onFinished();
                        pm.dismiss();
                        // A cancelled compression leaves an unusable archive
                        // behind, so it is removed rather than kept.
                        if (TransferCancelledException.isCancellation(e) || pm.control().isCancelled()) {
                            if (finalOutput.exists()) finalOutput.delete();
                        } else {
                            new ErrorUtil(context).showError(e);
                        }
                    } finally {
                        if (pump != null) pump.stop();
                        if (zipControl != null) zipControl.detach();
                        context.handler.post(context::reloadCurrentFolder);
                        if (finalStageTmp != null && !finalToRoot) Util.deleteDir(finalStageTmp);
                        else if (finalStageTmp != null && finalToRoot && !finalOutput.equals(outputZip)) {
                            // Keep only the delivered archive; drop staged sources.
                            for (File s : finalSources) {
                                if (s.getParentFile() != null && s.getParentFile().equals(finalStageTmp)
                                        && !s.equals(finalOutput)) Util.deleteDir(s);
                            }
                            //noinspection ResultOfMethodCallIgnored
                            finalOutput.delete();
                        }
                    }
                } else {
                    try {
                        ArchiveUtil.create(finalOutput, finalSources, listener);
                        if (pm.control().isCancelled()) throw new TransferCancelledException();
                        if (finalToRoot) PrivilegeManager.Files.uploadFile(context, finalOutput, outputZip.getAbsolutePath());
                        else if (finalToSaf) SafFs.copyFrom(finalOutput, (SafFile) outputZip.getParentFile(), null);
                        pm.setProgress(totalSources, totalSources);
                        pm.setBytes(totalBytes, totalBytes);
                        pm.onFinished();
                        pm.dismiss();
                        context.handler.post(context::reloadCurrentFolder);
                    } catch (Exception e) {
                        pm.onFinished();
                        pm.dismiss();
                        // A cancelled compression leaves an unusable archive
                        // behind, so it is removed rather than kept.
                        if (TransferCancelledException.isCancellation(e) || pm.control().isCancelled()) {
                            if (finalOutput.exists()) finalOutput.delete();
                        } else {
                            new ErrorUtil(context).showError(e);
                        }
                    } finally {
                        if (finalStageTmp != null) Util.deleteDir(finalStageTmp);
                    }
                }
                outerStageRef[0] = null;
            } catch (Throwable t) {
                pm.onFinished();
                pm.dismiss();
                if (outerStageRef[0] != null) Util.deleteDir(outerStageRef[0]);
                if (!TransferCancelledException.isCancellation(t) && !pm.control().isCancelled()) {
                    new ErrorUtil(context).showError(t instanceof Exception ex ? ex : new RuntimeException(t));
                }
            }
        });
        pm.bindFuture(future);
    }

    private static UiPrefsPort uiPrefs() {
        return ServiceLocator.get().uiPrefs();
    }
}

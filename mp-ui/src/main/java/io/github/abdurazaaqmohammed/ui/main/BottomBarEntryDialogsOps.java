package io.github.abdurazaaqmohammed.ui.main;

import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.files.network.RemoteFile;
import io.github.abdurazaaqmohammed.feature.ftp.FTPFileWrapper;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.main.RemoteFilesArrayAdapter;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarButtonId;
import io.github.abdurazaaqmohammed.util.archive.ArchiveUtil;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;

import java.io.File;

/**
 * W-13 pass 2 (R16): bottom-bar entry dialogs and path navigation extracted
 * from MainActivity onCreate. Bodies byte-identical; instance access via
 * {@code main}.
 */
final class BottomBarEntryDialogsOps {
    private BottomBarEntryDialogsOps() {
    }

    static void bindPathEntryDialog(MainActivity main, View currentFolderView) {
            currentFolderView.setOnClickListener(v -> {
                File shown = main.lastPaneSelected == 1 ? main.pane1Folder : main.pane2Folder;
                if (shown instanceof RemoteFile || shown instanceof FTPFileWrapper) {
                    MpFeedback.show(main, main.getString(R.string.network_browse_hint), main.findViewById(R.id.bottomBar));
                    return;
                }
                AlertDialog.Builder builder = main.dialogUtil.getDialogBuilder();
                Context dialogCtx = builder.getContext();
                View textInputLayout = LayoutInflater.from(dialogCtx).inflate(R.layout.material_edittext, null);
                EditText input = textInputLayout.findViewById(R.id.m_et_edittext);
                // Wrap long paths across lines here without altering shared material_edittext.xml.
                input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                        | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                        | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
                input.setHorizontallyScrolling(false);
                input.setMinLines(1);
                input.setMaxLines(6);
                AlertDialog[] dialogRef = new AlertDialog[1];
                input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
                input.setOnEditorActionListener((tv, actionId, event) -> {
                    boolean done = actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE
                            || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                                    && event.getAction() == KeyEvent.ACTION_DOWN);
                    if (done && dialogRef[0] != null) {
                        Button okBtn = dialogRef[0].getButton(DialogInterface.BUTTON_POSITIVE);
                        if (okBtn != null) okBtn.performClick();
                        return true;
                    }
                    return false;
                });
                String currentPathText = UIHelper.fullTextOf((TextView) v);
                input.setText(currentPathText);
                LinearLayout container = new LinearLayout(dialogCtx);
                container.setOrientation(LinearLayout.VERTICAL);
                container.addView(textInputLayout);
                boolean inZip = main.getCurrentPane() != null
                        && main.getCurrentPane().getAdapter() instanceof MainFilesArrayAdapter a && a.isInZip;
                if (!inZip && currentPathText.startsWith("/")) {
                    android.widget.HorizontalScrollView hsv = new android.widget.HorizontalScrollView(dialogCtx);
                    hsv.setHorizontalScrollBarEnabled(false);
                    hsv.setClipToPadding(false);
                    int padH = io.github.codehasan.colorpicker.extensions.Extensions.dp2px(dialogCtx, 20);
                    int padTop = io.github.codehasan.colorpicker.extensions.Extensions.dp2px(dialogCtx, 6);
                    int padBottom = io.github.codehasan.colorpicker.extensions.Extensions.dp2px(dialogCtx, 10);
                    hsv.setPadding(padH, padTop, padH, padBottom);
                    java.util.List<io.github.abdurazaaqmohammed.ui.common.views.PathBreadcrumbBar.Segment> segments = new java.util.ArrayList<>();
                    String[] parts = currentPathText.split("/");
                    StringBuilder acc = new StringBuilder();
                    segments.add(new io.github.abdurazaaqmohammed.ui.common.views.PathBreadcrumbBar.Segment("/", "/"));
                    for (String part : parts) {
                        if (part.isEmpty()) continue;
                        acc.append('/').append(part);
                        segments.add(new io.github.abdurazaaqmohammed.ui.common.views.PathBreadcrumbBar.Segment(part, acc.toString()));
                    }
                    io.github.abdurazaaqmohammed.ui.common.views.PathBreadcrumbBar breadcrumbBar = new io.github.abdurazaaqmohammed.ui.common.views.PathBreadcrumbBar(dialogCtx);
                    breadcrumbBar.setSegments(segments, segments.size() - 1,
                            segment -> navigatePathBreadcrumb(main, segment.fullPath(), input, dialogRef));
                    hsv.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
                    hsv.addView(breadcrumbBar);
                    hsv.post(() -> hsv.fullScroll(View.FOCUS_RIGHT));
                    container.addView(hsv, 0);
                }
                AlertDialog ad = builder
                        .setTitle(R.string.path)
                        .setView(container)
                        .setNegativeButton(android.R.string.cancel, null)
                        .setNeutralButton(android.R.string.paste, null) // Note: Need to set it after otherwise the dialog auto close
                        .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                            File inputPath = new File(input.getText().toString().replace("\r", "").replace("\n", "").trim());
                            boolean canOpen = inputPath.exists() && inputPath.isDirectory() || (!inputPath.exists() && inputPath.mkdirs());
                            if (!canOpen) {
                                try {
                                    String abs = inputPath.getAbsolutePath();
                                    if (PrivilegeManager.Files.exists(main, abs) && PrivilegeManager.Files.isDirectory(main, abs)) {
                                        canOpen = true;
                                    }
                                } catch (Exception ignored) {
                                }
                            }
                            if (canOpen) {
                                boolean isPane1 = main.lastPaneSelected == 1;
                                main.loadFolderInPane(inputPath, isPane1);
                            } else {
                                MpFeedback.show(main, main.getString(R.string.navigate_create_failed, inputPath), main.findViewById(R.id.bottomBar));
                            }
                        }).create();
                dialogRef[0] = ad;
                KeyboardUtil.focusOnShow(ad, input, true);
                main.dialogUtil.styleAlertDialog(ad);
                Button pasteBtn = ad.getButton(DialogInterface.BUTTON_NEUTRAL);
                if (pasteBtn != null) {
                    pasteBtn.setOnClickListener(v2 -> {
                        int selectionStart = input.getSelectionStart();
                        int selectionEnd = input.getSelectionEnd();
                        if (selectionStart != selectionEnd) {
                            input.getText().delete(selectionStart, selectionEnd);
                        }
                        ClipboardManager cm = (ClipboardManager) main.getSystemService(Context.CLIPBOARD_SERVICE);
                        CharSequence text = cm == null ? null : cm.getText();
                        if (TextUtils.isEmpty(text)) MpFeedback.show(main, main.rss.getString(R.string.nothing_found_to_paste), main.findViewById(R.id.bottomBar));
                        else input.getText().insert(selectionStart, text);
                    });
                }
            });
    }

    static void bindAddButton(MainActivity main) {
            View addButton = main.findViewById(R.id.addButton);
            BottomBarLongPressHelper.bindBottomLongPress(main, addButton, BottomBarButtonId.ADD);
            if (addButton != null) addButton.setOnClickListener(v -> {
                if (main.getCurrentPane().getAdapter() instanceof FtpFilesArrayAdapter) {
                    MpFeedback.show(main, main.getString(R.string.network_ftp_create_unsupported), main.findViewById(R.id.bottomBar));
                    return;
                }
                if (main.multiSelect.isActive()) {
                    main.multiSelect.exitAll();
                    return;
                } else if(main.getCurrentPane().getAdapter() instanceof MainFilesArrayAdapter adapter && adapter.isInZip) {
                    adapter.setMultiSelectMode(true);
                    return;
                }
                View textInputLayout = LayoutInflater.from(main).inflate(R.layout.enter_name, null);
                EditText input = textInputLayout.findViewById(R.id.m_et_edittext);
                AlertDialog ad = main.dialogUtil.getDialogBuilder()
                        .setTitle(main.getString(R.string.create))
                        .setView(textInputLayout)
                        .setNegativeButton(main.rss.getString(R.string.folder), (dialog, which) -> {
                            boolean isPane1 = main.lastPaneSelected == 1;
                             File ogFolder = isPane1 ? main.pane1Folder : main.pane2Folder;
                             String rawInput = input.getText().toString().trim();
                             if (ogFolder instanceof RemoteFile remote) {
                                 main.network.create(remote, rawInput.isEmpty() ? "Folder" : rawInput, true, isPane1);
                                 return;
                             }
                             if (main.getCurrentPane().getAdapter() instanceof MainFilesArrayAdapter zipAdapter && zipAdapter.isInZip) {
                                 zipAdapter.getFileOperations().createArchiveEntry(
                                         rawInput.isEmpty() ? "Folder" : rawInput, true);
                                 return;
                             }
                             String name = main.resolveNewEntryName(ogFolder, rawInput, true);
                            boolean success;
                            if (SafFs.isSaf(ogFolder)) {
                                success = SafFs.createDirectory((SafFile) ogFolder, name);
                            } else {
                                main.createLocalEntry(ogFolder, name, true, isPane1);
                                return;
                            }
                            if (success) {
                                main.highlightAndFocusItem(isPane1, name);
                            }
                        })
                        .setNeutralButton(android.R.string.paste, null) // Note: Need to set it after otherwise the dialog auto close
                        .setPositiveButton(main.rss.getString(R.string.file), (dialog, which) -> {
                            boolean isPane1 = main.lastPaneSelected == 1;
                             File ogFolder = isPane1 ? main.pane1Folder : main.pane2Folder;
                             String rawInput = input.getText().toString().trim();
                             if (ogFolder instanceof RemoteFile remote) {
                                 main.network.create(remote, rawInput.isEmpty() ? "File" : rawInput, false, isPane1);
                                 return;
                             }
                             if (main.getCurrentPane().getAdapter() instanceof MainFilesArrayAdapter zipAdapter && zipAdapter.isInZip) {
                                 zipAdapter.getFileOperations().createArchiveEntry(
                                         rawInput.isEmpty() ? "File" : rawInput, false);
                                 return;
                             }
                             String name = main.resolveNewEntryName(ogFolder, rawInput, false);
                            boolean success;
                            if (SafFs.isSaf(ogFolder)) {
                                success = SafFs.createFile((SafFile) ogFolder, name, null);
                            } else {
                                main.createLocalEntry(ogFolder, name, false, isPane1);
                                return;
                            }
                            if (success) {
                                main.highlightAndFocusItem(isPane1, name);
                            }
                        }).create();
                KeyboardUtil.focusOnShow(ad, input, false);
                main.dialogUtil.styleAlertDialog(ad);
                Button pasteBtn = ad.getButton(AlertDialog.BUTTON_NEUTRAL);
                if (pasteBtn != null) {
                    pasteBtn.setOnClickListener(v2 -> {
                        ClipboardManager cm = (ClipboardManager) main.getSystemService(Context.CLIPBOARD_SERVICE);
                        CharSequence text = cm == null ? null : cm.getText();
                        if (TextUtils.isEmpty(text)) {
                            MpFeedback.show(main, main.rss.getString(R.string.nothing_found_to_paste), main.findViewById(R.id.bottomBar)); return;
                        }
                        int selectionStart = input.getSelectionStart();
                        int selectionEnd = input.getSelectionEnd();
                        if (selectionStart != selectionEnd) {
                            input.getText().delete(selectionStart, selectionEnd);
                            input.getText().insert(selectionStart, text);
                        } else if(selectionEnd == -1) { // Empty
                            input.setText(text);
                        }
                    });
                }
            });
    }

    static void bindSyncPaneButton(MainActivity main) {
            View syncPaneButton = main.findViewById(R.id.syncPaneButton);
            BottomBarLongPressHelper.bindBottomLongPress(main, syncPaneButton, BottomBarButtonId.SYNC);
            if (syncPaneButton != null) syncPaneButton.setOnClickListener(v -> {
                RecyclerView.Adapter a = main.getCurrentPane().getAdapter();
                final boolean destPane1 = main.lastPaneSelected != 1;
                if (a instanceof RemoteFilesArrayAdapter remote) {
                    main.loadFolderInPane(remote.folder, destPane1, true);
                    return;
                }
                if (a instanceof MainFilesArrayAdapter mainFilesArrayAdapter) {
                    boolean srcPane1 = main.lastPaneSelected == 1;
                    int[] saved = main.paneStateOps.capturePaneScroll(srcPane1);
                    boolean wasZip = mainFilesArrayAdapter.isInZip;
                    File srcZip = srcPane1 ? main.pane1Folder : main.pane2Folder;
                    File target = wasZip && srcZip != null ? srcZip.getParentFile() : srcZip;
                    String archiveName = wasZip && srcZip != null ? srcZip.getName() : null;
                    if (wasZip && srcZip != null && main.isStagedArchive(srcZip)) {
                        File outer = main.compareOps.outermostArchive(srcZip);
                        if (outer != null && outer.getParentFile() != null) {
                            target = outer.getParentFile();
                            archiveName = outer.getName();
                        }
                    }
                    if (target == null) target = srcZip;
                    final File finalTarget = target;
                    if (finalTarget == null) return;
                    final String finalArchiveName = archiveName;
                    final File destZip = ArchiveUtil.isSupportedArchive(finalTarget.getName()) && !finalTarget.isDirectory()
                            ? finalTarget : null;
                    ArchiveExitGuardOps.guardPaneArchiveExit(main, destPane1, destZip, () -> main.loadFolderInPaneAsyncUnchecked(finalTarget, destPane1, true, () -> {
                        main.restorePaneScroll(destPane1, saved);
                        if (finalArchiveName != null) main.flashPaneItem(destPane1, finalArchiveName);
                    }));
                }
            });
    }

    static void bindMoreOptionsMenu(MainActivity main) {
            View moreOptionsMenu = main.findViewById(R.id.moreOptionsMenu);
            moreOptionsMenu.setOnLongClickListener(v -> BottomBarLongPressHelper.showMsgOnLongPress(main, v));
            moreOptionsMenu.setOnClickListener(v -> main.toggleRightMenuDrawer());
    }

    static void bindUpButton(MainActivity main) {
            View upButton = main.findViewById(R.id.upButton);
            BottomBarLongPressHelper.bindBottomLongPress(main, upButton, BottomBarButtonId.UP);
            if (upButton != null) upButton.setOnClickListener(v -> {
                boolean isPane1 = main.lastPaneSelected == 1;
                RecyclerView.Adapter a = main.getCurrentPane().getAdapter();
                if ((a instanceof MainFilesArrayAdapter adapter)) {
                    adapter.goUp();
                } else if (a instanceof RemoteFilesArrayAdapter remote) {
                    remote.goUp();
                } else {
                    main.ftp.ftpParent(isPane1);
                }
            });
    }

    static void navigatePathBreadcrumb(MainActivity main, String fullPath, EditText input, AlertDialog[] dialogRef) {
        File target = new File(fullPath);
        boolean accessible = target.exists() && target.isDirectory();
        if (!accessible) {
            try {
                accessible = PrivilegeManager.Files.exists(main, fullPath)
                        && PrivilegeManager.Files.isDirectory(main, fullPath);
            } catch (Exception ignored) {
            }
        }
        if (!accessible) {
            input.setText(fullPath);
            input.setSelection(fullPath.length());
            return;
        }
        boolean isPane1 = main.lastPaneSelected == 1;
        if (dialogRef[0] != null) dialogRef[0].dismiss();
        main.loadFolderInPane(target, isPane1);
    }
}

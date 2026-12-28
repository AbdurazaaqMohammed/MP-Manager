package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.ui.common.util.FileIconSpec;
import io.github.abdurazaaqmohammed.ui.files.ChecksumDialogs;
import io.github.abdurazaaqmohammed.feature.system.SystemImageEngine;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.DeadManWarningDialog;
import io.github.abdurazaaqmohammed.privilege.api.DeadManProtectionManager;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.settings.main.UiPrefsPort;

import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.media.MediaScannerConnection;
import android.os.Build;
import android.text.InputType;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.EditText;

import androidx.appcompat.app.AlertDialog;
import androidx.exifinterface.media.ExifInterface;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import io.github.abdurazaaqmohammed.privilege.internal.ShizukuFile;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import org.apache.commons.io.FilenameUtils;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.apk.PermissionsEditorHelper;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.files.DirSizeStore;
import io.github.abdurazaaqmohammed.feature.files.network.RemoteFile;
import io.github.abdurazaaqmohammed.feature.ftp.FTPFileWrapper;
import io.github.abdurazaaqmohammed.util.io.CopyUtil;
import io.github.abdurazaaqmohammed.util.text.FileSize;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.PathGuards;
import io.github.abdurazaaqmohammed.util.io.RenameUtil;
import io.github.abdurazaaqmohammed.util.text.MimeUtil;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.util.io.DirectoryStats;
import io.github.abdurazaaqmohammed.util.io.FileTreeStats;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

public class FilePropertiesDialog {
    /** Folder-size cache through the domain port. */
    private static DirSizeStore store() {
        return ServiceLocator.get().dirSizeStore();
    }


    private final MainActivity context;
    private final DialogUtil dialogUtil;
    private final ChecksumDialogs checksumDialogs;

    public FilePropertiesDialog(MainActivity context, DialogUtil dialogUtil, ChecksumDialogs checksumDialogs) {
        this.context = context;
        this.dialogUtil = dialogUtil;
        this.checksumDialogs = checksumDialogs;
    }

    private void feedback(CharSequence message) {
        if (context == null || context.isFinishing() || context.isDestroyed()) return;
        MpFeedback.show(context, message, context.findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(context.getString(resId));
    }

    public void show(boolean multi, Object[] values, Set<Integer> selectedPositions,
                     boolean isInZip, File file, ZipEntryInfo entry, String fileName, String displayName) {
        View propView = LayoutInflater.from(context).inflate(R.layout.dialog_properties, null);
        TextView propTitle = propView.findViewById(R.id.propertyTitle);
        TextView propSubtitle = propView.findViewById(R.id.propertySubtitle);
        ImageView propIcon = propView.findViewById(R.id.propertyIcon);
        LinearLayout propRows = propView.findViewById(R.id.propertyRows);

        propTitle.setText(displayName);
        propTitle.setOnLongClickListener(v -> {
            String pathToCopy;
            if (isInZip) {
                pathToCopy = (entry != null && entry.getFullPath() != null) ? entry.getFullPath() : fileName;
            } else if (file != null) {
                pathToCopy = SafFile.displayPathOf(file);
            } else {
                pathToCopy = displayName;
            }
            CopyUtil.copyToClipboard(context, pathToCopy);
            return true;
        });

        boolean isFolder = isInZip ? entry.isDirectory() : file.isDirectory();
        String typeStr = multi ? context.getString(R.string.items, selectedPositions.size())
                : (isFolder ? context.getString(R.string.folder) : context.getString(R.string.file));
        propSubtitle.setText(typeStr);

        String ext = '.' + FilenameUtils.getExtension(fileName).toLowerCase();
        boolean isImage = !isInZip && !multi && file != null && file.isFile() && FileUtils.matchExt(ext, FileUtils.IMAGE_EXTS);
        propIcon.setColorFilter(null);
        propIcon.setImageDrawable(FileIconSpec.forPath(fileName, isFolder, context.theme).drawable(context));
        propIcon.setBackground(null);
        propIcon.setPadding(0, 0, 0, 0);

        final TextView[] nameHolder = new TextView[1];
        final AlertDialog[] selfDialog = new AlertDialog[1];
        if (!isInZip && !multi) {
            nameHolder[0] = addPropertyRow(propRows, context.getString(R.string.name), displayName,
                    R.drawable.baseline_drive_file_rename_outline_24,
                    v -> showRenameFromProperties(file, fileName, nameHolder[0], propTitle, selfDialog));
        } else {
            nameHolder[0] = addPropertyRow(propRows, context.getString(R.string.name), displayName);
        }
        if (!isInZip && file.getParentFile() != null) {
            String parentPath = SafFile.displayPathOf(file.getParentFile());
            if (!parentPath.endsWith("/")) parentPath += "/";
            addPropertyRow(propRows, context.getString(R.string.parent), parentPath);
        }
        final LinearLayout symSlot = new LinearLayout(context);
        symSlot.setOrientation(LinearLayout.VERTICAL);
        symSlot.setVisibility(View.GONE);
        propRows.addView(symSlot);

        long size = 0;
        if (multi) {
            if (values != null && selectedPositions != null) {
                for (int p : selectedPositions) {
                    if (p < 0 || p >= values.length) continue;
                    Object o = values[p];
                    if (o instanceof File f) {
                        Long cached = store().peek(f);
                        size += (cached != null) ? cached : f.length();
                    } else if (o instanceof ZipEntryInfo) {
                        size += ((ZipEntryInfo) o).getSize();
                    }
                }
            }
        } else {
            if (isInZip) {
                size = entry.getSize();
            } else if (file != null) {
                Long cached = store().peek(file);
                size = (cached != null) ? cached : (file.isDirectory() ? -1 : file.length());
            }
        }
        String initialSizeText = size >= 0 ? FileSize.getHumanReadableFileSize(size) : (context.getString(R.string.calculating) + "…");
        TextView sizeValue = addPropertyRow(propRows, context.getString(R.string.size), initialSizeText);
        boolean showCounts = (isFolder && !multi) || (multi && !isInZip);
        TextView fileCount = showCounts ? addPropertyRow(propRows,
                context.getString(R.string.property_file_count), context.getString(R.string.calculating) + "…") : null;
        TextView folderCount = showCounts ? addPropertyRow(propRows,
                context.getString(R.string.property_folder_count), context.getString(R.string.calculating) + "…") : null;
        TransferControl statsControl = new TransferControl();

        final List<File> selectedFilesList = new ArrayList<>();
        if (!isInZip) {
            if (multi) {
                if (values != null && selectedPositions != null) {
                    for (int p : selectedPositions) {
                        if (p >= 0 && p < values.length && values[p] instanceof File f) {
                            selectedFilesList.add(f);
                        }
                    }
                }
            } else if (file != null) {
                selectedFilesList.add(file);
            }
        }
        boolean hasAnyImages = false;
        if (!isInZip) {
            for (File sf : selectedFilesList) {
                if (sf.isFile() && FileUtils.matchExt('.' + FilenameUtils.getExtension(sf.getName()).toLowerCase(), FileUtils.IMAGE_EXTS)) {
                    hasAnyImages = true;
                    break;
                }
            }
        }

        if (!isInZip && !selectedFilesList.isEmpty()) {
            final TextView[] modifiedHolder = new TextView[1];
            long displayMtime = file != null ? file.lastModified() : selectedFilesList.get(0).lastModified();
            final TextView modifiedView = addPropertyRow(propRows, context.getString(R.string.modified),
                    uiPrefs().formatDate(displayMtime),
                    R.drawable.edit_24px,
                    v -> showEditLastModifiedDialog(selectedFilesList, modifiedHolder[0]));
            if (displayMtime > 0) modifiedView.setTag(formatFullTimestamp(displayMtime));
            modifiedHolder[0] = modifiedView;
            if (displayMtime <= 0 && !multi && file != null) {
                AppExecutors.io().execute(() -> {
                    long m = 0;
                    try {
                        m = PrivilegeManager.Files.getMtime(context, file.getAbsolutePath());
                    } catch (Exception ignored) {
                    }
                    if (m <= 0 && isImage) {
                        try {
                            String path = resolveAccessiblePath(file.getAbsolutePath());
                            ExifInterface exif = new ExifInterface(path);
                            String dt = exif.getAttribute(ExifInterface.TAG_DATETIME);
                            m = parseExifDate(dt);
                        } catch (Exception ignored) {}
                    }
                    if (m <= 0) return;
                    long finalM = m;
                    context.handler.post(() -> {
                        try {
                            modifiedView.setText(uiPrefs().formatDate(finalM));
                            modifiedView.setTag(formatFullTimestamp(finalM));
                        } catch (Exception ignored) {
                        }
                    });
                });
            }

            if (hasAnyImages) {
                final TextView[] dateTakenHolder = new TextView[1];
                File sampleImg = null;
                for (File sf : selectedFilesList) {
                    if (sf.isFile() && FileUtils.matchExt('.' + FilenameUtils.getExtension(sf.getName()).toLowerCase(), FileUtils.IMAGE_EXTS)) {
                        sampleImg = sf;
                        break;
                    }
                }
                final TextView dateTakenView = addPropertyRow(propRows, context.getString(R.string.date_taken),
                        "—",
                        R.drawable.edit_24px,
                        v -> showEditDateTakenDialog(selectedFilesList, dateTakenHolder[0]));
                dateTakenHolder[0] = dateTakenView;
                if (sampleImg != null) {
                    final File finalSampleImg = sampleImg;
                    AppExecutors.io().execute(() -> {
                        if (statsControl.isCancelled()) return;
                        String dtDisplay = null;
                        String fullDt = null;
                        try {
                            String samplePath = resolveAccessiblePath(finalSampleImg.getAbsolutePath());
                            ExifInterface exif = new ExifInterface(samplePath);
                            String dtOriginal = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL);
                            if (!TextUtils.isEmpty(dtOriginal)) {
                                long millis = parseExifDate(dtOriginal);
                                if (millis > 0) {
                                    dtDisplay = uiPrefs().formatDate(millis);
                                    fullDt = formatFullTimestamp(millis);
                                } else {
                                    dtDisplay = dtOriginal;
                                    fullDt = dtOriginal;
                                }
                            }
                        } catch (Exception ignored) {}
                        if (dtDisplay == null) return;
                        final String finalDisplay = dtDisplay;
                        final String finalFull = fullDt;
                        AppExecutors.runOnUiIfAlive(context, () -> {
                            if (statsControl.isCancelled()) return;
                            dateTakenView.setText(finalDisplay);
                            if (finalFull != null) dateTakenView.setTag(finalFull);
                        });
                    });
                }
            }

            boolean hasDirectories = false;
            if (multi) {
                for (File f : selectedFilesList) {
                    if (f.isDirectory()) {
                        hasDirectories = true;
                        break;
                    }
                }
            } else if (file != null && file.isDirectory()) {
                hasDirectories = true;
            }

            if (hasDirectories) {
                AppExecutors.io().execute(() -> {
                    try {
                        DirectoryStats total = new DirectoryStats(0, 0, 0, 0, 0);
                        for (File f : selectedFilesList) {
                            DirectoryStats stats = FileTreeStats.read(context, f, statsControl, 120_000);
                            // Folder properties describe contents, not the selected root itself.
                            if (f.isDirectory() && stats.folders() > 0) stats = new DirectoryStats(stats.files(),
                                    stats.folders() - 1, stats.bytes(), stats.hidden(), stats.errors());
                            total = total.plus(stats);
                        }
                        DirectoryStats result = total;
                        if (!multi && file != null && result.complete()) {
                            store().record(file, result.bytes());
                            store().scheduleSave();
                        }
                        context.handler.post(() -> {
                            if (statsControl.isCancelled()) return;
                            String partial = result.complete() ? "" : context.getString(R.string.property_partial);
                            sizeValue.setText(FileSize.getHumanReadableFileSize(result.bytes()) + partial);
                            fileCount.setText(NumberFormat.getIntegerInstance().format(result.files()) + partial);
                            folderCount.setText(NumberFormat.getIntegerInstance().format(result.folders()) + partial);
                        });
                    } catch (TransferCancelledException ignored) {
                    }
                });
            } else if (multi && fileCount != null) {
                fileCount.setText(NumberFormat.getIntegerInstance().format(selectedFilesList.size()));
                folderCount.setText("0");
            }
        } else if (isInZip && !multi && entry.isDirectory()) {
            AppExecutors.io().execute(() -> {
                try {
                    String prefix = entry.getFullPath();
                    if (!prefix.endsWith("/")) prefix += "/";
                    long bytes = 0, files = 0;
                    Set<String> folders = new HashSet<>();
                    for (var child : ArchiveBrowseUtil.listEntries(entry.getZipFile())) {
                        statsControl.checkpoint();
                        String path = child.path();
                        if (!path.startsWith(prefix) || path.equals(prefix)) continue;
                        if (!child.isDirectory()) { files++; bytes += child.size(); }
                        for (int slash = path.indexOf('/', prefix.length()); slash >= 0; slash = path.indexOf('/', slash + 1))
                            folders.add(path.substring(0, slash));
                    }
                    final long finalBytes = bytes, finalFiles = files;
                    context.handler.post(() -> {
                        if (statsControl.isCancelled()) return;
                        sizeValue.setText(FileSize.getHumanReadableFileSize(finalBytes));
                        fileCount.setText(NumberFormat.getIntegerInstance().format(finalFiles));
                        folderCount.setText(NumberFormat.getIntegerInstance().format(folders.size()));
                    });
                } catch (Exception ignored) {}
            });
        } else if (isInZip && !multi && !entry.isDirectory()) {
            long modTime = entry.getLastModified();
            if (modTime > 0) {
                addPropertyRow(propRows, context.getString(R.string.modified),
                        uiPrefs().formatDate(modTime));
            }
        }

        final boolean rootFileOpsEnabled = !isInZip && !multi
                && PrivilegeManager.Root.isRootFileOpsEnabled(context);
        final boolean[] canEditPerms = { rootFileOpsEnabled && PrivilegeManager.Root.isRootAvailableCached(context) };

        if (!isInZip && !multi && file != null) {
            final TextView[] permViewHolder = new TextView[1];
            View.OnClickListener openPermsAction = v -> {
                if (canEditPerms[0]) {
                    showPermissionsDialog(file, permViewHolder[0]);
                } else {
                    feedback(R.string.storage_root_needed);
                }
            };

            TextView permView = addPropertyRow(propRows, context.getString(R.string.permissions), "…",
                    R.drawable.edit_24px, openPermsAction);
            permViewHolder[0] = permView;
            permView.setTypeface(Typeface.MONOSPACE);

            final TextView[] ownerViewHolder = new TextView[1];
            View.OnClickListener openOwnerAction = v -> {
                if (canEditPerms[0]) {
                    showOwnerDialog(file, ownerViewHolder[0]);
                } else {
                    feedback(R.string.storage_root_needed);
                }
            };
            TextView ownerView = addPropertyRow(propRows, context.getString(R.string.owner), "…",
                    R.drawable.edit_24px, openOwnerAction);
            ownerViewHolder[0] = ownerView;
            ownerView.setTypeface(Typeface.MONOSPACE);

            final int thumbSizePx = dp(48);
            AppExecutors.io().execute(() -> {
                if (statsControl.isCancelled()) return;
                if (isImage) {
                    try {
                        BitmapFactory.Options opts = new BitmapFactory.Options();
                        opts.inJustDecodeBounds = true;
                        BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
                        int sample = 1;
                        while (opts.outWidth / (sample * 2) >= thumbSizePx && opts.outHeight / (sample * 2) >= thumbSizePx) {
                            sample *= 2;
                        }
                        opts.inJustDecodeBounds = false;
                        opts.inSampleSize = sample;
                        Bitmap raw = BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
                        if (raw != null) {
                            Bitmap thumb = Bitmap.createScaledBitmap(raw, thumbSizePx, thumbSizePx, true);
                            if (thumb != raw) raw.recycle();
                            AppExecutors.runOnUiIfAlive(context, () -> {
                                if (statsControl.isCancelled()) return;
                                propIcon.setImageBitmap(thumb);
                                propIcon.setColorFilter(null);
                                GradientDrawable iconBg = new GradientDrawable();
                                iconBg.setShape(GradientDrawable.OVAL);
                                iconBg.setColor(MaterialColors.getColor(context, com.google.android.material.R.attr.colorPrimaryContainer, Color.GRAY));
                                propIcon.setBackground(iconBg);
                                int iconPad = dp(10);
                                propIcon.setPadding(iconPad, iconPad, iconPad, iconPad);
                            });
                        }
                    } catch (Exception ignored) {}
                }

                String symTarget = getSymlinkTarget(file);
                if (symTarget != null && !statsControl.isCancelled()) {
                    AppExecutors.runOnUiIfAlive(context, () -> {
                        if (statsControl.isCancelled()) return;
                        symSlot.removeAllViews();
                        symSlot.setVisibility(View.VISIBLE);
                        final TextView[] symHolder = new TextView[1];
                        symHolder[0] = addPropertyRow(symSlot, "Symlink", symTarget,
                                R.drawable.edit_24px,
                                v -> {
                                    if (selfDialog[0] != null) {
                                        try { selfDialog[0].dismiss(); } catch (Exception ignored) {}
                                    }
                                    navigateToSymlinkTarget(symTarget, file);
                                },
                                v -> showEditSymlinkDialog(file, symHolder[0]));
                    });
                }

                boolean rootReady = rootFileOpsEnabled && PrivilegeManager.Root.isRootAvailable(context);
                canEditPerms[0] = rootReady;

                String symbolic = null;
                String numeric = null;
                String ownerStr = null;
                if (rootReady) {
                    numeric = PrivilegeManager.Root.getPermissions(context, file.getAbsolutePath());
                    ownerStr = PrivilegeManager.Root.getOwner(context, file.getAbsolutePath());
                }
                if (numeric == null || numeric.isEmpty()) {
                    try {
                        BufferedReader reader = new BufferedReader(new InputStreamReader(
                                Runtime.getRuntime().exec(new String[]{"stat", "-c", "%a", file.getAbsolutePath()}).getInputStream()));
                        numeric = reader.readLine();
                        if (numeric != null) numeric = numeric.trim();
                    } catch (Exception ignored) {}
                }
                if (ownerStr == null || ownerStr.isEmpty()) {
                    try {
                        BufferedReader reader = new BufferedReader(new InputStreamReader(
                                Runtime.getRuntime().exec(new String[]{"stat", "-c", "%U:%G", file.getAbsolutePath()}).getInputStream()));
                        ownerStr = reader.readLine();
                        if (ownerStr != null) ownerStr = ownerStr.trim();
                    } catch (Exception ignored) {}
                }
                if (numeric != null && (numeric.length() == 3 || numeric.length() == 4)) {
                    symbolic = PermissionsEditorHelper.numericToSymbolic(numeric);
                }
                final String permText = (symbolic != null && numeric != null) ? (symbolic + " (" + numeric + ")") : "—";
                final String finalOwner = (ownerStr != null && !ownerStr.isEmpty()) ? ownerStr : "—";
                context.handler.post(() -> {
                    permView.setText(permText);
                    ownerView.setText(finalOwner);
                });

                SystemImageEngine.ImageIdentity identity =
                        SystemImageEngine.identifyImage(file);
                if (identity != null && !"unknown".equals(identity.typeKey)) {
                    context.handler.post(() -> {
                        boolean isAr = Locale.getDefault().getLanguage().startsWith("ar");
                        addPropertyRow(propRows, context.getString(R.string.property_image_type), identity.getDisplayName(isAr));
                    });
                }
            });
        }

        var dialogBuilder = dialogUtil.getDialogBuilder()
                .setTitle(context.getString(R.string.properties))
                .setView(wrapInScroll(propView))
                .setPositiveButton(R.string.close, null);

        if (!isInZip && !multi && file != null && file.isFile()) {
            dialogBuilder.setNeutralButton(R.string.mime, null);
        }

        selfDialog[0] = dialogBuilder.create();
        selfDialog[0].setOnDismissListener(d -> statsControl.cancel());
        if (!isInZip && !multi && file != null && file.isFile()) {
            selfDialog[0].setOnShowListener(di -> {
                Button neutral = selfDialog[0].getButton(AlertDialog.BUTTON_NEUTRAL);
                if (neutral != null) {
                    neutral.setOnClickListener(v -> showMimeDialog(file));
                }
            });
        }
        dialogUtil.styleAlertDialog(selfDialog[0]);
    }

    private void showOwnerDialog(File file, TextView ownerView) {
        AppExecutors.io().execute(() -> {
            String currentOwner = PrivilegeManager.Root.getOwner(context, file.getAbsolutePath());
            if (currentOwner == null || currentOwner.isEmpty()) currentOwner = "root:root";
            File parent = file.getParentFile();
            LinkedHashSet<String> candidateOwners = new LinkedHashSet<>();
            candidateOwners.add(currentOwner);

            if (parent != null) {
                try {
                    // Query available owners/groups in this directory using stat
                    ShellSession.ShellResult result = PrivilegeManager.Root.executeFs(context,
                            "stat -c '%U:%G' " + ShellQuote.escapeShellArg(parent.getAbsolutePath()) + "/* 2>/dev/null | sort -u | head -n 30", 30);
                    if (result.isSuccess() && result.output() != null) {
                        for (String line : result.output().split("\\r?\\n")) {
                            line = line.trim();
                            if (!line.isEmpty() && line.contains(":")) candidateOwners.add(line);
                        }
                    }
                } catch (Exception ignored) {}
            }
            // Standard common Android owners
            candidateOwners.add("root:root");
            candidateOwners.add("media_rw:media_rw");
            candidateOwners.add("system:system");
            candidateOwners.add("shell:shell");

            final List<String> ownerList = new ArrayList<>(candidateOwners);
            final String finalCurrent = currentOwner;
            int selectedIdx = ownerList.indexOf(currentOwner);
            if (selectedIdx == -1) selectedIdx = 0;
            final int initialSelected = selectedIdx;
            final int[] checkedItem = new int[]{initialSelected};

            context.handler.post(() -> {
                AlertDialog ownerDialog = BaseDialog.builder(context)
                        .setTitle(context.getString(R.string.owner))
                        .setSingleChoiceItems(ownerList.toArray(new String[0]), initialSelected, (d, which) -> checkedItem[0] = which)
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                            if (checkedItem[0] >= 0 && checkedItem[0] < ownerList.size()) {
                                String selectedOwner = ownerList.get(checkedItem[0]);
                                DeadManWarningDialog.confirmFileOp(context,
                                        DeadManProtectionManager.OperationType.PERMISSIONS_OR_OWNER,
                                        file.getAbsolutePath(), true,
                                        () -> AppExecutors.io().execute(() -> {
                                            try {
                                                PrivilegeManager.Root.executeFs(context,
                                                        "chown " + selectedOwner + " " + ShellQuote.escapeShellArg(file.getAbsolutePath()), 30);
                                                PrivilegeManager.Root.invalidateListCache(context);
                                                context.handler.post(() -> {
                                                    if (ownerView != null) ownerView.setText(selectedOwner);
                                                    feedback(R.string.owner_updated);
                                                });
                                            } catch (Exception e) {
                                                context.handler.post(() -> new ErrorUtil(context).showError(e));
                                            }
                                        }));
                            }
                        })
                        .create();
                dialogUtil.styleAlertDialog(ownerDialog);
            });
        });
    }

    private void showPermissionsDialog(File file, TextView permView) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        PermissionsEditorHelper editor = new PermissionsEditorHelper(dialogContext);
        View editorView = editor.createPermissionsEditor("0000");
        View scroll = KeyboardUtil.boundedScroll(dialogContext, editorView);

        AppExecutors.io().execute(() -> {
            String perms = PrivilegeManager.Root.getPermissions(context, file.getAbsolutePath());
            context.handler.post(() -> {
                if (perms != null && !perms.isEmpty()) {
                    editor.applyNumericPerms(perms);
                }
            });
        });

        AlertDialog permDialog = builder
                .setTitle(context.getString(R.string.permissions))
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    if (!editor.isReady()) return;
                    String permsStr = String.valueOf(editor.getNumericValue());
                    DeadManWarningDialog.confirmFileOp(context,
                            DeadManProtectionManager.OperationType.PERMISSIONS_OR_OWNER,
                            file.getAbsolutePath(), true,
                            () -> AppExecutors.io().execute(() -> {
                                try {
                                    PrivilegeManager.Root.chmodFs(context, file.getAbsolutePath(), permsStr);
                                    PrivilegeManager.Root.invalidateListCache(context);
                                    String updatedSymbolic = PermissionsEditorHelper.numericToSymbolic(permsStr);
                                    final String newDisplay = updatedSymbolic + " (" + permsStr + ")";
                                    context.handler.post(() -> {
                                        if (permView != null) permView.setText(newDisplay);
                                        feedback(R.string.permissions_updated);
                                    });
                                } catch (Exception e) {
                                    context.handler.post(() -> new ErrorUtil(context).showError(e));
                                }
                            }));
                })
                .create();
        KeyboardUtil.resizeForIme(permDialog);
        dialogUtil.styleAlertDialog(permDialog);
    }

    private void showMimeDialog(File file) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        layout.setPadding(pad, dp(12), pad, dp(12));

        addPropertyRow(dialogContext, layout, context.getString(R.string.reported_mime), MimeUtil.getReportedMimeType(context, file));
        TextView realMimeView = addPropertyRow(dialogContext, layout, context.getString(R.string.real_mime), "…");

        AppExecutors.io().execute(() -> {
            String realMime = MimeUtil.getRealMimeType(file);
            context.handler.post(() -> realMimeView.setText(realMime != null ? realMime : "—"));
        });

        ScrollView scroll = new ScrollView(dialogContext);
        scroll.addView(layout);
        AlertDialog mimeDialog = builder
                .setTitle(context.getString(R.string.mime))
                .setView(scroll)
                .setPositiveButton(R.string.close, null)
                .create();
        dialogUtil.styleAlertDialog(mimeDialog);
    }

    private void showEditLastModifiedDialog(List<File> files, TextView modifiedView) {
        if (files == null || files.isEmpty()) return;
        File firstFile = files.get(0);
        long currentMtime = lastKnownMtime(firstFile);
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        String initialText = sdf.format(new Date(currentMtime));

        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        TextInputLayout box = MpFields.outlinedText(dialogContext,
                context.getString(R.string.modified), null, false);
        EditText input = box.getEditText();
        input.setInputType(InputType.TYPE_CLASS_DATETIME);
        input.setText(initialText);
        input.setSingleLine(true);
        box.setEndIconMode(TextInputLayout.END_ICON_CUSTOM);
        box.setEndIconDrawable(R.drawable.ic_calendar_today_24);
        box.setEndIconContentDescription(R.string.mtime_option_picker);

        box.setEndIconOnClickListener(v -> {
            long baseTime = parseDateTimeInput(input.getText() != null ? input.getText().toString().trim() : "");
            if (baseTime <= 0) baseTime = currentMtime;
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(baseTime);
            int year = cal.get(Calendar.YEAR);
            int month = cal.get(Calendar.MONTH);
            int day = cal.get(Calendar.DAY_OF_MONTH);
            int hour = cal.get(Calendar.HOUR_OF_DAY);
            int minute = cal.get(Calendar.MINUTE);

            new DatePickerDialog(dialogContext, (datePicker, y, m, d) -> new TimePickerDialog(dialogContext, (timePicker, h, min) -> {
                Calendar res = Calendar.getInstance();
                res.set(y, m, d, h, min, 0);
                input.setText(sdf.format(new Date(res.getTimeInMillis())));
            }, hour, minute, true).show(), year, month, day).show();
        });

        int pad = dp(16);
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, dp(8), pad, dp(8));
        container.addView(box);

        AlertDialog dialog = builder
                .setTitle(context.getString(R.string.mtime_edit_title))
                .setView(container)
                .setNeutralButton(R.string.current_time, (d, w) -> {
                    long now = System.currentTimeMillis();
                    applyMtime(files, modifiedView, now);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String text = input.getText() != null ? input.getText().toString().trim() : "";
                    long parsed = parseDateTimeInput(text);
                    if (parsed > 0) {
                        applyMtime(files, modifiedView, parsed);
                    } else {
                        feedback(context.getString(R.string.mtime_failed));
                    }
                })
                .create();
        KeyboardUtil.focusOnShow(dialog, input, true);
        dialogUtil.styleAlertDialog(dialog);
    }

    private static long parseDateTimeInput(String str) {
        if (TextUtils.isEmpty(str)) return -1;
        String[] patterns = {
                "yyyy-MM-dd HH:mm:ss",
                "yyyy-MM-dd HH:mm",
                "yyyy:MM:dd HH:mm:ss",
                "yyyy/MM/dd HH:mm:ss",
                "yyyy-MM-dd"
        };
        for (String pattern : patterns) {
            try {
                SimpleDateFormat sdf = new SimpleDateFormat(pattern, Locale.US);
                sdf.setLenient(false);
                Date date = sdf.parse(str);
                if (date != null) return date.getTime();
            } catch (Exception ignored) {}
        }
        try {
            long millis = Long.parseLong(str);
            if (millis > 0) return millis;
        } catch (Exception ignored) {}
        return -1;
    }

    private long lastKnownMtime(File file) {
        try {
            long m = file.lastModified();
            if (m > 0) return m;
            if (PrivilegeManager.Files.fileOpsOn(context)) {
                long em = PrivilegeManager.Files.getMtime(context, file.getAbsolutePath());
                if (em > 0) return em;
            }
        } catch (Exception ignored) {
        }
        return System.currentTimeMillis();
    }

    private void applyMtime(List<File> files, TextView modifiedView, long newTime) {
        AppExecutors.io().execute(() -> {
            int successCount = 0;
            int failedCount = 0;
            for (File file : files) {
                if (FileUtils.matchExt('.' + FilenameUtils.getExtension(file.getName()).toLowerCase(), FileUtils.IMAGE_EXTS)) {
                    try {
                        ExifInterface exif = new ExifInterface(file.getAbsolutePath());
                        exif.setAttribute(ExifInterface.TAG_DATETIME, formatExifDate(newTime));
                        exif.saveAttributes();
                    } catch (Exception ignored) {
                        failedCount++;
                    }
                }
                try {
                    if (PrivilegeManager.Files.touchMtime(context, file.getAbsolutePath(), newTime)) {
                        successCount++;
                    } else {
                        failedCount++;
                    }
                } catch (Exception ignored) {
                    failedCount++;
                }
                scanMediaFile(context, file.getAbsolutePath());
            }
            int finalSuccess = successCount;
            int finalFailed = failedCount;
            context.handler.post(() -> {
                if (finalSuccess > 0) {
                    modifiedView.setText(uiPrefs().formatDate(newTime));
                    String msg = finalFailed > 0
                            ? context.getString(R.string.mtime_updated) + " (" + finalSuccess + "/" + (finalSuccess + finalFailed) + ")"
                            : context.getString(R.string.mtime_updated);
                    feedback(msg);
                } else {
                    feedback(context.getString(R.string.mtime_failed));
                }
            });
        });
    }

    private void showEditDateTakenDialog(List<File> files, TextView dateTakenView) {
        if (files == null || files.isEmpty()) return;
        long current = -1;
        for (File f : files) {
            if (f.isFile() && FileUtils.matchExt('.' + FilenameUtils.getExtension(f.getName()).toLowerCase(), FileUtils.IMAGE_EXTS)) {
                try {
                    ExifInterface exif = new ExifInterface(f.getAbsolutePath());
                    String dt = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL);
                    current = parseExifDate(dt);
                    if (current > 0) break;
                } catch (Exception ignored) {}
            }
        }
        if (current <= 0) current = System.currentTimeMillis();

        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        String initialText = sdf.format(new Date(current));

        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        TextInputLayout box = MpFields.outlinedText(dialogContext,
                context.getString(R.string.date_taken), null, false);
        EditText input = box.getEditText();
        input.setInputType(InputType.TYPE_CLASS_DATETIME);
        input.setText(initialText);
        input.setSingleLine(true);
        box.setEndIconMode(TextInputLayout.END_ICON_CUSTOM);
        box.setEndIconDrawable(R.drawable.ic_calendar_today_24);
        box.setEndIconContentDescription(R.string.mtime_option_picker);

        long finalCurrent = current;
        box.setEndIconOnClickListener(v -> {
            long baseTime = parseDateTimeInput(input.getText() != null ? input.getText().toString().trim() : "");
            if (baseTime <= 0) baseTime = finalCurrent;
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(baseTime);
            int year = cal.get(Calendar.YEAR);
            int month = cal.get(Calendar.MONTH);
            int day = cal.get(Calendar.DAY_OF_MONTH);
            int hour = cal.get(Calendar.HOUR_OF_DAY);
            int minute = cal.get(Calendar.MINUTE);

            new DatePickerDialog(dialogContext, (datePicker, y, m, d) -> new TimePickerDialog(dialogContext, (timePicker, h, min) -> {
                Calendar res = Calendar.getInstance();
                res.set(y, m, d, h, min, 0);
                input.setText(sdf.format(new Date(res.getTimeInMillis())));
            }, hour, minute, true).show(), year, month, day).show();
        });

        int pad = dp(16);
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, dp(8), pad, dp(8));
        container.addView(box);

        AlertDialog dialog = builder
                .setTitle(context.getString(R.string.date_taken))
                .setView(container)
                .setNeutralButton(R.string.current_time, (d, w) -> {
                    long now = System.currentTimeMillis();
                    applyExifDateTaken(files, dateTakenView, now);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String text = input.getText() != null ? input.getText().toString().trim() : "";
                    long parsed = parseDateTimeInput(text);
                    if (parsed > 0) {
                        applyExifDateTaken(files, dateTakenView, parsed);
                    } else {
                        feedback(context.getString(R.string.mtime_failed));
                    }
                })
                .create();
        KeyboardUtil.focusOnShow(dialog, input, true);
        dialogUtil.styleAlertDialog(dialog);
    }

    private void applyExifDateTaken(List<File> files, TextView dateTakenView, long millis) {
        AppExecutors.io().execute(() -> {
            int imageCount = 0;
            int failedCount = 0;
            for (File file : files) {
                if (!file.isFile() || !FileUtils.matchExt('.' + FilenameUtils.getExtension(file.getName()).toLowerCase(), FileUtils.IMAGE_EXTS)) {
                    continue;
                }
                try {
                    long originalMtime = file.lastModified();
                    if (originalMtime <= 0) {
                        try {
                            originalMtime = PrivilegeManager.Files.getMtime(context, file.getAbsolutePath());
                        } catch (Exception ignored) {}
                    }
                    String accessiblePath = resolveAccessiblePath(file.getAbsolutePath());
                    ExifInterface exif = new ExifInterface(accessiblePath);
                    if (millis > 0) {
                        String formatted = formatExifDate(millis);
                        exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, formatted);
                        exif.setAttribute(ExifInterface.TAG_DATETIME_DIGITIZED, formatted);
                    } else {
                        exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, null);
                        exif.setAttribute(ExifInterface.TAG_DATETIME_DIGITIZED, null);
                    }
                    exif.saveAttributes();
                    if (originalMtime > 0) {
                        boolean restoreFailed = false;
                        try {
                            boolean restored = PrivilegeManager.Files.touchMtime(context, file.getAbsolutePath(), originalMtime);
                            if (!restored) restoreFailed = true;
                            if (!accessiblePath.equals(file.getAbsolutePath())) {
                                boolean restoredAlt = PrivilegeManager.Files.touchMtime(context, accessiblePath, originalMtime);
                                if (!restoredAlt) restoreFailed = true;
                            }
                        } catch (Exception ignored) {
                            restoreFailed = true;
                        }
                        if (restoreFailed) failedCount++;
                    }
                    scanMediaFile(context, file.getAbsolutePath());
                    imageCount++;
                } catch (Exception ignored) {
                    failedCount++;
                }
            }
            int finalCount = imageCount;
            int finalFailed = failedCount;
            context.handler.post(() -> {
                if (finalCount > 0) {
                    if (dateTakenView != null) {
                        dateTakenView.setText(millis > 0 ? uiPrefs().formatDate(millis) : "—");
                        if (millis > 0) dateTakenView.setTag(formatFullTimestamp(millis));
                        else dateTakenView.setTag(null);
                    }
                    String msg = finalFailed > 0
                            ? context.getString(R.string.mtime_updated) + " (" + finalCount + "/" + (finalCount + finalFailed) + ")"
                            : context.getString(R.string.mtime_updated);
                    feedback(msg);
                } else {
                    feedback(context.getString(R.string.mtime_failed));
                }
            });
        });
    }

    private static long parseExifDate(String exifDate) {
        if (TextUtils.isEmpty(exifDate)) return -1;
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US);
            Date d = sdf.parse(exifDate.trim());
            return d != null ? d.getTime() : -1;
        } catch (Exception e) {
            return -1;
        }
    }

    private static String formatExifDate(long millis) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US);
        return sdf.format(new Date(millis));
    }

    private static String formatFullTimestamp(long millis) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        return sdf.format(new Date(millis));
    }

    private static String resolveAccessiblePath(String path) {
        if (path == null) return null;
        if (path.startsWith("/data/media/0/")) {
            return "/storage/emulated/0/" + path.substring("/data/media/0/".length());
        } else if (path.startsWith("/data/media/")) {
            return "/storage/emulated/" + path.substring("/data/media/".length());
        }
        return path;
    }

    private static void scanMediaFile(MainActivity context, String path) {
        if (context == null || path == null) return;
        try {
            MediaScannerConnection.scanFile(context, new String[]{path}, null, null);
            if (path.startsWith("/data/media/0/")) {
                String emulated = "/storage/emulated/0/" + path.substring("/data/media/0/".length());
                MediaScannerConnection.scanFile(context, new String[]{emulated}, null, null);
            } else if (path.startsWith("/data/media/")) {
                String emulated = "/storage/emulated/" + path.substring("/data/media/".length());
                MediaScannerConnection.scanFile(context, new String[]{emulated}, null, null);
            }
        } catch (Exception ignored) {}
    }

    private TextView addPropertyRow(Context dialogContext, LinearLayout container, String label, String value) {
        LinearLayout row = new LinearLayout(dialogContext);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(7), 0, dp(7));

        TextView labelView = new TextView(dialogContext);
        labelView.setText(label);
        labelView.setTextAppearance(dialogContext, com.google.android.material.R.style.TextAppearance_Material3_LabelLarge);
        labelView.setTextColor(MaterialColors.getColor(dialogContext,
                com.google.android.material.R.attr.colorOnSurfaceVariant, labelView.getCurrentTextColor()));
        AppFont.applyTo(labelView);
        labelView.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.3f));

        TextView valueView = new TextView(dialogContext);
        valueView.setText(value == null ? "—" : value);
        valueView.setTextAppearance(dialogContext, com.google.android.material.R.style.TextAppearance_Material3_BodyLarge);
        valueView.setTextColor(MaterialColors.getColor(dialogContext,
                com.google.android.material.R.attr.colorOnSurface, valueView.getCurrentTextColor()));
        AppFont.applyTo(valueView);
        valueView.setOnLongClickListener(v -> {
            Object tag = valueView.getTag();
            CharSequence toCopy = (tag instanceof CharSequence cs && !TextUtils.isEmpty(cs)) ? cs : valueView.getText();
            CopyUtil.copyToClipboard(context, toCopy);
            return true;
        });
        valueView.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.7f));

        row.addView(labelView);
        row.addView(valueView);
        container.addView(row);
        return valueView;
    }

    private TextView addPropertyRow(LinearLayout container, String label, String value) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(7), 0, dp(7));

        TextView labelView = new TextView(context);
        labelView.setText(label);
        labelView.setTextAppearance(context, com.google.android.material.R.style.TextAppearance_Material3_LabelLarge);
        labelView.setTextColor(MaterialColors.getColor(context, android.R.attr.colorPrimary, Color.WHITE));
        labelView.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.3f));

        TextView valueView = new TextView(context);
        valueView.setText(value == null ? "—" : value);
        valueView.setTextAppearance(context, com.google.android.material.R.style.TextAppearance_Material3_BodyLarge);
        valueView.setOnLongClickListener(v -> {
            Object tag = valueView.getTag();
            CharSequence toCopy = (tag instanceof CharSequence cs && !TextUtils.isEmpty(cs)) ? cs : valueView.getText();
            CopyUtil.copyToClipboard(context, toCopy);
            return true;
        });
        valueView.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.7f));

        row.addView(labelView);
        row.addView(valueView);
        container.addView(row);
        return valueView;
    }

    private TextView addPropertyRow(LinearLayout container, String label, String value,
                                    int actionIcon, View.OnClickListener action) {
        return addPropertyRow(container, label, value, actionIcon, action, action);
    }

    private TextView addPropertyRow(LinearLayout container, String label, String value,
                                    int actionIcon, View.OnClickListener textAction, View.OnClickListener iconAction) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(7), 0, dp(7));

        TextView labelView = new TextView(context);
        labelView.setText(label);
        labelView.setTextAppearance(context, com.google.android.material.R.style.TextAppearance_Material3_LabelLarge);
        labelView.setTextColor(MaterialColors.getColor(context, android.R.attr.colorPrimary, Color.WHITE));
        labelView.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.3f));
        row.addView(labelView);

        LinearLayout inner = new LinearLayout(context);
        inner.setOrientation(LinearLayout.HORIZONTAL);
        inner.setGravity(Gravity.CENTER_VERTICAL);
        inner.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.7f));
        row.addView(inner);

        TextView valueView = new TextView(context);
        valueView.setText(value == null ? "—" : value);
        valueView.setTextAppearance(context, com.google.android.material.R.style.TextAppearance_Material3_BodyLarge);
        valueView.setOnLongClickListener(v -> {
            Object tag = valueView.getTag();
            CharSequence toCopy = (tag instanceof CharSequence cs && !TextUtils.isEmpty(cs)) ? cs : valueView.getText();
            CopyUtil.copyToClipboard(context, toCopy);
            return true;
        });
        valueView.setOnClickListener(textAction);
        valueView.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        inner.addView(valueView);

        ImageView icon = new ImageView(context);
        icon.setImageResource(actionIcon);
        icon.setColorFilter(MaterialColors.getColor(context, android.R.attr.colorPrimary, Color.WHITE));
        int iconSize = dp(20);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(iconSize, iconSize);
        lp.setMarginStart(dp(8));
        lp.gravity = Gravity.CENTER_VERTICAL;
        icon.setLayoutParams(lp);
        icon.setClickable(true);
        icon.setFocusable(true);
        icon.setOnClickListener(iconAction);
        // The icon duplicates the value text's action (same listener at
        // every call site); keep it out of the accessibility traversal
        // so screen readers land once, on the labeled value.
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        inner.addView(icon);

        container.addView(row);
        return valueView;
    }

    private void showRenameFromProperties(File file, String fileName, TextView nameView,
                                           TextView titleView, AlertDialog[] selfDialog) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        TextInputLayout rnm = MpFields.outlinedText(dialogContext,
                context.getString(R.string.enter_name), null, false);
        rnm.setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT);
        EditText renameInput = rnm.getEditText();
        renameInput.setId(R.id.m_et_edittext);
        renameInput.setInputType(InputType.TYPE_CLASS_TEXT);
        renameInput.setSingleLine(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            renameInput.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        }
        ViewGroup.MarginLayoutParams inputLayoutParams =
                (ViewGroup.MarginLayoutParams) renameInput.getLayoutParams();
        int inputMargin = dp(5);
        inputLayoutParams.setMargins(inputMargin, inputMargin, inputMargin, inputMargin);
        renameInput.setLayoutParams(inputLayoutParams);
        renameInput.setText(fileName);
        boolean isFile = !file.isDirectory();
        RenameUtil.selectBaseName(renameInput, isFile);
        renameInput.setOnLongClickListener(v -> {
            RenameUtil.selectBaseName(renameInput, isFile);
            return true;
        });
        // AppCompat forces a bare setView() child to MATCH_PARENT x
        // MATCH_PARENT, so wrap the field in a container (as direct rename
        // does). The field height is exact, not wrap-content: with the
        // properties dialog open underneath, the window relayout after the
        // keyboard hides re-measures the wrap-content field against the
        // full-screen height and stretches it (verified on device).
        LinearLayout renameContainer = new LinearLayout(dialogContext);
        renameContainer.setOrientation(LinearLayout.VERTICAL);
        renameContainer.addView(rnm, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(68)));
        AlertDialog renameDialog = builder
                .setTitle(context.rss.getString(R.string.rename_1, fileName))
                .setView(renameContainer)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String s = renameInput.getText() == null ? "" : renameInput.getText().toString();
                    if (s.isEmpty() || s.equals(fileName)) return;
                    File ogFolder = file.getParentFile();
                    if (ogFolder == null) {
                        feedback(context.rss.getString(R.string.failed_to_renamex, fileName));
                        return;
                    }
                    File dest = new File(ogFolder, s);
                    boolean pane1 = context.lastPaneSelected == 1;
                    Runnable updateViews = () -> {
                        try {
                            if (nameView != null) nameView.setText(s);
                        } catch (Exception ignored) {
                        }
                        try {
                            if (titleView != null) titleView.setText(s);
                        } catch (Exception ignored) {
                        }
                    };
                    Runnable finish = () -> {
                        updateViews.run();
                        try {
                            if (selfDialog != null && selfDialog[0] != null) selfDialog[0].dismiss();
                        } catch (Exception ignored) {
                        }
                    };
                    if (dest.exists() && !RenameUtil.sameFile(file, dest)) {
                        RenameUtil.askSwapName(context, dialogUtil, file, dest, s, pane1, finish);
                        return;
                    }
                    if (RenameUtil.renameFile(context, file, dest)) {
                        context.refreshPaneAfterChange(pane1, s);
                        context.flashPaneItem(pane1, s);
                        finish.run();
                    } else {
                        feedback(context.rss.getString(R.string.failed_to_renamex, fileName));
                    }
                })
                .create();
        KeyboardUtil.focusOnShow(renameDialog, renameInput, false);
        // No ADJUST_RESIZE here: this small dialog has no scroll body, and
        // resizing made the window (and field) grow to fill the screen.
        if (renameDialog.getWindow() != null) {
            renameDialog.getWindow().setSoftInputMode(
                    android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        }
        dialogUtil.styleAlertDialog(renameDialog);
    }

    private int dp(int dp) {
        return (int) (dp * context.getResources().getDisplayMetrics().density + 0.5f);
    }

    private String getSymlinkTarget(File file) {
        if (file == null) return null;
        if (file instanceof ShizukuFile sf) {
            if (sf.isLink()) {
                try {
                    if (PrivilegeManager.shizuku().isGranted()) {
                        ShellSession.Result res =
                                PrivilegeManager.shizuku().exec(
                                        "readlink " + ShellQuote.escapeShellArg(file.getAbsolutePath()), 5);
                        if (res.success && res.stdout != null && !res.stdout.trim().isEmpty()) {
                            return res.stdout.trim();
                        }
                    }
                } catch (Exception ignored) {}
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                Path p = file.toPath();
                if (Files.isSymbolicLink(p)) {
                    return Files.readSymbolicLink(p).toString();
                }
            } catch (Exception ignored) {
            }
        }
        try {
            if (PrivilegeManager.Root.isRootMode(context) && PrivilegeManager.Root.isRootAvailable(context)) {
                ShellSession.ShellResult res = PrivilegeManager.Root.executeFs(context,
                        "readlink " + ShellQuote.escapeShellArg(file.getAbsolutePath()), 5);
                if (res.isSuccess() && res.output() != null) {
                    String out = res.output().trim();
                    if (!out.isEmpty()) return out;
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private void showEditSymlinkDialog(File file, TextView symTargetView) {
        if (file == null) return;
        String currentTarget = symTargetView != null && symTargetView.getText() != null
                ? symTargetView.getText().toString() : "";
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        TextInputLayout view = MpFields.outlinedText(dialogContext,
                context.getString(R.string.symlink_target_hint), null, false);
        view.setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT);
        EditText input = view.getEditText();
        input.setId(R.id.m_et_edittext);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setSingleLine(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        }
        ViewGroup.MarginLayoutParams inputLayoutParams =
                (ViewGroup.MarginLayoutParams) input.getLayoutParams();
        int inputMargin = dp(5);
        inputLayoutParams.setMargins(inputMargin, inputMargin, inputMargin, inputMargin);
        input.setLayoutParams(inputLayoutParams);
        input.setText(currentTarget);
        if (!currentTarget.isEmpty()) {
            input.setSelection(currentTarget.length());
        }

        // Container-wrapped with an exact field height like rename above:
        // a bare setView() child is forced to MATCH_PARENT x MATCH_PARENT
        // by AppCompat and a wrap-content field stretches on IME relayout.
        LinearLayout symlinkContainer = new LinearLayout(dialogContext);
        symlinkContainer.setOrientation(LinearLayout.VERTICAL);
        symlinkContainer.addView(view, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(68)));
        AlertDialog editDialog = builder
                .setTitle(context.getString(R.string.edit_symlink))
                .setView(symlinkContainer)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String newTarget = input.getText() == null ? "" : input.getText().toString().trim();
                    if (newTarget.isEmpty() || newTarget.equals(currentTarget)) return;
                    AppExecutors.io().execute(() -> {
                        final boolean success = writeSymbolicLink(context, file, newTarget, true);
                        context.handler.post(() -> {
                            if (success) {
                                if (symTargetView != null) symTargetView.setText(newTarget);
                                boolean pane1 = context.lastPaneSelected == 1;
                                context.refreshPaneAfterChange(pane1, file.getName());
                                feedback(context.getString(R.string.symlink_updated));
                            } else {
                                feedback(context.getString(R.string.symlink_update_failed));
                            }
                        });
                    });
                })
                .create();
        KeyboardUtil.focusOnShow(editDialog, input, false);
        if (editDialog.getWindow() != null) {
            editDialog.getWindow().setSoftInputMode(
                    android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        }
        dialogUtil.styleAlertDialog(editDialog);
    }

    /**
     * Returns {@code true} when {@code dir} is a local POSIX directory where this app,
     * enabled Root, or Shizuku can create symbolic links.
     */
    public static boolean canCreateSymlinkInDir(Context context, File dir) {
        if (dir == null || dir instanceof RemoteFile || dir instanceof FTPFileWrapper
                || SafFs.isSaf(dir)) {
            return false;
        }
        boolean rootWritable = context != null
                && PrivilegeManager.Root.isRootFileOpsEnabled(context)
                && PrivilegeManager.Root.isRootAvailableCached(context);
        boolean shizukuGranted = false;
        try {
            shizukuGranted = PrivilegeManager.shizuku().isGranted();
        } catch (Exception ignored) {
        }
        return PathGuards.canCreateSymlinkInPath(
                dir.getAbsolutePath(), dir.canWrite(), rootWritable, shizukuGranted);
    }

    /**
     * Picks the destination directory for a new symbolic link pointing to {@code targetFolder}:
     * prefers the opposite pane when it supports symlinks and differs from {@code targetFolder}'s
     * parent, otherwise falls back to the parent directory if it supports symlinks.
     */
    static File resolveSymlinkDestDir(MainActivity activity, File targetFolder, boolean fromPane1) {
        if (activity == null || targetFolder == null || !targetFolder.isDirectory()
                || targetFolder instanceof RemoteFile || targetFolder instanceof FTPFileWrapper
                || SafFs.isSaf(targetFolder)) {
            return null;
        }
        File parentDir = targetFolder.getParentFile();
        File otherFolder = fromPane1 ? activity.pane2Folder : activity.pane1Folder;
        if (canCreateSymlinkInDir(activity, otherFolder) && !sameDirectory(otherFolder, parentDir)) {
            return otherFolder;
        }
        if (canCreateSymlinkInDir(activity, parentDir)) {
            return parentDir;
        }
        return null;
    }

    /** Returns {@code true} when the Symlink menu action should be available for {@code targetFolder}. */
    public static boolean canCreateSymlinkForTarget(MainActivity activity, File targetFolder,
                                                    boolean fromPane1, boolean multi, boolean isInZip) {
        return !multi && !isInZip
                && resolveSymlinkDestDir(activity, targetFolder, fromPane1) != null;
    }

    /**
     * Prompts to create a symbolic link pointing to {@code targetFolder}, defaulting the new link
     * destination to the opposite pane (or a unique sibling name when both panes show the same folder).
     */
    public void showCreateSymlinkDialog(File targetFolder, boolean fromPane1) {
        if (targetFolder == null) return;
        File defaultDir = resolveSymlinkDestDir(context, targetFolder, fromPane1);
        if (defaultDir == null) {
            feedback(R.string.symlink_create_failed);
            return;
        }
        boolean useOther = !sameDirectory(defaultDir, targetFolder.getParentFile());
        String defaultName = useOther ? targetFolder.getName() : targetFolder.getName() + "_link";
        File suggestedLink = new File(defaultDir, defaultName);

        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        int padH = dp(20);
        int padV = dp(8);
        container.setPadding(padH, padV, padH, padV);

        TextInputLayout linkLayout = MpFields.outlinedText(dialogContext,
                context.getString(R.string.symlink_path_hint), null, false);
        EditText linkInput = linkLayout.getEditText();
        linkInput.setText(suggestedLink.getAbsolutePath());
        linkInput.setSingleLine(true);
        container.addView(linkLayout);

        TextInputLayout targetLayout = MpFields.outlinedText(dialogContext,
                context.getString(R.string.symlink_target_hint), null, false);
        LinearLayout.LayoutParams targetLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        targetLp.topMargin = dp(10);
        targetLayout.setLayoutParams(targetLp);
        EditText targetInput = targetLayout.getEditText();
        targetInput.setText(targetFolder.getAbsolutePath());
        targetInput.setSingleLine(true);
        container.addView(targetLayout);

        AlertDialog dialog = builder
                .setTitle(R.string.symlink_create_title)
                .setView(container)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, null)
                .create();
        KeyboardUtil.focusOnShow(dialog, linkInput, false);
        dialogUtil.styleAlertDialog(dialog);

        Button okButton = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
        if (okButton != null) {
            okButton.setOnClickListener(v -> {
                String rawLink = linkInput.getText() == null ? "" : linkInput.getText().toString().trim();
                String rawTarget = targetInput.getText() == null ? "" : targetInput.getText().toString().trim();
                if (rawLink.isEmpty() || rawTarget.isEmpty()) return;

                File linkFile = !rawLink.contains("/") && defaultDir != null
                        ? new File(defaultDir, rawLink) : new File(rawLink);
                AppExecutors.io().execute(() -> {
                    boolean exists = linkFile.exists()
                            || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                            && Files.isSymbolicLink(linkFile.toPath()));
                    if (exists) {
                        context.handler.post(() -> feedback(R.string.symlink_exists));
                        return;
                    }
                    boolean created = writeSymbolicLink(context, linkFile, rawTarget, false);
                    context.handler.post(() -> {
                        if (created) {
                            dialog.dismiss();
                            File destParent = linkFile.getParentFile();
                            if (sameDirectory(destParent, context.pane1Folder)) {
                                context.refreshPaneAfterChange(true, linkFile.getName());
                            }
                            if (sameDirectory(destParent, context.pane2Folder)) {
                                context.refreshPaneAfterChange(false, linkFile.getName());
                            }
                            feedback(R.string.symlink_created);
                        } else {
                            feedback(R.string.symlink_create_failed);
                        }
                    });
                });
            });
        }
    }

    private static boolean sameDirectory(File a, File b) {
        return a != null && b != null && a.getAbsolutePath().equals(b.getAbsolutePath());
    }

    /** Creates or updates a symbolic link using NIO, falling back to Root and Shizuku {@code ln}. */
    public static boolean writeSymbolicLink(Context context, File linkFile, String targetPath, boolean overwrite) {
        if (linkFile == null || TextUtils.isEmpty(targetPath)) return false;
        File linkParent = linkFile.getParentFile();
        if (linkParent != null && !PathGuards.isPosixSymlinkFilesystemPath(linkParent.getAbsolutePath())) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                Path p = linkFile.toPath();
                if (overwrite) Files.deleteIfExists(p);
                Files.createSymbolicLink(p, Paths.get(targetPath));
                return true;
            } catch (Exception ignored) {}
        }
        String cmd = io.github.abdurazaaqmohammed.feature.files.BatchPrivilegeFileOps
                .buildSymlinkCommand(targetPath, linkFile.getAbsolutePath(), overwrite);
        try {
            if (PrivilegeManager.Root.isRootMode(context) && PrivilegeManager.Root.isRootAvailable(context)) {
                ShellSession.ShellResult res = PrivilegeManager.Root.executeFs(context, cmd, 10);
                if (res.isSuccess()) {
                    PrivilegeManager.Root.invalidateListCache(context);
                    return true;
                }
            }
        } catch (Exception ignored) {}
        try {
            if (PrivilegeManager.shizuku().isGranted()) {
                ShellSession.Result res = PrivilegeManager.shizuku().exec(cmd, 10);
                if (res.success) return true;
            }
        } catch (Exception ignored) {}
        return false;
    }

    private void navigateToSymlinkTarget(String symTarget, File symlinkFile) {
        if (symTarget == null || symTarget.trim().isEmpty()) return;
        String targetPath = symTarget.trim();
        File targetFile;
        if (targetPath.startsWith("/")) {
            targetFile = new File(targetPath);
        } else {
            File parent = symlinkFile != null ? symlinkFile.getParentFile() : null;
            targetFile = parent != null ? new File(parent, targetPath) : new File(targetPath);
        }

        try {
            String absPath = targetFile.getCanonicalPath();
            targetFile = new File(absPath);
        } catch (Exception ignored) {}

        boolean isPane1 = context.lastPaneSelected == 1;
        String fullPath = targetFile.getAbsolutePath();

        boolean isDir = PrivilegeManager.Files.isDirectory(context, fullPath);
        boolean isFile = !isDir && (PrivilegeManager.Files.isFile(context, fullPath) || targetFile.getParentFile() != null);
        File folder = isFile ? targetFile.getParentFile() : targetFile;

        if (folder != null && (folder.exists() || PrivilegeManager.Files.exists(context, folder.getAbsolutePath()))) {
            context.loadFolderInPane(folder, isPane1);
            if (isFile) {
                final String itemName = targetFile.getName();
                context.highlightAndFocusItem(isPane1, itemName);
                context.handler.postDelayed(() -> context.highlightAndFocusItem(isPane1, itemName), 350);
            }
            feedback(context.rss.getString(R.string.loaded_X, fullPath));
        } else {
            feedback(context.rss.getString(R.string.cannot_open_item));
        }
    }

    private View wrapInScroll(View content) {
        ScrollView sv = new ScrollView(context);
        sv.addView(content);
        return sv;
    }

    private static UiPrefsPort uiPrefs() {
        return ServiceLocator.get().uiPrefs();
    }
}

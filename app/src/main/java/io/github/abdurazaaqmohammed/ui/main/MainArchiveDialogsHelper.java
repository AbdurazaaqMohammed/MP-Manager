package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UpdateController;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.files.DirSizeStore;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarButtonId;
import io.github.abdurazaaqmohammed.domain.files.FileSorting;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.feature.apk.ApkResultHandler;
import io.github.abdurazaaqmohammed.ui.boot.BootInspectManager;
import io.github.abdurazaaqmohammed.feature.files.BookmarkShortcuts;
import io.github.abdurazaaqmohammed.feature.files.BookmarksController;
import io.github.abdurazaaqmohammed.feature.files.BottomBarShortcutExecutor;
import io.github.abdurazaaqmohammed.ui.files.FileSearchController;
import io.github.abdurazaaqmohammed.feature.files.FolderDiffEngine;
import io.github.abdurazaaqmohammed.ui.files.FtpController;
import io.github.abdurazaaqmohammed.ui.files.settings.MainSettingsActivity;
import io.github.abdurazaaqmohammed.ui.files.MultiSelectController;
import io.github.abdurazaaqmohammed.feature.files.NavigationHistoryEntry;
import io.github.abdurazaaqmohammed.feature.files.PaneHighlightController;
import io.github.abdurazaaqmohammed.feature.files.PaneNavigationController;
import io.github.abdurazaaqmohammed.feature.files.RightMenuController;
import io.github.abdurazaaqmohammed.feature.files.SamePanePasteController;
import io.github.abdurazaaqmohammed.feature.files.SidebarController;
import io.github.abdurazaaqmohammed.ui.files.SortFilterController;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkController;
import io.github.abdurazaaqmohammed.feature.files.network.RemoteEntry;
import io.github.abdurazaaqmohammed.feature.files.network.RemoteFile;
import io.github.abdurazaaqmohammed.feature.files.network.SftpServerService;
import io.github.abdurazaaqmohammed.feature.files.network.SmbClient;
import io.github.abdurazaaqmohammed.feature.ftp.FTPFileWrapper;
import io.github.abdurazaaqmohammed.feature.ftp.FtpForegroundService;
import io.github.abdurazaaqmohammed.ui.system.CacheCleaner;
import io.github.abdurazaaqmohammed.ui.system.DeadManProtectedRulesDialog;
import io.github.abdurazaaqmohammed.feature.system.LogcatService;
import io.github.abdurazaaqmohammed.feature.system.ScreenCaptureService;
import io.github.abdurazaaqmohammed.ui.system.SystemImageMountManager;
import io.github.abdurazaaqmohammed.ui.system.ToolLauncher;
import io.github.abdurazaaqmohammed.mcp.McpServerService;
import io.github.abdurazaaqmohammed.plugins.ipc.ExternalActions;
import io.github.abdurazaaqmohammed.plugins.ipc.HookRegistry;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginContracts;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginEvents;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginThemeRequests;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginTrust;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.abdurazaaqmohammed.privilege.internal.RootFile;
import io.github.abdurazaaqmohammed.privilege.internal.ShizukuListingCache;
import io.github.abdurazaaqmohammed.ui.common.ArchivePasswordPrompt;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DeadManWarningDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar;
import io.github.abdurazaaqmohammed.ui.main.FtpFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.main.HistoryAdapter;
import io.github.abdurazaaqmohammed.ui.main.LauncherIcons;
import io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.main.RemoteFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.signing.SignatureKeyDialog;
import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;
import io.github.abdurazaaqmohammed.ui.viewer.MediaItem;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.util.archive.ArchiveUtil;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import io.github.abdurazaaqmohammed.util.io.ArchiveLocationDisplay;
import io.github.abdurazaaqmohammed.util.io.CopyUtil;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.PathGuards;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.RecycleBin;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.EditorTasks;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.util.misc.UpdateUtil;


import static io.github.abdurazaaqmohammed.util.io.FileUtils.doesNotHaveStoragePerm;

import android.Manifest;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Process;
import android.provider.Settings;
import android.sun.security.provider.JavaKeyStoreProvider;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.RelativeLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;


import androidx.appcompat.widget.Toolbar;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.core.view.GestureDetectorCompat;
import androidx.core.widget.NestedScrollView;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import io.github.abdurazaaqmohammed.feature.apk.Aapt2ApkBuilder;
import io.github.abdurazaaqmohammed.feature.apk.FolderCompiler;
import io.github.abdurazaaqmohammed.ui.apk.Aapt2DecompileDialog;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.lilincpp.github.libezftp.EZFtpFile;
import com.reandroid.apk.APKLogger;
import com.reandroid.apkeditor.compile.BuildOptions;
import com.reandroid.apkeditor.compile.Builder;
import com.reandroid.utils.io.FileUtil;

import org.bouncycastle.jce.provider.BouncyCastleProvider;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.security.Security;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import io.github.codehasan.colorpicker.PreferencesDialogFragment;
import io.github.codehasan.colorpicker.ServiceState;
import io.github.codehasan.colorpicker.extensions.Extensions;
import io.github.codehasan.colorpicker.services.ColorPickerService;
import io.github.ratul.topactivity.extensions.ActivityExtensions;
import io.github.ratul.topactivity.manager.ServiceManager;
import io.github.ratul.topactivity.repository.DataRepository;
import io.github.ratul.topactivity.services.PackageMonitoringService;
import io.github.ratul.topactivity.ui.UiAnalysisFlow;
import io.github.ratul.topactivity.utils.PermissionUtil;
import io.github.abdurazaaqmohammed.ui.common.widget.FastScrollerRecyclerView;
import io.github.abdurazaaqmohammed.ui.player.media.MediaPlayerActivity;
import io.github.abdurazaaqmohammed.ui.player.media.MiniPlayerDialog;
import io.github.abdurazaaqmohammed.ui.player.media.MusicService;
import io.github.abdurazaaqmohammed.ui.viewer.image.ImageViewerActivity;

/**
 * Package-private helper for archive dialogs moved out of {@link MainActivity}.
 * Method bodies are copied verbatim; host members are referenced through {@code host}.
 */
final class MainArchiveDialogsHelper {

    private MainArchiveDialogsHelper() {
    }

    static void showPendingArchiveChangesDialog(final MainActivity host, ArchiveStagingSession session, boolean pane1) {
        List<ArchiveStagingSession.StagedOp> ops = new ArrayList<>(session.opsSnapshot());
        if (ops.isEmpty()) {
            host.updateArchiveSaveButtons();
            return;
        }
        File zipFile = session.archiveFile();
        MaterialAlertDialogBuilder builder = host.dialogUtil.getDialogBuilder();
        Context dialogContext = builder.getContext();
        float density = dialogContext.getResources().getDisplayMetrics().density;
        int pad16 = (int) (16 * density);
        int pad12 = (int) (12 * density);
        int pad8 = (int) (8 * density);
        TypedValue rippleAttr = new TypedValue();
        dialogContext.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, rippleAttr, true);

        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(dialogContext);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPaddingRelative(pad16, pad12, pad8, pad8);

        LinearLayout headerTextCol = new LinearLayout(dialogContext);
        headerTextCol.setOrientation(LinearLayout.VERTICAL);
        headerTextCol.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));

        TextView titleText = new TextView(dialogContext);
        titleText.setTextSize(18);
        titleText.setTypeface(null, Typeface.BOLD);
        AppFont.applyTo(titleText);
        titleText.setMaxLines(2);
        titleText.setEllipsize(TextUtils.TruncateAt.END);
        titleText.setText(host.getString(R.string.archive_pending_changes_title, ops.size()));
        headerTextCol.addView(titleText);

        TextView archiveSub = new TextView(dialogContext);
        archiveSub.setTextSize(12);
        AppFont.applyTo(archiveSub);
        archiveSub.setSingleLine(true);
        archiveSub.setEllipsize(TextUtils.TruncateAt.END);
        archiveSub.setTextColor(MaterialColors.getColor(
                archiveSub, com.google.android.material.R.attr.colorOnSurfaceVariant, archiveSub.getCurrentTextColor()));
        archiveSub.setText(zipFile.getName());
        headerTextCol.addView(archiveSub);

        header.addView(headerTextCol);

        MaterialButton actionBtn = UiButtons.createIcon(
                dialogContext, R.drawable.close_24px, host.getString(R.string.close));
        header.addView(actionBtn);
        root.addView(header);

        int maxListHeight = (int) (dialogContext.getResources().getDisplayMetrics().heightPixels * 0.55f);
        RecyclerView list = new RecyclerView(dialogContext) {
            @Override
            protected void onMeasure(int widthSpec, int heightSpec) {
                int cappedSpec = MeasureSpec.makeMeasureSpec(maxListHeight, MeasureSpec.AT_MOST);
                super.onMeasure(widthSpec, cappedSpec);
            }
        };
        list.setLayoutManager(new LinearLayoutManager(dialogContext));
        list.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(list);

        ResponsiveButtonBar bottomBar = UiButtons.createResponsiveBar(dialogContext, false);

        MaterialButton discardBtn = UiButtons.create(
                dialogContext, R.string.archive_discard_all, R.drawable.baseline_delete_24, UiButtons.Variant.OUTLINED);
        UiButtons.configureCompactPill(discardBtn);
        UiButtons.applyErrorStyle(discardBtn, true);
        ColorStateList defaultOutlinedText = discardBtn.getTextColors();
        ColorStateList defaultOutlinedStroke = discardBtn.getStrokeColor();
        ColorStateList defaultOutlinedIconTint = discardBtn.getIconTint();
        bottomBar.addView(discardBtn);

        MaterialButton saveBtn = UiButtons.create(
                dialogContext, R.string.archive_save_now, R.drawable.save_24px, UiButtons.Variant.PRIMARY);
        UiButtons.configureCompactPill(saveBtn);
        ColorStateList defaultPrimaryBg = saveBtn.getBackgroundTintList();
        ColorStateList defaultPrimaryText = saveBtn.getTextColors();
        ColorStateList defaultPrimaryIconTint = saveBtn.getIconTint();
        bottomBar.addView(saveBtn);

        root.addView(bottomBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog listDialog = builder.setView(root).create();
        listDialog.setCancelable(true);
        listDialog.setCanceledOnTouchOutside(true);

        final boolean[] selectionMode = {false};
        final java.util.Set<String> selectedIds = new java.util.LinkedHashSet<>();
        final RecyclerView.Adapter<?>[] adapterRef = new RecyclerView.Adapter<?>[1];
        final Runnable[] syncUiRef = new Runnable[1];

        Runnable exitSelectionMode = () -> {
            selectionMode[0] = false;
            selectedIds.clear();
            if (syncUiRef[0] != null) syncUiRef[0].run();
        };

        Runnable syncUi = () -> {
            boolean selecting = selectionMode[0];
            if (selecting) {
                titleText.setText(host.getString(R.string.archive_pending_selected_title, selectedIds.size(), ops.size()));
                actionBtn.setIconResource(R.drawable.baseline_more_vert_24);
                actionBtn.setContentDescription(host.getString(R.string.more_options));
                discardBtn.setText(android.R.string.cancel);
                discardBtn.setIcon(null);
                int onSurface = MaterialColors.getColor(
                        discardBtn, com.google.android.material.R.attr.colorOnSurface, 0xFF222222);
                int outline = MaterialColors.getColor(
                        discardBtn, com.google.android.material.R.attr.colorOutline, 0xFF888888);
                discardBtn.setTextColor(onSurface);
                discardBtn.setStrokeColor(ColorStateList.valueOf(outline));
                discardBtn.setIconTint(ColorStateList.valueOf(onSurface));

                saveBtn.setText(host.getString(R.string.archive_undo_selected, selectedIds.size()));
                saveBtn.setIconResource(R.drawable.undo_24px);
                int errorBg = MaterialColors.getColor(
                        saveBtn, com.google.android.material.R.attr.colorError, 0xFFD32F2F);
                int onError = MaterialColors.getColor(
                        saveBtn, com.google.android.material.R.attr.colorOnError, 0xFFFFFFFF);
                saveBtn.setBackgroundTintList(ColorStateList.valueOf(errorBg));
                saveBtn.setTextColor(onError);
                saveBtn.setIconTint(ColorStateList.valueOf(onError));
                saveBtn.setEnabled(!selectedIds.isEmpty());
            } else {
                titleText.setText(host.getString(R.string.archive_pending_changes_title, ops.size()));
                actionBtn.setIconResource(R.drawable.close_24px);
                actionBtn.setContentDescription(host.getString(R.string.close));
                discardBtn.setText(R.string.archive_discard_all);
                discardBtn.setIconResource(R.drawable.baseline_delete_24);
                discardBtn.setTextColor(defaultOutlinedText);
                discardBtn.setStrokeColor(defaultOutlinedStroke);
                discardBtn.setIconTint(defaultOutlinedIconTint);

                saveBtn.setText(R.string.archive_save_now);
                saveBtn.setIconResource(R.drawable.save_24px);
                saveBtn.setBackgroundTintList(defaultPrimaryBg);
                saveBtn.setTextColor(defaultPrimaryText);
                saveBtn.setIconTint(defaultPrimaryIconTint);
                saveBtn.setEnabled(true);
            }
            if (adapterRef[0] != null) adapterRef[0].notifyDataSetChanged();
        };
        syncUiRef[0] = syncUi;

        actionBtn.setOnClickListener(v -> {
            if (!selectionMode[0]) {
                listDialog.dismiss();
                return;
            }
            PopupMenus.show(actionBtn, menu -> {
                menu.add(0, 1, 0, R.string.menu_select_all);
                menu.add(0, 2, 1, R.string.hex_clear_selection);
                menu.add(0, 3, 2, R.string.invert_selection);
            }, item -> {
                int id = item.getItemId();
                if (id == 1) {
                    selectedIds.clear();
                    for (ArchiveStagingSession.StagedOp op : ops) {
                        if (op.id() != null) selectedIds.add(op.id());
                    }
                    selectionMode[0] = !selectedIds.isEmpty();
                    syncUi.run();
                    return true;
                }
                if (id == 2) {
                    exitSelectionMode.run();
                    return true;
                }
                if (id == 3) {
                    java.util.Set<String> inverted = new java.util.LinkedHashSet<>();
                    for (ArchiveStagingSession.StagedOp op : ops) {
                        if (op.id() != null && !selectedIds.contains(op.id())) {
                            inverted.add(op.id());
                        }
                    }
                    selectedIds.clear();
                    selectedIds.addAll(inverted);
                    selectionMode[0] = !selectedIds.isEmpty();
                    syncUi.run();
                    return true;
                }
                return false;
            });
        });

        saveBtn.setOnClickListener(v -> {
            if (!selectionMode[0]) {
                listDialog.dismiss();
                host.apkResults.commitStagedArchive(zipFile, pane1, null);
                return;
            }
            if (selectedIds.isEmpty()) return;
            List<String> toUndo = new ArrayList<>(selectedIds);
            AlertDialog confirmUndoBatch = host.dialogUtil.getDialogBuilder()
                    .setTitle(R.string.archive_undo_change)
                    .setMessage(host.getString(R.string.archive_undo_selected_confirm, toUndo.size(), zipFile.getName()))
                    .setPositiveButton(R.string.archive_undo_change, (d2, w2) -> {
                        try {
                            session.removeOpsByIds(toUndo);
                            if (session.isEmpty()) {
                                ArchiveStagingStore.discard(zipFile);
                            }
                        } catch (Exception e) {
                            new ErrorUtil(host).showError(e);
                            return;
                        }
                        host.refreshPanesViewingArchive(zipFile);
                        ops.clear();
                        ops.addAll(session.opsSnapshot());
                        selectedIds.clear();
                        selectionMode[0] = false;
                        if (ops.isEmpty()) {
                            listDialog.dismiss();
                        } else {
                            syncUi.run();
                        }
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .create();
            host.dialogUtil.styleAlertDialog(confirmUndoBatch);
        });

        discardBtn.setOnClickListener(v -> {
            if (selectionMode[0]) {
                exitSelectionMode.run();
                return;
            }
            AlertDialog confirmDiscard = host.dialogUtil.getDialogBuilder()
                    .setTitle(R.string.archive_discard_all)
                    .setMessage(host.getString(R.string.archive_discard_all_confirm, zipFile.getName(), ops.size()))
                    .setPositiveButton(R.string.archive_discard_all, (d2, w2) -> {
                        listDialog.dismiss();
                        ArchiveStagingStore.discard(zipFile);
                        host.refreshPanesViewingArchive(zipFile);
                        MpFeedback.show(host, host.getString(R.string.archive_changes_discarded), host.findViewById(R.id.bottomBar));
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .create();
            host.dialogUtil.styleAlertDialog(confirmDiscard);
        });

        listDialog.setOnKeyListener((d, keyCode, event) -> {
            if (keyCode == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_UP && selectionMode[0]) {
                exitSelectionMode.run();
                return true;
            }
            return false;
        });

        DateFormat timeFmt = DateFormat.getTimeInstance(DateFormat.SHORT);
        int opIconSize = (int) (24 * density);
        int undoIconSize = (int) (20 * density);
        int selectedBg = MaterialColors.getColor(
                root, com.google.android.material.R.attr.colorSecondaryContainer, 0x22000000);

        RecyclerView.Adapter<?> adapter = new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                LinearLayout row = new LinearLayout(dialogContext);
                row.setLayoutParams(new RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPaddingRelative(pad12, pad8, pad8, pad8);
                if (rippleAttr.resourceId != 0) {
                    row.setBackgroundResource(rippleAttr.resourceId);
                }

                ImageView opIcon = new ImageView(dialogContext);
                opIcon.setLayoutParams(new LinearLayout.LayoutParams(opIconSize, opIconSize));
                row.addView(opIcon);

                LinearLayout textCol = new LinearLayout(dialogContext);
                textCol.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
                textLp.setMarginStart(pad12);
                textLp.setMarginEnd(pad8);
                textCol.setLayoutParams(textLp);

                TextView title = new TextView(dialogContext);
                title.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                title.setTextSize(14);
                title.setTypeface(null, Typeface.BOLD);
                AppFont.applyTo(title);
                title.setSingleLine(false);
                title.setMaxLines(3);
                title.setEllipsize(TextUtils.TruncateAt.END);
                textCol.addView(title);

                TextView sub = new TextView(dialogContext);
                sub.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                sub.setTextSize(11);
                AppFont.applyTo(sub);
                sub.setSingleLine(true);
                sub.setEllipsize(TextUtils.TruncateAt.END);
                textCol.addView(sub);

                row.addView(textCol);

                ImageView undoIcon = new ImageView(dialogContext);
                undoIcon.setLayoutParams(new LinearLayout.LayoutParams(undoIconSize, undoIconSize));
                undoIcon.setImageResource(R.drawable.undo_24px);
                undoIcon.setImageTintList(ColorStateList.valueOf(MaterialColors.getColor(
                        undoIcon, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF888888)));
                undoIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                row.addView(undoIcon);

                MaterialCheckBox checkBox = new MaterialCheckBox(dialogContext);
                checkBox.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                checkBox.setClickable(false);
                checkBox.setFocusable(false);
                checkBox.setMinWidth(0);
                checkBox.setMinimumWidth(0);
                checkBox.setVisibility(View.GONE);
                row.addView(checkBox);

                return new RecyclerView.ViewHolder(row) {};
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                ArchiveStagingSession.StagedOp op = ops.get(position);
                LinearLayout row = (LinearLayout) holder.itemView;
                ImageView opIcon = (ImageView) row.getChildAt(0);
                LinearLayout textCol = (LinearLayout) row.getChildAt(1);
                TextView title = (TextView) textCol.getChildAt(0);
                TextView sub = (TextView) textCol.getChildAt(1);
                ImageView undoIcon = (ImageView) row.getChildAt(2);
                MaterialCheckBox checkBox = (MaterialCheckBox) row.getChildAt(3);

                String label = host.formatStagedOpLabel(op);
                title.setText(label);

                String subText = timeFmt.format(new Date(op.timestampMs()));
                if (op.type() == ArchiveStagingSession.OpType.UPSERT_FILE && op.size() >= 0) {
                    subText = subText + " \u00B7 "
                            + android.text.format.Formatter.formatShortFileSize(dialogContext, op.size());
                }
                sub.setText(subText);

                int iconRes;
                boolean isDelete = op.type() == ArchiveStagingSession.OpType.DELETE;
                if (isDelete) {
                    iconRes = R.drawable.baseline_delete_24;
                } else if (op.type() == ArchiveStagingSession.OpType.RENAME) {
                    iconRes = R.drawable.baseline_drive_file_rename_outline_24;
                } else if (op.type() == ArchiveStagingSession.OpType.MKDIR) {
                    iconRes = R.drawable.folder_24px;
                } else {
                    iconRes = op.existedInBase() ? R.drawable.edit_24px : R.drawable.add_24px;
                }
                opIcon.setImageResource(iconRes);
                int primaryColor = MaterialColors.getColor(
                        opIcon, com.google.android.material.R.attr.colorPrimary, title.getCurrentTextColor());
                int errorColor = MaterialColors.getColor(
                        opIcon, com.google.android.material.R.attr.colorError, 0xFFD32F2F);
                int variantColor = MaterialColors.getColor(
                        sub, com.google.android.material.R.attr.colorOnSurfaceVariant, sub.getCurrentTextColor());
                opIcon.setImageTintList(ColorStateList.valueOf(isDelete ? errorColor : primaryColor));
                sub.setTextColor(isDelete ? errorColor : variantColor);

                boolean selecting = selectionMode[0];
                boolean isSelected = selecting && op.id() != null && selectedIds.contains(op.id());
                undoIcon.setVisibility(selecting ? View.GONE : View.VISIBLE);
                checkBox.setVisibility(selecting ? View.VISIBLE : View.GONE);
                checkBox.setChecked(isSelected);
                if (isSelected) {
                    row.setBackgroundColor(selectedBg);
                } else if (rippleAttr.resourceId != 0) {
                    row.setBackgroundResource(rippleAttr.resourceId);
                } else {
                    row.setBackground(null);
                }

                row.setOnLongClickListener(v -> {
                    if (op.id() == null) return false;
                    Haptics.perform(v, Haptics.Event.LONG_PRESS);
                    if (!selectionMode[0]) {
                        selectionMode[0] = true;
                        selectedIds.add(op.id());
                    } else if (!selectedIds.add(op.id())) {
                        selectedIds.remove(op.id());
                        if (selectedIds.isEmpty()) selectionMode[0] = false;
                    }
                    syncUi.run();
                    return true;
                });

                row.setOnClickListener(v -> {
                    if (selectionMode[0]) {
                        if (op.id() == null) return;
                        if (!selectedIds.add(op.id())) {
                            selectedIds.remove(op.id());
                            if (selectedIds.isEmpty()) selectionMode[0] = false;
                        }
                        syncUi.run();
                        return;
                    }
                    AlertDialog confirmUndo = host.dialogUtil.getDialogBuilder()
                            .setTitle(R.string.archive_undo_change)
                            .setMessage(label)
                            .setPositiveButton(R.string.archive_undo_change, (d2, w2) -> {
                                try {
                                    session.removeOpById(op.id());
                                    if (session.isEmpty()) {
                                        ArchiveStagingStore.discard(zipFile);
                                    }
                                } catch (Exception e) {
                                    new ErrorUtil(host).showError(e);
                                    return;
                                }
                                host.refreshPanesViewingArchive(zipFile);
                                ops.clear();
                                ops.addAll(session.opsSnapshot());
                                if (ops.isEmpty()) {
                                    listDialog.dismiss();
                                } else {
                                    syncUi.run();
                                }
                            })
                            .setNegativeButton(android.R.string.cancel, null)
                            .create();
                    host.dialogUtil.styleAlertDialog(confirmUndo);
                });
            }

            @Override
            public int getItemCount() {
                return ops.size();
            }
        };
        adapterRef[0] = adapter;
        list.setAdapter(adapter);
        host.dialogUtil.styleAlertDialog(listDialog);
    }
}

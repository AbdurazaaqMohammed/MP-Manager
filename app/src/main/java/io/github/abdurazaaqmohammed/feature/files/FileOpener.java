package io.github.abdurazaaqmohammed.feature.files;
import io.github.abdurazaaqmohammed.ui.files.EntryDialogs;
import io.github.abdurazaaqmohammed.ui.files.OpenWithOrder;
import io.github.abdurazaaqmohammed.domain.files.BackupOpenPolicy;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.domain.settings.main.UiPrefsPort;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.domain.files.OpenTargetRules;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.feature.apk.ApkIconHelper;
import io.github.abdurazaaqmohammed.ui.apk.InstallUtil;
import io.github.abdurazaaqmohammed.feature.apk.MergeUtil;
import io.github.abdurazaaqmohammed.nativelib.ElfParser;
import io.github.abdurazaaqmohammed.feature.boot.BootImageEngine;
import io.github.abdurazaaqmohammed.ui.boot.BootInspectManager;
import io.github.abdurazaaqmohammed.feature.reader.OfficeDiagnosticLog;
import io.github.abdurazaaqmohammed.feature.database.DatabaseOpen;
import io.github.abdurazaaqmohammed.ui.payload.PayloadDialog;
import io.github.abdurazaaqmohammed.util.archive.payload.PayloadParser;
import io.github.abdurazaaqmohammed.feature.rive.RiveSupport;
import io.github.abdurazaaqmohammed.ui.database.SqliteViewerActivity;
import io.github.abdurazaaqmohammed.feature.system.SystemImageEngine;
import io.github.abdurazaaqmohammed.ui.system.SystemImageMountManager;
import io.github.abdurazaaqmohammed.ui.system.shell.CommandShellActivity;
import io.github.abdurazaaqmohammed.ui.webpreview.integration.WebPreviewActionHandler;
import io.github.abdurazaaqmohammed.plugins.ipc.ExternalActions;
import io.github.abdurazaaqmohammed.plugins.ipc.HookRegistry;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginContracts;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginEvents;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.abdurazaaqmohammed.re.api.ReContract;
import io.github.abdurazaaqmohammed.re.api.ReGateway;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.re.api.ReHost;
import io.github.abdurazaaqmohammed.ui.common.ArchivePasswordPrompt;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.files.ChecksumDialogs;
import io.github.abdurazaaqmohammed.ui.viewer.image.DrawablePreviewDialog;
import io.github.abdurazaaqmohammed.ui.editor.hex.HexEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.html.HtmlViewerActivity;
import io.github.abdurazaaqmohammed.ui.editor.markdown.MarkdownOpeningDialog;
import io.github.abdurazaaqmohammed.ui.editor.markdown.MarkdownPreviewActivity;
import io.github.abdurazaaqmohammed.ui.editor.text.PagedTextEditorActivity;
import io.github.abdurazaaqmohammed.ui.viewer.image.StickerPreviewDialog;
import io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity;
import io.github.abdurazaaqmohammed.ui.apk.ApkToolsHandler;
import io.github.abdurazaaqmohammed.ui.main.FileOperationsHelper;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.util.archive.ArchiveUtil;
import io.github.abdurazaaqmohammed.util.archive.SplitArchiveUtil;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import io.github.abdurazaaqmohammed.util.archive.ZipProgressPump;
import io.github.abdurazaaqmohammed.util.hash.HashUtil;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.ZipTransferControl;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ColorUtil;
import io.github.abdurazaaqmohammed.util.text.MarkdownHtmlRenderer;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.util.misc.PackageMetaCache;
import io.github.abdurazaaqmohammed.util.misc.StickerUtil;
import io.github.abdurazaaqmohammed.util.text.FileSize;
import io.github.abdurazaaqmohammed.util.text.MimeUtil;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;
import io.github.abdurazaaqmohammed.utils.LegacyUtils;




import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import com.google.android.material.textfield.TextInputEditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

import java.nio.charset.StandardCharsets;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;


import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.exception.ZipException;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.CompressionLevel;
import net.lingala.zip4j.model.enums.CompressionMethod;


import org.apache.commons.io.FilenameUtils;
import org.w3c.dom.Document;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;
import io.github.abdurazaaqmohammed.ui.reader.book.UnifiedReaderActivity;
import io.github.abdurazaaqmohammed.ui.reader.office.OfficeReaderActivity;
import io.github.abdurazaaqmohammed.ui.viewer.rive.RiveViewerActivity;

/**
 * File-open workflows extracted from MainFilesArrayAdapter:
 * click dispatch, open-with, font/XML/signature viewers, root-aware
 * staging, split-APK and ARSC menus.
 */
public class FileOpener {

    private final MainActivity context;
    private final DialogUtil dialogUtil;
    private final boolean pane1;
    private final ApkToolsHandler apkTools;
    private final ChecksumDialogs checksumDialogs;
    private final FileOperationsHelper fileOps;

    public FileOpener(MainActivity context,
                      DialogUtil dialogUtil, boolean pane1,
                      ApkToolsHandler apkTools,
                      ChecksumDialogs checksumDialogs,
                      FileOperationsHelper fileOps) {
        this.context = context;
        this.dialogUtil = dialogUtil;
        this.pane1 = pane1;
        this.apkTools = apkTools;
        this.checksumDialogs = checksumDialogs;
        this.fileOps = fileOps;
    }

    private void feedback(CharSequence message) {
        if (context == null || context.isFinishing() || context.isDestroyed()) return;
        MpFeedback.show(context, message, context.findViewById(R.id.bottomBar));
    }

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

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(context.getString(resId));
    }

    public interface ReadableCallback {
        void onReady(File readable) throws Exception;
    }

    public void openWithForFile(File file, String fileName) {
        if (file != null && !file.isDirectory() && !ArchiveBrowseUtil.isBrowsable(file)) {
            context.recordOpenedFileHistory(pane1, file);
        }
        if (fileName != null && FileUtils.matchExt("." + FilenameUtils.getExtension(fileName).toLowerCase(Locale.ROOT), FileUtils.IMAGE_EXTS)) {
            withReadableCopy(file, readable -> {
                if (StickerUtil.isLottieSticker(readable)) {
                    StickerPreviewDialog.show(context, readable);
                } else {
                    context.openImageViewer(readable.getPath());
                }
            });
            return;
        }
        if (fileName != null && ApkIconHelper.isApkArchiveName(fileName)) {
            if (apkTools != null) {
                apkTools.showApkInfoDialog(file, fileName);
                return;
            }
        }
        if (FileUtils.isElf(fileName) || FileUtils.isElfFile(file)) {
            withReadableCopy(file, readable -> openElfFileDefault(readable, fileName, file));
            return;
        }
        if (isClassFileName(fileName)) {
            openClassViewer(file, fileName);
            return;
        }
        showOpenWithDialog(file, fileName);
    }

    public void openWithForFile(File file, String fileName, File zipFile, String zipEntryPath) {
        if (fileName != null && FileUtils.matchExt("." + FilenameUtils.getExtension(fileName).toLowerCase(Locale.ROOT), FileUtils.IMAGE_EXTS)) {
            withReadableCopy(file, readable -> {
                if (StickerUtil.isLottieSticker(readable)) {
                    StickerPreviewDialog.show(context, readable);
                } else if (zipFile != null && zipEntryPath != null) {
                    context.openImageViewer(readable.getPath(), zipFile, zipEntryPath);
                } else {
                    context.openImageViewer(readable.getPath());
                }
            });
            return;
        }
        if (fileName != null && ApkIconHelper.isApkArchiveName(fileName)) {
            if (apkTools != null) {
                if (zipFile != null && zipEntryPath != null) {
                    context.noteArchiveParent(file, zipFile, zipEntryPath);
                }
                apkTools.showApkInfoDialog(file, fileName);
                return;
            }
        }
        if (FileUtils.isElf(fileName) || FileUtils.isElfFile(file)) {
            withReadableCopy(file, readable ->
                    showElfOptionsDialog(readable, fileName, file, zipFile, zipEntryPath));
            return;
        }
        String lowerCheck = fileName != null ? fileName.toLowerCase(Locale.ROOT) : "";
        if (("payload.bin".equals(lowerCheck) || lowerCheck.endsWith(".bin") || lowerCheck.endsWith(".payload")) && PayloadParser.isPayload(file)) {
            io.github.abdurazaaqmohammed.ui.payload.PayloadDialog.showForPayload(context, file, pane1);
            return;
        }
        if (isClassFileName(fileName)) {
            openClassViewer(file, fileName, zipFile, zipEntryPath);
            return;
        }
        String ext = fileName == null ? "" : "." + FilenameUtils.getExtension(fileName).toLowerCase(Locale.ROOT);
        ArchiveBrowseUtil.ArchiveType archiveType = file != null ? ArchiveBrowseUtil.detectArchiveType(file) : ArchiveBrowseUtil.ArchiveType.NONE;
        boolean isTrueArchiveContainer = archiveType == ArchiveBrowseUtil.ArchiveType.ZIP
                || archiveType == ArchiveBrowseUtil.ArchiveType.SEVEN_Z
                || archiveType == ArchiveBrowseUtil.ArchiveType.RAR
                || archiveType == ArchiveBrowseUtil.ArchiveType.TAR
                || archiveType == ArchiveBrowseUtil.ArchiveType.CPIO
                || archiveType == ArchiveBrowseUtil.ArchiveType.AR;
        if (zipFile != null && file != null && file.isFile()
                && isTrueArchiveContainer
                && !".epub".equals(ext)
                && !".tgs".equals(ext)
                && !isOfficeDocumentExt(ext)) {
            if (zipEntryPath != null) {
                context.noteArchiveParent(file, zipFile, zipEntryPath);
            }
            context.loadZipFolderInPane(file, "", pane1, true);
            notifyFileOpened(file);
            return;
        }
        showOpenWithDialog(file, fileName, zipFile, zipEntryPath);
    }

    public void showOpenWithDialog(File file, String fileName) {
        try {
            context.clearGreen(pane1);
        } catch (Exception ignored) {}
        showOpenWithDialog(file, fileName, null, null);
    }

    /**
     * @param zipFile       the archive a {@code file} was staged from, or null for normal files
     * @param zipEntryPath  the entry path inside {@code zipFile}, or null
     */
    public void showOpenWithDialog(File file, String fileName, File zipFile, String zipEntryPath) {
        showOpenWithDialog(file, fileName, zipFile, zipEntryPath, null);
    }

    public void showOpenWithDialog(File file, String fileName, File zipFile, String zipEntryPath, File originalFile) {
        if (file == null) {
            feedback(R.string.cannot_open_item);
            return;
        }
        final List<OpenWithOrder.Option> visibleOptions = new ArrayList<>();
        final List<String> actionIds = new ArrayList<>();
        final List<String> actionNames = new ArrayList<>();
        final List<Integer> actionIcons = new ArrayList<>();

        final float density = context.getResources().getDisplayMetrics().density;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        final int onSurfaceColor = MaterialColors.getColor(dialogContext,
                com.google.android.material.R.attr.colorOnSurface, android.graphics.Color.BLACK);

        TypedValue rippleTv = new TypedValue();
        final boolean hasRipple = dialogContext.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, rippleTv, true);

        final AlertDialog[] dialogRef = new AlertDialog[1];

        RecyclerView gridView = new RecyclerView(dialogContext) {
            @Override
            protected void onMeasure(int widthSpec, int heightSpec) {
                int maxH = (int) (dialogContext.getResources().getDisplayMetrics().heightPixels * 0.70f);
                int mode = MeasureSpec.getMode(heightSpec);
                int size = MeasureSpec.getSize(heightSpec);
                if (mode == MeasureSpec.UNSPECIFIED || size > maxH) {
                    heightSpec = MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST);
                }
                super.onMeasure(widthSpec, heightSpec);
            }
        };
        gridView.setLayoutManager(new GridLayoutManager(dialogContext, 3));
        gridView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        gridView.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        int gridHPad = (int) (12 * density + 0.5f);
        int gridVPad = (int) (4 * density + 0.5f);
        gridView.setPadding(gridHPad, gridVPad, gridHPad, gridVPad);
        gridView.setClipToPadding(false);
        gridView.setBackgroundColor(Color.TRANSPARENT);

        class TileHolder extends RecyclerView.ViewHolder {
            final ImageView icon;
            final TextView label;

            TileHolder(View itemView, ImageView icon, TextView label) {
                super(itemView);
                this.icon = icon;
                this.label = label;
            }
        }

        RecyclerView.Adapter<TileHolder> gridAdapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public TileHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                LinearLayout item = new LinearLayout(dialogContext);
                item.setLayoutParams(new RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                item.setOrientation(LinearLayout.VERTICAL);
                item.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
                int tileHPad = (int) (6 * density + 0.5f);
                int tileVPad = (int) (8 * density + 0.5f);
                item.setPadding(tileHPad, tileVPad, tileHPad, tileVPad);
                if (hasRipple) item.setBackgroundResource(rippleTv.resourceId);
                item.setClickable(true);
                item.setFocusable(true);
                item.setMinimumHeight((int) (48 * density + 0.5f));

                ImageView iconView = new ImageView(dialogContext);
                int iconSize = (int) (40 * density + 0.5f);
                iconView.setLayoutParams(new LinearLayout.LayoutParams(iconSize, iconSize));

                TextView labelView = new TextView(dialogContext);
                LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                labelLp.topMargin = (int) (4 * density + 0.5f);
                labelView.setLayoutParams(labelLp);
                labelView.setTextSize(12);
                labelView.setGravity(Gravity.CENTER_HORIZONTAL);
                labelView.setMaxLines(2);
                labelView.setEllipsize(TextUtils.TruncateAt.END);
                labelView.setTextColor(onSurfaceColor);
                AppFont.applyTo(labelView);

                item.addView(iconView);
                item.addView(labelView);

                TileHolder holder = new TileHolder(item, iconView, labelView);
                item.setOnClickListener(v -> {
                    int pos = holder.getBindingAdapterPosition();
                    if (pos < 0 || pos >= actionIds.size()) return;
                    if (dialogRef[0] != null) dialogRef[0].dismiss();
                    try {
                        runBuiltinTool(actionIds.get(pos), file, fileName, zipFile, zipEntryPath, originalFile);
                    } catch (Exception e) {
                        new ErrorUtil(context).showError(e);
                    }
                });
                item.setOnLongClickListener(v -> {
                    int pos = holder.getBindingAdapterPosition();
                    if (pos < 0 || pos >= actionIds.size()) return true;
                    String key = builtinDefaultKey(fileName);
                    AppSettingsPrefsPort longPrefs = ServiceLocator.get().appSettingsPrefs();
                    String current = longPrefs.getString(key, null);
                    String id = actionIds.get(pos);
                    boolean isDef = id.equals(current);
                    PopupMenus.show(v,
                            menu -> menu.add(context.getString(
                                    isDef ? R.string.clear_default : R.string.set_as_default)),
                            menuItem -> {
                                if (isDef) longPrefs.remove(key);
                                else longPrefs.putString(key, id);
                                notifyDataSetChanged();
                                return true;
                            });
                    return true;
                });
                return holder;
            }

            @Override
            public void onBindViewHolder(@NonNull TileHolder holder, int position) {
                holder.icon.setImageResource(actionIcons.get(position));
                if (holder.icon.getDrawable() != null) {
                    holder.icon.getDrawable().mutate();
                    ColorUtil.changeImageColor(holder.icon.getDrawable(), onSurfaceColor);
                }
                String defId = ServiceLocator.get().appSettingsPrefs()
                        .getString(builtinDefaultKey(fileName), null);
                String label = actionNames.get(position);
                if (defId != null && defId.equals(actionIds.get(position))) label += " ✓";
                holder.label.setText(label);
                holder.itemView.setContentDescription(actionNames.get(position));
            }

            @Override
            public int getItemCount() {
                return actionIds.size();
            }
        };

        Runnable populateOptions = () -> {
            visibleOptions.clear();
            visibleOptions.addAll(OpenWithOrder.visibleOptions(context));
            actionIds.clear();
            actionNames.clear();
            actionIcons.clear();
            for (OpenWithOrder.Option opt : visibleOptions) {
                if (OpenWithOrder.BUILTIN_DEX_COMPARE.equals(opt.id) && !isCompareDiffName(fileName)) continue;
                actionIds.add(opt.id);
                actionNames.add(context.getString(opt.labelRes));
                actionIcons.add(opt.iconRes);
            }
            gridAdapter.notifyDataSetChanged();
        };
        populateOptions.run();
        gridView.setAdapter(gridAdapter);

        LinearLayout header = new LinearLayout(dialogContext);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding((int) (24 * density), (int) (16 * density), (int) (12 * density), (int) (8 * density));

        TextView titleView = new TextView(dialogContext);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleView.setLayoutParams(titleLp);
        titleView.setText(context.rss.getString(R.string.open_with) + ": " + fileName);
        titleView.setTextSize(16);
        titleView.setTypeface(titleView.getTypeface(), Typeface.BOLD);
        AppFont.applyTo(titleView);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.START);
        titleView.setTextColor(onSurfaceColor);
        header.addView(titleView);

        android.widget.ImageButton editButton = new android.widget.ImageButton(dialogContext);
        int btnSize = (int) (48 * density + 0.5f);
        int btnPad = (int) (12 * density + 0.5f);
        editButton.setLayoutParams(new LinearLayout.LayoutParams(btnSize, btnSize));
        editButton.setPadding(btnPad, btnPad, btnPad, btnPad);
        TypedValue bgTv = new TypedValue();
        dialogContext.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, bgTv, true);
        editButton.setBackgroundResource(bgTv.resourceId);
        editButton.setImageResource(R.drawable.edit_24px);
        editButton.setContentDescription(context.getString(R.string.edit));
        ColorUtil.changeImageColor(editButton.getDrawable(), onSurfaceColor);
        editButton.setOnClickListener(v -> OpenWithOrder.showCustomizer(context, populateOptions));
        header.addView(editButton);

        LinearLayout content = new LinearLayout(dialogContext);
        content.setOrientation(LinearLayout.VERTICAL);

        int mimeHPad = (int) (24 * density + 0.5f);
        LinearLayout mimeHeader = new LinearLayout(dialogContext);
        mimeHeader.setOrientation(LinearLayout.VERTICAL);
        mimeHeader.setPadding(mimeHPad, 0, mimeHPad, (int) (4 * density + 0.5f));

        TextView reportedView = new TextView(dialogContext);
        reportedView.setTextSize(12);
        AppFont.applyTo(reportedView);
        TextView actualView = new TextView(dialogContext);
        actualView.setTextSize(12);
        AppFont.applyTo(actualView);
        mimeHeader.addView(reportedView);
        mimeHeader.addView(actualView);
        String initialReported = null;
        try {
            initialReported = MimeUtil.getReportedMimeType(context, file);
            reportedView.setText(context.getString(R.string.reported_mime) + ": " + initialReported);
        } catch (Exception ignored) {
        }
        AppSettingsPrefsPort openWithPrefs = ServiceLocator.get().appSettingsPrefs();
        boolean initialUseActual = openWithPrefs.contains(PREF_OPEN_WITH_USE_ACTUAL_MIME)
                ? openWithPrefs.getBoolean(PREF_OPEN_WITH_USE_ACTUAL_MIME, false)
                : MimeUtil.shouldAutoDetectMime(initialReported, fileName);
        com.google.android.material.materialswitch.MaterialSwitch useActualSwitch =
                MpFields.switchControl(dialogContext,
                        dialogContext.getString(R.string.use_actual_mime), initialUseActual,
                        isChecked -> openWithPrefs.putBoolean(PREF_OPEN_WITH_USE_ACTUAL_MIME, isChecked));
        mimeHeader.addView(useActualSwitch);
        content.addView(mimeHeader);
        content.addView(gridView);
        AppExecutors.io().execute(() -> {
            String real = MimeUtil.getRealMimeType(file);
            context.handler.post(() -> {
                try {
                    actualView.setText(context.getString(R.string.real_mime) + ": " + (real != null ? real : "—"));
                } catch (Exception ignored) {
                }
            });
        });

        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setCustomTitle(header)
                .setView(content)
                .setNeutralButton(context.rss.getString(R.string.more), (d, w) -> withReadableCopy(file,
                        readable -> showAppsForMime(readable, fileName, useActualSwitch.isChecked()))));
        dialogRef[0] = dialog;
    }

    private static final String PREF_OPEN_WITH_USE_ACTUAL_MIME = "openwith_use_actual_mime";

    private static String defaultAppKey(String mime) {
        return MimeUtil.defaultAppKey(mime);
    }

    private static final String BUILTIN_TEXT = OpenWithOrder.BUILTIN_TEXT;
    private static final String BUILTIN_PAGED_TEXT = OpenWithOrder.BUILTIN_PAGED_TEXT;
    private static final String BUILTIN_ARCHIVE = OpenWithOrder.BUILTIN_ARCHIVE;
    private static final String BUILTIN_IMAGE = OpenWithOrder.BUILTIN_IMAGE;
    private static final String BUILTIN_IMAGE_EDITOR = OpenWithOrder.BUILTIN_IMAGE_EDITOR;
    private static final String BUILTIN_HEX = OpenWithOrder.BUILTIN_HEX;
    private static final String BUILTIN_MEDIA = OpenWithOrder.BUILTIN_MEDIA;
    private static final String BUILTIN_APK = OpenWithOrder.BUILTIN_APK;
    private static final String BUILTIN_DEX = OpenWithOrder.BUILTIN_DEX;
    private static final String BUILTIN_FONT = OpenWithOrder.BUILTIN_FONT;
    private static final String BUILTIN_PDF = OpenWithOrder.BUILTIN_PDF;
    private static final String BUILTIN_READER = OpenWithOrder.BUILTIN_READER;
    private static final String BUILTIN_OFFICE = OpenWithOrder.BUILTIN_OFFICE;
    private static final String BUILTIN_HTML = OpenWithOrder.BUILTIN_HTML;
    private static final String BUILTIN_ARSC = OpenWithOrder.BUILTIN_ARSC;
    private static final String BUILTIN_XML = OpenWithOrder.BUILTIN_XML;
    private static final String BUILTIN_SIG = OpenWithOrder.BUILTIN_SIG;
    private static final String BUILTIN_DRAWABLE = OpenWithOrder.BUILTIN_DRAWABLE;
    private static final String BUILTIN_SQLITE = OpenWithOrder.BUILTIN_SQLITE;
    private static final String BUILTIN_NATIVE_RE = OpenWithOrder.BUILTIN_NATIVE_RE;
    private static final String BUILTIN_SO_EDITOR = OpenWithOrder.BUILTIN_SO_EDITOR;
    private static final String BUILTIN_BOOT = OpenWithOrder.BUILTIN_BOOT;
    private static final String BUILTIN_CLASS = OpenWithOrder.BUILTIN_CLASS;
    private static final String BUILTIN_DEX_COMPARE = OpenWithOrder.BUILTIN_DEX_COMPARE;

    public static boolean isCompareDiffName(String fileName) {
        return OpenTargetRules.isCompareDiffName(fileName);
    }

    private static boolean isCompareDiffContent(File file) {
        if (file == null || !file.isFile() || !appReadable(file)) return false;
        try {
            return ArchiveBrowseUtil.isZipLike(file)
                    && MimeUtil.MIME_DEX_COMPARE.equals(MimeUtil.getRealMimeType(file));
        } catch (Exception ignored) {
            return false;
        }
    }

    private void openCompareDex(File file) {
        withReadableCopy(file, readable -> {
            Intent compareIntent = ReGatewayHolder.gateway().compareDexIntent(context, readable);
            if (compareIntent != null) context.startActivity(compareIntent);
            notifyFileOpened(readable);
        });
    }

    private static String builtinDefaultKey(String fileName) {
        return OpenTargetRules.builtinDefaultKey(fileName);
    }

    private void runBuiltinTool(String id, File file, String fileName, File zipFile, String zipEntryPath) {
        runBuiltinTool(id, file, fileName, zipFile, zipEntryPath, null);
    }

    /**
     * Saved-default path only. When the remembered tool does not claim the
     * file extension natively, ask before running: confirm opens, cancel
     * aborts. Manual picks from the dialog never ask.
     */
    private void confirmThenRun(String id, File file, String fileName,
                                File zipFile, String zipEntryPath) {
        OpenWithOrder.Option option = OpenWithOrder.optionById(id);
        String ext = fileName == null ? ""
                : FilenameUtils.getExtension(fileName).toLowerCase(Locale.ROOT);
        if (option == null || option.supports(ext)) {
            runBuiltinTool(id, file, fileName, zipFile, zipEntryPath);
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        builder.setTitle(context.rss.getString(R.string.office_may_fail))
                .setMessage(context.rss.getString(R.string.office_may_fail)
                        + "\n" + fileName)
                .setPositiveButton(context.rss.getString(R.string.office_may_fail_proceed),
                        (dialog, which) -> runBuiltinTool(id, file, fileName, zipFile, zipEntryPath))
                .setNegativeButton(android.R.string.cancel, null);
        DialogUtil.showHorizontal(builder);
    }

    private void runBuiltinTool(String id, File file, String fileName, File zipFile,
                                String zipEntryPath, File originalFile) {
        boolean hasOriginalAlias = zipFile == null && originalFile != null && file != null
                && !originalFile.getAbsolutePath().equals(file.getAbsolutePath());
        switch (id) {
            case BUILTIN_TEXT:
                if (hasOriginalAlias) {
                    openTextEditorWithOriginal(file, originalFile);
                    return;
                }
                if (file == null || !file.isFile()) {
                    feedback(R.string.cannot_open_item);
                    return;
                }
                openTextEditor(file, zipFile, zipEntryPath);
                return;
            case BUILTIN_PAGED_TEXT:
                if (file == null || !file.isFile()) {
                    feedback(R.string.cannot_open_item);
                    return;
                }
                if (zipFile != null && zipEntryPath != null) {
                    // Archive entries have no writable path to stream back to;
                    // the tabbed editor handles its own staged write-back.
                    openTextEditor(file, zipFile, zipEntryPath);
                    return;
                }
                withReadableCopy(file, readable -> {
                    File original = hasOriginalAlias ? originalFile : file;
                    openPagedTextEditor(readable, original);
                    notifyFileOpened(readable);
                });
                return;
            case BUILTIN_ARCHIVE:
                if (file == null || !file.isFile()) return;
                withReadableCopy(file, readable -> {
                    if (zipFile != null && zipEntryPath != null)
                        context.noteArchiveParent(readable, zipFile, zipEntryPath);
                    context.loadZipFolderInPane(readable, "", pane1, true);
                    notifyFileOpened(readable);
                });
                return;
            case BUILTIN_IMAGE:
                if (file == null) return;
                withReadableCopy(file, readable -> {
                    if (zipFile != null && zipEntryPath != null) {
                        context.openImageViewer(readable.getAbsolutePath(), zipFile, zipEntryPath);
                    } else {
                        context.openImageViewer(readable.getAbsolutePath());
                    }
                    notifyFileOpened(readable);
                });
                return;
            case BUILTIN_IMAGE_EDITOR:
                if (file == null) return;
                withReadableCopy(file, readable -> {
                    io.github.abdurazaaqmohammed.ui.viewer.ImageEditActivity.sessionPath = readable.getAbsolutePath();
                    context.startActivity(new Intent(context,
                            io.github.abdurazaaqmohammed.ui.viewer.ImageEditActivity.class));
                    notifyFileOpened(readable);
                });
                return;
            case BUILTIN_HEX:
                if (hasOriginalAlias) {
                    openHexEditorWithOriginal(file, originalFile);
                    return;
                }
                if (file == null || !file.isFile()) {
                    feedback(R.string.cannot_open_item);
                    return;
                }
                openHexEditorRootAware(file, zipFile, zipEntryPath);
                return;
            case BUILTIN_MEDIA:
                if (file == null) return;
                withReadableCopy(file, readable -> {
                    context.playMediaFile(readable.getAbsolutePath());
                    notifyFileOpened(readable);
                });
                return;
            case BUILTIN_APK: {
                if (file == null) return;
                withReadableCopy(file, readable -> {
                    if (!ArchiveBrowseUtil.isBrowsable(readable)) {
                        feedback(R.string.not_an_apk);
                        return;
                    }
                    if (zipFile != null && zipEntryPath != null) {
                        context.noteArchiveParent(readable, zipFile, zipEntryPath);
                    }
                    if (apkTools != null) apkTools.showApkInfoDialog(readable, fileName);
                    else openWithDefaultOrDialog(readable, fileName);
                    notifyFileOpened(readable);
                });
                return;
            }
            case BUILTIN_DEX:
                if (file == null) return;
                withReadableCopy(file, readable -> {
                    io.github.abdurazaaqmohammed.re.api.DexToolsFacade dt = ReGatewayHolder.gateway()
                            .newDexTools(context, (ReHost) context, pane1, this::openWithForFile);
                    if (ArchiveBrowseUtil.isBrowsable(readable)) {
                        dt.openDexPlusInZip(readable, null);
                    } else {
                        ArrayList<String> single = new ArrayList<>();
                        single.add(readable.getAbsolutePath());
                        dt.openDexPlusFiles(single, null, zipFile, zipEntryPath, false);
                    }
                    notifyFileOpened(readable);
                });
                return;
            case BUILTIN_FONT:
                if (file == null) return;
                withReadableCopy(file, readable -> {
                    showFontPreview(readable, fileName);
                    notifyFileOpened(readable);
                });
                return;
            case BUILTIN_PDF:
                if (file == null) return;
                withReadableCopy(file, readable -> {
                    showPdfViewer(readable, fileName);
                    notifyFileOpened(readable);
                });
                return;
            case BUILTIN_READER:
                if (file == null) return;
                withReadableCopy(file, readable -> {
                    showUnifiedReader(readable, fileName);
                    notifyFileOpened(readable);
                });
                return;
            case BUILTIN_OFFICE:
                if (file == null) return;
                withReadableCopy(file, readable -> {
                    showOfficeReader(readable, fileName);
                    notifyFileOpened(readable);
                });
                return;
            case BUILTIN_HTML:
                if (file == null) return;
                withReadableCopy(file, readable -> {
                    showHtmlViewer(readable, fileName);
                    notifyFileOpened(readable);
                });
                return;
            case BUILTIN_ARSC:
                if (file == null) return;
                withReadableCopy(file, readable -> {
                    showArscOpenWith(readable, null, "resources.arsc", file.getAbsolutePath());
                    notifyFileOpened(readable);
                });
                return;
            case BUILTIN_XML:
                if (file == null) return;
                withReadableCopy(file, readable -> {
                    showXmlFunctions(readable, fileName);
                    notifyFileOpened(readable);
                });
                return;
            case BUILTIN_SIG:
                if (file == null) return;
                withReadableCopy(file, readable -> {
                    importSignature(readable, fileName);
                    notifyFileOpened(readable);
                });
                return;
            case BUILTIN_DRAWABLE:
                if (file == null) return;
                if (zipFile != null && zipEntryPath != null) {
                    DrawablePreviewDialog.show(context, zipFile, zipEntryPath);
                } else {
                    withReadableCopy(file, readable -> DrawablePreviewDialog.showFile(context, readable));
                }
                notifyFileOpened(file);
                return;
            case BUILTIN_SQLITE:
                if (file == null) return;
                openSqliteViewer(file);
                notifyFileOpened(file);
                return;
            case BUILTIN_NATIVE_RE:
                if (file == null) return;
                withReadableCopy(file, readable -> {
                    if (isValidElfFile(readable)) {
                        openNativeRe(readable, originalFile != null ? originalFile : file,
                                zipFile, zipEntryPath);
                    } else {
                        feedback(R.string.cannot_open_item);
                    }
                });
                return;
            case BUILTIN_SO_EDITOR:
                if (file == null) return;
                withReadableCopy(file, readable -> {
                    if (isValidElfFile(readable)) {
                        openSoEditor(readable, originalFile != null ? originalFile : file,
                                zipFile, zipEntryPath);
                    } else {
                        feedback(R.string.cannot_open_item);
                    }
                });
                return;
            case BUILTIN_BOOT:
                if (file == null) return;
                withReadableCopy(file, readable -> {
                    if (BootImageEngine.isBootImage(readable)) {
                        BootInspectManager.openBootImage(context, readable, pane1);
                        notifyFileOpened(readable);
                    } else {
                        feedback(R.string.cannot_open_item);
                    }
                });
                return;
            case BUILTIN_CLASS:
                if (file == null) return;
                openClassViewer(file, fileName, zipFile, zipEntryPath);
                return;
            case BUILTIN_DEX_COMPARE:
                if (file == null) return;
                openCompareDex(file);
                return;
            default:
                return;
        }
    }

    /**
     * App databases often have no extension ("settings", "user"), so an
     * extension-only check hides the advertised editor exactly where users
     * need it. Anything inside an app's databases/ folder is a DB candidate;
     * SQLite journal sidecars are not.
     */
    private static boolean isDatabaseFile(File file, String name) {
        if (file == null || name == null) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith("-wal") || lower.endsWith("-shm") || lower.endsWith("-journal")) return false;
        return file.getAbsolutePath().replace('\\', '/').contains("/databases/");
    }

    private void openSqliteViewer(File file) {
        withReadableCopy(file, readable -> {
            if (readable == null || !readable.isFile()) {
                feedback(R.string.cannot_open_item);
                return;
            }
            DatabaseOpen.openFile(context, readable, file);
        });
    }

    private boolean tryRunBuiltinDefault(File file, String fileName) {
        return tryRunBuiltinDefault(file, fileName, null, null);
    }

    /** Built-in extension overrides keep the archive context for editor write-back. */
    private boolean tryRunBuiltinDefault(File file, String fileName, File zipFile, String zipEntryPath) {
        if (file == null || fileName == null) return false;
        String key = builtinDefaultKey(fileName);
        String def = ServiceLocator.get().appSettingsPrefs().getString(key, null);
        if (def == null) return false;
        if (isCompareDiffName(fileName) && BUILTIN_ARCHIVE.equals(def)) {
            ServiceLocator.get().appSettingsPrefs().remove(key);
            return false;
        }
        switch (def) {
            case BUILTIN_TEXT:
            case BUILTIN_ARCHIVE:
            case BUILTIN_IMAGE:
            case BUILTIN_IMAGE_EDITOR:
            case BUILTIN_HEX:
            case BUILTIN_MEDIA:
            case BUILTIN_APK:
            case BUILTIN_DEX:
            case BUILTIN_FONT:
            case BUILTIN_PDF:
            case BUILTIN_READER:
            case BUILTIN_OFFICE:
            case BUILTIN_HTML:
            case BUILTIN_ARSC:
            case BUILTIN_XML:
            case BUILTIN_SIG:
            case BUILTIN_DRAWABLE:
            case BUILTIN_SQLITE:
            case BUILTIN_NATIVE_RE:
            case BUILTIN_SO_EDITOR:
            case BUILTIN_BOOT:
            case BUILTIN_DEX_COMPARE:
                confirmThenRun(def, file, fileName, zipFile, zipEntryPath);
                return true;
            default:
                ServiceLocator.get().appSettingsPrefs().remove(key);
                return false;
        }
    }

    private void launchAppForMime(ResolveInfo info, Uri uri, String mime) {
        Intent intent = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setClipData(ClipData.newRawUri(uri.toString(), uri));
        intent.setClassName(info.activityInfo.packageName, info.activityInfo.name);
        context.startActivity(intent);
    }

    /**
     * Launches the user's saved external default (Open with → long-press →
     * Set as default) for {@code mime} straight on its saved component, with
     * the read grant and ClipData the target needs for the content URI. Only
     * a genuinely unavailable target (uninstalled app or a malformed entry)
     * clears the stale default; any unrelated launch failure keeps it and
     * lets the caller fall back safely.
     */
    private boolean tryLaunchDefaultApp(Uri uri, String mime) {
        if (mime == null || uri == null) return false;
        AppSettingsPrefsPort prefs = ServiceLocator.get().appSettingsPrefs();
        String def = prefs.getString(defaultAppKey(mime), null);
        if (def == null) return false;
        ComponentName cn = ComponentName.unflattenFromString(def);
        if (cn == null) {
            prefs.remove(defaultAppKey(mime));
            return false;
        }
        try {
            Intent launch = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, mime)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    .setComponent(cn);
            launch.setClipData(ClipData.newRawUri(uri.toString(), uri));
            context.startActivity(launch);
            return true;
        } catch (ActivityNotFoundException e) {
            prefs.remove(defaultAppKey(mime));
            return false;
        } catch (Exception e) {
            // SecurityException and friends: the default may still be valid in
            // another context, so keep it and fall back.
            return false;
        }
    }

    /**
     * Probes the MIME types the external default app could be registered under
     * (the app-reported one, then the sniffed and content-detected ones) and
     * launches the user's external default (Open with → More → long-press →
     * Set as default), if any. {@code logicalName} is the name the user
     * clicked, which may differ from the staged copy's name (a
     * {@code foo.pdf.bak} dispatch probes {@code foo.pdf}). Returns true when
     * one matched and was launched.
     */
    private boolean tryLaunchExternalDefault(Uri uri, File readable, String logicalName) {
        String actionMime = MimeUtil.getMimeTypeForAction(context, readable, logicalName);
        if (actionMime == null) actionMime = "application/octet-stream";
        if (tryLaunchDefaultApp(uri, actionMime)) {
            notifyFileOpened(readable);
            return true;
        }
        try {
            String real = MimeUtil.getRealMimeType(readable);
            if (real != null && !real.equals(actionMime) && tryLaunchDefaultApp(uri, real)) {
                notifyFileOpened(readable);
                return true;
            }
            String reported = MimeUtil.getReportedMimeType(context, readable, logicalName);
            if (reported != null && !reported.equals(actionMime) && (real == null || !reported.equals(real)) && tryLaunchDefaultApp(uri, reported)) {
                notifyFileOpened(readable);
                return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    /** Content URI through the app's FileProvider, or null when unusable. */
    private Uri fileProviderUri(File file) {
        try {
            return FileProvider.getUriForFile(context, context.getPackageName() + ".provider", file);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Shared automatic-open path used by the normal file click and by archive
     * entry taps (via {@link #openZipEntryWithDefault}): the built-in
     * extension override wins first (run with the archive context when one is
     * given), then a saved external MIME default is launched from a readable
     * staged copy, and only when neither applies does {@code fallback} run the
     * ordinary dispatch. When no saved external default exists for any of the
     * file's MIME candidates, no staged copy is made at all, so plain local
     * files dispatch exactly as they did before. The fallback keeps the
     * original {@code file} reference so writeback context is preserved.
     */
    public void openWithSavedDefaults(File file, String fileName,
                                      File zipFile, String zipEntryPath, Runnable fallback) {
        if (file == null || fileName == null) {
            if (fallback != null) fallback.run();
            return;
        }
        if (tryRunBuiltinDefault(file, fileName, zipFile, zipEntryPath)) return;
        if (!hasSavedExternalDefault(file, fileName)) {
            if (fallback != null) fallback.run();
            return;
        }
        withReadableCopy(file, readable -> {
            Uri uri = fileProviderUri(readable);
            if (uri == null || !tryLaunchExternalDefault(uri, readable, MimeUtil.logicalDisplayName(fileName))) {
                if (fallback != null) fallback.run();
            }
        });
    }

    public void openWithSavedDefaults(File file, String fileName, Runnable fallback) {
        openWithSavedDefaults(file, fileName, null, null, fallback);
    }

    /**
     * Automatic saved-default handling for an archive entry tap, callable from
     * DexTools: resolves the built-in default with the archive context, then
     * the saved external MIME default for {@code name}, and only then runs
     * {@code fallback} (the caller's own open-with dispatch).
     */
    public void openZipEntryWithDefault(File staged, String name, File archive, String entry, Runnable fallback) {
        openWithSavedDefaults(staged, name, archive, entry, fallback);
    }

    /**
     * Cheap gate before the expensive staged copy: only stage and read the
     * file when a saved external default could actually apply to one of the
     * MIME types this file resolves under (its extension-derived type, its
     * sniffed type, or the unknown-type catch-all).
     */
    private boolean hasSavedExternalDefault(File file, String fileName) {
        UiStorePort.Store prefs = ServiceLocator.get().uiStore()
                .open(context.getPackageName() + "_preferences");
        boolean anyDefault = false;
        for (String key : prefs.getAll().keySet()) {
            if (key.startsWith("openwith_default_")) {
                anyDefault = true;
                break;
            }
        }
        if (!anyDefault) return false;
        if (isCompareDiffName(fileName)) {
            return prefs.contains(defaultAppKey(MimeUtil.MIME_DEX_COMPARE));
        }
        String byName = MimeUtil.getMimeTypeFromExtension(MimeUtil.logicalDisplayName(fileName));
        if (byName != null && prefs.contains(defaultAppKey(byName))) return true;
        if (prefs.contains(defaultAppKey("application/octet-stream"))) return true;
        if (SafFs.isSaf(file) || !file.canRead()) return true;
        String reported = MimeUtil.getReportedMimeType(context, file, MimeUtil.logicalDisplayName(fileName));
        if (reported != null && prefs.contains(defaultAppKey(reported))) return true;
        try {
            String real = MimeUtil.getRealMimeType(file);
            if (real != null && prefs.contains(defaultAppKey(real))) return true;
        } catch (Exception ignored) {
        }
        return false;
    }

    /**
     * Routes a file whose bytes look like an archive (epub, .zip and friends)
     * either to the user's chosen default app or — when none was set — into
     * MP's archive viewer, exactly as before. Built-in defaults win before
     * this method is reached; SAF/root-staged copies keep opening externally
     * because the in-app archive browser cannot write them back.
     */
    private void openArchiveOrDefault(File file, String fileName) {
        withReadableCopy(file, readable -> {
            boolean staged;
            try {
                staged = !readable.getAbsolutePath().equals(file.getAbsolutePath());
            } catch (Exception e) {
                staged = true;
            }
            Uri uri = fileProviderUri(readable);
            if (uri != null && tryLaunchExternalDefault(uri, readable, fileName)) return;
            if (staged || !ArchiveBrowseUtil.isBrowsable(readable)) {
                openWithDefaultOrDialog(readable, fileName);
                return;
            }
            openArchiveSafe(readable);
        });
    }

    public void openWithDefaultOrDialog(File file, String fileName) {
        openWithSavedDefaults(file, fileName, null, null, () -> {
            withReadableCopy(file, readable -> {
                if (fileProviderUri(readable) == null) {
                    showOpenWithDialog(readable, fileName);
                    return;
                }
                showOpenWithDialog(readable, fileName, null, null, file);
            });
        });
    }

    /**
     * Opens an archive on the usual read-dispatch. A provider-backed archive
     * only has a staged copy here, and the archive browser rewrites that copy
     * in place - edits would never reach the provider - so for SAF sources the
     * archive opens with an external app instead; the SAF pane's own Extract
     * and Compress actions cover working with it inside the app.
     */
    private void openArchiveSafe(File file) {
        if (SafFs.isSaf(file)) {
            openWithDefaultOrDialog(file, file.getName());
            return;
        }
        File target = file;
        if (SplitArchiveUtil.isRarSplit(file) || SplitArchiveUtil.isSevenZSplit(file) || SplitArchiveUtil.isZipSplit(file)) {
            File firstPart = SplitArchiveUtil.findFirstPart(file);
            if (firstPart != null && firstPart.exists()) target = firstPart;
        } else if (ArchiveBrowseUtil.detectArchiveType(file) == ArchiveBrowseUtil.ArchiveType.NONE) {
            File firstPart = SplitArchiveUtil.findFirstPart(file);
            if (firstPart != null && firstPart.exists() && ArchiveBrowseUtil.detectArchiveType(firstPart) != ArchiveBrowseUtil.ArchiveType.NONE) {
                target = firstPart;
            }
        }
        withReadableCopy(target, readable -> {
            context.loadZipFolderInPane(readable, "", pane1, true);
            notifyFileOpened(readable);
        });
    }

    private void showAppsForMime(File file, String fileName, boolean useActual) {
        String mime = useActual ? MimeUtil.getRealMimeType(file) : null;
        if (mime == null) mime = MimeUtil.getReportedMimeType(context, file);
        if (mime == null) mime = "application/octet-stream";
        showAppsForMime(file, fileName, mime);
    }

    private void showAppsForMime(File file, String fileName, String chosenMime) {
        Uri uri;
        try {
            uri = FileProvider.getUriForFile(context, context.getPackageName() + ".provider", file);
        } catch (Exception e) {
            new ErrorUtil(context).showError(e);
            return;
        }
        UiStorePort.Store prefs = ServiceLocator.get().uiStore()
                .open(context.getPackageName() + "_preferences");
        PackageManager pm = context.getPackageManager();
        List<ResolveInfo> apps = new ArrayList<>();

        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();

        LinearLayout wrapper = new LinearLayout(dialogContext);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        android.widget.ProgressBar loadingBar = new android.widget.ProgressBar(dialogContext);
        int pad = (int) (16 * dialogContext.getResources().getDisplayMetrics().density + 0.5f);
        loadingBar.setPadding(0, pad, 0, pad);
        wrapper.addView(loadingBar);

        RecyclerView list = new RecyclerView(dialogContext);
        list.setLayoutManager(new LinearLayoutManager(dialogContext));
        list.setVisibility(View.GONE);
        wrapper.addView(list);

        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(context.rss.getString(R.string.open_with) + ": " + fileName + " (" + chosenMime + ")")
                .setView(wrapper)
                .setNegativeButton(android.R.string.cancel, null));
        RecyclerView.Adapter<RecyclerView.ViewHolder> adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                LinearLayout row = new LinearLayout(dialogContext);
                row.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                int rowPad = (int) (12 * dialogContext.getResources().getDisplayMetrics().density + 0.5f);
                row.setPadding(rowPad, rowPad, rowPad, rowPad);
                row.setMinimumHeight((int) (48 * dialogContext.getResources().getDisplayMetrics().density + 0.5f));
                ImageView icon = new ImageView(dialogContext);
                int s = (int) (40 * dialogContext.getResources().getDisplayMetrics().density + 0.5f);
                icon.setLayoutParams(new LinearLayout.LayoutParams(s, s));
                LinearLayout texts = new LinearLayout(dialogContext);
                texts.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                tp.leftMargin = rowPad;
                TextView name = new TextView(dialogContext);
                name.setTextSize(15);
                AppFont.applyTo(name);
                TextView sub = new TextView(dialogContext);
                sub.setTextSize(12);
                AppFont.applyTo(sub);
                texts.addView(name);
                texts.addView(sub);
                row.addView(icon);
                row.addView(texts, tp);
                return new RecyclerView.ViewHolder(row) {
                };
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                ResolveInfo info = apps.get(position);
                LinearLayout row = (LinearLayout) holder.itemView;
                LinearLayout texts = (LinearLayout) row.getChildAt(1);
                ImageView icon = (ImageView) row.getChildAt(0);
                TextView name = (TextView) texts.getChildAt(0);
                TextView sub = (TextView) texts.getChildAt(1);
                String compKey = PackageMetaCache.componentKey(
                        info.activityInfo.packageName, info.activityInfo.name);
                android.graphics.drawable.Drawable cachedIcon = PackageMetaCache.peekIcon(compKey);
                if (cachedIcon != null) {
                    icon.setTag(null);
                    icon.setImageDrawable(cachedIcon);
                } else {
                    icon.setTag(compKey);
                    icon.setImageResource(R.drawable.apk_document_24px);
                    AppExecutors.io().execute(() -> {
                        android.graphics.drawable.Drawable loaded = PackageMetaCache.getOrLoadIcon(pm, info);
                        if (loaded != null) {
                            AppExecutors.runOnUiIfAlive(context, () -> {
                                if (compKey.equals(icon.getTag())) {
                                    icon.setImageDrawable(loaded);
                                }
                            });
                        }
                    });
                }
                String label = PackageMetaCache.getOrLoadLabel(pm, info);
                name.setText(label);
                String currentDef = prefs.getString(defaultAppKey(chosenMime), null);
                boolean isDef = currentDef != null && currentDef.equals(
                        new ComponentName(info.activityInfo.packageName, info.activityInfo.name).flattenToString());
                sub.setText(isDef ? context.getString(R.string.default_app, label) : info.activityInfo.packageName);
                row.setContentDescription(label + ". " + sub.getText());
                row.setOnClickListener(v -> {
                    dialog.dismiss();
                    try {
                        launchAppForMime(info, uri, chosenMime);
                    } catch (Exception e) {
                        new ErrorUtil(context).showError(e);
                    }
                });
                row.setOnLongClickListener(v -> {
                    String flat = new ComponentName(
                            info.activityInfo.packageName, info.activityInfo.name).flattenToString();
                    PopupMenus.show(row,
                            menu -> menu.add(context.getString(
                                    isDef ? R.string.clear_default : R.string.set_as_default)),
                            item -> {
                                if (isDef) prefs.edit().remove(defaultAppKey(chosenMime)).apply();
                                // An external default only takes effect when it is not
                                // shadowed by the built-in extension override (which
                                // is checked first on every click), so clear it.
                                else prefs.edit().putString(defaultAppKey(chosenMime), flat)
                                        .remove(builtinDefaultKey(fileName)).apply();
                                notifyDataSetChanged();
                                return true;
                            });
                    return true;
                });
            }

            @Override
            public int getItemCount() {
                return apps.size();
            }
        };
        list.setAdapter(adapter);

        AppExecutors.io().execute(() -> {
            List<ResolveInfo> queried = pm.queryIntentActivities(
                    new Intent(Intent.ACTION_VIEW).setDataAndType(uri, chosenMime),
                    PackageManager.MATCH_DEFAULT_ONLY);
            List<ResolveInfo> sorted = queried == null ? new ArrayList<>() : new ArrayList<>(queried);
            for (ResolveInfo info : sorted) {
                PackageMetaCache.getOrLoadLabel(pm, info);
                PackageMetaCache.getOrLoadIcon(pm, info);
            }
            sorted.sort((a, b) -> String.CASE_INSENSITIVE_ORDER.compare(
                    PackageMetaCache.getOrLoadLabel(pm, a),
                    PackageMetaCache.getOrLoadLabel(pm, b)));
            AppExecutors.runOnUiIfAlive(context, () -> {
                if (!dialog.isShowing()) return;
                loadingBar.setVisibility(View.GONE);
                if (sorted.isEmpty()) {
                    dialog.dismiss();
                    MpFeedback.show(context, context.getString(R.string.no_apps_found), null);
                    return;
                }
                list.setVisibility(View.VISIBLE);
                apps.clear();
                apps.addAll(sorted);
                adapter.notifyDataSetChanged();
            });
        });
    }

    private void showFontPreview(File file, String fileName) {
        withReadableCopy(file, readable -> {
            // Typeface parsing and SFNT table reads touch the whole font file; keep
            // both off the main thread and only build the dialog on the UI thread.
            AppExecutors.io().execute(() -> {
                Typeface tf;
                try {
                    tf = Typeface.createFromFile(readable);
                } catch (RuntimeException e) {
                    AppExecutors.runOnUiIfAlive(context,
                            () -> feedback(R.string.cannot_open_item));
                    return;
                }
                if (tf == null) {
                    AppExecutors.runOnUiIfAlive(context,
                            () -> feedback(R.string.cannot_open_item));
                    return;
                }
                FontMetricsHelper.SfntInfo sfnt = FontMetricsHelper.readSfntInfo(readable);
                AppExecutors.runOnUiIfAlive(context,
                        () -> showFontPreviewDialog(readable, fileName, tf, sfnt));
            });
        });
    }

    private void showFontPreviewDialog(File readable, String fileName, Typeface tf,
                                       FontMetricsHelper.SfntInfo sfnt) {
        try {
            MaterialAlertDialogBuilder builder = dialogUtil.getDialogBuilder();
            Context dialogContext = builder.getContext();
            int onSurface = ThemeRegistry.onSurfaceColor(dialogContext,
                    ThemeRegistry.elevatedSurfaceColor(dialogContext));
            LinearLayout root = new LinearLayout(dialogContext);
            root.setOrientation(LinearLayout.VERTICAL);
            int pad = (int) (16 * dialogContext.getResources().getDisplayMetrics().density + 0.5f);
            root.setPadding(pad, pad, pad, pad);

            TextInputLayout customField = MpFields.outlinedText(dialogContext,
                    dialogContext.getString(R.string.font_preview_custom_hint), null, true);
            TextInputEditText customInput =
                    (TextInputEditText) customField.getEditText();
            customInput.setMinLines(1);
            customInput.setTextSize(16);
            root.addView(customField);

            TextView sample = new TextView(dialogContext);
            sample.setText(R.string.font_preview_sample);
            sample.setTypeface(tf);
            sample.setTextColor(onSurface);
            sample.setTextSize(20);
            sample.setPadding(0, pad / 2, 0, pad / 2);
            root.addView(sample);

            customInput.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    sample.setText(s.length() > 0 ? s : dialogContext.getString(R.string.font_preview_sample));
                }
                @Override public void afterTextChanged(Editable s) {}
            });

            TextView meta = new TextView(dialogContext);
            meta.setText(buildFontMetaText(fileName, readable, sfnt, 20f, sample.getPaint().getFontMetrics()));
            meta.setTextColor(MaterialColors.getColor(dialogContext,
                    com.google.android.material.R.attr.colorOnSurfaceVariant, onSurface));
            meta.setTextSize(13);
            AppFont.applyTo(meta);
            root.addView(meta);

            // Shared Material slider for preview size: 10sp..46sp, starting at 20sp.
            root.addView(MpFields.integerSlider(dialogContext, 10, 46, 20, value -> {
                float sp = value;
                sample.setTextSize(sp);
                meta.setText(buildFontMetaText(fileName, readable, sfnt, sp,
                        sample.getPaint().getFontMetrics()));
            }));

            ScrollView scroll = new ScrollView(dialogContext);
            scroll.addView(root);

            dialogUtil.styleAlertDialog(builder
                    .setTitle(context.getString(R.string.font_preview) + ": " + fileName)
                    .setView(scroll)
                    .setPositiveButton(android.R.string.ok, null)
                    .create());
        } catch (Exception e) {
            new ErrorUtil(context).showError(e);
        }
    }

    private String buildFontMetaText(String fileName, File readable,
                                     FontMetricsHelper.SfntInfo sfnt, float sp,
                                     android.graphics.Paint.FontMetrics fm) {
        StringBuilder text = new StringBuilder(fileName)
                .append(" · ")
                .append(Formatter.formatFileSize(context, readable.length()))
                .append('\n')
                .append(context.getString(R.string.font_metrics_paint,
                        sp, fm.top, fm.ascent, fm.descent, fm.bottom, fm.leading));
        if (sfnt != null) {
            text.append('\n').append(context.getString(R.string.font_metrics_sfnt,
                    sfnt.format, sfnt.tableCount, sfnt.unitsPerEm,
                    sfnt.hheaAscent, sfnt.hheaDescent, sfnt.hheaLineGap));
        }
        return text.toString();
    }

    private void showRiveViewer(File file, String fileName) {
        withReadableCopy(file, readable -> {
            if (!RiveSupport.isRiveFile(readable)) {
                feedback(R.string.rive_not_rive);
                return;
            }
            // Load the staged copy, but let the viewer key its captured
            // thumbnail by the original (pre-staging) file.
            context.startActivity(RiveViewerActivity.intent(context, readable, fileName, file));
        });
    }

    private void showPdfViewer(File file, String fileName) {
        withReadableCopy(file, readable -> {
            if (readable == null || readable.length() < 4) {
                feedback(R.string.cannot_open_item);
                return;
            }
            try (FileInputStream fis = new FileInputStream(readable)) {
                byte[] header = new byte[4];
                if (fis.read(header) != 4 || header[0] != '%' || header[1] != 'P' || header[2] != 'D' || header[3] != 'F') {
                    feedback(R.string.cannot_open_item);
                    return;
                }
            } catch (Exception e) {
                feedback(R.string.cannot_open_item);
                return;
            }
            Intent intent = new Intent(context, io.github.abdurazaaqmohammed.ui.reader.book.UnifiedReaderActivity.class)
                    .putExtra(io.github.abdurazaaqmohammed.ui.reader.book.UnifiedReaderActivity.EXTRA_FILE_PATH, readable.getAbsolutePath())
                    .putExtra(io.github.abdurazaaqmohammed.ui.reader.book.UnifiedReaderActivity.EXTRA_FILE_NAME, fileName);
            context.startActivity(intent);
        });
    }

    private void showEpubReader(File file, String fileName) {
        withReadableCopy(file, readable -> {
            if (readable == null || readable.length() < 4) {
                feedback(R.string.cannot_open_item);
                return;
            }
            try (FileInputStream fis = new FileInputStream(readable)) {
                byte[] header = new byte[2];
                if (fis.read(header) != 2 || header[0] != 'P' || header[1] != 'K') {
                    feedback(R.string.cannot_open_item);
                    return;
                }
            } catch (Exception e) {
                feedback(R.string.cannot_open_item);
                return;
            }
            Intent intent = new Intent(context,
                    io.github.abdurazaaqmohammed.ui.reader.book.UnifiedReaderActivity.class)
                    .putExtra(io.github.abdurazaaqmohammed.ui.reader.book.UnifiedReaderActivity.EXTRA_FILE_PATH,
                            readable.getAbsolutePath())
                    .putExtra(io.github.abdurazaaqmohammed.ui.reader.book.UnifiedReaderActivity.EXTRA_FILE_NAME,
                            fileName);
            context.startActivity(intent);
        });
    }

    /** True for extensions the dedicated office preview opens (xlsx/pptx and compound zip names). */
    private static boolean isOfficePreviewName(String fileName) {
        String name = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        return name.endsWith(".xlsx") || name.endsWith(".pptx")
                || name.endsWith(".xlsx.zip") || name.endsWith(".pptx.zip");
    }

    /** Opens the dedicated office preview, staging the file first when needed. */
    private void showOfficeReader(File file, String fileName) {
        withReadableCopy(file, readable -> {
            if (readable == null || !readable.isFile() || readable.length() == 0) {
                feedback(R.string.cannot_open_item);
                return;
            }
            OfficeDiagnosticLog.log(context, "route office name=%s staged=%s",
                    fileName, readable.getAbsolutePath());
            Intent intent = new Intent(context,
                    io.github.abdurazaaqmohammed.ui.reader.office.OfficeReaderActivity.class)
                    .putExtra(io.github.abdurazaaqmohammed.ui.reader.office.OfficeReaderActivity.EXTRA_FILE_PATH,
                            readable.getAbsolutePath())
                    .putExtra(io.github.abdurazaaqmohammed.ui.reader.office.OfficeReaderActivity.EXTRA_FILE_NAME,
                            fileName);
            context.startActivity(intent);
        });
    }

    private void showUnifiedReader(File file, String fileName) {        withReadableCopy(file, readable -> {
            if (readable == null || !readable.isFile() || readable.length() == 0) {
                feedback(R.string.cannot_open_item);
                return;
            }
            Intent intent = new Intent(context,
                    io.github.abdurazaaqmohammed.ui.reader.book.UnifiedReaderActivity.class)
                    .putExtra(io.github.abdurazaaqmohammed.ui.reader.book.UnifiedReaderActivity.EXTRA_FILE_PATH,
                            readable.getAbsolutePath())
                    .putExtra(io.github.abdurazaaqmohammed.ui.reader.book.UnifiedReaderActivity.EXTRA_FILE_NAME,
                            fileName);
            context.startActivity(intent);
        });
    }

    private void showHtmlViewer(File readable, String fileName) {
        context.startActivity(new Intent(context, HtmlViewerActivity.class)
                .putExtra(HtmlViewerActivity.EXTRA_PATH, readable.getAbsolutePath())
                .putExtra(HtmlViewerActivity.EXTRA_NAME, fileName));
    }

    private void showMarkdownOpeningDialog(File file, String fileName) {
        MarkdownOpeningDialog.show(
                context,
                file,
                fileName,
                () -> withReadableCopy(file, readable -> {
                    Intent intent = new Intent(context, MarkdownPreviewActivity.class)
                            .putExtra(MarkdownPreviewActivity.EXTRA_PATH, readable.getAbsolutePath())
                            .putExtra(MarkdownPreviewActivity.EXTRA_ORIGINAL_PATH, file.getAbsolutePath())
                            .putExtra(MarkdownPreviewActivity.EXTRA_NAME, fileName)
                            .putExtra(MarkdownPreviewActivity.EXTRA_FROM_EDITOR, false);
                    File parent = file.getParentFile();
                    if (parent != null) {
                        intent.putExtra(MarkdownPreviewActivity.EXTRA_BASE_DIR, parent.getAbsolutePath());
                    }
                    context.startActivity(intent);
                    notifyFileOpened(readable);
                }),
                () -> openTextEditorRootAware(file),
                () -> showOpenWithDialog(file, fileName));
    }


    /** ELF {@code e_machine} half-word of {@code file}, or -1 when not a parseable ELF. */
    public static int elfMachineOf(File file) {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r");
             ElfParser elf = new ElfParser(raf)) {
            return elf.machine;
        } catch (Exception ignored) {
            return -1;
        }
    }

    private int detectElfMachine(File file) {
        return elfMachineOf(file);
    }

    private boolean isValidElfFile(File file) {
        return detectElfMachine(file) >= 0;
    }

    private void openElfFileDefault(File file, String fileName, File originalFile) {
        if (!isValidElfFile(file)) {
            openHexEditorWithOriginal(file, originalFile);
            return;
        }
        CharSequence[] tools = {
                context.getString(R.string.so_editor_open),
                "Native",
                context.getString(R.string.hex_editor)
        };
        AlertDialog dialog = dialogUtil.getDialogBuilder()
                .setTitle(fileName != null && !fileName.isEmpty()
                        ? context.getString(R.string.elf_file_title, fileName)
                        : "Open SO File")
                .setItems(tools, (d, which) -> {
                    switch (which) {
                        case 0:
                            openSoEditor(file, originalFile, null, null);
                            break;
                        case 1:
                            openNativeRe(file, originalFile);
                            break;
                        case 2:
                            openHexEditorWithOriginal(file, originalFile);
                            break;
                        default:
                            break;
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialogUtil.styleAlertDialog(dialog);
        dialog.show();
    }

    /** Upper bound of dialog.elf.extra options appended to the dialog. */
    private static final int MAX_ELF_HOOK_OPTIONS = 16;

    private void appendBuiltinElfOptions(List<String> labels, List<Runnable> actions,
                                         File file, String fileName, File originalFile,
                                         File zipFile, String zipEntryPath) {
        labels.add(context.getString(R.string.hex_editor));
        actions.add(() -> {
            if (zipFile != null) openHexEditorRootAware(file, zipFile, zipEntryPath);
            else openHexEditorWithOriginal(file, originalFile);
        });
        labels.add(context.getString(R.string.text_editor));
        actions.add(() -> {
            if (zipFile != null) openTextEditor(file, zipFile, zipEntryPath);
            else openTextEditorWithOriginal(file, originalFile);
        });
        labels.add(context.getString(R.string.open_with));
        actions.add(() -> showOpenWithDialog(file, fileName, zipFile, zipEntryPath, originalFile));
    }

    private void showElfOptionsDialog(File file, String fileName, File originalFile) {
        showElfOptionsDialog(file, fileName, originalFile, null, null);
    }

    private void showElfOptionsDialog(File file, String fileName, File originalFile,
                                      File zipFile, String zipEntryPath) {
        final List<String> optionsList = new ArrayList<>();
        final List<Runnable> optionActions = new ArrayList<>();
        appendBuiltinElfOptions(optionsList, optionActions, file, fileName, originalFile,
                zipFile, zipEntryPath);

        ArrayAdapter<String> listAdapter = new ArrayAdapter<>(
                context, android.R.layout.simple_list_item_1, optionsList);

        AlertDialog dialog = dialogUtil.getDialogBuilder()
                .setTitle(context.getString(R.string.elf_file_title, fileName))
                .setAdapter(listAdapter, (d, which) -> {
                    if (io.github.abdurazaaqmohammed.domain.files.PreviewOptionsRules.defaultInstance.isValidOptionIndex(which, optionActions.size())) {
                        optionActions.get(which).run();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialogUtil.styleAlertDialog(dialog);

        final Context appCtx = context.getApplicationContext();
        AppExecutors.io().execute(() -> {
            int machine = detectElfMachine(file);
            boolean elf = machine >= 0;
            List<ExternalActions.Entry> freshHooks = new ArrayList<>();
            try {
                Set<String> seenHookIds = new HashSet<>();
                for (ExternalActions.Entry e : HookRegistry.visibleEntries(appCtx,
                        PluginContracts.HOOK_ELF_DIALOG_EXTRA)) {
                    if (e == null || e.id == null || e.plugin == null) continue;
                    if (!seenHookIds.add(e.id)) continue;
                    if (freshHooks.size() >= MAX_ELF_HOOK_OPTIONS) break;
                    freshHooks.add(e);
                }
            } catch (Exception ignored) {
            }
            AppExecutors.runOnUiIfAlive(context, () -> {
                if (!dialog.isShowing()) return;
                optionsList.clear();
                optionActions.clear();
                if (elf) {
                    optionsList.add("Native Reverse Engineering");
                    optionActions.add(() -> openNativeRe(file, originalFile, zipFile, zipEntryPath));
                    optionsList.add(context.getString(R.string.so_editor_open));
                    optionActions.add(() -> openSoEditor(file, originalFile, zipFile, zipEntryPath));
                }
                appendBuiltinElfOptions(optionsList, optionActions, file, fileName, originalFile,
                        zipFile, zipEntryPath);
                for (ExternalActions.Entry e : freshHooks) {
                    optionsList.add(e.title == null || e.title.isEmpty() ? e.id : e.title);
                    optionActions.add(() -> runElfHookAction(e, file));
                }
                listAdapter.notifyDataSetChanged();
            });
        });
    }

    /**
     * Runs one dialog.elf.extra hook entry against the ELF. The file is
     * resolved to a host-readable source, then shared strictly as a read-only
     * content URI through the shared file-action runner (same code path as
     * the file menu). When the source sits outside the FileProvider roots, a
     * sanitized private cache copy is staged instead and deleted on the
     * result, cancel included. Grants are intent-flag-only (one-shot,
     * Android-managed); no raw path and no persistent grant crosses over.
     */
    private void runElfHookAction(ExternalActions.Entry entry, File file) {
        if (entry == null || entry.plugin == null || file == null) return;
        withReadableCopy(file, readable -> {
            File fallbackCopy = null;
            boolean handedOff = false;
            try {
                if (readable == null || !readable.isFile()) {
                    feedback(R.string.cannot_open_item);
                    return;
                }
                List<File> files = new ArrayList<>();
                files.add(readable);
                List<Uri> uris = ExternalActions.stageUris(context, files);
                if (uris == null || uris.size() != 1) {
                    fallbackCopy = stagePrivateReadableCopy(readable);
                    if (fallbackCopy == null || fileProviderUri(fallbackCopy) == null) {
                        if (fallbackCopy != null) {
                            try { fallbackCopy.delete(); } catch (Exception ignored) {}
                        }
                        feedback(R.string.cannot_open_item);
                        return;
                    }
                    List<Uri> single = new ArrayList<>();
                    single.add(fileProviderUri(fallbackCopy));
                    uris = single;
                }
                final File cleanupCopy = fallbackCopy;
                handedOff = true;
                MainFilesArrayAdapter.runExternalFileAction(context, entry, files, uris,
                        cleanupCopy == null ? null : () -> {
                            try { cleanupCopy.delete(); } catch (Exception ignored) {}
                        });
            } catch (Exception e) {
                new ErrorUtil(context).showError(e);
            } finally {
                if (!handedOff && fallbackCopy != null) {
                    try { fallbackCopy.delete(); } catch (Exception ignored) {}
                }
            }
        });
    }

    /**
     * Private cache staging fallback for sources the FileProvider cannot
     * describe: collision-safe sanitized name, plain stream copy. The copy
     * stays host-private until the shared runner shares it as a read-only
     * content URI scoped to the clicked plugin, and the caller deletes it on
     * result.
     */
    private File stagePrivateReadableCopy(File source) {
        try {
            if (source == null || !source.isFile()) return null;
            String name = source.getName() == null ? "file" : source.getName();
            name = name.replace('/', '_').replace('\\', '_');
            String base = name;
            String ext = "";
            int dot = name.lastIndexOf('.');
            if (dot >= 0) {
                base = name.substring(0, dot);
                ext = name.substring(dot);
            }
            if (base.length() > 48) base = base.substring(0, 48);
            if (base.isEmpty()) base = "file";
            File stageDir = new File(context.getCacheDir(), "elf_hook_stage");
            if (!stageDir.exists() && !stageDir.mkdirs()) return null;
            File out = new File(stageDir, "elf_stage_"
                    + UUID.randomUUID().toString().substring(0, 8) + "_" + base + ext);
            try (InputStream in = new FileInputStream(source);
                 FileOutputStream fout = new FileOutputStream(out)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) != -1) fout.write(buf, 0, n);
            }
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Fires the consented file.opened event after a user-initiated open has
     * actually dispatched (viewer/editor/activity started). Metadata only:
     * display name plus extension-derived mime; never a path, URI or file
     * content. Placed at the leaf launch points so dialogs, menu builds and
     * failed opens never emit.
     */
    private void notifyFileOpened(File opened) {
        try {
            String name = opened == null ? null : opened.getName();
            if (name == null || name.isEmpty()) return;
            PluginEvents.fileOpened(context, name,
                    MimeUtil.getMimeTypeFromExtension(name));
        } catch (Exception ignored) {
        }
    }

    /** True for JVM class-file names, including entries inside a jar. */
    private static boolean isClassFileName(String fileName) {
        return fileName != null
                && fileName.toLowerCase(Locale.ROOT).endsWith(".class");
    }

    /**
     * Opens the read-only Jasm class summary. The parser validates the magic,
     * so a mislabeled file shows a parse error instead of garbage.
     */
    private void openClassViewer(File file, String fileName) {
        openClassViewer(file, fileName, null, null);
    }

    /**
     * Class-viewer open that keeps the archive a staged entry came from. The
     * viewer launches for result and, after a save, returns the staged file
     * so MainActivity can offer to replace the entry; a plain file still opens
     * with a direct start.
     */
    private void openClassViewer(File file, String fileName, File zipFile, String zipEntryPath) {
        if (file == null) {
            feedback(R.string.cannot_open_item);
            return;
        }
        withReadableCopy(file, readable -> {
            Intent intent = io.github.abdurazaaqmohammed.ui.editor.bytecode.ClassFileViewerActivity
                    .intent(context, readable, fileName, zipFile, zipEntryPath);
            if (zipFile != null && zipEntryPath != null && !zipEntryPath.isEmpty()) {
                context.startActivityForResult(intent, ReContract.REQUEST_CODE_MODIFIED_FILE);
            } else {
                context.startActivity(intent);
            }
            notifyFileOpened(readable);
        });
    }

    private void openNativeRe(File file, File originalFile) {
        openNativeRe(file, originalFile, null, null);
    }

    private void openNativeRe(File file, File originalFile, File archive, String entry) {
        Intent intent = ReGatewayHolder.gateway()
                .nativeReIntent(context, file, originalFile, archive, entry);
        if (intent == null) return;
        context.startActivityForResult(intent, ReContract.REQUEST_CODE_MODIFIED_FILE);
        notifyFileOpened(file);
    }

    private void openSoEditor(File file, File originalFile, File archive, String entry) {
        Intent intent = ReGatewayHolder.gateway()
                .soEditorIntent(context, file, originalFile, archive, entry);
        if (intent == null) return;
        if (context instanceof ReHost) {
            ((ReHost) context).startActivityForResult(intent, ReContract.REQUEST_CODE_MODIFIED_FILE);
        } else {
            context.startActivity(intent);
        }
        notifyFileOpened(file);
    }

    public static boolean isKernelFile(File file, String fileName) {
        if (file == null || fileName == null) return false;
        String name = fileName.toLowerCase(Locale.ROOT);
        if (name.equals("kernel") || name.equals("zimage") || name.equals("image")
                || name.startsWith("kernel_") || name.startsWith("vmlinuz")
                || (name.startsWith("image.") && !name.endsWith(".png") && !name.endsWith(".jpg"))) {
            return true;
        }
        if (file.isFile() && file.length() >= 64) {
            try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
                if (raf.length() > 64) {
                    raf.seek(0x38);
                    byte[] m = new byte[4];
                    raf.readFully(m);
                    if (m[0] == 'A' && m[1] == 'R' && m[2] == 'M' && m[3] == 0x64) return true;
                }
                if (raf.length() > 40) {
                    raf.seek(0x24);
                    int zMagic = Integer.reverseBytes(raf.readInt());
                    if (zMagic == 0x016f2818) return true;
                }
            } catch (Exception ignored) {}
        }
        return false;
    }

    private void showKernelOptionsDialog(File file, String fileName, File originalFile) {
        String[] options = {
                context.getString(R.string.hex_editor),
                "Kernel Info & Version",
                context.getString(R.string.text_editor),
                context.getString(R.string.open_with)
        };

        AlertDialog dialog = dialogUtil.getDialogBuilder()
                .setTitle(context.getString(R.string.kernel_file_title, fileName))
                .setItems(options, (d, which) -> {
                    switch (which) {
                        case 0 -> openHexEditorWithOriginal(file, originalFile);
                        case 1 -> showKernelInfoDialog(file, fileName);
                        case 2 -> openTextEditorWithOriginal(file, originalFile);
                        case 3 -> showOpenWithDialog(file, fileName, null, null, originalFile);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialogUtil.styleAlertDialog(dialog);
    }

    private void showKernelInfoDialog(File file, String fileName) {
        ProgressManager pm = new ProgressManager(context, false)
                .setOperation(R.string.loading)
                .setText(context.getString(R.string.loading))
                .setCancellable(true)
                .setHideable(false)
                .show();

        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            StringBuilder sb = new StringBuilder();
            try {
                sb.append("File: ").append(fileName).append("\n");
                sb.append("Size: ").append(FileSize.getHumanReadableFileSize(file.length()))
                        .append(" (").append(file.length()).append(" bytes)\n\n");

                String arch = "Unknown / Compressed";
                String banner = null;

                try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
                    long len = raf.length();
                    if (len > 64) {
                        raf.seek(0x38);
                        byte[] m = new byte[4];
                        raf.readFully(m);
                        if (io.github.abdurazaaqmohammed.domain.files.PreviewOptionsRules.defaultInstance.isArm64Magic(m[0], m[1], m[2], m[3])) {
                            arch = "ARM64 (AArch64 Linux Kernel Image)";
                        }
                    }
                    if (len > 40 && arch.startsWith("Unknown")) {
                        raf.seek(0x24);
                        int zMagic = Integer.reverseBytes(raf.readInt());
                        if (io.github.abdurazaaqmohammed.domain.files.PreviewOptionsRules.defaultInstance.isZImageMagic(zMagic)) {
                            arch = "ARM 32-bit (zImage Linux Kernel)";
                        }
                    }

                    // Scan for "Linux version "
                    raf.seek(0);
                    byte[] buffer = new byte[65536];
                    byte[] pattern = "Linux version ".getBytes(StandardCharsets.US_ASCII);
                    long bytesScanned = 0;
                    long maxScan = Math.min(len, 32L * 1024 * 1024);

                    outer:
                    while (bytesScanned < maxScan) {
                        pm.control().checkpoint();
                        int read = raf.read(buffer);
                        if (read <= 0) break;
                        for (int i = 0; i < read - pattern.length; i++) {
                            boolean match = true;
                            for (int j = 0; j < pattern.length; j++) {
                                if (buffer[i + j] != pattern[j]) {
                                    match = false;
                                    break;
                                }
                            }
                            if (match) {
                                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                                int p = i;
                                while (p < read && buffer[p] != 0 && buffer[p] != '\n' && baos.size() < 1024) {
                                    baos.write(buffer[p]);
                                    p++;
                                }
                                banner = new String(baos.toByteArray(), StandardCharsets.UTF_8).trim();
                                break outer;
                            }
                        }
                        bytesScanned += read;
                        pm.setBytes(bytesScanned, maxScan);
                        if (read == buffer.length) {
                            raf.seek(Math.max(0, bytesScanned - pattern.length));
                        }
                    }
                } catch (TransferCancelledException e) {
                    throw e;
                } catch (Exception e) {
                    sb.append("Error inspecting: ").append(e.getMessage()).append("\n");
                }

                sb.append("Architecture: ").append(arch).append("\n\n");
                if (io.github.abdurazaaqmohammed.domain.files.PreviewOptionsRules.defaultInstance.hasBanner(banner)) {
                    sb.append("Kernel Version Banner:\n").append(banner).append("\n");
                } else {
                    sb.append("Kernel Version Banner: (Embedded banner not found; kernel may be compressed or stripped)\n");
                }

                final String infoText = sb.toString();
                AppExecutors.runOnUiIfAlive(context, () -> {
                    if (pm.isCancelling()) return;
                    MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
                android.content.Context dialogContext = builder.getContext();
                TextView body = new TextView(dialogContext);
                AppFont.applyTo(body);
                body.setText(infoText);
                body.setTextIsSelectable(true);
                int pad = (int) (16 * dialogContext.getResources().getDisplayMetrics().density);
                body.setPadding(pad, pad / 2, pad, pad);
                ScrollView scroll = new ScrollView(dialogContext);
                scroll.addView(body);
                applyDialogChrome(DialogUtil.showHorizontal(builder
                        .setTitle(context.getString(R.string.kernel_info_title, fileName))
                        .setView(scroll)
                        .setPositiveButton(android.R.string.ok, null)
                        .setNeutralButton("📋 Copy", (d, w) -> {
                            ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
                            if (cm != null) {
                                cm.setPrimaryClip(ClipData.newPlainText("Kernel Info", infoText));
                                feedback(R.string.copied);
                            }
                        })));
                });
            } catch (TransferCancelledException ignored) {
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void showXmlFunctions(File file, String fileName) {
        withReadableCopy(file, readable -> {
            boolean binary = false;
            try (InputStream is = FileUtils.getInputStream(readable)) {
                binary = FileUtils.isAxml(is);
            } catch (Exception ignored) {
            }
            String[] items = binary
                    ? new String[]{context.getString(R.string.open_as_text), context.getString(R.string.decode_open)}
                    : new String[]{context.getString(R.string.open_as_text), context.getString(R.string.format_xml)};
            final boolean isBinary = binary;
            dialogUtil.styleAlertDialog(dialogUtil.getDialogBuilder()
                    .setTitle(context.getString(R.string.xml_functions) + ": " + fileName)
                    .setSingleChoiceItems(items, -1, (dialog, which) -> {
                        dialog.dismiss();
                        if (which == 0) {
                            context.startActivity(rootAwareEditorIntent(readable, file)
                                    .putExtra("path", readable.getPath()));
                        } else if (isBinary) {
                            // Decoded by the editor from the staged copy (see the
                            // note in handleFileClick): pre-decoded text can blow
                            // the binder transaction limit on large binary XML.
                            context.startActivity(rootAwareEditorIntent(readable, file)
                                    .putExtra("axml", true)
                                    .putExtra("path", readable.getPath()));
                        } else {
                            formatXmlFile(readable, file, fileName);
                        }
                    }).create());
        });
    }

    private void formatXmlFile(File readable, File original, String fileName) {
        ProgressManager pm = new ProgressManager(context, false)
                .setOperation(R.string.format_xml)
                .setText(context.getString(R.string.format_xml))
                .setProgress(0, 3)
                .setCancellable(true)
                .setHideable(false)
                .show();
        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            File out = new File(context.getCacheDir(), System.currentTimeMillis() + "_formatted.xml");
            try {
                pm.control().checkpoint();
                DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
                dbf.setNamespaceAware(true);
                Document doc;
                try (InputStream is = FileUtils.getInputStream(readable)) {
                    doc = dbf.newDocumentBuilder().parse(is);
                }
                pm.setProgress(1, 3);
                pm.control().checkpoint();
                Transformer transformer =
                        TransformerFactory.newInstance().newTransformer();
                transformer.setOutputProperty(OutputKeys.INDENT, "yes");
                transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    transformer.transform(new DOMSource(doc),
                            new StreamResult(fos));
                }
                pm.setProgress(2, 3);
                pm.control().checkpoint();
                if (!readable.getAbsolutePath().equals(original.getAbsolutePath())) {
                    PrivilegeManager.Files.copyFile(context, out.getAbsolutePath(), original.getAbsolutePath(), true);
                } else {
                    FileUtils.copyFile(out, readable);
                }
                pm.setProgress(3, 3);
                context.handler.post(() -> {
                    feedback(R.string.xml_formatted);
                    context.loadFolderInPane(original.getParentFile(), pane1);
                });
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    context.handler.post(() -> feedback(R.string.cancelled));
                    return;
                }
                new ErrorUtil(context).showError(e);
            } finally {
                //noinspection ResultOfMethodCallIgnored
                out.delete();
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void showShellScriptDialog(File readable, File original, String fileName) {
        boolean rootCapable = false;
        try {
            // Only in Root mode (picked in Settings): opening a .sh must not
            // trigger a su prompt just to offer the run-as-root checkbox.
            rootCapable = PrivilegeManager.Root.isRootMode(context)
                    && PrivilegeManager.Root.isRootAvailable(context);
        } catch (Exception ignored) {
        }
        MaterialAlertDialogBuilder builder = dialogUtil.getDialogBuilder();
        Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * dialogContext.getResources().getDisplayMetrics().density + 0.5f);
        root.setPadding(pad, pad, pad, pad);

        TextView warning = new TextView(dialogContext);
        warning.setText(context.getString(R.string.sh_warning));
        warning.setTextColor(ThemeRegistry.onSurfaceColor(dialogContext,
                ThemeRegistry.elevatedSurfaceColor(dialogContext)));
        AppFont.applyTo(warning);
        root.addView(warning);

        MaterialCheckBox rootBox = null;
        if (rootCapable) {
            rootBox = MpFields.checkBox(dialogContext,
                    context.getString(R.string.sh_run_as_root), false, null);
            root.addView(rootBox);
        }
        final MaterialCheckBox runAsRootBox = rootBox;

        dialogUtil.styleAlertDialog(builder
                .setTitle(context.getString(R.string.sh_select_action) + ": " + fileName)
                .setView(root)
                .setNegativeButton(R.string.edit, (dialog, which) ->
                        openTextEditorWithOriginal(readable, original))
                .setPositiveButton(R.string.command_shell, (dialog, which) -> {
                    boolean runAsRoot = runAsRootBox != null && runAsRootBox.isChecked();
                    Intent intent = new Intent(context, CommandShellActivity.class);
                    intent.putExtra("script_path", readable.getAbsolutePath());
                    intent.putExtra("run_as_root", runAsRoot);
                    context.startActivity(intent);
                })
                .create());
    }

    private void importSignature(File file, String fileName) {
        File keysDir = uiPrefs().keysDir();
        AppExecutors.io().execute(() -> {
            try {
                if (!keysDir.isDirectory() && !keysDir.mkdirs() && !keysDir.isDirectory()) {
                    throw new IOException("Cannot create keys dir");
                }
                File dest = FileUtils.getUnusedFile(new File(keysDir, fileName));
                try (InputStream is = FileUtils.getInputStream(file);
                     FileOutputStream fos = new FileOutputStream(dest)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = is.read(buf)) != -1) fos.write(buf, 0, n);
                }
                UiStorePort.Store prefs = ServiceLocator.get().uiStore()
                        .open(context.getPackageName() + "_preferences");
                Set<String> paths = new HashSet<>(prefs.getStringSet("signature_key_paths", new HashSet<>()));
                paths.add(dest.getAbsolutePath());
                prefs.edit().putStringSet("signature_key_paths", paths).putString("keyPath", dest.getAbsolutePath()).apply();
                context.handler.post(() -> feedback(R.string.signature_file_set));
            } catch (Exception e) {
                new ErrorUtil(context).showError(e);
            }
        });
    }

    /** Backup safety first, then smart Web Preview prompt (if eligible), explicit defaults and ordinary dispatch. */
    public void handleFileClick(File file, String fileName) {
        if (file != null && !file.isDirectory() && !ArchiveBrowseUtil.isBrowsable(file)) {
            context.recordOpenedFileHistory(pane1, file);
        }
        try {
            context.clearGreen(pane1);
        } catch (Exception ignored) {}
        if (BackupOpenPolicy.isBackupName(fileName)) {
            handleBackupClick(file, fileName);
            return;
        }
        WebPreviewActionHandler.handleFileOpen(context, file, fileName, () ->
                openWithSavedDefaults(file, fileName, null, null,
                        () -> dispatchFileClick(file, fileName)));
    }

    private void handleBackupClick(File file, String fileName) {
        // Read only a header to recognize a native container; never restore a staged copy.
        AppExecutors.io().execute(() -> {
            boolean nativeBackup = BackupOpenPolicy.isNativeBackup(file, fileName);
            boolean needsReadable = SafFs.isSaf(file)
                    || PrivilegeManager.Staging.needsReadableCopy(context, file);
            context.handler.post(() -> {
                if (needsReadable) {
                    withReadableCopy(file, readable -> completeBackupClick(file, readable, fileName));
                } else {
                    completeBackupClick(file, nativeBackup, fileName);
                }
            });
        });
    }

    private void completeBackupClick(File file, File readable, String name) {
        if (BackupOpenPolicy.isNativeBackup(readable, name)) {
            openArchiveOrDefault(file, name);
        } else {
            completeBackupClick(file, false, name);
        }
    }

    private void completeBackupClick(File file, boolean nativeBackup, String fileName) {
        if (nativeBackup) {
            openArchiveOrDefault(file, fileName);
        } else if (uiPrefs().showRestoreDialog()) {
            EntryDialogs.showBackupRestoreDialog(context, dialogUtil, pane1, file);
        } else {
            String originalName = BackupOpenPolicy.originalName(fileName);
            if (originalName == null || originalName.isEmpty()) showOpenWithDialog(file, fileName);
            else handleFileClick(file, originalName);
        }
    }

    private static boolean isOfficeDocumentExt(String ext) {
        return ".doc".equals(ext) || ".docx".equals(ext) || ".odt".equals(ext)
                || ".xls".equals(ext) || ".xlsx".equals(ext) || ".ods".equals(ext)
                || ".ppt".equals(ext) || ".pptx".equals(ext) || ".odp".equals(ext)
                || ".pages".equals(ext) || ".numbers".equals(ext) || ".key".equals(ext);
    }

    /** Ordinary dispatch after explicit defaults and backup routing have been resolved. */
    private void dispatchFileClick(File file, String fileName) {
        String lowerName = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        String ext = '.' + FilenameUtils.getExtension(fileName).toLowerCase(Locale.ROOT);
        if (isOfficePreviewName(fileName)) {
            // First-party office preview: straight to the dedicated activity,
            // ahead of every legacy gate; saved defaults already ran earlier.
            showOfficeReader(file, fileName);
        } else if (io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat.isDirectReaderName(fileName)) {
            // Unified reader formats (pdf/epub/fb2/mobi/azw3/djvu/docx/odt/rtf/cbz/cbr).
            // TXT intentionally stays with the text editor above all reader routing.
            showUnifiedReader(file, fileName);
        } else if (MarkdownHtmlRenderer.isMarkdownName(fileName)) {
            showMarkdownOpeningDialog(file, fileName);
        } else if (FileUtils.matchExt(ext, FileUtils.TEXT_EXTS)
            || lowerName.endsWith(".txt") || lowerName.endsWith(".json")
            || lowerName.endsWith(".java") || lowerName.endsWith(".smali") || lowerName.endsWith(".pro")
            || lowerName.endsWith(".gradle") || lowerName.endsWith(".properties") || lowerName.endsWith(".prop")
            || lowerName.endsWith(".conf") || lowerName.endsWith(".cfg") || lowerName.endsWith(".ini")
            || lowerName.endsWith(".log") || lowerName.endsWith(".csv")
            || lowerName.endsWith(".yaml") || lowerName.endsWith(".yml") || lowerName.endsWith(".toml")
            || lowerName.endsWith(".rc")) {
            openTextEditorRootAware(file);
        } else if (FileUtils.isElf(fileName) || FileUtils.isElfFile(file)) {
            withReadableCopy(file, readable -> openElfFileDefault(readable, fileName, file));
        } else if (isClassFileName(fileName)) {
            openClassViewer(file, fileName);
        } else if (isKernelFile(file, fileName)) {
            withReadableCopy(file, readable -> showKernelOptionsDialog(readable, fileName, file));
        } else if (lowerName.endsWith(".img") || lowerName.endsWith(".iso") || file.getAbsolutePath().startsWith("/dev/block/")) {
            if (BootImageEngine.isBootImage(file)) {
                BootInspectManager.openBootImage(context, file, pane1);
            } else if (SystemImageEngine.isSparseImage(file)) {
                promptUnsparseImage(file, fileName);
            } else if (SystemImageMountManager.isMountableImage(file)) {
                SystemImageMountManager.showImageOptionsDialog(context, this, file, fileName, pane1);
            } else {
                openWithDefaultOrDialog(file, fileName);
            }
        } else if (("payload.bin".equals(lowerName) || lowerName.endsWith(".bin") || lowerName.endsWith(".payload")) && PayloadParser.isPayload(file)) {
            openArchiveOrDefault(file, fileName);
        } else if(HashUtil.isChecksumFile(fileName)) {
            // Entry names resolve next to the manifest: when the manifest was
            // staged from an elevated folder, keep the original parent as the
            // base dir instead of the staging cache.
            withReadableCopy(file, readable -> {
                if (checksumDialogs != null) checksumDialogs.showHashVerifyDialog(readable, file.getParentFile());
                else openWithDefaultOrDialog(readable, fileName);
            });
        } else if (lowerName.endsWith(".xml") || lowerName.endsWith(".axml")
            || FileUtils.isAxml(file) || FileUtils.isAbx(file)) {
            withReadableCopy(file, readable -> {
                try {
                    // Binary XML (ABX/AXML) is decoded by TextEditorActivity from
                    // the staged copy; decoding here and shipping the text through
                    // the intent can exceed the binder transaction limit on big
                    // system XMLs (/data/system/packages.xml) and crash with
                    // "Failure from system" (TransactionTooLargeException).
                    context.startActivity(rootAwareEditorIntent(readable, file)
                            .putExtra("path", readable.getPath()));
                    notifyFileOpened(readable);
                } catch (Exception e) {
                    new ErrorUtil(context).showError(e);
                }
            });
        } else if (FileUtils.matchExt(ext, FileUtils.IMAGE_EXTS)) {
            withReadableCopy(file, readable -> {
                if (StickerUtil.isLottieSticker(readable)) {
                    StickerPreviewDialog.show(context, readable);
                } else {
                    context.openImageViewer(readable.getPath());
                }
                notifyFileOpened(readable);
            });
        } else if (FileUtils.matchExt(ext, FileUtils.AUDIO_EXTS) || FileUtils.matchExt(ext, FileUtils.VIDEO_EXTS)) {
            withReadableCopy(file, readable -> {
                context.playMediaFile(readable.getPath());
                notifyFileOpened(readable);
            });
        } else if ((ext.equals(".apk"))) {
            withReadableCopy(file, readable -> {
                if (apkTools != null) apkTools.showApkInfoDialog(readable, fileName);
                else openWithDefaultOrDialog(readable, fileName);
                notifyFileOpened(readable);
            });
        } else {
            if (ext.equals(".riv")) {
                showRiveViewer(file, fileName);
            } else if (ext.equals(".epub")) {
                withReadableCopy(file, readable -> showEpubReader(readable, fileName));
            } else if (isOfficeDocumentExt(ext)) {
                // OOXML and ODF files are zip containers, but a document is
                // expected to open in a reader or the user's office app, not
                // the archive browser listing word/document.xml.
                openWithDefaultOrDialog(file, fileName);
            } else if (lowerName.endsWith(".arsc")) {
                withReadableCopy(file, readable -> showArscOpenWith(readable, null, "resources.arsc", file.getAbsolutePath()));
            } else if (ArchiveUtil.isSupportedArchive(fileName)) {
                // Extension says archive: honor the user's default app first,
                // then the bytes-check, then the archive viewer.
                openArchiveOrDefault(file, fileName);
            } else if (lowerName.endsWith(".apks") || lowerName.endsWith(".xapk") || lowerName.endsWith(".aspk") || lowerName.endsWith(".apkm")) {
                withReadableCopy(file, readable -> showSplitApkMenu(readable, fileName));
            } else if (lowerName.endsWith(".dex")) {
                if (fileOps != null) fileOps.showDexOptionsDialog(file, null, null, fileName);
                else openWithDefaultOrDialog(file, fileName);
            } else if (lowerName.endsWith(".sh")) {
                withReadableCopy(file, readable -> showShellScriptDialog(readable, file, fileName));
            } else if (FileUtils.matchExt(ext, FileUtils.FONT_EXTS)) {
                withReadableCopy(file, readable -> showFontPreview(readable, fileName));
            } else if (ext.equals(".pdf")) {
                withReadableCopy(file, readable -> showPdfViewer(readable, fileName));
            } else if (FileUtils.matchExt(ext, FileUtils.HTML_EXTS)) {
                withReadableCopy(file, readable -> showHtmlViewer(readable, fileName));
            } else if (isCompareDiffName(fileName)) {
                openCompareDex(file);
            } else if (lowerName.equals("libapp.so") || lowerName.equals("libflutter.so")) {
                withReadableCopy(file, readable -> ReGatewayHolder.gateway()
                        .showFlutterToolsDialog(context, readable, fileName));
            } else if (ext.equals(".db") || ext.equals(".sqlite") || ext.equals(".sqlite3") || ext.equals(".db3")
                    || lowerName.endsWith(".realm")
                    || isDatabaseFile(file, fileName)) {
                openSqliteViewer(file);
            } else if (DatabaseOpen.isSqliteSidecarName(fileName)) {
                File candidate = DatabaseOpen.mainDatabaseCandidateForSidecar(file);
                if (candidate != null
                        && PrivilegeManager.Files.exists(context, candidate.getAbsolutePath())) {
                    feedback("Opening main database: " + candidate.getName());
                    openSqliteViewer(candidate);
                } else {
                    withReadableCopy(file, readable -> DatabaseOpen.openFile(context, readable, file));
                }
            } else if (isCompareDiffContent(file)) {
                openCompareDex(file);
            } else if (ArchiveBrowseUtil.isBrowsable(file)) {
                // Unhandled extension but the bytes are an archive (zip/7z/rar/
                // tar/gz/...): an .epub lands here. The user's default app wins
                // over the archive viewer; without one we open the viewer as before.
                openArchiveOrDefault(file, fileName);
            } else {
                openWithDefaultOrDialog(file, fileName);
            }
        }
    }

    private void promptUnsparseImage(File file, String fileName) {
        SystemImageEngine.SparseInfo sInfo =
                SystemImageEngine.readSparseInfo(file);
        long uncompressedSize = (sInfo != null) ? sInfo.uncompressedSizeBytes : 0;
        String sizeStr = uncompressedSize > 0 ? context.getString(R.string.unsparse_size_prefix,
                FileSize.getHumanReadableFileSize(uncompressedSize)) : "";

        String msg = context.getString(R.string.unsparse_image_msg) + sizeStr;

        applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(context)
                .setTitle(R.string.unsparse_image_title)
                .setMessage(msg)
                .setPositiveButton(R.string.unsparse_btn, (d, w) -> {
                    String baseName = fileName;
                    int dotIdx = baseName.lastIndexOf('.');
                    if (dotIdx > 0) baseName = baseName.substring(0, dotIdx);
                    File outRaw = new File(file.getParentFile(), baseName + "_raw.img");

                    ProgressManager pm = new ProgressManager(context, false)
                            .setOperation(R.string.unsparse_image_title)
                            .setText(context.getString(R.string.unsparsing_progress, fileName))
                            .setControllable(true)
                            .setHideable(false)
                            .show();

                    Future<?> future = AppExecutors.io().submit(() -> {
                        try {
                            SystemImageEngine.unsparseToFile(file, outRaw,
                                    new SystemImageEngine.ProgressCallback() {
                                @Override
                                public void onProgress(String message, int percent) {
                                    pm.setText(message);
                                    pm.setProgress(percent, 100);
                                }

                                @Override
                                public void onError(String error) {
                                    AppExecutors.runOnUiIfAlive(context, () ->
                                            feedback(context.getString(R.string.fileopener_error, error)));
                                }

                                @Override
                                public void onSuccess(File result) {
                                    AppExecutors.runOnUiIfAlive(context, () -> {
                                        feedback(context.getString(
                                                R.string.unsparsed_success, result.getName()));
                                        context.reloadCurrentFolder();
                                    });
                                }
                            }, pm.control());
                        } catch (TransferCancelledException ignored) {
                            AppExecutors.runOnUiIfAlive(context, () -> feedback(R.string.op_cancelled));
                        } catch (Exception e) {
                            AppExecutors.runOnUiIfAlive(context, () ->
                                    feedback(context.getString(R.string.unsparse_failed, e.getMessage())));
                        } finally {
                            pm.onFinished();
                            pm.dismiss();
                        }
                    });
                    pm.bindFuture(future);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.open_with, (d, w) -> openWithDefaultOrDialog(file, fileName))));
    }

    private File stageZipEntry(ZipEntryInfo zipEntry) throws IOException {
        if (zipEntry == null || zipEntry.isDirectory() || zipEntry.getFullPath() == null) throw new IOException(context.getString(R.string.cannot_open_item));
        File out = new File(context.getCacheDir(), "zip_entry_" + System.currentTimeMillis() + "_" + zipEntry.getName().replaceAll("[^a-zA-Z0-9._-]", "_"));
        ArchiveStagingSession stagedSession = ArchiveStagingStore.getSession(zipEntry.getZipFile());
        if (stagedSession != null && !stagedSession.isEmpty()) {
            List<ArchiveBrowseUtil.RawEntry> baseEntries = ArchiveBrowseUtil.listEntries(
                    zipEntry.getZipFile(), ArchiveBrowseUtil.getCachedPassword(zipEntry.getZipFile()));
            ArchiveStagingSession.ResolvedEntry resolved = ArchiveStagingStore.resolveEntry(stagedSession, baseEntries, zipEntry.getFullPath());
            if (resolved != null && resolved.stagedPayloadFile() != null && resolved.stagedPayloadFile().isFile()) {
                FileUtils.copyFile(resolved.stagedPayloadFile(), out);
                return out;
            }
            String origin = resolved != null && resolved.originBasePath() != null
                    ? resolved.originBasePath() : zipEntry.getFullPath();
            ArchivePasswordPrompt.extractEntry(context, zipEntry.getZipFile(), origin, out);
            return out;
        }
        ArchivePasswordPrompt.extractEntry(context, zipEntry.getZipFile(), zipEntry.getFullPath(), out);
        return out;
    }

    public void shareZipEntry(Object item, String fileName) {
        if (!(item instanceof ZipEntryInfo)) {
            feedback(R.string.cannot_open_item);
            return;
        }
        AppExecutors.io().execute(() -> {
            try {
                File staged = stageZipEntry((ZipEntryInfo) item);
                context.handler.post(() -> {
                    try {
                        Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".provider", staged);
                        String shareMime = MimeUtil.getMimeTypeForAction(context, staged);
                        context.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType(shareMime != null ? shareMime : "application/octet-stream").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share " + fileName));
                    } catch (Exception e) {
                        new ErrorUtil(context).showError(e);
                    }
                });
            } catch (Exception e) {
                if (!TransferCancelledException.isCancellation(e)) {
                    context.handler.post(() -> new ErrorUtil(context).showError(e));
                }
            }
        });
    }

    public void shareZipEntries(List<ZipEntryInfo> entries) {
        if (entries == null || entries.isEmpty()) return;
        AppExecutors.io().execute(() -> {
            ArrayList<Uri> uris = new ArrayList<>();
            IOException failure = null;
            boolean cancelled = false;
            for (ZipEntryInfo entry : entries) {
                if (entry == null || entry.isDirectory()) continue;
                try {
                    File staged = stageZipEntry(entry);
                    uris.add(FileProvider.getUriForFile(context, context.getPackageName() + ".provider", staged));
                } catch (IOException e) {
                    if (TransferCancelledException.isCancellation(e)) {
                        cancelled = true;
                        break;
                    }
                    if (failure == null) failure = e;
                }
            }
            final IOException finalFailure = failure;
            final boolean wasCancelled = cancelled;
            context.handler.post(() -> {
                try {
                    if (uris.isEmpty()) {
                        if (wasCancelled) return;
                        if (finalFailure != null) new ErrorUtil(context).showError(finalFailure);
                        else feedback(R.string.cannot_open_item);
                        return;
                    }
                    if (uris.size() == 1) {
                        context.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND)
                                .setType("application/octet-stream")
                                .putExtra(Intent.EXTRA_STREAM, uris.get(0))
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share 1 file"));
                    } else {
                        Intent intent = new Intent(Intent.ACTION_SEND_MULTIPLE)
                                .setType("*/*")
                                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        context.startActivity(Intent.createChooser(intent, "Share " + uris.size() + " files"));
                    }
                } catch (Exception e) {
                    new ErrorUtil(context).showError(e);
                }
            });
        });
    }

    public void openWithZipEntry(Object item, String fileName) {
        if (!(item instanceof ZipEntryInfo)) {
            feedback(R.string.cannot_open_item);
            return;
        }
        final ZipEntryInfo entry = (ZipEntryInfo) item;
        AppExecutors.io().execute(() -> {
            try {
                File staged = stageZipEntry(entry);
                context.handler.post(() -> {
                    try {
                        showOpenWithDialog(staged, fileName, entry.getZipFile(), entry.getFullPath());
                    } catch (Exception e) {
                        new ErrorUtil(context).showError(e);
                    }
                });
            } catch (Exception e) {
                context.handler.post(() -> new ErrorUtil(context).showError(e));
            }
        });
    }

    private long calculateTotalSize(List<File> files) {
        if (files == null || files.isEmpty()) return 0;
        long total = 0;
        ArrayDeque<File> stack = new ArrayDeque<>();
        HashSet<String> seen = new HashSet<>();
        for (File f : files) {
            if (f == null) continue;
            if (f.isFile()) {
                total += f.length();
            } else if (f.isDirectory()) {
                stack.add(f);
            }
        }
        while (!stack.isEmpty()) {
            File d = stack.poll();
            if (d == null) continue;
            String canon;
            try {
                canon = d.getCanonicalPath();
            } catch (Exception e) {
                continue;
            }
            if (!seen.add(canon)) continue;
            File[] kids = d.listFiles();
            if (kids == null) {
                long rootSize = getRootFolderSize(d.getAbsolutePath());
                if (rootSize > 0) total += rootSize;
                continue;
            }
            for (File k : kids) {
                if (k == null) continue;
                if (k.isFile()) {
                    total += k.length();
                } else if (k.isDirectory()) {
                    stack.add(k);
                }
            }
        }
        return total;
    }

    private long getRootFolderSize(String path) {
        try {
            if (!PrivilegeManager.Files.fileOpsOn(context)) return 0;
            String cmd = "du -sb " + ShellQuote.escapeShellArg(path);
            String out = null;
            if (PrivilegeManager.Files.fileBackend(context) == PrivilegeManager.Backend.ROOT) {
                ShellSession.ShellResult r = PrivilegeManager.Root.execute(context, cmd, 5);
                if (r != null && r.isSuccess()) out = r.output();
            } else if (PrivilegeManager.Shizuku.ready()) {
                ShellSession.Result r = PrivilegeManager.shizuku().exec(cmd, 5);
                if (r != null && r.success) out = r.stdout;
            }
            if (out != null) {
                String first = out.trim().split("\\s+")[0];
                return Long.parseLong(first);
            }
        } catch (Exception ignored) {}
        return 0;
    }

    private long calculateZipEntryFolderSize(ZipEntryInfo entry) {
        if (entry == null || entry.getZipFile() == null) return 0;
        // Charset applied so the prefix matches the browsed entry names.
        try (ZipFile srcZip = ZipCompat.openZip(entry.getZipFile())) {
            String prefix = entry.getFullPath();
            prefix = io.github.abdurazaaqmohammed.domain.files.ZipShareRules.defaultInstance.withTrailingSlash(prefix);
            long total = 0;
            for (FileHeader fh : srcZip.getFileHeaders()) {
                if (fh.getFileName().startsWith(prefix) && !fh.isDirectory()) {
                    total += fh.getUncompressedSize();
                }
            }
            return total;
        } catch (Exception ignored) {
            return 0;
        }
    }

    private void showShareZipConfirmDialog(String baseName, List<File> filesToMeasure, Runnable onConfirm) {
        AtomicBoolean shown = new AtomicBoolean(false);
        AtomicReference<AlertDialog> dialogRef = new AtomicReference<>();

        Runnable showInitial = () -> {
            if (shown.compareAndSet(false, true)) {
                AlertDialog d = DialogUtil.showHorizontal(BaseDialog.builder(context)
                        .setTitle(R.string.share_zip)
                        .setMessage(context.getString(R.string.confirm_share_zip, baseName))
                        .setPositiveButton(R.string.share, (dia, w) -> onConfirm.run())
                        .setNegativeButton(android.R.string.cancel, null));
                applyDialogChrome(d);
                dialogRef.set(d);
            }
        };
        context.handler.postDelayed(showInitial, 80);

        AppExecutors.io().execute(() -> {
            long size = calculateTotalSize(filesToMeasure);
            String nameWithSize = size > 0
                    ? baseName + " (" + FileSize.getHumanReadableFileSize(size) + ")"
                    : baseName;
            context.handler.post(() -> {
                context.handler.removeCallbacks(showInitial);
                if (shown.compareAndSet(false, true)) {
                    applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(context)
                            .setTitle(R.string.share_zip)
                            .setMessage(context.getString(R.string.confirm_share_zip, nameWithSize))
                            .setPositiveButton(R.string.share, (dia, w) -> onConfirm.run())
                            .setNegativeButton(android.R.string.cancel, null)));
                } else {
                    AlertDialog d = dialogRef.get();
                    if (d != null && d.isShowing()) {
                        d.setMessage(context.getString(R.string.confirm_share_zip, nameWithSize));
                    }
                }
            });
        });
    }

    public void shareFolderAsZip(File folder) {
        if (folder == null) return;
        showShareZipConfirmDialog(folder.getName(), Collections.singletonList(folder), () -> doShareFolderAsZip(folder));
    }

    private static long measureBytes(File target, ProgressManager pm) {
        if (target == null) return 0L;
        long total = 0L;
        java.util.ArrayDeque<File> stack = new java.util.ArrayDeque<>();
        stack.push(target);
        while (!stack.isEmpty()) {
            pm.control().checkpoint();
            File cur = stack.pop();
            if (cur.isFile()) {
                total += cur.length();
            } else if (cur.isDirectory()) {
                File[] children = cur.listFiles();
                if (children != null) {
                    for (File child : children) stack.push(child);
                }
            }
        }
        return total;
    }

    private static long measureBytes(List<File> targets, ProgressManager pm) {
        long total = 0L;
        if (targets != null) {
            for (File f : targets) total += measureBytes(f, pm);
        }
        return total;
    }

    private void doShareFolderAsZip(File folder) {
        ProgressManager pm = new ProgressManager(context, false)
                .setOperation(R.string.compressing)
                .setText(context.getString(R.string.compressing))
                .setCancellable(true)
                .setHideable(false)
                .show();
        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            File zipFile = null;
            File stagedDir = null;
            try {
                pm.control().checkpoint();
                File cacheDir = new File(context.getCacheDir(), "shared_zips");
                if (!cacheDir.exists()) cacheDir.mkdirs();
                File[] existing = cacheDir.listFiles();
                if (existing != null) {
                    long cutoff = System.currentTimeMillis() - (60 * 60 * 1000L);
                    for (File f : existing) {
                        if (f.lastModified() < cutoff) FileUtils.deleteTree(f, null);
                    }
                }
                zipFile = new File(cacheDir, io.github.abdurazaaqmohammed.domain.files.ZipShareRules.defaultInstance.folderZipName(folder.getName()));
                if (zipFile.exists()) zipFile.delete();

                File sourceToCompress = folder;
                if (PrivilegeManager.Staging.needsStaging(context, folder)) {
                    stagedDir = new File(context.getCacheDir(), "stage_share_" + System.currentTimeMillis());
                    stagedDir.mkdirs();
                    sourceToCompress = new File(stagedDir, folder.getName());
                    PrivilegeManager.Files.stageTree(context, folder.getAbsolutePath(), sourceToCompress);
                }
                pm.control().checkpoint();
                pm.setBytes(0, Math.max(1L, measureBytes(sourceToCompress, pm)));

                ZipParameters params = new ZipParameters();
                params.setCompressionMethod(CompressionMethod.DEFLATE);
                params.setCompressionLevel(CompressionLevel.NORMAL);
                try (ZipFile zf = new ZipFile(zipFile)) {
                    ZipTransferControl zControl = ZipTransferControl.attach(zf, pm.control());
                    ZipProgressPump pump = new ZipProgressPump(
                            zControl != null ? zControl.monitor() : zf.getProgressMonitor(),
                            pm.listener(), null);
                    pump.start();
                    try {
                        zf.addFolder(sourceToCompress, params);
                    } finally {
                        pump.stop();
                        if (zControl != null) zControl.detach();
                    }
                }
                pm.control().checkpoint();

                final File finalZip = zipFile;
                context.handler.post(() -> {
                    if (pm.isCancelling()) return;
                    try {
                        Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".provider", finalZip);
                        Intent intent = new Intent(Intent.ACTION_SEND);
                        intent.setType("application/zip");
                        intent.putExtra(Intent.EXTRA_STREAM, uri);
                        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        context.startActivity(Intent.createChooser(intent, context.getString(R.string.share) + " " + finalZip.getName()));
                    } catch (Exception e) {
                        new ErrorUtil(context).showError(e);
                    }
                });
            } catch (Exception e) {
                if (zipFile != null && zipFile.exists()) zipFile.delete();
                if (!TransferCancelledException.isCancellation(e) && !pm.isCancelling()) {
                    context.handler.post(() -> new ErrorUtil(context).showError(e));
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
                if (stagedDir != null) {
                    FileUtils.deleteTree(stagedDir, null);
                }
            }
        });
        pm.bindFuture(future);
    }

    public void shareFoldersAsZip(List<File> files) {
        if (files == null || files.isEmpty()) return;
        if (files.size() == 1 && files.get(0).isDirectory()) {
            shareFolderAsZip(files.get(0));
            return;
        }
        String name = files.get(0).getParentFile() != null ? files.get(0).getParentFile().getName() : files.get(0).getName();
        showShareZipConfirmDialog(name, files, () -> doShareFilesAsZip(files, name));
    }

    private void doShareFilesAsZip(List<File> files, String baseName) {
        ProgressManager pm = new ProgressManager(context, false)
                .setOperation(R.string.compressing)
                .setText(context.getString(R.string.compressing))
                .setCancellable(true)
                .setHideable(false)
                .show();
        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            File zipFile = null;
            File stagedDir = null;
            try {
                pm.control().checkpoint();
                File cacheDir = new File(context.getCacheDir(), "shared_zips");
                if (!cacheDir.exists()) cacheDir.mkdirs();
                File[] existing = cacheDir.listFiles();
                if (existing != null) {
                    long cutoff = System.currentTimeMillis() - (60 * 60 * 1000L);
                    for (File f : existing) {
                        if (f.lastModified() < cutoff) FileUtils.deleteTree(f, null);
                    }
                }
                zipFile = new File(cacheDir, io.github.abdurazaaqmohammed.domain.files.ZipShareRules.defaultInstance.baseNameOrArchiveZipName(baseName));
                if (zipFile.exists()) zipFile.delete();
                pm.setBytes(0, Math.max(1L, measureBytes(files, pm)));

                ZipParameters params = new ZipParameters();
                params.setCompressionMethod(CompressionMethod.DEFLATE);
                params.setCompressionLevel(CompressionLevel.NORMAL);
                try (ZipFile zf = new ZipFile(zipFile)) {
                    ZipTransferControl zControl = ZipTransferControl.attach(zf, pm.control());
                    ZipProgressPump pump = new ZipProgressPump(
                            zControl != null ? zControl.monitor() : zf.getProgressMonitor(),
                            pm.listener(), null);
                    pump.start();
                    try {
                        for (int i = 0; i < files.size(); i++) {
                            pm.control().checkpoint();
                            pm.setItems(i, files.size());
                            File f = files.get(i);
                            File source = f;
                            if (PrivilegeManager.Staging.needsStaging(context, f)) {
                                if (stagedDir == null) {
                                    stagedDir = new File(context.getCacheDir(), "stage_share_" + System.currentTimeMillis());
                                    stagedDir.mkdirs();
                                }
                                source = new File(stagedDir, f.getName());
                                if (f.isDirectory()) PrivilegeManager.Files.stageTree(context, f.getAbsolutePath(), source);
                                else PrivilegeManager.Files.stageFile(context, f.getAbsolutePath(), source);
                            }
                            pm.control().checkpoint();
                            if (source.isDirectory()) zf.addFolder(source, params);
                            else zf.addFile(source, params);
                            pm.setItems(i + 1, files.size());
                        }
                    } finally {
                        pump.stop();
                        if (zControl != null) zControl.detach();
                    }
                }
                pm.control().checkpoint();

                final File finalZip = zipFile;
                context.handler.post(() -> {
                    if (pm.isCancelling()) return;
                    try {
                        Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".provider", finalZip);
                        Intent intent = new Intent(Intent.ACTION_SEND);
                        intent.setType("application/zip");
                        intent.putExtra(Intent.EXTRA_STREAM, uri);
                        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        context.startActivity(Intent.createChooser(intent, context.getString(R.string.share) + " " + finalZip.getName()));
                    } catch (Exception e) {
                        new ErrorUtil(context).showError(e);
                    }
                });
            } catch (Exception e) {
                if (zipFile != null && zipFile.exists()) zipFile.delete();
                if (!TransferCancelledException.isCancellation(e) && !pm.isCancelling()) {
                    context.handler.post(() -> new ErrorUtil(context).showError(e));
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
                if (stagedDir != null) {
                    FileUtils.deleteTree(stagedDir, null);
                }
            }
        });
        pm.bindFuture(future);
    }

    public void shareMixedFilesAndFolders(List<File> folders, List<File> plainFiles) {
        if (folders == null || folders.isEmpty()) return;
        String name = io.github.abdurazaaqmohammed.domain.files.ZipShareRules.defaultInstance.mixedShareBaseName(folders.get(0).getName(), folders.size() == 1);
        List<File> all = new ArrayList<>(folders.size() + (plainFiles != null ? plainFiles.size() : 0));
        all.addAll(folders);
        if (plainFiles != null) all.addAll(plainFiles);
        showShareZipConfirmDialog(name, all, () -> doShareMixedFilesAndFolders(folders, plainFiles, name));
    }

    private void doShareMixedFilesAndFolders(List<File> folders, List<File> plainFiles, String baseName) {
        ProgressManager pm = new ProgressManager(context, false)
                .setOperation(R.string.compressing)
                .setText(context.getString(R.string.compressing))
                .setCancellable(true)
                .setHideable(false)
                .show();
        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            File zipFile = null;
            File stagedDir = null;
            try {
                pm.control().checkpoint();
                File cacheDir = new File(context.getCacheDir(), "shared_zips");
                if (!cacheDir.exists()) cacheDir.mkdirs();
                File[] existing = cacheDir.listFiles();
                if (existing != null) {
                    long cutoff = System.currentTimeMillis() - (60 * 60 * 1000L);
                    for (File f : existing) {
                        if (f.lastModified() < cutoff) FileUtils.deleteTree(f, null);
                    }
                }
                zipFile = new File(cacheDir, io.github.abdurazaaqmohammed.domain.files.ZipShareRules.defaultInstance.baseNameOrArchiveZipName(baseName));
                if (zipFile.exists()) zipFile.delete();
                pm.setBytes(0, Math.max(1L, measureBytes(folders, pm)));

                ZipParameters params = new ZipParameters();
                params.setCompressionMethod(CompressionMethod.DEFLATE);
                params.setCompressionLevel(CompressionLevel.NORMAL);
                try (ZipFile zf = new ZipFile(zipFile)) {
                    ZipTransferControl zControl = ZipTransferControl.attach(zf, pm.control());
                    ZipProgressPump pump = new ZipProgressPump(
                            zControl != null ? zControl.monitor() : zf.getProgressMonitor(),
                            pm.listener(), null);
                    pump.start();
                    try {
                        for (int i = 0; i < folders.size(); i++) {
                            pm.control().checkpoint();
                            pm.setItems(i, folders.size());
                            File f = folders.get(i);
                            File source = f;
                            if (PrivilegeManager.Staging.needsStaging(context, f)) {
                                if (stagedDir == null) {
                                    stagedDir = new File(context.getCacheDir(), "stage_share_" + System.currentTimeMillis());
                                    stagedDir.mkdirs();
                                }
                                source = new File(stagedDir, f.getName());
                                PrivilegeManager.Files.stageTree(context, f.getAbsolutePath(), source);
                            }
                            pm.control().checkpoint();
                            if (source.isDirectory()) zf.addFolder(source, params);
                            else zf.addFile(source, params);
                            pm.setItems(i + 1, folders.size());
                        }
                    } finally {
                        pump.stop();
                        if (zControl != null) zControl.detach();
                    }
                }
                pm.control().checkpoint();

                List<Uri> uris = new ArrayList<>();
                uris.add(FileProvider.getUriForFile(context, context.getPackageName() + ".provider", zipFile));

                if (plainFiles != null) {
                    for (File sf : plainFiles) {
                        pm.control().checkpoint();
                        File readableFile = sf;
                        if (SafFs.isSaf(sf) || PrivilegeManager.Staging.needsReadableCopy(context, sf)) {
                            if (PrivilegeManager.Files.fileOpsOn(context)) {
                                readableFile = PrivilegeManager.Staging.stageForRead(context, sf.getAbsolutePath());
                            }
                        }
                        if (readableFile != null && readableFile.exists()) {
                            try {
                                Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".provider", readableFile);
                                uris.add(uri);
                            } catch (Exception ignored) {}
                        }
                    }
                }
                pm.control().checkpoint();

                context.handler.post(() -> {
                    if (pm.isCancelling()) return;
                    try {
                        Intent intent = new Intent(Intent.ACTION_SEND_MULTIPLE);
                        intent.setType("*/*");
                        intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, new ArrayList<>(uris));
                        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        context.startActivity(Intent.createChooser(intent, context.getString(R.string.share) + " " + uris.size() + " files"));
                    } catch (Exception e) {
                        new ErrorUtil(context).showError(e);
                    }
                });
            } catch (Exception e) {
                if (zipFile != null && zipFile.exists()) zipFile.delete();
                if (!TransferCancelledException.isCancellation(e) && !pm.isCancelling()) {
                    context.handler.post(() -> new ErrorUtil(context).showError(e));
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
                if (stagedDir != null) {
                    FileUtils.deleteTree(stagedDir, null);
                }
            }
        });
        pm.bindFuture(future);
    }

    public void shareZipFolderAsZip(ZipEntryInfo entry) {
        if (entry == null) return;
        AtomicBoolean shown = new AtomicBoolean(false);
        AtomicReference<AlertDialog> dialogRef = new AtomicReference<>();

        Runnable showInitial = () -> {
            if (shown.compareAndSet(false, true)) {
                AlertDialog d = DialogUtil.showHorizontal(BaseDialog.builder(context)
                        .setTitle(R.string.share_zip)
                        .setMessage(context.getString(R.string.confirm_share_zip, entry.getName()))
                        .setPositiveButton(R.string.share, (dia, w) -> doShareZipFolderAsZip(entry))
                        .setNegativeButton(android.R.string.cancel, null));
                applyDialogChrome(d);
                dialogRef.set(d);
            }
        };
        context.handler.postDelayed(showInitial, 80);

        AppExecutors.io().execute(() -> {
            long size = calculateZipEntryFolderSize(entry);
            String nameWithSize = size > 0
                    ? entry.getName() + " (" + FileSize.getHumanReadableFileSize(size) + ")"
                    : entry.getName();
            context.handler.post(() -> {
                context.handler.removeCallbacks(showInitial);
                if (shown.compareAndSet(false, true)) {
                    applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(context)
                            .setTitle(R.string.share_zip)
                            .setMessage(context.getString(R.string.confirm_share_zip, nameWithSize))
                            .setPositiveButton(R.string.share, (dia, w) -> doShareZipFolderAsZip(entry))
                            .setNegativeButton(android.R.string.cancel, null)));
                } else {
                    AlertDialog d = dialogRef.get();
                    if (d != null && d.isShowing()) {
                        d.setMessage(context.getString(R.string.confirm_share_zip, nameWithSize));
                    }
                }
            });
        });
    }

    private void doShareZipFolderAsZip(ZipEntryInfo entry) {
        ProgressManager pm = new ProgressManager(context, false)
                .setOperation(R.string.compressing)
                .setText(context.getString(R.string.compressing))
                .setCancellable(true)
                .setHideable(false)
                .show();
        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            File zipFile = null;
            File stageExtractDir = null;
            try {
                pm.control().checkpoint();
                File cacheDir = new File(context.getCacheDir(), "shared_zips");
                if (!cacheDir.exists()) cacheDir.mkdirs();
                zipFile = new File(cacheDir, io.github.abdurazaaqmohammed.domain.files.ZipShareRules.defaultInstance.sanitizedEntryZipName(entry.getName()));
                if (zipFile.exists()) zipFile.delete();

                stageExtractDir = new File(context.getCacheDir(), "stage_zip_share_" + System.currentTimeMillis());
                File extractTarget = new File(stageExtractDir, entry.getName());
                extractTarget.mkdirs();

                String prefix = entry.getFullPath();
                prefix = io.github.abdurazaaqmohammed.domain.files.ZipShareRules.defaultInstance.withTrailingSlash(prefix);
                ArchiveStagingSession stagedSession = ArchiveStagingStore.getSession(entry.getZipFile());
                if (stagedSession != null && !stagedSession.isEmpty()) {
                    List<ArchiveBrowseUtil.RawEntry> baseEntries = ArchiveBrowseUtil.listEntries(
                            entry.getZipFile(), ArchiveBrowseUtil.getCachedPassword(entry.getZipFile()));
                    List<ArchiveBrowseUtil.RawEntry> overlay = ArchiveStagingStore.applyOverlay(stagedSession, baseEntries);
                    for (ArchiveBrowseUtil.RawEntry re : overlay) {
                        pm.control().checkpoint();
                        if (!re.path().startsWith(prefix)) continue;
                        String rel = re.path().substring(prefix.length());
                        if (rel.isEmpty()) continue;
                        File dest = new File(extractTarget, rel);
                        if (re.isDirectory()) {
                            //noinspection ResultOfMethodCallIgnored
                            dest.mkdirs();
                        } else {
                            if (dest.getParentFile() != null) //noinspection ResultOfMethodCallIgnored
                                dest.getParentFile().mkdirs();
                            ArchiveStagingSession.ResolvedEntry resolved = ArchiveStagingStore.resolveEntry(stagedSession, baseEntries, re.path());
                            if (resolved != null && resolved.stagedPayloadFile() != null && resolved.stagedPayloadFile().isFile()) {
                                FileUtils.copyFile(resolved.stagedPayloadFile(), dest);
                            } else {
                                String origin = resolved != null && resolved.originBasePath() != null
                                        ? resolved.originBasePath() : re.path();
                                ArchivePasswordPrompt.extractEntry(context, entry.getZipFile(), origin, dest);
                            }
                        }
                    }
                } else {
                    try (ZipFile srcZip = ZipCompat.openZip(entry.getZipFile())) {
                        for (FileHeader fh : srcZip.getFileHeaders()) {
                            pm.control().checkpoint();
                            if (fh.getFileName().startsWith(prefix)) {
                                String rel = fh.getFileName().substring(prefix.length());
                                if (rel.isEmpty()) continue;
                                if (fh.isDirectory()) {
                                    new File(extractTarget, rel).mkdirs();
                                } else {
                                    File dest = new File(extractTarget, rel);
                                    if (dest.getParentFile() != null) dest.getParentFile().mkdirs();
                                    srcZip.extractFile(fh, extractTarget.getAbsolutePath(), rel);
                                }
                            }
                        }
                    }
                }
                pm.control().checkpoint();
                pm.setBytes(0, Math.max(1L, measureBytes(extractTarget, pm)));

                ZipParameters params = new ZipParameters();
                params.setCompressionMethod(CompressionMethod.DEFLATE);
                params.setCompressionLevel(CompressionLevel.NORMAL);
                try (ZipFile outZf = new ZipFile(zipFile)) {
                    ZipTransferControl zControl = ZipTransferControl.attach(outZf, pm.control());
                    ZipProgressPump pump = new ZipProgressPump(
                            zControl != null ? zControl.monitor() : outZf.getProgressMonitor(),
                            pm.listener(), null);
                    pump.start();
                    try {
                        outZf.addFolder(extractTarget, params);
                    } finally {
                        pump.stop();
                        if (zControl != null) zControl.detach();
                    }
                }
                pm.control().checkpoint();

                final File finalZip = zipFile;
                context.handler.post(() -> {
                    if (pm.isCancelling()) return;
                    try {
                        Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".provider", finalZip);
                        Intent intent = new Intent(Intent.ACTION_SEND);
                        intent.setType("application/zip");
                        intent.putExtra(Intent.EXTRA_STREAM, uri);
                        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        context.startActivity(Intent.createChooser(intent, context.getString(R.string.share) + " " + finalZip.getName()));
                    } catch (Exception e) {
                        new ErrorUtil(context).showError(e);
                    }
                });
            } catch (Exception e) {
                if (zipFile != null && zipFile.exists()) zipFile.delete();
                if (!TransferCancelledException.isCancellation(e) && !pm.isCancelling()) {
                    context.handler.post(() -> new ErrorUtil(context).showError(e));
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
                if (stageExtractDir != null) {
                    FileUtils.deleteTree(stageExtractDir, null);
                }
            }
        });
        pm.bindFuture(future);
    }

    static boolean appReadable(File file) {
        return PrivilegeManager.Staging.canReadDirectly(file);
    }

    public void withReadableCopy(File file, ReadableCallback cb) {
        if (file == null) {
            feedback(R.string.cannot_open_item);
            return;
        }
        if (SafFs.isSaf(file)) {
            // A provider document is answered by staging a real copy first;
            // every handler below then works on it unchanged.
            feedback(R.string.reading_from_provider);
            AppExecutors.io().execute(() -> {
                try {
                    File staged = PrivilegeManager.Staging.stageForRead(context, file.getAbsolutePath());
                    context.handler.post(() -> {
                        if (context.isFinishing() || context.isDestroyed()) return;
                        try {
                            cb.onReady(staged);
                        } catch (Exception e) {
                            new ErrorUtil(context).showError(e);
                        }
                    });
                } catch (Exception e) {
                    context.handler.post(() -> {
                        if (context.isFinishing() || context.isDestroyed()) return;
                        new ErrorUtil(context).showError(e);
                    });
                }
            });
            return;
        }
        try {
            if (file != null) {
                // If path is under /mnt/media_rw/[UUID], check if equivalent /storage/[UUID] exists and is readable directly
                String p = file.getAbsolutePath();
                if (p.startsWith("/mnt/media_rw/")) {
                    String sub = p.substring("/mnt/media_rw/".length());
                    File alt = new File("/storage/" + sub);
                    if (alt.exists() && alt.canRead() && appReadable(alt)) {
                        cb.onReady(alt);
                        return;
                    }
                }
                if (file.exists() && file.canRead() && appReadable(file)
                        && !PrivilegeManager.Staging.needsReadableCopy(context, file)) {
                    cb.onReady(file);
                    return;
                }
            }
        } catch (Exception e) {
            new ErrorUtil(context).showError(e);
            return;
        }
        if (!PrivilegeManager.Files.fileOpsOn(context)) {
            feedback(R.string.cannot_open_permission_denied);
            return;
        }
        // Copying through the privileged backend can take a while for large
        // files, but finishes near-instantly for small ones. Show the notice
        // only when staging is still running after a short delay, and retract
        // it as soon as the copy settles.
        Runnable stagedNotice = () -> {
            if (!context.isFinishing() && !context.isDestroyed()) {
                feedback(R.string.reading_with_elevated_access);
            }
        };
        context.handler.postDelayed(stagedNotice, 600);
        AppExecutors.io().execute(() -> {
            try {
                File staged = PrivilegeManager.Staging.stageForRead(context, file.getAbsolutePath());
                context.handler.removeCallbacks(stagedNotice);
                context.handler.post(() -> {
                    if (context.isFinishing() || context.isDestroyed()) return;
                    try {
                        cb.onReady(staged);
                    } catch (Exception e) {
                        new ErrorUtil(context).showError(e);
                    }
                });
            } catch (Exception e) {
                context.handler.removeCallbacks(stagedNotice);
                context.handler.post(() -> {
                    if (context.isFinishing() || context.isDestroyed()) return;
                    new ErrorUtil(context).showError(e);
                });
            }
        });
    }

    /** True when staging this file routes through Shizuku rather than root. */
    private boolean stagedViaShizuku(File original) {
        try {
            return PrivilegeManager.active(context) == PrivilegeManager.Backend.SHIZUKU
                    && PrivilegeManager.Files.needsElevated(context, original.getAbsolutePath());
        } catch (Exception e) {
            return false;
        }
    }

    private int stagedOpenedMessage(File original) {
        if (SafFs.isSaf(original)) return R.string.opened_from_provider;
        return stagedViaShizuku(original) ? R.string.opened_with_shizuku : R.string.opened_with_root;
    }

    private Intent rootAwareEditorIntent(File readable, File original) {
        return rootAwareEditorIntent(readable, original, true);
    }

    private Intent rootAwareEditorIntent(File readable, File original, boolean announce) {
        Intent i = new Intent(context, TextEditorActivity.class);
        if (readable != null && original != null
                && !readable.getAbsolutePath().equals(original.getAbsolutePath())) {
            i.putExtra("rootOriginalPath", original.getAbsolutePath());
            // The editor saves through PrivilegeManager.Staging.writeBack, which streams a
            // provider path back into its document; say so instead of "root".
            if (announce) feedback(stagedOpenedMessage(original));
        }
        return i;
    }

    /**
     * Opens several files as tabs in the built-in text editor (singleTop
     * routes each launch into the already-open editor). The first file is
     * relaunched last so it ends up selected; the editor dedups by path /
     * rootOriginalPath, so the relaunch never creates a duplicate tab.
     */
    public void openTextEditors(List<File> files) {
        if (files == null || files.isEmpty()) return;
        int count = Math.min(files.size(), MAX_TEXT_EDITORS_AT_ONCE);
        for (int i = 0; i < count; i++) {
            File f = files.get(i);
            if (f == null) continue;
            withReadableCopy(f, readable -> {
                context.startActivity(rootAwareEditorIntent(readable, f, false)
                        .putExtra("path", readable.getAbsolutePath()));
                notifyFileOpened(readable);
            });
        }
        if (count > 1 && files.get(0) != null) {
            File first = files.get(0);
            withReadableCopy(first, readable -> {
                context.startActivity(rootAwareEditorIntent(readable, first, false)
                        .putExtra("path", readable.getAbsolutePath()));
                notifyFileOpened(readable);
            });
        }
    }

    private static final int MAX_TEXT_EDITORS_AT_ONCE = 50;

    private void openTextEditorRootAware(File file) {
        withReadableCopy(file, readable -> {
            context.startActivity(rootAwareEditorIntent(readable, file)
                    .putExtra("path", readable.getAbsolutePath()));
            notifyFileOpened(readable);
        });
    }

    private void openTextEditorWithOriginal(File readable, File original) {
        if (readable == null || !readable.isFile()) {
            feedback(R.string.cannot_open_item);
            return;
        }
        File orig = original != null ? original : readable;
        context.startActivity(rootAwareEditorIntent(readable, orig)
                .putExtra("path", readable.getAbsolutePath()));
        notifyFileOpened(readable);
    }

    private void openPagedTextEditor(File readable, File original) {
        if (readable == null || !readable.isFile()) {
            feedback(R.string.cannot_open_item);
            return;
        }
        File orig = original != null ? original : readable;
        Intent intent = new Intent(context, PagedTextEditorActivity.class)
                .putExtra("path", readable.getAbsolutePath());
        if (!readable.getAbsolutePath().equals(orig.getAbsolutePath())) {
            intent.putExtra("rootOriginalPath", orig.getAbsolutePath());
            feedback(stagedOpenedMessage(orig));
        }
        context.startActivity(intent);
    }

    private void openHexEditorWithOriginal(File readable, File original) {
        openHexEditorWithOriginal(readable, original, -1);
    }

    private void openHexEditorWithOriginal(File readable, File original, long offset) {
        if (readable == null || !readable.isFile()) {
            feedback(R.string.cannot_open_item);
            return;
        }
        File orig = original != null ? original : readable;
        Intent i = new Intent(context, HexEditorActivity.class)
                .putExtra("path", readable.getAbsolutePath());
        if (offset >= 0) {
            i.putExtra("offset", offset);
        }
        if (!readable.getAbsolutePath().equals(orig.getAbsolutePath())) {
            i.putExtra("rootOriginalPath", orig.getAbsolutePath());
            feedback(stagedOpenedMessage(orig));
        }
        context.startActivity(i);
        notifyFileOpened(readable);
    }

    /**
     * Opens {@code file} in the built-in text editor. When the file was staged out of an
     * archive, the archive and entry path are forwarded (with request code 757) so the
     * editor returns through {@code handleModifiedFileResult} and MainActivity can offer to
     * add the edit back to the archive.
     */
    private void openTextEditor(File file, File zipFile, String zipEntryPath) {
        if (zipFile != null && zipEntryPath != null && !zipEntryPath.isEmpty()) {
            context.startActivityForResult(new Intent(context, TextEditorActivity.class)
                    .putExtra("zf", zipFile.getPath())
                    .putExtra("zipEntryPath", zipEntryPath)
                    .putExtra("path", file.getAbsolutePath()),
                    ReContract.REQUEST_CODE_MODIFIED_FILE);
            return;
        }
        openTextEditorRootAware(file);
    }

    private void openHexEditorRootAware(File file) {
        openHexEditorRootAware(file, null, null);
    }

    private void openHexEditorRootAware(File file, File zipFile, String zipEntryPath) {
        withReadableCopy(file, readable -> {
            Intent i = new Intent(context, HexEditorActivity.class)
                    .putExtra("path", readable.getAbsolutePath());
            if (zipFile != null) {
                i.putExtra("zf", zipFile.getAbsolutePath());
                i.putExtra("zipFilePath", zipFile.getAbsolutePath());
            }
            if (zipEntryPath != null) {
                i.putExtra("zipEntryPath", zipEntryPath);
            }
            if (!readable.getAbsolutePath().equals(file.getAbsolutePath())) {
                i.putExtra("rootOriginalPath", file.getAbsolutePath());
                feedback(stagedOpenedMessage(file));
            }
            if (zipFile != null || zipEntryPath != null) context.startActivityForResult(i, ReContract.REQUEST_CODE_MODIFIED_FILE);
            else context.startActivity(i);
            notifyFileOpened(readable);
        });
    }

    private void restoreBakRootAware(File bakFile, File origFile, String fileName) {
        String bakPath = bakFile.getPath();
        String origPath = origFile.getPath();
        boolean useElevated = PrivilegeManager.Files.fileOpsOn(context)
                && (PrivilegeManager.Staging.needsStaging(context, bakPath) || PrivilegeManager.Staging.needsStaging(context, origPath));
        if (useElevated) {
            AppExecutors.io().execute(() -> {
                try {
                    boolean origExists = PrivilegeManager.Files.exists(context, origPath) || origFile.exists();
                    if (origExists) PrivilegeManager.Files.rename(context, origPath, origPath + "_tmp_.bak", true);
                    PrivilegeManager.Files.rename(context, bakPath, origPath, true);
                    if (origExists) PrivilegeManager.Files.rename(context, origPath + "_tmp_.bak", bakPath, true);
                    context.handler.post(() -> context.loadFolderInPane(
                            bakFile.getParentFile() != null ? bakFile.getParentFile() : new File("/"), pane1));
                } catch (Exception e) {
                    context.handler.post(() -> new ErrorUtil(context).showError(e));
                }
            });
            return;
        }
        boolean origExists = origFile.exists();
        File tmpFile = new File(origPath + "_tmp_.bak");
        if (origExists) {
            //noinspection ResultOfMethodCallIgnored
            origFile.renameTo(tmpFile);
        }
        //noinspection ResultOfMethodCallIgnored
        bakFile.renameTo(new File(origPath));
        if (origExists) {
            //noinspection ResultOfMethodCallIgnored
            tmpFile.renameTo(new File(bakPath));
        }
        context.handler.post(() -> context.loadFolderInPane(
                bakFile.getParentFile() != null ? bakFile.getParentFile() : new File("/"), pane1));
    }

    private void showSplitApkMenu(File readable, String displayName) {
        String[] items = new String[] {
                context.rss.getString(R.string.install),
                context.rss.getString(R.string.view),
                context.rss.getString(R.string.apk_info),
                context.rss.getString(R.string.antisplit_merge_to_apk)
        };
        dialogUtil.styleAlertDialog(
                dialogUtil.getDialogBuilder().setSingleChoiceItems(items, -1, (dialog, which) -> {
                    dialog.dismiss();
                    try {
                        switch (which) {
                            case 0:
                                if (LegacyUtils.aboveSdk20) {
                                    AppExecutors.io().execute(() -> {
                                        try (ZipFile zf = new ZipFile(readable)) {
                                            List<File> apkFiles = new ArrayList<>();
                                            File tmpDir = new File(context.getCacheDir(), "split_install_" + System.currentTimeMillis());
                                            //noinspection ResultOfMethodCallIgnored
                                            tmpDir.mkdirs();
                                            for (FileHeader fh : zf.getFileHeaders()) {
                                                if (fh.getFileName().toLowerCase(Locale.ROOT).endsWith(".apk")) {
                                                    File tmpApk = new File(tmpDir, new File(fh.getFileName()).getName());
                                                    try (InputStream is = zf.getInputStream(fh);
                                                         FileOutputStream fos = new FileOutputStream(tmpApk)) {
                                                        byte[] buf = new byte[65536];
                                                        int n;
                                                        while ((n = is.read(buf)) != -1) fos.write(buf, 0, n);
                                                    } catch (EOFException | ZipException cappedRead) {
                                                        ZipCompat.extractEntryTolerant(readable, fh.getFileName(), tmpApk);
                                                    }
                                                    apkFiles.add(tmpApk);
                                                }
                                            }
                                            if (!apkFiles.isEmpty()) {
                                                InstallUtil.installSplitApksWithDialog(context, apkFiles, displayName);
                                            } else {
                                                AppExecutors.runOnUiIfAlive(context, () -> feedback(R.string.no_apk_files_found));
                                            }
                                        } catch (OutOfMemoryError oom) {
                                            // Errors are not caught below; a huge
                                            // .apks should fail with a message,
                                            // not a crash.
                                            AppExecutors.runOnUiIfAlive(context, () -> feedback(R.string.out_of_memory_operation));
                                        } catch (Exception e) {
                                            AppExecutors.runOnUiIfAlive(context, () -> new ErrorUtil(context).showError(e));
                                        }
                                    });
                                } else {
                                    feedback(context.getString(R.string.split_install_unsupported));
                                    context.handler.postDelayed(() -> feedback(context.getString(R.string.split_install_hint)), 1500);
                                }
                                break;
                            case 1:
                                context.loadZipFolderInPane(readable, "", pane1, true);
                                break;
                            case 2:
                                // App/APK Info of the base APK inside the APKS
                                AppExecutors.io().execute(() -> {
                                    try (ZipFile zf = new ZipFile(readable)) {
                                        FileHeader baseHeader = null;
                                        for (FileHeader fh : zf.getFileHeaders()) {
                                            String fn = fh.getFileName().toLowerCase(Locale.ROOT);
                                            if (fn.endsWith("base.apk")) {
                                                baseHeader = fh;
                                                break;
                                            } else if (baseHeader == null && fn.endsWith(".apk")) {
                                                baseHeader = fh;
                                            }
                                        }
                                        if (baseHeader != null) {
                                            File tmpApk = new File(context.getCacheDir(), "split_base_" + System.currentTimeMillis() + ".apk");
                                            try (InputStream is = zf.getInputStream(baseHeader);
                                                 FileOutputStream fos = new FileOutputStream(tmpApk)) {
                                                byte[] buf = new byte[65536];
                                                int n;
                                                while ((n = is.read(buf)) != -1) fos.write(buf, 0, n);
                                            } catch (Exception e) {
                                                ZipCompat.extractEntryTolerant(readable, baseHeader.getFileName(), tmpApk);
                                            }
                                            File finalTmpApk = tmpApk;
                                            String baseName = new File(baseHeader.getFileName()).getName();
                                            AppExecutors.runOnUiIfAlive(context, () -> {
                                                if (apkTools != null) apkTools.showApkInfoDialog(finalTmpApk, baseName, true);
                                            });
                                        } else {
                                            AppExecutors.runOnUiIfAlive(context, () -> feedback(R.string.no_apk_files_found));
                                        }
                                    } catch (Exception e) {
                                        AppExecutors.runOnUiIfAlive(context, () -> new ErrorUtil(context).showError(e));
                                    }
                                });
                                break;
                            case 3:
                                MergeUtil.showAntisplitDialog(readable, context);
                                break;
                        }
                    } catch (Exception e) {
                        new ErrorUtil(context).showError(e);
                    }
                }).create());
    }

    private void showArscOpenWith(File arscFile, File apkFile, String entryPath, String sourceFilePath) {
        ReGateway re = ReGatewayHolder.gateway();
        String[] options = {context.rss.getString(R.string.arsc_editor_plus), context.rss.getString(R.string.arsc_editor), context.rss.getString(R.string.translation_mode), context.rss.getString(R.string.resource_querier)};
        String[] modes = {
                ReContract.ARSC_MODE_PLUS,
                ReContract.ARSC_MODE_EDITOR,
                ReContract.ARSC_MODE_TRANSLATE,
                ReContract.ARSC_MODE_QUERIER};
        dialogUtil.styleAlertDialog(dialogUtil.getDialogBuilder()
                .setTitle(R.string.open_with)
                .setSingleChoiceItems(options, -1, (dialog, which) -> {
                    dialog.dismiss();
                    Intent arscIntent = ReContract.ARSC_MODE_TRANSLATE.equals(modes[which])
                            ? re.arscTranslationIntent(context, arscFile, apkFile, entryPath, sourceFilePath)
                            : re.arscEditorIntent(context, modes[which], arscFile, apkFile, entryPath, sourceFilePath);
                    if (arscIntent == null) return;
                    // Outside an archive the editor edits a staged copy and writes
                    // it back over sourceFilePath when the user exits after saving.
                    if (apkFile == null && sourceFilePath != null) {
                        context.startActivity(arscIntent);
                        return;
                    }
                    if (apkFile != null) context.startActivityForResult(arscIntent, ReContract.REQUEST_CODE_MODIFIED_FILE);
                    else context.startActivity(arscIntent);
                }).create());
    }

    private static UiPrefsPort uiPrefs() {
        return ServiceLocator.get().uiPrefs();
    }
}

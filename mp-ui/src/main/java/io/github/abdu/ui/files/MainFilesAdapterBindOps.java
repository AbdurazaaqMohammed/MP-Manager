package io.github.abdu.ui.files;

import io.github.abdu.ui.main.SwipeTouchListener;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.domain.apk.ApkInfoFormatRules;
import io.github.abdu.domain.files.ZipEntryInfo;
import io.github.abdu.plugins.ipc.ExternalActions;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginContracts;
import io.github.abdu.plugins.ipc.PluginThemeRequests;
import io.github.abdu.plugins.ipc.PluginTrust;
import io.github.abdu.ui.common.components.MpFeedback;
import io.github.abdu.ui.common.views.FileNameTextView;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdu.util.io.SafFile;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

// MainFilesArrayAdapter row binding and external plugin actions. Bodies move verbatim from MainFilesArrayAdapter.
public final class MainFilesAdapterBindOps {
    private MainFilesAdapterBindOps() {}

    public static MainFilesArrayAdapter.ViewHolder onCreateViewHolder(MainFilesArrayAdapter host, @NonNull ViewGroup parent, int viewType) {
        MainFilesArrayAdapter.ViewHolder holder = new MainFilesArrayAdapter.ViewHolder(
                LayoutInflater.from(host.context).inflate(R.layout.list_file, parent, false));
        // One gesture detector per row view instead of per bind: building one
        // allocated a GestureDetector and two interpolators on every bind.
        holder.touchListener = new SwipeTouchListener(
                host.context,
                v -> {
                    View.OnClickListener l = holder.boundClickListener;
                    if (l != null) l.onClick(v);
                },
                v -> {
                    View.OnLongClickListener l = holder.boundLongClickListener;
                    return l != null && l.onLongClick(v);
                },
                () -> {
                    int live = holder.getBindingAdapterPosition();
                    return live != RecyclerView.NO_POSITION ? live : holder.lastBoundPosition;
                },
                host,
                host.pane1 ? 1 : 2);
        holder.itemView.setOnTouchListener(holder.touchListener);
        return holder;
    }

    public static void onBindViewHolder(MainFilesArrayAdapter host, MainFilesArrayAdapter.ViewHolder holder, int position) {
        final View convertView = holder.itemView;
        // Point the row's gesture detector at this adapter before anything can
        // dispatch, so a recycled row never drives the adapter it was created for.
        if (holder.touchListener != null) holder.touchListener.rebind(host, host.pane1 ? 1 : 2);
        position = holder.getBindingAdapterPosition();
        if (position < 0 || position >= host.values.length) return;
        holder.lastBoundPosition = position;
        Object item = host.values[position];
        File file;
        ZipEntryInfo entry;
        String fileName;

        holder.fileNameView.setText("");
        holder.fileDateView.setText("");
        holder.fileIconView.setImageDrawable(null);
        if (holder.appBadgeView != null) {
            holder.appBadgeView.setImageDrawable(null);
            holder.appBadgeView.setVisibility(View.GONE);
            holder.appBadgeView.setTag(null);
        }

        host.rowStyle.apply(convertView, holder.fileNameView, holder.fileIconView);

        if (host.isInZip) {
            entry = (ZipEntryInfo) item;
            host.iconLoader.setupZipEntryView(entry, holder.fileIconView, holder.fileDateView);
            file = null;
            FileNameTextView.setFileName(holder.fileNameView, fileName = entry.getName(), entry.isDirectory());
            if (holder.appBadgeView != null) holder.appBadgeView.setVisibility(View.GONE);
        } else {
            entry = null;
            file = (File) item;
            FileNameTextView.setFileName(
                    holder.fileNameView,
                    fileName = (position == 0 ? ".." : file.getName()),
                    position == 0 || MainFilesAdapterRowOps.isDirCached(host, file));
            if (position == 0) {
                host.iconLoader.setupUpView(holder.fileIconView, holder.fileDateView);
                if (holder.appBadgeView != null) holder.appBadgeView.setVisibility(View.GONE);
            } else {
                host.iconLoader.setupFileView(file, holder.fileIconView, holder.fileDateView);
                if (host.isSearchResultsMode) {
                    holder.fileDateView.setVisibility(View.VISIBLE);
                    // getParent() of a SafFile is the percent-encoded synthetic path;
                    // show the decoded document location instead.
                    File parentFile = file.getParentFile();
                    holder.fileDateView.setText(parentFile != null ? SafFile.displayPathOf(parentFile) : "");
                    if (holder.appBadgeView != null) {
                        holder.appBadgeView.setImageResource(R.drawable.ic_link_24);
                        holder.appBadgeView.setVisibility(View.VISIBLE);
                    }
                } else if (holder.appBadgeView != null) {
                    if (MainFilesAdapterRowOps.isSymlink(file)) {
                        holder.appBadgeView.setImageResource(R.drawable.ic_link_24);
                        holder.appBadgeView.setVisibility(View.VISIBLE);
                    } else if (file.getParent() != null) {
                        host.iconLoader.requestRowBadge(file, holder.appBadgeView, file.getParent());
                    } else {
                        holder.appBadgeView.setVisibility(View.GONE);
                    }
                }
            }
        }

        boolean selected = host.selectedPositions.contains(position);
        // colorSecondaryContainer is the Material 3 selected-row color: a soft
        // tint that keeps the row's normal text readable in every theme,
        // unlike the previous Color.DKGRAY which swallowed dark text in the
        // light theme.
        int background = selected ? MaterialColors.getColor(convertView,
                com.google.android.material.R.attr.colorSecondaryContainer, Color.TRANSPARENT)
                : Color.TRANSPARENT;
        if (holder.appliedBackgroundColor != background) {
            convertView.setBackgroundColor(background);
            holder.appliedBackgroundColor = background;
        }
        try {
            Integer diffColor = host.context.getDiffColor(host.pane1, fileName);
            if (diffColor != null) {
                holder.fileNameView.setTextColor(diffColor);
            } else if (host.context.isGreen(host.pane1, fileName)) {
                holder.fileNameView.setTextColor(host.GREEN_NAME);
            } else {
                holder.fileNameView.setTextColor(holder.defaultNameColor);
            }
        } catch (Exception ignored) {}
        boolean isHidden = false;
        if (position > 0) {
            if (file != null) {
                // Name check covers File/RootFile/ShizukuFile isHidden() (all
                // name-based); SafFile.isHidden() is always false. Dropping
                // the call avoids a redundant per-row check.
                isHidden = file.getName().startsWith(".") || host.listPrefs.manuallyHidden().contains(file.getPath());
            } else if (entry != null) {
                isHidden = entry.getName().startsWith(".") || host.listPrefs.manuallyHidden().contains(entry.getFullPath());
            }
        }
        if (isHidden) {
            holder.fileNameView.setAlpha(0.55f);
            holder.fileIconView.setAlpha(0.55f);
        } else {
            holder.fileNameView.setAlpha(1.0f);
            holder.fileIconView.setAlpha(1.0f);
        }
        final int finalPosition = position;
        final File finalFile = file;
        final ZipEntryInfo finalEntry = entry;
        final String finalFileName = fileName;
        final Object finalItem = item;
        holder.pinView.setVisibility(position > 0 && file != null && MainFilesAdapterRowOps.isDirCached(host, file)
                && host.pinnedFolders.contains(MainFilesAdapterAccessOps.folderPins().key(file)) ? View.VISIBLE : View.GONE);

final View.OnClickListener originalClickListener;
        if (finalPosition == 0) {
            // Parent row: never routed through the value at index 0, whose type
            // differs between plain folders (File) and archives (ZipEntryInfo).
            // Multi-select taps are intercepted by the touch listener before this
            // listener runs, so no mode check is needed here.
            originalClickListener = v -> MainFilesAdapterNavOps.goUp(host, false);
        } else {
            originalClickListener = host.isMultiSelectMode() ? v -> {
                host.context.clearGreen(host.pane1);
                host.context.setSelectedPane(host.pane1 ? 1 : 2);
                MainFilesMultiSelectOps.handleMultiSelect(host, finalPosition);
            } : !host.isInZip && finalFile != null ?
                v -> MainFilesAdapterRowOps.handleRowClick(host, finalFile, finalFileName) : (View.OnClickListener) v -> {
                    host.context.clearGreen(host.pane1);
                    host.context.setSelectedPane(host.pane1 ? 1 : 2);
                    if (host.isInZip)
                        host.fileOps.handleZipEntryClick(finalEntry);
                    else
                        host.context.loadFolderInPaneAsync(finalFile, host.pane1);
                };
        }

        holder.boundClickListener = originalClickListener;
        if (finalPosition == 0) {
            holder.boundLongClickListener = v -> true;
        } else {
            holder.boundLongClickListener = v -> {
                MainFilesFileMenuOps.showRowMenu(host, holder.getBindingAdapterPosition(), finalFile, finalEntry, finalFileName, finalItem);
                return true;
            };
        }
    }

    /**
     * Shared runner for external (out-of-process) file actions, used by the
     * file menu (legacy actions and filemenu.extra hooks alike) and by the
     * ELF options dialog (dialog.elf.extra hooks). Grants are intent-only:
     * READ flags on the request plus the data/ClipData URIs; Android manages
     * the one-shot grant lifetime and no persistent package grant is made, so
     * no raw path ever crosses the boundary. Dispatch always goes through
     * {@link ExternalActions#intent} so hook entries carry their own public
     * action plus plugin/hook/contract and theme extras, and an optional
     * theme request in the result is surfaced by the parent handler.
     */
    public static void runExternalFileAction(MainActivity context,
                                             ExternalActions.Entry entry,
                                             List<File> files, List<Uri> uris,
                                             Runnable onResultCleanup) {
        Runnable cleanup = () -> {
            if (onResultCleanup != null) {
                try { onResultCleanup.run(); } catch (Exception ignored) {}
            }
        };
        try {
            if (context == null || context.isFinishing() || context.isDestroyed()
                    || entry == null || entry.plugin == null
                    || files == null || files.isEmpty() || files.size() > 64
                    || uris == null || uris.size() != files.size()) {
                cleanup.run();
                return;
            }
            Intent intent = ExternalActions.intent(context, entry,
                    PluginContracts.ACTION_FILE_MENU);
            ArrayList<String> names = new ArrayList<>();
            for (File f : files) names.add(f.getName());
            intent.putStringArrayListExtra(PluginContracts.EXTRA_FILE_NAMES, names);
            String mime = context.getContentResolver().getType(uris.get(0));
            if (mime == null) mime = "application/octet-stream";
            intent.setDataAndType(uris.get(0), mime);
            intent.putExtra(PluginContracts.EXTRA_MIME, mime);
            ClipData clip = ClipData.newRawUri("files", uris.get(0));
            for (int i = 1; i < uris.size(); i++) clip.addItem(new ClipData.Item(uris.get(i)));
            intent.setClipData(clip);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            PluginTrust.ensureTrusted(context, entry.plugin, () ->
                    context.launchExternalFile(intent, result -> {
                        try {
                            Intent data = result == null ? null : result.getData();
                            if (result != null && result.getResultCode() == Activity.RESULT_OK) {
                                PluginThemeRequests.handle(context, entry, data);
                            }
                            String msg = data == null ? null : data.getStringExtra(
                                    PluginContracts.EXTRA_MESSAGE);
                            if (msg == null || msg.isEmpty()) {
                                msg = result != null
                                        && result.getResultCode() == Activity.RESULT_OK
                                        ? "Done" : "Cancelled";
                            }
                            if (!context.isFinishing() && !context.isDestroyed()) {
                                MpFeedback.show(context, ApkInfoFormatRules.defaultInstance.boundedPluginMessage(msg),
                                        context.findViewById(R.id.bottomBar));
                            }
                        } catch (Exception ignored) {
                        } finally {
                            cleanup.run();
                        }
                    }), cleanup);
        } catch (Exception ignored) {
            cleanup.run();
        }
    }

    /** Four-arg convenience for callers without result cleanup. */
    public static void runExternalFileAction(MainActivity context,
                                             ExternalActions.Entry entry,
                                             List<File> files, List<Uri> uris) {
        runExternalFileAction(context, entry, files, uris, null);
    }
}

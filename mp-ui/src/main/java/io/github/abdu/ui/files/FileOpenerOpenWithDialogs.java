package io.github.abdu.ui.files;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.common.util.PopupMenus;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ColorUtil;
import io.github.abdu.util.misc.ErrorUtil;
import io.github.abdu.util.text.MimeUtil;
import android.content.Context;
import android.graphics.Color;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Open-with grid dialog extracted from FileOpener: tool tiles, MIME rows, defaults. */
public final class FileOpenerOpenWithDialogs {
    private FileOpenerOpenWithDialogs() {}

    public static void showOpenWithDialog(FileOpener opener, File file, String fileName) {
        try {
            opener.host.clearGreen(opener.pane1);
        } catch (Exception ignored) {}
        showOpenWithDialog(opener, file, fileName, null, null);
    }

    /**
     * @param zipFile       the archive a {@code file} was staged from, or null for normal files
     * @param zipEntryPath  the entry path inside {@code zipFile}, or null
     */
    public static void showOpenWithDialog(FileOpener opener, File file, String fileName, File zipFile, String zipEntryPath) {
        showOpenWithDialog(opener, file, fileName, zipFile, zipEntryPath, null);
    }

    public static void showOpenWithDialog(FileOpener opener, File file, String fileName, File zipFile, String zipEntryPath, File originalFile) {
        if (file == null) {
            opener.feedback(R.string.cannot_open_item);
            return;
        }
        final List<OpenWithOrder.Option> visibleOptions = new ArrayList<>();
        final List<String> actionIds = new ArrayList<>();
        final List<String> actionNames = new ArrayList<>();
        final List<Integer> actionIcons = new ArrayList<>();

        final float density = opener.host.hostContext().getResources().getDisplayMetrics().density;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(opener.host.hostContext());
        Context dialogContext = builder.getContext();
        final int onSurfaceColor = MaterialColors.getColor(dialogContext,
                com.google.android.material.R.attr.colorOnSurface, android.graphics.Color.BLACK);

        TypedValue rippleTv = new TypedValue();
        final boolean hasRipple = dialogContext.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, rippleTv, true);

        final androidx.appcompat.app.AlertDialog[] dialogRef = new androidx.appcompat.app.AlertDialog[1];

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
        gridView.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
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
                LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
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
                        opener.runBuiltinTool(actionIds.get(pos), file, fileName, zipFile, zipEntryPath, originalFile);
                    } catch (Exception e) {
                        new ErrorUtil(((android.app.Activity) opener.host.hostContext())).showError(e);
                    }
                });
                item.setOnLongClickListener(v -> {
                    int pos = holder.getBindingAdapterPosition();
                    if (pos < 0 || pos >= actionIds.size()) return true;
                    String key = FileOpener.builtinDefaultKey(fileName);
                    AppSettingsPrefsPort longPrefs = UiPortsPrefs.appSettingsPrefs();
                    String current = longPrefs.getString(key, null);
                    String id = actionIds.get(pos);
                    boolean isDef = id.equals(current);
                    PopupMenus.show(v,
                            menu -> menu.add(opener.host.hostContext().getString(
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
                String defId = UiPortsPrefs.appSettingsPrefs()
                        .getString(FileOpener.builtinDefaultKey(fileName), null);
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
            visibleOptions.addAll(OpenWithOrder.visibleOptions(opener.host.hostContext()));
            actionIds.clear();
            actionNames.clear();
            actionIcons.clear();
            for (OpenWithOrder.Option opt : visibleOptions) {
                if (OpenWithOrder.BUILTIN_DEX_COMPARE.equals(opt.id) && !FileOpener.isCompareDiffName(fileName)) continue;
                actionIds.add(opt.id);
                actionNames.add(opener.host.hostContext().getString(opt.labelRes));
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
        titleView.setText(opener.host.rss().getString(R.string.open_with) + ": " + fileName);
        titleView.setTextSize(16);
        AppFont.bold(titleView);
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
        editButton.setContentDescription(opener.host.hostContext().getString(R.string.edit));
        ColorUtil.changeImageColor(editButton.getDrawable(), onSurfaceColor);
        editButton.setOnClickListener(v -> OpenWithOrder.showCustomizer(((android.app.Activity) opener.host.hostContext()), populateOptions));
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
            initialReported = MimeUtil.getReportedMimeType(opener.host.hostContext(), file);
            reportedView.setText(opener.host.hostContext().getString(R.string.reported_mime) + ": " + initialReported);
        } catch (Exception ignored) {
        }
        AppSettingsPrefsPort openWithPrefs = UiPortsPrefs.appSettingsPrefs();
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
            opener.host.mainHandler().post(() -> {
                try {
                    actualView.setText(opener.host.hostContext().getString(R.string.real_mime) + ": " + (real != null ? real : "—"));
                } catch (Exception ignored) {
                }
            });
        });

        var dialog = DialogUtil.showStyled(builder
                .setCustomTitle(header)
                .setView(content)
                .setNeutralButton(opener.host.rss().getString(R.string.more), (d, w) -> opener.withReadableCopy(file,
                        readable -> opener.showAppsForMime(readable, fileName, useActualSwitch.isChecked()))));
        dialogRef[0] = dialog;
    }

    private static final String PREF_OPEN_WITH_USE_ACTUAL_MIME = "openwith_use_actual_mime";
}
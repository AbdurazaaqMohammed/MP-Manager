package io.github.abdurazaaqmohammed.feature.apk;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.apk.extract.PackageDetails;
import io.github.abdurazaaqmohammed.domain.apk.extract.AppDetailItemInfo;
import io.github.abdurazaaqmohammed.domain.apk.extract.PackageDetails;
import io.github.abdurazaaqmohammed.domain.apk.extract.PackageInstallQueryPort;
import io.github.abdurazaaqmohammed.ui.apk.APKExtractorActivity;
import io.github.abdurazaaqmohammed.re.apk.SignatureInfoDialog;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.MarqueeTextHelper;
import io.github.abdurazaaqmohammed.ui.common.util.MenuEditTipDialog;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.apk.AppRecyclerViewAdapter;
import io.github.abdurazaaqmohammed.util.io.CopyUtil;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;


import android.content.ClipData;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.text.format.Formatter;
import android.util.TypedValue;
import android.view.DragEvent;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;


import java.io.File;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class AppDetailsDialog {

    private AppDetailsDialog() {
    }

    private static boolean isEditMode = false;

    private static PackageInstallQueryPort detailsQuery() {
        return ServiceLocator.get().apkExtractPackageInstallQuery();
    }

    /** UI-owned label and icon resources for each detail/action id (domain items carry pure values only). */
    private static final Map<String, int[]> ITEM_RESOURCES;

    static {
        Map<String, int[]> m = new HashMap<>();
        m.put("detail:version", new int[]{R.string.version_name, R.drawable.baseline_info_24});
        m.put("detail:apk_size", new int[]{R.string.apk_size, R.drawable.baseline_info_24});
        m.put("detail:signature", new int[]{R.string.signature, R.drawable.baseline_check_circle_24});
        m.put("detail:first_install", new int[]{R.string.first_install_date, R.drawable.baseline_info_24});
        m.put("detail:last_updated", new int[]{R.string.last_updated_date, R.drawable.baseline_info_24});
        m.put("detail:apk_dir", new int[]{R.string.apk_dir, R.drawable.folder_24px});
        m.put("detail:data_dir", new int[]{R.string.data_dir, R.drawable.folder_24px});
        m.put("detail:ext_data", new int[]{R.string.ext_data_dir, R.drawable.folder_24px});
        m.put("detail:target_sdk", new int[]{R.string.target_sdk, R.drawable.baseline_info_24});
        m.put("detail:min_sdk", new int[]{R.string.min_sdk, R.drawable.baseline_info_24});
        m.put("detail:installer", new int[]{R.string.installer, R.drawable.baseline_info_24});
        m.put("detail:initiator", new int[]{R.string.install_initiator, R.drawable.baseline_info_24});
        m.put("detail:origin", new int[]{R.string.install_origin, R.drawable.baseline_info_24});
        m.put("detail:status", new int[]{R.string.status_label, R.drawable.baseline_info_24});

        m.put("action:extract", new int[]{R.string.extract_apk, R.drawable.save_24px});
        m.put("action:share", new int[]{R.string.share_apk, R.drawable.baseline_share_24});
        m.put("action:play_store", new int[]{R.string.open_in_play_store, R.drawable.baseline_open_in_new_24});
        m.put("action:launch", new int[]{R.string.launch, R.drawable.baseline_open_in_new_24});
        m.put("action:app_info", new int[]{R.string.app_info, R.drawable.baseline_info_24});
        m.put("action:uninstall", new int[]{R.string.uninstall, R.drawable.baseline_delete_24});

        m.put("action:extract_icon", new int[]{R.string.extract_icon, R.drawable.image_24px});
        m.put("action:extract_res", new int[]{R.string.extract_resources, R.drawable.inventory_2_24px});
        m.put("action:extract_dex", new int[]{R.string.extract_dex, R.drawable.baseline_folder_zip_24});
        m.put("action:extract_manifest", new int[]{R.string.extract_manifest, R.drawable.baseline_text_snippet_24});
        m.put("action:extract_base", new int[]{R.string.extract_base_apk, R.drawable.apk_document_24px});
        m.put("action:extract_split", new int[]{R.string.choose_split_apk, R.drawable.baseline_arrow_drop_down_24});
        m.put("action:extract_libs", new int[]{R.string.extract_libs, R.drawable.baseline_folder_zip_24});
        m.put("action:launch_activity", new int[]{R.string.launch_activity, R.drawable.baseline_open_in_new_24});

        m.put("action:open_apk_dir", new int[]{R.string.open_apk_dir, R.drawable.folder_24px});
        m.put("action:open_data_dir", new int[]{R.string.open_data_dir, R.drawable.folder_24px});
        m.put("action:open_ext_data_dir", new int[]{R.string.open_ext_data_dir, R.drawable.folder_24px});

        m.put("action:clear_data", new int[]{R.string.clear_app_data, R.drawable.baseline_delete_24});
        m.put("action:force_stop", new int[]{R.string.force_stop, R.drawable.stop_circle_24px});
        m.put("action:enable_app", new int[]{R.string.enable_app, R.drawable.baseline_check_circle_24});
        m.put("action:disable_app", new int[]{R.string.disable_app, R.drawable.visibility_off_24px});
        m.put("action:uninstall_root", new int[]{R.string.uninstall_roots, R.drawable.baseline_delete_24});
        ITEM_RESOURCES = Collections.unmodifiableMap(m);
    }

    private static AlertDialog showDialog(MaterialAlertDialogBuilder builder) {
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
        return dialog;
    }

    public static void show(APKExtractorActivity act, PackageDetails ai, AppRecyclerViewAdapter adapter) {
        AlertDialog[] dialogRef = new AlertDialog[1];
        MaterialAlertDialogBuilder builder = BaseDialog.builder(act);
        Context dialogContext = builder.getContext();

        ScrollView scroll = new ScrollView(dialogContext);
        scroll.setFillViewport(true);
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = UiButtons.dp(dialogContext, 16);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root);

        // Header
        LinearLayout header = new LinearLayout(dialogContext);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(dialogContext);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int iconSize = UiButtons.dp(dialogContext, 52);
        icon.setLayoutParams(new LinearLayout.LayoutParams(iconSize, iconSize));
        Drawable cachedIcon = ai.packageName != null ? act.iconCache.getMemory(ai.packageName, (int) ai.getVersionCode()) : null; if (cachedIcon != null) icon.setImageDrawable(cachedIcon);
        header.addView(icon);

        LinearLayout titles = new LinearLayout(dialogContext);
        titles.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tp.setMarginStart(UiButtons.dp(dialogContext, 12));
        titles.setLayoutParams(tp);
        TextView nameView = new TextView(dialogContext);
        nameView.setText(ai.name);
        nameView.setTextSize(19);
        nameView.setTypeface(nameView.getTypeface(), Typeface.BOLD);
        AppFont.applyTo(nameView);
        titles.addView(nameView);
        TextView pkgView = new TextView(dialogContext);
        pkgView.setText(ai.packageName);
        pkgView.setTextSize(13);
        AppFont.applyTo(pkgView);
        titles.addView(pkgView);
        header.addView(titles);

        // Pencil / Edit button
        ImageButton editBtn = new ImageButton(dialogContext);
        editBtn.setImageResource(R.drawable.edit_24px);
        editBtn.setBackgroundResource(getSelectableBackground(dialogContext));
        editBtn.setMinimumWidth(UiButtons.dp(dialogContext, 48));
        editBtn.setMinimumHeight(UiButtons.dp(dialogContext, 48));
        int btnPad = UiButtons.dp(dialogContext, 8);
        editBtn.setPadding(btnPad, btnPad, btnPad, btnPad);
        editBtn.setContentDescription(act.getString(R.string.edit_app_details));
        TypedValue primaryColor = new TypedValue();
        dialogContext.getTheme().resolveAttribute(android.R.attr.colorPrimary, primaryColor, true);
        editBtn.setImageTintList(ColorStateList.valueOf(primaryColor.data));
        header.addView(editBtn);

        root.addView(header);

        // Asynchronously load icon if missing
        if (ai.packageName != null) {
            AppExecutors.io().execute(() -> {
                try {
                    Bitmap bm = ServiceLocator.get().apkExtractOperations()
                            .getCachedOrLoadIcon(ai.packageName, (int) ai.getVersionCode());
                    if (bm != null) {
                        Drawable d = new BitmapDrawable(act.getResources(), bm);
                        act.handler.post(() -> {
                            try {
                                icon.setImageDrawable(d);
                                if (adapter != null) adapter.notifyItemChanged(adapter.filteredAppInfoList.indexOf(ai));
                            } catch (Exception ignored) {}
                        });
                    }
                } catch (Exception ignored) {}
            });
        }

        addDivider(dialogContext, root);

        // Container that switches between Normal Mode and Edit Mode
        LinearLayout contentContainer = new LinearLayout(dialogContext);
        contentContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(contentContainer);

        Runnable[] renderContent = new Runnable[1];

        renderContent[0] = () -> {
            contentContainer.removeAllViews();
            if (!isEditMode) {
                editBtn.setImageResource(R.drawable.edit_24px);
                renderNormalMode(act, dialogContext, contentContainer, ai, adapter, dialogRef[0]);
            } else {
                editBtn.setImageResource(R.drawable.baseline_check_circle_24);
                renderEditMode(act, dialogContext, contentContainer, ai, renderContent[0]);
            }
        };

        editBtn.setOnClickListener(v -> {
            isEditMode = !isEditMode;
            renderContent[0].run();
            if (isEditMode) {
                MenuEditTipDialog.show(act, MenuEditTipDialog.SURFACE_APP_DETAILS);
            }
        });

        // Initialize view
        isEditMode = false;
        renderContent[0].run();

        AlertDialog dialog = showDialog(builder
                .setView(scroll)
                .setNegativeButton(R.string.close, null));
        dialogRef[0] = dialog;

        View.OnLongClickListener copy = v -> {
            if (v instanceof TextView tv && !TextUtils.isEmpty(tv.getText())) CopyUtil.copyToClipboard(act, tv.getText());
            return true;
        };
        nameView.setOnLongClickListener(copy);
        pkgView.setOnLongClickListener(copy);
    }

    private static void ensureDetailsLoaded(APKExtractorActivity act, PackageDetails ai, Set<String> hidden) {
        if (ai == null || ai.packageName == null) return;
        boolean needSize = !hidden.contains("detail:apk_size") && ai.totalSize <= 0 && ai.filePath != null;

        PackageDetails details = new PackageDetails();
        details.packageName = ai.packageName;
        details.filePath = ai.filePath;
        details.installer = ai.installer;
        details.installInitiator = ai.installInitiator;
        details.installOrigin = ai.installOrigin;
        details.dataDir = ai.dataDir;
        details.extDataDir = ai.extDataDir;
        details.baseSize = ai.baseSize;
        details.totalSize = ai.totalSize;
        details.apkDir = ai.apkDir;

        detailsQuery().fillMissingPackageDetails(details, hidden);

        ai.installer = details.installer;
        ai.installInitiator = details.installInitiator;
        ai.installOrigin = details.installOrigin;
        ai.dataDir = details.dataDir;
        ai.extDataDir = details.extDataDir;
        if (needSize) {
            ai.baseSize = details.baseSize;
            ai.totalSize = details.totalSize;
            ai.apkDir = details.apkDir;
        }
    }

    private static void renderNormalMode(APKExtractorActivity act, Context dialogContext, LinearLayout container, PackageDetails ai, AppRecyclerViewAdapter adapter, AlertDialog dialog) {
        List<String> order = detailsQuery().getDetailOrder();
        Set<String> hidden = detailsQuery().getHiddenDetailKeys();

        // Dynamically load any details that were previously hidden and are now visible
        ensureDetailsLoaded(act, ai, hidden);

        Map<String, AppDetailItemInfo> catalog = new HashMap<>();
        for (AppDetailItemInfo info : detailsQuery().getDetailItems()) {
            if (info != null) catalog.put(info.id, info);
        }

        boolean hasAddedActionHeader = false;

        for (String id : order) {
            if (hidden.contains(id)) continue;
            AppDetailItemInfo item = catalog.get(id);
            if (item == null || !ITEM_RESOURCES.containsKey(id)) continue;

            if (item.category == AppDetailItemInfo.Category.DETAIL) {
                renderDetailRow(act, dialogContext, container, id, ai, dialog);
            } else {
                if (!hasAddedActionHeader) {
                    addDivider(dialogContext, container);
                    TextView actionsTitle = new TextView(dialogContext);
                    actionsTitle.setText(R.string.actions_label);
                    actionsTitle.setTextSize(13);
                    AppFont.applyTo(actionsTitle);
                    actionsTitle.setPadding(0, 0, 0, UiButtons.dp(dialogContext, 4));
                    container.addView(actionsTitle);
                    hasAddedActionHeader = true;
                }
                renderActionRow(act, dialogContext, container, id, ai, adapter, dialog);
            }
        }
    }

    private static void renderDetailRow(APKExtractorActivity act, Context dialogContext, LinearLayout container, String id, PackageDetails ai, AlertDialog dialog) {
        View.OnLongClickListener copy = v -> {
            TextView targetTv = null;
            if (v instanceof TextView tv) targetTv = tv;
            else if (v.getTag() instanceof TextView tv) targetTv = tv;
            if (targetTv != null && !TextUtils.isEmpty(targetTv.getText())) {
                CopyUtil.copyToClipboard(act, targetTv.getText());
            }
            return true;
        };

        switch (id) {
            case "detail:version": {
                String version = (ai.versionName == null || ai.versionName.isEmpty()) ? "—" : "v" + ai.versionName;
                TextView v = addRow(act, dialogContext, container, act.getString(R.string.version_name), version + " (" + ai.getVersionCode() + ")", null, false);
                v.setOnLongClickListener(copy);
                break;
            }
            case "detail:apk_size": {
                if (ai.totalSize > 0) {
                    String size;
                    if (ai.isSplit && ai.splitCount > 0) {
                        size = act.getString(R.string.base_label) + " "
                                + Formatter.formatFileSize(act, ai.baseSize) + " • "
                                + act.getString(R.string.splits_label) + " (" + ai.splitCount + ") "
                                + Formatter.formatFileSize(act, ai.totalSize - ai.baseSize) + " • "
                                + act.getString(R.string.total_label) + " "
                                + Formatter.formatFileSize(act, ai.totalSize);
                    } else {
                        size = Formatter.formatFileSize(act, ai.baseSize > 0 ? ai.baseSize : ai.totalSize);
                    }
                    TextView v = addRow(act, dialogContext, container, act.getString(R.string.apk_size), size, null, false);
                    v.setOnLongClickListener(copy);
                }
                break;
            }
            case "detail:signature": {
                TextView sigValue = addRow(act, dialogContext, container, act.getString(R.string.signature),
                        ai.sigType == null ? "…" : ai.sigType, null, false);
                if (ai.filePath != null) {
                    View sigParent = (View) sigValue.getParent();
                    if (sigParent != null) {
                        sigParent.setClickable(true);
                        sigParent.setFocusable(true);
                        sigParent.setBackgroundResource(getSelectableBackground(dialogContext));
                        View.OnClickListener openSig = v -> SignatureInfoDialog.show(act, new File(ai.filePath));
                        sigParent.setOnClickListener(openSig);
                        sigValue.setOnClickListener(openSig);
                    }
                }
                if (ai.sigType == null && ai.filePath != null) {
                    AppExecutors.io().execute(() -> {
                        String sig;
                        try {
                            sig = ServiceLocator.get().apkExtractInstallAnalysis()
                                    .resolveSignatureLabel(new File(ai.filePath));
                        } catch (Exception e) {
                            sig = "Unknown";
                        }
                        ai.sigType = sig;
                        String finalSig = sig;
                        act.handler.post(() -> {
                            try { sigValue.setText(finalSig); } catch (Exception ignored) {}
                        });
                    });
                }
                sigValue.setOnLongClickListener(copy);
                break;
            }
            case "detail:first_install": {
                if (!APKExtractorActivity.formatDate(ai.firstInstall, act.dateFormat).isEmpty()) {
                    TextView v = addRow(act, dialogContext, container, act.getString(R.string.first_install_date), APKExtractorActivity.formatDate(ai.firstInstall, act.dateFormat), null, false);
                    v.setOnLongClickListener(copy);
                }
                break;
            }
            case "detail:last_updated": {
                if (!APKExtractorActivity.formatDate(ai.lastUpdate, act.dateFormat).isEmpty()) {
                    TextView v = addRow(act, dialogContext, container, act.getString(R.string.last_updated_date), APKExtractorActivity.formatDate(ai.lastUpdate, act.dateFormat), null, false);
                    v.setOnLongClickListener(copy);
                }
                break;
            }
            case "detail:apk_dir": {
                if (ai.apkDir != null && !ai.apkDir.isEmpty()) {
                    TextView v = addRow(act, dialogContext, container, act.getString(R.string.apk_dir), ai.apkDir, ai.apkDir, true);
                    v.setOnLongClickListener(copy);
                }
                break;
            }
            case "detail:data_dir": {
                if (ai.dataDir != null && !ai.dataDir.isEmpty()) {
                    TextView v = addRow(act, dialogContext, container, act.getString(R.string.data_dir), ai.dataDir, ai.dataDir, true);
                    v.setOnLongClickListener(copy);
                }
                break;
            }
            case "detail:ext_data": {
                if (ai.extDataDir != null && !ai.extDataDir.isEmpty()) {
                    TextView v = addRow(act, dialogContext, container, act.getString(R.string.ext_data_dir), ai.extDataDir, ai.extDataDir, true);
                    v.setOnLongClickListener(copy);
                }
                break;
            }
            case "detail:target_sdk": {
                if (ai.targetSdk > 0) {
                    TextView v = addRow(act, dialogContext, container, act.getString(R.string.target_sdk), detailsQuery().getAndroidVersionName(ai.targetSdk), null, false);
                    v.setOnLongClickListener(copy);
                }
                break;
            }
            case "detail:min_sdk": {
                if (ai.minSdk >= 0) {
                    TextView v = addRow(act, dialogContext, container, act.getString(R.string.min_sdk), detailsQuery().getAndroidVersionName(ai.minSdk), null, false);
                    v.setOnLongClickListener(copy);
                }
                break;
            }
            case "detail:installer": {
                if (ai.installer != null && !ai.installer.isEmpty()) {
                    TextView v = addRow(act, dialogContext, container, act.getString(R.string.installer), installerDisplay(act, ai.installer), null, false);
                    v.setOnLongClickListener(copy);
                }
                break;
            }
            case "detail:initiator": {
                if (ai.installInitiator != null && !ai.installInitiator.isEmpty() && !ai.installInitiator.equals(ai.installer)) {
                    TextView v = addRow(act, dialogContext, container, act.getString(R.string.install_initiator), installerDisplay(act, ai.installInitiator), null, false);
                    v.setOnLongClickListener(copy);
                }
                break;
            }
            case "detail:origin": {
                if (ai.installOrigin != null && !ai.installOrigin.isEmpty()) {
                    TextView v = addRow(act, dialogContext, container, act.getString(R.string.install_origin), ai.installOrigin, null, false);
                    v.setOnLongClickListener(copy);
                }
                break;
            }
            case "detail:status": {
                TextView v = addRow(act, dialogContext, container, act.getString(R.string.status_label),
                        ai.enabled ? act.getString(R.string.enabled_state) : act.getString(R.string.disabled_state), null, false);
                v.setOnLongClickListener(copy);
                break;
            }
        }
    }

    private static void renderActionRow(APKExtractorActivity act, Context dialogContext, LinearLayout container, String id, PackageDetails ai, AppRecyclerViewAdapter adapter, AlertDialog dialog) {
        Integer actionId = getActionId(id);
        if (actionId == null) return;

        // Skip root actions if root not available
        if (actionId >= 200 && actionId <= 204) {
            if (!detailsQuery().isRootExtractorAvailable()) return;
        }

        // Special split condition
        if (id.equals("action:extract_split") && !ai.isSplit) return;

        int[] itemRes = ITEM_RESOURCES.get(id);
        if (itemRes == null) return;

        LayoutInflater inflater = LayoutInflater.from(dialogContext);
        View row = inflater.inflate(R.layout.item_dropdown_option, container, false);
        ImageView rowIcon = row.findViewById(R.id.optionIcon);
        rowIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        TextView rowText = row.findViewById(R.id.optionText);

        int iconRes = itemRes[1];
        if (id.equals("action:extract") && ai.isSplit && !act.antisplit) {
            iconRes = R.drawable.archive_24px;
        }
        rowIcon.setImageResource(iconRes);
        MarqueeTextHelper.configure(rowText);
        AppFont.applyTo(rowText);
        MarqueeTextHelper.setTextPreservingMarquee(rowText, dialogContext.getString(itemRes[0]), true);
        row.setFocusable(true);

        row.setOnClickListener(v -> {
            try { dialog.dismiss(); } catch (Exception ignored) {}
            act.handleAppAction(actionId, ai, adapter);
        });
        container.addView(row);
    }

    private static Integer getActionId(String id) {
        int code = detailsQuery().detailActionCode(id);
        return code < 0 ? null : code;
    }

    // --- Edit Mode (Organize & Toggle Visibility) ---
    private static void renderEditMode(APKExtractorActivity act, Context dialogContext, LinearLayout container, PackageDetails ai, Runnable refreshCallback) {
        List<String> order = detailsQuery().getDetailOrder();
        Set<String> hidden = detailsQuery().getHiddenDetailKeys();

        TextView info = new TextView(dialogContext);
        info.setText(R.string.edit_app_details);
        info.setTextSize(14);
        info.setTypeface(info.getTypeface(), Typeface.BOLD);
        AppFont.applyTo(info);
        info.setPadding(0, 0, 0, UiButtons.dp(dialogContext, 8));
        TypedValue primaryColor = new TypedValue();
        dialogContext.getTheme().resolveAttribute(android.R.attr.colorPrimary, primaryColor, true);
        info.setTextColor(primaryColor.data);
        container.addView(info);

        LayoutInflater inflater = LayoutInflater.from(dialogContext);

        for (int i = 0; i < order.size(); i++) {
            final String id = order.get(i);
            int[] itemRes = ITEM_RESOURCES.get(id);
            if (itemRes == null) continue;

            View row = inflater.inflate(R.layout.item_dropdown_option, container, false);
            ImageView rowIcon = row.findViewById(R.id.optionIcon);
            TextView rowText = row.findViewById(R.id.optionText);
            ImageButton hideBtn = row.findViewById(R.id.optionHideButton);
            ImageView dragHandle = row.findViewById(R.id.optionDragHandle);

            boolean isHidden = hidden.contains(id);

            rowIcon.setImageResource(isHidden ? R.drawable.visibility_off_24px : itemRes[1]);
            rowIcon.setAlpha(isHidden ? 0.45f : 1f);
            rowIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            MarqueeTextHelper.configure(rowText);
            AppFont.applyTo(rowText);
            MarqueeTextHelper.setTextPreservingMarquee(rowText, act.getString(itemRes[0]), true);
            rowText.setAlpha(isHidden ? 0.45f : 1f);
            row.setAlpha(isHidden ? 0.6f : 1f);

            hideBtn.setVisibility(View.GONE);
            hideBtn.setOnClickListener(null);
            dragHandle.setVisibility(View.GONE);
            dragHandle.setOnTouchListener(null);

            row.setContentDescription(act.getString(
                    isHidden ? R.string.restore_sidebar_item : R.string.hide) + ": " + act.getString(itemRes[0]));
            row.setOnClickListener(v -> {
                detailsQuery().toggleDetailHidden(id);
                refreshCallback.run();
            });

            // Long-press drag and drop anywhere on the row for reordering
            row.setTag(id);
            row.setOnLongClickListener(v -> {
                ClipData data = ClipData.newPlainText("id", id);
                View.DragShadowBuilder shadow = new View.DragShadowBuilder(row);
                row.startDragAndDrop(data, shadow, id, 0);
                return true;
            });

            row.setOnDragListener((v, event) -> {
                switch (event.getAction()) {
                    case DragEvent.ACTION_DRAG_STARTED:
                        return true;
                    case DragEvent.ACTION_DROP:
                        String sourceId = (String) event.getLocalState();
                        String targetId = (String) v.getTag();
                        if (sourceId != null && targetId != null && !sourceId.equals(targetId)) {
                            int srcIdx = order.indexOf(sourceId);
                            int tgtIdx = order.indexOf(targetId);
                            if (srcIdx >= 0 && tgtIdx >= 0) {
                                order.remove(srcIdx);
                                order.add(tgtIdx, sourceId);
                                detailsQuery().setDetailOrder(order);
                                refreshCallback.run();
                            }
                        }
                        return true;
                    default:
                        return true;
                }
            });

            container.addView(row);
        }
    }

    private static String installerDisplay(APKExtractorActivity act, String pkg) {
        return detailsQuery().getInstallerDisplayName(pkg);
    }

    private static TextView addRow(APKExtractorActivity act, Context dialogContext, LinearLayout root, String label, String value, String tapPath, boolean isExpandable) {
        LinearLayout row = new LinearLayout(dialogContext);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int vPad = UiButtons.dp(dialogContext, 6);
        row.setPadding(0, vPad, 0, vPad);

        TextView labelView = new TextView(dialogContext);
        labelView.setText(label);
        labelView.setTextSize(14);
        AppFont.applyTo(labelView);
        labelView.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(labelView);

        TextView valueView = new TextView(dialogContext);
        valueView.setText(value == null ? "" : value);
        valueView.setTextSize(14);
        valueView.setTypeface(Typeface.MONOSPACE);
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f);
        vp.setMarginStart(UiButtons.dp(dialogContext, 8));
        valueView.setLayoutParams(vp);
        row.addView(valueView);

        if (tapPath != null) {
            row.setClickable(true);
            row.setFocusable(true);
            row.setBackgroundResource(getSelectableBackground(dialogContext));
            row.setOnClickListener(v -> act.openInFileManager(tapPath));
        }

        root.addView(row);
        row.setTag(valueView);
        return valueView;
    }

    private static void addDivider(Context context, LinearLayout root) {
        View divider = new View(context);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, UiButtons.dp(context, 1));
        int m = UiButtons.dp(context, 8);
        lp.setMargins(0, m, 0, m);
        divider.setLayoutParams(lp);
        divider.setBackgroundColor(MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorOutlineVariant, 0x22000000));
        root.addView(divider);
    }

    private static int getSelectableBackground(Context context) {
        TypedValue tv = new TypedValue();
        try {
            context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
            return tv.resourceId;
        } catch (Exception ignored) {
            return 0;
        }
    }

    private static int dp(Context act, int dp) {
        return (int) (dp * act.getResources().getDisplayMetrics().density + 0.5f);
    }
}

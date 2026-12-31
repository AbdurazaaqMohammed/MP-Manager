package io.github.abdurazaaqmohammed.ui.apk;
import io.github.abdurazaaqmohammed.feature.apk.ApkPermissionAnalysis;
import io.github.abdurazaaqmohammed.ui.apk.ApkPermissionAnalyzer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.apk.ApkMoreMenuOrder;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkMoreMenuStore;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkPermissionCounts;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkPermissionItem;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkPermissionQuery;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkPermissionRisk;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.MarqueeTextHelper;
import io.github.abdurazaaqmohammed.ui.common.util.CopyUtil;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Environment;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.codehasan.colorpicker.extensions.Extensions;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Secondary dialog bodies extracted from {@link ApkInfoDialogs}. Method bodies
 * are copied verbatim; host state is reached through the package-private
 * members of the given {@code host} instance.
 */
final class ApkInfoSecondaryDialogHelper {

    private ApkInfoSecondaryDialogHelper() { }

    static void showApkMoreDialog(final ApkInfoDialogs host, File file, String fileName, String filePath, boolean pane1) {
        MaterialAlertDialogBuilder builder = host.dialogUtil.getDialogBuilder();
        View dialogView = BaseDialog.inflate(builder.getContext(), R.layout.dialog_apk_more_menu);
        RecyclerView recyclerView = dialogView.findViewById(R.id.apkMoreMenuList);
        ImageButton editButton = dialogView.findViewById(R.id.apkMoreMenuEditButton);

        final ApkMoreMenuStore moreMenuStore = ServiceLocator.get().apkToolsMoreMenu();
        List<String> order = moreMenuStore.loadOrder();
        Set<String> hidden = moreMenuStore.getHiddenIds();
        List<String> visibleActions = new ArrayList<>();
        for (String id : order) {
            if (!hidden.contains(id)) visibleActions.add(id);
        }

        // Use the loader-warmed state when available; otherwise show the menu
        // immediately and refresh the native row states after a background scan.
        boolean[] cachedState = host.nativeScanCached(file);
        final boolean[] nativeState = cachedState != null
                ? cachedState : new boolean[]{false, false, false};

        final AlertDialog[] dialogHolder = new AlertDialog[1];

        if (editButton != null) {
            editButton.setOnClickListener(v -> {
                if (dialogHolder[0] != null) dialogHolder[0].dismiss();
                ApkMoreMenuCustomizer.show(host.context, () -> showApkMoreDialog(host, file, fileName, filePath, pane1));
            });
        }

        recyclerView.setLayoutManager(new LinearLayoutManager(host.context));
        final RecyclerView.Adapter<?> menuAdapter = new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View v = LayoutInflater.from(host.context).inflate(R.layout.item_file_menu_action, parent, false);
                return new RecyclerView.ViewHolder(v) {};
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                String actionId = visibleActions.get(position);
                TextView label = holder.itemView.findViewById(R.id.menuItemLabel);
                label.setText(moreMenuStore.labelFor(actionId));

                int iconRes = moreMenuStore.iconFor(actionId);
                Drawable drawable = ResourcesCompat.getDrawable(
                        host.context.getResources(), iconRes, host.context.getTheme());
                if (drawable != null) {
                    drawable = DrawableCompat.wrap(drawable).mutate();
                    int size = Extensions.dp2px(host.context, 24);
                    drawable.setBounds(0, 0, size, size);
                    DrawableCompat.setTint(drawable, MaterialColors.getColor(label, android.R.attr.colorPrimary));
                }
                label.setCompoundDrawablesRelative(drawable, null, null, null);
                label.setCompoundDrawablePadding(Extensions.dp2px(host.context, 8));
                float baseTextSizePx = label.getTag() instanceof Float f ? f : label.getTextSize();
                label.setTag(baseTextSizePx);
                MarqueeTextHelper.applyTightButtonText(label, Integer.MAX_VALUE, baseTextSizePx);

                boolean enabled = true;
                if (ApkMoreMenuOrder.IL2CPP.equals(actionId)) enabled = nativeState[0];
                else if (ApkMoreMenuOrder.PATCH_LIBS.equals(actionId)) enabled = nativeState[1];
                else if (ApkMoreMenuOrder.FLUTTER.equals(actionId)) enabled = nativeState.length > 2 && nativeState[2];

                holder.itemView.setAlpha(enabled ? 1f : 0.38f);
                holder.itemView.setEnabled(enabled);
                holder.itemView.setOnClickListener(enabled ? v -> {
                    if (dialogHolder[0] != null) dialogHolder[0].dismiss();
                    host.dispatchApkMoreAction(actionId, file, fileName, filePath, pane1);
                } : null);
            }

            @Override
            public int getItemCount() {
                return visibleActions.size();
            }
        };
        recyclerView.setAdapter(menuAdapter);

        AlertDialog dialog = builder
                .setView(dialogView)
                .create();
        dialogHolder[0] = dialog;
        dialog.show();
        host.dialogUtil.styleAlertDialog(dialog);

        if (cachedState == null) {
            host.nativeScanAsync(file, scanned -> {
                // Late result: only repaint while this dialog is still live.
                if (dialogHolder[0] != dialog || !dialog.isShowing()) return;
                System.arraycopy(scanned, 0, nativeState, 0, scanned.length);
                menuAdapter.notifyDataSetChanged();
            });
        }
    }

    static void exportApkIconZip(final ApkInfoDialogs host, File apkFile, String appName, String versionName) {
        AppExecutors.io().execute(() -> {
            try {
                File parentDir = apkFile.getParentFile();
                if (parentDir == null) parentDir = new File(Environment.getExternalStorageDirectory(), "Download");
                String safeName = (TextUtils.isEmpty(appName) ? "App" : appName).replaceAll("[\\\\/:*?\"<>|]", "_");
                String cleanVer = (TextUtils.isEmpty(versionName) ? "1.0" : versionName).replaceAll("[\\\\/:*?\"<>|]", "_");
                int paren = cleanVer.indexOf('(');
                if (paren > 0) cleanVer = cleanVer.substring(0, paren).trim();
                String zipName = safeName + "_" + cleanVer + "_icon.zip";
                File targetZip = new File(parentDir, zipName);

                PackageManager pm = host.context.getPackageManager();
                PackageInfo pi = pm.getPackageArchiveInfo(apkFile.getAbsolutePath(), PackageManager.GET_ACTIVITIES);
                Drawable defaultIcon = null;
                if (pi != null && pi.applicationInfo != null) {
                    pi.applicationInfo.sourceDir = apkFile.getAbsolutePath();
                    pi.applicationInfo.publicSourceDir = apkFile.getAbsolutePath();
                    defaultIcon = pi.applicationInfo.loadIcon(pm);
                }

                try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(targetZip))) {
                    // 1. Write root icon.png
                    if (defaultIcon != null) {
                        Bitmap bmp;
                        if (defaultIcon instanceof BitmapDrawable bd && bd.getBitmap() != null) {
                            bmp = bd.getBitmap();
                        } else {
                            int w = Math.max(1, defaultIcon.getIntrinsicWidth());
                            int h = Math.max(1, defaultIcon.getIntrinsicHeight());
                            bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                            Canvas canvas = new Canvas(bmp);
                            defaultIcon.setBounds(0, 0, canvas.getWidth(), canvas.getHeight());
                            defaultIcon.draw(canvas);
                        }
                        ByteArrayOutputStream baos = new ByteArrayOutputStream();
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, baos);
                        byte[] rootBytes = baos.toByteArray();
                        ZipEntry ze = new ZipEntry("icon.png");
                        zos.putNextEntry(ze);
                        zos.write(rootBytes);
                        zos.closeEntry();
                    }

                    // 2. Extract launcher icons from inside the APK archive
                    try (ZipFile zf = new ZipFile(apkFile)) {
                        Enumeration<? extends ZipEntry> entries = zf.entries();
                        while (entries.hasMoreElements()) {
                            ZipEntry entry = entries.nextElement();
                            String name = entry.getName();
                            if ((name.startsWith("res/mipmap-") || name.startsWith("res/drawable-"))
                                    && (name.contains("ic_launcher") || name.endsWith("icon.png"))
                                    && name.endsWith(".png")) {
                                ZipEntry outEntry = new ZipEntry(name);
                                zos.putNextEntry(outEntry);
                                try (InputStream is = zf.getInputStream(entry)) {
                                    byte[] buf = new byte[8192];
                                    int len;
                                    while ((len = is.read(buf)) > 0) zos.write(buf, 0, len);
                                }
                                zos.closeEntry();
                            }
                        }
                    } catch (Exception ignored) {}
                }

                final String finalZipPath = targetZip.getAbsolutePath();
                AppExecutors.runOnUiIfAlive(host.context, () -> {
                    host.feedback(host.context.getString(R.string.icon_saved, targetZip.getName()));
                    host.context.refreshPaneAfterChange(host.pane1, null);
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(host.context, () -> new ErrorUtil(host.context).showError(e));
            }
        });
    }

    static void setupPermissionsSection(final ApkInfoDialogs host, View display, AlertDialog ad, String filePath) {
        LinearLayout header = display.findViewById(R.id.permissionsHeader);
        TextView summaryView = display.findViewById(R.id.apkPermissionsSummary);
        ImageView chevron = display.findViewById(R.id.apkPermissionsChevron);
        LinearLayout container = display.findViewById(R.id.apkPermissionsContainer);
        TextView statusView = display.findViewById(R.id.apkPermissionsStatus);
        LinearLayout controls = display.findViewById(R.id.apkPermissionsControls);
        EditText searchEdit = display.findViewById(R.id.apkPermissionsSearch);
        ChipGroup filterGroup = display.findViewById(R.id.apkPermissionsFilterGroup);
        Chip chipAll = display.findViewById(R.id.chipPermAll);
        Chip chipHigh = display.findViewById(R.id.chipPermHigh);
        Chip chipMedium = display.findViewById(R.id.chipPermMedium);
        Chip chipNormal = display.findViewById(R.id.chipPermNormal);
        LinearLayout listContainer = display.findViewById(R.id.apkPermissionsList);

        ApkPermissionAnalyzer.applyFilterChipStyle(chipHigh, ApkPermissionAnalysis.Risk.HIGH);
        ApkPermissionAnalyzer.applyFilterChipStyle(chipMedium, ApkPermissionAnalysis.Risk.MEDIUM);
        ApkPermissionAnalyzer.applyFilterChipStyle(chipNormal, ApkPermissionAnalysis.Risk.NORMAL);

        int onSurface = MaterialColors.getColor(searchEdit, com.google.android.material.R.attr.colorOnSurface, 0xFFE6E1E5);
        int surface = MaterialColors.getColor(searchEdit, com.google.android.material.R.attr.colorSurface, 0xFF121212);
        boolean lightSurface = MaterialColors.isColorLight(surface);
        GradientDrawable searchBg = new GradientDrawable();
        searchBg.setShape(GradientDrawable.RECTANGLE);
        searchBg.setCornerRadius(host.dp(10));
        searchBg.setColor((onSurface & 0x00FFFFFF) | ((lightSurface ? 0x08 : 0x10) << 24));
        searchBg.setStroke(Math.max(1, host.dp(1)), (onSurface & 0x00FFFFFF) | (0x33 << 24));
        searchEdit.setBackground(searchBg);

        final ApkPermissionQuery permissionQuery = ServiceLocator.get().apkToolsPermissions();
        final List<ApkPermissionItem> allEntries = new ArrayList<>();
        final boolean[] loaded = {false};
        final boolean[] loading = {false};
        final ApkPermissionRisk[] activeRisk = {null};
        final String[] queryHolder = {""};
        final LayoutInflater inflater = LayoutInflater.from(ad.getContext());

        Runnable renderList = () -> {
            listContainer.removeAllViews();
            String q = queryHolder[0].toLowerCase(Locale.ROOT);
            int shown = 0;
            for (ApkPermissionItem entry : allEntries) {
                if (activeRisk[0] != null && entry.risk() != activeRisk[0]) continue;
                if (!entry.matchesQuery(q)) continue;
                View card = inflater.inflate(R.layout.item_apk_permission, listContainer, false);
                ApkPermissionAnalysis.Risk uiRisk = toUiRisk(entry.risk());
                ApkPermissionAnalyzer.applyCardBackground(card, uiRisk);
                TextView titleView = card.findViewById(R.id.permTitle);
                TextView badgeView = card.findViewById(R.id.permRiskBadge);
                TextView descView = card.findViewById(R.id.permDescription);
                TextView fullNameView = card.findViewById(R.id.permFullName);
                TextView metaView = card.findViewById(R.id.permMeta);

                titleView.setText(entry.title());
                ApkPermissionAnalyzer.applyTitleColor(titleView, uiRisk);
                ApkPermissionAnalyzer.applyBadgeStyle(badgeView, uiRisk);
                descView.setText(entry.description());
                fullNameView.setText(entry.fullName());
                metaView.setText(host.context.getString(R.string.perm_meta_format, entry.protectionSummary()));

                final boolean[] expanded = {false};
                card.setOnClickListener(cv -> {
                    expanded[0] = !expanded[0];
                    descView.setMaxLines(expanded[0] ? Integer.MAX_VALUE : 2);
                    descView.setEllipsize(expanded[0] ? null : TextUtils.TruncateAt.END);
                    fullNameView.setMaxLines(expanded[0] ? Integer.MAX_VALUE : 1);
                    fullNameView.setEllipsize(expanded[0] ? null : TextUtils.TruncateAt.START);
                    metaView.setVisibility(expanded[0] ? View.VISIBLE : View.GONE);
                });
                card.setOnLongClickListener(cv -> {
                    CopyUtil.copyToClipboard(ad, entry.fullName());
                    return true;
                });
                listContainer.addView(card);
                shown++;
            }
            if (shown == 0) {
                statusView.setText(R.string.perm_no_matches);
                statusView.setVisibility(View.VISIBLE);
            } else {
                statusView.setVisibility(View.GONE);
            }
        };

        filterGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            int checkedId = checkedIds.isEmpty() ? R.id.chipPermAll : checkedIds.get(0);
            if (checkedId == R.id.chipPermHigh) {
                activeRisk[0] = ApkPermissionRisk.HIGH;
            } else if (checkedId == R.id.chipPermMedium) {
                activeRisk[0] = ApkPermissionRisk.MEDIUM;
            } else if (checkedId == R.id.chipPermNormal) {
                activeRisk[0] = ApkPermissionRisk.NORMAL;
            } else {
                activeRisk[0] = null;
            }
            if (loaded[0] && !allEntries.isEmpty()) renderList.run();
        });

        searchEdit.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) { }

            @Override
            public void afterTextChanged(Editable s) {
                queryHolder[0] = s == null ? "" : s.toString().trim();
                if (loaded[0] && !allEntries.isEmpty()) renderList.run();
            }
        });

        header.setOnLongClickListener(v -> {
            if (!loaded[0] || allEntries.isEmpty()) return false;
            CopyUtil.copyToClipboard(ad, permissionQuery.formatPlainSummary(allEntries));
            return true;
        });

        header.setOnClickListener(v -> {
            if (container.getVisibility() == View.VISIBLE) {
                container.setVisibility(View.GONE);
                chevron.animate().rotation(0f).start();
                return;
            }
            container.setVisibility(View.VISIBLE);
            chevron.animate().rotation(180f).start();
            if (loaded[0] || loading[0]) return;
            loading[0] = true;
            statusView.setText(R.string.loading);
            statusView.setVisibility(View.VISIBLE);
            controls.setVisibility(View.GONE);

            AppExecutors.io().execute(() -> {
                List<ApkPermissionItem> analyzed = new ArrayList<>();
                try {
                    analyzed = permissionQuery.analyzePermissions(new File(filePath));
                } catch (Exception ignored) { }

                List<ApkPermissionItem> finalEntries = analyzed != null ? analyzed : new ArrayList<>();
                AppExecutors.runOnUiIfAlive(host.context, () -> {
                    if (!ad.isShowing()) return;
                    loaded[0] = true;
                    loading[0] = false;
                    allEntries.clear();
                    allEntries.addAll(finalEntries);

                    if (allEntries.isEmpty()) {
                        summaryView.setText("0");
                        summaryView.setVisibility(View.VISIBLE);
                        controls.setVisibility(View.GONE);
                        statusView.setText(R.string.permissions_none);
                        statusView.setVisibility(View.VISIBLE);
                        return;
                    }

                    ApkPermissionCounts counts = permissionQuery.countByRisk(allEntries);
                    summaryView.setText(counts.high() > 0
                            ? host.context.getString(R.string.perm_summary_with_high, allEntries.size(), counts.high())
                            : String.valueOf(allEntries.size()));
                    summaryView.setVisibility(View.VISIBLE);

                    chipAll.setText(host.context.getString(R.string.perm_filter_all, allEntries.size()));
                    chipHigh.setText(host.context.getString(R.string.perm_filter_high, counts.high()));
                    chipHigh.setVisibility(counts.high() > 0 ? View.VISIBLE : View.GONE);
                    chipMedium.setText(host.context.getString(R.string.perm_filter_medium, counts.medium()));
                    chipMedium.setVisibility(counts.medium() > 0 ? View.VISIBLE : View.GONE);
                    chipNormal.setText(host.context.getString(R.string.perm_filter_normal, counts.normal()));
                    chipNormal.setVisibility(counts.normal() > 0 ? View.VISIBLE : View.GONE);
                    boolean showSearch = allEntries.size() >= 6;
                    searchEdit.setVisibility(showSearch ? View.VISIBLE : View.GONE);
                    if (showSearch && ad.getWindow() != null) {
                        ad.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
                    }
                    controls.setVisibility(View.VISIBLE);
                    renderList.run();
                });
            });
        });
    }

    private static ApkPermissionAnalysis.Risk toUiRisk(ApkPermissionRisk risk) {
        if (risk == ApkPermissionRisk.HIGH) return ApkPermissionAnalysis.Risk.HIGH;
        if (risk == ApkPermissionRisk.MEDIUM) return ApkPermissionAnalysis.Risk.MEDIUM;
        return ApkPermissionAnalysis.Risk.NORMAL;
    }
}

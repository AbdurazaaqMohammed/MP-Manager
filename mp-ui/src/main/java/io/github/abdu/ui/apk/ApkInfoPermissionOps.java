package io.github.abdu.ui.apk;

import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.color.MaterialColors;

import io.github.abdu.app.UiPortsApkTools;
import io.github.abdu.domain.apk.tools.ApkPermissionCounts;
import io.github.abdu.domain.apk.tools.ApkPermissionItem;
import io.github.abdu.domain.apk.tools.ApkPermissionQuery;
import io.github.abdu.domain.apk.tools.ApkPermissionRisk;
import io.github.abdu.feature.apk.ApkPermissionAnalysis;
import io.github.abdu.ui.common.util.CopyUtil;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.MPManager.R;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// ApkInfoDialogs permissions section. Bodies move verbatim from ApkInfoDialogs.
public final class ApkInfoPermissionOps {

    public static void setupPermissionsSection(ApkInfoDialogs host, View display, AlertDialog ad, String filePath) {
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
        searchBg.setCornerRadius(ApkInfoRootInfoOps.dp(host, 10));
        searchBg.setColor((onSurface & 0x00FFFFFF) | ((lightSurface ? 0x08 : 0x10) << 24));
        searchBg.setStroke(Math.max(1, ApkInfoRootInfoOps.dp(host, 1)), (onSurface & 0x00FFFFFF) | (0x33 << 24));
        searchEdit.setBackground(searchBg);

        final ApkPermissionQuery permissionQuery = UiPortsApkTools.apkToolsPermissions();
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

    public static ApkPermissionAnalysis.Risk toUiRisk(ApkPermissionRisk risk) {
        if (risk == ApkPermissionRisk.HIGH) return ApkPermissionAnalysis.Risk.HIGH;
        if (risk == ApkPermissionRisk.MEDIUM) return ApkPermissionAnalysis.Risk.MEDIUM;
        return ApkPermissionAnalysis.Risk.NORMAL;
    }
}

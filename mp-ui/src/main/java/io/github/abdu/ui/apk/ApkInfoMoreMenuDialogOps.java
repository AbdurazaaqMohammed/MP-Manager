package io.github.abdu.ui.apk;

import io.github.abdu.app.UiPortsApkTools;
import io.github.abdu.feature.apk.ApkMoreMenuOrder;
import io.github.abdu.domain.apk.tools.ApkMoreMenuStore;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.MarqueeTextHelper;

import android.graphics.drawable.Drawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.codehasan.colorpicker.extensions.Extensions;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

// ApkInfoDialogs More-menu list dialog. Bodies move verbatim from ApkInfoDialogs.
public final class ApkInfoMoreMenuDialogOps {
    private ApkInfoMoreMenuDialogOps() {}

    static void showApkMoreDialog(ApkInfoDialogs host, File file, String fileName, String filePath, boolean pane1) {
        MaterialAlertDialogBuilder builder = host.dialogUtil.getDialogBuilder();
        View dialogView = BaseDialog.inflate(builder.getContext(), R.layout.dialog_apk_more_menu);
        RecyclerView recyclerView = dialogView.findViewById(R.id.apkMoreMenuList);
        ImageButton editButton = dialogView.findViewById(R.id.apkMoreMenuEditButton);

        final ApkMoreMenuStore moreMenuStore = UiPortsApkTools.apkToolsMoreMenu();
        List<String> order = moreMenuStore.loadOrder();
        Set<String> hidden = moreMenuStore.getHiddenIds();
        List<String> visibleActions = new ArrayList<>();
        for (String id : order) {
            if (!hidden.contains(id)) visibleActions.add(id);
        }

        // Use the loader-warmed state when available; otherwise show the menu
        // immediately and refresh the native row states after a background scan.
        boolean[] cachedState = ApkInfoNativeScanOps.nativeScanCached(host, file);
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
                    ApkInfoMoreActionDispatchOps.dispatchApkMoreAction(host, actionId, file, fileName, filePath, pane1);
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
            ApkInfoNativeScanOps.nativeScanAsync(host, file, scanned -> {
                // Late result: only repaint while this dialog is still live.
                if (dialogHolder[0] != dialog || !dialog.isShowing()) return;
                System.arraycopy(scanned, 0, nativeState, 0, scanned.length);
                menuAdapter.notifyDataSetChanged();
            });
        }
    }
}

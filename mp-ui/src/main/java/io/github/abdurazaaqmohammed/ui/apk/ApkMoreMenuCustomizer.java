package io.github.abdurazaaqmohammed.ui.apk;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsApkTools;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkMoreMenuItem;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkMoreMenuStore;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.widget.MenuOptionHolderSupport;
import io.github.abdurazaaqmohammed.ui.common.util.MenuEditTipDialog;
import io.github.abdurazaaqmohammed.ui.files.FileMenuCustomizer;

import android.app.Activity;

import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class ApkMoreMenuCustomizer {

    private ApkMoreMenuCustomizer() {}

    public static void show(Activity context, Runnable onDismiss) {
        DialogUtil dialogUtil = new DialogUtil(context);
        ApkMoreMenuStore menuStore = UiPortsApkTools.apkToolsMoreMenu();
        List<ApkMoreMenuItem> items = new ArrayList<>(menuStore.loadItems());
        Set<String> hidden = new HashSet<>(menuStore.getHiddenIds());

        RecyclerView list = FileMenuCustomizer.newSingleColumnList(context);

        OrderAdapter adapter = new OrderAdapter(context, items, hidden);
        list.setAdapter(adapter);

        ItemTouchHelper helper = FileMenuCustomizer.createVerticalSwapDragHelper(items, adapter);
        helper.attachToRecyclerView(list);
        adapter.setTouchHelper(helper);

        var dialog = BaseDialog.pinnedButtonBarBuilder(context)
                .setTitle(context.getString(R.string.customize_apk_more))
                .setMessage(context.getString(R.string.customize_apk_more_hint))
                .setView(list)
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(R.string.reset, (d, w) -> {
                    menuStore.resetToDefault();
                    hidden.clear();
                    hidden.addAll(menuStore.getHiddenIds());
                    items.clear();
                    items.addAll(menuStore.loadItems());
                    adapter.notifyDataSetChanged();
                    FileMenuCustomizer.feedback(context, R.string.menu_order_reset);
                })
                .create();
        dialog.setOnDismissListener(d -> {
            adapter.setMarqueeActive(false);
            List<String> ids = new ArrayList<>();
            for (ApkMoreMenuItem item : items) ids.add(item.id());
            menuStore.saveOrder(ids);
            menuStore.setHiddenIds(hidden);
            if (onDismiss != null) onDismiss.run();
        });
        dialog.show();
        dialogUtil.styleAlertDialog(dialog);
        FileMenuCustomizer.applyDialogWindowSize(context, dialog);
        MenuEditTipDialog.show(context, MenuEditTipDialog.SURFACE_APK_MORE);
    }

    private static class OrderAdapter extends MenuOptionHolderSupport.OrderAdapterBase<ApkMoreMenuItem> {

        OrderAdapter(Activity context, List<ApkMoreMenuItem> items, Set<String> hidden) {
            super(context, items, hidden);
        }

        @Override
        protected boolean gridLayout() {
            return false;
        }

        @Override
        protected String idOf(int position) {
            return items.get(position).id();
        }

        @Override
        protected String labelOf(int position) {
            return items.get(position).label();
        }

        @Override
        protected int iconOf(String id) {
            for (ApkMoreMenuItem item : items) {
                if (item.id().equals(id)) return item.iconRes();
            }
            return 0;
        }

        @Override
        protected void persistHidden(Set<String> hidden) {
            UiPortsApkTools.apkToolsMoreMenu().setHiddenIds(hidden);
        }
    }
}

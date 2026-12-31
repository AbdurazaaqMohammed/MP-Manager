package io.github.abdurazaaqmohammed.ui.files;
import io.github.abdurazaaqmohammed.ui.files.RightMenuOrder;

import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.widget.MenuOptionHolderSupport;
import io.github.abdurazaaqmohammed.ui.common.util.MenuEditTipDialog;

import android.app.Activity;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;

public final class RightMenuCustomizer {

    private RightMenuCustomizer() {}

    public static void show(Activity context, Runnable onDismiss) {
        DialogUtil dialogUtil = new DialogUtil(context);
        List<String> order = new ArrayList<>(RightMenuOrder.load(context));
        List<RightMenuOrder.MenuItem> items = new ArrayList<>();
        for (String id : order) {
            items.add(new RightMenuOrder.MenuItem(id, RightMenuOrder.labelFor(context, id)));
        }
        Set<String> hidden = new HashSet<>(RightMenuOrder.getHiddenIds(context));

        RecyclerView list = FileMenuCustomizer.newSingleColumnList(context);

        OrderAdapter adapter = new OrderAdapter(context, items, hidden);
        list.setAdapter(adapter);

        ItemTouchHelper helper = FileMenuCustomizer.createVerticalSwapDragHelper(items, adapter);
        helper.attachToRecyclerView(list);
        adapter.setTouchHelper(helper);

        AlertDialog dialog = dialogUtil.getDialogBuilder()
                .setTitle(context.getString(R.string.customize_right_menu))
                .setMessage(context.getString(R.string.customize_right_menu_hint))
                .setView(list)
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(R.string.reset, (d, w) -> {
                    RightMenuOrder.save(context, new ArrayList<>(Arrays.asList(RightMenuOrder.DEFAULT_ORDER)));
                    RightMenuOrder.setHiddenIds(context, new HashSet<>());
                    hidden.clear();
                    items.clear();
                    for (String id : RightMenuOrder.load(context)) {
                        items.add(new RightMenuOrder.MenuItem(id, RightMenuOrder.labelFor(context, id)));
                    }
                    adapter.notifyDataSetChanged();
                    FileMenuCustomizer.feedback(context, R.string.menu_order_reset);
                })
                .create();
        dialog.setOnDismissListener(d -> {
            adapter.setMarqueeActive(false);
            List<String> ids = new ArrayList<>();
            for (RightMenuOrder.MenuItem item : items) ids.add(item.id());
            RightMenuOrder.save(context, ids);
            RightMenuOrder.setHiddenIds(context, hidden);
            if (onDismiss != null) onDismiss.run();
        });
        dialog.show();
        dialogUtil.styleAlertDialog(dialog);
        FileMenuCustomizer.applyDialogWindowSize(context, dialog);
        MenuEditTipDialog.show(context, MenuEditTipDialog.SURFACE_RIGHT_MENU);
    }

    private static class OrderAdapter extends MenuOptionHolderSupport.OrderAdapterBase<RightMenuOrder.MenuItem> {

        OrderAdapter(Activity context, List<RightMenuOrder.MenuItem> items, Set<String> hidden) {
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
            return RightMenuOrder.iconFor(id);
        }

        @Override
        protected void persistHidden(Set<String> hidden) {
            RightMenuOrder.setHiddenIds(context, hidden);
        }
    }
}

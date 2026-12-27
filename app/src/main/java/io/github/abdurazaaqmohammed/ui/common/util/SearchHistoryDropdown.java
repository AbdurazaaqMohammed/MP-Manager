package io.github.abdurazaaqmohammed.ui.common.util;

import io.github.abdurazaaqmohammed.ui.common.util.Haptics;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.editor.SearchHistoryStore;


import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupWindow;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.view.ContextThemeWrapper;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.codehasan.colorpicker.extensions.Extensions;

public final class SearchHistoryDropdown {

    private SearchHistoryDropdown() {
    }

    public interface Listener {
        void onSelect(String query);
        void onChanged(List<SearchHistoryStore.Item> items);
    }

    public static void attach(TextInputLayout box, EditText input, String historyKey,
                              @Nullable Activity activity, @Nullable Dialog messageDialog) {
        if (box == null || input == null) return;
        box.setEndIconMode(TextInputLayout.END_ICON_CUSTOM);
        box.setEndIconDrawable(R.drawable.baseline_arrow_drop_down_24);
        box.setEndIconContentDescription(R.string.history);
        box.setEndIconOnClickListener(v -> showForInput(
                box.getContext(), box, input, historyKey, activity, messageDialog));
    }

    public static void showForInput(Context context, View anchor, EditText input, String historyKey,
                                    @Nullable Activity activity, @Nullable Dialog messageDialog) {
        if (context == null || anchor == null || input == null) return;
        List<SearchHistoryStore.Item> hist = ServiceLocator.get().searchHistoryStore().load(historyKey);
        if (hist.isEmpty()) {
            Activity host = activity != null ? activity
                    : findActivity(messageDialog != null ? messageDialog.getContext() : context);
            if (host != null) {
                MpFeedback.show(host, host.getString(R.string.history_empty), null);
            } else if (messageDialog != null) {
                Extensions.showMessage(messageDialog, R.string.history_empty);
            }
            return;
        }
        show(context, anchor, hist, new Listener() {
            @Override
            public void onSelect(String query) {
                String text = query == null ? "" : query;
                input.setText(text);
                int len = input.getText() != null ? input.getText().length() : 0;
                input.setSelection(len);
            }

            @Override
            public void onChanged(List<SearchHistoryStore.Item> items) {
                ServiceLocator.get().searchHistoryStore().save(historyKey, items);
            }
        });
    }

    public static void show(Context context, View anchor, List<SearchHistoryStore.Item> items, Listener listener) {
        if (context == null || anchor == null || items == null || items.isEmpty()) return;
        // Content builds in the shared popup overlay context (mirroring
        // PopupMenus); the custom-row dropdown stays a PopupWindow because
        // PopupMenus wraps menu items, not arbitrary row views (§8.88).
        Context overlayContext = new ContextThemeWrapper(context, R.style.AppTheme_PopupOverlay);
        ListView listView = new ListView(overlayContext);
        listView.setDivider(new ColorDrawable(MaterialColors.getColor(overlayContext,
                com.google.android.material.R.attr.colorOutlineVariant, 0x22000000)));
        listView.setDividerHeight(1);
        HistoryAdapter adapter = new HistoryAdapter(overlayContext, items);
        listView.setAdapter(adapter);
        int width = Math.max(anchor.getWidth(), (int) (240 * overlayContext.getResources().getDisplayMetrics().density));
        PopupWindow popup = new PopupWindow(listView, width, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        // Themed surface matching the rows' bg_ripple fill (?attr/colorSurface).
        popup.setBackgroundDrawable(new ColorDrawable(MaterialColors.getColor(overlayContext,
                com.google.android.material.R.attr.colorSurface, Color.WHITE)));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            popup.setElevation(16);
        }
        listView.setOnItemClickListener((parent, view, position, id) -> {
            SearchHistoryStore.Item it = adapter.getItem(position);
            if (it != null && listener != null) listener.onSelect(it.query);
            popup.dismiss();
        });
        listView.setOnItemLongClickListener((parent, view, position, id) -> {
            SearchHistoryStore.Item it = adapter.getItem(position);
            if (it != null) {
                Haptics.perform(view, Haptics.Event.ACTION);
                it.pinned = !it.pinned;
                List<SearchHistoryStore.Item> pinned = new ArrayList<>();
                List<SearchHistoryStore.Item> rest = new ArrayList<>();
                for (int i = 0; i < adapter.getCount(); i++) {
                    SearchHistoryStore.Item x = adapter.getItem(i);
                    if (x == it) continue;
                    if (x.pinned) pinned.add(x);
                    else rest.add(x);
                }
                if (it.pinned) pinned.add(0, it);
                else rest.add(0, it);
                List<SearchHistoryStore.Item> all = new ArrayList<>(pinned.size() + rest.size());
                all.addAll(pinned);
                all.addAll(rest);
                adapter.setItems(all);
                if (listener != null) listener.onChanged(all);
            }
            return true;
        });
        adapter.setOnDelete(query -> {
            List<SearchHistoryStore.Item> kept = new ArrayList<>();
            for (int i = 0; i < adapter.getCount(); i++) {
                SearchHistoryStore.Item x = adapter.getItem(i);
                if (!x.query.equals(query)) kept.add(x);
            }
            adapter.setItems(kept);
            if (listener != null) listener.onChanged(kept);
            if (kept.isEmpty()) popup.dismiss();
        });
        int maxH = (int) (320 * overlayContext.getResources().getDisplayMetrics().density);
        listView.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(maxH, View.MeasureSpec.AT_MOST));
        int h = Math.min(listView.getMeasuredHeight(), maxH);
        popup.setHeight(h <= 0 ? ViewGroup.LayoutParams.WRAP_CONTENT : h);
        try {
            popup.showAsDropDown(anchor, 0, 4, Gravity.START);
        } catch (Exception e) {
            popup.showAsDropDown(anchor);
        }
    }

    private static Activity findActivity(Context context) {
        Context current = context;
        while (current instanceof android.content.ContextWrapper wrapper) {
            if (current instanceof Activity activity) return activity;
            current = wrapper.getBaseContext();
        }
        return current instanceof Activity activity ? activity : null;
    }

    private static class HistoryAdapter extends BaseAdapter {
        private final Context context;
        private List<SearchHistoryStore.Item> items;
        private OnDelete onDelete;

        interface OnDelete {
            void onDelete(String query);
        }

        HistoryAdapter(Context context, List<SearchHistoryStore.Item> items) {
            this.context = context;
            this.items = new ArrayList<>(items);
        }

        void setItems(List<SearchHistoryStore.Item> next) {
            this.items = new ArrayList<>(next);
            notifyDataSetChanged();
        }

        void setOnDelete(OnDelete onDelete) {
            this.onDelete = onDelete;
        }

        @Override
        public int getCount() {
            return items.size();
        }

        @Override
        public SearchHistoryStore.Item getItem(int position) {
            return items.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            SearchHistoryStore.Item it = getItem(position);
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            int pad = (int) (12 * context.getResources().getDisplayMetrics().density);
            row.setPadding(pad, (int) (pad * 0.7f), pad / 2, (int) (pad * 0.7f));
            row.setMinimumHeight((int) (48 * context.getResources().getDisplayMetrics().density));
            row.setBackgroundResource(R.drawable.bg_ripple);
            TextView text = new TextView(context);
            text.setText(it.query);
            text.setTextSize(15);
            text.setTextColor(MaterialColors.getColor(context,
                    com.google.android.material.R.attr.colorOnSurface, Color.BLACK));
            AppFont.applyTo(text);
            text.setSingleLine(true);
            text.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            ImageView del = new ImageView(context);
            try {
                del.setImageResource(R.drawable.close_24px);
            } catch (Exception e) {
                del.setImageResource(android.R.drawable.ic_menu_close_clear_cancel);
            }
            float density = context.getResources().getDisplayMetrics().density;
            int s = (int) (48 * density);
            LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(s, s);
            int delPad = (int) (12 * density);
            del.setPadding(delPad, delPad, delPad, delPad);
            del.setContentDescription(context.getString(R.string.delete));
            try {
                del.setImageTintList(ColorStateList.valueOf(MaterialColors.getColor(context,
                        com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY)));
            } catch (Exception ignored) {
            }
            del.setOnClickListener(v -> {
                Haptics.perform(v, Haptics.Event.ACTION);
                if (onDelete != null) onDelete.onDelete(it.query);
            });
            if (it.pinned) {
                ImageView pin = new ImageView(context);
                pin.setImageResource(R.drawable.keep_24px);
                pin.setContentDescription(context.getString(R.string.pinned_history_item));
                try {
                    int pinColor = MaterialColors.getColor(context,
                            com.google.android.material.R.attr.colorPrimary, 0xFF2196F3);
                    pin.setImageTintList(ColorStateList.valueOf(pinColor));
                } catch (Exception ignored) {
                }
                LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                pp.setMarginEnd(pad / 2);
                row.addView(pin, pp);
            }
            row.addView(text, tp);
            row.addView(del, dp);
            return row;
        }
    }
}

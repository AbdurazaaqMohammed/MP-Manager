package io.github.abdu.ui.system;

// Extracted from FridaConsoleActivity. Owns the app picker dialog and its sort logic.

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.common.util.UiButtons;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.PackageMetaCache;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.graphics.drawable.Drawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class FridaConsoleAppPickerOps {

    private static final int SORT_NAME = 0;
    private static final int SORT_UPDATED = 1;
    private static final int SORT_INSTALLED = 2;

    private FridaConsoleAppPickerOps() {
    }

    static int appSortMode(FridaConsoleActivity activity) {
        return activity.getPreferences(Context.MODE_PRIVATE).getInt("frida_console_app_sort", SORT_NAME);
    }

    static void showAppPicker(FridaConsoleActivity activity) {
        final android.content.Context appCtx = activity.getApplicationContext();
        AppExecutors.io().execute(() -> {
            List<PackageInfo> apps = new ArrayList<>(PackageMetaCache.getInstalledPackages(appCtx));
            AppExecutors.runOnUiIfAlive(activity, () -> displayAppPicker(activity, apps));
        });
    }

    static void displayAppPicker(FridaConsoleActivity activity, List<PackageInfo> loaded) {
        final List<PackageInfo> visible = new ArrayList<>();
        Map<String, Drawable> icons = new HashMap<>();

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        android.content.Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * activity.getResources().getDisplayMetrics().density + 0.5f);
        root.setPadding(pad, 0, pad, 0);

        TextInputLayout searchBox = MpFields.searchField(dialogContext, null,
                activity.getString(R.string.frida_console_search));
        EditText search = searchBox.getEditText();
        root.addView(search, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        MaterialButton sortButton = UiButtons.create(dialogContext, sortLabel(activity, appSortMode(activity)), UiButtons.Variant.OUTLINED);
        UiButtons.configureCompactPill(sortButton);
        LinearLayout.LayoutParams sortLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sortLp.setMargins(0, pad / 4, 0, pad / 4);
        root.addView(sortButton, sortLp);

        BaseAdapter adapter = new BaseAdapter() {
            @Override
            public int getCount() {
                return visible.size();
            }

            @Override
            public PackageInfo getItem(int position) {
                return visible.get(position);
            }

            @Override
            public long getItemId(int position) {
                return position;
            }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                LinearLayout row;
                IconHolder holder;
                if (convertView instanceof LinearLayout && convertView.getTag() instanceof IconHolder) {
                    row = (LinearLayout) convertView;
                    holder = (IconHolder) convertView.getTag();
                } else {
                    int rpad = (int) (12 * activity.getResources().getDisplayMetrics().density + 0.5f);
                    row = new LinearLayout(dialogContext);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setMinimumHeight((int) (48 * activity.getResources().getDisplayMetrics().density + 0.5f));
                    row.setPadding(rpad, rpad / 2, rpad, rpad / 2);
                    row.setBackgroundResource(android.R.drawable.list_selector_background);
                    holder = new IconHolder();
                    holder.icon = new TextView(dialogContext);
                    row.addView(holder.icon, new LinearLayout.LayoutParams(
                            (int) (36 * activity.getResources().getDisplayMetrics().density + 0.5f),
                            (int) (36 * activity.getResources().getDisplayMetrics().density + 0.5f)));
                    LinearLayout col = new LinearLayout(dialogContext);
                    col.setOrientation(LinearLayout.VERTICAL);
                    holder.label = new TextView(dialogContext);
                    AppFont.bold(holder.label);
                    holder.label.setTextSize(15f);
                    AppFont.applyTo(holder.label);
                    col.addView(holder.label);
                    holder.sub = new TextView(dialogContext);
                    holder.sub.setTextSize(12f);
                    AppFont.applyTo(holder.sub);
                    holder.sub.setAlpha(0.7f);
                    col.addView(holder.sub);
                    LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    colLp.setMargins((int) (12 * activity.getResources().getDisplayMetrics().density + 0.5f), 0, 0, 0);
                    row.addView(col, colLp);
                    row.setTag(holder);
                }
                PackageInfo info = visible.get(position);
                holder.pkg = info.packageName;
                holder.label.setText(labelOf(activity, info));
                holder.sub.setText(info.packageName + "  •  "
                        + DateFormat.getMediumDateFormat(activity)
                        .format(new Date(appSortMode(activity) == SORT_UPDATED
                                ? info.lastUpdateTime : info.firstInstallTime)));
                Drawable icon = icons.get(info.packageName);
                if (icon != null) {
                    holder.icon.setText(null);
                    holder.icon.setBackground(icon);
                } else {
                    holder.icon.setBackgroundResource(android.R.drawable.sym_def_app_icon);
                    AppExecutors.io().execute(() -> {
                        try {
                            Drawable loaded = info.applicationInfo.loadIcon(activity.getPackageManager());
                            icons.put(info.packageName, loaded);
                            AppExecutors.runOnUiIfAlive(activity, () -> {
                                if (holder.pkg != null && holder.pkg.equals(info.packageName)) {
                                    holder.icon.setText(null);
                                    holder.icon.setBackground(loaded);
                                }
                            });
                        } catch (Exception ignored) {
                        }
                    });
                }
                return row;
            }
        };

        ListView list = new ListView(dialogContext);
        list.setAdapter(adapter);
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.6)));

        Runnable resort = () -> {
            List<PackageInfo> filtered = new ArrayList<>();
            String q = search.getText() == null ? "" : search.getText().toString()
                    .trim().toLowerCase(Locale.ROOT);
            for (PackageInfo info : loaded) {
                if (info.packageName.equals(activity.getPackageName())) continue;
                if (q.isEmpty()) {
                    filtered.add(info);
                    continue;
                }
                String label = labelOf(activity, info).toLowerCase(Locale.ROOT);
                if (label.contains(q) || info.packageName.toLowerCase(Locale.ROOT).contains(q)) {
                    filtered.add(info);
                }
            }
            int mode = appSortMode(activity);
            Comparator<PackageInfo> comparator;
            if (mode == SORT_UPDATED) {
                comparator = (a, b) -> Long.compare(b.lastUpdateTime, a.lastUpdateTime);
            } else if (mode == SORT_INSTALLED) {
                comparator = (a, b) -> Long.compare(b.firstInstallTime, a.firstInstallTime);
            } else {
                comparator = (a, b) -> labelOf(activity, a).compareToIgnoreCase(labelOf(activity, b));
            }
            Collections.sort(filtered, comparator);
            visible.clear();
            visible.addAll(filtered);
            adapter.notifyDataSetChanged();
        };
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                resort.run();
            }
        });
        resort.run();

        sortButton.setOnClickListener(v -> {
            int mode = appSortMode(activity);
            String[] options = {activity.getString(R.string.frida_console_sort_name),
                    activity.getString(R.string.frida_console_sort_updated),
                    activity.getString(R.string.frida_console_sort_installed)};
            DialogUtil.showStyled(
                    BaseDialog.builder(activity)
                    .setTitle(R.string.frida_console_sort)
                    .setSingleChoiceItems(options, mode, (d, which) -> {
                        activity.getPreferences(Context.MODE_PRIVATE).edit()
                                .putInt("frida_console_app_sort", which).apply();
                        sortButton.setText(sortLabel(activity, which));
                        d.dismiss();
                        resort.run();
                    })
                    .setNegativeButton(android.R.string.cancel, null));
        });

        AlertDialog dialog = DialogUtil.showStyled(builder
                .setTitle(R.string.frida_console_pick_app)
                .setView(root)
                .setNegativeButton(android.R.string.cancel, null), false);
        list.setOnItemClickListener((parent, view, position, id) -> {
            activity.packageView.setText(visible.get(position).packageName);
            dialog.dismiss();
        });
    }

    private static final class IconHolder {
        TextView icon;
        TextView label;
        TextView sub;
        String pkg;
    }

    static String labelOf(FridaConsoleActivity activity, PackageInfo info) {
        try {
            CharSequence label = info.applicationInfo != null
                    ? info.applicationInfo.loadLabel(activity.getPackageManager()) : null;
            return TextUtils.isEmpty(label) ? info.packageName : label.toString();
        } catch (Exception e) {
            return info.packageName;
        }
    }

    static String sortLabel(FridaConsoleActivity activity, int mode) {
        return activity.getString(R.string.frida_console_sort) + ": " + activity.getString(mode == SORT_UPDATED
                ? R.string.frida_console_sort_updated : mode == SORT_INSTALLED
                ? R.string.frida_console_sort_installed : R.string.frida_console_sort_name);
    }
}

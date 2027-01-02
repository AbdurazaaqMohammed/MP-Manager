package io.github.abdu.ui.organizer;

// OrganizerActivity Run-all batch confirm dialog: selection list, toggle, list/window height clamp, batch launch. Bodies move verbatim from OrganizerActivity.

import io.github.abdu.ui.organizer.OrganizerActivity.BatchRowAdapter;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.common.util.UiButtons;

import java.util.ArrayList;
import java.util.List;
import io.github.abdu.feature.organizer.OrganizerRule;

public final class OrganizerBatchRunOps {

    private OrganizerBatchRunOps() {
    }

    public static void runAllRules(OrganizerActivity host) {
        if (host.rules.isEmpty()) {
            host.feedback(host.getString(R.string.organizer_empty));
            return;
        }
        // Snapshot so the dialog always describes exactly what it will run,
        // even if the list reloads behind it.
        final List<OrganizerRule> snapshot = new ArrayList<>(host.rules);
        final int count = snapshot.size();

        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        Context dialogContext = builder.getContext();
        View content = LayoutInflater.from(dialogContext)
                .inflate(R.layout.dialog_organizer_batch_confirm, null, false);
        final TextView summary = content.findViewById(R.id.org_batch_summary);
        final RecyclerView listView = content.findViewById(R.id.org_batch_list);
        FrameLayout toggleSlot = content.findViewById(R.id.org_batch_toggle_slot);
        listView.setLayoutManager(new LinearLayoutManager(dialogContext));

        final boolean[] checked = new boolean[count];
        for (int i = 0; i < count; i++) checked[i] = true;
        final BatchRowAdapter rowAdapter = host.new BatchRowAdapter(snapshot, checked);
        listView.setAdapter(rowAdapter);

        final MaterialButton toggle =
                UiButtons.create(dialogContext, R.string.organizer_batch_clear_all, UiButtons.Variant.TEXT);
        toggleSlot.addView(toggle);

        builder.setTitle(R.string.organizer_batch_confirm_title)
                .setView(content)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.organizer_confirm_run, null);
        final AlertDialog dialog = DialogUtil.showStyled(builder);

        final Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        final Runnable refresh = () -> {
            int selected = 0;
            for (boolean b : checked) {
                if (b) selected++;
            }
            summary.setText(host.getString(R.string.organizer_batch_summary, selected, count));
            boolean all = selected == count;
            toggle.setText(all ? R.string.organizer_batch_clear_all
                    : R.string.organizer_batch_select_all);
            if (positive != null) {
                positive.setEnabled(selected > 0);
                positive.setText(selected > 0
                        ? host.getString(R.string.organizer_batch_run_count, selected)
                        : host.getString(R.string.organizer_confirm_run));
            }
        };
        rowAdapter.onSelectionChanged = refresh;

        toggle.setOnClickListener(v -> {
            boolean selectAll = false;
            for (boolean b : checked) {
                if (!b) {
                    selectAll = true;
                    break;
                }
            }
            for (int i = 0; i < checked.length; i++) checked[i] = selectAll;
            rowAdapter.notifyDataSetChanged();
            refresh.run();
        });

        if (positive != null) {
            positive.setOnClickListener(v -> {
                List<OrganizerRule> selected = new ArrayList<>();
                for (int i = 0; i < count; i++) {
                    if (checked[i]) selected.add(snapshot.get(i));
                }
                if (selected.isEmpty()) {
                    host.feedback(host.getString(R.string.organizer_batch_none_selected));
                    return;
                }
                dialog.dismiss();
                OrganizerBatchDialog batch = new OrganizerBatchDialog(host, selected);
                host.activeBatchDialog = batch;
                batch.show();
            });
        }
        refresh.run();

        // The list is measured at its natural height first; only when it would
        // overflow do we clamp it, so short lists stay compact and long lists
        // can never cover the button bar.
        final View root = content;
        root.post(() -> {
            int maxList = (int) (host.getResources().getDisplayMetrics().heightPixels
                    * (host.isLandscape() ? 0.32f : 0.45f));
            if (listView.getHeight() > maxList) {
                ViewGroup.LayoutParams lp = listView.getLayoutParams();
                lp.height = maxList;
                listView.setLayoutParams(lp);
            }
            Window window = dialog.getWindow();
            if (window == null) {
                return;
            }
            View decor = window.getDecorView();
            int maxWindow = (int) (host.getResources().getDisplayMetrics().heightPixels
                    * (host.isLandscape() ? 0.7f : 0.85f));
            if (decor.getHeight() > maxWindow) {
                WindowManager.LayoutParams wlp = window.getAttributes();
                wlp.height = maxWindow;
                window.setAttributes(wlp);
            }
        });
    }
}
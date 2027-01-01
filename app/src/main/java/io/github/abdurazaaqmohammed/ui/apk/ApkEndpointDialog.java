package io.github.abdurazaaqmohammed.ui.apk;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.apk.endpoints.ApkEndpointEntry;
import io.github.abdurazaaqmohammed.domain.apk.endpoints.ApkEndpointReport;
import io.github.abdurazaaqmohammed.domain.apk.endpoints.EndpointCategory;
import io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.widget.FastScrollerRecyclerView;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import io.github.codehasan.colorpicker.extensions.Extensions;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;

/** Scans APK DEX, resource, and Flutter strings and lists extracted URLs and endpoints. */
public final class ApkEndpointDialog {

    private ApkEndpointDialog() {
    }

    public static void showForApk(Activity context, File apkFile, String fileName) {
        if (context == null || apkFile == null || !apkFile.isFile()) return;
        ProgressManager pm = new ProgressManager(context, false)
                .setOperation(R.string.apk_endpoints_title)
                .setText(context.getString(R.string.apk_endpoints_scanning))
                .setControllable(true)
                .setHideable(false)
                .show();

        OperationProgress opProgress = new OperationProgress() {
            @Override
            public void update(long done, long total) {
                if (total > 0) pm.setBytes(done, total);
            }
        };
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                ApkEndpointReport report = ServiceLocator.get().apkToolsEndpoints()
                        .extract(apkFile, pm.control(), opProgress);
                AppExecutors.runOnUiIfAlive(context, () -> {
                    if (pm.isCancelling()) return;
                    displayReport(context, apkFile, report);
                });
            } catch (TransferCancelledException ignored) {
                AppExecutors.runOnUiIfAlive(context,
                        () -> feedback(context, R.string.op_cancelled));
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(context, () -> {
                    if (pm.isCancelling()) return;
                    feedback(context, context.getString(
                            R.string.flutter_extraction_error, e.getMessage()));
                });
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private static void displayReport(Activity context, File apkFile, ApkEndpointReport report) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        View root = BaseDialog.inflate(dialogContext, R.layout.dialog_apk_endpoints);
        LayoutInflater inflater = LayoutInflater.from(dialogContext);

        TextView summaryView = root.findViewById(R.id.endpointSummary);
        summaryView.setText(dialogContext.getString(R.string.apk_endpoints_summary,
                report.urlCount(), report.endpointCount(),
                report.dexFilesScanned(), report.arscStringsScanned(),
                report.dartFilesScanned(), report.dartStringsScanned()));
        AppFont.applyTo(summaryView);

        TextInputEditText searchInput = root.findViewById(R.id.endpointSearchInput);
        AppFont.applyTo(searchInput);

        MaterialButtonToggleGroup group = root.findViewById(R.id.endpointFilterGroup);
        group.check(R.id.endpointFilterAll);

        TextView countView = root.findViewById(R.id.endpointCount);
        AppFont.applyTo(countView);

        TextView emptyView = root.findViewById(R.id.endpointEmpty);
        AppFont.applyTo(emptyView);

        List<ApkEndpointEntry> filtered = new ArrayList<>();
        FastScrollerRecyclerView recyclerView = root.findViewById(R.id.endpointList);
        recyclerView.setLayoutManager(new LinearLayoutManager(dialogContext));
        AlertDialog[] dialogRef = new AlertDialog[1];

        RecyclerView.Adapter<EntryViewHolder> adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public EntryViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View row = inflater.inflate(R.layout.item_apk_endpoint, parent, false);
                return new EntryViewHolder(row);
            }

            @Override
            public void onBindViewHolder(@NonNull EntryViewHolder holder, int position) {
                ApkEndpointEntry item = filtered.get(position);
                String categoryText = categoryLabel(dialogContext, item.category());
                String firstEvidence = item.evidence().isEmpty()
                        ? "" : item.evidence().get(0).display();
                holder.endpointView.setText(item.endpoint());
                holder.metaView.setText(categoryText
                        + (firstEvidence.isEmpty() ? "" : " · " + firstEvidence));
                int extra = item.evidence().size() - 1;
                if (extra > 0) {
                    holder.moreView.setVisibility(View.VISIBLE);
                    holder.moreView.setText(dialogContext.getString(
                            R.string.apk_endpoints_more_evidence, extra));
                } else {
                    holder.moreView.setVisibility(View.GONE);
                    holder.moreView.setText("");
                }
                holder.itemView.setFocusable(true);
                holder.itemView.setContentDescription(item.endpoint() + ", " + categoryText);
                holder.itemView.setOnClickListener(v -> copyEndpoint(dialogRef[0], item));
            }

            @Override
            public int getItemCount() {
                return filtered.size();
            }
        };
        recyclerView.setAdapter(adapter);

        final EndpointCategory[] selected = {null};
        final Runnable applyFilter = () -> {
            String query = searchInput.getText() == null
                    ? "" : searchInput.getText().toString();
            List<ApkEndpointEntry> next = ServiceLocator.get().apkToolsEndpoints()
                    .filter(report, query, selected[0]);
            filtered.clear();
            filtered.addAll(next);
            countView.setText(dialogContext.getString(R.string.apk_endpoints_visible_count,
                    filtered.size(), report.entries().size()));
            boolean empty = filtered.isEmpty();
            emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
            recyclerView.setVisibility(empty ? View.GONE : View.VISIBLE);
            adapter.notifyDataSetChanged();
        };

        group.addOnButtonCheckedListener((g, checkedId, isChecked) -> {
            if (!isChecked) return;
            if (checkedId == R.id.endpointFilterUrl) {
                selected[0] = EndpointCategory.URL;
            } else if (checkedId == R.id.endpointFilterEndpoint) {
                selected[0] = EndpointCategory.ENDPOINT;
            } else {
                selected[0] = null;
            }
            applyFilter.run();
        });
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override public void afterTextChanged(Editable s) {
                applyFilter.run();
            }
        });
        applyFilter.run();

        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.apk_endpoints_title)
                .setView(root)
                .setNeutralButton(R.string.export, null)
                .setPositiveButton(android.R.string.ok, null));
        dialogRef[0] = dialog;
        View exportButton = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
        if (exportButton != null) {
            exportButton.setOnClickListener(v ->
                    exportReport(context, dialog, apkFile, report, filtered));
        }
        DialogUtil.applyAppFont(dialog);
    }

    private static void exportReport(Activity activity, Dialog dialog, File apkFile,
                                     ApkEndpointReport report, List<ApkEndpointEntry> entries) {
        File dir = apkFile.getParentFile();
        if (dir == null) dir = activity.getFilesDir();
        File out = FileUtils.getUnusedFile(new File(dir, apkFile.getName() + "_endpoints.txt"));
        ApkEndpointReport export = new ApkEndpointReport(new ArrayList<>(entries),
                report.dexFilesScanned(), report.dexStringsScanned(),
                report.arscStringsScanned(), report.resourcesArscPresent(),
                report.dartFilesScanned(), report.dartStringsScanned());
        AppExecutors.io().execute(() -> {
            try {
                ServiceLocator.get().apkToolsEndpoints().exportToFile(export, out);
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (dialog != null && dialog.isShowing()) {
                        Extensions.showMessage(dialog,
                                activity.getString(R.string.flutter_exported_to, out.getName()));
                    }
                    refreshHostPane(activity);
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (dialog != null && dialog.isShowing()) {
                        Extensions.showMessage(dialog,
                                activity.getString(R.string.arm64_export_failed, e.getMessage()));
                    }
                });
            }
        });
    }

    private static void copyEndpoint(Dialog dialog, ApkEndpointEntry entry) {
        if (dialog == null) return;
        Context context = dialog.getContext();
        ClipboardManager cm = (ClipboardManager) context.getSystemService(
                Context.CLIPBOARD_SERVICE);
        if (cm == null) return;
        cm.setPrimaryClip(ClipData.newPlainText(
                context.getString(R.string.apk_endpoints_title), entry.endpoint()));
        Extensions.showMessage(dialog, R.string.flutter_copied);
    }

    private static String categoryLabel(Context context, EndpointCategory category) {
        return category == EndpointCategory.URL
                ? context.getString(R.string.url)
                : context.getString(R.string.apk_endpoints_category_endpoint);
    }

    private static void feedback(Activity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private static void feedback(Activity activity, @StringRes int resId) {
        if (activity == null) return;
        feedback(activity, activity.getString(resId));
    }

    private static void refreshHostPane(Activity context) {
        if (context instanceof io.github.abdurazaaqmohammed.re.api.ReHost) {
            ((io.github.abdurazaaqmohammed.re.api.ReHost) context)
                    .refreshPaneAfterChange(true, null);
        }
    }

    private static final class EntryViewHolder extends RecyclerView.ViewHolder {
        final TextView endpointView;
        final TextView metaView;
        final TextView moreView;

        EntryViewHolder(View itemView) {
            super(itemView);
            endpointView = itemView.findViewById(R.id.endpointValue);
            metaView = itemView.findViewById(R.id.endpointMeta);
            moreView = itemView.findViewById(R.id.endpointMore);
            AppFont.applyTo(metaView);
            AppFont.applyTo(moreView);
        }
    }
}

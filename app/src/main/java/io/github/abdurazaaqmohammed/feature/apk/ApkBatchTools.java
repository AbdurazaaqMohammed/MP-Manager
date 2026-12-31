package io.github.abdurazaaqmohammed.feature.apk;
import io.github.abdurazaaqmohammed.ui.apk.ApkOptimizeDialog;

import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkCompareResult;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkCompareTools;
import io.github.abdurazaaqmohammed.ui.viewer.compare.CompareArscDialog;
import io.github.abdurazaaqmohammed.ui.viewer.compare.CompareDexOptionsDialog;
import io.github.abdurazaaqmohammed.ui.viewer.compare.CompareZipDialog;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar;
import io.github.abdurazaaqmohammed.util.io.CopyUtil;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;

/**
 * APK compare + batch optimize workflows.
 */
public class ApkBatchTools {

    private final Context context;
    private final DialogUtil dialogUtil;
    private final UIHelper uiHelper;

    public ApkBatchTools(Context context, DialogUtil dialogUtil, UIHelper uiHelper, boolean pane1) {
        this.context = context;
        this.dialogUtil = dialogUtil;
        this.uiHelper = uiHelper;
    }

    public void showCompareApksDialog(File f1, File f2) {
        if (f1 == null || f2 == null || !(context instanceof android.app.Activity act) || act.isFinishing() || act.isDestroyed()) return;
        ProgressManager pm = new ProgressManager((android.app.Activity) context, true)
                .setCancellable(true)
                .setOperation(context.getString(R.string.loading))
                .setFile(f1.getName())
                .show();
        pm.setText(context.getString(R.string.loading));
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                ApkCompareResult result = ServiceLocator.get().apkToolsCompare().analyzeCompare(f1, f2);
                if (pm.isCancelling() || Thread.currentThread().isInterrupted()) return;
                AppExecutors.runOnUiIfAlive(context, () -> {
                    if (!pm.isCancelling()) showCompareResult(f1, f2, result);
                });
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e)
                        || pm.isCancelling()
                        || Thread.currentThread().isInterrupted()) {
                    return;
                }
                AppExecutors.runOnUiIfAlive(context, () ->
                        new ErrorUtil((android.app.Activity) context).showError(e));
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void showCompareResult(File f1, File f2, ApkCompareResult result) {
        ApkCompareTools compareTools = ServiceLocator.get().apkToolsCompare();
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dlgCtx = builder.getContext();
        int pad = dp(14);

        LinearLayout root = new LinearLayout(dlgCtx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, dp(8), pad, dp(8));

        TextView pairHeader = new TextView(dlgCtx);
        pairHeader.setText(f1.getName() + "  ⟷  " + f2.getName());
        pairHeader.setTextSize(12.5f);
        pairHeader.setTypeface(null, Typeface.BOLD);
        pairHeader.setSingleLine(true);
        pairHeader.setEllipsize(TextUtils.TruncateAt.START);
        pairHeader.setTextColor(MaterialColors.getColor(
                dlgCtx, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF888888));
        pairHeader.setPadding(0, 0, 0, dp(8));
        AppFont.applyTo(pairHeader);
        root.addView(pairHeader);

        TextView tv = new TextView(dlgCtx);
        tv.setText(result.reportText());
        tv.setTextIsSelectable(true);
        tv.setTextSize(13f);
        tv.setTypeface(Typeface.MONOSPACE);
        final int maxScrollHeight = (int) (context.getResources().getDisplayMetrics().heightPixels * 0.52f);
        ScrollView scroll = new ScrollView(dlgCtx) {
            @Override
            protected void onMeasure(int widthSpec, int heightSpec) {
                if (MeasureSpec.getMode(heightSpec) == MeasureSpec.EXACTLY) {
                    super.onMeasure(widthSpec, heightSpec);
                    return;
                }
                int maxH = MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED
                        ? maxScrollHeight
                        : Math.min(MeasureSpec.getSize(heightSpec), maxScrollHeight);
                super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST));
            }
        };
        scroll.addView(tv);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ResponsiveButtonBar quickActions = UiButtons.createResponsiveBar(dlgCtx, false);
        quickActions.setPadding(0, dp(10), 0, 0);

        MaterialButton cmpZipBtn = UiButtons.create(
                dlgCtx, R.string.compare_zip, R.drawable.baseline_swap_horiz_24, UiButtons.Variant.TONAL);
        configure48dpPill(cmpZipBtn);
        cmpZipBtn.setOnClickListener(v -> new CompareZipDialog((android.app.Activity) context, f1, f2, f1.getName(), f2.getName()).show());
        quickActions.addView(cmpZipBtn);

        if (compareTools.canCompareDex(result)) {
            MaterialButton cmpDexBtn = UiButtons.create(
                    dlgCtx, R.string.compare_dex, R.drawable.baseline_swap_horiz_24, UiButtons.Variant.TONAL);
            configure48dpPill(cmpDexBtn);
            cmpDexBtn.setOnClickListener(v -> new CompareDexOptionsDialog(
                    context, Collections.singletonList(f1), Collections.singletonList(f2)).show());
            quickActions.addView(cmpDexBtn);
        }

        if (compareTools.canCompareArsc(result)) {
            MaterialButton cmpArscBtn = UiButtons.create(
                    dlgCtx, R.string.compare_arsc, R.drawable.baseline_swap_horiz_24, UiButtons.Variant.TONAL);
            configure48dpPill(cmpArscBtn);
            cmpArscBtn.setOnClickListener(v -> new CompareArscDialog(
                    context, f1.getAbsolutePath(), f2.getAbsolutePath(), f1.getName(), f2.getName()).show());
            quickActions.addView(cmpArscBtn);
        }

        root.addView(quickActions);

        DialogUtil.showStyled(builder
                .setTitle(R.string.compare_apks)
                .setView(root)
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(R.string.copy, (d, w) -> {
                    CopyUtil.copyToClipboard(context, result.reportText());
                    MpFeedback.show(context, context.getString(R.string.copied), null);
                }));
    }

    public void batchOptimizeApks(List<File> apks) {
        ApkOptimizeDialog.show((io.github.abdurazaaqmohammed.ui.main.MainActivity) context, dialogUtil, uiHelper, apks);
    }

    /** Compact pill styling, then raise the 38dp compact height to a 48dp touch target. */
    private void configure48dpPill(MaterialButton button) {
        UiButtons.configureCompactPill(button);
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
    }

    private int dp(int dp) {
        return (int) (dp * context.getResources().getDisplayMetrics().density + 0.5f);
    }
}

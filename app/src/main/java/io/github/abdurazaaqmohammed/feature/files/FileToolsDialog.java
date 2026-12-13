package io.github.abdurazaaqmohammed.feature.files;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;
import java.util.function.Consumer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.codehasan.colorpicker.extensions.Extensions;

/**
 * MT Manager's Tools sheet: one fixed single-column list, independent of the
 * user's file-menu arrangement. The caller decides which rows are enabled so
 * the same dialog serves single files, multi-selection and archives.
 */
public final class FileToolsDialog {

    public static final String SPLIT = "tool_split";
    public static final String MERGE = "tool_merge";
    public static final String ENCRYPT = "tool_encrypt";
    public static final String DECRYPT = "tool_decrypt";
    public static final String SWAP_NAMES = "tool_swap_names";
    public static final String SYMLINK = "tool_symlink";
    public static final String SHORTCUT = "tool_shortcut";
    public static final String EXPORT_LIST = "tool_export_list";
    public static final String CHECKSUMS = "tool_checksums";
    public static final String COMPARE_TEXT = "tool_compare_text";
    public static final String EXTRACT = "tool_extract";
    public static final String PROPERTIES = "tool_properties";
    public static final String BOOKMARK = "tool_bookmark";

    /**
     * One row. Section rows carry only a label; they render as a small
     * uppercase heading and are never clickable.
     */
    public record Tool(String id, String label, int iconRes, boolean enabled, boolean section) {
        public static Tool item(String id, String label, int iconRes, boolean enabled) {
            return new Tool(id, label, iconRes, enabled, false);
        }

        public static Tool section(String label) {
            return new Tool(null, label, 0, false, true);
        }
    }

    private FileToolsDialog() {
    }

    public static void show(MainActivity activity, List<Tool> tools, Consumer<String> action) {
        AppExecutors.runOnUiIfAlive(activity, () -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            MaterialAlertDialogBuilder builder = BaseDialog.builder(activity)
                    .setTitle(R.string.file_tools_title)
                    .setIcon(R.drawable.tools_24px)
                    .setNegativeButton(android.R.string.cancel, null);
            Context dialogContext = builder.getContext();

            LinearLayout column = new LinearLayout(dialogContext);
            column.setOrientation(LinearLayout.VERTICAL);
            column.setPadding(0, Extensions.dp2px(dialogContext, 4), 0, Extensions.dp2px(dialogContext, 4));

            AlertDialog[] dialog = new AlertDialog[1];
            for (Tool tool : tools) {
                if (tool == null) continue;
                if (tool.section()) {
                    column.addView(sectionView(dialogContext, tool.label()));
                } else {
                    column.addView(itemView(dialogContext, tool, v -> {
                        if (dialog[0] != null) dialog[0].dismiss();
                        action.accept(tool.id());
                    }));
                }
            }

            // AppCompat replaces custom-view LayoutParams during attachment. Bound
            // measurement instead, respecting the space left by the title/actions
            // (55%-cap precedent shared with the hardening/privacy dialogs).
            NestedScrollView scroll = new NestedScrollView(dialogContext) {
                @Override
                protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                    int cap55 = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
                    int maxHeight = cap55;
                    if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                        int available = MeasureSpec.getSize(heightMeasureSpec);
                        View buttons = getRootView().findViewById(androidx.appcompat.R.id.buttonPanel);
                        if (buttons != null && buttons.getVisibility() != View.GONE) {
                            // AlertDialogLayout reserves only the footer minimum
                            // before measuring us. Leave room for its full height,
                            // including the shared action bar's stacked fallback.
                            available -= Math.max(0, buttons.getMeasuredHeight() - minimumHeight(buttons));
                        }
                        maxHeight = Math.min(maxHeight, Math.max(0, available));
                    }
                    // Never let panel/inset accounting collapse the viewport to
                    // nothing: keep a 48dp minimum, still within the 55% cap.
                    int minViewport = Math.min(Extensions.dp2px(getContext(), 48),
                            Math.max(1, cap55));
                    maxHeight = Math.max(maxHeight, minViewport);
                    super.onMeasure(widthMeasureSpec,
                            MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
                }
            };
            scroll.setFillViewport(false);
            scroll.addView(column, new NestedScrollView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            int backgroundInset = Extensions.dp2px(dialogContext, 24);
            builder.setBackgroundInsetTop(backgroundInset)
                    .setBackgroundInsetBottom(backgroundInset);
            builder.setView(scroll);
            dialog[0] = DialogUtil.showHorizontal(builder);
            applyDialogChrome(dialog[0]);
        });
    }

    // The inflated alert title/buttons bypass the activity inflater Factory2
    // (they inflate through the dialog context), so apply the app font
    // explicitly. No-op without a custom font.
    private static void applyDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    // Match AlertDialogLayout's minimum-height lookup through a one-child panel.
    private static int minimumHeight(View view) {
        if (view.getMinimumHeight() > 0) return view.getMinimumHeight();
        if (view instanceof ViewGroup group && group.getChildCount() == 1) {
            return minimumHeight(group.getChildAt(0));
        }
        return 0;
    }

    private static TextView sectionView(Context context, String label) {
        TextView heading = new TextView(context);
        heading.setText(label);
        heading.setTextSize(12);
        heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        heading.setAllCaps(true);
        heading.setLetterSpacing(0.06f);
        heading.setTextColor(MaterialColors.getColor(heading, com.google.android.material.R.attr.colorPrimary));
        int h = Extensions.dp2px(context, 14);
        int v = Extensions.dp2px(context, 8);
        heading.setPadding(h, v, h, Extensions.dp2px(context, 4));
        AppFont.applyTo(heading);
        return heading;
    }

    private static LinearLayout itemView(Context context, Tool tool, View.OnClickListener onTap) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int h = Extensions.dp2px(context, 16);
        row.setPadding(h, 0, h, 0);
        row.setMinimumHeight(Extensions.dp2px(context, 48));
        TypedValue ripple = new TypedValue();
        if (context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)
                && ripple.resourceId != 0) {
            row.setBackgroundResource(ripple.resourceId);
        }
        row.setAlpha(tool.enabled() ? 1f : 0.38f);
        row.setEnabled(tool.enabled());
        row.setContentDescription(tool.label());

        ImageView icon = new ImageView(context);
        int iconSize = Extensions.dp2px(context, 22);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSize, iconSize);
        iconLp.setMarginEnd(Extensions.dp2px(context, 16));
        icon.setLayoutParams(iconLp);
        if (tool.iconRes() != 0) {
            icon.setImageDrawable(AppCompatResources.getDrawable(context, tool.iconRes()));
        }
        icon.setImageTintList(ColorStateList.valueOf(
                MaterialColors.getColor(row, com.google.android.material.R.attr.colorPrimary)));
        row.addView(icon);

        TextView label = new TextView(context);
        label.setText(tool.label());
        label.setTextSize(15);
        label.setTextColor(MaterialColors.getColor(row, com.google.android.material.R.attr.colorOnSurface));
        label.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        AppFont.applyTo(label);
        row.addView(label);

        if (tool.enabled()) row.setOnClickListener(onTap);
        return row;
    }
}

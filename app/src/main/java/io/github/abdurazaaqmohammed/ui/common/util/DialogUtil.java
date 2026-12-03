package io.github.abdurazaaqmohammed.ui.common.util;

import android.app.Activity;
import android.content.Intent;
import android.content.ActivityNotFoundException;
import android.net.Uri;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Toast;

import android.content.Context;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.Button;
import android.view.ViewGroup;
import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.ButtonBarLayout;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.util.ArrayList;
import java.util.List;

public class DialogUtil {
    private final Activity context;

    public DialogUtil(Activity c) {
        this.context = c;
    }

    public MaterialAlertDialogBuilder getDialogBuilder() {
        return new MaterialAlertDialogBuilder(context) {
            @NonNull
            @Override
            public AlertDialog show() {
                AlertDialog dialog = super.show();
                keepButtonsHorizontal(dialog);
                return dialog;
            }
        };
    }

    public static AlertDialog showHorizontal(MaterialAlertDialogBuilder builder) {
        AlertDialog dialog = builder.show();
        keepButtonsHorizontal(dialog);
        return dialog;
    }

    /**
     * Adapts dialog action buttons cleanly: keeps them on a single horizontal
     * row when labels fit at the user's current font scale, and switches to
     * full-width stacked pills when huge system font scaling or long labels
     * would otherwise wrap or crush button text.
     */
    public static void keepButtonsHorizontal(AlertDialog dialog) {
        if (dialog == null) return;
        View decor = dialog.getWindow() == null ? null : dialog.getWindow().getDecorView();
        if (decor == null) return;
        decor.post(() -> applyResponsiveDialogButtons(dialog));
        decor.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if ((r - l) != (or - ol)) {
                v.post(() -> applyResponsiveDialogButtons(dialog));
            }
        });
    }

    private static void applyResponsiveDialogButtons(AlertDialog dialog) {
        LinearLayout panel = buttonPanel(dialog);
        if (panel == null) return;
        try {
            Context context = panel.getContext();
            int availWidth = panel.getWidth() - dp(context, 24);
            if (availWidth <= 0) return;

            int[] buttonIds = {AlertDialog.BUTTON_NEUTRAL, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_POSITIVE};
            List<Button> visibleButtons = new ArrayList<>(3);
            for (int id : buttonIds) {
                Button btn = dialog.getButton(id);
                if (btn != null && btn.getVisibility() == View.VISIBLE) {
                    visibleButtons.add(btn);
                }
            }
            if (visibleButtons.isEmpty()) return;

            int marginGap = dp(context, 8);
            int totalNeeded = 0;
            int minBtnW = dp(context, 56);
            for (int i = 0; i < visibleButtons.size(); i++) {
                Button btn = visibleButtons.get(i);
                CharSequence txt = btn.getText();
                float textW = txt == null ? 0f : btn.getPaint().measureText(txt, 0, txt.length());
                int btnPad = dp(context, 32);
                totalNeeded += Math.max(minBtnW, (int) Math.ceil(textW) + btnPad);
                if (i > 0) totalNeeded += marginGap;
            }

            boolean fitsOneRow = totalNeeded <= availWidth;

            if (panel instanceof ButtonBarLayout bar) {
                bar.setAllowStacking(!fitsOneRow);
            }
            panel.setPadding(dp(context, 12), dp(context, 4), dp(context, 12), dp(context, 10));

            for (int i = 0; i < panel.getChildCount(); i++) {
                View child = panel.getChildAt(i);
                if (!(child instanceof Button)) {
                    child.setVisibility(View.GONE);
                    ViewGroup.LayoutParams lp = child.getLayoutParams();
                    if (lp instanceof LinearLayout.LayoutParams llp) {
                        llp.weight = 0;
                        llp.width = 0;
                        child.setLayoutParams(llp);
                    }
                }
            }

            if (fitsOneRow) {
                panel.setOrientation(LinearLayout.HORIZONTAL);
                panel.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
                for (Button btn : visibleButtons) {
                    btn.setMaxLines(1);
                    btn.setEllipsize(TextUtils.TruncateAt.END);
                    btn.setPadding(dp(context, 14), btn.getPaddingTop(), dp(context, 14), btn.getPaddingBottom());
                    btn.setMinWidth(dp(context, 56));
                    btn.setMinimumWidth(dp(context, 56));
                    ViewGroup.LayoutParams lp = btn.getLayoutParams();
                    if (lp instanceof LinearLayout.LayoutParams llp) {
                        llp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                        llp.weight = 0;
                        llp.leftMargin = dp(context, 4);
                        llp.rightMargin = dp(context, 4);
                        llp.topMargin = 0;
                        llp.bottomMargin = 0;
                        btn.setLayoutParams(llp);
                    }
                }
            } else {
                panel.setOrientation(LinearLayout.VERTICAL);
                panel.setGravity(Gravity.FILL_HORIZONTAL);
                for (Button btn : visibleButtons) {
                    btn.setMaxLines(2);
                    btn.setEllipsize(TextUtils.TruncateAt.END);
                    btn.setPadding(dp(context, 16), btn.getPaddingTop(), dp(context, 16), btn.getPaddingBottom());
                    btn.setMinWidth(0);
                    btn.setMinimumWidth(0);
                    ViewGroup.LayoutParams lp = btn.getLayoutParams();
                    if (lp instanceof LinearLayout.LayoutParams llp) {
                        llp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                        llp.weight = 0;
                        llp.leftMargin = 0;
                        llp.rightMargin = 0;
                        llp.topMargin = dp(context, 3);
                        llp.bottomMargin = dp(context, 3);
                        btn.setLayoutParams(llp);
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static int dp(Context context, int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics());
    }

    /** The row that holds the action buttons, found via any visible button's parent. */
    private static LinearLayout buttonPanel(AlertDialog dialog) {
        View positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (positive != null && positive.getParent() instanceof LinearLayout p) return p;
        View negative = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
        if (negative != null && negative.getParent() instanceof LinearLayout p2) return p2;
        View neutral = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
        if (neutral != null && neutral.getParent() instanceof LinearLayout p3) return p3;
        return null;
    }

    /**
     * Shows the dialog with its buttons pinned to a single horizontal row (see
     * {@link #keepButtonsHorizontal}). Dialogs shown through this helper never
     * end up with a vertical, scroll-requiring button bar.
     */
    public void styleAlertDialog(AlertDialog ad) {
        AppExecutors.runOnUiIfAlive(context, () -> {
            ad.show();
            keepButtonsHorizontal(ad);
        });
    }

    /**
     * Starts a directory picker and hands the result to the given launcher.
     */
    public void pickDirectory(AppCompatActivity activity, TextInputEditText outputPathInput,
            ActivityResultLauncher<Intent> launcher) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        try {
            launcher.launch(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(activity, "Enter output directory path manually", Toast.LENGTH_SHORT).show();
        }
    }

    private static String getPathFromTreeUri(Uri treeUri) {
        if (treeUri == null) return null;
        if ("content".equals(treeUri.getScheme())) {
            // Best-effort: some providers expose a path via getData()
            return treeUri.getPath();
        }
        return treeUri.getPath();
    }
}
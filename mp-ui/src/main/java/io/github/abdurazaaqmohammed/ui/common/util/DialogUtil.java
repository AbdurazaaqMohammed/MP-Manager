package io.github.abdurazaaqmohammed.ui.common.util;

import android.app.Activity;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.ActivityNotFoundException;
import android.graphics.Typeface;
import android.net.Uri;
import android.view.View;
import android.widget.LinearLayout;
import android.content.Context;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.Button;
import android.widget.TextView;
import android.view.ViewGroup;
import androidx.activity.result.ActivityResultLauncher;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.ButtonBarLayout;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.util.ArrayList;
import java.util.List;

public class DialogUtil {
    private final Activity context;

    public DialogUtil(Activity c) {
        this.context = c;
    }

    public MaterialAlertDialogBuilder getDialogBuilder() {
        Context dialogContext = BaseDialog.builder(context).getContext();
        return BaseDialog.pinnedButtonBarBuilder(dialogContext);
    }

    /**
     * Applies the app font to a shown dialog's title, message, and buttons.
     * Inflated dialog chrome bypasses the activity inflater's font factory.
     * Do nothing for a null dialog.
     */
    public static void applyAppFont(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    /**
     * Keeps a dialog's action buttons readable without ever eclipsing siblings:
     * fits them onto one compact horizontal row whenever possible, and locks
     * AppCompat {@link ButtonBarLayout} auto-stacking off so fallback vertical
     * stacking never reverts to horizontal with full-width children.
     */
    public static void keepButtonsHorizontal(AlertDialog dialog) {
        if (dialog == null) return;
        View decor = dialog.getWindow() == null ? null : dialog.getWindow().getDecorView();
        if (decor == null) return;
        LinearLayout panel = buttonPanel(dialog);
        if (panel instanceof ButtonBarLayout bar) {
            bar.setAllowStacking(false);
        }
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
            if (panel instanceof ButtonBarLayout bar) {
                // Disable ButtonBarLayout auto-stacking unconditionally so later
                // measure passes never override our orientation behind our back.
                bar.setAllowStacking(false);
            }

            int panelWidth = panel.getWidth();
            if (panelWidth <= 0 && panel.getParent() instanceof View parentView) {
                panelWidth = parentView.getWidth();
            }
            int availWidth = panelWidth - dp(context, 16);
            if (availWidth <= 0) return;

            int[] buttonIds = {AlertDialog.BUTTON_NEUTRAL, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_POSITIVE};
            List<Button> visibleButtons = new ArrayList<>(3);
            for (int id : buttonIds) {
                Button btn = dialog.getButton(id);
                if (btn != null && btn.getVisibility() == View.VISIBLE) {
                    // Dialog styles may use a smaller visual button; retain its
                    // insets while providing the standard minimum touch target.
                    btn.setMinHeight(Math.max(btn.getMinHeight(), dp(context, 48)));
                    btn.setMinimumHeight(Math.max(btn.getMinimumHeight(), dp(context, 48)));
                    visibleButtons.add(btn);
                }
            }
            if (visibleButtons.isEmpty()) return;

            int count = visibleButtons.size();
            int sidePad = count >= 3 ? dp(context, 8) : dp(context, 12);
            int sideMargin = count >= 3 ? dp(context, 2) : dp(context, 4);
            int marginGap = sideMargin * 2;
            int totalNeeded = 0;
            int minBtnW = dp(context, 48);
            for (int i = 0; i < count; i++) {
                Button btn = visibleButtons.get(i);
                CharSequence txt = btn.getText();
                float textW = txt == null ? 0f : btn.getPaint().measureText(txt, 0, txt.length());
                totalNeeded += Math.max(minBtnW, (int) Math.ceil(textW) + (sidePad * 2));
                if (i > 0) totalNeeded += marginGap;
            }

            boolean fitsOneRow = totalNeeded <= availWidth;

            panel.setPadding(dp(context, 8), dp(context, 4), dp(context, 8), dp(context, 8));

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
                    btn.setPadding(sidePad, btn.getPaddingTop(), sidePad, btn.getPaddingBottom());
                    btn.setMinWidth(minBtnW);
                    btn.setMinimumWidth(minBtnW);
                    ViewGroup.LayoutParams lp = btn.getLayoutParams();
                    if (lp instanceof LinearLayout.LayoutParams llp) {
                        llp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                        llp.weight = 0;
                        llp.leftMargin = sideMargin;
                        llp.rightMargin = sideMargin;
                        llp.topMargin = 0;
                        llp.bottomMargin = 0;
                        btn.setLayoutParams(llp);
                    }
                }
            } else {
                panel.setOrientation(LinearLayout.VERTICAL);
                panel.setGravity(Gravity.END);
                for (Button btn : visibleButtons) {
                    btn.setMaxLines(2);
                    btn.setEllipsize(TextUtils.TruncateAt.END);
                    btn.setPadding(dp(context, 14), btn.getPaddingTop(), dp(context, 14), btn.getPaddingBottom());
                    btn.setMinWidth(minBtnW);
                    btn.setMinimumWidth(minBtnW);
                    ViewGroup.LayoutParams lp = btn.getLayoutParams();
                    if (lp instanceof LinearLayout.LayoutParams llp) {
                        llp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                        llp.weight = 0;
                        llp.leftMargin = 0;
                        llp.rightMargin = 0;
                        llp.topMargin = dp(context, 2);
                        llp.bottomMargin = dp(context, 2);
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
     * Shows the dialog with horizontal buttons and the app font. Pass true
     * for resizeForIme when the dialog holds an input field. Use it under
     * an open keyboard.
     */
    public static AlertDialog showStyled(MaterialAlertDialogBuilder builder, boolean resizeForIme) {
        AlertDialog dialog = builder.show();
        keepButtonsHorizontal(dialog);
        if (resizeForIme) {
            KeyboardUtil.resizeForIme(dialog);
        }
        applyAppFont(dialog);
        return dialog;
    }

    /** Shows the dialog with horizontal buttons and the app font, without keyboard resize. */
    public static AlertDialog showStyled(MaterialAlertDialogBuilder builder) {
        return showStyled(builder, false);
    }

    /** Shows the dialog with horizontal buttons. The caller applies the font. */
    public static AlertDialog showHorizontal(MaterialAlertDialogBuilder builder) {
        AlertDialog dialog = builder.show();
        keepButtonsHorizontal(dialog);
        return dialog;
    }

    /**
     * Shows a confirm dialog built by the caller. The builder carries the
     * title, the message, and the buttons. Applies horizontal buttons and
     * the app font.
     */
    public static AlertDialog confirm(MaterialAlertDialogBuilder builder) {
        return showStyled(builder);
    }

    /**
     * Shows a form dialog: a title, the given rows in one vertical body,
     * and OK and Cancel buttons. The body scrolls inside a bounded view.
     * The buttons stay on one row and the app font applies. Pass rows that
     * the caller already built with the builder context. Returns the dialog.
     */
    public static AlertDialog formShell(MaterialAlertDialogBuilder builder, CharSequence title,
            List<View> rows, DialogInterface.OnClickListener onPositive) {
        Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = UiButtons.dp(dialogContext, 16);
        root.setPadding(pad, UiButtons.dp(dialogContext, 8), pad, 0);
        for (View row : rows) {
            root.addView(row);
        }
        builder.setTitle(title)
                .setView(KeyboardUtil.boundedScroll(dialogContext, root))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, onPositive);
        return showStyled(builder, true);
    }

    /** Avoid depending on java.util.function at the app's minSdk. */
    public interface NumberInputOkHandler {
        void onOk(TextInputEditText input);
    }

    /** Views of a number input dialog that a caller needs for its own validation. */
    public static final class NumberInputHandles {
        public final AlertDialog dialog;
        public final TextInputLayout field;
        public final TextInputEditText input;

        NumberInputHandles(AlertDialog dialog, TextInputLayout field, TextInputEditText input) {
            this.dialog = dialog;
            this.field = field;
            this.input = input;
        }
    }

    /**
     * Shows a jump dialog with one numeric input field. The field label and
     * the optional placeholder text come as explicit parameters. Pass
     * initialText to prefill the field. Pass selectAllOnFocus to select the
     * text on entry. Set styleChrome to apply the app font to the dialog
     * title and buttons. Pass a null onPositive to attach a custom positive
     * button handler later through the returned handles. The negative button
     * is always Cancel and does nothing.
     */
    public static NumberInputHandles numberInputDialog(Activity activity, CharSequence title,
            CharSequence fieldLabel, CharSequence fieldPlaceholder, String initialText,
            boolean selectAllOnFocus, boolean styleChrome,
            NumberInputOkHandler onPositive) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        TextInputLayout field = MpFields.outlinedText(dialogContext, fieldLabel, fieldPlaceholder, false);
        final TextInputEditText input = (TextInputEditText) field.getEditText();
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        if (initialText != null) {
            input.setText(initialText);
        }
        if (selectAllOnFocus) {
            input.setSelectAllOnFocus(true);
        }
        AppFont.applyTo(input);
        int pad = (int) (20 * activity.getResources().getDisplayMetrics().density);
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, 0);
        container.addView(field, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        builder.setTitle(title)
                .setView(container)
                .setPositiveButton(android.R.string.ok,
                        onPositive == null ? null : (d, w) -> onPositive.onOk(input))
                .setNegativeButton(android.R.string.cancel, null);
        AlertDialog dialog = builder.show();
        keepButtonsHorizontal(dialog);
        if (styleChrome) {
            applyAppFont(dialog);
        }
        return new NumberInputHandles(dialog, field, input);
    }

    /**
     * Shows a source preview dialog in monospace data text. The body is
     * selectable and scroll-bounded. The title and the buttons get the app
     * font. Returns the shown dialog.
     */
    public static AlertDialog monospacePreviewDialog(Activity activity, CharSequence title,
            String source) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        TextView body = new TextView(dialogContext);
        body.setText(source);
        body.setTextIsSelectable(true);
        body.setTypeface(Typeface.MONOSPACE);
        body.setTextSize(12);
        // Keep the legacy dpPx rounding of the source activities.
        int pad = (int) (16 * dialogContext.getResources().getDisplayMetrics().density + 0.5f);
        body.setPadding(pad, pad, pad, pad);
        // AppCompat replaces custom-view LayoutParams during attachment. Bound
        // the measurement instead of trusting custom LayoutParams.
        NestedScrollView scroll = KeyboardUtil.boundedScroll(dialogContext, body);
        int backgroundInset = dp(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset)
                .setTitle(title)
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, null);
        return showStyled(builder);
    }

    /**
     * Starts a directory picker and hands the result to the given launcher.
     */
    // Anchored at the host bottom bar when the host has one (MainActivity);
    // hosts without one fall through to MpFeedback's unanchored path.
    private static void feedback(Activity activity, @androidx.annotation.StringRes int messageRes) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, activity.getString(messageRes), activity.findViewById(R.id.bottomBar));
    }

    public void pickDirectory(AppCompatActivity activity, TextInputEditText outputPathInput,
            ActivityResultLauncher<Intent> launcher) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        try {
            launcher.launch(intent);
        } catch (ActivityNotFoundException e) {
            feedback(activity, R.string.dialog_enter_output_path_manually);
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

package io.github.abdurazaaqmohammed.ui.common.util;

import android.text.Editable;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.lang.ref.WeakReference;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;

import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * Gives dialog and toolbar titles the widest practical layout space by trimming
 * oversized default insets/margins, then shrinks the title text size smoothly
 * (down to {@value #MIN_TITLE_SP}sp) whenever a title would otherwise clip or
 * overflow. When text changes to something shorter, the original size is
 * restored automatically.
 */
public final class SmartTitleHelper {

    private static final float MIN_TITLE_SP = 12f;
    private static final int DIALOG_MAX_LINES = 2;
    private static final int TOOLBAR_MAX_LINES = 1;
    private static final int DIALOG_OUTER_INSET_DP = 12;
    private static final int DIALOG_TITLE_PAD_H_DP = 16;
    private static final int DIALOG_TITLE_PAD_TOP_DP = 16;
    private static final int DIALOG_TITLE_PAD_BOTTOM_DP = 8;
    private static final int DIALOG_ICON_GAP_DP = 8;
    private static final int TOOLBAR_NAV_INSET_MAX_DP = 48;
    private static final int TOOLBAR_TITLE_MARGIN_MAX_DP = 4;

    private SmartTitleHelper() {
    }

    /**
     * Installs auto-fit sizing on {@code androidx.appcompat.R.id.alertTitle}.
     * Default dialog margins stay untouched unless the title actually overflows
     * the normal width, in which case outer insets and title padding shrink
     * first before reducing font size down to {@value #MIN_TITLE_SP}sp.
     */
    public static void applyToDialog(@Nullable AlertDialog dialog) {
        if (dialog == null) return;
        TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
        if (title == null) return;
        attachFit(title, DIALOG_MAX_LINES, null, dialog.getWindow());
    }

    /**
     * Tightens oversized toolbar insets/margins (unless already smaller) and
     * installs auto-fit sizing on the toolbar's title {@link TextView}.
     */
    public static void fitToolbar(@Nullable Toolbar toolbar, @Nullable TextView titleView) {
        if (toolbar == null || titleView == null) return;
        tightenToolbarChrome(toolbar);
        attachFit(titleView, TOOLBAR_MAX_LINES, toolbar, null);
    }

    private static final class DialogChromeSnapshot {
        final WeakReference<Window> windowRef;
        final int origTitlePadS, origTitlePadT, origTitlePadE, origTitlePadB;
        final boolean hasTopPanel;
        final int origTopPadS, origTopPadT, origTopPadE, origTopPadB;
        final boolean hasIcon;
        final int origIconPadE, origIconMarginE;
        final boolean origIncludeFontPadding;
        final boolean hasTitleLp;
        final int origTitleWidth;
        final float origTitleWeight;
        boolean applied;
        int origNaturalAvailWidth;
        int origConfigWidthDp;

        DialogChromeSnapshot(@Nullable Window window, @NonNull TextView title) {
            this.windowRef = window == null ? null : new WeakReference<>(window);
            this.origIncludeFontPadding = title.getIncludeFontPadding();

            ViewParent p = title.getParent();
            if (p instanceof ViewGroup titleTemplate) {
                origTitlePadS = titleTemplate.getPaddingStart();
                origTitlePadT = titleTemplate.getPaddingTop();
                origTitlePadE = titleTemplate.getPaddingEnd();
                origTitlePadB = titleTemplate.getPaddingBottom();

                View icon = titleTemplate.findViewById(android.R.id.icon);
                if (icon != null && icon.getVisibility() != View.GONE) {
                    hasIcon = true;
                    origIconPadE = icon.getPaddingEnd();
                    origIconMarginE = icon.getLayoutParams() instanceof ViewGroup.MarginLayoutParams mlp
                            ? mlp.getMarginEnd() : 0;
                } else {
                    hasIcon = false;
                    origIconPadE = 0;
                    origIconMarginE = 0;
                }

                if (titleTemplate.getParent() instanceof ViewGroup topPanel) {
                    hasTopPanel = true;
                    origTopPadS = topPanel.getPaddingStart();
                    origTopPadT = topPanel.getPaddingTop();
                    origTopPadE = topPanel.getPaddingEnd();
                    origTopPadB = topPanel.getPaddingBottom();
                } else {
                    hasTopPanel = false;
                    origTopPadS = origTopPadT = origTopPadE = origTopPadB = 0;
                }
            } else {
                origTitlePadS = origTitlePadT = origTitlePadE = origTitlePadB = 0;
                hasIcon = false;
                origIconPadE = origIconMarginE = 0;
                hasTopPanel = false;
                origTopPadS = origTopPadT = origTopPadE = origTopPadB = 0;
            }

            if (title.getLayoutParams() instanceof LinearLayout.LayoutParams lp
                    && p instanceof LinearLayout ll
                    && ll.getOrientation() == LinearLayout.HORIZONTAL) {
                hasTitleLp = true;
                origTitleWidth = lp.width;
                origTitleWeight = lp.weight;
            } else {
                hasTitleLp = false;
                origTitleWidth = 0;
                origTitleWeight = 0f;
            }
        }
    }

    private static int tightenDialogMargins(@NonNull TextView title, @NonNull DialogChromeSnapshot snap) {
        int gain = 0;
        Window window = snap.windowRef == null ? null : snap.windowRef.get();
        if (window != null) {
            gain += KeyboardUtil.setDialogHorizontalInset(
                    window, dp(title, DIALOG_OUTER_INSET_DP));
        }

        title.setIncludeFontPadding(false);
        if (snap.hasTitleLp && title.getLayoutParams() instanceof LinearLayout.LayoutParams lp) {
            if (lp.width != 0 || lp.weight != 1f) {
                lp.width = 0;
                lp.weight = 1f;
                title.setLayoutParams(lp);
            }
        }

        ViewParent parent = title.getParent();
        if (parent instanceof ViewGroup titleTemplate) {
            int maxH = dp(titleTemplate, DIALOG_TITLE_PAD_H_DP);
            int maxTop = dp(titleTemplate, DIALOG_TITLE_PAD_TOP_DP);
            int maxBot = dp(titleTemplate, DIALOG_TITLE_PAD_BOTTOM_DP);
            int ps = Math.min(snap.origTitlePadS, maxH);
            int pe = Math.min(snap.origTitlePadE, maxH);
            int pt = Math.min(snap.origTitlePadT, maxTop);
            int pb = Math.min(snap.origTitlePadB, maxBot);
            if (ps != titleTemplate.getPaddingStart()
                    || pe != titleTemplate.getPaddingEnd()
                    || pt != titleTemplate.getPaddingTop()
                    || pb != titleTemplate.getPaddingBottom()) {
                titleTemplate.setPaddingRelative(ps, pt, pe, pb);
            }
            gain += (snap.origTitlePadS - ps) + (snap.origTitlePadE - pe);

            if (snap.hasIcon) {
                View icon = titleTemplate.findViewById(android.R.id.icon);
                if (icon != null && icon.getVisibility() != View.GONE) {
                    int maxGap = dp(icon, DIALOG_ICON_GAP_DP);
                    int newPadE = Math.min(snap.origIconPadE, maxGap);
                    if (newPadE != icon.getPaddingEnd()) {
                        icon.setPaddingRelative(icon.getPaddingStart(), icon.getPaddingTop(),
                                newPadE, icon.getPaddingBottom());
                    }
                    int newMarginE = snap.origIconMarginE;
                    if (icon.getLayoutParams() instanceof ViewGroup.MarginLayoutParams mlp) {
                        int allowedMarginEnd = Math.max(0, maxGap - newPadE);
                        newMarginE = Math.min(snap.origIconMarginE, allowedMarginEnd);
                        if (mlp.getMarginEnd() != newMarginE) {
                            mlp.setMarginEnd(newMarginE);
                            icon.setLayoutParams(mlp);
                        }
                    }
                    gain += (snap.origIconPadE - newPadE) + (snap.origIconMarginE - newMarginE);
                }
            }
            if (snap.hasTopPanel && titleTemplate.getParent() instanceof ViewGroup topPanel) {
                if (topPanel.getPaddingStart() != 0 || topPanel.getPaddingEnd() != 0) {
                    topPanel.setPaddingRelative(0, topPanel.getPaddingTop(), 0, topPanel.getPaddingBottom());
                }
                gain += snap.origTopPadS + snap.origTopPadE;
            }
        }
        snap.applied = true;
        return Math.max(0, gain);
    }

    private static void restoreDialogMargins(@NonNull TextView title, @NonNull DialogChromeSnapshot snap) {
        Window window = snap.windowRef == null ? null : snap.windowRef.get();
        if (window != null) {
            KeyboardUtil.restoreDialogHorizontalInset(window);
        }
        title.setIncludeFontPadding(snap.origIncludeFontPadding);
        if (snap.hasTitleLp && title.getLayoutParams() instanceof LinearLayout.LayoutParams lp) {
            if (lp.width != snap.origTitleWidth || lp.weight != snap.origTitleWeight) {
                lp.width = snap.origTitleWidth;
                lp.weight = snap.origTitleWeight;
                title.setLayoutParams(lp);
            }
        }
        ViewParent parent = title.getParent();
        if (parent instanceof ViewGroup titleTemplate) {
            titleTemplate.setPaddingRelative(
                    snap.origTitlePadS, snap.origTitlePadT, snap.origTitlePadE, snap.origTitlePadB);
            if (snap.hasIcon) {
                View icon = titleTemplate.findViewById(android.R.id.icon);
                if (icon != null) {
                    icon.setPaddingRelative(icon.getPaddingStart(), icon.getPaddingTop(),
                            snap.origIconPadE, icon.getPaddingBottom());
                    if (icon.getLayoutParams() instanceof ViewGroup.MarginLayoutParams mlp) {
                        mlp.setMarginEnd(snap.origIconMarginE);
                        icon.setLayoutParams(mlp);
                    }
                }
            }
            if (snap.hasTopPanel && titleTemplate.getParent() instanceof ViewGroup topPanel) {
                topPanel.setPaddingRelative(
                        snap.origTopPadS, snap.origTopPadT, snap.origTopPadE, snap.origTopPadB);
            }
        }
        snap.applied = false;
        snap.origNaturalAvailWidth = 0;
        snap.origConfigWidthDp = 0;
    }

    private static void tightenToolbarChrome(@NonNull Toolbar toolbar) {
        int maxNavInset = dp(toolbar, TOOLBAR_NAV_INSET_MAX_DP);
        if (toolbar.getContentInsetStartWithNavigation() > maxNavInset) {
            toolbar.setContentInsetStartWithNavigation(maxNavInset);
        }
        int maxMargin = dp(toolbar, TOOLBAR_TITLE_MARGIN_MAX_DP);
        if (toolbar.getTitleMarginStart() > maxMargin) {
            toolbar.setTitleMarginStart(maxMargin);
        }
        if (toolbar.getTitleMarginEnd() > maxMargin) {
            toolbar.setTitleMarginEnd(maxMargin);
        }
    }

    private static final class FitState {
        final float basePx;
        final int baseTextDir;
        final int maxLines;
        final WeakReference<TextView> tvRef;
        final WeakReference<Toolbar> toolbarRef;
        @Nullable final DialogChromeSnapshot dialogChrome;
        final Runnable refitTask;
        boolean singleLineMode;
        boolean refitQueued;

        FitState(TextView tv, int maxLines, @Nullable Toolbar toolbar, @Nullable Window dialogWindow) {
            this.basePx = tv.getTextSize();
            this.baseTextDir = tv.getTextDirection();
            this.maxLines = maxLines;
            this.tvRef = new WeakReference<>(tv);
            this.toolbarRef = toolbar == null ? null : new WeakReference<>(toolbar);
            this.dialogChrome = dialogWindow == null ? null : new DialogChromeSnapshot(dialogWindow, tv);
            this.refitTask = () -> {
                refitQueued = false;
                TextView target = tvRef.get();
                if (target == null) return;
                Toolbar tb = toolbarRef == null ? null : toolbarRef.get();
                if (toolbarRef != null && tb == null) return;
                refit(target, this, tb);
            };
        }
    }

    private static void scheduleRefit(@NonNull TextView tv, @NonNull FitState state) {
        if (state.refitQueued) return;
        state.refitQueued = true;
        tv.post(state.refitTask);
    }

    private static void attachFit(@NonNull TextView tv, int maxLines,
                                  @Nullable Toolbar toolbar, @Nullable Window dialogWindow) {
        Object existing = tv.getTag(R.id.tag_smart_title_wired);
        if (existing instanceof FitState state) {
            scheduleRefit(tv, state);
            return;
        }
        tv.setSingleLine(false);
        tv.setHorizontallyScrolling(false);
        tv.setMaxLines(maxLines);

        FitState state = new FitState(tv, maxLines, toolbar, dialogWindow);
        tv.setTag(R.id.tag_smart_title_wired, state);
        tv.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (l != ol || t != ot || r != or || b != ob) {
                scheduleRefit(tv, state);
            }
        });
        tv.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) {
                scheduleRefit(tv, state);
            }
        });
        if (toolbar != null) {
            toolbar.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (l != ol || r != or) {
                    TextView current = state.tvRef.get();
                    if (current != null) scheduleRefit(current, state);
                }
            });
        }
        scheduleRefit(tv, state);
    }

    private static void refit(@NonNull TextView tv, @NonNull FitState state, @Nullable Toolbar toolbar) {
        CharSequence text = tv.getText();
        if (TextUtils.isEmpty(text)) return;
        float basePx = state.basePx;
        if (basePx <= 0f) return;

        int availWidth = toolbar != null ? computeToolbarTitleWidth(toolbar, tv)
                : tv.getWidth() - tv.getCompoundPaddingLeft() - tv.getCompoundPaddingRight();
        if (availWidth <= 0) return;

        int maxLines = state.maxLines;
        float minPx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, MIN_TITLE_SP, tv.getResources().getDisplayMetrics());
        float effectiveMin = Math.min(minPx, basePx);

        TextPaint paint = new TextPaint(tv.getPaint());
        DialogChromeSnapshot chrome = state.dialogChrome;
        if (chrome != null) {
            int configWidthDp = tv.getResources().getConfiguration().screenWidthDp;
            if (!chrome.applied) {
                chrome.origNaturalAvailWidth = availWidth;
                chrome.origConfigWidthDp = configWidthDp;
                if (!fits(tv, paint, text, availWidth, maxLines, basePx)) {
                    int gain = tightenDialogMargins(tv, chrome);
                    if (gain > 0) {
                        scheduleRefit(tv, state);
                        return;
                    }
                }
            } else if (configWidthDp != chrome.origConfigWidthDp) {
                restoreDialogMargins(tv, chrome);
                scheduleRefit(tv, state);
                return;
            } else if (chrome.origNaturalAvailWidth > 0
                    && fits(tv, paint, text, chrome.origNaturalAvailWidth, maxLines, basePx)) {
                restoreDialogMargins(tv, chrome);
            }
        }

        float targetPx;
        boolean fitsAtMin;
        if (fits(tv, paint, text, availWidth, maxLines, basePx)) {
            targetPx = basePx;
            fitsAtMin = true;
        } else if (!fits(tv, paint, text, availWidth, maxLines, effectiveMin)) {
            targetPx = effectiveMin;
            fitsAtMin = false;
        } else {
            float lo = effectiveMin;
            float hi = basePx;
            for (int i = 0; i < 8 && (hi - lo) > 0.5f; i++) {
                float mid = (lo + hi) * 0.5f;
                if (fits(tv, paint, text, availWidth, maxLines, mid)) {
                    lo = mid;
                } else {
                    hi = mid;
                }
            }
            targetPx = lo;
            fitsAtMin = true;
        }

        String raw = text.toString();
        boolean isPath = raw.indexOf('/') >= 0 && !raw.contains(" / ");
        boolean singleLineStartEllipsize = !fitsAtMin && isPath;
        if (singleLineStartEllipsize) {
            if (!state.singleLineMode) {
                state.singleLineMode = true;
                tv.setSingleLine(true);
                tv.setMaxLines(1);
            }
            if (tv.getTextDirection() != View.TEXT_DIRECTION_LTR) {
                tv.setTextDirection(View.TEXT_DIRECTION_LTR);
            }
            if (tv.getEllipsize() != TextUtils.TruncateAt.START) {
                tv.setEllipsize(TextUtils.TruncateAt.START);
            }
        } else {
            if (state.singleLineMode || tv.getMaxLines() != maxLines) {
                state.singleLineMode = false;
                tv.setSingleLine(false);
                tv.setHorizontallyScrolling(false);
                tv.setMaxLines(maxLines);
            }
            if (tv.getTextDirection() != state.baseTextDir) {
                tv.setTextDirection(state.baseTextDir);
            }
            TextUtils.TruncateAt desired = fitsAtMin ? null : TextUtils.TruncateAt.END;
            if (tv.getEllipsize() != desired) {
                tv.setEllipsize(desired);
            }
        }
        if (Math.abs(tv.getTextSize() - targetPx) >= 0.5f) {
            tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, targetPx);
        }
    }

    private static boolean fits(@NonNull TextView tv, @NonNull TextPaint paint,
                                @NonNull CharSequence text, int availWidth,
                                int maxLines, float sizePx) {
        paint.setTextSize(sizePx);
        if (maxLines == 1 && TextUtils.indexOf(text, '\n') < 0) {
            return paint.measureText(text, 0, text.length()) <= availWidth + 0.5f;
        }
        StaticLayout layout = StaticLayout.Builder
                .obtain(text, 0, text.length(), paint, availWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setBreakStrategy(tv.getBreakStrategy())
                .setHyphenationFrequency(tv.getHyphenationFrequency())
                .setIncludePad(false)
                .setMaxLines(Integer.MAX_VALUE)
                .build();
        if (layout.getLineCount() > maxLines) return false;
        for (int i = 0; i < layout.getLineCount(); i++) {
            if (layout.getLineWidth(i) > availWidth + 0.5f) return false;
        }
        return true;
    }

    /**
     * Measures the true horizontal budget between visible left and right
     * siblings in a {@link Toolbar}, ignoring {@code titleView}'s own wrapped
     * width so shrunk titles can grow back when the text shortens.
     */
    private static int computeToolbarTitleWidth(@NonNull Toolbar toolbar, @NonNull TextView titleView) {
        int tbWidth = toolbar.getWidth();
        if (tbWidth <= 0) return 0;
        CharSequence subtitle = toolbar.getSubtitle();
        int leftBound = toolbar.getPaddingLeft();
        int rightBound = tbWidth - toolbar.getPaddingRight();
        boolean sawLeft = false;
        boolean sawRight = false;
        int tLeft = titleView.getLeft();
        int tRight = titleView.getRight();
        if (tRight <= tLeft) return 0;

        int count = toolbar.getChildCount();
        for (int i = 0; i < count; i++) {
            View child = toolbar.getChildAt(i);
            if (child == titleView || child.getVisibility() == View.GONE) continue;
            if (child instanceof TextView subTv
                    && !TextUtils.isEmpty(subtitle)
                    && TextUtils.equals(subtitle, subTv.getText())) {
                continue;
            }
            int marginLeft = 0;
            int marginRight = 0;
            if (child.getLayoutParams() instanceof ViewGroup.MarginLayoutParams mlp) {
                marginLeft = mlp.leftMargin;
                marginRight = mlp.rightMargin;
            }
            int tCenterSum = tLeft + tRight;
            int childCenterSum = child.getLeft() + child.getRight();
            boolean overlapsVertically = Math.min(titleView.getBottom(), child.getBottom())
                    > Math.max(titleView.getTop(), child.getTop());
            if (!overlapsVertically) continue;
            if (childCenterSum <= tCenterSum) {
                sawLeft = true;
                leftBound = Math.max(leftBound, child.getRight() + marginRight);
            } else {
                sawRight = true;
                rightBound = Math.min(rightBound, child.getLeft() - marginLeft);
            }
        }
        if (!sawLeft) leftBound += Math.max(0, toolbar.getContentInsetLeft());
        if (!sawRight) rightBound -= Math.max(0, toolbar.getContentInsetRight());
        boolean rtl = toolbar.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        int titleMarginLeft = rtl ? toolbar.getTitleMarginEnd() : toolbar.getTitleMarginStart();
        int titleMarginRight = rtl ? toolbar.getTitleMarginStart() : toolbar.getTitleMarginEnd();
        return rightBound - leftBound - titleMarginLeft - titleMarginRight
                - titleView.getCompoundPaddingLeft() - titleView.getCompoundPaddingRight();
    }

    private static int dp(@NonNull View view, int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, view.getResources().getDisplayMetrics()));
    }
}

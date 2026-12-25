package io.github.abdurazaaqmohammed.ui.common.components;

import android.content.Context;
import android.content.res.TypedArray;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatImageButton;
import androidx.core.widget.TextViewCompat;

import com.google.android.material.color.MaterialColors;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

/**
 * Inline expandable explanation: a small ? toggle that flips to − when the
 * explanation below it is visible. Collapsed by default. Used for
 * explanatory copy under settings rows without permanently spending space.
 *
 * <p>Set the explanation from XML with {@code app:infoText="@string/..."}.
 */
public final class MpInfoExpand extends LinearLayout {

    private final ImageButton toggle;
    private final TextView body;
    private boolean expanded;

    public MpInfoExpand(@NonNull Context context) {
        this(context, null);
    }

    public MpInfoExpand(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);

        CharSequence text = null;
        if (attrs != null) {
            TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.MpInfoExpand);
            text = a.getText(R.styleable.MpInfoExpand_infoText);
            a.recycle();
        }

        int onSurfaceVariant = MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOnSurfaceVariant, 0);

        toggle = new AppCompatImageButton(context);
        toggle.setImageResource(R.drawable.ic_help_outline_24);
        toggle.setColorFilter(onSurfaceVariant);
        toggle.setContentDescription(context.getString(R.string.show_explanation));
        // Bare 18dp glyph on a 48dp transparent hit box. The padding centers
        // the glyph and keeps the full touch target.
        int hitSize = UiButtons.dimen(context, R.dimen.mp_touch_target);
        int iconSize = UiButtons.dimen(context, R.dimen.mp_icon_sm);
        int pad = (hitSize - iconSize) / 2;
        toggle.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(hitSize, hitSize);
        int gap = UiButtons.dimen(context, R.dimen.mp_space_xxs);
        tp.topMargin = gap;
        tp.bottomMargin = gap;
        addView(toggle, tp);

        body = new TextView(context);
        body.setText(text);
        TextViewCompat.setTextAppearance(body, R.style.TextAppearance_MPManager_BodySmall);
        body.setTextColor(onSurfaceVariant);
        AppFont.applyTo(body);
        body.setVisibility(GONE);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        addView(body, bp);

        toggle.setOnClickListener(v -> setExpanded(!expanded));
    }

    /** Sets or replaces the explanation text. */
    public void setText(@Nullable CharSequence text) {
        body.setText(text);
    }

    /** Flips the control to expanded or collapsed and animates nothing else. */
    public void setExpanded(boolean value) {
        expanded = value;
        body.setVisibility(value ? VISIBLE : GONE);
        toggle.setImageResource(value
                ? R.drawable.ic_minus_24
                : R.drawable.ic_help_outline_24);
        toggle.setContentDescription(getContext().getString(value
                ? R.string.hide_explanation
                : R.string.show_explanation));
    }

    /** True when the explanation is visible. */
    public boolean isExpanded() {
        return expanded;
    }

    /** True when the explanation has no text yet. */
    public boolean isEmpty() {
        return body.getText().length() == 0;
    }

    /**
     * Read-only access to the explanation text view. Migration code moves
     * this view into a settings row body container; detach it from this
     * component's layout first. The component stays usable: callers can
     * still flip the explanation with {@link #setExpanded(boolean)}.
     */
    @NonNull
    public TextView bodyView() {
        return body;
    }

    /** Read-only access for tests and accessibility hosts. */
    @NonNull
    public View toggleView() {
        return toggle;
    }
}

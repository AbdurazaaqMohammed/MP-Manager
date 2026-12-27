package io.github.abdurazaaqmohammed.ui.common.components;

import android.content.Context;
import android.content.res.TypedArray;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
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
 * Inline expandable explanation: a borderless info toggle that highlights when
 * the explanation below it is visible. Collapsed by default. Used for
 * explanatory copy under settings rows without permanently spending space.
 *
 * <p>Set the explanation from XML with {@code app:infoText="@string/..."}.
 */
public final class MpInfoExpand extends LinearLayout {

    private final ImageButton toggle;
    private final TextView body;
    private final int onSurfaceVariant;
    private final int primary;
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

        onSurfaceVariant = MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOnSurfaceVariant, 0);
        primary = MaterialColors.getColor(this,
                androidx.appcompat.R.attr.colorPrimary, onSurfaceVariant);

        toggle = new AppCompatImageButton(context);
        TypedValue ripple = new TypedValue();
        if (context.getTheme().resolveAttribute(
                androidx.appcompat.R.attr.selectableItemBackgroundBorderless, ripple, true)
                && ripple.resourceId != 0) {
            toggle.setBackgroundResource(ripple.resourceId);
        } else {
            toggle.setBackground(null);
        }
        toggle.setImageResource(R.drawable.baseline_info_24);
        toggle.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        toggle.setColorFilter(onSurfaceVariant);
        toggle.setContentDescription(context.getString(R.string.show_explanation));
        // Bare 18dp glyph on a 48dp borderless hit box. The padding centers
        // the glyph and keeps the full touch target.
        int hitSize = UiButtons.dimen(context, R.dimen.mp_touch_target);
        int iconSize = UiButtons.dimen(context, R.dimen.mp_icon_sm);
        int pad = (hitSize - iconSize) / 2;
        toggle.setPadding(pad, pad, pad, pad);
        addView(toggle, new LinearLayout.LayoutParams(hitSize, hitSize));

        body = new TextView(context);
        body.setText(text);
        TextViewCompat.setTextAppearance(body, R.style.TextAppearance_MPManager_BodySmall);
        body.setTextColor(onSurfaceVariant);
        body.setLineSpacing(0f, 1.15f);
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
        if (body.getParent() instanceof ViewGroup host && host != this) {
            host.setVisibility(value ? VISIBLE : GONE);
        }
        toggle.setImageResource(R.drawable.baseline_info_24);
        toggle.setColorFilter(value ? primary : onSurfaceVariant);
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

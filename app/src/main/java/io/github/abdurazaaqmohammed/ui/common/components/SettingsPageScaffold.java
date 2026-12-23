package io.github.abdurazaaqmohammed.ui.common.components;

import android.app.Activity;
import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.widget.TextViewCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar;

/**
 * Composition-only page structure for settings/reference screens.
 *
 * <p>It is attached to an activity from {@code onCreate()} after
 * {@link io.github.abdurazaaqmohammed.ui.common.base.BaseActivity} has applied
 * the saved theme, font and insets. It deliberately does not introduce another
 * Activity base class.
 */
public final class SettingsPageScaffold {

    private final Activity activity;
    private final LinearLayout root;
    private final LinearLayout content;
    private final ResponsiveButtonBar actions;
    private final MaterialToolbar toolbar;

    private SettingsPageScaffold(@NonNull Activity activity,
                                 @NonNull LinearLayout root,
                                 @NonNull LinearLayout content,
                                 @NonNull ResponsiveButtonBar actions,
                                 @NonNull MaterialToolbar toolbar) {
        this.activity = activity;
        this.root = root;
        this.content = content;
        this.actions = actions;
        this.toolbar = toolbar;
    }

    @NonNull
    public static SettingsPageScaffold bind(@NonNull Activity activity, @Nullable CharSequence title) {
        int pad = UiButtons.dimen(activity, R.dimen.mp_screen_padding_horizontal);
        int padTop = UiButtons.dimen(activity, R.dimen.mp_space_sm);
        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPaddingRelative(pad, padTop, pad, pad);
        scroll.addView(content, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return bind(activity, title, scroll, content);
    }

    /**
     * Binds the shared page chrome around a body whose scrolling/layout is
     * managed by its caller. The supplied layout is also exposed by
     * {@link #content()}. Use this for a search header and preference fragment
     * whose RecyclerView must not be nested in the scaffold's {@link ScrollView}.
     */
    @NonNull
    public static SettingsPageScaffold bind(@NonNull Activity activity,
                                           @Nullable CharSequence title,
                                           @NonNull LinearLayout body) {
        return bind(activity, title, body, body);
    }

    @NonNull
    private static SettingsPageScaffold bind(@NonNull Activity activity,
                                            @Nullable CharSequence title,
                                            @NonNull View body,
                                            @NonNull LinearLayout content) {
        PageFrame frame = PageFrame.create(activity, title);
        frame.addBody(body);

        ResponsiveButtonBar actions = UiButtons.createResponsiveBar(activity, false);
        frame.finish(actions, title);
        return new SettingsPageScaffold(activity, frame.root(), content, actions, frame.toolbar());
    }

    @NonNull
    public LinearLayout content() {
        return content;
    }

    @NonNull
    public LinearLayout root() {
        return root;
    }

    @NonNull
    public ResponsiveButtonBar actions() {
        return actions;
    }

    @NonNull
    public MaterialToolbar toolbar() {
        return toolbar;
    }

    /** Foreground appropriate to this page's actual {@code colorSurface}. */
    public int onSurfaceColor() {
        return resolveOnSurfaceColor(activity);
    }

    /**
     * Shared on-surface resolver: reads the theme's applied {@code colorSurface}
     * (falling back to the existing elevated-surface chain) and lets the theme
     * registry pick a contrast-safe foreground. Reused by the list scaffold so
     * rows and empty states do not invent a competing color policy.
     */
    static int resolveOnSurfaceColor(@NonNull Activity activity) {
        int surface = MaterialColors.getColor(activity,
                com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT);
        if (surface == Color.TRANSPARENT) surface = ThemeRegistry.elevatedSurfaceColor(activity);
        return ThemeRegistry.onSurfaceColor(activity, surface);
    }

    /** Section heading using the same resolved on-surface color as the app's other chrome. */
    public void addSection(@NonNull CharSequence title) {
        TextView view = new TextView(activity);
        view.setText(title);
        TextViewCompat.setTextAppearance(view, R.style.TextAppearance_MPManager_SectionHeader);
        view.setTextColor(onSurfaceColor());
        view.setPaddingRelative(0, UiButtons.dimen(activity, R.dimen.mp_space_md),
                0, UiButtons.dimen(activity, R.dimen.mp_space_sm));
        AppFont.applyTo(view);
        ViewCompat.setAccessibilityHeading(view, true);
        content.addView(view, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    /**
     * Adds one row: label (and optional supporting text) above the supplied
     * control so long labels remain readable at large font scales.
     *
     * <p>The label is associated with the control's real focus target instead
     * of overwriting its spoken name. Controls that already name themselves
     * (text fields via their Material hint, check/switch text, buttons) keep
     * their own label; only a nameless leaf control such as a slider receives
     * the row label as a fallback content description.
     */
    @NonNull
    public View addRow(@NonNull CharSequence label,
                       @Nullable CharSequence supporting,
                       @NonNull View control) {
        int onSurface = onSurfaceColor();
        if (control.getId() == View.NO_ID) control.setId(View.generateViewId());

        View focusTarget = focusTarget(control);
        if (focusTarget.getId() == View.NO_ID) focusTarget.setId(View.generateViewId());
        if (needsFallbackLabel(focusTarget)) focusTarget.setContentDescription(label);

        int rowPad = UiButtons.dimen(activity, R.dimen.mp_space_sm);
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPaddingRelative(0, rowPad, 0, rowPad);

        TextView labelView = new TextView(activity);
        labelView.setText(label);
        TextViewCompat.setTextAppearance(labelView, R.style.TextAppearance_MPManager_BodyLarge);
        labelView.setTextColor(onSurface);
        labelView.setLabelFor(focusTarget.getId());
        AppFont.applyTo(labelView);
        row.addView(labelView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (supporting != null && supporting.length() > 0) {
            TextView support = new TextView(activity);
            support.setText(supporting);
            TextViewCompat.setTextAppearance(support, R.style.TextAppearance_MPManager_BodySmall);
            support.setTextColor(MaterialColors.getColor(activity,
                    com.google.android.material.R.attr.colorOnSurfaceVariant, onSurface));
            AppFont.applyTo(support);
            row.addView(support, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        LinearLayout.LayoutParams controlParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        controlParams.topMargin = rowPad;
        row.addView(control, controlParams);
        content.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    /**
     * Text fields expose their own editor; the wrapper layout is deliberately
     * hidden from accessibility by Material, so labels must point at the editor
     * (whose ID is unique per {@code MpFields} instance).
     */
    @NonNull
    private static View focusTarget(@NonNull View control) {
        if (control instanceof TextInputLayout) {
            EditText editor = ((TextInputLayout) control).getEditText();
            if (editor != null) return editor;
        }
        return control;
    }

    /**
     * True only for controls with no self-provided name. TextViews (including
     * check/switch/button labels and the state readout) and containers are left
     * alone so their own text or child semantics stay authoritative.
     */
    private static boolean needsFallbackLabel(@NonNull View target) {
        return target.getContentDescription() == null
                && !(target instanceof TextView)
                && !(target instanceof ViewGroup);
    }
}

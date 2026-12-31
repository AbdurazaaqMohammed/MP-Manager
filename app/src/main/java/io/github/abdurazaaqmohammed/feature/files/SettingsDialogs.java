package io.github.abdurazaaqmohammed.feature.files;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.components.MpInfoExpand;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

import android.content.Context;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Space;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.materialswitch.MaterialSwitch;

/**
 * Settings row and menu builders extracted verbatim from
 * SettingsController. Each builder takes the host activity context as
 * its first parameter; no instance state crosses the boundary.
 */
public final class SettingsDialogs {

    private SettingsDialogs() {
    }

    /**
     * Resolves one files-page settings-row include and attaches the
     * standard title and icon. The include tag keeps the row id, so
     * {@code findViewById} and tests keep working.
     */
    public static MpFields.SettingsRow mpRow(Context activity,
            SettingsController.ViewFinder root, int includeId,
            int titleRes, int iconRes) {
        MpFields.SettingsRow row = MpFields.attachSettingsRow(
                root.findViewById(includeId), activity.getString(titleRes));
        // attachSettingsRow uniquifies the template ids; restore the
        // include tag id so findViewById(R.id.<rowId>) keeps resolving.
        row.root.setId(includeId);
        row.iconView.setImageResource(iconRes);
        return row;
    }

    /**
     * Adds a trailing switch to a row tail with the Standalone switch
     * style (48dp minimum target) and restores the stable id.
     */
    public static MaterialSwitch mpSwitch(Context activity,
            MpFields.SettingsRow row, int switchId, int labelRes) {
        MaterialSwitch switchView = new MaterialSwitch(activity);
        switchView.setId(switchId);
        switchView.setContentDescription(activity.getString(labelRes));
        switchView.setMinimumWidth(UiButtons.dimen(activity, R.dimen.mp_touch_target));
        switchView.setMinimumHeight(UiButtons.dimen(activity, R.dimen.mp_touch_target));
        row.tailGroup.addView(switchView);
        // Keep the legacy full-row click target: the pre-template rows were
        // wholly clickable. wireSwitchRowClicks only reaches the tail now.
        if (!row.root.hasOnClickListeners()) {
            row.root.setFocusable(true);
            row.root.setOnClickListener(v -> {
                if (switchView.isEnabled()) switchView.toggle();
            });
        }
        return switchView;
    }

    /**
     * Adds a trailing tonal button to a row tail and restores the stable
     * id. The tail holds the label, so the button keeps no own text.
     */
    public static MaterialButton mpButton(Context activity,
            MpFields.SettingsRow row, int buttonId, int labelRes) {
        return mpButton(activity, row, buttonId, labelRes, labelRes);
    }

    public static MaterialButton mpButton(Context activity,
            MpFields.SettingsRow row, int buttonId,
            int buttonTextRes, int contentDescRes) {
        MaterialButton button = UiButtons.create(activity, buttonTextRes, UiButtons.Variant.TONAL);
        button.setId(buttonId);
        button.setContentDescription(activity.getString(contentDescRes));
        AppFont.applyTo(button);
        row.tailGroup.addView(button);
        return button;
    }

    /** Adds the 18dp chevron to a row tail. */
    public static ImageView mpChevron(View anchor) {
        Context context = anchor.getContext();
        ImageView chevron = new ImageView(context);
        chevron.setImageResource(R.drawable.ic_chevron_right);
        chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        chevron.setColorFilter(MaterialColors.getColor(chevron,
                com.google.android.material.R.attr.colorOnSurfaceVariant, 0));
        int size = UiButtons.dimen(context, R.dimen.mp_icon_sm);
        chevron.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        return chevron;
    }

    /** Adds a middle-ellipsized path value text to a row body. */
    public static TextView mpPathText(MpFields.SettingsRow row, int pathId) {
        TextView path = new TextView(row.root.getContext());
        path.setId(pathId);
        path.setSingleLine(true);
        path.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        androidx.core.widget.TextViewCompat.setTextAppearance(
                path, R.style.TextAppearance_MPManager_BodySmall);
        path.setTextColor(MaterialColors.getColor(path,
                com.google.android.material.R.attr.colorOnSurfaceVariant, 0));
        AppFont.applyTo(path);
        row.bodyContainer.addView(path);
        row.bodyContainer.setVisibility(View.VISIBLE);
        return path;
    }

    /**
     * Hosts an MpInfoExpand explanation on a row: the body view moves to
     * the body container, and the component keeps only its toggle at the
     * tail front, per the documented tail order.
     */
    public static void mpInfoBody(Context activity,
            MpFields.SettingsRow row, int infoId, int textRes) {
        MpInfoExpand info = new MpInfoExpand(row.root.getContext());
        info.setId(infoId);
        info.setText(activity.getString(textRes));
        ViewGroup infoLayout = (ViewGroup) info.bodyView().getParent();
        infoLayout.removeView(info.bodyView());
        row.bodyContainer.addView(info.bodyView());
        row.bodyContainer.setVisibility(View.GONE);
        row.tailGroup.addView(info, 0);
        row.tailGroup.addView(mpTailGap(row.root.getContext()), 1);
    }

    /** Adds a static BodySmall explanation line to a row body. */
    public static void mpStaticBody(Context activity,
            MpFields.SettingsRow row, int textRes) {
        mpStaticBody(activity, row, textRes, 0);
    }

    /**
     * Adds a static BodySmall explanation line to a row body and restores
     * a stable id when one is given, so findViewById keeps resolving.
     */
    public static void mpStaticBody(Context activity,
            MpFields.SettingsRow row, int textRes, int bodyId) {
        TextView body = new TextView(row.root.getContext());
        if (bodyId != 0) body.setId(bodyId);
        body.setText(activity.getString(textRes));
        androidx.core.widget.TextViewCompat.setTextAppearance(
                body, R.style.TextAppearance_MPManager_BodySmall);
        body.setTextColor(MaterialColors.getColor(body,
                com.google.android.material.R.attr.colorOnSurfaceVariant, 0));
        AppFont.applyTo(body);
        row.bodyContainer.addView(body);
        row.bodyContainer.setVisibility(View.VISIBLE);
    }

    /** 2dp spacer between the info toggle hit box and the switch in a tail. */
    public static View mpTailGap(Context context) {
        Space gap = new Space(context);
        gap.setLayoutParams(new LinearLayout.LayoutParams(
                UiButtons.dimen(context, R.dimen.mp_space_xxs), 0));
        return gap;
    }

    /**
     * Inflates the exposed-select template into a row bottom container
     * and attaches a plain dropdown (no embedded action).
     */
    public static MpFields.ActionSelect mpBottomSelect(Context activity,
            MpFields.SettingsRow row) {
        View tag = LayoutInflater.from(activity).inflate(R.layout.view_field_exposed_select_action, row.bottomContainer, false);
                row.bottomContainer.addView(tag);
        return MpFields.attachSelect(tag, null);
    }

    /**
     * Inflates the exposed-select template into a row bottom container
     * and attaches a dropdown with one embedded pick action.
     */
    public static MpFields.ActionSelect mpBottomActionSelect(Context activity,
            MpFields.SettingsRow row, int actionRes) {
        View tag = LayoutInflater.from(activity).inflate(R.layout.view_field_exposed_select_action, row.bottomContainer, false);
                row.bottomContainer.addView(tag);
        return MpFields.attachActionSelect(tag, null, activity.getString(actionRes));
    }

    /** Inflates one inline settings row into a section content group. */
    public static MpFields.SettingsRow newRow(Context activity,
            MpFields.SettingsSection section, int rowId,
            int titleRes, int iconRes) {
        return inflateFilesRow(activity, section, rowId, titleRes,
                iconRes, R.layout.view_settings_row);
    }

    /** Inflates one stacked settings row into a section content group. */
    public static MpFields.SettingsRow newStackedRow(Context activity,
            MpFields.SettingsSection section, int rowId,
            int titleRes, int iconRes) {
        return inflateFilesRow(activity, section, rowId, titleRes,
                iconRes, R.layout.view_settings_row_stacked);
    }

    /**
     * Inflates one settings row into a section content group and attaches
     * the standard title and icon. The row root keeps the stable id, so
     * findViewById keeps resolving after the template ids are uniquified.
     */
    public static MpFields.SettingsRow inflateFilesRow(Context activity,
            MpFields.SettingsSection section, int rowId,
            int titleRes, int iconRes, int layoutRes) {
        View rowRoot = LayoutInflater.from(activity).inflate(layoutRes, section.contentGroup, false);
                section.contentGroup.addView(rowRoot);
        MpFields.SettingsRow row = MpFields.attachSettingsRow(
                rowRoot, activity.getString(titleRes));
        if (rowId != 0) rowRoot.setId(rowId);
        row.iconView.setImageResource(iconRes);
        return row;
    }

    /**
     * Inflates one single-line select row into a section content group and
     * restores the stable row id. Callers set the value text and the row
     * click action.
     */
    public static MpFields.SettingsSelectRow newSelectRow(Context activity,
            MpFields.SettingsSection section,
            int rowId, int titleRes, int iconRes) {
        View rowRoot = LayoutInflater.from(activity).inflate(R.layout.view_settings_row_select, section.contentGroup, false);
                section.contentGroup.addView(rowRoot);
        MpFields.SettingsSelectRow row = MpFields.attachSelectRow(
                rowRoot, activity.getString(titleRes));
        rowRoot.setId(rowId);
        row.iconView.setImageResource(iconRes);
        return row;
    }

    /**
     * Inflates one inline settings row into a root-page group container and
     * attaches the standard title and icon. The row root keeps the stable
     * id, so findViewById keeps resolving after the template ids are
     * uniquified.
     */
    public static MpFields.SettingsRow inflateRootRow(Context activity,
            ViewGroup parent, int rowId, int titleRes, int iconRes) {
        View rowRoot = LayoutInflater.from(activity).inflate(R.layout.view_settings_row, parent, false);
                parent.addView(rowRoot);
        MpFields.SettingsRow row = MpFields.attachSettingsRow(
                rowRoot, activity.getString(titleRes));
        rowRoot.setId(rowId);
        row.iconView.setImageResource(iconRes);
        return row;
    }

    /**
     * Inflates one single-line select row into a root-page group container
     * and restores the stable row id. Callers set the value text and the row
     * click action.
     */
    public static MpFields.SettingsSelectRow inflateSelectRow(Context activity,
            ViewGroup parent, int rowId, int titleRes, int iconRes) {
        View rowRoot = LayoutInflater.from(activity).inflate(R.layout.view_settings_row_select, parent, false);
                parent.addView(rowRoot);
        MpFields.SettingsSelectRow row = MpFields.attachSelectRow(
                rowRoot, activity.getString(titleRes));
        rowRoot.setId(rowId);
        row.iconView.setImageResource(iconRes);
        return row;
    }

    /** Adds a hidden vertical group container with the stable id to a parent. */
    public static LinearLayout rootGroup(Context activity, ViewGroup parent, int id) {
        LinearLayout group = new LinearLayout(activity);
        group.setId(id);
        group.setOrientation(LinearLayout.VERTICAL);
        group.setVisibility(View.GONE);
        parent.addView(group);
        return group;
    }

    /** Adds a BodySmall on-surface-variant status line with the stable id. */
    public static TextView rootStatusLine(Context activity, ViewGroup parent, int id) {
        TextView status = new TextView(activity);
        status.setId(id);
        int padH = UiButtons.dimen(activity, R.dimen.mp_space_md);
        int padV = UiButtons.dimen(activity, R.dimen.mp_space_xs);
        status.setPaddingRelative(padH, padV, padH, padV);
        androidx.core.widget.TextViewCompat.setTextAppearance(
                status, R.style.TextAppearance_MPManager_BodySmall);
        status.setTextColor(MaterialColors.getColor(status,
                com.google.android.material.R.attr.colorOnSurfaceVariant, 0));
        AppFont.applyTo(status);
        parent.addView(status);
        return status;
    }
}

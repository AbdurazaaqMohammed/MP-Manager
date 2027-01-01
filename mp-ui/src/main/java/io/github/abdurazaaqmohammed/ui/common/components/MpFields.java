package io.github.abdurazaaqmohammed.ui.common.components;

import android.content.Context;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.Filter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.TooltipCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

/**
 * Small Material 3 control factories for first-party forms.
 *
 * <p>Each factory takes the Context that should provide the theme. For dialog
 * content, pass the builder's Context so the dialog overlay is inherited.
 * No state is stored here: callers own values and restore them through their
 * normal Android lifecycle.
 */
public final class MpFields {

    private MpFields() {
    }

    /** Avoid depending on {@code java.util.function} at the app's minSdk. */
    public interface ValueListener<T> {
        void onChanged(T value);
    }

    /** Outlined text field with label, hint/placeholder and an optional error slot. */
    @NonNull
    public static TextInputLayout outlinedText(@NonNull Context context,
                                               @Nullable CharSequence label,
                                               @Nullable CharSequence hint,
                                               boolean multiLine) {
        TextInputLayout layout = (TextInputLayout) LayoutInflater.from(context)
                .inflate(R.layout.view_field_outlined, null, false);
        layout.setHint(label);
        // Keep labels above placeholders, including before the first focus change.
        layout.setExpandedHintEnabled(false);
        layout.setPlaceholderText(hint);

        TextInputEditText input = layout.findViewById(R.id.mp_field_input);
        // The XML template is inflated for every field, so its fixed IDs would
        // be duplicated across a page. Unique IDs keep identifiers,
        // labelFor/labeledBy relations and hierarchy state unambiguous.
        layout.setId(android.view.View.generateViewId());
        if (input != null) {
            input.setId(android.view.View.generateViewId());
            input.setSingleLine(!multiLine);
            if (multiLine) {
                input.setMinLines(3);
                input.setGravity(Gravity.TOP);
            }
            input.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            AppFont.applyTo(input);
        }
        return layout;
    }

    /** Pill search field with leading search icon and clear-text trailing action. */
    @NonNull
    public static TextInputLayout searchField(@NonNull Context context,
                                              @Nullable CharSequence label,
                                              @Nullable CharSequence placeholder) {
        TextInputLayout layout = (TextInputLayout) LayoutInflater.from(context)
                .inflate(R.layout.view_field_search, null, false);
        layout.setHint(label);
        layout.setExpandedHintEnabled(false);
        layout.setPlaceholderText(placeholder);

        TextInputEditText input = layout.findViewById(R.id.mp_search_input);
        layout.setId(android.view.View.generateViewId());
        if (input != null) {
            input.setId(android.view.View.generateViewId());
            input.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            AppFont.applyTo(input);
        }
        return layout;
    }

    /**
     * Select-only Material exposed dropdown. The label belongs to the layout;
     * the selected value is the editor text. A non-filtering adapter keeps all
     * options visible when the menu is re-opened.
     */
    @NonNull
    public static TextInputLayout exposedSelect(@NonNull Context context,
                                                @Nullable CharSequence label,
                                                @NonNull CharSequence[] entries,
                                                int selectedIndex,
                                                @Nullable ValueListener<Integer> onSelected) {
        TextInputLayout layout = (TextInputLayout) LayoutInflater.from(context)
                .inflate(R.layout.view_field_exposed_select, null, false);
        layout.setHint(label);

        MaterialAutoCompleteTextView input = layout.findViewById(R.id.mp_select_input);
        // See outlinedText: each inflated field gets unique IDs instead of the
        // template's shared ones.
        layout.setId(android.view.View.generateViewId());
        if (input == null) return layout;
        input.setId(android.view.View.generateViewId());
        bindExposedSelect(layout, input, entries, selectedIndex, onSelected);
        return layout;
    }

    /**
     * Binds select-only dropdown entries to an existing Material dropdown.
     * Use a non-filtering adapter to keep all options visible.
     */
    public static void bindExposedSelect(@NonNull TextInputLayout layout,
                                         @NonNull MaterialAutoCompleteTextView input,
                                         @NonNull CharSequence[] entries,
                                         int selectedIndex,
                                         @Nullable ValueListener<Integer> onSelected) {
        input.setInputType(InputType.TYPE_NULL);
        input.setKeyListener(null);
        input.setThreshold(0);
        AppFont.applyTo(input);
        input.setAdapter(new AllOptionsAdapter(layout.getContext(), entries));

        int safeIndex = selectedIndex >= 0 && selectedIndex < entries.length ? selectedIndex : 0;
        input.setText(entries.length > 0 ? entries[safeIndex] : "", false);
        View.OnClickListener openDropdown = v -> {
            if (input.isEnabled() && entries.length > 0) input.showDropDown();
        };
        input.setOnClickListener(openDropdown);
        layout.setEndIconOnClickListener(openDropdown);
        if (onSelected != null) {
            input.setOnItemClickListener((parent, view, position, id) -> onSelected.onChanged(position));
        } else {
            input.setOnItemClickListener(null);
        }
    }

    /** Views of one exposed dropdown, resolved from the include tag. */
    public static final class ActionSelect {
        @NonNull public final FrameLayout root;
        @NonNull public final TextInputLayout layout;
        @NonNull public final MaterialAutoCompleteTextView input;
        @NonNull public final MaterialButton actionButton;
        @NonNull public final LinearLayout actionRow;

        ActionSelect(@NonNull FrameLayout root,
                     @NonNull TextInputLayout layout,
                     @NonNull MaterialAutoCompleteTextView input,
                     @NonNull MaterialButton actionButton,
                     @NonNull LinearLayout actionRow) {
            this.root = root;
            this.layout = layout;
            this.input = input;
            this.actionButton = actionButton;
            this.actionRow = actionRow;
        }
    }

    /**
     * Attaches an exposed dropdown that carries one trailing text action
     * inside the box, from an {@code view_field_exposed_select_action}
     * include tag. The overlay is transparent by design: the field border
     * must stay continuously visible behind the action row. Callers set
     * their own adapters; the input stays select-only.
     */
    @NonNull
    public static ActionSelect attachActionSelect(@NonNull View includeTag,
                                                  @Nullable CharSequence label,
                                                  @NonNull CharSequence actionText) {
        ActionSelect select = attachSelect(includeTag, label);
        MaterialButton button = select.actionButton;
        LinearLayout actionRow = select.actionRow;
        // attachSelect hides the row for the plain variant. Restore it:
        // this variant always shows divider + button beside the dropdown.
        actionRow.setVisibility(View.VISIBLE);

        button.setText(actionText);
        AppFont.applyTo(button);
        // Fixed width keeps the divider and end icon aligned across rows;
        // long localized labels truncate, and long-press shows the full text.
        button.setMaxWidth(select.root.getResources().getDimensionPixelSize(
                R.dimen.action_select_button_width));
        TooltipCompat.setTooltipText(button, actionText);
        return select;
    }

    /**
     * Attaches a plain exposed dropdown without an embedded action, from
     * the same {@code view_field_exposed_select_action} include tag. The
     * divider and the button stay hidden, so the field reads as a plain
     * dropdown with a continuous border. Callers set their own adapters;
     * the input stays select-only.
     */
    @NonNull
    public static ActionSelect attachSelect(@NonNull View includeTag,
                                            @Nullable CharSequence label) {
        FrameLayout root = (FrameLayout) includeTag;
        TextInputLayout layout = root.findViewById(R.id.mp_action_select_layout);
        MaterialAutoCompleteTextView input = root.findViewById(R.id.mp_action_select_input);
        MaterialButton button = root.findViewById(R.id.mp_action_select_button);
        LinearLayout actionRow = root.findViewById(R.id.mp_action_select_action_row);

        layout.setHint(label);
        // See outlinedText: each inflated field gets unique IDs instead of
        // the template's shared ones.
        layout.setId(View.generateViewId());
        input.setId(View.generateViewId());
        button.setId(View.generateViewId());
        // No action: hide the divider and the button. The hidden row also
        // means the value text needs no extra end padding.
        actionRow.setVisibility(View.GONE);
        AppFont.applyTo(input);
        ActionSelect select = new ActionSelect(root, layout, input, button, actionRow);
        // The IDs above are unique per inflated field, so a later lookup by
        // template ID would find nothing. Keep the resolved field on the root.
        root.setTag(R.id.mp_action_select_root, select);
        return select;
    }

    /**
     * Resolves an already attached action-select include tag without
     * touching its state. Use on re-entry paths that only read or write
     * the value text; a second {@code attachSelect} call would re-run the
     * one-time setup (unique IDs, hint, listeners' target input).
     */
    @NonNull
    public static ActionSelect resolveSelect(@NonNull View includeTag) {
        FrameLayout root = (FrameLayout) includeTag;
        Object attached = root.getTag(R.id.mp_action_select_root);
        if (attached instanceof ActionSelect) return (ActionSelect) attached;
        TextInputLayout layout = root.findViewById(R.id.mp_action_select_layout);
        MaterialAutoCompleteTextView input = root.findViewById(R.id.mp_action_select_input);
        MaterialButton button = root.findViewById(R.id.mp_action_select_button);
        LinearLayout actionRow = root.findViewById(R.id.mp_action_select_action_row);
        return new ActionSelect(root, layout, input, button, actionRow);
    }

    /** Views of one standard settings row, resolved from the include tag. */
    public static final class SettingsRow {
        /** Root view of the inflated row template. */
        @NonNull public final View root;
        /** Icon column. Callers set the drawable; the XML keeps the theme tint. */
        @NonNull public final ImageView iconView;
        /** Row title. Text and font are already applied. */
        @NonNull public final TextView title;
        /**
         * Inline-variant body container ({@code mp_row_body}) for an
         * attached explanation view. Null for the stacked variant.
         */
        @Nullable public final FrameLayout bodyContainer;
        /**
         * Stacked-variant content line ({@code mp_row_bottom}) for wide
         * controls such as select fields. Null for the inline variant.
         */
        @Nullable public final FrameLayout bottomContainer;
        /** Trailing control group. Empty until migration code fills it. */
        @NonNull public final LinearLayout tailGroup;

        SettingsRow(@NonNull View root,
                    @NonNull ImageView iconView,
                    @NonNull TextView title,
                    @Nullable FrameLayout bodyContainer,
                    @Nullable FrameLayout bottomContainer,
                    @NonNull LinearLayout tailGroup) {
            this.root = root;
            this.iconView = iconView;
            this.title = title;
            this.bodyContainer = bodyContainer;
            this.bottomContainer = bottomContainer;
            this.tailGroup = tailGroup;
        }
    }

    /**
     * Attaches a standard settings row from a {@code view_settings_row}
     * or {@code view_settings_row_stacked} include tag. Sets the title,
     * uniquifies the template ids (see {@link #outlinedText}), and keeps
     * the holder on the root tag. Add tail controls to
     * {@link SettingsRow#tailGroup} in the order documented in
     * {@code docs/UI_STANDARD.md} §5. Exactly one of
     * {@link SettingsRow#bodyContainer} and
     * {@link SettingsRow#bottomContainer} is non-null: the variant decides.
     */
    @NonNull
    public static SettingsRow attachSettingsRow(@NonNull View includeTag,
                                                @Nullable CharSequence title) {
        View root = includeTag;
        ImageView icon = root.findViewById(R.id.mp_row_icon);
        TextView titleView = root.findViewById(R.id.mp_row_title);
        FrameLayout body = root.findViewById(R.id.mp_row_body);
        FrameLayout bottom = root.findViewById(R.id.mp_row_bottom);
        LinearLayout tail = root.findViewById(R.id.mp_row_tail);

        // See outlinedText: each inflated row gets unique IDs instead of
        // the template's shared ones.
        root.setId(View.generateViewId());
        icon.setId(View.generateViewId());
        titleView.setId(View.generateViewId());
        if (body != null) body.setId(View.generateViewId());
        if (bottom != null) bottom.setId(View.generateViewId());
        tail.setId(View.generateViewId());

        titleView.setText(title);
        AppFont.applyTo(titleView);

        SettingsRow row = new SettingsRow(root, icon, titleView, body, bottom, tail);
        // The IDs above are unique per inflated row, so a later lookup by
        // template ID would find nothing. Keep the resolved row on the root.
        root.setTag(R.id.mp_settings_row_holder, row);
        return row;
    }

    /** Views of one collapsible settings section, resolved from the include tag. */
    public static final class SettingsSection {
        /** Root view of the inflated section template (the card). */
        @NonNull public final View root;
        /** Header row. Replaces the internal toggle listener when set. */
        @NonNull public final View headerView;
        /** Section title on the header row. Text and font are already applied. */
        @NonNull public final TextView titleView;
        /** Header chevron. Expanded points down; collapsed points toward content end. */
        @NonNull public final ImageView chevronView;
        /** Optional divider between header and content. */
        @Nullable final View dividerView;
        /** Content group below the header. Holds the section rows. */
        @NonNull public final LinearLayout contentGroup;

        SettingsSection(@NonNull View root,
                        @NonNull View headerView,
                        @NonNull TextView titleView,
                        @NonNull ImageView chevronView,
                        @Nullable View dividerView,
                        @NonNull LinearLayout contentGroup) {
            this.root = root;
            this.headerView = headerView;
            this.titleView = titleView;
            this.chevronView = chevronView;
            this.dividerView = dividerView;
            this.contentGroup = contentGroup;
        }

        /** Expands or collapses the section content and rotates the chevron. */
        public void setExpanded(boolean expanded) {
            contentGroup.setVisibility(expanded ? View.VISIBLE : View.GONE);
            if (dividerView != null) {
                dividerView.setVisibility(expanded ? View.VISIBLE : View.GONE);
            }
            // In LTR '>' rotates +90f to point down. In RTL auto-mirrored '<'
            // rotates -90f so it also points down instead of up.
            boolean isRtl = chevronView.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL
                    || (chevronView.getResources().getConfiguration().getLayoutDirection()
                            == View.LAYOUT_DIRECTION_RTL);
            chevronView.setRotation(expanded ? (isRtl ? -90f : 90f) : 0f);
        }

        /** True when the section content is visible. */
        public boolean isExpanded() {
            return contentGroup.getVisibility() == View.VISIBLE;
        }
    }

    /**
     * Attaches a collapsible settings section from a
     * {@code view_settings_section} include tag. Sets the title,
     * uniquifies the template ids (see {@link #outlinedText}), wires the
     * header row to toggle the content group, and keeps the holder on the
     * root tag. The section starts expanded, matching the packs section.
     */
    @NonNull
    public static SettingsSection attachSection(@NonNull View includeTag,
                                                @Nullable CharSequence title) {
        View root = includeTag;
        View header = root.findViewById(R.id.mp_section_header);
        TextView titleView = root.findViewById(R.id.mp_section_title);
        ImageView chevron = root.findViewById(R.id.mp_section_chevron);
        View divider = root.findViewById(R.id.mp_section_divider);
        LinearLayout content = root.findViewById(R.id.mp_section_content);

        // See outlinedText: each inflated section gets unique IDs instead of
        // the template's shared ones.
        root.setId(View.generateViewId());
        header.setId(View.generateViewId());
        titleView.setId(View.generateViewId());
        chevron.setId(View.generateViewId());
        if (divider != null) divider.setId(View.generateViewId());
        content.setId(View.generateViewId());

        titleView.setText(title);
        AppFont.applyTo(titleView);

        SettingsSection section = new SettingsSection(root, header, titleView, chevron, divider, content);
        header.setOnClickListener(v -> section.setExpanded(!section.isExpanded()));
        // The IDs above are unique per inflated section, so a later lookup
        // by template ID would find nothing. Keep the holder on the root.
        root.setTag(R.id.mp_settings_section_holder, section);
        return section;
    }

    /** Views of one single-line select row, resolved from the include tag. */
    public static final class SettingsSelectRow {
        /** Root view of the inflated row template. */
        @NonNull public final View root;
        /** Icon column. Callers set the drawable; the XML keeps the theme tint. */
        @NonNull public final ImageView iconView;
        /** Row title. Text and font are already applied. */
        @NonNull public final TextView title;
        /** Current value text before the chevron. Callers set the text. */
        @NonNull public final TextView valueView;

        SettingsSelectRow(@NonNull View root,
                          @NonNull ImageView iconView,
                          @NonNull TextView title,
                          @NonNull TextView valueView) {
            this.root = root;
            this.iconView = iconView;
            this.title = title;
            this.valueView = valueView;
        }
    }

    /**
     * Attaches a single-line select row from a {@code view_settings_row_select}
     * include tag. Sets the title, uniquifies the template ids (see
     * {@link #outlinedText}), and keeps the holder on the root tag. Callers
     * set the icon drawable, the value text, and the row click action.
     */
    @NonNull
    public static SettingsSelectRow attachSelectRow(@NonNull View includeTag,
                                                    @Nullable CharSequence title) {
        View root = includeTag;
        ImageView icon = root.findViewById(R.id.mp_row_icon);
        TextView titleView = root.findViewById(R.id.mp_row_title);
        TextView valueView = root.findViewById(R.id.mp_row_select_value);

        // See outlinedText: each inflated row gets unique IDs instead of
        // the template's shared ones.
        root.setId(View.generateViewId());
        icon.setId(View.generateViewId());
        titleView.setId(View.generateViewId());
        valueView.setId(View.generateViewId());

        titleView.setText(title);
        AppFont.applyTo(titleView);
        AppFont.applyTo(valueView);

        SettingsSelectRow row = new SettingsSelectRow(root, icon, titleView, valueView);
        // The IDs above are unique per inflated row, so a later lookup by
        // template ID would find nothing. Keep the holder on the root.
        root.setTag(R.id.mp_settings_select_row_holder, row);
        return row;
    }

    private static <T extends CompoundButton> T initToggle(Context context, T control,
                                                            @Nullable CharSequence label,
                                                            boolean checked,
                                                            @Nullable ValueListener<Boolean> onChanged) {
        control.setText(label);
        control.setChecked(checked);
        control.setMinimumHeight(UiButtons.dp(context, 48));
        AppFont.applyTo(control);
        if (onChanged != null) {
            control.setOnCheckedChangeListener((button, isChecked) -> onChanged.onChanged(isChecked));
        }
        return control;
    }

    @NonNull
    public static MaterialCheckBox checkBox(@NonNull Context context,
                                            @Nullable CharSequence label,
                                            boolean checked,
                                            @Nullable ValueListener<Boolean> onChanged) {
        MaterialCheckBox box = initToggle(context, new MaterialCheckBox(context), label, checked, onChanged);
        // Upstream: explicit Material3 on-surface text color for checkbox rows.
        box.setTextColor(com.google.android.material.color.MaterialColors.getColor(box,
                com.google.android.material.R.attr.colorOnSurface));
        return box;
    }

    @NonNull
    public static MaterialSwitch switchControl(@NonNull Context context,
                                               @Nullable CharSequence label,
                                               boolean checked,
                                               @Nullable ValueListener<Boolean> onChanged) {
        return initToggle(context, new MaterialSwitch(context), label, checked, onChanged);
    }

    /** Integer step slider; callers round the float in the callback. */
    @NonNull
    public static Slider integerSlider(@NonNull Context context,
                                       int from,
                                       int to,
                                       int value,
                                       @NonNull ValueListener<Integer> onChanged) {
        Slider slider = new Slider(context, null, com.google.android.material.R.attr.sliderStyle);
        slider.setValueFrom(from);
        slider.setValueTo(Math.max(from + 1, to));
        slider.setStepSize(1f);
        slider.setValue(Math.min(Math.max(value, from), slider.getValueTo()));
        slider.setLabelFormatter(v -> String.valueOf(Math.round(v)));
        slider.addOnChangeListener((rangeSlider, v, fromUser) -> {
            if (fromUser) onChanged.onChanged(Math.round(v));
        });
        return slider;
    }

    public static void setError(@NonNull TextInputLayout field, @Nullable CharSequence message) {
        field.setError(message);
    }

    /** Maximum length for long regex and replacement fields. */
    public static final int LONG_TEXT_LIMIT = 100000;

    /**
     * Replaces the implicit single-line length limit with a long limit.
     * Call this method after you set the input type and the single-line state.
     * Android limits a single-line field to 5000 characters by default.
     * The limit truncates long patterns and replacements without a warning.
     */
    public static void allowLongText(@NonNull TextInputLayout field) {
        EditText input = field.getEditText();
        if (input != null) allowLongText(input);
    }

    /** Replaces the implicit single-line length limit with a long limit. */
    public static void allowLongText(@NonNull EditText input) {
        List<InputFilter> filters = new ArrayList<>();
        InputFilter[] existing = input.getFilters();
        if (existing != null) {
            for (InputFilter filter : existing) {
                if (!(filter instanceof InputFilter.LengthFilter)) filters.add(filter);
            }
        }
        filters.add(new InputFilter.LengthFilter(LONG_TEXT_LIMIT));
        input.setFilters(filters.toArray(new InputFilter[0]));
    }

    /** Keeps every option visible regardless of the currently selected text. */
    private static final class AllOptionsAdapter extends ArrayAdapter<CharSequence> {
        private final CharSequence[] values;

        AllOptionsAdapter(@NonNull Context context, @NonNull CharSequence[] values) {
            super(context, R.layout.dropdownitem, values);
            this.values = values;
        }

        @NonNull
        @Override
        public Filter getFilter() {
            return new Filter() {
                @Override
                protected FilterResults performFiltering(CharSequence constraint) {
                    FilterResults results = new FilterResults();
                    CharSequence[] copy = Arrays.copyOf(values, values.length);
                    results.values = copy;
                    results.count = copy.length;
                    return results;
                }

                @Override
                protected void publishResults(CharSequence constraint, FilterResults results) {
                    // The entries never change: filtering only asks to display them all.
                    // ArrayAdapter's array constructor uses a fixed-size backing list.
                    notifyDataSetChanged();
                }
            };
        }
    }
}

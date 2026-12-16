package io.github.abdurazaaqmohammed.ui.common.components;

import android.content.Context;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Filter;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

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

        input.setInputType(InputType.TYPE_NULL);
        input.setKeyListener(null);
        input.setThreshold(0);
        AppFont.applyTo(input);
        input.setAdapter(new AllOptionsAdapter(context, entries));

        int safeIndex = selectedIndex >= 0 && selectedIndex < entries.length ? selectedIndex : 0;
        if (entries.length > 0) {
            input.setText(entries[safeIndex], false);
        }
        input.setOnClickListener(v -> input.showDropDown());
        layout.setEndIconOnClickListener(v -> input.showDropDown());
        if (onSelected != null) {
            input.setOnItemClickListener((parent, view, position, id) -> onSelected.onChanged(position));
        }
        return layout;
    }

    @NonNull
    public static MaterialCheckBox checkBox(@NonNull Context context,
                                            @Nullable CharSequence label,
                                            boolean checked,
                                            @Nullable ValueListener<Boolean> onChanged) {
        MaterialCheckBox box = new MaterialCheckBox(context);
        box.setText(label);
        box.setChecked(checked);
        box.setMinimumHeight(UiButtons.dp(context, 48));
        AppFont.applyTo(box);
        if (onChanged != null) {
            box.setOnCheckedChangeListener((button, isChecked) -> onChanged.onChanged(isChecked));
        }
        return box;
    }

    @NonNull
    public static MaterialSwitch switchControl(@NonNull Context context,
                                               @Nullable CharSequence label,
                                               boolean checked,
                                               @Nullable ValueListener<Boolean> onChanged) {
        MaterialSwitch control = new MaterialSwitch(context);
        control.setText(label);
        control.setChecked(checked);
        control.setMinimumHeight(UiButtons.dp(context, 48));
        AppFont.applyTo(control);
        if (onChanged != null) {
            control.setOnCheckedChangeListener((button, isChecked) -> onChanged.onChanged(isChecked));
        }
        return control;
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

package io.github.abdurazaaqmohammed.ui.reader.library;

import android.app.Activity;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryShelfFilter;
import io.github.abdurazaaqmohammed.ui.common.components.ListPageScaffold;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

/** Search input, shelf filter chips and format selector in the library page header. */
final class LibraryHeader {

    interface Listener {
        void onQueryChanged(String query);

        void onShelfChanged(LibraryShelfFilter shelfFilter);

        void onFormatChanged(ReaderFormat formatFilter);
    }

    private final TextInputLayout searchField;

    LibraryHeader(Activity activity, ListPageScaffold scaffold,
                  LibraryShelfFilter shelfFilter, ReaderFormat formatFilter,
                  Listener listener) {
        LinearLayout header = scaffold.header();
        searchField = MpFields.outlinedText(activity, activity.getString(R.string.library_search_hint), "", false);
        if (searchField.getEditText() != null) {
            searchField.getEditText().setSingleLine(true);
            searchField.getEditText().addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    listener.onQueryChanged(s == null ? "" : s.toString());
                }
                @Override public void afterTextChanged(Editable s) { }
            });
        }
        header.addView(searchField, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ChipGroup shelfChips = new ChipGroup(activity);
        shelfChips.setSingleSelection(true);
        shelfChips.setSelectionRequired(true);
        LibraryShelfFilter[] filters = LibraryShelfFilter.values();
        int[] labels = {R.string.library_shelf_all, R.string.library_shelf_favorites,
                R.string.library_shelf_to_read, R.string.library_shelf_read};
        int checkedId = View.NO_ID;
        for (int i = 0; i < filters.length; i++) {
            Chip chip = new Chip(activity);
            chip.setId(View.generateViewId());
            chip.setText(labels[i]);
            chip.setCheckable(true);
            chip.setMinimumHeight(UiButtons.dp(activity, 48));
            AppFont.applyTo(chip);
            shelfChips.addView(chip);
            if (filters[i] == shelfFilter) checkedId = chip.getId();
        }
        if (checkedId != View.NO_ID) shelfChips.check(checkedId);
        shelfChips.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int index = group.indexOfChild(group.findViewById(checkedIds.get(0)));
            if (index >= 0 && index < filters.length) {
                listener.onShelfChanged(filters[index]);
            }
        });
        LinearLayout.LayoutParams chipsParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chipsParams.topMargin = UiButtons.dp(activity, 8);
        header.addView(shelfChips, chipsParams);

        ReaderFormat[] formats = ReaderFormat.values();
        String[] formatEntries = new String[formats.length + 1];
        formatEntries[0] = activity.getString(R.string.library_all_formats);
        for (int i = 0; i < formats.length; i++) formatEntries[i + 1] = formats[i].name();
        TextInputLayout formatSelect = MpFields.exposedSelect(activity,
                activity.getString(R.string.library_format_label),
                formatEntries, formatFilter == null ? 0 : formatFilter.ordinal() + 1, index -> {
                    listener.onFormatChanged(index <= 0 ? null : formats[index - 1]);
                });
        LinearLayout.LayoutParams selectParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        selectParams.topMargin = UiButtons.dp(activity, 8);
        header.addView(formatSelect, selectParams);
        header.setVisibility(View.VISIBLE);
    }

    TextInputLayout searchField() {
        return searchField;
    }
}

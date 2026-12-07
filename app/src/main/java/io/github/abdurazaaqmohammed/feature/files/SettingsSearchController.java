package io.github.abdurazaaqmohammed.feature.files;

import android.text.InputType;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * Filters {@code settings_sections_content} live by query while preserving
 * conditionally-hidden sub-panels (e.g. root/Shizuku groups) on reset.
 */
public final class SettingsSearchController {

    private static final String TAG_SECTION = "settings_section";
    private static final String TAG_SECTION_HEADER = "section_header";
    private static final String TAG_CARD_HEADER = "card_header";
    private static final String TAG_CARD_ATOMIC = "card_atomic";
    private static final String TAG_SETTING_ITEM = "setting_item";

    private final ViewGroup sectionsContainer;
    @Nullable private final View emptyView;
    @Nullable private final TextView countView;
    @Nullable private final NestedScrollView scrollView;
    private final Set<View> hiddenBySearch = new LinkedHashSet<>();
    private String lastQuery = "";

    public SettingsSearchController(ViewGroup sectionsContainer,
                                    @Nullable View emptyView,
                                    @Nullable TextView countView,
                                    @Nullable NestedScrollView scrollView) {
        this.sectionsContainer = sectionsContainer;
        this.emptyView = emptyView;
        this.countView = countView;
        this.scrollView = scrollView;
    }

    public void filter(@Nullable String rawQuery) {
        restoreHidden();
        String trimmed = rawQuery == null ? "" : rawQuery.trim();
        lastQuery = trimmed;
        if (trimmed.isEmpty()) {
            updateEmptyAndCount(0, false);
            return;
        }

        int matchedItems = 0;
        for (int i = 0; i < sectionsContainer.getChildCount(); i++) {
            View section = sectionsContainer.getChildAt(i);
            if (!TAG_SECTION.equals(section.getTag()) || !(section instanceof ViewGroup sectionGroup)) {
                continue;
            }
            if (sectionGroup.getVisibility() == View.GONE) continue;

            String sectionTitle = findTaggedText(sectionGroup, TAG_SECTION_HEADER);
            boolean sectionMatches = SettingsSearchHelper.matches(sectionTitle, trimmed);
            int visibleChildren = 0;

            for (int j = 0; j < sectionGroup.getChildCount(); j++) {
                View child = sectionGroup.getChildAt(j);
                if (TAG_SECTION_HEADER.equals(child.getTag())) continue;
                if (child.getVisibility() == View.GONE) continue;
                if (child.getId() == R.id.settingsRoot && child instanceof ViewGroup host
                        && host.getChildCount() == 0) {
                    continue;
                }

                int matchesInCard = filterCardOrButton(child, sectionTitle, sectionMatches, trimmed);
                if (matchesInCard > 0) {
                    visibleChildren++;
                    matchedItems += matchesInCard;
                } else {
                    hideView(child);
                }
            }

            if (visibleChildren == 0) {
                hideView(sectionGroup);
            }
        }

        updateEmptyAndCount(matchedItems, true);
        if (scrollView != null) {
            scrollView.scrollTo(0, 0);
        }
    }

    public void reapply() {
        if (!lastQuery.isEmpty()) {
            filter(lastQuery);
        }
    }

    private int filterCardOrButton(View card, String sectionTitle, boolean sectionMatches, String query) {
        if (TAG_CARD_ATOMIC.equals(card.getTag()) || !(card instanceof ViewGroup)) {
            StringBuilder sb = new StringBuilder(sectionTitle).append(' ');
            collectVisibleText(card, sb);
            return (sectionMatches || SettingsSearchHelper.matches(sb.toString(), query)) ? 1 : 0;
        }

        String cardTitle = findTaggedText(card, TAG_CARD_HEADER);
        boolean cardHeaderMatches = sectionMatches
                || SettingsSearchHelper.matches(sectionTitle + " " + cardTitle, query);
        List<View> items = new ArrayList<>();
        collectTaggedViews(card, TAG_SETTING_ITEM, items);

        if (items.isEmpty()) {
            StringBuilder sb = new StringBuilder(sectionTitle).append(' ');
            collectVisibleText(card, sb);
            return (sectionMatches || SettingsSearchHelper.matches(sb.toString(), query)) ? 1 : 0;
        }

        int matchedRows = 0;
        for (View item : items) {
            if (item.getVisibility() == View.GONE) continue;
            if (cardHeaderMatches) {
                matchedRows++;
                continue;
            }
            StringBuilder sb = new StringBuilder(sectionTitle).append(' ').append(cardTitle).append(' ');
            collectVisibleText(item, sb);
            if (SettingsSearchHelper.matches(sb.toString(), query)) {
                matchedRows++;
            } else {
                hideView(item);
            }
        }
        return matchedRows;
    }

    private void hideView(View v) {
        if (v.getVisibility() != View.GONE) {
            hiddenBySearch.add(v);
            v.setVisibility(View.GONE);
        }
    }

    private void restoreHidden() {
        for (View v : hiddenBySearch) {
            v.setVisibility(View.VISIBLE);
        }
        hiddenBySearch.clear();
    }

    private void updateEmptyAndCount(int count, boolean activeQuery) {
        if (emptyView != null) {
            emptyView.setVisibility(activeQuery && count == 0 ? View.VISIBLE : View.GONE);
        }
        if (countView != null) {
            if (activeQuery && count > 0) {
                countView.setText(String.valueOf(count));
                countView.setVisibility(View.VISIBLE);
            } else {
                countView.setVisibility(View.GONE);
            }
        }
    }

    private static String findTaggedText(View root, String tag) {
        List<View> found = new ArrayList<>();
        collectTaggedViews(root, tag, found);
        if (found.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (View v : found) {
            collectVisibleText(v, sb);
        }
        return sb.toString();
    }

    private static void collectTaggedViews(View v, String tag, List<View> out) {
        if (tag.equals(v.getTag())) {
            out.add(v);
            return;
        }
        if (v instanceof ViewGroup vg) {
            for (int i = 0; i < vg.getChildCount(); i++) {
                collectTaggedViews(vg.getChildAt(i), tag, out);
            }
        }
    }

    private static void collectVisibleText(View v, StringBuilder sb) {
        if (v == null || v.getVisibility() == View.GONE || v.getId() == R.id.fileSizePreview) return;
        if (v instanceof TextInputLayout til) {
            CharSequence hint = til.getHint();
            if (!TextUtils.isEmpty(hint)) {
                sb.append(' ').append(hint);
            }
            CharSequence helper = til.getHelperText();
            if (!TextUtils.isEmpty(helper)) {
                sb.append(' ').append(helper);
            }
            EditText edit = til.getEditText();
            if (edit != null) {
                int variation = edit.getInputType() & InputType.TYPE_MASK_VARIATION;
                boolean isPassword = variation == InputType.TYPE_TEXT_VARIATION_PASSWORD
                        || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                        || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD;
                if (!isPassword && !TextUtils.isEmpty(edit.getText())) {
                    sb.append(' ').append(edit.getText());
                }
                if (!TextUtils.isEmpty(edit.getHint())) {
                    sb.append(' ').append(edit.getHint());
                }
            }
            // Skip Material's internal end/start icons ("Show dropdown menu", etc.).
            return;
        }
        if (v instanceof TextView tv) {
            CharSequence text = tv.getText();
            if (!TextUtils.isEmpty(text)) {
                sb.append(' ').append(text);
            } else if (v instanceof MaterialButton) {
                CharSequence cd = v.getContentDescription();
                if (!TextUtils.isEmpty(cd)) {
                    sb.append(' ').append(cd);
                }
            }
            CharSequence hint = tv.getHint();
            if (!TextUtils.isEmpty(hint)) {
                sb.append(' ').append(hint);
            }
        }
        if (v instanceof ViewGroup vg) {
            for (int i = 0; i < vg.getChildCount(); i++) {
                collectVisibleText(vg.getChildAt(i), sb);
            }
        }
    }
}

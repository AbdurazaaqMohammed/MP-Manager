package io.github.abdurazaaqmohammed.ui.files;

import io.github.abdurazaaqmohammed.feature.files.SettingsSearchHelper;
import android.text.InputType;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.components.MpInfoExpand;

/**
 * Live-filter for the settings pages, shared by the tabbed and unified layouts.
 *
 * <p>Sections are the settings pages themselves: each section's content root
 * holds the page's cards as direct children. Filtering walks the page tree and
 * hides non-matching setting rows (switches, dropdowns, buttons, sliders and
 * the label/summary lines that belong to them) while preserving each view's
 * original visibility, so views the controller hid for other reasons (root /
 * Shizuku groups, the custom-package field, ...) stay hidden on reset and on
 * re-filter. Nothing is detached or rebound, so every toggle, text field and
 * listener keeps its state while a query is active.
 *
 * <p>Sections register lazily as their page is inflated (tab mode inflates
 * pages on demand); callers that need matches across every tab attach all
 * pages before filtering.
 */
public final class SettingsSearchController {

    public interface Listener {
        /**
         * @param query          trimmed active query (empty when inactive)
         * @param totalMatches   matched settings across all sections
         * @param matchesByIndex match count per section index (page/tab index)
         */
        void onFilterApplied(@NonNull String query, int totalMatches, @NonNull int[] matchesByIndex);
    }

    /** One settings page: its cards plus, in unified mode, the wrapper to hide. */
    public static final class Section {
        public final int index;
        public final String title;
        public final ViewGroup contentRoot;
        @Nullable public final View hideRoot;

        public Section(int index, @NonNull String title, @NonNull ViewGroup contentRoot,
                       @Nullable View hideRoot) {
            this.index = index;
            this.title = title;
            this.contentRoot = contentRoot;
            this.hideRoot = hideRoot;
        }
    }

    private final List<Section> sections = new ArrayList<>();
    private final Map<View, Integer> hiddenBySearch = new LinkedHashMap<>();
    private final List<MpFields.SettingsSection> expandedBySearch = new ArrayList<>();
    private final ViewGroup.OnHierarchyChangeListener hierarchyListener =
            new ViewGroup.OnHierarchyChangeListener() {
                @Override
                public void onChildViewAdded(View parent, View child) {
                    watchHierarchy(child);
                    reapply();
                }

                @Override
                public void onChildViewRemoved(View parent, View child) {
                    reapply();
                }
            };
    @Nullable private Listener listener;
    private String lastQuery = "";
    private boolean applying;

    public void setListener(@Nullable Listener listener) {
        this.listener = listener;
    }

    /** Registers (or replaces) the section for {@code section.index}. */
    public void addSection(@NonNull Section section) {
        sections.removeIf(s -> s.index == section.index);
        sections.add(section);
    }

    public boolean isActive() {
        return !lastQuery.isEmpty();
    }

    @NonNull
    public String getQuery() {
        return lastQuery;
    }

    /**
     * Watches a page tree for hierarchy changes (dynamically rendered rows,
     * the appended Plugins card, ...) and re-applies the active query so new
     * views are filtered like the ones that were already there.
     */
    public void watchHierarchy(@Nullable View root) {
        if (root instanceof ViewGroup group) {
            group.setOnHierarchyChangeListener(hierarchyListener);
            for (int i = 0; i < group.getChildCount(); i++) {
                watchHierarchy(group.getChildAt(i));
            }
        }
    }

    public void filter(@Nullable String rawQuery) {
        String query = rawQuery == null ? "" : rawQuery.trim();
        lastQuery = query;
        if (applying) return;
        applying = true;
        try {
            restoreHidden();
            int[] counts = countsArray();
            int total = 0;
            if (!query.isEmpty()) {
                List<Section> ordered = new ArrayList<>(sections);
                ordered.sort(Comparator.comparingInt(s -> s.index));
                for (Section section : ordered) {
                    int count = filterSection(section, query);
                    if (section.index < counts.length) counts[section.index] = count;
                    total += count;
                    if (section.hideRoot != null && count == 0) {
                        hideView(section.hideRoot);
                    }
                }
            }
            if (listener != null) listener.onFilterApplied(query, total, counts);
        } finally {
            applying = false;
        }
    }

    /** Re-runs the last query against the current tree (after dynamic changes). */
    public void reapply() {
        if (isActive() && !applying) filter(lastQuery);
    }

    /** Restores every view this search hid to its original visibility. */
    public void restoreAll() {
        restoreHidden();
        lastQuery = "";
    }

    private int[] countsArray() {
        int size = 0;
        for (Section s : sections) size = Math.max(size, s.index + 1);
        return new int[size];
    }

    private int filterSection(Section section, String query) {
        ViewGroup root = section.contentRoot;
        if (root.getVisibility() == View.GONE) return 0;
        int matches = 0;
        for (int i = 0; i < root.getChildCount(); i++) {
            View child = root.getChildAt(i);
            if (child.getVisibility() == View.GONE) continue;
            if (child instanceof MaterialCardView card) {
                matches += filterCard(card, section.title, query);
            } else if (child instanceof ViewGroup group && countInteractives(group) > 0) {
                matches += processContainer(group, section.title, query, false);
            } else {
                StringBuilder sb = new StringBuilder(section.title).append(' ');
                collectVisibleText(child, sb);
                if (SettingsSearchHelper.matches(sb.toString(), query)) {
                    matches++;
                } else {
                    hideView(child);
                }
            }
        }
        return matches;
    }

    private int filterCard(MaterialCardView card, String sectionTitle, String query) {
        Object tag = card.getTag(R.id.mp_settings_section_holder);
        if (tag instanceof MpFields.SettingsSection section) {
            String context = sectionTitle + " " + section.titleView.getText();
            if (!section.isExpanded()) {
                section.setExpanded(true);
                if (!expandedBySearch.contains(section)) expandedBySearch.add(section);
            }
            int matches = processContainer(section.contentGroup, context, query, true);
            if (matches == 0) hideView(card);
            return matches;
        }
        View content = card.getChildCount() > 0 ? card.getChildAt(0) : null;
        String context = sectionTitle + " " + firstVisibleText(card);
        if (!(content instanceof ViewGroup group) || countInteractives(group) == 0) {
            StringBuilder sb = new StringBuilder(context).append(' ');
            collectVisibleText(card, sb);
            boolean matched = SettingsSearchHelper.matches(sb.toString(), query);
            if (!matched) hideView(card);
            return matched ? 1 : 0;
        }
        int matches = processContainer(group, context, query, true);
        if (matches == 0) hideView(card);
        return matches;
    }

    /**
     * Filters one container's direct rows. A row is an interactive control
     * (or a one-control wrapper row) together with its nearby label/summary
     * lines; multi-control containers recurse so nested groups keep their own
     * headers. Returns how many rows matched. Views already hidden for other
     * reasons are skipped and never counted.
     */
    private int processContainer(ViewGroup container, String context, String query,
                                 boolean cardContent) {
        StringBuilder localContext = new StringBuilder(context);
        int matches = 0;
        View header = null;
        List<View> pendingLabels = new ArrayList<>();
        List<View> lastItemViews = null;
        boolean lastMatched = false;

        for (int i = 0; i < container.getChildCount(); i++) {
            View child = container.getChildAt(i);
            if (child.getVisibility() == View.GONE) continue;

            if (i == 0 && isPlainTextChild(child)) {
                header = child;
                collectVisibleText(child, localContext);
                continue;
            }

            if (isItemPrimary(child)) {
                List<View> views = new ArrayList<>(pendingLabels);
                views.add(child);
                pendingLabels.clear();
                StringBuilder sb = new StringBuilder(localContext).append(' ');
                for (View v : views) collectVisibleText(v, sb);
                boolean matched = SettingsSearchHelper.matches(sb.toString(), query);
                if (matched) {
                    matches++;
                } else {
                    for (View v : views) hideView(v);
                }
                lastItemViews = views;
                lastMatched = matched;
            } else if (child instanceof MaterialCardView nestedCard) {
                int sub = filterCard(nestedCard, localContext.toString(), query);
                matches += sub;
                if (sub == 0) for (View v : pendingLabels) hideView(v);
                pendingLabels.clear();
                lastItemViews = new ArrayList<>();
                lastItemViews.add(nestedCard);
                lastMatched = sub > 0;
            } else if (child instanceof ViewGroup group) {
                int interactives = countInteractives(group);
                if (interactives == 0) {
                    // Divider, empty dynamic container, preview block, spacer:
                    // it belongs to the previous row (or the next one).
                    if (lastItemViews != null) {
                        lastItemViews.add(child);
                        if (!lastMatched) hideView(child);
                    } else {
                        pendingLabels.add(child);
                    }
                } else {
                    int sub = processContainer(group, localContext.toString(), query, false);
                    matches += sub;
                    if (sub == 0) for (View v : pendingLabels) hideView(v);
                    pendingLabels.clear();
                    lastItemViews = new ArrayList<>();
                    lastItemViews.add(child);
                    lastMatched = sub > 0;
                }
            } else if (child instanceof TextView textView) {
                // Small lines under a control are its summary; larger lines
                // above the next control are its label.
                if (lastItemViews != null && isSummaryLine(textView)) {
                    lastItemViews.add(child);
                    if (!lastMatched) hideView(child);
                } else {
                    pendingLabels.add(child);
                }
            } else {
                // Leaf decoration (icon, divider): keep it with the last row.
                if (lastItemViews != null) {
                    lastItemViews.add(child);
                    if (!lastMatched) hideView(child);
                } else {
                    pendingLabels.add(child);
                }
            }
        }

        if (!pendingLabels.isEmpty() && matches == 0) {
            for (View v : pendingLabels) hideView(v);
        }
        if (header != null && matches == 0 && !cardContent) {
            hideView(header);
        }
        return matches;
    }

    private static boolean isPlainTextChild(View child) {
        return child instanceof TextView
                && !(child instanceof Button)
                && !(child instanceof CompoundButton);
    }

    private static boolean isSummaryLine(TextView textView) {
        float threshold = 14f * textView.getResources().getDisplayMetrics().scaledDensity;
        return textView.getTextSize() < threshold;
    }

    /** True when the view itself is one setting row (not a multi-row container). */
    private static boolean isItemPrimary(View v) {
        if (isInteractiveUnit(v)) return true;
        if (v instanceof ViewGroup group) return countInteractives(group) == 1;
        return false;
    }

    private static boolean isInteractiveUnit(View v) {
        if (v instanceof TextInputLayout) return true;
        if (v instanceof RadioGroup) return true;
        if (v instanceof CompoundButton) return true;
        if (v instanceof Button || v instanceof ImageButton) return true;
        if (v instanceof SeekBar || v instanceof Spinner || v instanceof EditText) return true;
        // Clickable rows that wrap no control (e.g. the accent-color row).
        return v.hasOnClickListeners();
    }

    /** Counts setting rows under {@code v}; composite widgets count once. */
    private static int countInteractives(View v) {
        if (v == null || v.getVisibility() == View.GONE) return 0;
        if (isInteractiveUnit(v)) return 1;
        if (v instanceof ViewGroup group) {
            int count = 0;
            for (int i = 0; i < group.getChildCount(); i++) {
                count += countInteractives(group.getChildAt(i));
            }
            return count;
        }
        return 0;
    }

    private void hideView(View v) {
        if (v.getVisibility() != View.GONE && !hiddenBySearch.containsKey(v)) {
            hiddenBySearch.put(v, v.getVisibility());
            v.setVisibility(View.GONE);
        }
    }

    private void restoreHidden() {
        for (Map.Entry<View, Integer> e : hiddenBySearch.entrySet()) {
            e.getKey().setVisibility(e.getValue());
        }
        hiddenBySearch.clear();
        for (MpFields.SettingsSection section : expandedBySearch) {
            section.setExpanded(false);
        }
        expandedBySearch.clear();
    }

    private static String firstVisibleText(View root) {
        if (root == null || root.getVisibility() == View.GONE) return "";
        if (root instanceof TextView tv) {
            CharSequence text = tv.getText();
            return TextUtils.isEmpty(text) ? "" : text.toString();
        }
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                String found = firstVisibleText(group.getChildAt(i));
                if (!found.isEmpty()) return found;
            }
        }
        return "";
    }

    private static void collectVisibleText(View v, StringBuilder sb) {
        if (v == null || v.getVisibility() == View.GONE || v.getId() == R.id.fileSizePreview) return;
        if (v instanceof TextInputLayout til) {
            CharSequence hint = til.getHint();
            if (!TextUtils.isEmpty(hint)) sb.append(' ').append(hint);
            CharSequence helper = til.getHelperText();
            if (!TextUtils.isEmpty(helper)) sb.append(' ').append(helper);
            EditText edit = til.getEditText();
            if (edit != null) {
                int variation = edit.getInputType() & InputType.TYPE_MASK_VARIATION;
                boolean isPassword = variation == InputType.TYPE_TEXT_VARIATION_PASSWORD
                        || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                        || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD;
                if (!isPassword && !TextUtils.isEmpty(edit.getText())) {
                    sb.append(' ').append(edit.getText());
                }
                if (!TextUtils.isEmpty(edit.getHint())) sb.append(' ').append(edit.getHint());
            }
            // Skip Material's internal end/start icon labels ("Show dropdown menu", ...).
            return;
        }
        if (v instanceof MpInfoExpand info) {
            CharSequence infoText = info.bodyView().getText();
            if (!TextUtils.isEmpty(infoText)) sb.append(' ').append(infoText);
        }
        if (v instanceof TextView tv) {
            CharSequence text = tv.getText();
            if (!TextUtils.isEmpty(text)) sb.append(' ').append(text);
        }
        CharSequence description = v.getContentDescription();
        if (!TextUtils.isEmpty(description)) sb.append(' ').append(description);
        if (v instanceof ViewGroup vg) {
            for (int i = 0; i < vg.getChildCount(); i++) {
                collectVisibleText(vg.getChildAt(i), sb);
            }
        }
    }
}

    /*
     * Dex-Editor-Android an Advanced Dex Editor for Android
     * Copyright 2024-26, developer-krushna
     *
     * Redistribution and use in source and binary forms, with or without
     * modification, are permitted provided that the following conditions are
     * met:
     *
     *     * Redistributions of source code must retain the above copyright
     * notice, this list of conditions and the following disclaimer.
     *     * Redistributions in binary form must reproduce the above
     * copyright notice, this list of conditions and the following disclaimer
     * in the documentation and/or other materials provided with the
     * distribution.
     *     * Neither the name of developer-krushna nor the names of its
     * contributors may be used to endorse or promote products derived from
     * this software without specific prior written permission.
     *
     * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS
     * "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
     * LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR
     * A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT
     * OWNER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
     * SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT
     * LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
     * DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY
     * THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
     * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
     * OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
     */

    package io.github.abdurazaaqmohammed.ui.editor.dex.adapter;

    import android.graphics.Color;
    import android.view.LayoutInflater;
    import android.view.View;
    import android.view.ViewGroup;
    import android.widget.TextView;

    import androidx.annotation.NonNull;
    import androidx.recyclerview.widget.RecyclerView;

    import com.google.android.material.color.MaterialColors;

    import java.util.ArrayList;
    import java.util.LinkedHashMap;
    import java.util.LinkedHashSet;
    import java.util.List;
    import java.util.Locale;
    import java.util.Map;
    import java.util.Set;
    import java.util.regex.Pattern;
    import java.util.regex.PatternSyntaxException;

    import io.github.abdurazaaqmohammed.MPManager.R;
    import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
    import io.github.abdurazaaqmohammed.ui.common.util.Haptics;
    import io.github.abdurazaaqmohammed.ui.editor.dex.utils.RegexGuard;

    /*
     * Author - @developer-krushna
     * This class is responsible for listing strings extracted from dex files.
     * It now also supports:
     *  - MT-Manager-style two-column rows: original on the left, the pending
     *    translation on the right (green while unapplied, dash when untranslated)
     *  - a modification counter callback so the toolbar can show "x/y"
     *  - live filtering with a full FilterSpec (query, translated scope,
     *    exclude/match-case/regex/exactly-match)
     *  - multi-select mode (long-press to enter, tap to toggle)
     */
    public class StringAdapter extends RecyclerView.Adapter<StringAdapter.ViewHolder> {

        // Pending translations use the shared diff-added token (green);
        // the literal is only the fallback when a theme omits the attr.
        private static final int FALLBACK_MODIFIED = 0xFF2E7D32; // green
        private static final int MAX_PREVIEW_CHARS = 240;
        private int modifiedColor;
        private int resolvedHintColor;
        private final int COLOR_NORMAL;
        private final int COLOR_HINT;

        /** Filter options shared by translation mode's Filter dialog. */
        public static class FilterSpec {
            public String query = "";
            public int status;      // 0 = all, 1 = translated, 2 = untranslated
            public boolean exclude; // invert the query match
            public boolean matchCase;
            public boolean regex;
            public boolean exact;
            public boolean active;  // whether any filter is currently applied
            public Set<String> whitelist; // optional subset of originals (e.g., format errors)
        }

        private static final int VIEW_TYPE_ITEM = 0;
        private static final int VIEW_TYPE_HEADER = 1;

        private static final class SectionHeader {
            final String title;

            SectionHeader(String title) {
                this.title = title;
            }
        }

        // Full, unfiltered dataset - kept as a reference to the activity's backing list
        private final List<String> allStrings;
        // Subset currently shown (equals allStrings when no filter is active)
        private List<String> displayedStrings;
        // Optional section label per unique string (e.g., XML entry path inside an APK).
        private final Map<String, String> sectionByString = new LinkedHashMap<>();
        // Displayed rows when section headers are enabled; null means displayedStrings directly.
        private List<Object> displayedRows;
        // original string -> pending translation (not yet applied)
        private final Map<String, String> modifiedStrings = new LinkedHashMap<>();
        // original string -> already existing translation loaded from target resource/config
        private final Map<String, String> baselineTranslations = new LinkedHashMap<>();
        private boolean countEmptyAsTranslated = true;

        private final OnStringClickListener listener;
        private OnStringLongClickListener longClickListener;
        private String currentFilter = null;
        private FilterSpec currentSpec = null;
        private PatternSyntaxException lastRegexError = null;
        private boolean untranslatedOnly;
        private OnModifiedCountChangedListener modifiedCountListener;

        // multi-select state
        private boolean selectionMode;
        private final Set<String> selected = new LinkedHashSet<>();
        private int selectionHighlightColor = 0x66323232;
        private OnSelectionChangedListener selectionListener;

        public interface OnStringClickListener {
            void onStringClick(String text);
        }

        public interface OnStringLongClickListener {
            void onStringLongClick(String text);
        }

        public interface OnModifiedCountChangedListener {
            void onModifiedCountChanged(int modified, int total);
        }

        public interface OnSelectionChangedListener {
            void onSelectionChanged(boolean selectionMode, int selectedCount);
        }

        // Hint color 0 = no explicit hint supplied: resolve the theme's
        // on-surface-variant token at bind time (gray only as fallback).
        public StringAdapter(List<String> strings, OnStringClickListener listener, int color) {
            this(strings, listener, color, 0);
        }

        public StringAdapter(List<String> strings, OnStringClickListener listener, int color, int hintColor) {
            this.allStrings = strings;
            this.displayedStrings = strings;
            this.listener = listener;
            COLOR_NORMAL = color;
            COLOR_HINT = hintColor;
        }

        public void setModifiedCountListener(OnModifiedCountChangedListener listener) {
            this.modifiedCountListener = listener;
        }

        public void setSelectionListener(OnSelectionChangedListener listener) {
            this.selectionListener = listener;
        }

        public void setLongClickListener(OnStringLongClickListener listener) {
            this.longClickListener = listener;
        }

        public void setSelectionHighlightColor(int color) {
            this.selectionHighlightColor = color;
        }

        /** Sets pre-existing translations (e.g. from an existing ARSC locale) without
         *  marking them dirty in {@link #getModifiedStrings()}. */
        public void setBaselineTranslations(Map<String, String> map) {
            baselineTranslations.clear();
            if (map != null) baselineTranslations.putAll(map);
            applyCurrentFilter();
        }

        /** Sets whether an empty string pending value counts as translated (false when editing ARSC configs). */
        public void setCountEmptyAsTranslated(boolean allowEmpty) {
            this.countEmptyAsTranslated = allowEmpty;
            applyCurrentFilter();
        }

        /** Preloads translations (e.g. from a dictionary) as pending edits. */
        public void loadTranslations(Map<String, String> map) {
            modifiedStrings.clear();
            if (map != null) modifiedStrings.putAll(map);
            applyCurrentFilter();
        }

        /** Records a translation for a string, keeping it even when identical
         *  to the original (translation-mode semantics: the counter counts
         *  recorded translations). */
        public void setTranslation(String original, String translation) {
            if (translation == null) {
                modifiedStrings.remove(original);
            } else {
                modifiedStrings.put(original, translation);
            }
            if ((currentSpec != null && currentSpec.status != 0) || untranslatedOnly) {
                applyCurrentFilter();
            } else {
                notifyDataSetChanged();
                notifyCountChanged();
            }
        }

        /** Batch-applies multiple non-null translations in a single adapter pass. */
        public void applyTranslations(Map<String, String> updates) {
            if (updates == null || updates.isEmpty()) return;
            for (Map.Entry<String, String> entry : updates.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    modifiedStrings.put(entry.getKey(), entry.getValue());
                }
            }
            if ((currentSpec != null && currentSpec.status != 0) || untranslatedOnly) {
                applyCurrentFilter();
            } else {
                notifyDataSetChanged();
                notifyCountChanged();
            }
        }

        public boolean hasTranslation(String original) {
            if (modifiedStrings.containsKey(original)) {
                String v = modifiedStrings.get(original);
                return v != null && (countEmptyAsTranslated || !v.isEmpty());
            }
            String base = baselineTranslations.get(original);
            return base != null && !base.isEmpty();
        }

        /** Clears pending edits without removing pre-existing baseline translations. */
        public void clearStaged() {
            modifiedStrings.clear();
            applyCurrentFilter();
        }

        /** Marks a pending edit, removing the entry when the value matches the
         *  original (Dex Editor Plus strings-tab semantics). */
        public void markModified(String original, String newValue) {
            if (newValue == null || newValue.equals(original)) {
                modifiedStrings.remove(original);
            } else {
                modifiedStrings.put(original, newValue);
            }
            notifyDataSetChanged();
            notifyCountChanged();
        }

        /** Returns the pending or pre-existing value for a string, or the original if none. */
        public String getPendingValue(String original) {
            if (modifiedStrings.containsKey(original)) {
                return modifiedStrings.get(original);
            }
            String base = baselineTranslations.get(original);
            return base != null ? base : original;
        }

        /** Sets optional non-interactive section headers keyed by original string. */
        public void setSectionHeaders(Map<String, String> map) {
            sectionByString.clear();
            if (map != null) sectionByString.putAll(map);
            rebuildDisplayedRows();
            notifyDataSetChanged();
        }

        private void rebuildDisplayedRows() {
            if (sectionByString.isEmpty() || displayedStrings == null || displayedStrings.isEmpty()) {
                displayedRows = null;
                return;
            }
            List<Object> rows = new ArrayList<>(displayedStrings.size() + 8);
            String lastSection = null;
            for (String s : displayedStrings) {
                String section = sectionByString.get(s);
                if (section != null && !section.isEmpty() && !section.equals(lastSection)) {
                    rows.add(new SectionHeader(section));
                    lastSection = section;
                }
                rows.add(s);
            }
            displayedRows = rows;
        }

        public int getDisplayedStringCount() {
            return displayedStrings == null ? 0 : displayedStrings.size();
        }

        public String getDisplayedStringAt(int stringIndex) {
            if (displayedStrings == null || stringIndex < 0 || stringIndex >= displayedStrings.size()) {
                return null;
            }
            return displayedStrings.get(stringIndex);
        }

        public String getDisplayedItem(int position) {
            if (displayedRows != null) {
                if (position < 0 || position >= displayedRows.size()) return null;
                Object item = displayedRows.get(position);
                return item instanceof String s ? s : null;
            }
            if (displayedStrings == null || position < 0 || position >= displayedStrings.size()) {
                return null;
            }
            return displayedStrings.get(position);
        }

        public int displayedIndexOf(String original) {
            if (original == null) return -1;
            if (displayedRows != null) return displayedRows.indexOf(original);
            return displayedStrings == null ? -1 : displayedStrings.indexOf(original);
        }

        public boolean hasModifications() {
            return !modifiedStrings.isEmpty();
        }

        /** original -> new value, for every string the user has edited but not yet applied. */
        public Map<String, String> getModifiedStrings() {
            return modifiedStrings;
        }

        public Map<String, String> getBaselineTranslations() {
            return baselineTranslations;
        }

        public void clearModifications() {
            modifiedStrings.clear();
            applyCurrentFilter();
        }

        // ------------------------------------------------------------------
        // selection (multi-select) mode
        // ------------------------------------------------------------------

        public boolean isSelectionMode() {
            return selectionMode;
        }

        public Set<String> getSelected() {
            return selected;
        }

        public void enterSelectionMode(String first) {
            selectionMode = true;
            selected.clear();
            if (first != null) selected.add(first);
            notifyDataSetChanged();
            notifySelectionChanged();
        }

        public void exitSelectionMode() {
            selectionMode = false;
            selected.clear();
            notifyDataSetChanged();
            notifySelectionChanged();
        }

        public void toggleSelected(String original) {
            if (selected.contains(original)) {
                selected.remove(original);
                if (selected.isEmpty()) {
                    exitSelectionMode();
                    return;
                }
            } else {
                selected.add(original);
            }
            notifyDataSetChanged();
            notifySelectionChanged();
        }

        public void selectAll() {
            selectionMode = true;
            selected.clear();
            if (displayedStrings != null) selected.addAll(displayedStrings);
            notifyDataSetChanged();
            notifySelectionChanged();
        }

        public void invertSelection() {
            if (!selectionMode) {
                enterSelectionMode(null);
            }
            Set<String> inverted = new LinkedHashSet<>();
            if (displayedStrings != null) {
                for (String s : displayedStrings) {
                    if (!selected.contains(s)) inverted.add(s);
                }
            }
            selected.clear();
            selected.addAll(inverted);
            if (selected.isEmpty()) {
                exitSelectionMode();
                return;
            }
            notifyDataSetChanged();
            notifySelectionChanged();
        }

        public void clearSelection() {
            selected.clear();
            if (selectionMode) exitSelectionMode();
        }

        private void notifySelectionChanged() {
            if (selectionListener != null) {
                selectionListener.onSelectionChanged(selectionMode, selected.size());
            }
        }

        // ------------------------------------------------------------------
        // filtering
        // ------------------------------------------------------------------

        /**
         * Re-applies the current dataset/filter. Call this after the backing list content
         * has changed (e.g. after a reload) if the list reference itself was swapped.
         */
        public void refresh() {
            applyCurrentFilter();
        }

        /** Simple query-only filter (Dex Editor Plus strings-tab compatibility). */
        public void setFilter(String query) {
            FilterSpec spec = new FilterSpec();
            spec.query = query == null ? "" : query;
            spec.active = query != null && !query.isEmpty();
            currentSpec = spec;
            applyCurrentFilter();
        }

        /** Full filter (translation mode Filter dialog). */
        public void applyFilter(FilterSpec spec) {
            if (spec != null && spec.regex && spec.query != null && !spec.query.isEmpty()) {
                try {
                    Pattern.compile(spec.query,
                            spec.matchCase ? 0 : Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
                } catch (PatternSyntaxException e) {
                    lastRegexError = e;
                    throw e;
                }
            }
            lastRegexError = null;
            currentSpec = spec;
            applyCurrentFilter();
        }

        public PatternSyntaxException getLastRegexError() {
            return lastRegexError;
        }

        public FilterSpec getCurrentSpec() {
            FilterSpec out = currentSpec != null ? currentSpec : new FilterSpec();
            out.query = currentFilter != null ? currentFilter : (currentSpec != null ? currentSpec.query : "");
            return out;
        }

        public String getCurrentFilter() {
            return currentFilter;
        }

        /** Legacy untranslated-only quick toggle (bottom bar no5). */
        public void setUntranslatedOnly(boolean only) {
            FilterSpec spec = currentSpec != null ? currentSpec : new FilterSpec();
            spec.whitelist = null;
            spec.status = only ? 2 : 0;
            spec.active = only || (spec.query != null && !spec.query.isEmpty());
            currentSpec = spec;
            applyCurrentFilter();
        }

        private void applyCurrentFilter() {
            lastRegexError = null;
            FilterSpec spec = currentSpec;
            currentFilter = spec != null && spec.active ? spec.query : null;
            boolean hasQuery = spec != null && spec.query != null && !spec.query.isEmpty();
            boolean hasSpecFilter = spec != null
                    && (spec.whitelist != null || spec.status != 0 || hasQuery);
            if (!hasSpecFilter && !untranslatedOnly) {
                displayedStrings = allStrings;
                rebuildDisplayedRows();
                if (selectionMode && !selected.isEmpty()) {
                    int before = selected.size();
                    selected.retainAll(allStrings);
                    if (selected.isEmpty()) {
                        exitSelectionMode();
                        notifyCountChanged();
                        return;
                    }
                    if (selected.size() != before) {
                        notifySelectionChanged();
                    }
                }
                notifyDataSetChanged();
                notifyCountChanged();
                return;
            }
            List<String> filtered = new ArrayList<>();
            Pattern regex = null;
            String queryLower = null;
            if (spec != null && spec.regex && hasQuery) {
                try {
                    regex = Pattern.compile(spec.query,
                            spec.matchCase ? 0 : Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
                } catch (PatternSyntaxException e) {
                    // Record the error for the caller.
                    // Do not apply literal matching for a failed regex.
                    // Keep the current list unchanged.
                    lastRegexError = e;
                    return;
                }
            } else if (spec != null && hasQuery && !spec.matchCase && !spec.exact) {
                queryLower = spec.query.toLowerCase(Locale.ROOT);
            }
            for (String s : allStrings) {
                if (s == null) continue;
                if (spec != null) {
                    if (spec.whitelist != null && !spec.whitelist.contains(s)) continue;
                    boolean translated = hasTranslation(s);
                    if (spec.status == 1 && !translated) continue;
                    if (spec.status == 2 && translated) continue;
                    boolean match = true;
                    if (hasQuery) {
                        if (spec.exact) {
                            match = spec.matchCase ? s.equals(spec.query)
                                    : s.equalsIgnoreCase(spec.query);
                        } else if (regex != null) {
                            match = RegexGuard.boundedMatcher(regex, s).find();
                        } else {
                            match = spec.matchCase ? s.contains(spec.query)
                                    : s.toLowerCase(Locale.ROOT).contains(queryLower);
                        }
                        if (spec.exclude) match = !match;
                    }
                    if (!match) continue;
                } else if (untranslatedOnly && hasTranslation(s)) {
                    continue;
                }
                filtered.add(s);
            }
            displayedStrings = filtered;
            rebuildDisplayedRows();
            if (selectionMode && !selected.isEmpty()) {
                int before = selected.size();
                selected.retainAll(filtered);
                if (selected.isEmpty()) {
                    exitSelectionMode();
                    notifyCountChanged();
                    return;
                }
                if (selected.size() != before) {
                    notifySelectionChanged();
                }
            }
            notifyDataSetChanged();
            notifyCountChanged();
        }

        public int getTranslatedCount() {
            if (baselineTranslations.isEmpty() && countEmptyAsTranslated) {
                return modifiedStrings.size();
            }
            int count = 0;
            for (String s : allStrings) {
                if (s != null && hasTranslation(s)) count++;
            }
            return count;
        }

        private void notifyCountChanged() {
            if (modifiedCountListener != null) {
                modifiedCountListener.onModifiedCountChanged(getTranslatedCount(), allStrings.size());
            }
        }

        @Override
        public int getItemViewType(int position) {
            if (displayedRows != null && position >= 0 && position < displayedRows.size()
                    && displayedRows.get(position) instanceof SectionHeader) {
                return VIEW_TYPE_HEADER;
            }
            return VIEW_TYPE_ITEM;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            if (viewType == VIEW_TYPE_HEADER) {
                TextView header = new TextView(parent.getContext());
                int padH = Math.round(16 * parent.getResources().getDisplayMetrics().density);
                int padV = Math.round(6 * parent.getResources().getDisplayMetrics().density);
                header.setPadding(padH, padV, padH, padV);
                header.setTextSize(12f);
                header.setTypeface(header.getTypeface(), android.graphics.Typeface.BOLD);
                header.setSingleLine(true);
                header.setEllipsize(android.text.TextUtils.TruncateAt.START);
                header.setTextColor(MaterialColors.getColor(parent.getContext(),
                        com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF616161));
                header.setBackgroundColor(MaterialColors.getColor(parent.getContext(),
                        com.google.android.material.R.attr.colorSurfaceContainerHighest, 0x1A000000));
                header.setLayoutParams(new RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                AppFont.applyTo(header);
                return new ViewHolder(header, true);
            }
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_string_translation, parent, false);
            return new ViewHolder(view, false);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            if (displayedRows != null) {
                Object row = displayedRows.get(position);
                if (row instanceof SectionHeader header) {
                    holder.original.setText(header.title);
                    holder.itemView.setOnClickListener(null);
                    holder.itemView.setOnLongClickListener(null);
                    holder.itemView.setClickable(false);
                    holder.itemView.setFocusable(false);
                    return;
                }
            }
            final String original = displayedRows != null
                    ? (String) displayedRows.get(position)
                    : displayedStrings.get(position);
            final boolean hasPending = modifiedStrings.containsKey(original);
            final String pending = hasPending ? modifiedStrings.get(original) : baselineTranslations.get(original);

            holder.original.setText(formatPreview(original));
            if (pending != null && (!pending.isEmpty() || (hasPending && countEmptyAsTranslated))) {
                holder.translation.setText(formatPreview(pending));
                holder.translation.setTextColor(hasPending ? modifiedColor(holder.itemView) : COLOR_NORMAL);
            } else {
                holder.translation.setText("—");
                holder.translation.setTextColor(hintColor(holder.itemView));
            }

            if (selectionMode) {
                holder.itemView.setBackgroundColor(selected.contains(original)
                        ? selectionHighlightColor : Color.TRANSPARENT);
            } else {
                holder.itemView.setBackgroundColor(Color.TRANSPARENT);
            }

            holder.itemView.setOnClickListener(v -> {
                if (selectionMode) {
                    Haptics.perform(v, Haptics.Event.SELECTION);
                    toggleSelected(original);
                } else if (listener != null) {
                    listener.onStringClick(original);
                }
            });
            holder.itemView.setOnLongClickListener(v -> {
                if (longClickListener != null) {
                    Haptics.perform(v, Haptics.Event.LONG_PRESS);
                    longClickListener.onStringLongClick(original);
                    return true;
                }
                return false;
            });
        }

        private static String formatPreview(String value) {
            if (value == null) return "";
            int len = value.length();
            boolean truncated = len > MAX_PREVIEW_CHARS;
            int limit = truncated ? MAX_PREVIEW_CHARS : len;
            if (truncated && Character.isHighSurrogate(value.charAt(limit - 1))) {
                limit--;
            }
            boolean hasControl = false;
            for (int i = 0; i < limit; i++) {
                char c = value.charAt(i);
                if (c == '\n' || c == '\r' || c == '\t' || (c < 0x20)) {
                    hasControl = true;
                    break;
                }
            }
            if (!truncated && !hasControl) return value;
            StringBuilder sb = new StringBuilder(limit + (truncated ? 1 : 0));
            for (int i = 0; i < limit; i++) {
                char c = value.charAt(i);
                if (c == '\n' || c == '\r' || c == '\t') {
                    sb.append(' ');
                } else if (c < 0x20) {
                    sb.append('\uFFFD');
                } else {
                    sb.append(c);
                }
            }
            if (truncated) sb.append('\u2026');
            return sb.toString();
        }

        private int modifiedColor(View anchor) {
            if (modifiedColor == 0) {
                modifiedColor = MaterialColors.getColor(anchor.getContext(),
                        R.attr.diffAdded, FALLBACK_MODIFIED);
            }
            return modifiedColor;
        }

        private int hintColor(View anchor) {
            if (COLOR_HINT != 0) return COLOR_HINT;
            if (resolvedHintColor == 0) {
                resolvedHintColor = MaterialColors.getColor(anchor.getContext(),
                        com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF9E9E9E);
            }
            return resolvedHintColor;
        }

        @Override
        public int getItemCount() {
            if (displayedRows != null) return displayedRows.size();
            return displayedStrings == null ? 0 : displayedStrings.size();
        }

        static class ViewHolder extends RecyclerView.ViewHolder {
            final TextView original;
            final TextView translation;

            ViewHolder(View itemView, boolean isHeader) {
                super(itemView);
                if (isHeader) {
                    original = (TextView) itemView;
                    translation = null;
                } else {
                    original = itemView.findViewById(R.id.string_original);
                    translation = itemView.findViewById(R.id.string_translation);
                    AppFont.applyTo(original);
                    AppFont.applyTo(translation);
                }
            }
        }
    }

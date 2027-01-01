package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.graphics.Color;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.re.api.ElfPatch;
import io.github.abdurazaaqmohammed.re.api.ElfPatchQueue;
import io.github.abdurazaaqmohammed.re.api.ElfStructureData;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Structure tab controller for SOEditorActivity: lazy category sections, extra
 * sections, patch queue rendering. Loaders live in SOEditorStructureExtras,
 * row builders in SOEditorStructureRows.
 * Extracted from SOEditorActivity. W-13 pass 2.
 */
final class SOEditorStructureTab {

    static final int CATEGORY_PAGE_SIZE = 100;
    static final int SEARCH_RESULT_LIMIT = 300;

    // Structure tab UI (built lazily). Shell touches these from onResume/onTabChanged.
    LinearLayout structureListContainer;
    TextView structureEmptyView;
    boolean structureBuilt = false;

    ElfStructureData.HeaderInfo structureHeader;
    String structureHeaderError;
    int structureLoadToken;
    String structureSearchQuery = "";
    boolean structureSearchLoading;
    boolean extraVisible = true;

    private final boolean[] categoryExpanded = new boolean[ElfStructureData.CAT_COUNT];
    private final boolean[] categoryLoading = new boolean[ElfStructureData.CAT_COUNT];
    private final int[] categoryVisible = new int[ElfStructureData.CAT_COUNT];
    @SuppressWarnings("unchecked")
    private final List<ElfStructureData.Entry>[] categoryEntries =
            new List[ElfStructureData.CAT_COUNT];

    final boolean[] extraExpanded = new boolean[ElfStructureData.EXTRA_COUNT];
    private final boolean[] extraLoading = new boolean[ElfStructureData.EXTRA_COUNT];
    private final boolean[] extraLoaded = new boolean[ElfStructureData.EXTRA_COUNT];
    private final int[] extraVisibleRows = new int[ElfStructureData.EXTRA_COUNT];
    @SuppressWarnings("unchecked")
    private final List<ElfStructureData.Entry>[] extraEntries =
            new List[ElfStructureData.EXTRA_COUNT];
    final ExtraLoadResult[] extraResults = new ExtraLoadResult[ElfStructureData.EXTRA_COUNT];

    static final class ExtraLoadResult {
        List<ElfStructureData.Entry> entries;
        String trailing;
        List<ElfStructureData.DynamicTag> dynamicTags;
        List<ElfStructureData.NoteEntry> notes;
        ElfStructureData.UnwindInfo unwind;
        ElfStructureData.SecurityAudit security;
        ElfStructureData.SnapshotInfo snapshot;
    }

    /** Core-state reset previously inlined in SOEditorActivity.reloadFromDiskInternal. */
    void resetState() {
        structureLoadToken++;
        structureHeader = null;
        structureHeaderError = null;
        structureSearchQuery = "";
        structureSearchLoading = false;
        for (int i = 0; i < ElfStructureData.CAT_COUNT; i++) {
            categoryExpanded[i] = false;
            categoryLoading[i] = false;
            categoryVisible[i] = 0;
            categoryEntries[i] = null;
        }
        for (int i = 0; i < ElfStructureData.EXTRA_COUNT; i++) {
            extraExpanded[i] = false;
            extraLoading[i] = false;
            extraLoaded[i] = false;
            extraVisibleRows[i] = 0;
            extraEntries[i] = null;
            extraResults[i] = null;
        }
    }

    void buildStructureTabUi(SOEditorActivity activity) {
        if (structureBuilt) return;
        structureBuilt = true;
        int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        structureListContainer = new LinearLayout(activity);
        structureListContainer.setOrientation(LinearLayout.VERTICAL);
        structureListContainer.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        structureListContainer.setVisibility(View.VISIBLE);
        activity.body.addView(structureListContainer);

        structureEmptyView = new TextView(activity);
        structureEmptyView.setText(R.string.so_editor_structure_empty);
        structureEmptyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        structureEmptyView.setTextColor(onSurfaceVariant);
        structureEmptyView.setGravity(Gravity.CENTER);
        structureEmptyView.setPadding(0, activity.dp(48), 0, activity.dp(48));
        AppFont.applyTo(structureEmptyView);
        structureEmptyView.setVisibility(View.GONE);
        activity.body.addView(structureEmptyView);
    }

    void renderStructureTab(SOEditorActivity activity) {
        if (structureListContainer == null) return;
        structureListContainer.removeAllViews();
        int onSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        if (structureHeader == null) {
            if (structureEmptyView != null) structureEmptyView.setVisibility(View.GONE);
            if (structureHeaderError != null) {
                SOEditorStructureRows.addInfoRow(activity, structureListContainer,
                        activity.getString(R.string.so_editor_structure_load_error) + ": " + structureHeaderError,
                        onSurfaceVariant);
            } else {
                SOEditorStructureRows.addLoadingRow(activity, structureListContainer, onSurfaceVariant,
                        activity.getString(R.string.so_editor_structure_loading));
            }
            return;
        }
        if (structureEmptyView != null) structureEmptyView.setVisibility(View.GONE);

        String query = structureSearchQuery == null ? "" : structureSearchQuery.trim();
        if (!query.isEmpty()) {
            renderStructureSearch(activity, query, onSurface, onSurfaceVariant);
            return;
        }

        for (int cat = 0; cat < ElfStructureData.CAT_COUNT; cat++) {
            addCategorySection(activity, cat, onSurface, onSurfaceVariant);
        }
        if (extraVisible) {
            addExtraSection(activity, onSurface, onSurfaceVariant);
        }
    }

    void addCategorySection(SOEditorActivity activity, int cat, int onSurface, int onSurfaceVariant) {
        boolean expanded = categoryExpanded[cat];
        String title = activity.getString(SOEditorStructureExtras.categoryTitleRes(cat));
        int count = structureHeader != null ? structureHeader.countFor(cat) : 0;
        LinearLayout header = SOEditorStructureRows.makeSectionHeaderRow(activity, SOEditorStructureExtras.categoryIconRes(cat), title,
                String.valueOf(count), expanded, onSurface, onSurfaceVariant,
                v -> toggleCategory(activity, cat));
        structureListContainer.addView(header);
        if (!expanded) return;

        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        List<ElfStructureData.Entry> entries = categoryEntries[cat];
        if (categoryLoading[cat] || entries == null) {
            SOEditorStructureRows.addLoadingRow(activity, container, onSurfaceVariant,
                    activity.getString(R.string.so_editor_loading_section, title));
        } else if (entries.isEmpty()) {
            SOEditorStructureRows.addInfoRow(activity, container, activity.getString(R.string.so_editor_no_entries), onSurfaceVariant);
        } else {
            int total = entries.size();
            int show = Math.min(total, Math.max(CATEGORY_PAGE_SIZE, categoryVisible[cat]));
            for (int i = 0; i < show; i++) {
                container.addView(SOEditorStructureRows.makeEntryRow(activity, entries.get(i), onSurface, onSurfaceVariant));
            }
            if (total > show) {
                final int category = cat;
                final int shownNow = show;
                container.addView(SOEditorStructureRows.makeShowMoreRow(activity, total - show, onSurfaceVariant, v -> {
                    categoryVisible[category] = shownNow + CATEGORY_PAGE_SIZE;
                    renderStructureTab(activity);
                }));
            }
        }
        structureListContainer.addView(container);
    }

    void toggleCategory(SOEditorActivity activity, int cat) {
        if (!categoryExpanded[cat]) {
            categoryExpanded[cat] = true;
            categoryVisible[cat] = CATEGORY_PAGE_SIZE;
            if (categoryEntries[cat] == null && !categoryLoading[cat]) {
                categoryLoading[cat] = true;
                final int token = structureLoadToken;
                final int category = cat;
                renderStructureTab(activity);
                AppExecutors.io().execute(() -> {
                    List<ElfStructureData.Entry> loadedEntries = null;
                    String error = null;
                    try {
                        loadedEntries = SOEditorStructureExtras.loadCategoryBlocking(activity, category);
                    } catch (Exception ex) {
                        error = Exceptions.briefMessage(ex);
                    }
                    final List<ElfStructureData.Entry> result = loadedEntries;
                    final String err = error;
                    AppExecutors.runOnUiIfAlive(activity, () -> {
                        if (token != structureLoadToken) return;
                        categoryLoading[category] = false;
                        if (result != null) categoryEntries[category] = result;
                        if (activity.currentTab == SOEditorActivity.TAB_STRUCTURE) renderStructureTab(activity);
                        if (err != null) {
                            MpFeedback.show(activity,
                                    activity.getString(R.string.so_editor_error_parse) + ": " + err, activity.bottomBar);
                        }
                    });
                });
                return;
            }
        } else {
            categoryExpanded[cat] = false;
        }
        renderStructureTab(activity);
    }

    void applyStructureSearch(SOEditorActivity activity, String query) {
        structureSearchQuery = query == null ? "" : query.trim();
        if (structureSearchQuery.isEmpty()) {
            structureSearchLoading = false;
            if (activity.currentTab == SOEditorActivity.TAB_STRUCTURE) renderStructureTab(activity);
            return;
        }
        if (structureHeader == null) {
            if (activity.currentTab == SOEditorActivity.TAB_STRUCTURE) renderStructureTab(activity);
            return;
        }
        boolean missing = false;
        for (int i = 0; i < ElfStructureData.CAT_COUNT; i++) {
            if (categoryEntries[i] == null && !categoryLoading[i]) {
                missing = true;
                break;
            }
        }
        if (!missing) {
            structureSearchLoading = false;
            renderStructureTab(activity);
            return;
        }
        if (structureSearchLoading) {
            renderStructureTab(activity);
            return;
        }
        structureSearchLoading = true;
        final int token = structureLoadToken;
        renderStructureTab(activity);
        AppExecutors.io().execute(() -> {
            @SuppressWarnings("unchecked")
            final List<ElfStructureData.Entry>[] loaded = new List[ElfStructureData.CAT_COUNT];
            String error = null;
            for (int i = 0; i < ElfStructureData.CAT_COUNT; i++) {
                try {
                    loaded[i] = SOEditorStructureExtras.loadCategoryBlocking(activity, i);
                } catch (Exception ex) {
                    if (error == null) error = Exceptions.briefMessage(ex);
                }
            }
            final String err = error;
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (token != structureLoadToken) return;
                for (int i = 0; i < ElfStructureData.CAT_COUNT; i++) {
                    if (categoryEntries[i] == null && loaded[i] != null) categoryEntries[i] = loaded[i];
                }
                structureSearchLoading = false;
                if (activity.currentTab == SOEditorActivity.TAB_STRUCTURE) renderStructureTab(activity);
                if (err != null) {
                    MpFeedback.show(activity,
                            activity.getString(R.string.so_editor_error_parse) + ": " + err, activity.bottomBar);
                }
            });
        });
    }

    void renderStructureSearch(SOEditorActivity activity, String query, int onSurface, int onSurfaceVariant) {
        if (structureSearchLoading) {
            SOEditorStructureRows.addLoadingRow(activity, structureListContainer, onSurfaceVariant,
                    activity.getString(R.string.so_editor_search_loading));
            return;
        }
        String lowerQuery = query.toLowerCase(Locale.ROOT);
        int totalMatches = 0;
        List<ElfStructureData.Entry> matches = new ArrayList<>();
        for (int cat = 0; cat < ElfStructureData.CAT_COUNT; cat++) {
            List<ElfStructureData.Entry> entries = categoryEntries[cat];
            if (entries == null) continue;
            for (ElfStructureData.Entry e : entries) {
                if (SOEditorFormatHelper.matchesStructureEntry(e, lowerQuery)) {
                    totalMatches++;
                    if (matches.size() < SEARCH_RESULT_LIMIT) matches.add(e);
                }
            }
        }
        if (totalMatches == 0) {
            SOEditorStructureRows.addInfoRow(activity, structureListContainer, activity.getString(R.string.so_editor_no_matches), onSurfaceVariant);
            return;
        }
        int lastCategory = -1;
        int primary = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);
        for (ElfStructureData.Entry e : matches) {
            if (e.category != lastCategory) {
                lastCategory = e.category;
                TextView header = new TextView(activity);
                header.setText(e.category >= 0 && e.category < ElfStructureData.CAT_COUNT
                        ? activity.getString(SOEditorStructureExtras.categoryTitleRes(e.category)) : "");
                header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                AppFont.bold(header);
                header.setTextColor(primary);
                header.setPadding(activity.dp(16), activity.dp(14), activity.dp(16), activity.dp(4));
                AppFont.applyTo(header);
                structureListContainer.addView(header);
            }
            structureListContainer.addView(SOEditorStructureRows.makeEntryRow(activity, e, onSurface, onSurfaceVariant));
        }
        if (totalMatches > matches.size()) {
            TextView footer = new TextView(activity);
            footer.setText(activity.getString(R.string.so_editor_search_limited, matches.size(), totalMatches));
            footer.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            footer.setTextColor(onSurfaceVariant);
            footer.setPadding(activity.dp(16), activity.dp(12), activity.dp(16), activity.dp(12));
            AppFont.applyTo(footer);
            structureListContainer.addView(footer);
        }
    }

    void addExtraSection(SOEditorActivity activity, int onSurface, int onSurfaceVariant) {
        for (int i = 0; i < ElfStructureData.EXTRA_COUNT; i++) {
            addExtraItem(activity, i, onSurface, onSurfaceVariant);
        }
    }

    void addExtraItem(SOEditorActivity activity, int extra, int onSurface, int onSurfaceVariant) {
        boolean expanded = extraExpanded[extra];
        String title = activity.getString(SOEditorStructureExtras.extraTitleRes(extra));
        String trailing = extraTrailingText(activity, extra);
        structureListContainer.addView(SOEditorStructureRows.makeSectionHeaderRow(activity, SOEditorStructureExtras.extraIconRes(extra), title,
                trailing, expanded, onSurface, onSurfaceVariant, v -> toggleExtra(activity, extra)));
        if (!expanded) return;

        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        if (extra == ElfStructureData.EXTRA_PATCH) {
            renderPatchContent(activity, container, onSurface, onSurfaceVariant);
        } else if (extraLoading[extra] || !extraLoaded[extra]) {
            SOEditorStructureRows.addLoadingRow(activity, container, onSurfaceVariant, activity.getString(R.string.so_editor_extra_loading));
        } else {
            List<ElfStructureData.Entry> entries = extraEntries[extra];
            if (entries == null || entries.isEmpty()) {
                SOEditorStructureRows.addInfoRow(activity, container, activity.getString(R.string.so_editor_no_entries), onSurfaceVariant);
            } else {
                int show = Math.min(entries.size(),
                        Math.max(CATEGORY_PAGE_SIZE, extraVisibleRows[extra]));
                for (int i = 0; i < show; i++) {
                    container.addView(SOEditorStructureRows.makeEntryRow(activity, entries.get(i), onSurface, onSurfaceVariant));
                }
                if (entries.size() > show) {
                    final int ex = extra;
                    final int shownNow = show;
                    container.addView(SOEditorStructureRows.makeShowMoreRow(activity, entries.size() - show, onSurfaceVariant, v -> {
                        extraVisibleRows[ex] = shownNow + CATEGORY_PAGE_SIZE;
                        renderStructureTab(activity);
                    }));
                }
            }
        }
        structureListContainer.addView(container);
    }

    String extraTrailingText(SOEditorActivity activity, int extra) {
        if (extra == ElfStructureData.EXTRA_PATCH) {
            return String.valueOf(activity.patchQueue.size());
        }
        ExtraLoadResult result = extraResults[extra];
        if (result != null && result.trailing != null) return result.trailing;
        return "";
    }

    void toggleExtra(SOEditorActivity activity, int extra) {
        if (extraExpanded[extra]) {
            extraExpanded[extra] = false;
            renderStructureTab(activity);
            return;
        }
        extraExpanded[extra] = true;
        extraVisibleRows[extra] = CATEGORY_PAGE_SIZE;
        if (extra == ElfStructureData.EXTRA_PATCH || extraLoaded[extra] || extraLoading[extra]) {
            renderStructureTab(activity);
            return;
        }
        extraLoading[extra] = true;
        final int ex = extra;
        final int token = structureLoadToken;
        renderStructureTab(activity);
        AppExecutors.io().execute(() -> {
            ExtraLoadResult result = null;
            String error = null;
            try {
                File file = new File(activity.soPath);
                result = SOEditorStructureExtras.loadExtraEntries(activity, ex, file);
            } catch (Exception e) {
                error = Exceptions.briefMessage(e);
            }
            final ExtraLoadResult loaded = result;
            final String err = error;
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (token != structureLoadToken) return;
                extraLoading[ex] = false;
                extraLoaded[ex] = true;
                extraResults[ex] = loaded;
                extraEntries[ex] = loaded != null && loaded.entries != null
                        ? loaded.entries : new ArrayList<>();
                if (activity.currentTab == SOEditorActivity.TAB_STRUCTURE) renderStructureTab(activity);
                if (err != null) {
                    MpFeedback.show(activity,
                            activity.getString(R.string.so_editor_error_parse) + ": " + err, activity.bottomBar);
                }
            });
        });
    }

    void renderPatchContent(SOEditorActivity activity, LinearLayout container, int onSurface, int onSurfaceVariant) {
        MaterialButton add = UiButtons.create(activity, R.string.so_editor_patch_add,
                R.drawable.add_24px, UiButtons.Variant.TEXT);
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        addLp.setMarginStart(activity.dp(40));
        addLp.setMarginEnd(activity.dp(8));
        add.setLayoutParams(addLp);
        add.setOnClickListener(v -> activity.showAddPatchDialog());
        container.addView(add);
        if (activity.patchQueue.size() == 0) {
            SOEditorStructureRows.addInfoRow(activity, container, activity.getString(R.string.so_editor_patch_empty), onSurfaceVariant);
            return;
        }
        for (ElfPatch p : activity.patchQueue.all()) {
            container.addView(SOEditorStructureRows.makePatchRow(activity, p, onSurface, onSurfaceVariant));
        }
        int enabled = activity.patchQueue.enabled().size();
        if (enabled > 0) {
            MaterialButton apply = UiButtons.create(activity,
                    activity.getString(R.string.so_editor_patch_apply_count, enabled), UiButtons.Variant.TONAL);
            LinearLayout.LayoutParams applyLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            applyLp.setMarginStart(activity.dp(40));
            applyLp.setMarginEnd(activity.dp(8));
            applyLp.topMargin = activity.dp(8);
            applyLp.bottomMargin = activity.dp(8);
            apply.setLayoutParams(applyLp);
            apply.setOnClickListener(v -> activity.confirmApplyPatches());
            container.addView(apply);
        }
    }
}

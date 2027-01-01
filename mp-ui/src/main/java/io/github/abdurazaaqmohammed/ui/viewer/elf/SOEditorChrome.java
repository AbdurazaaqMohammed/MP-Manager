package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.graphics.Color;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.widget.AppCompatEditText;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.tabs.TabLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/**
 * Main chrome construction and tab visibility for SOEditorActivity.
 * Extracted from SOEditorActivity. W-13 pass 3.
 */
final class SOEditorChrome {

    void buildUi(SOEditorActivity activity) {
        int surface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT);
        int onSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(surface);
        activity.setContentView(root);

        // ---- Toolbar ----
        activity.toolbar = new Toolbar(activity);
        activity.toolbar.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, activity.dp(56)));
        activity.toolbar.setBackgroundColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT));

        LinearLayout toolbarRow = new LinearLayout(activity);
        toolbarRow.setOrientation(LinearLayout.HORIZONTAL);
        toolbarRow.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        toolbarRow.setGravity(Gravity.CENTER_VERTICAL);

        ImageButton back = new ImageButton(activity);
        back.setImageResource(R.drawable.chevron_left_24px);
        back.setContentDescription(activity.getString(R.string.so_editor_toolbar_back));
        back.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        LinearLayout.LayoutParams backLp = new LinearLayout.LayoutParams(activity.dp(48), activity.dp(48));
        backLp.gravity = Gravity.CENTER_VERTICAL | Gravity.START;
        backLp.setMarginStart(activity.dp(4));
        backLp.setMarginEnd(activity.dp(4));
        back.setLayoutParams(backLp);
        DrawableCompat.setTint(back.getDrawable(), onSurface);
        back.setOnClickListener(v -> activity.finish());

        LinearLayout titleBlock = new LinearLayout(activity);
        titleBlock.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleLp.gravity = Gravity.CENTER_VERTICAL | Gravity.START;
        titleBlock.setLayoutParams(titleLp);

        TextView title = new TextView(activity);
        title.setText(R.string.so_editor_title);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        AppFont.bold(title);
        title.setTextColor(onSurface);
        title.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        AppFont.applyTo(title);

        TextView subtitle = new TextView(activity);
        subtitle.setText(activity.fileName);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        subtitle.setTextColor(onSurfaceVariant);
        subtitle.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        AppFont.applyTo(subtitle);

        titleBlock.addView(title);
        titleBlock.addView(subtitle);

        activity.saveBtn = new ImageButton(activity);
        activity.saveBtn.setImageResource(R.drawable.save_24px);
        activity.saveBtn.setContentDescription(activity.getString(R.string.so_editor_save));
        activity.saveBtn.setEnabled(false);
        activity.saveBtn.setAlpha(0.6f);
        activity.saveBtn.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(activity.dp(48), activity.dp(48));
        saveLp.gravity = Gravity.CENTER_VERTICAL | Gravity.END;
        saveLp.setMarginStart(activity.dp(4));
        saveLp.setMarginEnd(activity.dp(8));
        activity.saveBtn.setLayoutParams(saveLp);
        DrawableCompat.setTint(activity.saveBtn.getDrawable(), onSurfaceVariant);
        activity.saveBtn.setOnClickListener(v -> activity.confirmApplyPatches());

        ImageButton overflow = new ImageButton(activity);
        overflow.setImageResource(R.drawable.baseline_more_vert_24);
        overflow.setContentDescription(activity.getString(R.string.so_editor_toolbar_more));
        overflow.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        LinearLayout.LayoutParams ovLp = new LinearLayout.LayoutParams(activity.dp(48), activity.dp(48));
        ovLp.gravity = Gravity.CENTER_VERTICAL | Gravity.END;
        ovLp.setMarginEnd(activity.dp(4));
        overflow.setLayoutParams(ovLp);
        DrawableCompat.setTint(overflow.getDrawable(), onSurface);
        overflow.setOnClickListener(activity::showOverflowMenu);

        toolbarRow.addView(back);
        toolbarRow.addView(titleBlock);
        toolbarRow.addView(activity.saveBtn);
        toolbarRow.addView(overflow);
        activity.toolbar.addView(toolbarRow);

        root.addView(activity.toolbar);

        // ---- Tab strip ----
        activity.tabLayout = new TabLayout(activity);
        activity.tabLayout.setTabGravity(TabLayout.GRAVITY_FILL);
        activity.tabLayout.setTabMode(TabLayout.MODE_FIXED);
        activity.tabLayout.setBackgroundColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT));
        activity.tabLayout.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, activity.dp(48)));
        activity.tabLayout.addTab(activity.tabLayout.newTab().setText(R.string.so_editor_tab_structure));
        activity.tabLayout.addTab(activity.tabLayout.newTab().setText(R.string.so_editor_tab_functions));
        activity.tabLayout.addTab(activity.tabLayout.newTab().setText(R.string.so_editor_tab_strings));
        activity.tabLayout.addTab(activity.tabLayout.newTab().setText(R.string.so_editor_tab_search));
        root.addView(activity.tabLayout);

        activity.tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override public void onTabSelected(TabLayout.Tab tab) {
                refreshTabTextColors(activity);
                onTabChanged(activity, tab.getPosition());
            }
            @Override public void onTabUnselected(TabLayout.Tab tab) {}
            @Override public void onTabReselected(TabLayout.Tab tab) {}
        });
        refreshTabTextColors(activity);

        // ---- Search bar ----
        activity.searchBar = new LinearLayout(activity);
        activity.searchBar.setOrientation(LinearLayout.HORIZONTAL);
        activity.searchBar.setBackgroundColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurfaceVariant, Color.TRANSPARENT));
        activity.searchBar.setPadding(activity.dp(12), activity.dp(10), activity.dp(12), activity.dp(10));
        activity.searchBar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ImageButton searchIcon = new ImageButton(activity);
        searchIcon.setImageResource(R.drawable.baseline_search_24);
        searchIcon.setContentDescription(activity.getString(R.string.so_editor_search_icon));
        searchIcon.setBackground(null);
        LinearLayout.LayoutParams siLp = new LinearLayout.LayoutParams(activity.dp(40), activity.dp(40));
        siLp.gravity = Gravity.CENTER_VERTICAL;
        siLp.setMarginEnd(activity.dp(4));
        searchIcon.setLayoutParams(siLp);
        DrawableCompat.setTint(searchIcon.getDrawable(), onSurfaceVariant);

        ImageButton searchModeButton = new ImageButton(activity);
        searchModeButton.setImageResource(R.drawable.arrow_drop_down_24px);
        searchModeButton.setContentDescription(activity.getString(R.string.so_editor_search_mode));
        searchModeButton.setBackground(null);
        LinearLayout.LayoutParams smLp = new LinearLayout.LayoutParams(activity.dp(40), activity.dp(40));
        smLp.gravity = Gravity.CENTER_VERTICAL;
        smLp.setMarginEnd(activity.dp(8));
        searchModeButton.setLayoutParams(smLp);
        DrawableCompat.setTint(searchModeButton.getDrawable(), onSurfaceVariant);

        activity.searchInput = new AppCompatEditText(activity);
        activity.searchInput.setHint(activity.getString(R.string.so_editor_search_structure_hint));
        activity.searchInput.setHintTextColor(onSurfaceVariant);
        activity.searchInput.setTextColor(onSurface);
        activity.searchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        activity.searchInput.setBackground(null);
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        inputLp.gravity = Gravity.CENTER_VERTICAL;
        inputLp.setMarginEnd(activity.dp(4));
        activity.searchInput.setLayoutParams(inputLp);
        AppFont.applyTo(activity.searchInput);

        activity.searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                activity.applySearchFilter(s == null ? "" : s.toString());
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        activity.searchBar.addView(searchIcon);
        activity.searchBar.addView(searchModeButton);
        activity.searchBar.addView(activity.searchInput);
        root.addView(activity.searchBar);

        // ---- Filter & Sort Toolbar Row ----
        activity.filterToolbar = new LinearLayout(activity);
        activity.filterToolbar.setOrientation(LinearLayout.HORIZONTAL);
        activity.filterToolbar.setBackgroundColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT));
        activity.filterToolbar.setPadding(activity.dp(12), activity.dp(8), activity.dp(12), activity.dp(8));
        activity.filterToolbar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        activity.filterToolbar.setVisibility(View.GONE);

        // top divider
        View topDiv = new View(activity);
        topDiv.setBackgroundColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOutlineVariant, Color.TRANSPARENT));
        topDiv.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        topDiv.setVisibility(View.GONE);
        root.addView(topDiv);

        // Left: sort dropdown
        LinearLayout sortRow = new LinearLayout(activity);
        sortRow.setOrientation(LinearLayout.HORIZONTAL);
        sortRow.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);

        ImageButton sortIcon = new ImageButton(activity);

        sortIcon.setImageResource(R.drawable.ic_format_code_mt);
        sortIcon.setContentDescription(activity.getString(R.string.so_editor_sort_title));
        sortIcon.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        sortIcon.setClickable(true);
        sortIcon.setFocusable(true);
        sortIcon.setOnClickListener(v -> activity.showSortMenu());
        LinearLayout.LayoutParams si2 = new LinearLayout.LayoutParams(activity.dp(36), activity.dp(36));
        si2.setMarginEnd(activity.dp(6));
        sortIcon.setLayoutParams(si2);
        DrawableCompat.setTint(sortIcon.getDrawable(), onSurfaceVariant);

        activity.sortLabel = new TextView(activity);
        activity.sortLabel.setText(activity.getString(R.string.so_editor_sort_address));
        activity.sortLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        AppFont.bold(activity.sortLabel);
        activity.sortLabel.setTextColor(onSurface);
        activity.sortLabel.setPadding(activity.dp(4), 0, activity.dp(4), 0);
        AppFont.applyTo(activity.sortLabel);
        activity.sortLabel.setClickable(true);
        activity.sortLabel.setFocusable(true);
        activity.sortLabel.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        activity.sortLabel.setOnClickListener(v -> activity.showSortMenu());

        sortRow.addView(sortIcon);
        sortRow.addView(activity.sortLabel);

        // spacer
        // A wrap_content empty View grows to the available height in a
        // weighted horizontal row. Keep a tight height to avoid hiding content.
        View spacer = new View(activity);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, activity.dp(1), 1f));

        // Right: filter dropdown
        LinearLayout filterRow = new LinearLayout(activity);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        filterRow.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);

        activity.filterLabel = new TextView(activity);
        activity.filterLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        AppFont.bold(activity.filterLabel);
        activity.filterLabel.setTextColor(onSurface);
        activity.filterLabel.setPadding(activity.dp(4), 0, activity.dp(4), 0);
        AppFont.applyTo(activity.filterLabel);
        activity.filterLabel.setClickable(true);
        activity.filterLabel.setFocusable(true);
        activity.filterLabel.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        activity.filterLabel.setOnClickListener(v -> activity.showFilterMenu());

        ImageButton filterIcon = new ImageButton(activity);
        filterIcon.setImageResource(R.drawable.arrow_drop_down_24px);
        filterIcon.setContentDescription(activity.getString(R.string.so_editor_filter_title));
        filterIcon.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        filterIcon.setClickable(true);
        filterIcon.setFocusable(true);
        filterIcon.setOnClickListener(v -> activity.showFilterMenu());
        LinearLayout.LayoutParams fi2 = new LinearLayout.LayoutParams(activity.dp(36), activity.dp(36));
        fi2.setMarginStart(activity.dp(6));
        filterIcon.setLayoutParams(fi2);
        DrawableCompat.setTint(filterIcon.getDrawable(), onSurfaceVariant);

        filterRow.addView(activity.filterLabel);
        filterRow.addView(filterIcon);

        activity.filterToolbar.addView(sortRow);
        activity.filterToolbar.addView(spacer);
        activity.filterToolbar.addView(filterRow);

        root.addView(activity.filterToolbar);

        // bottom divider
        View bottomDiv = new View(activity);
        bottomDiv.setBackgroundColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOutlineVariant, Color.TRANSPARENT));
        bottomDiv.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        bottomDiv.setVisibility(View.GONE);
        root.addView(bottomDiv);

        // ---- ELF metadata bar ----
        activity.metadataBar = new TextView(activity);
        activity.metadataBar.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        activity.metadataBar.setTextColor(onSurfaceVariant);
        activity.metadataBar.setPadding(activity.dp(12), activity.dp(4), activity.dp(12), activity.dp(6));
        activity.metadataBar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        AppFont.applyTo(activity.metadataBar);
        root.addView(activity.metadataBar);

        View metaDivider = new View(activity);
        metaDivider.setBackgroundColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOutlineVariant, Color.TRANSPARENT));
        metaDivider.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        root.addView(metaDivider);

        activity.updateFilterLabel();

        // ---- Main scrollable activity.body ----
        activity.scrollView = new ScrollView(activity);
        activity.scrollView.setFillViewport(true);
        activity.scrollView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        activity.body = new LinearLayout(activity);
        activity.body.setOrientation(LinearLayout.VERTICAL);
        activity.body.setPadding(activity.dp(16), activity.dp(12), activity.dp(16), activity.dp(12));
        activity.scrollView.addView(activity.body);
        root.addView(activity.scrollView);

        // Functions tab uses a RecyclerView so large function lists stay responsive.
        activity.functionPane = new FrameLayout(activity);
        activity.functionPane.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        activity.functionPane.setVisibility(View.GONE);

        activity.functionRecycler = new RecyclerView(activity);
        activity.functionRecycler.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        activity.functionRecycler.setLayoutManager(new LinearLayoutManager(activity));
        activity.functionAdapter = new SOEditorFunctionList.FunctionAdapter(activity);
        activity.functionRecycler.setAdapter(activity.functionAdapter);
        activity.functionPane.addView(activity.functionRecycler);

        // Empty view
        activity.emptyView = new TextView(activity);
        activity.emptyView.setText(activity.getString(R.string.so_editor_no_functions));
        activity.emptyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        activity.emptyView.setTextColor(onSurfaceVariant);
        activity.emptyView.setGravity(Gravity.CENTER);
        activity.emptyView.setPadding(activity.dp(24), activity.dp(48), activity.dp(24), activity.dp(48));
        AppFont.applyTo(activity.emptyView);
        activity.emptyView.setVisibility(View.GONE);
        FrameLayout.LayoutParams emptyLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        emptyLp.gravity = Gravity.CENTER;
        activity.functionPane.addView(activity.emptyView, emptyLp);
        root.addView(activity.functionPane);

        // ---- Bottom action bar ----
        activity.bottomBar = new LinearLayout(activity);
        activity.bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        activity.bottomBar.setBackgroundColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT));
        activity.bottomBar.setPadding(activity.dp(12), activity.dp(8), activity.dp(12), activity.dp(8));
        activity.bottomBar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int primary = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);
        ImageView dataIcon = new ImageView(activity);
        dataIcon.setImageResource(R.drawable.ic_disk_drive_24px);
        DrawableCompat.setTint(dataIcon.getDrawable(), primary);
        dataIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams dataIconLp = new LinearLayout.LayoutParams(activity.dp(24), activity.dp(24));
        dataIconLp.gravity = Gravity.CENTER_VERTICAL;
        dataIconLp.setMarginEnd(activity.dp(8));
        dataIcon.setLayoutParams(dataIconLp);

        TextView dataText = new TextView(activity);
        dataText.setText(R.string.so_editor_data);
        dataText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        AppFont.bold(dataText);
        dataText.setTextColor(primary);
        dataText.setPadding(0, 0, 0, 0);
        AppFont.applyTo(dataText);

        LinearLayout dataRow = new LinearLayout(activity);
        dataRow.setOrientation(LinearLayout.HORIZONTAL);
        dataRow.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        dataRow.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ((LinearLayout.LayoutParams) dataRow.getLayoutParams()).weight = 1f;
        dataRow.setMinimumHeight(activity.dp(48));
        dataRow.setContentDescription(activity.getString(R.string.so_editor_data_actions));
        dataRow.addView(dataIcon);
        dataRow.addView(dataText);
        dataRow.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        dataRow.setOnClickListener(v -> activity.showDataSheet());

        activity.bottomBar.addView(dataRow);
        View bottomBarDivider = new View(activity);
        bottomBarDivider.setBackgroundColor(
                MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOutlineVariant, Color.TRANSPARENT));
        root.addView(bottomBarDivider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        root.addView(activity.bottomBar);

        // TabLayout auto-selects the first tab when it is added, before the
        // listener exists, so selecting it again is a no-op. Drive the initial
        // tab state explicitly so Structure is always both selected and rendered.
        TabLayout.Tab structureTab = activity.tabLayout.getTabAt(SOEditorActivity.TAB_STRUCTURE);
        if (activity.tabLayout.getSelectedTabPosition() != SOEditorActivity.TAB_STRUCTURE && structureTab != null) {
            structureTab.select();
        }
        if (!activity.tabSelectionInitialized) {
            onTabChanged(activity, SOEditorActivity.TAB_STRUCTURE);
        }
        refreshTabTextColors(activity);
        activity.updateSaveButtonState();
    }

    void refreshTabTextColors(SOEditorActivity activity) {
        int onSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        activity.tabLayout.setTabTextColors(onSurfaceVariant, onSurface);
    }

    void onTabChanged(SOEditorActivity activity, int position) {
        activity.tabSelectionInitialized = true;
        activity.currentTab = position;
        boolean showStructure = position == SOEditorActivity.TAB_STRUCTURE;
        boolean showFunctions = position == SOEditorActivity.TAB_FUNCTIONS;
        boolean showStrings = position == SOEditorActivity.TAB_STRINGS;
        boolean showSearch = position == SOEditorActivity.TAB_SEARCH;

        if (activity.searchBar != null) {
            activity.searchBar.setVisibility(showStructure || showFunctions ? View.VISIBLE : View.GONE);
        }
        if (activity.searchInput != null) {
            String hint;
            if (showStructure) {
                hint = activity.getString(R.string.so_editor_search_structure_hint);
            } else {
                hint = activity.getString(R.string.so_editor_search_hint);
            }
            activity.searchInput.setHint(hint);
        }
        if (!showStructure) activity.structureTab.structureSearchQuery = "";
        if (activity.searchInput != null && activity.searchInput.length() > 0) {
            activity.searchInput.setText("");
        }

        if (activity.scrollView != null) {
            activity.scrollView.setVisibility((showFunctions || showStrings) ? View.GONE : View.VISIBLE);
        }
        if (activity.functionPane != null) {
            activity.functionPane.setVisibility(showFunctions ? View.VISIBLE : View.GONE);
        }
        if (activity.stringsTab.stringPane != null) {
            activity.stringsTab.stringPane.setVisibility(showStrings ? View.VISIBLE : View.GONE);
        }
        activity.emptyView.setVisibility(View.GONE);
        activity.filterToolbar.setVisibility(showFunctions ? View.VISIBLE : View.GONE);
        topDividerVisible(activity, showFunctions);
        bottomDividerVisible(activity, showFunctions);

        if (activity.stringsTab.stringEmptyView != null) {
            activity.stringsTab.stringEmptyView.setVisibility(View.GONE);
        }
        if (activity.stringsTab.stringFilterToolbar != null) {
            activity.stringsTab.stringFilterToolbar.setVisibility(showStrings ? View.VISIBLE : View.GONE);
        }

        if (activity.searchTab.searchTriggerBar != null) {
            activity.searchTab.searchTriggerBar.setVisibility(showSearch ? View.VISIBLE : View.GONE);
        }
        if (activity.searchTab.searchTriggerDiv != null) {
            activity.searchTab.searchTriggerDiv.setVisibility(showSearch ? View.VISIBLE : View.GONE);
        }
        if (activity.searchTab.searchStatusBar != null) {
            activity.searchTab.searchStatusBar.setVisibility(showSearch ? View.VISIBLE : View.GONE);
        }
        if (activity.searchTab.searchStatusDiv != null) {
            activity.searchTab.searchStatusDiv.setVisibility(showSearch ? View.VISIBLE : View.GONE);
        }
        if (activity.searchTab.searchResultsContainer != null) {
            activity.searchTab.searchResultsContainer.setVisibility(showSearch ? View.VISIBLE : View.GONE);
        }
        if (activity.searchTab.searchEmptyView != null) {
            activity.searchTab.searchEmptyView.setVisibility(View.GONE);
        }
        if (activity.searchTab.searchProgress != null && !showSearch) {
            activity.searchTab.searchProgress.setVisibility(View.GONE);
        }

        if (activity.structureTab.structureListContainer != null) {
            activity.structureTab.structureListContainer.setVisibility(showStructure ? View.VISIBLE : View.GONE);
        }
        if (activity.structureTab.structureEmptyView != null) {
            activity.structureTab.structureEmptyView.setVisibility(View.GONE);
        }

        if (showFunctions) {
            activity.rebuildFunctionList();
        } else if (showStrings) {
            activity.buildStringTabUi();
            if (activity.stringsTab.stringPane != null) {
                activity.stringsTab.stringPane.setVisibility(View.VISIBLE);
            }
            if (!activity.stringsTab.stringsBuilt && activity.elf != null) {
                activity.stringsTab.stringsBuilt = true;
                activity.extractStrings();
            } else if (activity.stringsTab.stringsBuilt && !activity.stringsTab.stringsScanning) {
                activity.rebuildStringList();
            }
        } else if (showSearch) {
            activity.buildSearchTabUi();
            if (activity.searchTab.searchTriggerBar != null) activity.searchTab.searchTriggerBar.setVisibility(View.VISIBLE);
            if (activity.searchTab.searchTriggerDiv != null) activity.searchTab.searchTriggerDiv.setVisibility(View.VISIBLE);
            if (activity.searchTab.searchStatusBar != null) activity.searchTab.searchStatusBar.setVisibility(View.VISIBLE);
            if (activity.searchTab.searchStatusDiv != null) activity.searchTab.searchStatusDiv.setVisibility(View.VISIBLE);
            activity.refreshSearchStatus();
            if (activity.searchTab.filteredSearchResults.isEmpty() && (activity.searchTab.currentSearchQuery == null || activity.searchTab.currentSearchQuery.isEmpty())) {
                if (activity.searchTab.searchResultsContainer != null) activity.searchTab.searchResultsContainer.setVisibility(View.GONE);
                if (activity.searchTab.searchEmptyView != null) {
                    activity.searchTab.searchEmptyView.setText(activity.getString(R.string.so_editor_search_empty));
                    activity.searchTab.searchEmptyView.setVisibility(View.VISIBLE);
                }
            } else {
                activity.renderSearchResults(activity.searchTab.filteredSearchResults);
            }
        } else if (showStructure) {
            activity.buildStructureTabUi();
            activity.renderStructureTab();
        } else {
            showPlaceholderTab(activity, position);
        }
    }

    void topDividerVisible(SOEditorActivity activity, boolean show) {
        // divider is added directly in root; find by index after activity.toolbar(0), tabs(1), search(2)
        // We manage visibility by toggling the view added at index 3.
        View v = getDividerAt(activity, 3);
        if (v != null) v.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    void bottomDividerVisible(SOEditorActivity activity, boolean show) {
        View v = getDividerAt(activity, 5);
        if (v != null) v.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    View getDividerAt(SOEditorActivity activity, int index) {
        ViewGroup parent = (ViewGroup) activity.toolbar.getParent();
        if (index >= 0 && index < parent.getChildCount()) {
            return parent.getChildAt(index);
        }
        return null;
    }

    void showPlaceholderTab(SOEditorActivity activity, int position) {
        if (activity.emptyView == null) return;
        activity.emptyView.setVisibility(View.GONE);
    }
}

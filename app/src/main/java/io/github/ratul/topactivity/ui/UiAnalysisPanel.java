package io.github.ratul.topactivity.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.content.ComponentCallbacks;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.WindowMetrics;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.slider.Slider;
import com.google.android.material.tabs.TabLayout;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.ratul.topactivity.analysis.UiAnalysis;
import io.github.ratul.topactivity.analysis.UiAnalysisEngine;
import io.github.ratul.topactivity.analysis.UiEventLog;
import io.github.ratul.topactivity.analysis.UiNode;
import io.github.ratul.topactivity.analysis.UiNodeLocator;
import io.github.ratul.topactivity.analysis.UiSnapshot;
import io.github.ratul.topactivity.analysis.UiSnapshotExporter;
import io.github.ratul.topactivity.analysis.UiText;
import io.github.ratul.topactivity.analysis.UiTreeFlattener;
import io.github.ratul.topactivity.manager.InspectOverlayManager;
import io.github.ratul.topactivity.services.AccessibilityMonitoringService;
import io.github.ratul.topactivity.utils.DatabaseUtil;
import io.github.ratul.topactivity.utils.UiAnalysisState;

/**
 * Floating UI Analysis panel with overview, tree, attributes, and issue views.
 */
public final class UiAnalysisPanel {

    private final InspectOverlayManager manager;
    private final Context context;
    private AlertDialog dialog;
    private boolean shown;
    private boolean dismissing;
    private boolean capturing;
    private boolean callbacksRegistered;
    private Window window;
    private int panelHeight;
    private int currentY;
    private int minY;
    private int maxY;
    private int dragSlop;
    private final ComponentCallbacks configCallbacks = new ComponentCallbacks() {
        @Override
        public void onConfigurationChanged(@NonNull Configuration newConfig) {
            if (!shown) return;
            calculatePanelGeometry();
            applyWindowAfterShow();
        }

        @Override
        public void onLowMemory() {
        }
    };

    private FrameLayout root;
    private MaterialCardView card;
    private TextView titleView;
    private TextView subtitleView;
    private MaterialButton refreshButton;
    private MaterialButton settingsButton;
    private LinearLayout transparencyPanel;
    private TextView transparencyValue;
    private int overlayTransparency;
    private MaterialButton attributesToggle;
    private LinearLayout attributesBody;
    private boolean attributesExpanded = true;
    private TabLayout tabLayout;
    private ViewPager2 pagePager;
    private final View[] pages = new View[4];
    private int currentTab = 0;
    private final List<String> favoriteAttributes = new ArrayList<>();

    private TextView valueNodes;
    private TextView valueDepth;
    private TextView valueClickable;
    private TextView valueIssues;
    private TextView overviewPackage;
    private TextView overviewClass;
    private TextView overviewSize;
    private TextView overviewDensity;
    private TextView overviewOrientation;
    private TextView overviewCaptured;
    private TextView overviewDuration;
    private TextView truncatedNotice;
    private TextView announcementSummary;
    private MaterialButton copyAnnouncementsButton;

    private EditText searchInput;
    private TextView searchError;
    private TextView treeCount;
    private RecyclerView treeList;
    private LinearLayoutManager treeLayoutManager;
    private TextView treeEmpty;
    private UiTreeAdapter treeAdapter;

    private ScrollView attributesScroll;
    private LinearLayout attributesGroups;
    private TextView attributesEmpty;
    private MaterialButton copyNodeButton;
    private MaterialButton copyXPathButton;
    private MaterialButton copyAppiumButton;
    private boolean showEmpty;

    private TextView issuesCount;
    private RecyclerView issuesList;
    private TextView issuesEmpty;
    private UiIssueAdapter issueAdapter;

    private TextView selectedText;
    private MaterialButton cycleButton;
    private MaterialButton parentButton;
    private MaterialButton previousButton;
    private MaterialButton nextButton;
    private MaterialButton childButton;
    private MaterialButton touchNodesButton;

    private UiSnapshot snapshot;
    private UiAnalysis analysis;
    private int selectedIndex = -1;
    private List<UiNode> candidates = Collections.emptyList();
    private int candidatePos;
    private String query = "";
    private boolean settingSearchText;
    private final Set<Integer> expanded = new HashSet<>();
    private final List<Integer> navigableIndices = new ArrayList<>();
    private final boolean accessibilityOverlay;

    public UiAnalysisPanel(Context baseContext, InspectOverlayManager manager) {
        this(baseContext, manager, true);
    }

    public UiAnalysisPanel(Context baseContext, InspectOverlayManager manager,
                           boolean allowAccessibilityOverlay) {
        this.manager = manager;
        Context app = baseContext.getApplicationContext();
        if (app == null) app = baseContext;
        Context themed = ThemeRegistry.overlayContext(app);
        WindowManager accessibilityWindowManager = null;
        if (allowAccessibilityOverlay) {
            AccessibilityMonitoringService overlayService =
                    AccessibilityMonitoringService.getInstance();
            if (overlayService != null) {
                accessibilityWindowManager = (WindowManager) overlayService
                        .getSystemService(Context.WINDOW_SERVICE);
            }
        }
        accessibilityOverlay = accessibilityWindowManager != null;
        Context dialogTheme = accessibilityOverlay
                ? wrapWindowManager(themed, accessibilityWindowManager) : themed;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(dialogTheme);
        this.context = builder.getContext();
        currentTab = DatabaseUtil.getUiAnalysisLastTab();
        favoriteAttributes.addAll(UiAnalysisState.parseFavorites(
                DatabaseUtil.getUiAnalysisFavoriteAttributes()));
        buildContent();
        builder.setView(root);
        dialog = builder.create();
        dialog.setCanceledOnTouchOutside(false);
        dialog.setCancelable(true);
        dialog.setOnCancelListener(d -> {
            if (!dismissing && manager != null) manager.onPanelMinimize();
        });
        window = dialog.getWindow();
        dragSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        configureWindowBeforeShow();
    }

    private static Context wrapWindowManager(Context base, final WindowManager windowManager) {
        return new ContextWrapper(base) {
            @Override
            public Object getSystemService(String name) {
                if (Context.WINDOW_SERVICE.equals(name)) return windowManager;
                return super.getSystemService(name);
            }
        };
    }

    public boolean isShowing() {
        return shown;
    }

    public void show(UiSnapshot snapshot, int selectedIndex, List<UiNode> candidates,
                     int candidatePos) {
        this.snapshot = snapshot;
        this.analysis = UiAnalysisEngine.analyze(snapshot);
        this.selectedIndex = selectedIndex;
        this.candidates = candidates == null ? Collections.emptyList() : new ArrayList<>(candidates);
        this.candidatePos = candidatePos;
        query = "";
        if (searchInput != null) {
            settingSearchText = true;
            searchInput.setText("");
            settingSearchText = false;
        }
        buildNavigableList();
        expanded.clear();
        expanded.addAll(UiTreeFlattener.defaultExpanded(snapshot));
        expandAncestors(selectedNode());
        bindAll();
        updateTransparencyViews();
        applyPanelTransparency();
        if (dialog != null && !dialog.isShowing()) dialog.show();
        shown = true;
        if (!callbacksRegistered) {
            try {
                context.registerComponentCallbacks(configCallbacks);
                callbacksRegistered = true;
            } catch (RuntimeException ignored) {
            }
        }
        applyWindowAfterShow();
        root.post(this::applyWindowAfterShow);
        scrollTreeToSelected();
        if (attributesScroll != null) attributesScroll.scrollTo(0, 0);
    }

    public void updateSelection(UiSnapshot snapshot, int selectedIndex, List<UiNode> candidates,
                                int candidatePos) {
        if (!shown || snapshot == null) return;
        boolean snapshotChanged = this.snapshot != snapshot;
        this.snapshot = snapshot;
        if (snapshotChanged) {
            this.analysis = UiAnalysisEngine.analyze(snapshot);
            this.capturing = false;
            if (refreshButton != null) refreshButton.setEnabled(true);
            buildNavigableList();
            expanded.clear();
            expanded.addAll(UiTreeFlattener.defaultExpanded(snapshot));
            updateHeader();
            updateOverview();
            updateIssues();
        }
        applySelection(selectedIndex, candidates, candidatePos, true, true);
    }

    public void clearSelection() {
        if (!shown) return;
        selectedIndex = -1;
        candidates = Collections.emptyList();
        candidatePos = 0;
        updateTreeRows();
        updateFooter();
        rebuildAttributes(true);
    }

    public void updateSnapshot(UiSnapshot snapshot, int selectedIndex) {
        if (!shown || snapshot == null) return;
        this.snapshot = snapshot;
        this.analysis = UiAnalysisEngine.analyze(snapshot);
        this.selectedIndex = selectedIndex;
        this.candidates = Collections.emptyList();
        this.candidatePos = 0;
        capturing = false;
        refreshButton.setEnabled(true);
        buildNavigableList();
        expanded.clear();
        expanded.addAll(UiTreeFlattener.defaultExpanded(snapshot));
        expandAncestors(selectedNode());
        bindAll();
        scrollTreeToSelected();
    }

    public void setCapturing(boolean capturing) {
        this.capturing = capturing;
        if (refreshButton != null) refreshButton.setEnabled(!capturing && shown);
        if (subtitleView != null) {
            if (capturing) subtitleView.setText(R.string.ui_analysis_subtitle_capturing);
            else updateHeader();
        }
    }

    public void dismissWindow() {
        if (dismissing) return;
        dismissing = true;
        shown = false;
        if (callbacksRegistered) {
            try {
                context.unregisterComponentCallbacks(configCallbacks);
            } catch (RuntimeException ignored) {
            }
            callbacksRegistered = false;
        }
        try {
            if (dialog != null && dialog.isShowing()) dialog.dismiss();
        } catch (RuntimeException ignored) {
        }
    }

    public void showFeedback(CharSequence message) {
        if (!shown || card == null || message == null) return;
        // Use Snackbar because feedback must anchor to the overlay dialog window.
        Snackbar.make(card, message, Snackbar.LENGTH_SHORT).show();
    }

    private void applySelection(int newIndex, List<UiNode> newCandidates, int newCandidatePos,
                                boolean revealTree, boolean resetAttributesScroll) {
        UiNode node = snapshot == null ? null : snapshot.nodeAt(newIndex);
        if (node == null) return;
        selectedIndex = newIndex;
        candidates = newCandidates == null ? Collections.emptyList() : new ArrayList<>(newCandidates);
        candidatePos = newCandidatePos;
        if (revealTree) expandAncestors(node);
        updateTreeRows();
        if (revealTree) scrollTreeToSelected();
        updateFooter();
        rebuildAttributes(resetAttributesScroll);
    }

    private void bindAll() {
        updateHeader();
        updateOverview();
        updateTreeRows();
        rebuildAttributes(true);
        updateIssues();
        updateFooter();
        selectTab(currentTab);
    }

    private void updateHeader() {
        if (subtitleView == null || snapshot == null) return;
        if (capturing) {
            subtitleView.setText(R.string.ui_analysis_subtitle_capturing);
            return;
        }
        String pkg = snapshot.packageName;
        if (UiText.isBlank(pkg)) pkg = context.getString(R.string.sidebar_layout_inspector);
        if (titleView != null) titleView.setText(pkg);
        String cls = UiText.shortClassName(snapshot.windowClass);
        if (cls.isEmpty()) cls = context.getString(android.R.string.unknownName);
        subtitleView.setText(cls);
    }

    private UiNode selectedNode() {
        if (snapshot == null) return null;
        return snapshot.nodeAt(selectedIndex);
    }

    private void buildNavigableList() {
        navigableIndices.clear();
        if (snapshot == null) return;
        for (UiNode node : snapshot.nodes()) {
            // The accessibility "visible to user" flag reads false while the
            // inspection overlay covers the screen, so use screen bounds.
            if (!node.bounds.isEmpty()) navigableIndices.add(node.index);
        }
    }

    private int navigablePosition(int nodeIndex) {
        for (int i = 0; i < navigableIndices.size(); i++) {
            if (navigableIndices.get(i) == nodeIndex) return i;
        }
        return -1;
    }

    private void expandAncestors(UiNode node) {
        if (node == null) return;
        UiNode current = node.parent;
        while (current != null) {
            expanded.add(current.index);
            current = current.parent;
        }
    }

    private void buildContent() {
        int pad = dp(4);
        root = new FrameLayout(context);
        root.setPaddingRelative(pad, pad, pad, pad);
        root.setBackgroundColor(Color.TRANSPARENT);
        root.setClickable(true);

        card = new MaterialCardView(context);
        card.setRadius(dp(22));
        card.setCardElevation(dp(8));
        card.setCardBackgroundColor(color(com.google.android.material.R.attr.colorSurfaceContainerHigh,
                color(com.google.android.material.R.attr.colorSurface, Color.DKGRAY)));
        card.setStrokeWidth(dp(1));
        card.setStrokeColor(color(com.google.android.material.R.attr.colorOutlineVariant, Color.GRAY));
        root.addView(card, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        card.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        View handle = new View(context);
        GradientDrawable handleBg = new GradientDrawable();
        handleBg.setCornerRadius(dp(2));
        handleBg.setColor(color(com.google.android.material.R.attr.colorOutlineVariant, Color.GRAY));
        handle.setBackground(handleBg);
        handle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams handleParams = new LinearLayout.LayoutParams(dp(36), dp(4));
        handleParams.gravity = Gravity.CENTER_HORIZONTAL;
        handleParams.topMargin = dp(6);
        handleParams.bottomMargin = dp(0);
        content.addView(handle, handleParams);

        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setMinimumHeight(dp(48));
        header.setPaddingRelative(dp(12), 0, dp(4), 0);

        ImageView titleIcon = new ImageView(context);
        titleIcon.setImageResource(R.drawable.ic_overlay_inspect);
        titleIcon.setImageTintList(ColorStateList.valueOf(color(
                com.google.android.material.R.attr.colorPrimary, Color.CYAN)));
        titleIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        titleIcon.setContentDescription(null);
        header.addView(titleIcon, new LinearLayout.LayoutParams(dp(22), dp(22)));

        LinearLayout titleBox = new LinearLayout(context);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams titleBoxParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleBoxParams.setMarginStart(dp(8));
        titleBoxParams.setMarginEnd(dp(4));

        titleView = makeText(context.getString(R.string.sidebar_layout_inspector),
                16f, com.google.android.material.R.attr.colorOnSurface, true);
        titleView.setMaxLines(1);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        subtitleView = makeText("", 11f,
                com.google.android.material.R.attr.colorOnSurfaceVariant, false);
        subtitleView.setMaxLines(1);
        subtitleView.setEllipsize(TextUtils.TruncateAt.END);
        titleBox.addView(titleView);
        titleBox.addView(subtitleView);
        header.addView(titleBox, titleBoxParams);

        refreshButton = makeCompactIconButton(R.drawable.baseline_refresh_24,
                R.string.ui_analysis_refresh);
        refreshButton.setOnClickListener(v -> {
            if (!capturing && manager != null) manager.requestRefresh();
        });
        header.addView(refreshButton, new LinearLayout.LayoutParams(dp(48), dp(48)));

        settingsButton = makeCompactIconButton(R.drawable.baseline_settings_24,
                R.string.ui_analysis_transparency_settings);
        settingsButton.setOnClickListener(v -> toggleTransparencyPanel());
        header.addView(settingsButton, new LinearLayout.LayoutParams(dp(48), dp(48)));

        MaterialButton minimizeButton = makeCompactIconButton(
                R.drawable.baseline_compress_24, R.string.ui_analysis_minimize);
        minimizeButton.setOnClickListener(v -> {
            if (manager != null) manager.onPanelMinimize();
        });
        header.addView(minimizeButton, new LinearLayout.LayoutParams(dp(48), dp(48)));

        MaterialButton closeButton = makeCompactIconButton(
                R.drawable.close_24px, R.string.ui_analysis_close_panel);
        closeButton.setOnClickListener(v -> {
            if (manager != null) manager.onPanelDone();
        });
        header.addView(closeButton, new LinearLayout.LayoutParams(dp(48), dp(48)));

        View.OnTouchListener dragListener = createDragListener();
        handle.setOnTouchListener(dragListener);
        header.setOnTouchListener(dragListener);
        content.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        buildTransparencyPanel(content);

        tabLayout = new TabLayout(context);
        tabLayout.setTabMode(TabLayout.MODE_FIXED);
        tabLayout.setTabGravity(TabLayout.GRAVITY_FILL);
        tabLayout.setSelectedTabIndicatorColor(color(
                com.google.android.material.R.attr.colorPrimary, Color.CYAN));
        tabLayout.setTabTextColors(
                color(com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY),
                color(com.google.android.material.R.attr.colorPrimary, Color.CYAN));
        tabLayout.setBackgroundColor(Color.TRANSPARENT);
        tabLayout.addTab(tabLayout.newTab().setText(R.string.ui_analysis_tab_overview));
        tabLayout.addTab(tabLayout.newTab().setText(R.string.ui_analysis_tab_nodes));
        tabLayout.addTab(tabLayout.newTab().setText(R.string.ui_analysis_tab_attributes));
        tabLayout.addTab(tabLayout.newTab().setText(R.string.ui_analysis_tab_issues));
        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                currentTab = tab.getPosition();
                showPage(currentTab);
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });
        content.addView(tabLayout, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        content.addView(makeDivider(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        FrameLayout contentFrame = new FrameLayout(context);
        content.addView(contentFrame, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        pagePager = new ViewPager2(context);
        pagePager.setOrientation(ViewPager2.ORIENTATION_HORIZONTAL);
        contentFrame.addView(pagePager, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        buildOverviewPage();
        buildTreePage();
        buildAttributesPage();
        buildIssuesPage();
        pagePager.setAdapter(new PagesAdapter());
        // Keep every page attached so each page keeps its own scroll state.
        pagePager.setOffscreenPageLimit(pages.length - 1);
        pagePager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                currentTab = UiAnalysisState.clampTab(position);
                DatabaseUtil.setUiAnalysisLastTab(currentTab);
                if (tabLayout == null || tabLayout.getSelectedTabPosition() == position) return;
                TabLayout.Tab tab = tabLayout.getTabAt(position);
                if (tab != null) tab.select();
            }
        });
        showPage(currentTab);

        content.addView(makeDivider(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout footer = new LinearLayout(context);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setPaddingRelative(dp(8), dp(2), dp(8), dp(2));

        LinearLayout selectedRow = new LinearLayout(context);
        selectedRow.setOrientation(LinearLayout.HORIZONTAL);
        selectedRow.setGravity(Gravity.CENTER_VERTICAL);
        selectedText = makeText(context.getString(R.string.ui_analysis_selected_none), 12f,
                com.google.android.material.R.attr.colorOnSurfaceVariant, false);
        selectedText.setMaxLines(2);
        selectedText.setEllipsize(TextUtils.TruncateAt.END);
        selectedText.setPaddingRelative(0, 0, 0, dp(2));
        selectedRow.addView(selectedText, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        cycleButton = makeCompactButton("", UiButtons.Variant.OUTLINED);
        cycleButton.setVisibility(View.GONE);
        cycleButton.setOnClickListener(v -> {
            if (manager != null) manager.cycleOverlappingCandidates();
        });
        LinearLayout.LayoutParams cycleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cycleParams.setMarginStart(dp(8));
        selectedRow.addView(cycleButton, cycleParams);
        footer.addView(selectedRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ResponsiveButtonBar navBar = UiButtons.createResponsiveBar(context, false);
        navBar.setPaddingRelative(0, 0, 0, 0);
        navBar.setGapsDp(6, 6);
        parentButton = makeCompactButton(R.string.ui_analysis_nav_parent,
                UiButtons.Variant.TONAL);
        parentButton.setContentDescription(context.getString(R.string.ui_analysis_parent_node));
        previousButton = makeCompactIconButton(R.drawable.ic_left_arrow_mt,
                R.string.ui_analysis_previous_node);
        nextButton = makeCompactIconButton(R.drawable.ic_right_arrow_mt,
                R.string.ui_analysis_next_node);
        childButton = makeCompactButton(R.string.ui_analysis_nav_children,
                UiButtons.Variant.TONAL);
        childButton.setContentDescription(context.getString(R.string.ui_analysis_child_node));
        touchNodesButton = makeCompactButton(R.string.ui_analysis_nav_touch_nodes,
                UiButtons.Variant.TONAL);
        parentButton.setOnClickListener(v -> navigateToParent());
        previousButton.setOnClickListener(v -> navigateStep(-1));
        nextButton.setOnClickListener(v -> navigateStep(1));
        childButton.setOnClickListener(v -> navigateToChild());
        touchNodesButton.setOnClickListener(v -> navigateToTouchNode());
        MaterialButton doneButton = makeCompactButton(R.string.ui_analysis_done,
                UiButtons.Variant.TONAL);
        doneButton.setOnClickListener(v -> {
            if (manager != null) manager.onPanelDone();
        });
        navBar.addView(parentButton);
        navBar.addView(previousButton);
        navBar.addView(nextButton);
        navBar.addView(childButton);
        navBar.addView(touchNodesButton);
        navBar.addView(doneButton);
        footer.addView(navBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        content.addView(footer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        applyFontRecursively(card);
    }

    private void buildTransparencyPanel(LinearLayout parent) {
        transparencyPanel = new LinearLayout(context);
        transparencyPanel.setOrientation(LinearLayout.VERTICAL);
        transparencyPanel.setPaddingRelative(dp(16), dp(4), dp(16), dp(6));
        transparencyPanel.setVisibility(View.GONE);

        LinearLayout labelRow = new LinearLayout(context);
        labelRow.setOrientation(LinearLayout.HORIZONTAL);
        labelRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = makeText(context.getString(R.string.ui_analysis_transparency),
                13f, com.google.android.material.R.attr.colorOnSurface, true);
        transparencyValue = makeText("", 13f,
                com.google.android.material.R.attr.colorPrimary, true);
        labelRow.addView(label, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        labelRow.addView(transparencyValue);
        transparencyPanel.addView(labelRow);

        overlayTransparency = DatabaseUtil.getUiAnalysisOverlayTransparency();
        Slider slider = MpFields.integerSlider(context,
                UiAnalysisState.OVERLAY_TRANSPARENCY_MIN,
                UiAnalysisState.OVERLAY_TRANSPARENCY_MAX,
                overlayTransparency, value -> {
                    overlayTransparency = value;
                    updateTransparencyViews();
                    applyPanelTransparency();
                    DatabaseUtil.setUiAnalysisOverlayTransparency(value);
                });
        slider.setContentDescription(context.getString(R.string.ui_analysis_transparency_slider));
        transparencyPanel.addView(slider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        parent.addView(transparencyPanel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void toggleTransparencyPanel() {
        if (transparencyPanel == null) return;
        boolean show = transparencyPanel.getVisibility() != View.VISIBLE;
        transparencyPanel.setVisibility(show ? View.VISIBLE : View.GONE);
        if (settingsButton != null) settingsButton.setSelected(show);
    }

    private void updateTransparencyViews() {
        if (transparencyValue == null) return;
        transparencyValue.setText(context.getString(R.string.ui_analysis_transparency_value,
                overlayTransparency));
    }

    private void applyPanelTransparency() {
        if (card == null) return;
        // Keep a small visible floor at 100% so the panel stays recoverable.
        card.setAlpha(Math.max(0.05f, UiAnalysisState.alphaForTransparency(overlayTransparency)));
    }

    private LinearLayout makeCollapsibleHeader(int titleRes) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(48));
        row.setPaddingRelative(dp(16), 0, dp(4), 0);

        String title = context.getString(titleRes);
        TextView label = makeText(title, 13f,
                com.google.android.material.R.attr.colorPrimary, true);
        row.addView(label, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        MaterialButton toggle = makeCompactIconButton(R.drawable.ic_arrow_up_mt, title);
        toggle.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
        toggle.setIconTint(ColorStateList.valueOf(color(
                com.google.android.material.R.attr.colorPrimary, Color.CYAN)));
        toggle.setOnClickListener(v -> {
            attributesExpanded = !attributesExpanded;
            applyAttributesExpanded();
        });
        attributesToggle = toggle;
        row.addView(toggle, new LinearLayout.LayoutParams(dp(48), dp(48)));
        return row;
    }

    private void applyAttributesExpanded() {
        if (attributesBody != null) {
            attributesBody.setVisibility(attributesExpanded ? View.VISIBLE : View.GONE);
        }
        if (attributesToggle != null) {
            attributesToggle.setIconResource(attributesExpanded
                    ? R.drawable.ic_arrow_up_mt : R.drawable.ic_arrow_down_mt);
            attributesToggle.setContentDescription(context.getString(
                    attributesExpanded ? R.string.ui_analysis_collapse_section
                            : R.string.ui_analysis_expand_section,
                    context.getString(R.string.ui_analysis_tab_attributes)));
        }
    }

    private void buildOverviewPage() {
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPaddingRelative(dp(16), dp(10), dp(16), dp(16));
        scroll.addView(box, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout firstRow = new LinearLayout(context);
        firstRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout secondRow = new LinearLayout(context);
        secondRow.setOrientation(LinearLayout.HORIZONTAL);
        valueNodes = addMetricCard(firstRow, R.string.ui_analysis_metric_nodes);
        valueDepth = addMetricCard(firstRow, R.string.ui_analysis_metric_depth);
        valueClickable = addMetricCard(secondRow, R.string.ui_analysis_metric_clickable);
        valueIssues = addMetricCard(secondRow, R.string.ui_analysis_metric_issues);
        box.addView(firstRow);
        LinearLayout.LayoutParams rowGap = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowGap.topMargin = dp(8);
        box.addView(secondRow, rowGap);

        TextView windowTitle = makeSectionTitle(R.string.ui_analysis_section_window);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = dp(16);
        titleParams.bottomMargin = dp(8);
        box.addView(windowTitle, titleParams);

        MaterialCardView windowCard = new MaterialCardView(context);
        windowCard.setCardBackgroundColor(color(
                com.google.android.material.R.attr.colorSurfaceContainer, Color.DKGRAY));
        windowCard.setRadius(dp(14));
        windowCard.setCardElevation(0f);
        windowCard.setStrokeWidth(0);
        LinearLayout windowRows = new LinearLayout(context);
        windowRows.setOrientation(LinearLayout.VERTICAL);
        windowRows.setPaddingRelative(dp(12), dp(8), dp(12), dp(8));
        windowCard.addView(windowRows, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        overviewPackage = addInfoRow(windowRows, R.string.view_package);
        overviewClass = addInfoRow(windowRows, R.string.ui_analysis_window_class);
        overviewSize = addInfoRow(windowRows, R.string.ui_analysis_window_size);
        overviewDensity = addInfoRow(windowRows, R.string.ui_analysis_window_density);
        overviewOrientation = addInfoRow(windowRows, R.string.ui_analysis_window_orientation);
        overviewCaptured = addInfoRow(windowRows, R.string.ui_analysis_window_captured);
        overviewDuration = addInfoRow(windowRows, R.string.ui_analysis_window_duration);
        truncatedNotice = makeText("", 12f,
                com.google.android.material.R.attr.colorError, false);
        truncatedNotice.setPaddingRelative(0, dp(6), 0, 0);
        windowRows.addView(truncatedNotice);
        box.addView(windowCard);

        TextView announcementTitle = makeSectionTitle(R.string.ui_analysis_section_announcements);
        LinearLayout.LayoutParams announcementTitleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        announcementTitleParams.topMargin = dp(16);
        announcementTitleParams.bottomMargin = dp(8);
        box.addView(announcementTitle, announcementTitleParams);

        MaterialCardView announcementCard = new MaterialCardView(context);
        announcementCard.setCardBackgroundColor(color(
                com.google.android.material.R.attr.colorSurfaceContainer, Color.DKGRAY));
        announcementCard.setRadius(dp(14));
        announcementCard.setCardElevation(0f);
        announcementCard.setStrokeWidth(0);
        LinearLayout announcementRows = new LinearLayout(context);
        announcementRows.setOrientation(LinearLayout.VERTICAL);
        announcementRows.setPaddingRelative(dp(12), dp(10), dp(12), dp(10));
        announcementCard.addView(announcementRows, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        announcementSummary = makeText(context.getString(R.string.ui_analysis_announcements_empty),
                12f, com.google.android.material.R.attr.colorOnSurfaceVariant, false);
        announcementSummary.setMaxLines(12);
        announcementSummary.setEllipsize(TextUtils.TruncateAt.END);
        announcementRows.addView(announcementSummary);
        copyAnnouncementsButton = makeCompactButton(
                R.string.ui_analysis_copy_announcements, UiButtons.Variant.OUTLINED);
        copyAnnouncementsButton.setOnClickListener(v -> copyAnnouncements());
        LinearLayout.LayoutParams copyAnnouncementParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        copyAnnouncementParams.topMargin = dp(8);
        announcementRows.addView(copyAnnouncementsButton, copyAnnouncementParams);
        box.addView(announcementCard);

        TextView exportTitle = makeSectionTitle(R.string.ui_analysis_section_export);
        LinearLayout.LayoutParams exportParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        exportParams.topMargin = dp(16);
        exportParams.bottomMargin = dp(6);
        box.addView(exportTitle, exportParams);

        ResponsiveButtonBar exportBar = UiButtons.createResponsiveBar(context, false);
        exportBar.setPaddingRelative(0, 0, 0, 0);
        exportBar.setGapsDp(6, 6);
        MaterialButton copyJson = makeCompactButton(R.string.ui_analysis_copy_json,
                UiButtons.Variant.OUTLINED);
        MaterialButton copyReport = makeCompactButton(R.string.ui_analysis_copy_report,
                UiButtons.Variant.OUTLINED);
        MaterialButton shareHtml = makeCompactButton(R.string.ui_analysis_share_html,
                UiButtons.Variant.OUTLINED);
        copyJson.setOnClickListener(v -> copyJson());
        copyReport.setOnClickListener(v -> copyReport());
        shareHtml.setOnClickListener(v -> shareHtmlReport());
        exportBar.addView(copyJson);
        exportBar.addView(copyReport);
        exportBar.addView(shareHtml);
        box.addView(exportBar);

        pages[0] = scroll;
    }

    private void buildTreePage() {
        LinearLayout page = new LinearLayout(context);
        page.setOrientation(LinearLayout.VERTICAL);

        LinearLayout searchBox = new LinearLayout(context);
        searchBox.setOrientation(LinearLayout.HORIZONTAL);
        searchBox.setGravity(Gravity.CENTER_VERTICAL);
        searchBox.setMinimumHeight(dp(44));
        GradientDrawable searchBg = new GradientDrawable();
        searchBg.setCornerRadius(dp(12));
        searchBg.setColor(color(com.google.android.material.R.attr.colorSurfaceContainerHighest,
                color(com.google.android.material.R.attr.colorSurfaceContainer, Color.DKGRAY)));
        searchBg.setStroke(dp(1), color(
                com.google.android.material.R.attr.colorOutlineVariant, Color.GRAY));
        searchBox.setBackground(searchBg);
        searchBox.setPaddingRelative(dp(12), 0, dp(8), 0);

        ImageView searchIcon = new ImageView(context);
        searchIcon.setImageResource(R.drawable.baseline_search_24);
        searchIcon.setImageTintList(ColorStateList.valueOf(color(
                com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY)));
        searchIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        searchBox.addView(searchIcon, new LinearLayout.LayoutParams(dp(18), dp(18)));

        searchInput = new EditText(context);
        searchInput.setSingleLine(true);
        searchInput.setInputType(InputType.TYPE_CLASS_TEXT);
        searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchInput.setGravity(Gravity.CENTER_VERTICAL);
        searchInput.setHint(R.string.ui_analysis_search_hint);
        searchInput.setHintTextColor(color(
                com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY));
        searchInput.setTextColor(color(
                com.google.android.material.R.attr.colorOnSurface, Color.WHITE));
        searchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        searchInput.setBackground(null);
        searchInput.setIncludeFontPadding(false);
        searchInput.setPaddingRelative(dp(8), 0, dp(4), 0);
        searchInput.setContentDescription(context.getString(R.string.ui_analysis_search_label));
        AppFont.applyTo(searchInput);
        searchBox.addView(searchInput, new LinearLayout.LayoutParams(0, dp(44), 1f));
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (settingSearchText) return;
                query = s == null ? "" : s.toString();
                updateTreeRows();
            }
        });
        LinearLayout.LayoutParams searchBoxParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        searchBoxParams.setMarginStart(dp(12));
        searchBoxParams.setMarginEnd(dp(12));
        searchBoxParams.topMargin = dp(8);
        searchBoxParams.bottomMargin = dp(2);
        page.addView(searchBox, searchBoxParams);

        searchError = makeText("", 11f,
                com.google.android.material.R.attr.colorError, false);
        searchError.setPaddingRelative(dp(14), 0, dp(14), dp(2));
        searchError.setVisibility(View.GONE);
        page.addView(searchError);

        treeCount = makeText("", 11f,
                com.google.android.material.R.attr.colorOnSurfaceVariant, false);
        treeCount.setPaddingRelative(dp(14), 0, dp(14), dp(4));
        page.addView(treeCount);

        FrameLayout listHolder = new FrameLayout(context);
        treeList = new RecyclerView(context);
        treeLayoutManager = new LinearLayoutManager(context);
        treeList.setLayoutManager(treeLayoutManager);
        treeAdapter = new UiTreeAdapter(context, new UiTreeAdapter.Listener() {
            @Override
            public void onNodeSelected(UiNode node) {
                selectNodeFromPanel(node, false, false);
            }

            @Override
            public void onNodeToggled(UiNode node) {
                if (expanded.contains(node.index)) expanded.remove(node.index);
                else expanded.add(node.index);
                updateTreeRows();
            }
        });
        treeList.setAdapter(treeAdapter);
        treeList.setItemAnimator(null);
        treeList.setClipToPadding(false);
        treeList.setPaddingRelative(0, 0, 0, dp(8));
        listHolder.addView(treeList, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        treeEmpty = makeText(context.getString(R.string.ui_analysis_no_nodes), 14f,
                com.google.android.material.R.attr.colorOnSurfaceVariant, false);
        treeEmpty.setGravity(Gravity.CENTER);
        treeEmpty.setPaddingRelative(dp(24), dp(24), dp(24), dp(24));
        treeEmpty.setVisibility(View.GONE);
        listHolder.addView(treeEmpty, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        page.addView(listHolder, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        pages[1] = page;
    }

    private void buildAttributesPage() {
        attributesScroll = new ScrollView(context);
        attributesScroll.setFillViewport(true);
        attributesScroll.setClipToPadding(false);
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPaddingRelative(0, dp(4), 0, dp(16));
        attributesScroll.addView(content, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        content.addView(makeCollapsibleHeader(R.string.ui_analysis_tab_attributes));
        attributesBody = new LinearLayout(context);
        attributesBody.setOrientation(LinearLayout.VERTICAL);
        content.addView(attributesBody, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ResponsiveButtonBar copyBar = UiButtons.createResponsiveBar(context, false);
        copyBar.setPaddingRelative(dp(12), dp(2), dp(12), 0);
        copyBar.setGapsDp(6, 6);
        copyNodeButton = makeCompactButton(R.string.ui_analysis_copy_node_json,
                UiButtons.Variant.OUTLINED);
        copyNodeButton.setOnClickListener(v -> copyNodeJson());
        copyXPathButton = makeCompactButton(R.string.ui_analysis_copy_xpath,
                UiButtons.Variant.OUTLINED);
        copyXPathButton.setOnClickListener(v -> copyXPath());
        copyAppiumButton = makeCompactButton(R.string.ui_analysis_copy_appium_python,
                UiButtons.Variant.OUTLINED);
        copyAppiumButton.setOnClickListener(v -> copyAppiumPython());
        copyBar.addView(copyNodeButton);
        copyBar.addView(copyXPathButton);
        copyBar.addView(copyAppiumButton);
        attributesBody.addView(copyBar);

        View emptyToggle = MpFields.switchControl(context,
                context.getString(R.string.ui_analysis_show_empty), false, checked -> {
                    showEmpty = checked;
                    rebuildAttributes(false);
                });
        emptyToggle.setPaddingRelative(dp(12), 0, dp(12), 0);
        attributesBody.addView(emptyToggle, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        attributesEmpty = makeText(context.getString(R.string.ui_analysis_attributes_empty),
                14f, com.google.android.material.R.attr.colorOnSurfaceVariant, false);
        attributesEmpty.setGravity(Gravity.CENTER);
        attributesEmpty.setPaddingRelative(dp(24), dp(24), dp(24), dp(24));
        attributesEmpty.setVisibility(View.GONE);
        attributesBody.addView(attributesEmpty);

        attributesGroups = new LinearLayout(context);
        attributesGroups.setOrientation(LinearLayout.VERTICAL);
        attributesBody.addView(attributesGroups, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        applyAttributesExpanded();

        pages[2] = attributesScroll;
    }

    private void buildIssuesPage() {
        LinearLayout page = new LinearLayout(context);
        page.setOrientation(LinearLayout.VERTICAL);
        issuesCount = makeText("", 13f,
                com.google.android.material.R.attr.colorOnSurfaceVariant, false);
        issuesCount.setPaddingRelative(dp(16), dp(10), dp(16), dp(4));
        page.addView(issuesCount);

        FrameLayout holder = new FrameLayout(context);
        issuesList = new RecyclerView(context);
        issuesList.setLayoutManager(new LinearLayoutManager(context));
        issueAdapter = new UiIssueAdapter(context, finding -> {
            if (snapshot == null) return;
            UiNode node = snapshot.nodeAt(finding.nodeIndex);
            if (node == null) return;
            selectNodeFromPanel(node, true, true);
        });
        issuesList.setAdapter(issueAdapter);
        issuesList.setClipToPadding(false);
        issuesList.setPaddingRelative(0, 0, 0, dp(8));
        holder.addView(issuesList, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        issuesEmpty = makeText(context.getString(R.string.ui_analysis_issues_empty), 14f,
                com.google.android.material.R.attr.colorOnSurfaceVariant, false);
        issuesEmpty.setGravity(Gravity.CENTER);
        issuesEmpty.setPaddingRelative(dp(24), dp(24), dp(24), dp(24));
        issuesEmpty.setVisibility(View.GONE);
        holder.addView(issuesEmpty, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        page.addView(holder, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        pages[3] = page;
    }

    private TextView addMetricCard(LinearLayout row, int labelRes) {
        MaterialCardView card = new MaterialCardView(context);
        card.setCardBackgroundColor(color(
                com.google.android.material.R.attr.colorSurfaceContainer, Color.DKGRAY));
        card.setRadius(dp(16));
        card.setCardElevation(0f);
        card.setStrokeWidth(0);
        LinearLayout inner = new LinearLayout(context);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPaddingRelative(dp(12), dp(10), dp(12), dp(10));
        TextView value = makeText("0", 22f,
                com.google.android.material.R.attr.colorOnSurface, true);
        TextView label = makeText(context.getString(labelRes), 12f,
                com.google.android.material.R.attr.colorOnSurfaceVariant, false);
        inner.addView(value);
        inner.addView(label);
        card.addView(inner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        params.setMarginStart(dp(4));
        params.setMarginEnd(dp(4));
        row.addView(card, params);
        return value;
    }

    private TextView addInfoRow(LinearLayout parent, int labelRes) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPaddingRelative(0, dp(6), 0, dp(6));
        TextView label = makeText(context.getString(labelRes), 11f,
                com.google.android.material.R.attr.colorOnSurfaceVariant, false);
        TextView value = makeText("", 14f,
                com.google.android.material.R.attr.colorOnSurface, false);
        row.addView(label);
        row.addView(value);
        parent.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return value;
    }

    private TextView makeSectionTitle(int textRes) {
        return makeText(context.getString(textRes), 14f,
                com.google.android.material.R.attr.colorPrimary, true);
    }

    private MaterialButton makeCompactButton(int textRes, UiButtons.Variant variant) {
        return makeCompactButton(context.getText(textRes), variant);
    }

    private MaterialButton makeCompactButton(CharSequence text, UiButtons.Variant variant) {
        MaterialButton button = UiButtons.create(context, text, variant);
        button.setAllCaps(false);
        button.setMinHeight(dp(40));
        button.setMinimumHeight(dp(40));
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setInsetTop(dp(2));
        button.setInsetBottom(dp(2));
        button.setPaddingRelative(dp(10), dp(2), dp(10), dp(2));
        button.setMaxLines(2);
        button.setEllipsize(TextUtils.TruncateAt.END);
        return button;
    }

    private MaterialButton makeCompactIconButton(int iconRes, int descRes) {
        return makeCompactIconButton(iconRes, context.getString(descRes));
    }

    private MaterialButton makeCompactIconButton(int iconRes, CharSequence contentDesc) {
        MaterialButton button = UiButtons.createIcon(context, iconRes, contentDesc);
        button.setMinWidth(dp(40));
        button.setMinimumWidth(dp(40));
        button.setMinHeight(dp(40));
        button.setMinimumHeight(dp(40));
        button.setIconSize(dp(20));
        return button;
    }

    private TextView makeText(CharSequence text, float sizeSp, int colorAttr, boolean bold) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        view.setTextColor(color(colorAttr, Color.LTGRAY));
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        AppFont.applyTo(view);
        return view;
    }

    private View makeDivider() {
        View divider = new View(context);
        divider.setBackgroundColor(color(
                com.google.android.material.R.attr.colorOutlineVariant, Color.GRAY));
        divider.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return divider;
    }

    private int color(int attr, int fallback) {
        return MaterialColors.getColor(context, attr, fallback);
    }

    private int dp(int value) {
        return UiButtons.dp(context, value);
    }

    private View.OnTouchListener createDragListener() {
        return new View.OnTouchListener() {
            private float downRawY;
            private int startY;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downRawY = event.getRawY();
                        startY = currentY;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int delta = Math.round(event.getRawY() - downRawY);
                        if (Math.abs(delta) > dragSlop) {
                            moveWindowTo(startY + delta);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        return true;
                    default:
                        return false;
                }
            }
        };
    }

    private void moveWindowTo(int newY) {
        int clamped = Math.max(minY, Math.min(maxY, newY));
        currentY = clamped;
        if (window == null) return;
        WindowManager.LayoutParams params = window.getAttributes();
        params.y = currentY;
        window.setAttributes(params);
    }

    private void configureWindowBeforeShow() {
        if (window == null) return;
        if (accessibilityOverlay) {
            // Added through the AccessibilityService's WindowManager token so
            // it does not hide the inspected app from getWindows().
            window.setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY);
        } else {
            window.setType(Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    : WindowManager.LayoutParams.TYPE_PHONE);
        }
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        calculatePanelGeometry();

        WindowManager.LayoutParams params = window.getAttributes();
        params.width = WindowManager.LayoutParams.MATCH_PARENT;
        params.height = panelHeight;
        params.x = 0;
        params.y = currentY;
        params.gravity = Gravity.TOP | Gravity.START;
        params.format = android.graphics.PixelFormat.TRANSLUCENT;
        window.setAttributes(params);
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, panelHeight);
    }

    private void calculatePanelGeometry() {
        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        int width = metrics.widthPixels;
        int height = metrics.heightPixels;
        WindowManager windowManager = (WindowManager) context.getSystemService(
                Context.WINDOW_SERVICE);
        if (windowManager != null) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    WindowMetrics windowMetrics = windowManager.getMaximumWindowMetrics();
                    Rect rect = windowMetrics.getBounds();
                    width = rect.width();
                    height = rect.height();
                } else {
                    DisplayMetrics real = new DisplayMetrics();
                    windowManager.getDefaultDisplay().getRealMetrics(real);
                    width = real.widthPixels;
                    height = real.heightPixels;
                }
            } catch (RuntimeException ignored) {
            }
        }
        int statusBar = systemDimen("status_bar_height");
        int navBar = systemDimen("navigation_bar_height");
        // Android 13 and later start overlay window coordinates below the status bar.
        int windowTop = Build.VERSION.SDK_INT > 32 ? statusBar : 0;
        int topLimit = windowTop + dp(2);
        int bottomLimit = height - navBar - dp(2);
        boolean landscape = width > height;
        int desired = Math.round(height * (landscape ? 0.88f : 0.80f));
        int maxHeight = Math.max(dp(120), bottomLimit - topLimit);
        int minHeight = Math.min(dp(260), maxHeight);
        panelHeight = Math.max(minHeight, Math.min(maxHeight, desired));
        minY = Math.max(0, topLimit - windowTop);
        maxY = Math.max(minY, bottomLimit - panelHeight - windowTop);
        currentY = maxY;
    }

    private void applyWindowAfterShow() {
        if (window == null) return;
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, panelHeight);
        WindowManager.LayoutParams params = window.getAttributes();
        params.width = WindowManager.LayoutParams.MATCH_PARENT;
        params.height = panelHeight;
        params.x = 0;
        params.y = currentY;
        params.gravity = Gravity.TOP | Gravity.START;
        window.setAttributes(params);
    }

    private int systemDimen(String name) {
        int id = context.getResources().getIdentifier(name, "dimen", "android");
        if (id <= 0) return 0;
        try {
            return context.getResources().getDimensionPixelSize(id);
        } catch (RuntimeException e) {
            return 0;
        }
    }

    private void applyFontRecursively(View view) {
        if (view instanceof TextView) AppFont.applyTo((TextView) view);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                applyFontRecursively(group.getChildAt(i));
            }
        }
    }

    private void selectTab(int index) {
        if (tabLayout == null || index < 0 || index >= tabLayout.getTabCount()) return;
        TabLayout.Tab tab = tabLayout.getTabAt(index);
        if (tab == null) return;
        if (tab.isSelected()) showPage(index);
        else tab.select();
    }

    private void showPage(int index) {
        currentTab = UiAnalysisState.clampTab(index);
        DatabaseUtil.setUiAnalysisLastTab(currentTab);
        if (tabLayout != null && tabLayout.getSelectedTabPosition() != currentTab) {
            TabLayout.Tab tab = tabLayout.getTabAt(currentTab);
            if (tab != null) tab.select();
        }
        if (pagePager != null && pagePager.getCurrentItem() != currentTab) {
            pagePager.setCurrentItem(currentTab, false);
        }
    }

    /**
     * Returns the four prebuilt pages. Every page stays attached, so a page
     * keeps its own scroll state while another page is visible.
     */
    private final class PagesAdapter extends RecyclerView.Adapter<PagesAdapter.PageHolder> {

        @Override
        public int getItemViewType(int position) {
            return position;
        }

        @NonNull
        @Override
        public PageHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View page = pages[viewType];
            // ViewPager2 rejects pages that do not fill the pager.
            page.setLayoutParams(new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            return new PageHolder(page);
        }

        @Override
        public void onBindViewHolder(@NonNull PageHolder holder, int position) {
        }

        @Override
        public int getItemCount() {
            return pages.length;
        }

        final class PageHolder extends RecyclerView.ViewHolder {
            PageHolder(@NonNull View itemView) {
                super(itemView);
            }
        }
    }

    private void updateOverview() {
        if (snapshot == null || analysis == null) return;
        valueNodes.setText(String.valueOf(analysis.metrics.totalNodes));
        valueDepth.setText(String.valueOf(analysis.metrics.maxDepth));
        valueClickable.setText(String.valueOf(analysis.metrics.clickableNodes));
        valueIssues.setText(String.valueOf(analysis.metrics.issueCount()));
        overviewPackage.setText(snapshot.packageName);
        overviewClass.setText(snapshot.windowClass);
        overviewSize.setText(context.getString(R.string.ui_analysis_size_px,
                snapshot.screenWidth, snapshot.screenHeight));
        overviewDensity.setText(context.getString(R.string.ui_analysis_density_format,
                snapshot.density));
        int orientationRes;
        if (snapshot.orientation == 1) orientationRes = R.string.ui_analysis_orientation_portrait;
        else if (snapshot.orientation == 2) orientationRes = R.string.ui_analysis_orientation_landscape;
        else orientationRes = R.string.ui_analysis_orientation_unknown;
        overviewOrientation.setText(orientationRes);
        overviewCaptured.setText(DateFormat.getTimeFormat(context)
                .format(new Date(snapshot.capturedAtMillis)));
        overviewDuration.setText(context.getString(R.string.ui_analysis_duration_ms,
                snapshot.captureDurationMs));
        if (snapshot.truncated) {
            truncatedNotice.setVisibility(View.VISIBLE);
            truncatedNotice.setText(context.getString(R.string.ui_analysis_truncated_notice,
                    snapshot.skippedChildren));
        } else {
            truncatedNotice.setVisibility(View.GONE);
        }
        updateAnnouncements();
    }

    private void updateAnnouncements() {
        if (announcementSummary == null || copyAnnouncementsButton == null) return;
        AccessibilityMonitoringService service = AccessibilityMonitoringService.getInstance();
        UiEventLog log = service == null ? null : service.getAnnouncementLog();
        List<UiEventLog.Entry> entries = log == null
                ? Collections.emptyList() : log.snapshot();
        if (entries.isEmpty()) {
            announcementSummary.setText(R.string.ui_analysis_announcements_empty);
            copyAnnouncementsButton.setEnabled(false);
            return;
        }
        copyAnnouncementsButton.setEnabled(true);
        StringBuilder out = new StringBuilder();
        int limit = Math.min(entries.size(), 6);
        for (int i = 0; i < limit; i++) {
            UiEventLog.Entry entry = entries.get(i);
            if (out.length() > 0) out.append('\n');
            String cls = UiText.shortClassName(entry.className);
            if (cls.isEmpty()) cls = context.getString(android.R.string.unknownName);
            out.append(context.getString(R.string.ui_analysis_announcement_format,
                    DateFormat.format("HH:mm:ss", entry.timestampMillis), cls,
                    UiText.preview(entry.text, 120)));
        }
        if (entries.size() > limit) {
            if (out.length() > 0) out.append('\n');
            out.append(context.getString(R.string.ui_analysis_announcements_more,
                    entries.size() - limit));
        }
        announcementSummary.setText(out.toString());
    }

    private void updateTreeRows() {
        if (snapshot == null || treeAdapter == null) return;
        UiTreeFlattener.Result result = UiTreeFlattener.flatten(snapshot, expanded, query);
        if (!UiText.isBlank(result.error)) {
            searchError.setVisibility(View.VISIBLE);
            searchError.setText(context.getString(R.string.ui_analysis_selector_error,
                    result.error));
            treeCount.setText(context.getString(R.string.ui_analysis_search_count, 0, 0));
            treeAdapter.setRows(result.rows, selectedIndex);
            treeEmpty.setVisibility(View.GONE);
            treeList.setVisibility(View.GONE);
            return;
        }
        searchError.setVisibility(View.GONE);
        treeAdapter.setRows(result.rows, selectedIndex);
        if (!UiText.isBlank(query)) {
            treeCount.setText(context.getString(R.string.ui_analysis_search_count,
                    result.matchCount, result.rows.size()));
        } else {
            treeCount.setText(context.getString(R.string.ui_analysis_tree_count,
                    result.rows.size(), snapshot.nodeCount()));
        }
        boolean empty = result.rows.isEmpty();
        treeEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        treeList.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    private void scrollTreeToSelected() {
        if (treeAdapter == null || treeList == null) return;
        int position = treeAdapter.rowPositionForNode(selectedIndex);
        if (position < 0) return;
        int offset = dp(8);
        treeList.post(() -> treeLayoutManager.scrollToPositionWithOffset(position, offset));
    }

    private void rebuildAttributes(boolean resetScroll) {
        if (attributesGroups == null) return;
        attributesGroups.removeAllViews();
        UiNode node = selectedNode();
        if (node == null || snapshot == null) {
            attributesEmpty.setVisibility(View.VISIBLE);
            setAttributeCopyEnabled(false);
            return;
        }
        attributesEmpty.setVisibility(View.GONE);
        setAttributeCopyEnabled(true);
        List<UiNodeAttributes.Group> groups = UiNodeAttributes.build(context, snapshot, node,
                showEmpty);
        LayoutInflater inflater = LayoutInflater.from(context);
        Map<String, UiNodeAttributes.Row> rowsByLabel = new LinkedHashMap<>();
        for (UiNodeAttributes.Group group : groups) {
            for (UiNodeAttributes.Row attr : group.rows) {
                rowsByLabel.putIfAbsent(attr.label, attr);
            }
        }
        List<UiNodeAttributes.Row> favoriteRows = new ArrayList<>();
        for (String label : favoriteAttributes) {
            UiNodeAttributes.Row attr = rowsByLabel.get(label);
            if (attr != null) favoriteRows.add(attr);
        }
        if (!favoriteRows.isEmpty()) {
            addAttributeGroupTitle(context.getString(R.string.ui_analysis_favorites));
            for (UiNodeAttributes.Row attr : favoriteRows) addAttributeRow(attr, inflater);
        }
        for (UiNodeAttributes.Group group : groups) {
            addAttributeGroupTitle(group.title);
            for (UiNodeAttributes.Row attr : group.rows) addAttributeRow(attr, inflater);
        }
        if (resetScroll && attributesScroll != null) {
            attributesScroll.post(() -> attributesScroll.scrollTo(0, 0));
        }
    }

    private void addAttributeGroupTitle(CharSequence title) {
        TextView groupTitle = makeText(title, 13f,
                com.google.android.material.R.attr.colorPrimary, true);
        groupTitle.setPaddingRelative(dp(16), dp(12), dp(16), dp(4));
        attributesGroups.addView(groupTitle);
    }

    private void addAttributeRow(UiNodeAttributes.Row attr, LayoutInflater inflater) {
        View row = inflater.inflate(R.layout.item_ui_analysis_info_row,
                attributesGroups, false);
        TextView label = row.findViewById(R.id.ui_info_label);
        TextView value = row.findViewById(R.id.ui_info_value);
        label.setText(attr.label);
        AppFont.applyTo(label);
        value.setText(attr.value);
        AppFont.applyTo(value);
        value.setMaxLines(12);
        value.setEllipsize(TextUtils.TruncateAt.END);

        boolean favorite = favoriteAttributes.contains(attr.label);
        MaterialButton star = UiButtons.createIcon(context,
                favorite ? R.drawable.ic_starred : R.drawable.ic_star,
                context.getString(favorite
                                ? R.string.ui_analysis_remove_favorite
                                : R.string.ui_analysis_add_favorite,
                        attr.label));
        star.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
        star.setIconTint(ColorStateList.valueOf(color(favorite
                        ? com.google.android.material.R.attr.colorPrimary
                        : com.google.android.material.R.attr.colorOnSurfaceVariant,
                Color.GRAY)));
        star.setOnClickListener(v -> toggleFavorite(attr.label));
        LinearLayout.LayoutParams starParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        starParams.setMarginStart(dp(4));
        ((ViewGroup) row).addView(star, starParams);

        MaterialButton copy = UiButtons.createIcon(context,
                R.drawable.baseline_content_copy_24,
                R.string.ui_analysis_copy_value);
        copy.setContentDescription(context.getString(R.string.ui_analysis_copy_field,
                attr.label));
        copy.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
        copy.setOnClickListener(v -> copyToClipboard(attr.value,
                R.string.ui_analysis_copied_value));
        LinearLayout.LayoutParams copyParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        copyParams.setMarginStart(dp(4));
        ((ViewGroup) row).addView(copy, copyParams);
        attributesGroups.addView(row);
    }

    private void toggleFavorite(String label) {
        UiAnalysisState.toggleFavorite(favoriteAttributes, label);
        DatabaseUtil.setUiAnalysisFavoriteAttributes(
                UiAnalysisState.formatFavorites(favoriteAttributes));
        int scrollY = attributesScroll == null ? 0 : attributesScroll.getScrollY();
        rebuildAttributes(false);
        if (attributesScroll != null) {
            attributesScroll.post(() -> attributesScroll.scrollTo(0, scrollY));
        }
    }

    private void updateIssues() {
        if (issuesCount == null || analysis == null) return;
        issuesCount.setText(context.getString(R.string.ui_analysis_issues_count,
                analysis.findings.size()));
        issueAdapter.submit(snapshot, analysis.findings);
        boolean empty = analysis.findings.isEmpty();
        issuesEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        issuesList.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    private void updateFooter() {
        if (selectedText == null) return;
        UiNode node = selectedNode();
        if (node == null) {
            selectedText.setText(R.string.ui_analysis_selected_none);
            cycleButton.setVisibility(View.GONE);
            parentButton.setEnabled(false);
            previousButton.setEnabled(false);
            nextButton.setEnabled(false);
            childButton.setEnabled(false);
            if (touchNodesButton != null) touchNodesButton.setEnabled(false);
            return;
        }
        String meta = context.getString(R.string.ui_analysis_selected_path,
                node.index, node.depth);
        String label = UiText.shortClassName(node.className);
        if (label.isEmpty()) label = context.getString(android.R.string.unknownName);
        if (!UiText.isBlank(node.text)) {
            label = context.getString(R.string.ui_analysis_tree_subtitle_format, label,
                    "\"" + UiText.preview(node.text, 32) + "\"");
        } else if (!UiText.isBlank(node.contentDescription)) {
            label = context.getString(R.string.ui_analysis_tree_subtitle_format, label,
                    "\"" + UiText.preview(node.contentDescription, 32) + "\"");
        }
        selectedText.setText(context.getString(R.string.ui_analysis_tree_subtitle_format,
                meta, label));
        if (candidates.size() > 1) {
            cycleButton.setVisibility(View.VISIBLE);
            cycleButton.setText(context.getString(R.string.ui_analysis_candidates_format,
                    candidatePos + 1, candidates.size()));
            cycleButton.setContentDescription(context.getString(
                    R.string.ui_analysis_candidates_desc, candidatePos + 1, candidates.size()));
        } else {
            cycleButton.setVisibility(View.GONE);
        }
        parentButton.setEnabled(node.parent != null);
        childButton.setEnabled(node.hasChildren());
        if (touchNodesButton != null) touchNodesButton.setEnabled(hasTouchNode());
        int navPos = navigablePosition(node.index);
        previousButton.setEnabled(navPos > 0);
        nextButton.setEnabled(navPos >= 0 && navPos + 1 < navigableIndices.size());
    }

    private boolean isTouchNode(UiNode node) {
        if (node == null) return false;
        return node.clickable || node.longClickable || node.focusable || node.scrollable
                || node.checkable || node.editable || node.contextClickable
                || !node.actions.isEmpty();
    }

    private boolean hasTouchNode() {
        if (snapshot == null) return false;
        for (int nodeIndex : navigableIndices) {
            if (isTouchNode(snapshot.nodeAt(nodeIndex))) return true;
        }
        return false;
    }

    private void selectNodeFromPanel(UiNode node, boolean revealTree, boolean switchToAttributes) {
        if (!shown || snapshot == null || node == null) return;
        if (manager != null) manager.onPanelNodeSelected(node);
        applySelection(node.index, Collections.emptyList(), 0, revealTree, true);
        if (switchToAttributes) selectTab(2);
    }

    private void navigateToParent() {
        UiNode node = selectedNode();
        if (node == null || node.parent == null) return;
        selectNodeFromPanel(node.parent, true, false);
    }

    private void navigateToChild() {
        UiNode node = selectedNode();
        if (node == null || !node.hasChildren()) return;
        selectNodeFromPanel(node.child(0), true, false);
    }

    private void navigateStep(int direction) {
        UiNode node = selectedNode();
        if (node == null) return;
        int pos = navigablePosition(node.index);
        if (pos < 0) return;
        int target = pos + direction;
        if (target < 0 || target >= navigableIndices.size()) return;
        UiNode next = snapshot.nodeAt(navigableIndices.get(target));
        if (next != null) selectNodeFromPanel(next, true, false);
    }

    private void navigateToTouchNode() {
        if (snapshot == null || navigableIndices.isEmpty()) return;
        UiNode current = selectedNode();
        int pos = current == null ? -1 : navigablePosition(current.index);
        int size = navigableIndices.size();
        for (int step = 1; step <= size; step++) {
            int index = pos < 0 ? step - 1 : (pos + step) % size;
            UiNode candidate = snapshot.nodeAt(navigableIndices.get(index));
            if (!isTouchNode(candidate)) continue;
            if (current != null && candidate.index == current.index) return;
            selectNodeFromPanel(candidate, true, false);
            return;
        }
    }

    private void copyJson() {
        if (snapshot == null || analysis == null) return;
        copyToClipboard(UiSnapshotExporter.toJson(snapshot, analysis),
                R.string.ui_analysis_copied_json);
    }

    private void copyReport() {
        if (snapshot == null || analysis == null) return;
        copyToClipboard(UiSnapshotExporter.toTextReport(snapshot, analysis),
                R.string.ui_analysis_copied_report);
    }

    private void setAttributeCopyEnabled(boolean enabled) {
        if (copyNodeButton != null) copyNodeButton.setEnabled(enabled);
        if (copyXPathButton != null) copyXPathButton.setEnabled(enabled);
        if (copyAppiumButton != null) copyAppiumButton.setEnabled(enabled);
    }

    private void copyNodeJson() {
        UiNode node = selectedNode();
        if (node == null || snapshot == null) return;
        copyToClipboard(UiSnapshotExporter.nodeToJson(snapshot, node),
                R.string.ui_analysis_copied_node);
    }

    private void copyXPath() {
        UiNode node = selectedNode();
        if (node == null || snapshot == null) return;
        copyToClipboard(UiNodeLocator.toXPath(snapshot, node),
                R.string.ui_analysis_copied_xpath);
    }

    private void copyAppiumPython() {
        UiNode node = selectedNode();
        if (node == null || snapshot == null) return;
        copyToClipboard(UiNodeLocator.toAppiumPython(snapshot, node),
                R.string.ui_analysis_copied_appium_python);
    }

    private void copyAnnouncements() {
        AccessibilityMonitoringService service = AccessibilityMonitoringService.getInstance();
        UiEventLog log = service == null ? null : service.getAnnouncementLog();
        if (log == null || log.size() == 0) {
            showFeedback(context.getString(R.string.ui_analysis_announcements_empty));
            return;
        }
        copyToClipboard(log.formatPlain(), R.string.ui_analysis_copied_announcements);
    }

    private void shareHtmlReport() {
        if (snapshot == null || analysis == null) return;
        final UiSnapshot exportSnapshot = snapshot;
        final UiAnalysis exportAnalysis = analysis;
        final Context app = context.getApplicationContext() == null
                ? context : context.getApplicationContext();
        showFeedback(context.getString(R.string.ui_analysis_sharing_html));
        AppExecutors.io().execute(() -> {
            try {
                File dir = new File(app.getCacheDir(), "ui-analysis-reports");
                if (!dir.exists() && !dir.mkdirs()) {
                    throw new java.io.IOException("Could not create report directory");
                }
                long now = System.currentTimeMillis();
                File[] oldFiles = dir.listFiles();
                if (oldFiles != null) {
                    for (File old : oldFiles) {
                        if (old.isFile() && now - old.lastModified() > 7L * 24L * 60L * 60L * 1000L) {
                            //noinspection ResultOfMethodCallIgnored
                            old.delete();
                        }
                    }
                }
                File report = new File(dir,
                        "ui-analysis-" + exportSnapshot.capturedAtMillis + ".html");
                byte[] bytes = UiSnapshotExporter.toHtml(exportSnapshot, exportAnalysis)
                        .getBytes(StandardCharsets.UTF_8);
                try (FileOutputStream output = new FileOutputStream(report)) {
                    output.write(bytes);
                }
                Uri uri = FileProvider.getUriForFile(app,
                        app.getPackageName() + ".provider", report);
                Intent send = new Intent(Intent.ACTION_SEND);
                send.setType("text/html");
                send.putExtra(Intent.EXTRA_STREAM, uri);
                send.putExtra(Intent.EXTRA_SUBJECT, app.getString(
                        R.string.ui_analysis_share_subject_format, exportSnapshot.packageName));
                send.setClipData(ClipData.newUri(app.getContentResolver(),
                        "UI Analysis report", uri));
                send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | Intent.FLAG_ACTIVITY_NEW_TASK);
                Intent chooser = Intent.createChooser(send,
                        app.getString(R.string.ui_analysis_share_html));
                chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                app.startActivity(chooser);
            } catch (Exception e) {
                AppExecutors.mainHandler().post(() -> showFeedback(
                        context.getString(R.string.ui_analysis_share_failed)));
            }
        });
    }

    private void copyToClipboard(String text, int feedbackRes) {
        try {
            ClipboardManager clipboard = (ClipboardManager) context.getSystemService(
                    Context.CLIPBOARD_SERVICE);
            if (clipboard == null) {
                showFeedback(context.getString(R.string.ui_analysis_copy_failed));
                return;
            }
            clipboard.setPrimaryClip(ClipData.newPlainText(
                    context.getString(R.string.sidebar_layout_inspector), text));
            showFeedback(context.getString(feedbackRes));
        } catch (Exception e) {
            showFeedback(context.getString(R.string.ui_analysis_copy_failed));
        }
    }
}

package io.github.abdurazaaqmohammed.ui.files.settings;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.navigation.NavigationBarView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.feature.files.SettingsController;
import io.github.abdurazaaqmohammed.feature.files.SettingsSearchController;
import io.github.abdurazaaqmohammed.feature.files.UnifiedSettingsFastScroller;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.SettingsPageScaffold;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * Settings in two layouts over the same five page layouts:
 *
 * <ul>
 *   <li><b>Tabbed</b> (default): one page per bottom-navigation tab in a
 *       ViewPager2, each page keeping its own ScrollView.</li>
 *   <li><b>Unified</b>: the same pages stacked into one scrolling page with a
 *       header per page. Page XML is reused verbatim (only the per-page
 *       ScrollView root is dropped), so the two modes can never drift apart.</li>
 * </ul>
 *
 * <p>Switching modes is a General-page toggle persisted in preferences; the
 * activity recreates itself so every page rebinds from the same preferences
 * and in-flight drafts persist through the usual {@code onPause} path. The
 * floating search bar is present in both modes and filters across all pages.
 */
public class MainSettingsActivity extends BaseActivity {

    /** Preference for the single-page layout. Absent/false keeps the tabs (the default); true uses the unified page. */
    public static final String PREF_UNIFIED_LAYOUT = "settings_unified_layout";
    private static final String STATE_SEARCH_QUERY = "settings_search_query";
    private static final String STATE_UNIFIED_SCROLL = "settings_unified_scroll";

    /** One layout per bottom-navigation tab, in menu order. */
    private static final int[] PAGE_LAYOUTS = {
            R.layout.settings_page_files,
            R.layout.settings_page_root,
            R.layout.settings_page_general,
            R.layout.settings_page_behavior,
            R.layout.settings_page_other,
    };

    /** Page order on the unified page: General first, then the tab order. */
    private static final int[] UNIFIED_ORDER = {2, 0, 1, 3, 4};

    /** Tab index shown on open (General, the middle tab). */
    private static final int DEFAULT_TAB = 2;

    private static final String[] TAB_THEME_KEYS = {"tab.files", "tab.root", "tab.general", "tab.behavior", "tab.other"};
    private static final int[] TAB_TITLE_RES = {
            R.string.files, R.string.root, R.string.general, R.string.behavior, R.string.other};

    private boolean unifiedMode;
    private SettingsController controller;
    private SettingsSearchController searchController;
    private SettingsController.ViewFinder viewFinder;

    private ViewPager2 pager;
    private BottomNavigationView nav;
    private NestedScrollView unifiedScroll;
    private LinearLayout unifiedSections;
    private UnifiedSettingsFastScroller unifiedFastScroller;
    private final List<View> pages = new ArrayList<>();
    private final View[] inflatedPages = new View[PAGE_LAYOUTS.length];
    private final boolean[] pageAttached = new boolean[PAGE_LAYOUTS.length];
    private boolean syncingFromPager;

    private MaterialToolbar toolbar;
    private View searchContainer;
    private ImageButton searchAction;
    private EditText searchInput;
    private ImageButton searchClear;
    private TextView searchCount;
    private View searchEmpty;
    private OnBackPressedCallback clearSearchBack;
    private int[] lastMatchesByIndex = new int[0];
    private int lastTotalMatches;
    private int touchSlop;
    private boolean searchExpanded;
    private int currentTabIndex = DEFAULT_TAB;

    private Consumer<ActivityResult> pendingExternalSetting;
    private final ActivityResultLauncher<Intent> externalSettingLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                Consumer<ActivityResult> cb = pendingExternalSetting;
                pendingExternalSetting = null;
                if (cb != null) {
                    try {
                        cb.accept(result);
                    } catch (Exception ignored) {
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        io.github.abdurazaaqmohammed.feature.system.ToolShortcuts.syncPinnedShortcutsWithTheme(
                this, io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry.currentEpoch());

        AppSettingsPrefsPort prefs = ServiceLocator.get().appSettingsPrefs();
        unifiedMode = prefs.getBoolean(PREF_UNIFIED_LAYOUT, false);
        touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();

        // The content frame hosts the pages and the no-results overlay.
        FrameLayout contentFrame = new FrameLayout(this);
        if (unifiedMode) {
            unifiedScroll = new NestedScrollView(this);
            unifiedScroll.setFillViewport(true);
            unifiedScroll.setClipToPadding(false);
            unifiedSections = new LinearLayout(this);
            unifiedSections.setOrientation(LinearLayout.VERTICAL);
            int bottomPad = Math.round(16 * getResources().getDisplayMetrics().density);
            unifiedSections.setPadding(0, 0, 0, bottomPad);
            unifiedScroll.addView(unifiedSections, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            contentFrame.addView(unifiedScroll, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            pager = new ViewPager2(this);
            pager.setId(R.id.settingsPager);
            VerticalFirstPagerHost pagerHost = new VerticalFirstPagerHost(this, pager, touchSlop);
            pagerHost.addView(pager, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            contentFrame.addView(pagerHost, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.addView(contentFrame, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        if (!unifiedMode) {
            nav = new BottomNavigationView(this);
            nav.setId(R.id.settingsBottomNav);
            nav.setLabelVisibilityMode(NavigationBarView.LABEL_VISIBILITY_LABELED);
            nav.setBackgroundResource(R.drawable.bg_bottom_bar_surface);
            nav.setElevation(0f);
            nav.inflateMenu(R.menu.settings_bottom_nav);
            body.addView(nav, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        SettingsPageScaffold scaffold = SettingsPageScaffold.bind(
                this, getString(R.string.settings), body);
        scaffold.root().setId(R.id.settingsActivityRoot);
        scaffold.actions().setVisibility(View.GONE);
        toolbar = scaffold.toolbar();
        toolbar.setId(R.id.settingsToolbar);
        toolbar.setBackgroundResource(R.drawable.bg_top_bar_surface);
        toolbar.setNavigationIcon(R.drawable.ic_back);
        toolbar.setNavigationIconTint(scaffold.onSurfaceColor());
        toolbar.setNavigationContentDescription(
                androidx.appcompat.R.string.abc_action_bar_up_description);
        toolbar.setNavigationOnClickListener(v -> {
            if (searchExpanded) collapseSearch();
            else finish();
        });

        installToolbarSearch(toolbar, contentFrame, scaffold.onSurfaceColor());

        MainActivity host = resolveHost();
        controller = new SettingsController(this, host, this::launchExternalSetting);
        searchController = new SettingsSearchController();
        searchController.setListener(this::onSearchResults);

        if (unifiedMode) {
            setupUnified();
            unifiedFastScroller = new UnifiedSettingsFastScroller(
                    contentFrame, unifiedScroll, unifiedSections);
        } else {
            setupTabs(prefs);
        }
        setupSearchInput();

        // Restore an in-flight search (mode toggle / theme-change recreation):
        // setting the text re-runs the filter and, in tab mode, the jump to
        // the first matching tab. Scroll position only matters with no query.
        if (savedInstanceState != null) {
            String query = savedInstanceState.getString(STATE_SEARCH_QUERY, "");
            if (!TextUtils.isEmpty(query)) {
                expandSearch(false);
                searchInput.setText(query);
            } else if (unifiedMode && unifiedScroll != null) {
                int scrollY = savedInstanceState.getInt(STATE_UNIFIED_SCROLL, 0);
                if (scrollY > 0) {
                    final int y = scrollY;
                    // Wait for the first layout: scrolling before the content
                    // is measured would clamp to a zero scroll range.
                    unifiedScroll.getViewTreeObserver().addOnGlobalLayoutListener(
                            new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                                @Override
                                public void onGlobalLayout() {
                                    unifiedScroll.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                                    unifiedScroll.scrollTo(0, y);
                                }
                            });
                }
            }
        }
    }

    // ------------------------------------------------------------------ tabs

    private void setupTabs(AppSettingsPrefsPort prefs) {
        for (int i = 0; i < PAGE_LAYOUTS.length; i++) {
            FrameLayout placeholder = new FrameLayout(this);
            placeholder.setLayoutParams(new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            pages.add(placeholder);
        }
        viewFinder = new MultiRootView(pages);
        pager.setAdapter(new PagesAdapter());
        // Each page is one statically wired container, so no page may ever be
        // recycled and rebound: keep every container attached while inflating
        // page XML lazily (visible tab immediately, remaining tabs staggered).
        pager.setOffscreenPageLimit(PAGE_LAYOUTS.length - 1);

        for (int i = 0; i < TAB_THEME_KEYS.length; i++) {
            var item = nav.getMenu().getItem(i);
            item.setTitle(ThemeRegistry.packLabel(this, TAB_THEME_KEYS[i], item.getTitle()));
        }
        nav.setOnItemSelectedListener(item -> {
            if (syncingFromPager) return true;
            for (int i = 0; i < nav.getMenu().size(); i++) {
                if (nav.getMenu().getItem(i).getItemId() == item.getItemId()) {
                    ensurePageAttached(i);
                    pager.setCurrentItem(i, true);
                    break;
                }
            }
            return true;
        });
        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                if (position < 0 || position >= nav.getMenu().size()) return;
                currentTabIndex = position;
                ensurePageAttached(position);
                syncingFromPager = true;
                nav.getMenu().getItem(position).setChecked(true);
                syncingFromPager = false;
                updateToolbarTitle();
                refreshSearchEmptyVisibility();
            }
        });

        // "_v2": the tab order changed once, so old saved indices are stale.
        int last = prefs.getInt("main_settings_tab_v2", DEFAULT_TAB);
        int initialTab = Math.max(0, Math.min(last, PAGE_LAYOUTS.length - 1));
        currentTabIndex = initialTab;
        syncingFromPager = true;
        nav.getMenu().getItem(initialTab).setChecked(true);
        syncingFromPager = false;
        pager.setCurrentItem(initialTab, false);
        updateToolbarTitle();

        ensurePageAttached(initialTab);
        scheduleRemainingPages(initialTab);
    }

    // --------------------------------------------------------------- unified

    private void setupUnified() {
        viewFinder = new SingleRootView(unifiedSections);
        for (int pageIndex : UNIFIED_ORDER) {
            LinearLayout section = new LinearLayout(this);
            section.setOrientation(LinearLayout.VERTICAL);
            section.addView(makeSectionHeader(pageIndex), new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            View content = inflatePageContent(pageIndex);
            section.addView(content, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            unifiedSections.addView(section, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            inflatedPages[pageIndex] = content;
            pageAttached[pageIndex] = true;
            controller.attachPage(pageIndex, new SingleRootView(content));
            wireSwitchRowClicks(content);
            registerSection(pageIndex, content, section);
            if (pageIndex == DEFAULT_TAB) bindLayoutToggle(content);
        }
        updateToolbarTitle();
    }

    /**
     * Inflates a page layout for the unified page: the page's own ScrollView
     * root is dropped and its content column is reused as-is, so both modes
     * render exactly the same settings definitions.
     */
    private View inflatePageContent(int pageIndex) {
        View root = getLayoutInflater().inflate(PAGE_LAYOUTS[pageIndex], null, false);
        if (root instanceof ViewGroup group && group.getChildCount() > 0) {
            View content = group.getChildAt(0);
            group.removeView(content);
            int bottomPad = Math.round(4 * getResources().getDisplayMetrics().density);
            content.setPaddingRelative(
                    content.getPaddingStart(), 0, content.getPaddingEnd(), bottomPad);
            content.setLayoutParams(new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return content;
        }
        return root;
    }

    private TextView makeSectionHeader(int pageIndex) {
        TextView header = new TextView(this);
        header.setText(tabTitle(pageIndex));
        header.setTextAppearance(R.style.TextAppearance_MPManager_TitleMedium);
        header.setTextSize(18f);
        header.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        int color = MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOnSurface, header.getCurrentTextColor());
        header.setTextColor(color);
        AppFont.applyTo(header);
        float density = getResources().getDisplayMetrics().density;
        int topDp = pageIndex == UNIFIED_ORDER[0] ? 12 : 16;
        header.setPaddingRelative(Math.round(16 * density), Math.round(topDp * density),
                Math.round(16 * density), Math.round(8 * density));
        header.setTag("section_header");
        return header;
    }

    private CharSequence tabTitle(int pageIndex) {
        String fallback = getString(TAB_TITLE_RES[pageIndex]);
        CharSequence labeled = ThemeRegistry.packLabel(this, TAB_THEME_KEYS[pageIndex], fallback);
        return labeled != null ? labeled : fallback;
    }

    // ------------------------------------------------------------ page wiring

    private void ensurePageAttached(int index) {
        if (index < 0 || index >= PAGE_LAYOUTS.length) return;
        View inflated = inflatedPages[index];
        if (inflated == null) {
            FrameLayout container = (FrameLayout) pages.get(index);
            inflated = getLayoutInflater().inflate(PAGE_LAYOUTS[index], container, false);
            container.addView(inflated);
            inflatedPages[index] = inflated;
        }
        if (!pageAttached[index] && controller != null) {
            pageAttached[index] = true;
            controller.attachPage(index, new SingleRootView(inflated));
            wireSwitchRowClicks(inflated);
            registerSection(index, inflated, null);
            if (inflated instanceof ScrollView scrollView) {
                attachDragDismissKeyboard(scrollView);
            }
            if (index == DEFAULT_TAB) bindLayoutToggle(inflated);
            // A page attached late (staggered tabs) must obey an active query.
            if (searchController != null && searchController.isActive()) {
                searchController.reapply();
            }
        }
    }

    /** Make the full row toggle a standalone MaterialSwitch when no listener exists. */
    private void wireSwitchRowClicks(@Nullable View root) {
        if (root == null) return;
        if (root instanceof MaterialSwitch sw && TextUtils.isEmpty(sw.getText())) {
            if (sw.getParent() instanceof LinearLayout row
                    && !row.hasOnClickListeners() && !row.isClickable()
                    && !isInsideSettingsRow(row)) {
                android.util.TypedValue ripple = new android.util.TypedValue();
                getTheme().resolveAttribute(
                        androidx.appcompat.R.attr.selectableItemBackground, ripple, true);
                row.setBackgroundResource(ripple.resourceId);
                row.setClickable(true);
                row.setFocusable(true);
                row.setOnClickListener(v -> {
                    if (sw.isEnabled()) sw.toggle();
                });
            }
            return;
        }
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                wireSwitchRowClicks(group.getChildAt(i));
            }
        }
    }

    private static boolean isInsideSettingsRow(View view) {
        ViewParent parent = view.getParent();
        for (int depth = 0; depth < 3 && parent instanceof View p; depth++) {
            if (p.getTag(R.id.mp_settings_row_holder) != null) return true;
            parent = p.getParent();
        }
        return false;
    }

    private void ensureAllPagesAttached() {
        if (unifiedMode) return;
        for (int i = 0; i < PAGE_LAYOUTS.length; i++) {
            ensurePageAttached(i);
        }
    }

    /** Registers a page with search; its content column holds the cards. */
    private void registerSection(int pageIndex, View pageRoot, @Nullable View hideRoot) {
        View content = pageRoot;
        if (!unifiedMode && pageRoot instanceof ViewGroup group && group.getChildCount() > 0
                && group.getChildAt(0) instanceof ViewGroup) {
            content = group.getChildAt(0);
        }
        if (content instanceof ViewGroup contentGroup && searchController != null) {
            searchController.addSection(new SettingsSearchController.Section(
                    pageIndex, tabTitle(pageIndex).toString(), contentGroup, hideRoot));
            searchController.watchHierarchy(contentGroup);
        }
    }

    /** Disable pager drags once a gesture trends vertical. */
    private static final class VerticalFirstPagerHost extends FrameLayout {
        private final ViewPager2 pager;
        private final int touchSlop;
        private float downX;
        private float downY;
        private boolean decided;

        VerticalFirstPagerHost(android.content.Context context, ViewPager2 pager, int touchSlop) {
            super(context);
            this.pager = pager;
            this.touchSlop = touchSlop;
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN -> {
                    downX = ev.getX();
                    downY = ev.getY();
                    decided = false;
                    pager.setUserInputEnabled(true);
                }
                case MotionEvent.ACTION_MOVE -> {
                    if (!decided) {
                        float dx = Math.abs(ev.getX() - downX);
                        float dy = Math.abs(ev.getY() - downY);
                        if (Math.hypot(dx, dy) > touchSlop) {
                            decided = true;
                            if (dy > dx * 0.55f) {
                                pager.setUserInputEnabled(false);
                            }
                        }
                    }
                }
                case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    decided = false;
                    pager.setUserInputEnabled(true);
                }
            }
            return super.onInterceptTouchEvent(ev);
        }
    }

    private void scheduleRemainingPages(int initialTab) {
        final int[] order = new int[PAGE_LAYOUTS.length - 1];
        int k = 0;
        for (int i = 0; i < PAGE_LAYOUTS.length; i++) {
            if (i != initialTab) order[k++] = i;
        }
        final int[] step = {0};
        Runnable next = new Runnable() {
            @Override
            public void run() {
                if (isFinishing() || isDestroyed()) return;
                while (step[0] < order.length && pageAttached[order[step[0]]]) {
                    step[0]++;
                }
                if (step[0] < order.length) {
                    ensurePageAttached(order[step[0]++]);
                    if (pager != null && step[0] < order.length) pager.post(this);
                }
            }
        };
        if (pager != null) pager.post(next);
    }

    /**
     * The layout switch lives on the General page, so it is bound whichever
     * mode attached that page first. Flipping it persists the choice and
     * recreates the activity; drafts persist through onPause as usual, and
     * the search query / scroll offset ride along in the saved state.
     */
    private void bindLayoutToggle(View generalRoot) {
        View toggle = generalRoot.findViewById(R.id.settingsLayoutToggle);
        if (!(toggle instanceof MaterialSwitch layoutSwitch)) return;
        layoutSwitch.setChecked(unifiedMode);
        layoutSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked == unifiedMode) return;
            AppSettingsPrefsPort prefs = ServiceLocator.get().appSettingsPrefs();
            if (!isChecked) {
                // Land back on General, where the switch lives (single atomic prefs commit).
                prefs.putBooleanAndInt(PREF_UNIFIED_LAYOUT, false, "main_settings_tab_v2", DEFAULT_TAB);
            } else {
                prefs.putBoolean(PREF_UNIFIED_LAYOUT, true);
            }
            if (controller != null && viewFinder != null) {
                controller.persist(viewFinder);
            }
            recreate();
        });
    }

    // ----------------------------------------------------------------- search

    private void updateToolbarTitle() {
        if (toolbar == null) return;
        if (searchExpanded) {
            toolbar.setTitle("");
        } else if (unifiedMode) {
            toolbar.setTitle(R.string.settings);
        } else {
            toolbar.setTitle(tabTitle(currentTabIndex));
        }
    }

    private void installToolbarSearch(MaterialToolbar targetToolbar,
                                      FrameLayout contentFrame,
                                      int onSurfaceColor) {
        searchAction = new ImageButton(this);
        searchAction.setImageResource(R.drawable.baseline_search_24);
        searchAction.setContentDescription(getString(R.string.search_settings));
        searchAction.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        searchAction.setImageTintList(ColorStateList.valueOf(onSurfaceColor));
        int iconPad = UiButtons.dimen(this, R.dimen.mp_space_md_sm);
        searchAction.setPadding(iconPad, iconPad, iconPad, iconPad);
        android.util.TypedValue ripple = new android.util.TypedValue();
        getTheme().resolveAttribute(
                androidx.appcompat.R.attr.selectableItemBackgroundBorderless, ripple, true);
        searchAction.setBackgroundResource(ripple.resourceId);
        int touchSize = UiButtons.dimen(this, R.dimen.mp_touch_target);
        MaterialToolbar.LayoutParams actionParams = new MaterialToolbar.LayoutParams(
                touchSize, touchSize, Gravity.END | Gravity.CENTER_VERTICAL);
        targetToolbar.addView(searchAction, actionParams);
        searchAction.setOnClickListener(v -> expandSearch(true));

        View inlineSearch = LayoutInflater.from(this)
                .inflate(R.layout.settings_search_bar, targetToolbar, false);
        MaterialToolbar.LayoutParams searchParams = new MaterialToolbar.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        targetToolbar.addView(inlineSearch, searchParams);

        searchContainer = inlineSearch.findViewById(R.id.settingsSearchCard);
        searchInput = inlineSearch.findViewById(R.id.settingsSearchInput);
        searchCount = inlineSearch.findViewById(R.id.settingsSearchCount);
        searchClear = inlineSearch.findViewById(R.id.settingsSearchClear);
        AppFont.applyTo(searchInput);
        AppFont.applyTo(searchCount);
        searchContainer.setVisibility(View.GONE);

        searchEmpty = makeNoResultsView();
        FrameLayout.LayoutParams emptyParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        emptyParams.gravity = Gravity.CENTER;
        contentFrame.addView(searchEmpty, emptyParams);
    }

    private void expandSearch(boolean showIme) {
        if (searchExpanded) return;
        searchExpanded = true;
        searchAction.setVisibility(View.GONE);
        searchContainer.setVisibility(View.VISIBLE);
        updateToolbarTitle();
        if (clearSearchBack != null) clearSearchBack.setEnabled(true);
        ensureAllPagesAttached();
        if (showIme) {
            searchInput.requestFocus();
            searchInput.post(() -> showKeyboard(searchInput));
        }
    }

    private void collapseSearch() {
        if (!searchExpanded) return;
        searchExpanded = false;
        if (!TextUtils.isEmpty(searchInput.getText())) {
            searchInput.setText("");
        }
        searchInput.clearFocus();
        hideKeyboard(searchInput);
        searchContainer.setVisibility(View.GONE);
        searchAction.setVisibility(View.VISIBLE);
        updateToolbarTitle();
        if (clearSearchBack != null) clearSearchBack.setEnabled(false);
    }

    private View makeNoResultsView() {
        LinearLayout empty = new LinearLayout(this);
        empty.setOrientation(LinearLayout.VERTICAL);
        empty.setGravity(Gravity.CENTER_HORIZONTAL);
        float density = getResources().getDisplayMetrics().density;
        int pad = Math.round(24 * density);
        empty.setPadding(pad, pad, pad, pad);

        int variant = MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF757575);
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.baseline_search_24);
        icon.setImageTintList(ColorStateList.valueOf(variant));
        icon.setAlpha(0.45f);
        int iconSize = Math.round(40 * density);
        empty.addView(icon, new LinearLayout.LayoutParams(iconSize, iconSize));

        TextView message = new TextView(this);
        message.setText(R.string.settings_no_results);
        message.setTextColor(variant);
        message.setTextSize(15f);
        AppFont.applyTo(message);
        LinearLayout.LayoutParams messageParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        messageParams.topMargin = Math.round(12 * density);
        empty.addView(message, messageParams);

        empty.setVisibility(View.GONE);
        return empty;
    }

    private void setupSearchInput() {
        clearSearchBack = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                collapseSearch();
            }
        };
        getOnBackPressedDispatcher().addCallback(this, clearSearchBack);

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                String query = s == null ? "" : s.toString();
                boolean hasQuery = !TextUtils.isEmpty(query.trim());
                searchClear.setVisibility(TextUtils.isEmpty(query) ? View.GONE : View.VISIBLE);
                clearSearchBack.setEnabled(searchExpanded || hasQuery);
                // Searching spans every tab, so pages must all be attached
                // before filtering (they normally attach a frame later anyway).
                ensureAllPagesAttached();
                if (searchController != null) searchController.filter(query);
                scrollContentToTop();
            }
        });

        searchInput.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) ensureAllPagesAttached();
        });

        searchClear.setOnClickListener(v -> {
            searchInput.setText("");
            searchInput.requestFocus();
        });

        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                v.clearFocus();
                hideKeyboard(v);
                return true;
            }
            return false;
        });

        if (unifiedMode && unifiedScroll != null) {
            attachDragDismissKeyboard(unifiedScroll);
        }
    }

    /** Dragging the page while the keyboard is up dismisses it (keeps the query). */
    private void attachDragDismissKeyboard(View scrollView) {
        final float[] touchDownY = {0f};
        scrollView.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                touchDownY[0] = event.getY();
            } else if (action == MotionEvent.ACTION_MOVE && searchInput != null
                    && searchInput.hasFocus()
                    && Math.abs(event.getY() - touchDownY[0]) > touchSlop) {
                searchInput.clearFocus();
                hideKeyboard(searchInput);
            }
            return false;
        });
    }

    private void onSearchResults(String query, int totalMatches, int[] matchesByIndex) {
        boolean active = !query.isEmpty();
        lastMatchesByIndex = matchesByIndex;
        lastTotalMatches = totalMatches;
        if (searchCount != null) {
            if (active && totalMatches > 0) {
                searchCount.setText(String.valueOf(totalMatches));
                searchCount.setVisibility(View.VISIBLE);
            } else {
                searchCount.setVisibility(View.GONE);
            }
        }
        refreshSearchEmptyVisibility();
        if (unifiedFastScroller != null) {
            unifiedFastScroller.invalidateSections();
        }
        if (unifiedMode || nav == null || pager == null) return;

        // Badges show where the remaining matches live; the pager jumps to
        // the first matching tab when the current tab has none.
        for (int i = 0; i < nav.getMenu().size(); i++) {
            int itemId = nav.getMenu().getItem(i).getItemId();
            int count = i < matchesByIndex.length ? matchesByIndex[i] : 0;
            if (active && count > 0) {
                nav.getOrCreateBadge(itemId).setNumber(count);
            } else {
                nav.removeBadge(itemId);
            }
        }
        if (active && totalMatches > 0) {
            int current = pager.getCurrentItem();
            int currentCount = current < matchesByIndex.length ? matchesByIndex[current] : 0;
            if (currentCount == 0) {
                for (int i = 0; i < matchesByIndex.length && i < PAGE_LAYOUTS.length; i++) {
                    if (matchesByIndex[i] > 0) {
                        pager.setCurrentItem(i, true);
                        View page = inflatedPages[i];
                        if (page instanceof ScrollView scrollView) {
                            scrollView.post(() -> scrollView.scrollTo(0, 0));
                        }
                        break;
                    }
                }
            }
        }
    }

    /**
     * "No matching settings" shows when nothing matches anywhere, and in tab
     * mode also on a tab with no matches of its own (the badges above the
     * bottom navigation show which tabs do have matches).
     */
    private void refreshSearchEmptyVisibility() {
        if (searchEmpty == null) return;
        boolean active = searchController != null && searchController.isActive();
        boolean show = active && lastTotalMatches == 0;
        if (active && !unifiedMode && pager != null) {
            int current = pager.getCurrentItem();
            int currentCount = current < lastMatchesByIndex.length
                    ? lastMatchesByIndex[current] : 0;
            show = currentCount == 0;
        }
        searchEmpty.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void scrollContentToTop() {
        if (unifiedMode) {
            if (unifiedScroll != null) unifiedScroll.scrollTo(0, 0);
        } else if (pager != null) {
            int current = pager.getCurrentItem();
            if (current >= 0 && current < inflatedPages.length
                    && inflatedPages[current] instanceof ScrollView scrollView) {
                scrollView.scrollTo(0, 0);
            }
        }
    }

    private void showKeyboard(View v) {
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        if (imm != null) {
            imm.showSoftInput(v, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    private void hideKeyboard(View v) {
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        if (imm != null) {
            imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
        }
    }

    private static final class SingleRootView implements SettingsController.ViewFinder {
        private final View root;

        SingleRootView(View root) {
            this.root = root;
        }

        @Nullable
        @Override
        public <T extends View> T findViewById(int id) {
            return root.findViewById(id);
        }
    }

    /**
     * Looks views up across every page, since the sections live inside the
     * ViewPager2 instead of one inflated layout.
     */
        private record MultiRootView(List<View> pages) implements SettingsController.ViewFinder {

        @Nullable
            @Override
            public <T extends View> T findViewById(int id) {
                for (View page : pages) {
                    T v = page.findViewById(id);
                    if (v != null) return v;
                }
                return null;
            }
        }

    private final class PagesAdapter extends RecyclerView.Adapter<PagesAdapter.PageHolder> {

        /**
         * The static page for each position. onCreateViewHolder receives a
         * view type, not a position — without this override every holder
         * would be handed page 0's already-attached view.
         */
        @Override
        public int getItemViewType(int position) {
            return position;
        }

        @NonNull
        @Override
        public PageHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new PageHolder(pages.get(viewType));
        }

        @Override
        public void onBindViewHolder(@NonNull PageHolder holder, int position) {
        }

        @Override
        public int getItemCount() {
            return pages.size();
        }

        static final class PageHolder extends RecyclerView.ViewHolder {
            PageHolder(@NonNull View itemView) {
                super(itemView);
            }
        }
    }

    private MainActivity resolveHost() {
        MainActivity host = MainActivity.current();
        return host != null && !host.isFinishing() && !host.isDestroyed() ? host : null;
    }

    private void launchExternalSetting(Intent intent, Consumer<ActivityResult> callback) {
        try {
            pendingExternalSetting = callback;
            externalSettingLauncher.launch(intent);
        } catch (Exception ignored) {
            pendingExternalSetting = null;
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        // Drafts also persist from onPause, but a recreation that relaunches
        // an already-paused activity (e.g. an external prompt over Settings,
        // then a config/theme relaunch) never re-runs onPause, so in-flight
        // edits would be lost. Saving here too is idempotent.
        if (controller != null && viewFinder != null) {
            controller.persist(viewFinder);
        }
        if (searchInput != null) {
            outState.putString(STATE_SEARCH_QUERY, searchInput.getText().toString());
        }
        if (unifiedScroll != null) {
            outState.putInt(STATE_UNIFIED_SCROLL, unifiedScroll.getScrollY());
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (controller != null && viewFinder != null) {
            controller.persist(viewFinder);
        }
        if (pager != null) {
            ServiceLocator.get().appSettingsPrefs()
                    .putInt("main_settings_tab_v2", pager.getCurrentItem());
        }
    }

    @Override
    protected void onDestroy() {
        if (unifiedFastScroller != null) {
            unifiedFastScroller.detach();
            unifiedFastScroller = null;
        }
        super.onDestroy();
    }
}

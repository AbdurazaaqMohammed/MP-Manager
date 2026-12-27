package io.github.abdurazaaqmohammed.re.apk;

import io.github.abdurazaaqmohammed.feature.apk.ApkEditorSwitcher;

import io.github.abdurazaaqmohammed.domain.editor.arsc.ArscDataLoader;
import io.github.abdurazaaqmohammed.domain.editor.arsc.ArscDataPort;
import io.github.abdurazaaqmohammed.re.apk.ArscQuerier;
import io.github.abdurazaaqmohammed.re.apk.ArscTextActivity;
import io.github.abdurazaaqmohammed.re.apk.ArscTreeAdapter;

import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.ui.common.util.InvalidRegexDialog;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.ui.common.util.SearchHistoryDropdown;
import io.github.abdurazaaqmohammed.app.ServiceLocator;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.views.MyDrawerLayout;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.container.SpecTypePair;
import com.reandroid.arsc.model.ResourceEntry;
import com.reandroid.arsc.value.Entry;
import com.reandroid.arsc.value.ValueType;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.re.translation.TranslationExportDialog;
import io.github.abdurazaaqmohammed.ui.UiFields;
import io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.codehasan.colorpicker.extensions.Extensions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

public class ArscEditorPlusActivity extends BaseActivity {

    public static final String MODE_PLUS = "plus";
    public static final String MODE_EDITOR = "editor";
    public static final String MODE_TRANSLATE = "translate";
    public static final String MODE_QUERIER = "querier";


    static {
        ArscDataLoader.register(ArscData.LOADER);
    }

    // Legacy in-package querier reads activity.data as the concrete session type.
    ArscData data;
    String mode = MODE_PLUS;
    boolean dirty = false;
    private long dirtyVersion;
    boolean batchRemove = false;
    boolean savedThisSession = false;
    private String sourceFilePath;

    private MaterialToolbar toolbar;
    private TabLayout tabs;
    private ViewPager2 pager;
    static final int REQ_TEXT = 1757;
    private ArscTreeAdapter explorerAdapter;
    private RecyclerView explorerRv;
    private RecyclerView historyRv;
    private HistoryAdapter historyAdapter;
    private TextView searchInfo;
    private RecyclerView searchResultsRv;
    private SearchAdapter searchAdapter;
    private String lastSearchQuery = "";
    private String lastSearchType = "XML";
    private String lastSearchPath = "";
    private boolean lastSearchSubfolders = true;
    private boolean lastMatchCase = false;
    private boolean lastIsRegex = false;
    private RecyclerView stringsRv;
    private StringsAdapter stringsAdapter;
    private TextView stringsApplyBtn;
    private String stringsFilterQuery = "";
    private boolean stringsMatchCase;
    private boolean stringsRegex;
    private boolean stringsExact;
    private View explorerPage;
    private View historyPage;
    private View searchPage;
    private View stringsPage;
    private LinearLayout batchBar;
    private TextView batchLabel;
    private MyDrawerLayout drawerLayout;
    private MaterialToolbar drawerToolbar;
    private ApkEditorSwitcher.Target dexSwitchTarget;
    /** Registered once in buildShell(); building it on a click would hit the STARTED-state rule. */
    private TranslationExportDialog translationExportDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Restore the strings filter from the last session so it applies to
        // the freshly loaded strings, not only after re-opening the dialog.
        SharedPreferences bootPrefs = getSharedPreferences("search_prefs", MODE_PRIVATE);
        stringsFilterQuery = bootPrefs.getString("arsc_strings_filter_query", stringsFilterQuery);
        stringsMatchCase = bootPrefs.getBoolean("arsc_strings_filter_case", stringsMatchCase);
        stringsRegex = bootPrefs.getBoolean("arsc_strings_filter_regex", stringsRegex);
        stringsExact = bootPrefs.getBoolean("arsc_strings_filter_exact", stringsExact);
        mode = getIntent().getStringExtra("arscMode");
        if (mode == null) mode = MODE_PLUS;
        String path = getIntent().getStringExtra("path");
        String apkPath = getIntent().getStringExtra("apkPath");
        String entryPath = getIntent().getStringExtra("zipEntryPath");
        sourceFilePath = getIntent().getStringExtra("sourceFilePath");
        if (path == null) {
            finish();
            return;
        }
        String name = new File(path).getName();
        buildShell(name);
        ParkedArscPlusState parked = takeParkedState(ParkedArscPlusState.class);
        if (parked != null && parked.data != null) {
            data = (ArscData) parked.data;
            dirty = parked.dirty;
            batchRemove = parked.batchRemove;
            savedThisSession = parked.savedThisSession;
            if (parked.lastSearchQuery != null) lastSearchQuery = parked.lastSearchQuery;
            if (parked.lastSearchType != null) lastSearchType = parked.lastSearchType;
            if (parked.lastSearchPath != null) lastSearchPath = parked.lastSearchPath;
            lastSearchSubfolders = parked.lastSearchSubfolders;
            lastMatchCase = parked.lastMatchCase;
            lastIsRegex = parked.lastIsRegex;
            if (parked.stringsFilterQuery != null) stringsFilterQuery = parked.stringsFilterQuery;
            stringsMatchCase = parked.stringsMatchCase;
            stringsRegex = parked.stringsRegex;
            stringsExact = parked.stringsExact;
            if (dirty) markDirty();
            else toolbar.setSubtitle(name);
            rebuildTree();
            refreshStrings();
            historyAdapter.refresh();
            if (pager != null && parked.selectedTab >= 0) {
                pager.setCurrentItem(parked.selectedTab, false);
            }
        } else {
            loadAsync(new File(path), apkPath == null ? null : new File(apkPath), entryPath);
        }
        final File initialArscFile = new File(path);
        final File initialApkFile = (data != null && data.apkFile() != null)
                ? data.apkFile()
                : (apkPath == null ? null : new File(apkPath));
        final Intent launchIntent = getIntent();
        AppExecutors.io().execute(() -> {
            ApkEditorSwitcher.Target target = ApkEditorSwitcher.resolveDexFromArsc(
                    launchIntent, initialArscFile, initialApkFile);
            if (target != null) {
                AppExecutors.runOnUiIfAlive(ArscEditorPlusActivity.this, () -> enableDexSwitchDrawer(target));
            }
        });
    }

    private void buildShell(String fileName) {
        FrameLayout root = new FrameLayout(this);
        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        toolbar = new MaterialToolbar(this);
        toolbar.setTitle(modeTitle());
        toolbar.setSubtitle(fileName);
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationOnClickListener(v -> onBackPressed());
        Menu menu = toolbar.getMenu();
        menu.add(0, R.id.arsc_menu_save, 0, "Save").setIcon(R.drawable.save_24px).setShowAsAction(1);
        menu.add(0, R.id.arsc_menu_more, 0, "More").setIcon(R.drawable.baseline_more_vert_24).setShowAsAction(1);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.arsc_menu_save) {
                saveNow();
                return true;
            }
            showMainMenu();
            return true;
        });
        PopupMenus.installOverflowButtonLongClick(toolbar, this::minimizeThis);
        main.addView(toolbar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        tabs = new TabLayout(this);
        main.addView(tabs, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        explorerPage = buildExplorerPage();
        historyPage = buildHistoryPage();
        searchPage = buildSearchPage();
        stringsPage = buildStringsPage();
        pager = new ViewPager2(this);
        pager.setOffscreenPageLimit(3);
        pager.setAdapter(new PagesAdapter(Arrays.asList(explorerPage, historyPage, searchPage, stringsPage)));
        main.addView(pager, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        String[] titles = {getString(R.string.explorer), getString(R.string.history_tab), getString(R.string.search_tab), getString(R.string.strings_tab)};
        new TabLayoutMediator(tabs, pager, (tab, position) -> tab.setText(titles[position])).attach();
        batchBar = new LinearLayout(this);
        batchBar.setOrientation(LinearLayout.HORIZONTAL);
        batchBar.setGravity(Gravity.CENTER_VERTICAL);
        int pad = dp(8);
        batchBar.setPadding(pad, pad, pad, pad);
        batchBar.setVisibility(View.GONE);
        MaterialButton batchCancel = UiButtons.createIcon(
                this, R.drawable.ic_close, android.R.string.cancel);
        batchCancel.setOnClickListener(v -> exitBatchMode());
        MaterialButton batchSelect = UiButtons.createIcon(
                this, R.drawable.baseline_select_all_24, R.string.menu_select_all);
        batchSelect.setOnClickListener(v -> {
            explorerAdapter.selectAll(true);
            updateBatchLabel();
        });
        batchLabel = new TextView(this);
        batchLabel.setTextSize(14);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        labelParams.leftMargin = pad;
        MaterialButton batchGo = UiButtons.create(
                this, R.string.save, R.drawable.baseline_check_circle_24, UiButtons.Variant.TONAL);
        UiButtons.configureCompactPill(batchGo);
        batchGo.setOnClickListener(v -> onBatchGo());
        batchBar.addView(batchCancel);
        batchBar.addView(batchSelect);
        batchBar.addView(batchLabel, labelParams);
        batchBar.addView(batchGo);
        batchGo.setTag("go");
        main.addView(batchBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(main, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        drawerLayout = new MyDrawerLayout(this);
        drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED);
        drawerLayout.addView(root, new DrawerLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        int surfaceColor = MaterialColors.getColor(
                this, com.google.android.material.R.attr.colorSurface, Color.WHITE);
        int onSurfaceColor = MaterialColors.getColor(
                this, com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
        int selectedBg = MaterialColors.getColor(
                this, com.google.android.material.R.attr.colorSecondaryContainer, 0xFFD6E3F0);
        int selectedColor = MaterialColors.getColor(
                this, com.google.android.material.R.attr.colorPrimary, onSurfaceColor);

        LinearLayout drawerPanel = new LinearLayout(this);
        drawerPanel.setOrientation(LinearLayout.VERTICAL);
        drawerPanel.setBackgroundColor(surfaceColor);
        drawerPanel.setClickable(true);
        DrawerLayout.LayoutParams drawerLp = new DrawerLayout.LayoutParams(
                dp(280), ViewGroup.LayoutParams.MATCH_PARENT);
        drawerLp.gravity = GravityCompat.START;

        drawerToolbar = new MaterialToolbar(this);
        drawerToolbar.setBackgroundColor(surfaceColor);
        drawerToolbar.setTitle(R.string.arsc_editor_plus);
        TypedValue tv = new TypedValue();
        int actionBarHeight = getTheme().resolveAttribute(android.R.attr.actionBarSize, tv, true)
                ? TypedValue.complexToDimensionPixelSize(tv.data, getResources().getDisplayMetrics())
                : dp(56);
        drawerPanel.addView(drawerToolbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, actionBarHeight));

        LinearLayout dexRow = ApkEditorSwitcher.buildDrawerSwitchRow(
                this, R.string.dex_editor_plus, onSurfaceColor, surfaceColor).root;
        dexRow.setOnClickListener(v -> {
            if (dexSwitchTarget == null) return;
            if (data == null) {
                feedback(R.string.loading);
                return;
            }
            drawerLayout.closeDrawer(GravityCompat.START);
            ApkEditorSwitcher.switchArscToDex(this, dexSwitchTarget);
        });
        drawerPanel.addView(dexRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout arscRow = ApkEditorSwitcher.buildDrawerSwitchRow(
                this, R.string.arsc_editor_plus, selectedColor, selectedBg).root;
        arscRow.setOnClickListener(v -> drawerLayout.closeDrawer(GravityCompat.START));
        drawerPanel.addView(arscRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        drawerLayout.addView(drawerPanel, drawerLp);
        setContentView(drawerLayout);
        // registerForActivityResult only works before STARTED, so build it here, never on click.
        translationExportDialog = new TranslationExportDialog(this);
        if (MODE_TRANSLATE.equals(mode)) pager.setCurrentItem(3, false);
    }

    private void enableDexSwitchDrawer(ApkEditorSwitcher.Target target) {
        dexSwitchTarget = target;
        if (drawerLayout != null) {
            drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED);
        }
        if (drawerToolbar != null) {
            drawerToolbar.setTitle(target.displayName);
        }
        if (toolbar != null) {
            int onSurface = MaterialColors.getColor(
                    this, com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
            Drawable nav = ContextCompat.getDrawable(this, R.drawable.baseline_menu_24);
            if (nav != null) {
                Drawable wrapped = DrawableCompat.wrap(nav.mutate());
                DrawableCompat.setTint(wrapped, onSurface);
                toolbar.setNavigationIcon(wrapped);
            }
            toolbar.setNavigationOnClickListener(v -> {
                if (drawerLayout != null) drawerLayout.openDrawer(GravityCompat.START);
            });
        }
    }

    private String modeTitle() {
        if (MODE_TRANSLATE.equals(mode)) return "Arsc Translation";
        if (MODE_EDITOR.equals(mode)) return "Arsc Editor";
        return "Arsc Editor plus";
    }

    void selectPage(int index) {
        if (pager != null) pager.setCurrentItem(index, false);
    }

    private View buildExplorerPage() {
        explorerRv = new RecyclerView(this);
        explorerRv.setLayoutManager(new LinearLayoutManager(this));
        explorerAdapter = new ArscTreeAdapter(this, new ArscTreeAdapter.Listener() {
            public void onNodeClick(ArscDataPort.Node node) {
                if (node.tag instanceof String && ((String) node.tag).startsWith("type-info:")) {
                    openTypeInfo(node);
                    return;
                }
                if (node.dir && node.tag instanceof TypeBlock) {
                    openTextPage((TypeBlock) node.tag, null);
                }
            }

            public void onNodeLongClick(ArscDataPort.Node node, View anchor) {
                if (!node.dir) return;
                if (node.tag instanceof TypeBlock) showConfigMenu(node, (TypeBlock) node.tag, anchor);
                else showFolderMenu(node, anchor);
            }
        });
        explorerAdapter.setSelectionWatcher(this::updateBatchLabel);
        explorerRv.setAdapter(explorerAdapter);
        return explorerRv;
    }

    private View buildHistoryPage() {
        historyRv = new RecyclerView(this);
        historyRv.setLayoutManager(new LinearLayoutManager(this));
        historyAdapter = new HistoryAdapter();
        historyRv.setAdapter(historyAdapter);
        return historyRv;
    }

    private View buildSearchPage() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(12);
        page.setPadding(pad, pad, pad, pad);
        searchInfo = new TextView(this);
        searchInfo.setTextSize(13);
        page.addView(searchInfo);
        MaterialButton goBtn = UiButtons.create(
                this, R.string.new_search, R.drawable.baseline_search_24, UiButtons.Variant.TONAL);
        goBtn.setOnClickListener(v -> openSearchDialog(lastSearchPath));
        LinearLayout.LayoutParams goParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        goParams.topMargin = dp(8);
        page.addView(goBtn, goParams);
        searchResultsRv = new RecyclerView(this);
        searchResultsRv.setLayoutManager(new LinearLayoutManager(this));
        searchAdapter = new SearchAdapter();
        searchResultsRv.setAdapter(searchAdapter);
        LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        listParams.topMargin = dp(8);
        page.addView(searchResultsRv, listParams);
        updateSearchInfo();
        return page;
    }

    private String[] buildSearchTypes() {
        return new String[]{
                "XML",
                getString(R.string.resource_id),
                getString(R.string.string),
                getString(R.string.integer),
                getString(R.string.color)
        };
    }

    private static boolean isTextSearchType(String type, String[] searchTypes) {
        if (type == null || searchTypes == null || searchTypes.length < 3) return false;
        return searchTypes[0].equalsIgnoreCase(type)
                || searchTypes[2].equals(type)
                || "string".equalsIgnoreCase(type);
    }

    private static int findSearchTypePos(String[] searchTypes, String target) {
        if (target == null) return 0;
        for (int i = 0; i < searchTypes.length; i++) {
            if (searchTypes[i].equals(target)) return i;
        }
        if ("xml".equalsIgnoreCase(target)) return 0;
        if ("string".equalsIgnoreCase(target)) return 2;
        return 0;
    }

    private void updateSearchInfo() {
        if (searchInfo == null) return;
        int n = searchAdapter == null ? 0 : searchAdapter.getItemCount();
        if (!TextUtils.isEmpty(lastSearchQuery)) {
            searchInfo.setText(n + " results - " + lastSearchQuery + " [" + lastSearchType + "]"
                    + (TextUtils.isEmpty(lastSearchPath) ? "" : " in " + lastSearchPath));
        }
    }

    void openSearchDialog(String initialPath) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        android.content.Context dialogContext = builder.getContext();
        View dialogView = LayoutInflater.from(dialogContext).inflate(R.layout.dialog_search_dex, null);
        AutoCompleteTextView etFind = dialogView.findViewById(R.id.et_find);
        ImageView historyBtn = dialogView.findViewById(R.id.btn_history_dropdown);
        EditText etPath = dialogView.findViewById(R.id.et_path);
        ViewGroup spinnerContainer = dialogView.findViewById(R.id.spinner_search_type_container);
        CheckBox cbSearchSubfolders = dialogView.findViewById(R.id.cb_search_subfolders);
        CheckBox cbMatchCase = dialogView.findViewById(R.id.cb_match_case);
        CheckBox cbRegex = dialogView.findViewById(R.id.cb_regex);
        CheckBox cbExactlyMatch = dialogView.findViewById(R.id.cb_exactly_match);
        CheckBox cbHex = dialogView.findViewById(R.id.cb_hex);
        View layoutExcludeList = dialogView.findViewById(R.id.layout_exclude_list);
        layoutExcludeList.setVisibility(View.GONE);
        cbExactlyMatch.setVisibility(View.GONE);
        cbHex.setVisibility(View.GONE);
        // Options persist across sessions under arsc_* keys (same file the
        // dex editor uses, values kept separate since the types differ).
        SharedPreferences prefs = getSharedPreferences("search_prefs", MODE_PRIVATE);
        lastMatchCase = prefs.getBoolean("arsc_match_case", lastMatchCase);
        lastIsRegex = prefs.getBoolean("arsc_is_regex", lastIsRegex);
        lastSearchSubfolders = prefs.getBoolean("arsc_search_subfolders", lastSearchSubfolders);
        String savedType = prefs.getString("arsc_search_type", null);
        if (savedType != null) lastSearchType = savedType;
        String savedPath = prefs.getString("arsc_search_path", null);
        if (savedPath != null && !savedPath.isEmpty()) lastSearchPath = savedPath;
        if (lastSearchQuery == null || lastSearchQuery.isEmpty())
            lastSearchQuery = ServiceLocator.get().searchHistoryStore().lastQuery("arsc_plus_search_history");
        etFind.setText(lastSearchQuery == null ? "" : lastSearchQuery);
        etPath.setText(initialPath != null ? initialPath : (lastSearchPath == null ? "" : lastSearchPath));
        cbSearchSubfolders.setVisibility(View.VISIBLE);
        cbSearchSubfolders.setChecked(lastSearchSubfolders);
        cbMatchCase.setChecked(lastMatchCase);
        cbRegex.setChecked(lastIsRegex);
        final String[] SEARCH_TYPES = buildSearchTypes();
        int typePos = findSearchTypePos(SEARCH_TYPES, lastSearchType);
        final int[] selectedPos = {typePos};
        java.util.function.Consumer<String> applyTypeVisibility = selected -> {
            boolean textType = isTextSearchType(selected, SEARCH_TYPES);
            cbMatchCase.setVisibility(textType ? View.VISIBLE : View.GONE);
            cbRegex.setVisibility(textType ? View.VISIBLE : View.GONE);
        };
        com.google.android.material.textfield.TextInputLayout typeBox =
                MpFields.exposedSelect(dialogContext, null, SEARCH_TYPES, typePos, pos -> {
                    selectedPos[0] = pos;
                    applyTypeVisibility.accept(SEARCH_TYPES[pos]);
                });
        spinnerContainer.addView(typeBox);
        applyTypeVisibility.accept(SEARCH_TYPES[typePos]);
        AlertDialog dialog = builder
                .setTitle(R.string.search_resources)
                .setView(dialogView)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, null)
                .create();
        historyBtn.setOnClickListener(v -> SearchHistoryDropdown.showForInput(
                this, etFind, etFind, "arsc_plus_search_history", this, dialog));
        KeyboardUtil.focusOnShow(dialog, etFind,
                lastSearchQuery != null && !lastSearchQuery.isEmpty());
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String q = etFind.getText() == null ? "" : etFind.getText().toString();
            String picked = SEARCH_TYPES[selectedPos[0]];
            if (!Arrays.asList(SEARCH_TYPES).contains(picked)) {
                feedback(R.string.pick_a_search_type);
                return;
            }
            boolean matchCase = cbMatchCase.isChecked();
            boolean regex = cbRegex.isChecked();
            if (regex && !q.isEmpty() && isTextSearchType(picked, SEARCH_TYPES)) {
                try {
                    if (matchCase) Pattern.compile(q);
                    else Pattern.compile(q, Pattern.CASE_INSENSITIVE);
                } catch (PatternSyntaxException e) {
                    etFind.setError(invalidRegexMessage(e));
                    InvalidRegexDialog.show(this, e);
                    return;
                } catch (Exception e) {
                    Extensions.showMessage(dialog, R.string.bad_regex);
                    return;
                }
            }
            lastSearchQuery = q;
            lastSearchType = picked;
            lastSearchPath = etPath.getText() == null ? "" : etPath.getText().toString();
            lastSearchSubfolders = cbSearchSubfolders.isChecked();
            lastMatchCase = matchCase;
            lastIsRegex = regex;
            prefs.edit()
                    .putBoolean("arsc_match_case", matchCase)
                    .putBoolean("arsc_is_regex", regex)
                    .putBoolean("arsc_search_subfolders", lastSearchSubfolders)
                    .putString("arsc_search_type", picked)
                    .putString("arsc_search_path", lastSearchPath)
                    .apply();
            if (!q.trim().isEmpty()) ServiceLocator.get().searchHistoryStore().push("arsc_plus_search_history", q);
            selectPage(2);
            runSearch();
            dialog.dismiss();
        });
    }

    private TextView stringsActionRow(String text, int icon, boolean bold) {
        TextView row = new TextView(this);
        row.setText(text);
        row.setTextSize(13);
        if (bold) row.setTypeface(null, Typeface.BOLD);
        int pad = dp(10);
        row.setPadding(pad, pad, pad, pad);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setCompoundDrawablesWithIntrinsicBounds(icon, 0, 0, 0);
        row.setCompoundDrawablePadding(dp(8));
        TypedValue tv = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        row.setBackgroundResource(tv.resourceId);
        return row;
    }

    private View buildStringsPage() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        TextView reloadRow = stringsActionRow(getString(R.string.reload), R.drawable.baseline_refresh_24, false);
        reloadRow.setOnClickListener(v -> {
            stringsFilterQuery = "";
            stringsMatchCase = false;
            stringsRegex = false;
            stringsExact = false;
            saveStringsFilter();
            stringsAdapter.clearStaged();
            updateStringsApply();
            refreshStrings();
        });
        TextView filterRow = stringsActionRow(getString(R.string.filter), R.drawable.baseline_filter_list_24, false);
        filterRow.setOnClickListener(v -> showStringsFilterDialog());
        TextView replaceRow = stringsActionRow(getString(R.string.replace), R.drawable.find_replace_24px, false);
        replaceRow.setOnClickListener(v -> showStringsReplaceDialog());
        page.addView(reloadRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        page.addView(filterRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        page.addView(replaceRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        stringsApplyBtn = stringsActionRow(getString(R.string.apply_changes), R.drawable.baseline_check_circle_24, true);
        stringsApplyBtn.setVisibility(View.GONE);
        stringsApplyBtn.setOnClickListener(v -> applyStringsStaged());
        page.addView(stringsApplyBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        stringsRv = new RecyclerView(this);
        stringsRv.setLayoutManager(new LinearLayoutManager(this));
        stringsAdapter = new StringsAdapter();
        stringsRv.setAdapter(stringsAdapter);
        page.addView(stringsRv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return page;
    }

    private void updateStringsApply() {
        if (stringsApplyBtn == null || stringsAdapter == null) return;
        if (stringsAdapter.hasStaged()) {
            stringsApplyBtn.setVisibility(View.VISIBLE);
            stringsApplyBtn.setText(getString(R.string.apply_changes_x, stringsAdapter.stagedCount()));
        } else {
            stringsApplyBtn.setVisibility(View.GONE);
        }
    }

    /** Builds the field error text for an invalid pattern. */
    private String invalidRegexMessage(PatternSyntaxException e) {
        return e.getIndex() >= 0
                ? getString(R.string.invalid_regex_at_index, e.getIndex())
                : getString(R.string.invalid_regex);
    }

    private static boolean matchOne(String text, String find, boolean matchCase, boolean regex, boolean exact, Pattern pattern) {
        if (text == null || find == null) return false;
        try {
            if (regex) {
                // Use the pattern from the caller.
                // Compile the pattern here only as a fallback.
                Pattern p = pattern != null
                        ? pattern
                        : (matchCase
                                ? Pattern.compile(find)
                                : Pattern.compile(find, Pattern.CASE_INSENSITIVE));
                Matcher m = p.matcher(text);
                return exact ? m.matches() : m.find();
            }
            if (exact) return matchCase ? text.equals(find) : text.equalsIgnoreCase(find);
            return matchCase
                    ? text.contains(find)
                    : text.toLowerCase(Locale.US).contains(find.toLowerCase(Locale.US));
        } catch (PatternSyntaxException e) {
            throw e;
        } catch (Exception e) {
            return false;
        }
    }

    private static String replaceOne(String text, String find, String repl, boolean matchCase, boolean regex, boolean exact, Pattern pattern) {
        if (text == null || find == null || repl == null) return text;
        try {
            if (regex) {
                // Use the pattern from the caller.
                // Compile the pattern here only as a fallback.
                Pattern p = pattern != null
                        ? pattern
                        : (matchCase
                                ? Pattern.compile(find)
                                : Pattern.compile(find, Pattern.CASE_INSENSITIVE));
                Matcher m = p.matcher(text);
                if (exact) return m.matches() ? m.replaceAll(repl) : text;
                return m.replaceAll(repl);
            }
            if (exact) return text;
            if (matchCase) return text.replace(find, repl);
            Matcher m = Pattern.compile(
                    Pattern.quote(find), Pattern.CASE_INSENSITIVE).matcher(text);
            return m.replaceAll(Matcher.quoteReplacement(repl));
        } catch (IllegalArgumentException | IndexOutOfBoundsException e) {
            // Do not hide a bad replacement as unchanged text.
            throw e;
        } catch (Exception e) {
            return text;
        }
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    @SuppressLint("SetTextI18n")
    private void showStringsFilterDialog() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        android.content.Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad / 2, pad, 0);
        TextInputLayout box = UiFields.box(dialogContext, "Filter");
        EditText input = UiFields.field(box, InputType.TYPE_CLASS_TEXT);
        MpFields.allowLongText(input);
        input.setText(stringsFilterQuery == null ? "" : stringsFilterQuery);
        root.addView(box);
        MaterialCheckBox cbCase = new MaterialCheckBox(dialogContext);
        cbCase.setText(R.string.match_case);
        cbCase.setChecked(stringsMatchCase);
        MaterialCheckBox cbRegex = new MaterialCheckBox(dialogContext);
        cbRegex.setText(R.string.regex);
        cbRegex.setChecked(stringsRegex);
        MaterialCheckBox cbExact = new MaterialCheckBox(dialogContext);
        cbExact.setText(R.string.match_exactly);
        cbExact.setChecked(stringsExact);
        root.addView(cbCase);
        root.addView(cbRegex);
        root.addView(cbExact);
        AlertDialog dialog = builder
                .setTitle(R.string.filter_strings)
                .setView(root)
                .setNegativeButton(R.string.clear, (d, w) -> {
                    stringsFilterQuery = "";
                    stringsMatchCase = false;
                    stringsRegex = false;
                    stringsExact = false;
                    saveStringsFilter();
                    refreshStrings();
                })
                .setPositiveButton(R.string.apply, null)
                .create();
        SearchHistoryDropdown.attach(box, input, "arsc_strings_filter_history", this, dialog);
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        applyDialogChrome(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String q = input.getText() == null ? "" : input.getText().toString();
            if (cbRegex.isChecked() && !q.isEmpty()) {
                try {
                    Pattern.compile(q);
                } catch (PatternSyntaxException e) {
                    input.setError(invalidRegexMessage(e));
                    InvalidRegexDialog.show(this, e);
                    return;
                } catch (Exception e) {
                    Extensions.showMessage(dialog, R.string.bad_regex);
                    return;
                }
            }
            stringsFilterQuery = q;
            stringsMatchCase = cbCase.isChecked();
            stringsRegex = cbRegex.isChecked();
            stringsExact = cbExact.isChecked();
            saveStringsFilter();
            refreshStrings();
            if (!q.trim().isEmpty()) {
                ServiceLocator.get().searchHistoryStore().push("arsc_strings_filter_history", q);
            }
            dialog.dismiss();
        });
    }

    /** Keeps the strings filter across sessions (also re-applied on create). */
    private void saveStringsFilter() {
        getSharedPreferences("search_prefs", MODE_PRIVATE).edit()
                .putString("arsc_strings_filter_query", stringsFilterQuery)
                .putBoolean("arsc_strings_filter_case", stringsMatchCase)
                .putBoolean("arsc_strings_filter_regex", stringsRegex)
                .putBoolean("arsc_strings_filter_exact", stringsExact)
                .apply();
    }

    private void showStringsReplaceDialog() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        android.content.Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad / 2, pad, 0);
        TextInputLayout findBox = UiFields.box(dialogContext, getString(R.string.find));
        EditText findInput = UiFields.field(findBox, InputType.TYPE_CLASS_TEXT);
        MpFields.allowLongText(findInput);
        root.addView(findBox);
        TextInputLayout replBox = UiFields.box(dialogContext, getString(R.string.replace_with));
        EditText replInput = UiFields.field(replBox, InputType.TYPE_CLASS_TEXT);
        MpFields.allowLongText(replInput);
        LinearLayout.LayoutParams replParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        replParams.topMargin = dp(8);
        root.addView(replBox, replParams);
        CheckBox cbCase = new MaterialCheckBox(dialogContext);
        cbCase.setText(R.string.match_case);
        CheckBox cbRegex = new MaterialCheckBox(dialogContext);
        cbRegex.setText(R.string.regex);
        CheckBox cbExact = new MaterialCheckBox(dialogContext);
        cbExact.setText(R.string.match_exactly);
        // Remembered from the last replace, case-insensitive by default.
        SharedPreferences replacePrefs = getSharedPreferences("search_prefs", MODE_PRIVATE);
        cbCase.setChecked(replacePrefs.getBoolean("arsc_strings_replace_case", true));
        cbRegex.setChecked(replacePrefs.getBoolean("arsc_strings_replace_regex", false));
        cbExact.setChecked(replacePrefs.getBoolean("arsc_strings_replace_exact", false));
        root.addView(cbCase);
        root.addView(cbRegex);
        root.addView(cbExact);
        AlertDialog dialog = builder
                .setTitle(R.string.replace_in_all_strings)
                .setView(root)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.replace, null)
                .create();
        SearchHistoryDropdown.attach(findBox, findInput, "arsc_strings_filter_history", this, dialog);
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        applyDialogChrome(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String find = findInput.getText() == null ? "" : findInput.getText().toString();
            String repl = replInput.getText() == null ? "" : replInput.getText().toString();
            if (find.isEmpty()) {
                dialog.dismiss();
                return;
            }
            boolean mc = cbCase.isChecked();
            boolean rx = cbRegex.isChecked();
            boolean ex = cbExact.isChecked();
            if (rx) {
                try {
                    Pattern.compile(find);
                } catch (PatternSyntaxException e) {
                    findInput.setError(invalidRegexMessage(e));
                    InvalidRegexDialog.show(this, e);
                    return;
                } catch (Exception e) {
                    Extensions.showMessage(dialog, R.string.bad_regex);
                    return;
                }
            }
            replacePrefs.edit()
                    .putBoolean("arsc_strings_replace_case", mc)
                    .putBoolean("arsc_strings_replace_regex", rx)
                    .putBoolean("arsc_strings_replace_exact", ex)
                    .apply();
            if (!find.trim().isEmpty()) {
                ServiceLocator.get().searchHistoryStore().push("arsc_strings_filter_history", find);
            }
            stageStringsReplace(find, repl, mc, rx, ex, dialog, findInput, replInput);
        });
    }

    private void stageStringsReplace(String find, String repl, boolean matchCase, boolean regex, boolean exact,
                                     AlertDialog dialog, EditText findInput, EditText replInput) {
        if (data == null) {
            if (dialog != null) dialog.dismiss();
            return;
        }
        feedback(R.string.matching);
        AppExecutors.io().execute(() -> {
            Map<ResourceEntry, String> staged = new LinkedHashMap<>();
            try {
                // Compile the pattern once for all entries.
                Pattern pattern = null;
                if (regex) {
                    pattern = matchCase
                            ? Pattern.compile(find)
                            : Pattern.compile(find, Pattern.CASE_INSENSITIVE);
                }
                for (ResourceEntry re : data.stringEntries("")) {
                    if (re == null) continue;
                    Entry e = data.defaultEntry(re);
                    if (e == null || e.isNull()) continue;
                    ValueType vt = null;
                    try {
                        vt = e.getValueType();
                    } catch (Exception ignored) {
                    }
                    if (vt != ValueType.STRING) continue;
                    String current = null;
                    try {
                        current = e.getValueAsString();
                    } catch (Exception ignored) {
                    }
                    if (current == null) continue;
                    if (!matchOne(current, find, matchCase, regex, exact, pattern)) continue;
                    String next = exact && !regex ? repl : replaceOne(current, find, repl, matchCase, regex, exact, pattern);
                    if (!next.equals(current)) staged.put(re, next);
                }
            } catch (PatternSyntaxException e) {
                AppExecutors.runOnUiIfAlive(ArscEditorPlusActivity.this, () -> {
                    if (findInput != null) {
                        findInput.setError(ArscEditorPlusActivity.this.invalidRegexMessage(e));
                    }
                    InvalidRegexDialog.show(ArscEditorPlusActivity.this, e);
                });
                return;
            } catch (IllegalArgumentException | IndexOutOfBoundsException e) {
                AppExecutors.runOnUiIfAlive(ArscEditorPlusActivity.this, () -> {
                    String reason = ArscEditorPlusActivity.this.getString(
                            R.string.batch_replace_invalid_replacement);
                    if (replInput != null) replInput.setError(reason);
                    ArscEditorPlusActivity.this.feedback(
                            e.getMessage() != null && !e.getMessage().isEmpty()
                                    ? e.getMessage() : reason);
                });
                return;
            } catch (Exception ignored) {
            }
            final int n = staged.size();
            AppExecutors.runOnUiIfAlive(ArscEditorPlusActivity.this, () -> {
                if (dialog != null) dialog.dismiss();
                stringsAdapter.setStaged(staged);
                updateStringsApply();
                feedback(getString(R.string.staged_tap_apply_changes_to_apply, n));
            });
        });
    }

    private void showStageDialog(ResourceEntry re) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        android.content.Context dialogContext = builder.getContext();
        EditText input = new EditText(dialogContext);
        input.setText(stringsAdapter.pendingValue(re));
        input.setSingleLine(false);
        String name = re.getName();
        applyDialogChrome(DialogUtil.showHorizontal(builder
                .setTitle(name)
                .setView(UiFields.wrap(dialogContext, input, "Value", 16))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String text = input.getText() == null ? "" : input.getText().toString();
                    stringsAdapter.stage(re, text);
                    updateStringsApply();
                })));
    }

    private void applyStringsStaged() {
        if (data == null || !stringsAdapter.hasStaged()) return;
        final Map<ResourceEntry, String> staged = stringsAdapter.stagedCopy();
        feedback(getString(R.string.arsc_applying));
        AppExecutors.io().execute(() -> {
            int updated = 0;
            int invalid = 0;
            for (Map.Entry<ResourceEntry, String> kv : staged.entrySet()) {
                try {
                    Entry e = data.defaultEntry(kv.getKey());
                    if (e == null || e.isNull()) {
                        invalid++;
                        continue;
                    }
                    if (data.setEntryValue(e, kv.getValue())) updated++;
                    else invalid++;
                } catch (Exception ex) {
                    invalid++;
                }
            }
            final int done = updated;
            final int bad = invalid;
            AppExecutors.runOnUiIfAlive(ArscEditorPlusActivity.this, () -> {
                stringsAdapter.clearStaged();
                updateStringsApply();
                if (done > 0) {
                    data.pushHistory("Strings replace (" + done + ")", null);
                    markDirty();
                    rebuildTree();
                    historyAdapter.refresh();
                }
                refreshStrings();
                feedback(getString(R.string.arsc_updated_invalid, done, bad));
            });
        });
    }

    private void loadAsync(File arsc, File apk, String entryPath) {
        feedback(getString(R.string.arsc_loading_resources));
        AppExecutors.io().execute(() -> {
            try {
                ArscDataPort loaded = ServiceLocator.get().arscDataLoader().load(arsc, apk, entryPath);
                AppExecutors.runOnUiIfAlive(ArscEditorPlusActivity.this, () -> {
                    data = (ArscData) loaded;
                    rebuildTree();
                    refreshStrings();
                    historyAdapter.refresh();
                    if (MODE_QUERIER.equals(mode)) {
                        ArscQuerier.showDialog(this);
                    } else {
                        EditorLongPressHints.showIfNeeded(ArscEditorPlusActivity.this,
                                "arsc_editor_plus", R.string.arsc_editor_plus,
                                EditorLongPressHints.minimizeHint(),
                                EditorLongPressHints.hint(R.string.lp_target_arsc_plus_item, R.string.lp_action_arsc_plus_item));
                    }
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(ArscEditorPlusActivity.this, () -> {
                    new ErrorUtil(this).showError(e);
                    finish();
                });
            }
        });
    }

    void rebuildTree() {
        if (data == null) return;
        List<ArscDataPort.Node> roots = data.buildTree();
        for (ArscDataPort.Node root : roots) {
            if (root.dir) root.expanded = true;
        }
        explorerAdapter.setRoots(roots);
    }

    void markDirty() {
        dirty = true;
        dirtyVersion++;
        toolbar.setSubtitle((data != null && data.arscFile() != null ? data.arscFile().getName() : "") + " *");
    }

    private void saveNow() {
        saveNow(null);
    }

    private void saveNow(Runnable onDone) {
        if (data == null) {
            if (onDone != null) onDone.run();
            return;
        }
        final long version = dirtyVersion;
        feedback(getString(R.string.saving));
        AppExecutors.io().execute(() -> {
            try {
                data.save();
                AppExecutors.runOnUiIfAlive(ArscEditorPlusActivity.this, () -> {
                    savedThisSession = true;
                    rebuildTree();
                    refreshStrings();
                    historyAdapter.refresh();
                    if (dirtyVersion == version) {
                        dirty = false;
                        toolbar.setSubtitle(data.arscFile().getName());
                        feedback(getString(R.string.saved));
                        if (onDone != null) onDone.run();
                    }
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(ArscEditorPlusActivity.this, () -> new ErrorUtil(this).showError(e));
            }
        });
    }

    void finishWithApkResult() {
        if (data != null && savedThisSession && data.arscFile() != null) {
            if (data.apkFile() != null) {
                Intent result = new Intent();
                result.setData(Uri.fromFile(data.arscFile()));
                result.putExtra("zipFilePath", data.apkFile().getAbsolutePath());
                if (data.zipEntryPath() != null) result.putExtra("zipEntryPath", data.zipEntryPath());
                setEditorResult(757, result);
                finish();
                return;
            }
            if (sourceFilePath != null) {
                // Standalone file opened from the browser: edits live in the
                // staged copy, so write it back over the original on exit.
                // On failure stay open so the user can retry exiting.
                final long version = dirtyVersion;
                AppExecutors.io().execute(() -> {
                    try {
                        ArscWriteBack.writeBack(this, data.arscFile(), sourceFilePath);
                        AppExecutors.runOnUiIfAlive(this, () -> {
                            if (dirtyVersion == version) {
                                dirty = false;
                                finish();
                            }
                        });
                    } catch (Exception e) {
                        AppExecutors.runOnUiIfAlive(this, () -> {
                            markDirty();
                            new ErrorUtil(this).showError(e);
                        });
                    }
                });
                return;
            }
        }
        finish();
    }

    private void showMainMenu() {
        View anchor = toolbar.findViewById(R.id.arsc_menu_more);

        PopupMenus.show(anchor != null ? anchor : toolbar, menu -> {
            getMenuInflater().inflate(R.menu.arsc_plus_menu, menu);

            if (MODE_EDITOR.equals(mode)) {
                MenuItem resourceQuerier = menu.findItem(R.id.action_resource_querier);

                if (resourceQuerier != null) resourceQuerier.setVisible(false);
            }

            if (!MODE_TRANSLATE.equals(mode)) {
                MenuItem translateExport = menu.findItem(R.id.action_export_translation);
                if (translateExport != null) translateExport.setVisible(false);
            }
        }, item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.action_resource_querier) {
                ArscQuerier.toggleFloat(this);
                return true;
            } else if (itemId == R.id.action_search) {
                openSearchDialog("");
                return true;
            } else if (itemId == R.id.action_batch_export) {
                enterBatchMode(false);
                return true;
            } else if (itemId == R.id.action_batch_import) {
                batchImport(null, null);
                return true;
            } else if (itemId == R.id.action_export_strings) {
                exportStrings();
                return true;
            } else if (itemId == R.id.action_export_translation) {
                exportForTranslation();
                return true;
            } else if (itemId == R.id.action_import_strings) {
                importStrings();
                return true;
            } else if (itemId == R.id.action_backup) {
                backupNow();
                return true;
            } else if (itemId == R.id.action_exit) {
                confirmExit();
                return true;
            }
            return false;
        });
    }


    private void backupNow() {
        if (data == null) return;
        AppExecutors.io().execute(() -> {
            try {
                File bak = data.backup();
                AppExecutors.runOnUiIfAlive(ArscEditorPlusActivity.this, () -> feedback(getString(R.string.arsc_backup_created, bak.getName())));
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(ArscEditorPlusActivity.this, () -> new ErrorUtil(this).showError(e));
            }
        });
    }

    private static final long DOUBLE_PRESS_INTERVAL = 2000L;
    private long lastBackPressTime = 0L;

    private void confirmExit() {
        confirmExit(false);
    }

    private void confirmExit(boolean fromBack) {
        if (!dirty) {
            if (fromBack) {
                promptDoublePressExit();
            } else {
                finishWithApkResult();
            }
            return;
        }
        applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.unsaved_changes)
                .setMessage(R.string.save_before_exit)
                .setPositiveButton(R.string.save, (d, w) -> saveNow(this::finishWithApkResult))
                .setNegativeButton(R.string.discard, (d, w) -> finishWithApkResult())
                .setNeutralButton(R.string.minimize, (d, w) -> minimizeThis())));
    }

    private void promptDoublePressExit() {
        long currentTime = System.currentTimeMillis();
        if (currentTime - lastBackPressTime < DOUBLE_PRESS_INTERVAL) {
            finishWithApkResult();
        } else {
            lastBackPressTime = currentTime;
            feedback(R.string.press_back_again_to_exit);
        }
    }

    @Override
    protected String getMinimizeTitle() {
        return MinimizedEditors.composeLabel(this, R.string.arsc_editor_plus,
                MinimizedEditors.archiveOrFileDetail(getIntent()));
    }

    @Override
    public MinimizedEditors.ParkedState createParkedStateForMinimize() {
        if (data == null) return null;
        return new ParkedArscPlusState(
                data,
                dirty,
                batchRemove,
                savedThisSession,
                pager != null ? pager.getCurrentItem() : 0,
                lastSearchQuery,
                lastSearchType,
                lastSearchPath,
                lastSearchSubfolders,
                lastMatchCase,
                lastIsRegex,
                stringsFilterQuery,
                stringsMatchCase,
                stringsRegex,
                stringsExact);
    }

    private static final class ParkedArscPlusState implements MinimizedEditors.ParkedState {
        final ArscDataPort data;
        final boolean dirty;
        final boolean batchRemove;
        final boolean savedThisSession;
        final int selectedTab;
        final String lastSearchQuery;
        final String lastSearchType;
        final String lastSearchPath;
        final boolean lastSearchSubfolders;
        final boolean lastMatchCase;
        final boolean lastIsRegex;
        final String stringsFilterQuery;
        final boolean stringsMatchCase;
        final boolean stringsRegex;
        final boolean stringsExact;

        ParkedArscPlusState(ArscDataPort data, boolean dirty, boolean batchRemove,
                            boolean savedThisSession, int selectedTab,
                            String lastSearchQuery, String lastSearchType, String lastSearchPath,
                            boolean lastSearchSubfolders, boolean lastMatchCase, boolean lastIsRegex,
                            String stringsFilterQuery, boolean stringsMatchCase,
                            boolean stringsRegex, boolean stringsExact) {
            this.data = data;
            this.dirty = dirty;
            this.batchRemove = batchRemove;
            this.savedThisSession = savedThisSession;
            this.selectedTab = selectedTab;
            this.lastSearchQuery = lastSearchQuery;
            this.lastSearchType = lastSearchType;
            this.lastSearchPath = lastSearchPath;
            this.lastSearchSubfolders = lastSearchSubfolders;
            this.lastMatchCase = lastMatchCase;
            this.lastIsRegex = lastIsRegex;
            this.stringsFilterQuery = stringsFilterQuery;
            this.stringsMatchCase = stringsMatchCase;
            this.stringsRegex = stringsRegex;
            this.stringsExact = stringsExact;
        }

        @Override
        public void discard() {
        }
    }

    private void minimizeThis() {
        MinimizedEditors.minimize(this, getMinimizeTitle());
    }

    @Override
    public void onBackPressed() {
        if (drawerLayout != null && drawerLayout.isDrawerOpen(GravityCompat.START)) {
            drawerLayout.closeDrawer(GravityCompat.START);
            return;
        }
        if (explorerAdapter != null && explorerAdapter.isBatchMode()) {
            exitBatchMode();
            return;
        }
        if (explorerAdapter != null && explorerAdapter.collapseDeepestExpanded()) {
            return;
        }
        confirmExit(true);
    }

    private void showEntryDialog(ResourceEntry re) {
        String xml = data.entryXml(re);
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        android.content.Context dialogContext = builder.getContext();
        TextView preview = new TextView(dialogContext);
        preview.setText(xml);
        preview.setTypeface(Typeface.MONOSPACE);
        preview.setTextSize(13);
        preview.setTextIsSelectable(true);
        int pad = dp(12);
        preview.setPadding(pad, pad, pad, pad);
        ScrollView scroll = new ScrollView(dialogContext);
        scroll.addView(preview);
        applyDialogChrome(DialogUtil.showHorizontal(builder
                .setTitle(re.getType() + "/" + re.getName())
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.edit, (d, w) -> showEditDialog(re, false))));
    }

    void showEditDialog(ResourceEntry re, boolean translate) {
        if (translate) {
            showTranslateDialog(re);
            return;
        }
        Entry e = data.defaultEntry(re);
        if (e == null) {
            feedback(R.string.no_editable_value);
            return;
        }
        try {
            if (e.isComplex()) {
                feedback(R.string.complex_value_open_its_config_in_the_text_tab);
                return;
            }
        } catch (Exception ignored) {
        }
        ValueType type;
        try {
            type = e.getValueType();
        } catch (Exception ex) {
            feedback(R.string.unknown_value_type);
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        android.content.Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, 0);
        TextView info = new TextView(dialogContext);
        AppFont.applyTo(info);
        info.setText(re.getHexId() + "  " + type.name());
        info.setTextSize(12);
        root.addView(info);
        EditText input;
        if (type == ValueType.BOOLEAN) {
            TextInputLayout boolBox = UiFields.dropdownBox(dialogContext, getString(R.string.value));
            MaterialAutoCompleteTextView boolTv = new MaterialAutoCompleteTextView(boolBox.getContext());
            UiFields.ensureInputPadding(boolTv);
            boolTv.setAdapter(new ArrayAdapter<>(dialogContext, android.R.layout.simple_dropdown_item_1line, new String[]{"true", "false"}));
            boolean current = false;
            try {
                current = e.getValueAsBoolean();
            } catch (Exception ignored) {
            }
            boolTv.setText(Boolean.toString(current), false);
            boolTv.setInputType(InputType.TYPE_NULL);
            boolBox.addView(boolTv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            root.addView(boolBox);
            input = boolTv;
        } else {
            TextInputLayout box = UiFields.box(dialogContext, getString(R.string.value));
            EditText field = UiFields.field(box,
                    type == ValueType.STRING ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE : InputType.TYPE_CLASS_TEXT);
            String current = "";
            try {
                current = e.getValueAsString();
                if (current == null) current = e.getResValue().decodeValue();
            } catch (Exception ignored) {
            }
            field.setText(current == null ? "" : current);
            root.addView(box);
            input = field;
        }
        applyDialogChrome(DialogUtil.showHorizontal(builder
                .setTitle(getString(R.string.edit_X, re.getName()))
                .setView(root)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String text = input.getText() == null ? "" : input.getText().toString();
                    String oldDesc = describeValue(e);
                    if (data.setEntryValue(e, text)) {
                        data.pushHistory(getString(R.string.edit_X,  re.getType()) + "/" + re.getName(), null);
                        markDirty();
                        rebuildTree();
                        refreshStrings();
                        historyAdapter.refresh();
                        feedback(getString(R.string.updated_was, oldDesc));
                    } else {
                        feedback(getString(R.string.invalid_value_forx, type.name()));
                    }
                })));
    }

    private static String describeValue(Entry e) {
        try {
            String s = e.getValueAsString();
            if (s != null) return s;
            return e.getResValue().decodeValue();
        } catch (Exception ex) {
            return "?";
        }
    }

    private void showTranslateDialog(ResourceEntry re) {
        List<ArscDataPort.ConfigValue> configs = data.configValues(re);
        if (configs.isEmpty()) {
            showEditDialog(re, false);
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        android.content.Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, 0);
        List<EditText> fields = new ArrayList<>();
        for (ArscDataPort.ConfigValue cv : configs) {
            TextInputLayout box = UiFields.box(dialogContext,
                    cv.qualifiers.isEmpty() ? "default" : cv.qualifiers);
            EditText field = UiFields.field(box, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            field.setText(cv.value);
            root.addView(box);
            fields.add(field);
        }
        AlertDialog translateDialog = DialogUtil.showHorizontal(builder
                .setTitle(getString(R.string.translatex, re.getName()))
                .setView(KeyboardUtil.boundedScroll(dialogContext, root))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.save, (d, w) -> {
                    boolean ok = true;
                    for (int i = 0; i < configs.size(); i++) {
                        String text = fields.get(i).getText() == null ? "" : fields.get(i).getText().toString();
                        if (!data.setEntryValue(configs.get(i).entry, text)) ok = false;
                    }
                    if (ok) {
                        data.pushHistory(getString(R.string.translatex, re.getName()), null);
                        markDirty();
                        rebuildTree();
                        refreshStrings();
                        historyAdapter.refresh();
                        feedback(R.string.saved);
                    } else {
                        feedback(R.string.some_values_invalid);
                    }
                }));
        KeyboardUtil.resizeForIme(translateDialog);
        applyDialogChrome(translateDialog);
    }

    private void showFolderMenu(ArscDataPort.Node node, View anchor) {
        String[] parts = node.key.split("/");
        String pkgName = parts.length > 0 ? parts[0] : "";
        String type = parts.length > 1 ? parts[1] : "";
        String search = getString(R.string.search);
        String add = getString(R.string.add);
        String imps = getString(R.string.imports);
        String del = getString(R.string.delete);
        String be = getString(R.string.batch_export);
        String br = getString(R.string.batch_remove);
        PopupMenus.show(anchor, menu -> {
            menu.add(search);
            menu.add(add);
            menu.add(imps);
            menu.add(del);
            menu.add(be);
            menu.add(br);
        }, item -> {
            String title = item.getTitle().toString();
            if (title.equals(search)) {
                openSearchDialog(node.key);
            } else if (title.equals(add)) {
                promptAddEntry(pkgName, type);
            } else if (title.equals(imps)) {
                pickZipForImport(pkgName, type);
            } else if (title.equals(del)) {
                confirmDeleteType(pkgName, type);
            } else if (title.equals(br)) {
                enterBatchMode(true);
            } else {
                enterBatchMode(false);
            }
            return true;
        });
    }

    private void showConfigMenu(ArscDataPort.Node node, TypeBlock tb, View anchor) {
        PopupMenus.show(anchor,
                menu -> getMenuInflater().inflate(R.menu.arsc_plus_config_menu, menu),
                item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.action_open_text_editor) {
                openTextPage(tb, null);
                return true;
            } else if (itemId == R.id.action_search_in_type) {
                openSearchDialog(node.key);
                return true;
            } else if (itemId == R.id.action_copy_config) {
                ArscConfigUi.promptCopyConfig(this, data, tb, this::onConfigMutated);
                return true;
            } else if (itemId == R.id.action_rename_config) {
                ArscConfigUi.promptRenameConfig(this, data, tb, this::onConfigMutated);
                return true;
            } else if (itemId == R.id.action_export_config) {
                exportEntriesNow(ServiceLocator.get().arscDataLoader().resourcesOf(tb));
                return true;
            } else if (itemId == R.id.action_delete_config) {
                ArscConfigUi.confirmDeleteConfig(this, data, tb, this::onConfigMutated);
                return true;
            }
            return false;
        });
    }

    private void onConfigMutated() {
        markDirty();
        rebuildTree();
        refreshStrings();
        historyAdapter.refresh();
    }

    private void openTypeInfo(ArscDataPort.Node node) {
        if (node == null || node.parent == null || !(node.parent.tag instanceof SpecTypePair spec)) return;
        startActivityForResult(ArscTextActivity.createTypeInfoIntent(this, data, spec,
                node.parent.key + "/type-info"), REQ_TEXT);
    }

    void openTextPage(TypeBlock tb, String highlightName) {
        if (tb == null || data == null) return;
        String label = ServiceLocator.get().arscDataLoader().configLabel(tb);
        String pkgName = "";
        try {
            if (tb.getPackageBlock() != null) pkgName = tb.getPackageBlock().getName();
        } catch (Exception ignored) {
        }
        startActivityForResult(ArscTextActivity.createIntent(this, data, tb,
                pkgName.isEmpty() ? label : pkgName + "/" + label, highlightName), REQ_TEXT);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent intent) {
        super.onActivityResult(requestCode, resultCode, intent);
        if (requestCode == REQ_TEXT && resultCode == RESULT_OK) {
            markDirty();
            rebuildTree();
            refreshStrings();
            historyAdapter.refresh();
        }
    }

    private void promptAddEntry(String pkgName, String type) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        android.content.Context dialogContext = builder.getContext();
        EditText input = new EditText(dialogContext);
        String prefix = type.isEmpty() ? "" : type + "-";
        input.setText(prefix);
        input.setSelection(prefix.length());
        input.setSingleLine(true);
        applyDialogChrome(DialogUtil.showHorizontal(builder
                .setTitle(getString(R.string.add_to_x, type))
                .setView(UiFields.wrap(dialogContext, input, getString(R.string.name), 16))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String name = input.getText() == null ? "" : input.getText().toString().trim();
                    if (name.isEmpty() || name.equals(prefix)) {
                        feedback(R.string.enter_a_name);
                        return;
                    }
                    AppExecutors.io().execute(() -> {
                        ResourceEntry created = data.addEntry(pkgName, type, name);
                        AppExecutors.runOnUiIfAlive(ArscEditorPlusActivity.this, () -> {
                            if (created != null) {
                                markDirty();
                                rebuildTree();
                                refreshStrings();
                                historyAdapter.refresh();
                                feedback(getString(R.string.added_x, name));
                            } else {
                                feedback(R.string.add_failed);
                            }
                        });
                    });
                })));
    }

    private void confirmDeleteType(String pkgName, String type) {
        applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(getString(R.string.deletex, type))
                .setMessage(R.string.delete_entry_info)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.delete, (d, w) -> {
                    int n = data.deleteType(pkgName, type);
                    if (n > 0) {
                        data.pushHistory("Delete type " + type + " (" + n + ")", null);
                        markDirty();
                        rebuildTree();
                        refreshStrings();
                        historyAdapter.refresh();
                        feedback(getString(R.string.deleted_x_entries, n));
                    } else {
                        feedback(R.string.nothing_deleted);
                    }
                })));
    }

    private void pickZipForImport(String pkgName, String type) {
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.FILE_SELECT;
        props.extensions = new String[]{".zip", ".apk", ".apks", ".xapk"};
        props.preferenceKey = "arsc_import_zip";
        FilePickerDialog picker = new FilePickerDialog(this, props);
        picker.setTitle(getString(R.string.select_zip));
        picker.setDialogSelectionListener(files -> {
            if (files == null || files.length == 0 || files[0] == null) return;
            importZip(new File(files[0]), pkgName, type);
        });
        picker.show();
    }

    private void importZip(File zip, String pkgName, String type) {
        feedback(R.string.importing);
        AppExecutors.io().execute(() -> {
            try {
                File tmp = new File(getCacheDir(), "arsc_import_" + System.currentTimeMillis() + ".arsc");
                boolean found = false;
                try (ZipFile zf = new ZipFile(zip)) {
                    for (FileHeader fh : zf.getFileHeaders()) {
                        if (!fh.isDirectory() && fh.getFileName().endsWith("resources.arsc")) {
                            zf.extractFile(fh, getCacheDir().getAbsolutePath(), tmp.getName());
                            found = true;
                            break;
                        }
                    }
                }
                if (!found) {
                    AppExecutors.runOnUiIfAlive(ArscEditorPlusActivity.this, () -> feedback(R.string.no_resources_arsc_in_zip));
                    return;
                }
                int count = data.importFromArsc(tmp, pkgName, type);
                try {
                    tmp.delete();
                } catch (Exception ignored) {
                }
                AppExecutors.runOnUiIfAlive(ArscEditorPlusActivity.this, () -> {
                    if (count > 0) {
                        markDirty();
                        rebuildTree();
                        refreshStrings();
                        historyAdapter.refresh();
                    }
                    feedback(getString(R.string.imported_x_entries, count));
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(ArscEditorPlusActivity.this, () -> new ErrorUtil(this).showError(e));
            }
        });
    }

    private void batchImport(String pkgName, String type) {
        pickZipForImport(pkgName, type);
    }

    private void exportStrings() {
        if (data == null) return;
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.DIR_SELECT;
        props.preferenceKey = "arsc_export_strings";
        FilePickerDialog picker = new FilePickerDialog(this, props);
        picker.setTitle(getString(R.string.select_directory));
        picker.setDialogSelectionListener(files -> {
            if (files == null || files.length == 0 || files[0] == null) return;
            File dir = new File(files[0]);
            feedback(R.string.exporting);
            AppExecutors.io().execute(() -> {
                try {
                    File out = data.exportStringsXml(dir);
                    AppExecutors.runOnUiIfAlive(ArscEditorPlusActivity.this, () -> feedback(getString(R.string.exported_x, out.getName())));
                } catch (Exception e) {
                    AppExecutors.runOnUiIfAlive(ArscEditorPlusActivity.this, () -> new ErrorUtil(this).showError(e));
                }
            });
        });
        picker.show();
    }

    /**
     * Exports the APK's strings for translators. A bare {@code resources.arsc} has no APK to
     * read from, so the in-place string export above is the right tool there.
     */
    private void exportForTranslation() {
        if (data == null) return;
        if (data.apkFile() == null) {
            feedback(R.string.no_apk_for_translation);
            return;
        }
        if (translationExportDialog == null) translationExportDialog = new TranslationExportDialog(this);
        translationExportDialog.showPreviewDialog(data.apkFile());
    }

    private void importStrings() {
        if (data == null) return;
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.FILE_SELECT;
        props.extensions = new String[]{".xml"};
        props.preferenceKey = "arsc_import_strings";
        FilePickerDialog picker = new FilePickerDialog(this, props);
        picker.setTitle(getString(R.string.select_strings_file));
        picker.setDialogSelectionListener(files -> {
            if (files == null || files.length == 0 || files[0] == null) return;
            File xml = new File(files[0]);
            feedback(R.string.importing);
            AppExecutors.io().execute(() -> {
                try {
                    int n = data.importStringsXml(xml);
                    AppExecutors.runOnUiIfAlive(ArscEditorPlusActivity.this, () -> {
                        if (n > 0) {
                            markDirty();
                            rebuildTree();
                            refreshStrings();
                            historyAdapter.refresh();
                        }
                        feedback( getString(R.string.imported_x_values, n));
                    });
                } catch (Exception e) {
                    AppExecutors.runOnUiIfAlive(ArscEditorPlusActivity.this, () -> new ErrorUtil(this).showError(e));
                }
            });
        });
        picker.show();
    }

    void enterBatchMode(boolean remove) {
        batchRemove = remove;
        explorerAdapter.setBatchMode(true);
        batchBar.setVisibility(View.VISIBLE);
        MaterialButton go = batchBar.findViewWithTag("go");
        if (go != null) go.setText(getString(remove ? R.string.delete : R.string.save));
        updateBatchLabel();
    }

    void exitBatchMode() {
        explorerAdapter.setBatchMode(false);
        batchBar.setVisibility(View.GONE);
    }

    void updateBatchLabel() {
        if (batchLabel != null) batchLabel.setText(getString(R.string.selected_i, explorerAdapter.getBatchSelected()));
    }

    private List<ResourceEntry> collectBatchEntries() {
        List<ResourceEntry> out = new ArrayList<>();
        HashSet<Integer> seen = new HashSet<>();
        for (ArscDataPort.Node n : explorerAdapter.getCheckedNodes()) {
            try {
                if (n.tag instanceof TypeBlock) {
                    for (ResourceEntry re : ServiceLocator.get().arscDataLoader().resourcesOf((TypeBlock) n.tag)) {
                        if (re != null && seen.add(re.getResourceId())) out.add(re);
                    }
                } else if (n.tag instanceof SpecTypePair) {
                    for (ResourceEntry re : ServiceLocator.get().arscDataLoader().resourcesOf((SpecTypePair) n.tag)) {
                        if (re != null && seen.add(re.getResourceId())) out.add(re);
                    }
                } else if (n.tag instanceof PackageBlock) {
                    for (SpecTypePair spec : ((PackageBlock) n.tag).listSpecTypePairs()) {
                        for (ResourceEntry re : ServiceLocator.get().arscDataLoader().resourcesOf(spec)) {
                            if (re != null && seen.add(re.getResourceId())) out.add(re);
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return out;
    }

    private void onBatchGo() {
        List<ResourceEntry> all = collectBatchEntries();
        if (all.isEmpty()) {
            feedback(R.string.storage_nothing_sel);
            return;
        }
        if (batchRemove) {
            final List<ResourceEntry> entries = all;
            applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(this)
                    .setTitle(getString(R.string.delete_x_entries, entries.size()))
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string .delete, (d, w) -> {
                        int n = 0;
                        for (ResourceEntry re : entries) {
                            if (data.deleteEntry(re)) n++;
                        }
                        if (n > 0) {
                            data.pushHistory("Batch remove " + n + " entries", null);
                            markDirty();
                            rebuildTree();
                            refreshStrings();
                            historyAdapter.refresh();
                        }
                        exitBatchMode();
                        feedback(getString(R.string.removed_x, n));
                    })));
            return;
        }
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.DIR_SELECT;
        props.preferenceKey = "arsc_export_entries";
        FilePickerDialog picker = new FilePickerDialog(this, props);
        picker.setTitle(getString(R.string.select_directory));
        picker.setDialogSelectionListener(files -> {
            if (files == null || files.length == 0 || files[0] == null) return;
            promptBatchExportName(new File(files[0]), all);
        });
        picker.show();
    }

    void exportEntriesNow(List<ResourceEntry> entries) {
        if (entries == null || entries.isEmpty()) {
            feedback(R.string.nothing_to_export);
            return;
        }
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.DIR_SELECT;
        props.preferenceKey = "arsc_export_entries";
        FilePickerDialog picker = new FilePickerDialog(this, props);
        picker.setTitle(getString(R.string.select_directory));
        picker.setDialogSelectionListener(files -> {
            if (files == null || files.length == 0 || files[0] == null) return;
            promptBatchExportName(new File(files[0]), entries);
        });
        picker.show();
    }

    private void promptBatchExportName(File dir, List<ResourceEntry> entries) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        android.content.Context dialogContext = builder.getContext();
        EditText input = new EditText(dialogContext);
        input.setText("arsc_export");
        input.setSingleLine(true);
        applyDialogChrome(DialogUtil.showHorizontal(builder
                .setTitle(R.string.export_name)
                .setView(UiFields.wrap(dialogContext, input, getString(R.string.name), 16))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String base = input.getText() == null ? "" : input.getText().toString().trim();
                    if (base.isEmpty()) base = "arsc_export";
                    final String baseName = base;
                    final List<ResourceEntry> all = new ArrayList<>(entries);
                    AppExecutors.io().execute(() -> {
                        try {
                            data.exportEntries(all, dir, baseName);
                            AppExecutors.runOnUiIfAlive(ArscEditorPlusActivity.this, () -> {
                                exitBatchMode();
                                feedback(getString(R.string.exported_to_X, dir.getPath()));
                            });
                        } catch (Exception e) {
                            AppExecutors.runOnUiIfAlive(ArscEditorPlusActivity.this, () -> new ErrorUtil(this).showError(e));
                        }
                    });
                })));
    }

    private void runSearch() {
        if (data == null) return;
        final String query = lastSearchQuery == null ? "" : lastSearchQuery;
        final String type = lastSearchType == null ? getString(R.string.string) : lastSearchType;
        final String path = lastSearchPath == null ? "" : lastSearchPath;
        final boolean subfolders = lastSearchSubfolders;
        final boolean matchCase = lastMatchCase;
        final boolean regex = lastIsRegex;
        feedback(R.string.arsc_searching);
        AppExecutors.io().execute(() -> {
            final String[] SEARCH_TYPES = buildSearchTypes();
            List<ArscDataPort.SearchHit> hits;
            try {
                hits = data.search(query, type, path, subfolders, matchCase, regex, SEARCH_TYPES);
            } catch (PatternSyntaxException e) {
                // Show the pattern error instead of zero results.
                AppExecutors.runOnUiIfAlive(ArscEditorPlusActivity.this,
                        () -> InvalidRegexDialog.show(ArscEditorPlusActivity.this, e));
                return;
            }
            AppExecutors.runOnUiIfAlive(ArscEditorPlusActivity.this, () -> {
                searchAdapter.setHits(hits);
                updateSearchInfo();
                feedback(getString(R.string.x_results, hits.size()));
            });
        });
    }

    void openSearchWith(String query, String path) {
        lastSearchQuery = query == null ? "" : query;
        lastSearchPath = path == null ? "" : path;
        if (!lastSearchQuery.trim().isEmpty()) {
            ServiceLocator.get().searchHistoryStore().push("arsc_plus_search_history", lastSearchQuery);
        }
        selectPage(2);
        runSearch();
    }

    void querierStringSearch(String query) {
        lastSearchQuery = query == null ? "" : query;
        lastSearchType = getString(R.string.string);
        lastSearchPath = "";
        if (!lastSearchQuery.trim().isEmpty()) {
            ServiceLocator.get().searchHistoryStore().push("arsc_plus_search_history", lastSearchQuery);
        }
        selectPage(2);
        runSearch();
    }

    void openTextForEntry(ResourceEntry re) {
        if (re == null) return;
        TypeBlock tb = null;
        try {
            Entry e = data.defaultEntry(re);
            if (e != null) tb = e.getTypeBlock();
        } catch (Exception ignored) {
        }
        if (tb == null) {
            feedback(R.string.no_editable_value);
            return;
        }
        String name = null;
        try {
            name = re.getName();
        } catch (Exception ignored) {
        }
        openTextPage(tb, name);
    }

    void openTextForHit(ArscDataPort.SearchHit hit) {
        if (hit == null) return;
        TypeBlock tb = null;
        try {
            if (hit.sample != null) tb = hit.sample.getTypeBlock();
        } catch (Exception ignored) {
        }
        if (tb == null) {
            try {
                Entry e = data.defaultEntry(hit.entry);
                if (e != null) tb = e.getTypeBlock();
            } catch (Exception ignored) {
            }
        }
        if (tb == null) {
            feedback(R.string.no_editable_value);
            return;
        }
        String name = null;
        try {
            name = hit.entry.getName();
        } catch (Exception ignored) {
        }
        openTextPage(tb, name);
    }

    private void refreshStrings() {
        if (data == null || stringsAdapter == null) return;
        final String q = stringsFilterQuery == null ? "" : stringsFilterQuery;
        final boolean mc = stringsMatchCase;
        final boolean rx = stringsRegex;
        final boolean ex = stringsExact;
        AppExecutors.io().execute(() -> {
            // Compile the filter pattern once for all entries.
            Pattern filterPattern = null;
            if (rx && !q.isEmpty()) {
                try {
                    filterPattern = mc
                            ? Pattern.compile(q)
                            : Pattern.compile(q, Pattern.CASE_INSENSITIVE);
                } catch (PatternSyntaxException e) {
                    AppExecutors.runOnUiIfAlive(ArscEditorPlusActivity.this,
                            () -> InvalidRegexDialog.show(ArscEditorPlusActivity.this, e));
                    return;
                }
            }
            List<ResourceEntry> list = data.stringEntries("");
            Map<ResourceEntry, String> values = new LinkedHashMap<>();
            for (ResourceEntry re : list) {
                if (re == null) continue;
                String name;
                try {
                    name = re.getName();
                } catch (Exception e) {
                    continue;
                }
                String v = data.entryDisplay(re);
                if (q.isEmpty() || matchOne(name, q, mc, rx, ex, filterPattern) || matchOne(v, q, mc, rx, ex, filterPattern)) {
                    values.put(re, v == null ? "" : v);
                }
            }
            List<ResourceEntry> out = new ArrayList<>(values.keySet());
            out.sort((a, b) -> {
                String va = values.get(a);
                String vb = values.get(b);
                int c = va.compareToIgnoreCase(vb);
                if (c != 0) return c;
                try {
                    return a.getName().compareToIgnoreCase(b.getName());
                } catch (Exception e) {
                    return 0;
                }
            });
            AppExecutors.runOnUiIfAlive(ArscEditorPlusActivity.this, () -> stringsAdapter.setItems(out));
        });
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(getString(resId));
    }

    @Override
    protected void onDestroy() {
        ArscQuerier.hideFloat(this);
        super.onDestroy();
    }

    static class PagesAdapter extends RecyclerView.Adapter<PagesAdapter.PageHolder> {
        private final List<View> pages;

        PagesAdapter(List<View> pages) {
            this.pages = pages;
        }

        @NonNull
        @Override
        public PageHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            FrameLayout frame = new FrameLayout(parent.getContext());
            frame.setLayoutParams(new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            return new PageHolder(frame);
        }

        @Override
        public void onBindViewHolder(@NonNull PageHolder holder, int position) {
            View page = pages.get(position);
            if (page.getParent() instanceof ViewGroup && page.getParent() != holder.frame) {
                ((ViewGroup) page.getParent()).removeView(page);
            }
            if (holder.frame.getChildCount() == 0) {
                holder.frame.addView(page, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            }
        }

        @Override
        public int getItemCount() {
            return pages.size();
        }

        static class PageHolder extends RecyclerView.ViewHolder {
            final FrameLayout frame;

            PageHolder(@NonNull FrameLayout frame) {
                super(frame);
                this.frame = frame;
            }
        }
    }

    class HistoryAdapter extends RecyclerView.Adapter<HistoryAdapter.Holder> {
        private List<ArscDataPort.HistoryEntry> items = new ArrayList<>();

        void refresh() {
            items = data == null ? new ArrayList<>() : new ArrayList<>(data.history());
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LinearLayout row = new LinearLayout(ArscEditorPlusActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            int pad = dp(12);
            row.setPadding(pad, pad, pad, pad);
            TextView text = new TextView(ArscEditorPlusActivity.this);
            text.setTextSize(14);
            LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            MaterialButton revertBtn = UiButtons.create(
                    ArscEditorPlusActivity.this, R.string.revert, 0, UiButtons.Variant.OUTLINED);
            UiButtons.configureCompactPill(revertBtn);
            row.addView(text, textParams);
            row.addView(revertBtn);
            return new Holder(row, text, revertBtn);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            ArscDataPort.HistoryEntry entry = items.get(position);
            holder.text.setText(new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date(entry.time)) + "  " + entry.desc);
            if (entry.revert == null) {
                holder.revert.setVisibility(View.GONE);
            } else {
                holder.revert.setVisibility(View.VISIBLE);
                holder.revert.setOnClickListener(v -> {
                    try {
                        entry.revert.run();
                        markDirty();
                        rebuildTree();
                        refreshStrings();
                        refresh();
                        feedback(getString(R.string.arsc_reverted));
                    } catch (Exception e) {
                        new ErrorUtil(ArscEditorPlusActivity.this).showError(e);
                    }
                });
            }
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static class Holder extends RecyclerView.ViewHolder {
            final TextView text;
            final MaterialButton revert;

            Holder(@NonNull View itemView, TextView text, MaterialButton revert) {
                super(itemView);
                this.text = text;
                this.revert = revert;
            }
        }
    }

    class SearchAdapter extends RecyclerView.Adapter<SearchAdapter.Holder> {
        private List<ArscDataPort.SearchHit> hits = new ArrayList<>();

        void setHits(List<ArscDataPort.SearchHit> newHits) {
            hits = newHits == null ? new ArrayList<>() : newHits;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LinearLayout row = new LinearLayout(ArscEditorPlusActivity.this);
            row.setOrientation(LinearLayout.VERTICAL);
            int pad = dp(12);
            row.setPadding(pad, dp(8), pad, dp(8));
            TextView line = new TextView(ArscEditorPlusActivity.this);
            line.setTextSize(15);
            line.setTypeface(null, Typeface.BOLD);
            TextView detail = new TextView(ArscEditorPlusActivity.this);
            detail.setTextSize(13);
            detail.setTypeface(Typeface.MONOSPACE);
            row.addView(line);
            row.addView(detail);
            return new Holder(row, line, detail);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            ArscDataPort.SearchHit hit = hits.get(position);
            holder.line.setText(hit.entry.getPackageName() + "/" + hit.line);
            holder.detail.setText(hit.detail == null ? "" : hit.detail);
            holder.itemView.setOnClickListener(v -> openTextForHit(hit));
        }

        @Override
        public int getItemCount() {
            return hits.size();
        }

        static class Holder extends RecyclerView.ViewHolder {
            final TextView line;
            final TextView detail;

            Holder(@NonNull View itemView, TextView line, TextView detail) {
                super(itemView);
                this.line = line;
                this.detail = detail;
            }
        }
    }

    class StringsAdapter extends RecyclerView.Adapter<StringsAdapter.Holder> {
        private static final int COLOR_STAGED = 0xFF2E7D32;
        private List<ResourceEntry> items = new ArrayList<>();
        private final Map<ResourceEntry, String> staged = new LinkedHashMap<>();

        void setItems(List<ResourceEntry> newItems) {
            items = newItems == null ? new ArrayList<>() : newItems;
            notifyDataSetChanged();
        }

        void stage(ResourceEntry re, String newValue) {
            String current = data == null ? "" : data.entryDisplay(re);
            if (newValue == null || newValue.equals(current)) staged.remove(re);
            else staged.put(re, newValue);
            notifyDataSetChanged();
        }

        void setStaged(Map<ResourceEntry, String> next) {
            staged.clear();
            if (next != null) staged.putAll(next);
            notifyDataSetChanged();
        }

        boolean hasStaged() {
            return !staged.isEmpty();
        }

        int stagedCount() {
            return staged.size();
        }

        Map<ResourceEntry, String> stagedCopy() {
            return new LinkedHashMap<>(staged);
        }

        void clearStaged() {
            staged.clear();
            notifyDataSetChanged();
        }

        String pendingValue(ResourceEntry re) {
            String v = staged.get(re);
            return v != null ? v : (data == null ? "" : data.entryDisplay(re));
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LinearLayout row = new LinearLayout(ArscEditorPlusActivity.this);
            row.setOrientation(LinearLayout.VERTICAL);
            int pad = dp(12);
            row.setPadding(pad, dp(8), pad, dp(8));
            TextView name = new TextView(ArscEditorPlusActivity.this);
            name.setTextSize(14);
            name.setTypeface(null, Typeface.BOLD);
            TextView value = new TextView(ArscEditorPlusActivity.this);
            value.setTextSize(13);
            value.setSingleLine(true);
            value.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(name);
            row.addView(value);
            return new Holder(row, name, value);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            ResourceEntry re = items.get(position);
            holder.name.setText(re.getPackageName() + "/string/" + re.getName());
            boolean isStaged = staged.containsKey(re);
            holder.value.setText(isStaged ? staged.get(re) : data.entryDisplay(re));
            if (holder.value.getTag() == null) holder.value.setTag(holder.value.getCurrentTextColor());
            holder.value.setTextColor(isStaged ? COLOR_STAGED : (int) holder.value.getTag());
            holder.itemView.setOnClickListener(v -> {
                if (MODE_TRANSLATE.equals(mode)) showEditDialog(re, true);
                else showStageDialog(re);
            });
            holder.itemView.setOnLongClickListener(v -> {
                openTextForEntry(re);
                return true;
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static class Holder extends RecyclerView.ViewHolder {
            final TextView name;
            final TextView value;

            Holder(@NonNull View itemView, TextView name, TextView value) {
                super(itemView);
                this.name = name;
                this.value = value;
            }
        }
    }
}

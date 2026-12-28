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

package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.LightingColorFilter;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Parcelable;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.ui.common.util.SearchHistoryDropdown;
import io.github.abdurazaaqmohammed.domain.editor.SearchHistoryStore;
import io.github.abdurazaaqmohammed.feature.apk.ApkEditorSwitcher;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.InvalidRegexDialog;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.domain.editor.DocumentId;
import io.github.abdurazaaqmohammed.domain.editor.DocumentSnapshot;
import io.github.abdurazaaqmohammed.domain.editor.DexImageRepository;
import io.github.abdurazaaqmohammed.domain.editor.DexImageSnapshot;
import io.github.abdurazaaqmohammed.domain.editor.DexSaveResult;
import io.github.abdurazaaqmohammed.domain.editor.EditorSession;
import io.github.abdurazaaqmohammed.domain.editor.SaveResult;
import io.github.abdurazaaqmohammed.ui.editor.dex.DexEditorSession;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorSettingsActivity;
import io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.appcompat.app.AlertDialog;

import androidx.appcompat.widget.PopupMenu;
import androidx.appcompat.widget.SwitchCompat;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.GravityCompat;
import androidx.core.widget.NestedScrollView;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.adapter.FragmentStateAdapter;
import androidx.viewpager2.widget.ViewPager2;
import androidx.lifecycle.ViewModelProvider;
import androidx.lifecycle.ViewModel;

import com.android.tools.smali.smali2.Smali;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Future;

import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.Cursor;
import io.github.rosemoe.sora.widget.CodeEditor;
import io.github.rosemoe.sora.widget.component.EditorTextActionWindow;
import io.github.abdurazaaqmohammed.ui.editor.dex.adapter.HeaderAdapter;
import io.github.abdurazaaqmohammed.ui.editor.dex.adapter.StringAdapter;
import io.github.abdurazaaqmohammed.ui.editor.dex.adapter.TreeAdapter;
import io.github.abdurazaaqmohammed.ui.editor.dex.fragment.GraphFragment;
import io.github.abdurazaaqmohammed.ui.editor.dex.fragment.SearchFragment;
import io.github.abdurazaaqmohammed.ui.editor.dex.fragment.SmaliMethodFieldListFragment;
import io.github.abdurazaaqmohammed.ui.editor.dex.model.TreeNode;
import io.github.abdurazaaqmohammed.domain.editor.dex.CompilationOptions;
import io.github.abdurazaaqmohammed.domain.editor.dex.DexTreePort;
import io.github.abdurazaaqmohammed.domain.editor.dex.RemovalSnapshot;
import io.github.abdurazaaqmohammed.domain.editor.dex.SharedSmaliUtils;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.Smali2Java;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliHelper;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliInstructionHelper;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliMethodBody;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.DexBatchExporter;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.EditorHelper;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.EditorPositionManager;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.Notify_MT;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.RegexGuard;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.SmaliSearchText;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.UIHelper;
import io.github.abdurazaaqmohammed.ui.common.widget.FastScrollerRecyclerView;
import io.github.abdurazaaqmohammed.ui.editor.dex.views.SmaliInstructionsDialog;
import io.github.abdurazaaqmohammed.ui.editor.core.TextActionWindow;
import java.util.LinkedHashMap;
import java.util.Stack;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.android.tools.smali.dexlib2.dexbacked.DexBackedClassDef;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.snackbar.Snackbar;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.DexClassRenamer;
/**
 * DexEditorActivity: The main entry point for the DEX editor.
 * Re-sequenced and refactored for better clarity and utility.
 * Author: @developer-krushna
 */
public class DexEditorActivity extends BaseActivity {

    // --- Constants and Static State ---
    private static final long DOUBLE_PRESS_INTERVAL = 2000;
    private DexEditorSession session;

    public EditorSession obtainEditorSession(String documentKey, String initialText) {
        return session.obtainEditorSession(documentKey, initialText);
    }
    private EditorViewState retainedView;
    public volatile DexTreePort classTree;
    public boolean isChanged;
    public boolean isSaved;
    public final List<EditorTab> tabs = new ArrayList<>();
    // Legacy static fields for SmaliMethodFieldListFragment state
    public SmaliMethodFieldListFragment smaliMethodsFieldsStringsFragment = null;
    public Parcelable methodRecyclerViewState = null;
    public Parcelable stringsRecyclerViewState = null;
    public boolean wasStringsVisible = false;
    public String lastSmaliFilePath = "";
    private int currentTabIndex = -1;
    private final List<TreeNode> historyNodes = new ArrayList<>();
    private final List<String> stringList = new ArrayList<>();
    private int stringsVersion = 0;
    /** True while the toolbar subtitle shows the translation "x/y" counter. */
    public boolean translationCounterShown;
    /** Explicit tab requested via the "openTab" extra (-1 when none). The
     *  async class-tree load must not override it with the Explorer tab. */
    private int openTabRequested = -1;
    /** True while the Strings tab data is being parsed, so a repeated
     *  tab entry does not spawn a second loader / loading dialog. */
    private volatile boolean stringsLoading;
    /** Token of the in-flight Strings load.
     *  A cancelled worker clears the loading state only for its own token. */
    private volatile Object stringsLoadToken;
    /** The project path subtitle shown on non-translation tabs. */
    public String projectSubtitle;
    private final Stack<Integer> tabNavigationHistory = new Stack<>();
    private final List<SearchOrigin> searchOrigins = new ArrayList<>();
    private boolean preserveSearchOrigins;
    private boolean suppressTabHistoryPush;
    private final CompilationOptions sessionOptions = new CompilationOptions();
    private final List<TreeNode> treeRoots = new ArrayList<>();
    private final List<TreeNode> modifiedNodes = new ArrayList<>();
    // --- Member Fields ---
    public int dexVersion;
    public final List<TreeNode> searchNodes = new ArrayList<>();
    public String pendingSearchPath = null;
    public String pendingStringSearchQuery = null;
    public Runnable pendingUsageSearch = null;
    public TabsAdapter tabsAdapter;
    private boolean needsModifiedTreeRebuild = true;
    private boolean needsExplorerRefresh = false;
    private long lastBackPressTime = 0;
    private UiStorePort.Store dexPref;
    private Menu optionsMenu;
    private boolean isJavaMode = false;
    // --- UI Components ---
    private DrawerLayout drawerLayout;
    private Toolbar toolbar;
    private Toolbar drawerToolbar;
    private View drawerDexHome;
    private View drawerArscSwitch;
    private ImageView drawerDexHomeIcon;
    private ImageView drawerArscSwitchIcon;
    private TextView drawerDexHomeTitle;
    private TextView drawerArscSwitchTitle;
    private ApkEditorSwitcher.Target arscSwitchTarget;
    private ActionBarDrawerToggle drawerToggle;
    private ViewPager2 viewPager;
    private TabAdapter tabAdapter;
    private FastScrollerRecyclerView tabsRecyclerView;
    private View classListContainer;
    private ViewPager2 explorerViewPager;
    private FloatingActionButton fabDelete;
    private LinearLayout fabBackground;
    private volatile ProgressManager coreProgressDialog;
    private volatile Future<?> coreTaskFuture;
    private volatile boolean coreLoadCancelled;
    private volatile ProgressManager progressDialog;

    // ==========================================
    // Lifecycle Methods
    // ==========================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // BaseActivity already applied the registered theme plugin. Re-applying a
        // legacy style int here overrode it with a possibly different theme, which
        // is what made the tabs bar and dialogs render black in light mode.
        setContentView(R.layout.dex_editor);

        initialize(savedInstanceState);
        session = new ViewModelProvider(this).get(DexEditorSession.class);
        retainedView = new ViewModelProvider(this).get(EditorViewState.class);
        ParkedDexState parked = takeParkedState(ParkedDexState.class);
        if (parked != null) {
            session.adoptFrom(parked.session);
            retainedView.tabs.clear();
            retainedView.tabs.addAll(parked.tabs);
            retainedView.history.clear();
            retainedView.history.addAll(parked.history);
            retainedView.selectedTab = parked.selectedTab;
            retainedView.explorerTab = parked.explorerTab;
            retainedView.editorVisible = parked.editorVisible;
            retainedView.changed = parked.changed;
            retainedView.saved = parked.saved;
            retainedView.initialized = true;
        }
        try {
            session.initialize(this, getIntent(), savedInstanceState);
            initializeLogic();
        } catch (Exception e) {
            showErrorDialog(e.getMessage());
            finish();
        }
    }

    @Override
    protected void onThemeChanged() {
        io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry.applyInPlace(this);
        io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry.applyEditorChrome(this);
        updateDrawerHomeState();
        for (androidx.fragment.app.Fragment fragment : getSupportFragmentManager().getFragments()) {
            if (fragment instanceof UnifiedEditorFragment) {
                ((UnifiedEditorFragment) fragment).applyThemeInPlace();
            }
        }
    }

    @Override
    public void onCompanionSwitchRollback() {
        if (session != null) session.setParked(false);
    }

    /**
     * True when the applied theme is a light one. Resolved from the theme itself
     * rather than from a legacy style id, so it stays correct for theme plugins.
     */
    public boolean isLightTheme() {
        try {
            TypedValue value = new TypedValue();
            if (getTheme().resolveAttribute(android.R.attr.isLightTheme, value, true)) return value.data != 0;
        } catch (Exception ignored) {
        }
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                != Configuration.UI_MODE_NIGHT_YES;
    }

    /** colorOnSurface of the applied theme, with a sane fallback. */
    public int onSurfaceColor() {
        int resolved = themeColor(com.google.android.material.R.attr.colorOnSurface, 0);
        if (resolved != 0) return resolved;
        return isLightTheme() ? 0xFF1C1B1F : 0xFFE6E1E5;
    }

    /** colorSurface of the applied theme, with a sane fallback. */
    public int surfaceColor() {
        int resolved = themeColor(com.google.android.material.R.attr.colorSurface, 0);
        if (resolved != 0) return resolved;
        return isLightTheme() ? 0xFFFFFBFE : 0xFF1C1B1F;
    }

    private int themeColor(int attr, int fallback) {
        try {
            TypedValue value = new TypedValue();
            if (getTheme().resolveAttribute(attr, value, true)) {
                if (value.resourceId != 0) {
                    int color = ContextCompat.getColor(this, value.resourceId);
                    if (color != 0) return color;
                }
                if (value.data != 0) return value.data;
            }
        } catch (Exception ignored) {
        }
        return fallback;
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        retainViewState();
        if (session != null) session.saveWorkspace(state);
        super.onSaveInstanceState(state);
    }

    @Override
    protected void onDestroy() {
        if (coreProgressDialog != null) {
            coreProgressDialog.onFinished();
            coreProgressDialog.dismiss();
            coreProgressDialog = null;
        }
        if (progressDialog != null) {
            progressDialog.onFinished();
            progressDialog.dismiss();
            progressDialog = null;
        }
        boolean discard = shouldDiscardStateOnDestroy();
        if (session != null) session.setFinishedCleanly(discard);
        if (!discard) retainViewState();
        if (discard && classTree != null) classTree.setSaveStateListener((changed, saved) -> {});
        super.onDestroy();
        UnifiedEditorFragment.clearCache();
    }

    @Override
    public MinimizedEditors.ParkedState createParkedStateForMinimize() {
        if (session == null) return null;
        for (int i = 0; i < tabs.size(); i++) {
            EditorTab tab = tabs.get(i);
            UnifiedEditorFragment fragment = getFragmentAtIndex(i);
            if (fragment != null && fragment.getEditor() != null) {
                String currentText = fragment.getEditor().getText().toString();
                tab.content = currentText;
                tab.isModified = !currentText.equals(tab.originalContent);
            }
        }
        session.setParked(true);
        return new ParkedDexState(
                session,
                new ArrayList<>(tabs),
                new ArrayList<>(historyNodes),
                currentTabIndex,
                explorerViewPager != null ? explorerViewPager.getCurrentItem() : 0,
                viewPager != null && viewPager.getVisibility() == View.VISIBLE,
                isChanged,
                isSaved);
    }

    private static final class ParkedDexState implements MinimizedEditors.ParkedState {
        final DexEditorSession session;
        final List<EditorTab> tabs;
        final List<TreeNode> history;
        final int selectedTab;
        final int explorerTab;
        final boolean editorVisible;
        final boolean changed;
        final boolean saved;

        ParkedDexState(DexEditorSession session, List<EditorTab> tabs, List<TreeNode> history,
                       int selectedTab, int explorerTab, boolean editorVisible,
                       boolean changed, boolean saved) {
            this.session = session;
            this.tabs = tabs;
            this.history = history;
            this.selectedTab = selectedTab;
            this.explorerTab = explorerTab;
            this.editorVisible = editorVisible;
            this.changed = changed;
            this.saved = saved;
        }

        @Override
        public void discard() {
            session.discardParked();
            tabs.clear();
            history.clear();
        }
    }

    private void retainViewState() {
        if (retainedView == null || tabsAdapter == null) return;
        retainedView.tabs.clear();
        retainedView.tabs.addAll(tabs);
        retainedView.history.clear();
        retainedView.history.addAll(historyNodes);
        retainedView.searchOrigins.clear();
        retainedView.searchOrigins.addAll(searchOrigins);
        retainedView.selectedTab = currentTabIndex;
        retainedView.explorerTab = explorerViewPager.getCurrentItem();
        retainedView.editorVisible = viewPager.getVisibility() == View.VISIBLE;
        retainedView.changed = isChanged;
        retainedView.saved = isSaved;
        retainedView.initialized = true;
    }

    public static class EditorViewState extends ViewModel {
        final List<EditorTab> tabs = new ArrayList<>();
        final List<TreeNode> history = new ArrayList<>();
        final List<SearchOrigin> searchOrigins = new ArrayList<>();
        int selectedTab = -1;
        int explorerTab;
        boolean editorVisible;
        boolean changed;
        boolean saved;
        boolean initialized;
    }

    @SuppressLint("MissingSuperCall")
    @Override
    public void onBackPressed() {
        if (drawerLayout.isDrawerOpen(GravityCompat.START)) {
            drawerLayout.closeDrawer(GravityCompat.START);
            return;
        }

        if (isSelectionModeActive()) {
            cancelSelectionMode();
            return;
        }

        if (!searchOrigins.isEmpty()) {
            if (viewPager != null && viewPager.getVisibility() == View.VISIBLE
                    && viewPager.getTranslationX() != 0) {
                return;
            }
            if (restoreSearchOrigin()) return;
        }

        if (viewPager.getVisibility() == View.VISIBLE) {
            if (viewPager.getTranslationX() != 0) return; // Ignore back while animating
            if (!tabNavigationHistory.isEmpty()) {
                int lastIndex = tabNavigationHistory.pop();
                if (lastIndex >= 0 && lastIndex < tabs.size()) {
                    viewPager.setCurrentItem(lastIndex, true);
                    return;
                }
            }
            hideEditor();
            return;
        }

        if (!businessDirtyTabs().isEmpty() || isChanged) {
            showExitConfirmation();
            return;
        }

        if (isCompilationOptionsActive()) {
            // Active stripping options are only unsaved work when they would actually
            // change the dexes - a dex with no debug info to strip needs no prompt.
            confirmExitIfOptionsEffective();
            return;
        }

        promptDoublePressExit();
    }

    private void promptDoublePressExit() {
        long currentTime = System.currentTimeMillis();
        if (currentTime - lastBackPressTime < DOUBLE_PRESS_INTERVAL) {
            exitActivity();
        } else {
            lastBackPressTime = currentTime;
            MpFeedback.show(this, "Press back again to exit", null);
        }
    }

    /** Cache of the last no-op scan: key serializes the options the verdict belongs to. */
    private String optionsEffectCacheKey;
    private boolean optionsEffectCacheValue;

    private String optionsEffectKey() {
        CompilationOptions options = classTree != null
                ? classTree.getCompilationOptions() : sessionOptions;
        return options.dexVersion + "|" + options.removeAllDebug + "|" + options.removeDebugSource
                + "|" + options.removeDebugLine + "|" + options.removeDebugParam
                + "|" + options.removeDebugPrologue + "|" + options.removeDebugLocal;
    }

    /**
     * Decides whether the exit prompt is needed while compilation options are active but no
     * tab was edited: scans the loaded dexes for debug info the options would strip, so a
     * dex that has nothing to remove exits without the "Unsaved changes" dialog. The scan
     * runs off the UI thread (large dexes) and its verdict is cached per options state.
     */
    private void confirmExitIfOptionsEffective() {
        String key = optionsEffectKey();
        if (key.equals(optionsEffectCacheKey)) {
            if (optionsEffectCacheValue) showExitConfirmation();
            else promptDoublePressExit();
            return;
        }

        final ProgressManager progress = new ProgressManager(this, true)
                .setOperation(R.string.processing)
                .setText(getString(R.string.processing))
                .setCancellable(true)
                .setHideable(false)
                .show();

        final CompilationOptions options = classTree != null
                ? classTree.getCompilationOptions() : sessionOptions;
        final DexTreePort tree = classTree;
        Future<?> task = AppExecutors.io().submit(() -> {
            // Fail safe: any scan trouble falls back to prompting.
            boolean effective = true;
            try {
                effective = tree != null && tree.optionsWouldChangeOutput(options);
                if (progress.isCancelling() || Thread.currentThread().isInterrupted()) return;
                final boolean finalEffective = effective;
                AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () -> {
                    if (progress.isCancelling()) return;
                    optionsEffectCacheKey = key;
                    optionsEffectCacheValue = finalEffective;
                    if (finalEffective) showExitConfirmation();
                    else promptDoublePressExit();
                });
            } catch (Throwable t) {
                t.printStackTrace();
                if (progress.isCancelling() || Thread.currentThread().isInterrupted()) return;
                final boolean finalEffective = effective;
                AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () -> {
                    if (progress.isCancelling()) return;
                    optionsEffectCacheKey = key;
                    optionsEffectCacheValue = finalEffective;
                    if (finalEffective) showExitConfirmation();
                    else promptDoublePressExit();
                });
            } finally {
                progress.onFinished();
                progress.dismiss();
            }
        });
        progress.bindFuture(task);
    }


    // ==========================================
    // Initialization & UI Setup
    // ==========================================

    private void initialize(Bundle ignoredSavedInstanceState) {
        drawerLayout = findViewById(R.id.drawer_layout);
        classListContainer = findViewById(R.id.class_list_container);
        viewPager = findViewById(R.id.view_pager);
        tabsRecyclerView = findViewById(R.id.tabs_recycler_view);
        toolbar = findViewById(R.id._toolbar);
        setSupportActionBar(toolbar);

        drawerToolbar = findViewById(R.id.drawer_toolbar);
        drawerToolbar.setOverflowIcon(ContextCompat.getDrawable(this, R.drawable.baseline_more_vert_24));
        if (drawerToolbar.getOverflowIcon() != null) {
            DrawableCompat.setTint(drawerToolbar.getOverflowIcon(), onSurfaceColor());
        }
        setupDrawerToolbar();

        if (tabsRecyclerView != null && tabsRecyclerView.getParent() instanceof ViewGroup drawerParent) {
            int rvIndex = drawerParent.indexOfChild(tabsRecyclerView);
            ApkEditorSwitcher.DrawerSwitchRow homeRow = ApkEditorSwitcher.buildDrawerSwitchRow(
                    this, R.string.dex_editor_plus, onSurfaceColor(), surfaceColor());
            ApkEditorSwitcher.DrawerSwitchRow arscRow = ApkEditorSwitcher.buildDrawerSwitchRow(
                    this, R.string.arsc_editor_plus, onSurfaceColor(), surfaceColor());
            arscRow.root.setVisibility(View.GONE);
            View divider = new View(this);
            divider.setBackgroundColor(themeColor(com.google.android.material.R.attr.colorOutlineVariant, 0x44888888));
            divider.setAlpha(0.4f);
            int dividerH = Math.max(1, (int) TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, 1, getResources().getDisplayMetrics()));
            drawerParent.addView(homeRow.root, rvIndex, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            drawerParent.addView(arscRow.root, rvIndex + 1, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            drawerParent.addView(divider, rvIndex + 2, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dividerH));
            tabsRecyclerView.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            drawerDexHome = homeRow.root;
            drawerDexHomeIcon = homeRow.icon;
            drawerDexHomeTitle = homeRow.title;
            drawerArscSwitch = arscRow.root;
            drawerArscSwitchIcon = arscRow.icon;
            drawerArscSwitchTitle = arscRow.title;
        }
        if (drawerDexHome != null) {
            drawerDexHome.setOnClickListener(v -> {
                hideEditor();
                if (drawerLayout != null) drawerLayout.closeDrawer(GravityCompat.START);
            });
        }
        if (drawerArscSwitch != null) {
            drawerArscSwitch.setOnClickListener(v -> {
                if (arscSwitchTarget == null) return;
                if (session == null || classTree == null) {
                    MpFeedback.show(this, this.getString(R.string.loading), null);
                    return;
                }
                if (drawerLayout != null) drawerLayout.closeDrawer(GravityCompat.START);
                ApkEditorSwitcher.switchDexToArsc(this, arscSwitchTarget);
            });
        }
        updateDrawerHomeState();
        final Intent launchIntentForSwitch = getIntent();
        AppExecutors.io().execute(() -> {
            ApkEditorSwitcher.Target resolvedArsc = ApkEditorSwitcher.resolveArscFromDex(launchIntentForSwitch);
            if (resolvedArsc != null) {
                AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () -> {
                    arscSwitchTarget = resolvedArsc;
                    if (drawerToolbar != null) {
                        drawerToolbar.setSubtitle(resolvedArsc.displayName);
                    }
                    if (drawerArscSwitch != null) {
                        drawerArscSwitch.setVisibility(View.VISIBLE);
                        updateDrawerHomeState();
                    }
                });
            }
        });

        drawerToggle = new ActionBarDrawerToggle(this, drawerLayout, toolbar, R.string.navigation_drawer_open, R.string.navigation_drawer_close);
        drawerLayout.addDrawerListener(drawerToggle);
        drawerLayout.addDrawerListener(new DrawerLayout.SimpleDrawerListener() {
            @Override
            public void onDrawerOpened(View drawerView) {
                updateDrawerHomeState();
                updateDrawerMenuState();

                if (viewPager.getVisibility() == View.VISIBLE && currentTabIndex >= 0 && currentTabIndex < tabs.size()) {
                    tabsRecyclerView.scrollToPosition(currentTabIndex);
                }
            }
        });
        drawerToggle.syncState();

        tabAdapter = new TabAdapter(this);
        viewPager.setAdapter(tabAdapter);
        viewPager.setOffscreenPageLimit(10);
        viewPager.setUserInputEnabled(false);
        viewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                int previousIndex = currentTabIndex;
                currentTabIndex = position;

                // Targeted updates to reduce lag
                if (previousIndex >= 0 && previousIndex < tabs.size()) {
                    tabsAdapter.notifyItemChanged(previousIndex);
                }
                if (position >= 0 && position < tabs.size()) {
                    tabsAdapter.notifyItemChanged(position);
                }
                updateDrawerHomeState();

                updateToolbar();
                if (drawerLayout.isDrawerOpen(GravityCompat.START) && position >= 0 && position < tabs.size()) {
                    tabsRecyclerView.scrollToPosition(position);
                }
            }
        });

        tabsRecyclerView.setTrackVisible(false);
        tabsRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        tabsAdapter = new TabsAdapter();
        tabsRecyclerView.setAdapter(tabsAdapter);
        setupTabsTouchHelper();

        fabDelete = findViewById(R.id.fab_delete);
        fabDelete.setOnClickListener(new DeleteButtonClickListener());

        initializeExplorerTabs();
        initializeFab();
        dexPref = ServiceLocator.get().uiStore().open("dexPref");
    }

    private void initializeExplorerTabs() {
        TabLayout explorerTabLayout = findViewById(R.id.explorer_tab_layout);
        explorerViewPager = findViewById(R.id.explorer_view_pager);

        ExplorerTabAdapter explorerTabAdapter = new ExplorerTabAdapter(this);
        explorerViewPager.setAdapter(explorerTabAdapter);
        explorerViewPager.setOffscreenPageLimit(1);

        // Optimize drag sensitivity for smoother tab switching
        reduceDragSensitivity(explorerViewPager);

        new TabLayoutMediator(explorerTabLayout, explorerViewPager, (tab, position) -> {
            String[] titles = {getString(R.string.explorer), getString(R.string.history_tab), getString(R.string.search_tab), getString(R.string.strings_tab)};
            tab.setText(titles[position]);
        }).attach();

        explorerTabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                // Default behavior handled by ViewPager2
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
                int position = tab.getPosition();
                Fragment fragment = getSupportFragmentManager().findFragmentByTag("f" + (2000 + position));
                if (fragment != null && fragment.getView() != null) {
                    RecyclerView rv = null;
                    if (fragment instanceof ExplorerPageFragment) {
                        rv = ((ExplorerPageFragment) fragment).rv;
                    } else if (fragment instanceof SearchFragment) {
                        rv = fragment.getView().findViewById(R.id.search_results_rv);
                    }

                    if (rv != null) {
                        rv.scrollToPosition(0);
                    }
                }
            }
        });

        explorerViewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                if (position == 3 && stringList.isEmpty()) loadStrings();
                refreshExplorerPage(position);
                if (position != 3 && getSupportActionBar() != null && translationCounterShown) {
                    // Leaving the translation tab: restore the project subtitle.
                    translationCounterShown = false;
                    setToolbarSubtitle(projectSubtitle);
                }
            }
        });
        int openTab = getIntent().getIntExtra("openTab", -1);
        openTabRequested = openTab;
        if (openTab >= 0 && openTab < 4 && explorerViewPager != null) explorerViewPager.setCurrentItem(openTab, false);
    }

    private void initializeLogic() {
        // Pre-initialize heavy components in background to avoid lag on first editor open
        AppExecutors.io().execute(() -> {
            SmaliInstructionHelper.init(getApplicationContext());
            UnifiedEditorFragment.ensureLanguageInitialized(getApplicationContext());
        });

        tabs.clear();
        tabNavigationHistory.clear();
        searchOrigins.clear();
        currentTabIndex = -1;
        isChanged = false;
        isSaved = false;

        EditorPositionManager.getInstance(this).clear();

        if (retainedView.initialized) {
            tabs.addAll(retainedView.tabs);
            historyNodes.addAll(retainedView.history);
            searchOrigins.addAll(retainedView.searchOrigins);
            isChanged = retainedView.changed;
            isSaved = retainedView.saved;
            explorerViewPager.setCurrentItem(retainedView.explorerTab, false);
        }
        tabAdapter.notifyDataSetChanged();
        tabsAdapter.notifyDataSetChanged();

        List<String> dexPaths = getIntent().getStringArrayListExtra("SelectedDexFiles");
        isJavaMode = getIntent().getBooleanExtra("java_mode", false);
        if (isJavaMode) {
            setTitle(getString(R.string.dex_editor_plus) + " [" + getString(R.string.java_mode) + "]");
        } else {
            setTitle(R.string.dex_editor_plus);
        }
        showProcessingProgress(true);
        // Destructive action color from the applied theme, not a literal.
        fabDelete.setBackgroundTintList(ColorStateList.valueOf(
                themeColor(com.google.android.material.R.attr.colorError, 0xFFF44336)));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            fabDelete.setImageTintList(ColorStateList.valueOf(0xFFFFFFFF));
        } else fabDelete.setColorFilter(new LightingColorFilter(Color.BLACK, 0xFFFFFFFF));
        fabDelete.hide();

        if (dexPaths != null && !dexPaths.isEmpty()) {
            coreTaskFuture = AppExecutors.io().submit(new LoadDexTask());
        } else {
            showErrorDialog("No DEX files provided");
            finish();
        }
    }

    public void loadStrings() {
        if (classTree == null) return;
        if (stringsLoading) return;
        stringsLoading = true;
        final Object loadToken = new Object();
        stringsLoadToken = loadToken;
        showProcessingProgress(true);
        coreTaskFuture = AppExecutors.io().submit(() -> {
            try {
                if (coreLoadCancelled || Thread.currentThread().isInterrupted()) {
                    finishCancelledStringsLoad(loadToken);
                    return;
                }
                final List<String> strings = classTree.getAllStrings();
                if (coreLoadCancelled || Thread.currentThread().isInterrupted()) {
                    finishCancelledStringsLoad(loadToken);
                    return;
                }
                // ClassTree.getAllStrings() already returns a sorted list.
                AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () -> {
                    stringsLoading = false;
                    stringList.clear();
                    stringList.addAll(strings);
                    stringsVersion++;
                    refreshExplorerPage(3);
                    // Refresh the toolbar counter from the source of truth —
                    // an adapter built before the data landed would report 0/0.
                    updateTranslationCounter(0, stringList.size());
                    showProcessingProgress(false);
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () -> {
                    stringsLoading = false;
                    showProcessingProgress(false);
                    if (!coreLoadCancelled && !TransferCancelledException.isCancellation(e)) {
                        showErrorDialog("Failed to load strings: " + e.getMessage());
                    }
                });
            }
        });
    }

    /** Clears the loading state after an early Strings worker exit.
     *  The token check prevents hiding a newer load dialog. */
    private void finishCancelledStringsLoad(Object token) {
        // Clear the pooled thread's interrupt flag so the next task on it
        // does not see a stale interrupt.
        Thread.interrupted();
        AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () -> {
            if (stringsLoadToken == token) {
                stringsLoadToken = null;
                stringsLoading = false;
                showProcessingProgress(false);
            }
        });
    }

    private void setupTabsTouchHelper() {
        ItemTouchHelper.Callback callback = new ItemTouchHelper.SimpleCallback(
                ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0) {
            @Override
            public boolean onMove(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder, @NonNull RecyclerView.ViewHolder target) {
                int fromPos = viewHolder.getBindingAdapterPosition();
                int toPos = target.getBindingAdapterPosition();
                if (fromPos < 0 || toPos < 0 || fromPos >= tabs.size() || toPos >= tabs.size()) return false;

                int fromTab = fromPos;
                int toTab = toPos;

                EditorTab movedTab = tabs.remove(fromTab);
                tabs.add(toTab, movedTab);

                if (currentTabIndex == fromTab) currentTabIndex = toTab;
                else if (fromTab < currentTabIndex && toTab >= currentTabIndex) currentTabIndex--;
                else if (fromTab > currentTabIndex && toTab <= currentTabIndex) currentTabIndex++;

                tabAdapter.notifyItemMoved(fromTab, toTab);
                tabsAdapter.notifyItemMoved(fromPos, toPos);
                return true;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
            }

            @Override
            public int getSwipeDirs(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
                return 0;
            }

            @Override
            public int interpolateOutOfBoundsScroll(@NonNull RecyclerView recyclerView, int viewSize, int viewSizeOutOfBounds, int totalSize, long msSinceStartScroll) {
                return io.github.abdurazaaqmohammed.ui.common.util.ProgressiveEdgeScroller.interpolateOutOfBoundsScroll(viewSize, viewSizeOutOfBounds, totalSize, msSinceStartScroll);
            }
        };
        new ItemTouchHelper(callback).attachToRecyclerView(tabsRecyclerView);
    }

    // ==========================================
    // Toolbar & Menu Management
    // ==========================================

    private void updateToolbar() {
        if (getSupportActionBar() == null) return;

        boolean editorVisible = viewPager.getVisibility() == View.VISIBLE && currentTabIndex != -1 && currentTabIndex < tabs.size();
        if (editorVisible) {
            getSupportActionBar().setTitle(tabs.get(currentTabIndex).title);
            getSupportActionBar().setSubtitle(null);
        } else {
            getSupportActionBar().setTitle(R.string.dex_editor_plus);
            if (explorerViewPager != null && explorerViewPager.getCurrentItem() == 3 && translationCounterShown) {
                // Keep the translation counter; it tracks the strings tab.
                return;
            }
            setToolbarSubtitle(null);
        }
        drawerToggle.setDrawerIndicatorEnabled(true);
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        drawerToggle.syncState();
        invalidateOptionsMenu();
    }

    public void setToolbarSubtitle(String subtitle) {
        projectSubtitle = subtitle;
        if (getSupportActionBar() == null) return;
        if (viewPager.getVisibility() != View.VISIBLE) {
            getSupportActionBar().setSubtitle((subtitle == null || subtitle.isEmpty()) ? "Temporary project" : subtitle.replace("/", "."));
        } else {
            getSupportActionBar().setSubtitle(subtitle);
        }
    }

    public void setToolbarTitle(String title) {
        if (getSupportActionBar() == null) return;
        getSupportActionBar().setTitle(title);
    }

    public void toggleDrawer() {
        if (drawerLayout.isDrawerOpen(GravityCompat.START))
            drawerLayout.closeDrawer(GravityCompat.START);
        else drawerLayout.openDrawer(GravityCompat.START);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        this.optionsMenu = menu;
        getMenuInflater().inflate(viewPager.getVisibility() == View.VISIBLE ? R.menu.editor_menu : R.menu.dex_editor_main_menu, menu);
        tintMenuIcons(menu);
        if (toolbar != null) {
            PopupMenus.installOverflowButtonLongClick(toolbar, this::minimizeThis);
        }
        return true;
    }

    /**
     * The editor menu icons are white resources; on a light toolbar they were
     * white-on-white and effectively invisible. Tint every icon (submenus
     * included) with the theme's on-surface color so they stay readable on
     * both light and dark toolbars.
     */
    private void tintMenuIcons(Menu menu) {
        try {
            int tint = onSurfaceColor();
            for (int i = 0; i < menu.size(); i++) {
                tintMenuItemAndSubmenu(menu.getItem(i), tint);
            }
        } catch (Exception ignored) {
        }
    }

    private void tintMenuItemAndSubmenu(MenuItem item, int tint) {
        if (item.getIcon() != null) {
            DrawableCompat.setTint(item.getIcon(), tint);
        }
        if (item.hasSubMenu()) {
            Menu submenu = item.getSubMenu();
            for (int i = 0; i < submenu.size(); i++) {
                tintMenuItemAndSubmenu(submenu.getItem(i), tint);
            }
        }
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        tintMenuIcons(menu);
        MenuItem toggleMode = menu.findItem(R.id.action_toggle_java_mode);
        if (toggleMode != null) {
            toggleMode.setTitle(isJavaMode ? R.string.switch_to_smali_mode : R.string.switch_to_java_mode);
        }
        MenuItem resolveResItem = menu.findItem(R.id.resolve_resource_ids);
        if (viewPager.getVisibility() == View.VISIBLE && currentTabIndex != -1 && currentTabIndex < tabs.size()) {
            EditorTab tab = tabs.get(currentTabIndex);
            boolean isSmali = tab.type == 0;
            boolean isJava = tab.type == 1;
            boolean isGraph = tab.type == 2;

            menu.findItem(R.id.undo).setVisible(isSmali);
            menu.findItem(R.id.redo).setVisible(isSmali);

            MenuItem saveItem = menu.findItem(R.id.save);
            saveItem.setVisible(isSmali);
            boolean saveEnabled;
            if (isSmali) {
                UnifiedEditorFragment currentFragment = getCurrentFragment();
                saveEnabled = currentFragment != null && currentFragment.isBusinessDirty();
            } else {
                saveEnabled = tab.isModified;
            }
            saveItem.setEnabled(saveEnabled);
            if (saveItem.getIcon() != null) saveItem.getIcon().setAlpha(saveEnabled ? 255 : 100);

            menu.findItem(R.id.navigation).setVisible(isSmali);
            menu.findItem(R.id.edit_menu).setVisible(isSmali);

            // Sub-items in "More"
            menu.findItem(R.id.smali2java).setVisible(isSmali).setEnabled(Build.VERSION.SDK_INT > 23);
            MenuItem viewSmaliItem = menu.findItem(R.id.view_smali);
            if (viewSmaliItem != null) viewSmaliItem.setVisible(isJava);
            menu.findItem(R.id.smali_instruction).setVisible(isSmali);

            MenuItem jumpToLine = menu.findItem(R.id.jumpToLine);
            if (jumpToLine != null) jumpToLine.setVisible(!isGraph);
            if (resolveResItem != null) resolveResItem.setVisible(isSmali);

            MenuItem cleanControlFlow = menu.findItem(R.id.clean_control_flow);
            if (cleanControlFlow != null) cleanControlFlow.setVisible(isSmali);

            // Same options the regular text editor offers, available for smali
            // and plain text tabs alike (graph tabs have no text cursor).
            int[] commonItems = {R.id.search, R.id.syntax, R.id.previous_position,
                    R.id.next_position, R.id.start_of_line, R.id.end_of_line,
                    R.id.action_search_panel};
            for (int commonId : commonItems) {
                MenuItem commonItem = menu.findItem(commonId);
                if (commonItem != null) commonItem.setVisible(!isGraph);
            }

            MenuItem readOnlyItem = menu.findItem(R.id.read_only);
            readOnlyItem.setVisible(isSmali);
            readOnlyItem.setChecked(tab.isReadOnly);// preserve the read-only feature for targeted tab only

            MenuItem wrapItem = menu.findItem(R.id.wrap_text);
            if (wrapItem != null) {
                wrapItem.setVisible(!isGraph);
                UiStorePort.Store ep = ServiceLocator.get().uiStore().open("editor_prefs");
                wrapItem.setChecked(ep.getBoolean("wrap_text", ep.getBoolean("pref_word_wrap", false)));
            }
            handleUndoRedo();
        } else {
            if (resolveResItem != null) resolveResItem.setVisible(false);
            MenuItem cleanControlFlow = menu.findItem(R.id.clean_control_flow);
            if (cleanControlFlow != null) cleanControlFlow.setVisible(false);
        }
        return super.onPrepareOptionsMenu(menu);
    }


    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (drawerToggle.onOptionsItemSelected(item)) {
            return true;
        }

        int id = item.getItemId();

        if (id == R.id.resolve_resource_ids) {
            resolveResourceIdsInCurrentSmali();
            return true;
        }
        if (id == R.id.action_compile) {
            new SaveAndExitClickListener().onClick(null, 0);
            return true;
        } else if (id == R.id.action_toggle_java_mode) {
            isJavaMode = !isJavaMode;
            if (isJavaMode) {
                setTitle(getString(R.string.dex_editor_plus) + " [" + getString(R.string.java_mode) + "]");
                MpFeedback.show(this, this.getString(R.string.java_mode), null);
            } else {
                setTitle(R.string.dex_editor_plus);
                MpFeedback.show(this, this.getString(R.string.smali_mode), null);
            }
            invalidateOptionsMenu();
            return true;
        } else if (id == R.id.action_preferences) {
            showCompilationOptionsDialog();
            return true;
        } else if (id == R.id.action_exit) {
            onBackPressed();
            return true;
        }

        if (viewPager.getVisibility() == View.VISIBLE && currentTabIndex != -1 && currentTabIndex < tabs.size()) {
            EditorTab tab = tabs.get(currentTabIndex);

            if (id == R.id.close) {
                closeTabWithPrompt(currentTabIndex);
                return true;
            } else if (id == R.id.preference) {
                Intent editorSettingsIntent = new Intent(DexEditorActivity.this, EditorSettingsActivity.class);
                editorSettingsIntent.putExtra("from_dex", true);
                startActivity(editorSettingsIntent);
                return true;
            }

            if (tab.type == 2) { // Graph
                return super.onOptionsItemSelected(item);
            }

            UnifiedEditorFragment editorFragment = getCurrentFragment();
            if (editorFragment == null) return super.onOptionsItemSelected(item);

            CodeEditor editor = editorFragment.getEditor();

            if (id == R.id.undo) {
                editorFragment.undoFromBusiness();
                handleUndoRedo();
                return true;
            } else if (id == R.id.redo) {
                editorFragment.redoFromBusiness();
                handleUndoRedo();
                return true;
            } else if (id == R.id.save) {
                saveCurrentTab();
                return true;
            } else if (id == R.id.search) {
                editorFragment.showSearchPanel();
                return true;
            } else if (id == R.id.action_search_panel) {
                editorFragment.showSearchPanel();
                return true;
            } else if (id == R.id.syntax) {
                editorFragment.showSyntaxDialog();
                return true;
            } else if (id == R.id.previous_position) {
                editorFragment.navigateHistory(false);
                return true;
            } else if (id == R.id.next_position) {
                editorFragment.navigateHistory(true);
                return true;
            } else if (id == R.id.start_of_line) {
                editorFragment.jumpToStartOfLine();
                return true;
            } else if (id == R.id.end_of_line) {
                editorFragment.jumpToEndOfLine();
                return true;
            } else if (id == R.id.navigation) {
                editorFragment.showMethodFieldList();
                return true;
            } else if (id == R.id.copy_line) {
                EditorHelper.copyLine(editor);
                return true;
            } else if (id == R.id.cut_line) {
                EditorHelper.cutLine(editor);
                return true;
            } else if (id == R.id.delete_line) {
                EditorHelper.deleteLine(editor);
                return true;
            } else if (id == R.id.empty_line) {
                EditorHelper.emptyLine(editor);
                return true;
            } else if (id == R.id.replace_line) {
                EditorHelper.replaceLine(editor);
                return true;
            } else if (id == R.id.duplicate_line) {
                EditorHelper.duplicateLine(editor);
                return true;
            } else if (id == R.id.convert_uppercase) {
                EditorHelper.convertSelectedTextCase(editor, true);
                return true;
            } else if (id == R.id.convert_lowercase) {
                EditorHelper.convertSelectedTextCase(editor, false);
                return true;
            } else if (id == R.id.increase_indent) {
                EditorHelper.indent(editor, true);
                return true;
            } else if (id == R.id.decrease_indent) {
                EditorHelper.indent(editor, false);
                return true;
            } else if (id == R.id.toggle_comment) {
                toggleComment(editorFragment);
                return true;
            } else if (id == R.id.compress_code) {
                if (editorFragment != null) editorFragment.compressCurrentDocument();
                return true;
            } else if (id == R.id.format_code) {
                if (editorFragment != null) editorFragment.formatCurrentDocument();
                return true;
            } else if (id == R.id.clean_control_flow) {
                if (editorFragment != null) editorFragment.cleanControlFlow();
                return true;
            } else if (id == R.id.customize_edit_menu) {
                startActivity(new Intent(DexEditorActivity.this, EditFloatingMenusActivity.class));
                return true;
            } else if (id == R.id.jumpToLine) {
                showJumpToLineDialog(editorFragment);
                return true;
            } else if (id == R.id.wrap_text) {
                item.setChecked(!item.isChecked());
                UiStorePort.Store ep = ServiceLocator.get().uiStore().open("editor_prefs");
                boolean antiWordBreak = ep.getBoolean("pref_wrap_without_splitting_words", true);
                editor.setWordwrap(item.isChecked(), antiWordBreak, true);
                ep.edit().putBoolean("wrap_text", item.isChecked()).putBoolean("pref_word_wrap", item.isChecked()).apply();
                return true;
            } else if (id == R.id.read_only) {
                tab.isReadOnly = !tab.isReadOnly;
                item.setChecked(tab.isReadOnly);
                editor.setEditable(!tab.isReadOnly);
                return true;
            } else if (id == R.id.smali_instruction) {
                String instruction = getCurrentLineSmaliInstruction(editorFragment);
                if (instruction != null) {
                    new SmaliInstructionsDialog(this, "smali_instructions.txt", instruction).show();
                } else {
                    new SmaliInstructionsDialog(this, "smali_instructions.txt").show();
                }
                return true;
            } else if (id == R.id.smali2java) {
                smali2java(editorFragment);
                return true;
            } else if (id == R.id.view_smali) {
                if (currentTabIndex >= 0 && currentTabIndex < tabs.size()) {
                    openClassInSmali(tabs.get(currentTabIndex).className);
                }
                return true;
            }
        }
        return super.onOptionsItemSelected(item);
    }

    // get the smali instruction from cursor position in editor
    public String getCurrentLineSmaliInstruction(UnifiedEditorFragment fragment) {
        CodeEditor editor = fragment.getEditor();
        Cursor cursor = editor.getCursor();
        Content content = editor.getText();

        int line = cursor.getLeftLine();
        String lineText = content.getLineString(line);
        String trimmed = lineText.trim();

        if (trimmed.isEmpty()) {
            return null;
        }

        int endOfFirstWord = 0;
        while (endOfFirstWord < trimmed.length()) {
            char c = trimmed.charAt(endOfFirstWord);
            if (Character.isWhitespace(c)) break;
            if (c == '{' || c == '}' || c == ';') break;
            endOfFirstWord++;
        }

        String firstWord = trimmed.substring(0, endOfFirstWord);
        return SmaliInstructionHelper.isSmaliInstruction(firstWord) ? firstWord : null;
    }

    public void syncCurrentTabReadOnly(boolean readOnly) {
        if (currentTabIndex < 0 || currentTabIndex >= tabs.size()) return;
        tabs.get(currentTabIndex).isReadOnly = readOnly;
        invalidateOptionsMenu();
    }

    public void closeCurrentTab() {
        int index = viewPager != null ? viewPager.getCurrentItem() : currentTabIndex;
        closeTabWithPrompt(index);
    }

    public void reloadCurrentTab() {
        final int index = viewPager != null ? viewPager.getCurrentItem() : currentTabIndex;
        if (index < 0 || index >= tabs.size()) return;
        final EditorTab tab = tabs.get(index);
        final UnifiedEditorFragment fragment = getFragmentAtIndex(index);
        if (tab == null || fragment == null || classTree == null || (tab.type != 0 && tab.type != 1)) {
            return;
        }
        Runnable perform = () -> {
            final ProgressManager pd = new ProgressManager(this, true)
                    .setOperation(R.string.reload_file)
                    .setText(getString(R.string.loading))
                    .setCancellable(true)
                    .setHideable(false)
                    .show();
            Future<?> task = AppExecutors.io().submit(() -> {
                try {
                    String fresh;
                    if (tab.type == 1) {
                        fresh = decompileTabToJava(tab);
                    } else {
                        fresh = readClassSmaliFromTree(tab.className);
                    }
                    if (pd.isCancelling() || Thread.currentThread().isInterrupted()) return;
                    if (fresh == null) fresh = "";
                    final String reloaded = fresh;
                    AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () -> {
                        if (pd.isCancelling()) return;
                        fragment.replaceTextUndoable(reloaded);
                        tab.content = reloaded;
                        tab.originalContent = reloaded;
                        // Type-0 smali tabs project dirty state from the business session.
                        tab.isModified = tab.type == 0 && fragment.isBusinessDirty();
                        int tabIndex = tabs.indexOf(tab);
                        if (tabIndex >= 0 && tabsAdapter != null) {
                            tabsAdapter.notifyItemChanged(tabIndex);
                        }
                        handleUndoRedo();
                        invalidateOptionsMenu();
                    });
                } catch (Throwable e) {
                    if (pd.isCancelling() || Thread.currentThread().isInterrupted()
                            || TransferCancelledException.isCancellation(e)) return;
                    AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () ->
                            showErrorDialog(e.getMessage() != null ? e.getMessage() : e.toString()));
                } finally {
                    pd.onFinished();
                    pd.dismiss();
                }
            });
            pd.bindFuture(task);
        };
        boolean hasUnsavedChanges = tab.type == 0 ? fragment.isBusinessDirty() : tab.isModified;
        if (hasUnsavedChanges) {
            AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                    .setTitle(R.string.unsaved_changes)
                    .setMessage(R.string.hex_discard_unsaved)
                    .setPositiveButton(R.string.reload_file, (d, w) -> perform.run())
                    .setNegativeButton(android.R.string.cancel, null));
            AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
            AppFont.applyTo(dialog.findViewById(android.R.id.message));
            AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
            AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        } else {
            perform.run();
        }
    }

    private String readClassSmaliFromTree(String className) throws Exception {
        if (classTree == null || className == null) return null;
        ClassDef def = classTree.getClassMap() != null ? classTree.getClassMap().get(className) : null;
        if (def != null) {
            return classTree.getSmaliByType(def);
        }
        return classTree.getPendingSmaliMap() != null
                ? classTree.getPendingSmaliMap().get(className) : null;
    }

    private String decompileClassToJava(String className) throws Exception {
        int ver = dexVersion;
        try {
            if (classTree != null) ver = classTree.getOpenedDexVersion();
        } catch (Exception ignored) {}
        ClassDef def = classTree != null && classTree.getClassMap() != null ? classTree.getClassMap().get(className) : null;
        if (def != null) {
            return Smali2Java.translate(def, ver);
        }
        String smali = classTree != null && classTree.getPendingSmaliMap() != null
                ? classTree.getPendingSmaliMap().get(className) : null;
        return Smali2Java.translate(smali != null ? smali : "", ver);
    }

    private String decompileTabToJava(EditorTab tab) throws Exception {
        if (!TextUtils.isEmpty(tab.javaMethodName)) {
            int ver = dexVersion;
            try {
                if (classTree != null) ver = classTree.getOpenedDexVersion();
            } catch (Exception ignored) {}
            String smali = readClassSmaliFromTree(tab.className);
            String methodSmali = SmaliMethodBody.extractMethodSmali(smali, tab.javaMethodName);
            if (!methodSmali.isEmpty()) {
                return Smali2Java.translate(methodSmali, ver);
            }
        }
        return decompileClassToJava(tab.className);
    }

    // when closing the editor fragment tab if the class is edited then there will be a prompt for
    private void closeTabWithPrompt(int index) {
        if (index < 0 || index >= tabs.size()) return;
        final EditorTab tab = tabs.get(index);
        final String className = tab.className;

        UnifiedEditorFragment fragment = getFragmentAtIndex(index);

        if (isBusinessDirtyTab(tab)) {
            AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                    .setTitle(R.string.warning)
                    .setMessage(getString(R.string.class_mod, tab.title))
                    .setPositiveButton(R.string.save, (d, w) -> {
                        saveTab(tab, () -> {
                            if (fragment != null) fragment.setClosing(true);
                            clearPositionSaving(className);
                            removeTab(tab);
                        });
                    })
                    .setNeutralButton(R.string.dont_save, (d, w) -> {
                        if (fragment != null) fragment.setClosing(true);
                        clearPositionSaving(className);
                        removeTab(tab);
                    })
                    .setNegativeButton(android.R.string.cancel, (d, w) -> {
                        if (fragment != null) fragment.setClosing(false);
                    }));
            AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
            AppFont.applyTo(dialog.findViewById(android.R.id.message));
            AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
            AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
            AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        } else {
            if (fragment != null) fragment.setClosing(true);
            clearPositionSaving(className);
            removeTab(tab);
        }
    }

    private void clearPositionSaving(String className) {
        EditorPositionManager.getInstance(this).removePosition(className);
    }

    // smali2java
    public void smali2java(UnifiedEditorFragment fragment) {
        String code = fragment.getCode();
        String className = fragment.getClassName();
        String title = SmaliHelper.extractSimpleName(className) + ".java";

        // Check if java tab already exists for this class
        for (int i = 0; i < tabs.size(); i++) {
            if (tabs.get(i).className.equals(className) && tabs.get(i).type == 1 && tabs.get(i).title.equals(title)) {
                showEditor(i);
                return;
            }
        }

        final ProgressManager pd = new ProgressManager(this, true)
                .setOperation(R.string.decompiling)
                .setText(getString(R.string.decompiling))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> task = AppExecutors.io().submit(() -> {
            try {
                final String java = Smali2Java.translate(code, dexVersion);
                if (pd.isCancelling() || Thread.currentThread().isInterrupted()) return;
                AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () -> {
                    if (pd.isCancelling()) return;
                    addTab(className, title, java, 1); // adding the java item in the recent opened classes list
                });
            } catch (final Exception e) {
                if (pd.isCancelling() || Thread.currentThread().isInterrupted()
                        || TransferCancelledException.isCancellation(e)) return;
                AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () ->
                        Notify_MT.Notify(DexEditorActivity.this, getString(R.string.error), e.toString(), getString(R.string.close)));
            } finally {
                pd.onFinished();
                pd.dismiss();
            }
        });
        pd.bindFuture(task);
    }

    // smali toggle comment
    private void toggleComment(UnifiedEditorFragment fragment) {
        try {
            TextActionWindow window = (TextActionWindow) fragment.getEditor().getComponent(EditorTextActionWindow.class);
            window.toggleComment();
        } catch (Exception ignored) {
        }
    }

    // jump to line
    private void showJumpToLineDialog(UnifiedEditorFragment fragment) {
        CodeEditor smaliEditor = fragment.getEditor();

        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        TextInputLayout field = MpFields.outlinedText(dialogContext,
                getString(R.string.enter_line_to_jump_to),
                "1⋯" + smaliEditor.getLineCount(), false);
        final TextInputEditText input = (TextInputEditText) field.getEditText();
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        AppFont.applyTo(input);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, 0);
        container.addView(field, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        builder.setTitle(R.string.jump_to_line)
                .setView(container)
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, null);

        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            CharSequence text = input.getText();
            if (TextUtils.isEmpty(text)) {
                field.setError(getString(R.string.enter_line_to_jump_to));
            } else {
                try {
                    smaliEditor.jumpToLine(Integer.parseInt(text.toString()) - 1);
                    dialog.dismiss();
                } catch (Exception e) {
                    field.setError(getString(R.string.value_is_out_of_range));
                }
            }

        });
    }


    public void handleUndoRedo() {
        if (optionsMenu == null || viewPager.getVisibility() != View.VISIBLE) return;
        UnifiedEditorFragment fragment = getCurrentFragment();
        if (fragment != null && fragment.getEditor() != null) {
            MenuItem undo = optionsMenu.findItem(R.id.undo);
            MenuItem redo = optionsMenu.findItem(R.id.redo);
            MenuItem save = optionsMenu.findItem(R.id.save);

            boolean isSmaliTab = false;
            if (currentTabIndex >= 0 && currentTabIndex < tabs.size()) {
                isSmaliTab = tabs.get(currentTabIndex).type == 0;
            }
            boolean isModified = isSmaliTab && fragment.isBusinessDirty();

            if (save != null) {
                save.setEnabled(isModified);
                if (save.getIcon() != null) {
                    save.getIcon().setAlpha(isModified ? 255 : 100);
                }
            }

            if (undo != null) {
                undo.setEnabled(isSmaliTab ? fragment.canUndoFromBusiness() : fragment.getEditor().canUndo());
                if (undo.getIcon() != null) {
                    // Used to force Color.WHITE here, which re-whitened the icons
                    // on every undo/redo change and made them invisible on the
                    // light toolbar no matter what onCreateOptionsMenu tinted.
                    DrawableCompat.setTint(undo.getIcon(), onSurfaceColor());
                    undo.getIcon().setAlpha(undo.isEnabled() ? 255 : 100);
                }
            }
            if (redo != null) {
                redo.setEnabled(isSmaliTab ? fragment.canRedoFromBusiness() : fragment.getEditor().canRedo());
                if (redo.getIcon() != null) {
                    DrawableCompat.setTint(redo.getIcon(), onSurfaceColor());
                    redo.getIcon().setAlpha(redo.isEnabled() ? 255 : 100);
                }
            }
        }
    }

    public UnifiedEditorFragment getCurrentFragment() {
        return getFragmentAtIndex(viewPager.getCurrentItem());
    }

    public UnifiedEditorFragment getFragmentAtIndex(int index) {
        if (index < 0 || index >= tabs.size()) return null;
        Fragment fragment = getSupportFragmentManager().findFragmentByTag("f" + tabs.get(index).id);
        if (fragment instanceof UnifiedEditorFragment) {
            return (UnifiedEditorFragment) fragment;
        }
        return null;
    }

    private void showTreeView() {
        if (explorerViewPager != null) {
            explorerViewPager.setCurrentItem(0);
        }
    }

    public void refreshExplorerPage(int position) {
        if (position == 1 && classTree != null && needsModifiedTreeRebuild) {
            modifiedNodes.clear();
            modifiedNodes.addAll(classTree.buildEditedFullTree());
            needsModifiedTreeRebuild = false;
        }

        if (position == 0 && !needsExplorerRefresh) {
             // Avoid heavy refresh during swipe if not needed
             return;
        }

        Fragment fragment = getSupportFragmentManager().findFragmentByTag("f" + (2000 + position));
        if (fragment instanceof ExplorerPageFragment explorerFrag) {
            if (explorerFrag.rv != null) {
                explorerFrag.rv.post(() -> {
                    explorerFrag.updateUI();
                    if (position == 0) needsExplorerRefresh = false;
                });
            }
        } else if (fragment instanceof SearchFragment) {
            ((SearchFragment) fragment).refreshUI();
        }
    }

    // locate the class in the main treeview in the EXPLORER Tab
    public void locateClass(final String className) {
        if (viewPager == null || explorerViewPager == null) return;

        // Ensure we are not in editor mode
        if (viewPager.getVisibility() == View.VISIBLE) {
            hideEditor();
        }

        // Close navigation drawer if it's open
        if (drawerLayout != null && drawerLayout.isDrawerOpen(GravityCompat.START)) {
            drawerLayout.closeDrawers();
        }

        // Switch to the first tab (EXPLORER)
        explorerViewPager.setCurrentItem(0, true);

        // Robust locate with retry mechanism to ensure fragment is ready
        final Handler handler = AppExecutors.mainHandler();
        handler.post(new Runnable() {
            private int retryCount = 0;

            @Override
            public void run() {
                Fragment f = getSupportFragmentManager().findFragmentByTag("f2000");
                if (f instanceof ExplorerPageFragment && f.isAdded() && f.getView() != null) {
                    ((ExplorerPageFragment) f).locateNode(className);
                } else if (retryCount < 10) { // Retry for up to 1 second
                    retryCount++;
                    handler.postDelayed(this, 100);
                }
            }
        });
    }

    // open the class from the treenodes
    public void openClass(String className) {
        if (!preserveSearchOrigins) searchOrigins.clear();
        // Add/Update history
        TreeNode existingNode = null;
        for (TreeNode node : historyNodes) {
            if (node.getFullName().equals(className)) {
                existingNode = node;
                break;
            }
        }
        if (existingNode != null) {
            historyNodes.remove(existingNode);
            historyNodes.add(0, existingNode);
        } else {
            historyNodes.add(0, new TreeNode(SmaliHelper.extractSimpleName(className), className, 0, false));
        }

        refreshExplorerPage(1);

        int targetType = isJavaMode ? 1 : 0;
        for (int i = 0; i < tabs.size(); i++) {
            if (tabs.get(i).className.equals(className) && tabs.get(i).type == targetType) {
                showEditor(i);
                return;
            }
        }

        try {
            dexVersion = classTree.getOpenedDexVersion();
        } catch (Exception e) {
            dexVersion = dexPref.getInt("dexVer", 35);
        }

        if (isJavaMode) {
            openClassInJava(className);
            return;
        }

        // Add tab with content if it's already in pendingSmaliMap or if it's already in another tab
        String content = null;
        if (classTree.getPendingSmaliMap().containsKey(className))
            content = classTree.getPendingSmaliMap().get(className);

        addTab(className, SmaliHelper.extractSimpleName(className), content, 0);
    }

    public void openClassInJava(String className) {
        for (int i = 0; i < tabs.size(); i++) {
            if (tabs.get(i).className.equals(className) && tabs.get(i).type == 1) {
                showEditor(i);
                return;
            }
        }

        final ProgressManager pd = new ProgressManager(this, true)
                .setOperation(R.string.decompiling)
                .setText(getString(R.string.decompiling))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> task = AppExecutors.io().submit(() -> {
            try {
                String java = decompileClassToJava(className);
                if (pd.isCancelling() || Thread.currentThread().isInterrupted()) return;
                final String finalJava = java;
                AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () -> {
                    if (pd.isCancelling()) return;
                    addTab(className, SmaliHelper.extractSimpleName(className) + ".java", finalJava, 1);
                });
            } catch (final Exception e) {
                if (pd.isCancelling() || Thread.currentThread().isInterrupted()
                        || TransferCancelledException.isCancellation(e)) return;
                AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () ->
                        Notify_MT.Notify(DexEditorActivity.this, getString(R.string.error), e.toString(), getString(R.string.close)));
            } finally {
                pd.onFinished();
                pd.dismiss();
            }
        });
        pd.bindFuture(task);
    }

    public void openClassInSmali(String className) {
        if (!preserveSearchOrigins) searchOrigins.clear();
        for (int i = 0; i < tabs.size(); i++) {
            if (tabs.get(i).className.equals(className) && tabs.get(i).type == 0) {
                showEditor(i);
                return;
            }
        }
        try {
            dexVersion = classTree.getOpenedDexVersion();
        } catch (Exception e) {
            dexVersion = dexPref.getInt("dexVer", 35);
        }
        String content = null;
        if (classTree != null && classTree.getPendingSmaliMap() != null && classTree.getPendingSmaliMap().containsKey(className))
            content = classTree.getPendingSmaliMap().get(className);
        addTab(className, SmaliHelper.extractSimpleName(className), content, 0);
    }

    // method reposnsible for opening the editor tab according to the search reasult , line number and class name
    public void openClassAtLine(String className, int lineNumber, String query) {
        openClassAtLine(className, lineNumber, -1, query);
    }

    public void openClassAtLine(String className, int lineNumber, int column, String query) {
        openClass(className);

        // Find the tab we just opened or that was already open
        EditorTab targetTab = null;
        int tabIndex = -1;
        for (int i = 0; i < tabs.size(); i++) {
            if (tabs.get(i).className.equals(className) && tabs.get(i).type == 0) {
                targetTab = tabs.get(i);
                tabIndex = i;
                break;
            }
        }

        if (targetTab != null) {
            // Set pending navigation info
            targetTab.pendingLine = lineNumber;
            targetTab.pendingColumn = column;
            targetTab.pendingQuery = query;

            // Navigate as soon as the editor is actually able to scroll. When a
            // result is opened from the search list the editor ViewPager is still
            // animating in (or a tab's view was recycled): jumping immediately
            // computed the scroll against a stale layout and the view ended up
            // somewhere else until something forced it back. consumePendingNavigation
            // waits for attach + shown + loaded, so the jump lands right at once.
            UnifiedEditorFragment fragment = getFragmentAtIndex(tabIndex);
            if (fragment != null) retryPendingNavigation(fragment, 0);
        }
    }

    /** Opens a class from search results and keeps the search origin stack. */
    public void openSearchResult(String className) {
        boolean previous = preserveSearchOrigins;
        preserveSearchOrigins = true;
        try {
            openClass(className);
        } finally {
            preserveSearchOrigins = previous;
        }
    }

    /** Opens a search result line and keeps the search origin stack. */
    public void openSearchResultAtLine(String className, int lineNumber, int column, String query) {
        boolean previous = preserveSearchOrigins;
        preserveSearchOrigins = true;
        try {
            openClassAtLine(className, lineNumber, column, query);
        } finally {
            preserveSearchOrigins = previous;
        }
    }

    /** Saves the current class and cursor line before a search starts. */
    private void captureSearchOrigin() {
        if (viewPager == null || viewPager.getVisibility() != View.VISIBLE) return;
        if (viewPager.getTranslationX() != 0) return;
        if (currentTabIndex < 0 || currentTabIndex >= tabs.size()) return;
        EditorTab tab = tabs.get(currentTabIndex);
        if (tab == null || tab.className == null) return;
        UnifiedEditorFragment fragment = getCurrentFragment();
        if (fragment == null || fragment.getEditor() == null) return;
        int line;
        int column;
        try {
            line = fragment.getEditor().getCursor().getLeftLine();
            column = fragment.getEditor().getCursor().getLeftColumn();
            int firstVisible = fragment.getEditor().getFirstVisibleLine();
            int lastVisible = fragment.getEditor().getLastVisibleLine();
            if (firstVisible >= 0 && lastVisible >= firstVisible
                    && (line < firstVisible || line > lastVisible)) {
                line = firstVisible;
                column = 0;
            }
        } catch (Exception ignored) {
            return;
        }
        if (line < 0) return;
        searchOrigins.add(new SearchOrigin(tab.className, tab.type, line, column));
    }

    /** Returns to the class and line from before the last search. */
    private boolean restoreSearchOrigin() {
        if (searchOrigins.isEmpty()) return false;
        SearchOrigin origin = searchOrigins.remove(searchOrigins.size() - 1);
        if (origin == null) return true;
        int index = findTabIndex(origin.className, origin.type);
        if (index < 0) {
            boolean previousPreserve = preserveSearchOrigins;
            boolean previousSuppress = suppressTabHistoryPush;
            preserveSearchOrigins = true;
            suppressTabHistoryPush = true;
            try {
                openClass(origin.className);
            } finally {
                preserveSearchOrigins = previousPreserve;
                suppressTabHistoryPush = previousSuppress;
            }
            index = findTabIndex(origin.className, origin.type);
            if (index < 0) index = findTabIndex(origin.className, 0);
        } else {
            showEditorInternal(index, false);
        }
        if (index < 0) return true;
        EditorTab tab = tabs.get(index);
        if (origin.type == 0) {
            tab.pendingLine = origin.line;
            tab.pendingColumn = origin.column;
            tab.pendingQuery = null;
            UnifiedEditorFragment fragment = getFragmentAtIndex(index);
            if (fragment != null) retryPendingNavigation(fragment, 0);
        } else {
            UnifiedEditorFragment fragment = getFragmentAtIndex(index);
            if (fragment != null) fragment.navigateToLine(origin.line, origin.column);
        }
        return true;
    }

    private int findTabIndex(String className, int type) {
        if (className == null) return -1;
        for (int i = 0; i < tabs.size(); i++) {
            EditorTab tab = tabs.get(i);
            if (className.equals(tab.className) && tab.type == type) return i;
        }
        return -1;
    }

    private void retryPendingNavigation(UnifiedEditorFragment fragment, final int attempt) {
        if (fragment.consumePendingNavigation()) return;
        if (attempt >= 30) return; // ~3s; postInitialize/fragment recreation still consumes it
        AppExecutors.mainHandler().postDelayed(() -> retryPendingNavigation(fragment, attempt + 1), 100);
    }

    @SuppressLint("NotifyDataSetChanged")
    public void addMethodJavaTab(String className, String title, String methodName, String code) {
        addTab(className, title, null, code, 1, methodName);
    }

    @SuppressLint("NotifyDataSetChanged")
    public void addTab(String className, String title, String code, int type) {
        addTab(className, title, null, code, type, null);
    }

    @SuppressLint("NotifyDataSetChanged")
    public void addTab(String className, String title, String subtitle, String code, int type) {
        addTab(className, title, subtitle, code, type, null);
    }

    @SuppressLint("NotifyDataSetChanged")
    private void addTab(String className, String title, String subtitle, String code, int type, String javaMethodName) {
        // Check if tab already exists for this class and title (avoid duplicates)
        for (int i = 0; i < tabs.size(); i++) {
            EditorTab existingTab = tabs.get(i);
            if (existingTab.className.equals(className) && existingTab.title.equals(title) &&
                    (subtitle == null || subtitle.equals(existingTab.subtitle)) && existingTab.type == type &&
                    Objects.equals(existingTab.javaMethodName, javaMethodName)) {
                showEditor(i);
                return;
            }
        }

        EditorTab tab = new EditorTab(className, title, subtitle, code, type);
        tab.javaMethodName = javaMethodName;
        if (type == 1 || type == 2) { // Java or Graph
            tab.isReadOnly = true;
        }
        tabs.add(tab);
        tabAdapter.notifyItemInserted(tabs.size() - 1);
        tabsAdapter.notifyDataSetChanged();
        showEditor(tabs.size() - 1);
    }

    @SuppressLint("NotifyDataSetChanged")
    public void showEditor(int index) {
        showEditorInternal(index, true);
    }

    @SuppressLint("NotifyDataSetChanged")
    private void showEditorInternal(int index, boolean recordHistory) {
        if (index < 0 || index >= tabs.size()) return;

        int oldIndex = currentTabIndex;
        boolean wasHidden = viewPager.getVisibility() != View.VISIBLE;

        if (wasHidden) {
            tabNavigationHistory.clear();
            viewPager.setCurrentItem(index, false);

            float width = (float) getResources().getDisplayMetrics().widthPixels;

            viewPager.animate().cancel();
            classListContainer.animate().cancel();

            viewPager.setTranslationX(width);
            viewPager.setVisibility(View.VISIBLE);
            classListContainer.setVisibility(View.VISIBLE);

            viewPager.animate()
                    .translationX(0)
                    .setDuration(280)
                    .setInterpolator(new DecelerateInterpolator(1.1f))
                    .setListener(new AnimatorListenerAdapter() {
                        @Override
                        public void onAnimationEnd(Animator animation) {
                            classListContainer.setVisibility(View.GONE);
                            classListContainer.setTranslationX(0);
                        }
                    })
                    .start();

            classListContainer.animate()
                    .translationX(-width * 0.2f)
                    .setDuration(280)
                    .setInterpolator(new DecelerateInterpolator(1.1f))
                    .start();

            currentTabIndex = index;
            // Targeted updates instead of notifyDataSetChanged
            updateDrawerHomeState();
            tabsAdapter.notifyItemChanged(index);
            updateToolbar();
        } else if (oldIndex != index) {
            if (recordHistory && !suppressTabHistoryPush) tabNavigationHistory.push(oldIndex);
            viewPager.setCurrentItem(index, true);
        }

        fabDelete.hide();
    }

    @SuppressLint("NotifyDataSetChanged")
    private void hideEditor() {
        if (viewPager.getVisibility() != View.VISIBLE || viewPager.getTranslationX() != 0) return;

        int oldIndex = currentTabIndex;
        float width = (float) getResources().getDisplayMetrics().widthPixels;

        viewPager.animate().cancel();
        classListContainer.animate().cancel();

        classListContainer.setVisibility(View.VISIBLE);
        classListContainer.setTranslationX(-width * 0.2f);

        viewPager.animate()
                .translationX(width)
                .setDuration(280)
                .setInterpolator(new DecelerateInterpolator(1.1f))
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        viewPager.setVisibility(View.GONE);
                        viewPager.setTranslationX(0);
                        updateToolbar();

                        // Notify adapter AFTER visibility changes to GONE
                        updateDrawerHomeState();
                        if (oldIndex >= 0 && oldIndex < tabs.size()) {
                            tabsAdapter.notifyItemChanged(oldIndex);
                        }
                    }
                })
                .start();

        classListContainer.animate()
                .translationX(0)
                .setDuration(280)
                .setInterpolator(new DecelerateInterpolator(1.1f))
                .start();
    }

    public EditorTab getTabForClassName(String className) {
        return getTabForClassName(className, 0);
    }

    public EditorTab getTabForClassName(String className, int tabType) {
        for (EditorTab tab : tabs) {
            if (tab.type == tabType && tab.className.equals(className)) return tab;
        }
        return null;
    }

    public void onContentModified(String className) {
        needsModifiedTreeRebuild = true;
        for (int i = 0; i < tabs.size(); i++) {
            EditorTab tab = tabs.get(i);
            if (tab.type == 0 && tab.className.equals(className)) {
                UnifiedEditorFragment fragment = getFragmentAtIndex(i);
                if (fragment != null && fragment.getEditor() != null) {
                    String currentText = fragment.getEditor().getText().toString();
                    tab.content = currentText; // Update current content to preserve it on recreation
                    
                    boolean actuallyModified = !currentText.equals(tab.originalContent);

                    if (tab.isModified != actuallyModified) {
                        tab.isModified = actuallyModified;
                        tabsAdapter.notifyItemChanged(i);
                        invalidateOptionsMenu();
                    }
                }
                break;
            }
        }
    }

    private void saveCurrentTab() {
        final int index = viewPager.getCurrentItem();
        if (index < 0 || index >= tabs.size()) return;
        final EditorTab tab = tabs.get(index);
        saveTab(tab, () -> MpFeedback.show(DexEditorActivity.this, "Saved " + tab.title, null));
    }

    // Compilation options when pressed the dex preference
    // I know the smali libry support version 40 and 41 api
    // but this smali library was newly lauched when I used never knew that there is  bugs releted to api
    private void showCompilationOptionsDialog() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        View dialogView = BaseDialog.inflate(dialogContext, R.layout.dialog_compilation_options);
        Spinner spinnerDexVersion = dialogView.findViewById(R.id.spinner_dex_version);
        SwitchCompat swRemoveAllDebug = dialogView.findViewById(R.id.sw_remove_all_debug);
        SwitchCompat swRemoveDebugSource = dialogView.findViewById(R.id.sw_remove_debug_source);
        SwitchCompat swRemoveDebugLine = dialogView.findViewById(R.id.sw_remove_debug_line);
        SwitchCompat swRemoveDebugParam = dialogView.findViewById(R.id.sw_remove_debug_param);
        SwitchCompat swRemoveDebugPrologue = dialogView.findViewById(R.id.sw_remove_debug_prologue);
        SwitchCompat swRemoveDebugLocal = dialogView.findViewById(R.id.sw_remove_debug_local);
        SwitchCompat swRememberOptions = dialogView.findViewById(R.id.sw_remember_options);
        SwitchCompat swAutoSave = dialogView.findViewById(R.id.sw_autosave_background);
        List<SwitchCompat> switches = List.of(swRemoveAllDebug, swRemoveDebugSource,
                swRemoveDebugLine, swRemoveDebugParam, swRemoveDebugPrologue,
                swRemoveDebugLocal, swRememberOptions, swAutoSave);

        String[] versions = {"Keep the same", "35", "37", "38", "39"}; // upto 39 is okk
        ArrayAdapter<String> adapter = new ArrayAdapter<>(dialogContext, android.R.layout.simple_spinner_item, versions);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerDexVersion.setAdapter(adapter);

        // Load session values
        for (int i = 0; i < versions.length; i++) {
            if (versions[i].equals(sessionOptions.dexVersion)) {
                spinnerDexVersion.setSelection(i);
                break;
            }
        }

        swRemoveAllDebug.setChecked(sessionOptions.removeAllDebug);
        swRemoveDebugSource.setChecked(sessionOptions.removeDebugSource);
        swRemoveDebugLine.setChecked(sessionOptions.removeDebugLine);
        swRemoveDebugParam.setChecked(sessionOptions.removeDebugParam);
        swRemoveDebugPrologue.setChecked(sessionOptions.removeDebugPrologue);
        swRemoveDebugLocal.setChecked(sessionOptions.removeDebugLocal);
        swRememberOptions.setChecked(dexPref.getBoolean("compile_remember_options", true));
        swAutoSave.setChecked(dexPref.getBoolean("compile_autosave_background", false));

        swRemoveAllDebug.setOnCheckedChangeListener((buttonView, isChecked) -> {
            swRemoveDebugSource.setEnabled(!isChecked);
            swRemoveDebugLine.setEnabled(!isChecked);
            swRemoveDebugParam.setEnabled(!isChecked);
            swRemoveDebugPrologue.setEnabled(!isChecked);
            swRemoveDebugLocal.setEnabled(!isChecked);
            if (isChecked) {
                swRemoveDebugSource.setChecked(true);
                swRemoveDebugLine.setChecked(true);
                swRemoveDebugParam.setChecked(true);
                swRemoveDebugPrologue.setChecked(true);
                swRemoveDebugLocal.setChecked(true);
            }
        });

        if (sessionOptions.removeAllDebug) {
            swRemoveDebugSource.setEnabled(false);
            swRemoveDebugLine.setEnabled(false);
            swRemoveDebugParam.setEnabled(false);
            swRemoveDebugPrologue.setEnabled(false);
            swRemoveDebugLocal.setEnabled(false);
        }

        AlertDialog compilationDialog = DialogUtil.showHorizontal(builder.setView(dialogView).setPositiveButton(android.R.string.ok, (dialog, which) -> {
            sessionOptions.dexVersion = spinnerDexVersion.getSelectedItem().toString();
            sessionOptions.removeAllDebug = swRemoveAllDebug.isChecked();
            sessionOptions.removeDebugSource = swRemoveDebugSource.isChecked();
            sessionOptions.removeDebugLine = swRemoveDebugLine.isChecked();
            sessionOptions.removeDebugParam = swRemoveDebugParam.isChecked();
            sessionOptions.removeDebugPrologue = swRemoveDebugPrologue.isChecked();
            sessionOptions.removeDebugLocal = swRemoveDebugLocal.isChecked();

            boolean remember = swRememberOptions.isChecked();
            boolean autoSave = swAutoSave.isChecked();
            dexPref.edit()
                    .putBoolean("compile_remember_options", remember)
                    .putBoolean("compile_autosave_background", autoSave)
                    .putString("compile_dex_version", remember ? sessionOptions.dexVersion : "Keep the same")
                    .putBoolean("compile_remove_all_debug", remember && sessionOptions.removeAllDebug)
                    .putBoolean("compile_remove_debug_source", remember && sessionOptions.removeDebugSource)
                    .putBoolean("compile_remove_debug_line", remember && sessionOptions.removeDebugLine)
                    .putBoolean("compile_remove_debug_param", remember && sessionOptions.removeDebugParam)
                    .putBoolean("compile_remove_debug_prologue", remember && sessionOptions.removeDebugPrologue)
                    .putBoolean("compile_remove_debug_local", remember && sessionOptions.removeDebugLocal)
                    .apply();

            // Apply immediately: option changes recompile every dex, and the background
            // compiler turns that into an instant save. Both are no-ops when unchanged.
            if (classTree != null) {
                // A copy, never the sessionOptions reference: setCompilationOptions()
                // compares fields, so handing back the reference it already holds would
                // make every change here look like a no-op and the save would skip
                // recompiling with the new options.
                classTree.setCompilationOptions(classTree.copyOptions(sessionOptions));
                classTree.setAutoSaveEnabled(autoSave);
            }

            // "Remember" off means one-shot: the switches go back to the defaults the
            // next time this dialog opens instead of keeping the last chosen values.
            if (!remember) resetSessionCompilationOptions();
        }).setNegativeButton(android.R.string.cancel, null));
        // No builder title on this dialog: the in-layout title TextView (no id in
        // dialog_compilation_options.xml) is the compilation_options text among
        // the content column's direct children.
        ViewGroup compilationContent = (ViewGroup) ((ViewGroup) dialogView).getChildAt(0);
        for (int i = 0; i < compilationContent.getChildCount(); i++) {
            View child = compilationContent.getChildAt(i);
            if (child instanceof TextView title
                    && getString(R.string.compilation_options).contentEquals(title.getText())) {
                AppFont.applyTo(title);
                break;
            }
        }
        for (SwitchCompat switchView : switches) {
            AppFont.applyTo(switchView);
        }
        AppFont.applyTo(compilationDialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(compilationDialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(compilationDialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    /**
     * Restores the persisted compilation options (and starts the background compiler when the
     * user left it on). Called once the dex tree exists; applying the options marks every dex
     * dirty only when the persisted options actually differ from the defaults.
     */
    private void applyPersistedCompilationOptions() {
        if (classTree == null) return;
        if (dexPref.getBoolean("compile_remember_options", true)) {
            sessionOptions.dexVersion = dexPref.getString("compile_dex_version", sessionOptions.dexVersion);
            sessionOptions.removeAllDebug = dexPref.getBoolean("compile_remove_all_debug", sessionOptions.removeAllDebug);
            sessionOptions.removeDebugSource = dexPref.getBoolean("compile_remove_debug_source", sessionOptions.removeDebugSource);
            sessionOptions.removeDebugLine = dexPref.getBoolean("compile_remove_debug_line", sessionOptions.removeDebugLine);
            sessionOptions.removeDebugParam = dexPref.getBoolean("compile_remove_debug_param", sessionOptions.removeDebugParam);
            sessionOptions.removeDebugPrologue = dexPref.getBoolean("compile_remove_debug_prologue", sessionOptions.removeDebugPrologue);
            sessionOptions.removeDebugLocal = dexPref.getBoolean("compile_remove_debug_local", sessionOptions.removeDebugLocal);
        }
        classTree.setCompilationOptions(classTree.copyOptions(sessionOptions));
        classTree.setAutoSaveEnabled(dexPref.getBoolean("compile_autosave_background", false));
    }

    /** Restores the out-of-the-box compilation options. */
    private void resetSessionCompilationOptions() {
        sessionOptions.dexVersion = "Keep the same";
        sessionOptions.removeAllDebug = true;
        sessionOptions.removeDebugSource = false;
        sessionOptions.removeDebugLine = false;
        sessionOptions.removeDebugParam = false;
        sessionOptions.removeDebugPrologue = false;
        sessionOptions.removeDebugLocal = false;
    }

    public void showSmaliNavigation(String tempSmaliPath, String title, int lineNo) {
        lastSmaliFilePath = tempSmaliPath;
        if (smaliMethodsFieldsStringsFragment == null) {
            smaliMethodsFieldsStringsFragment = new SmaliMethodFieldListFragment();
        }
        if (!smaliMethodsFieldsStringsFragment.isAdded()) {
            smaliMethodsFieldsStringsFragment.show(getSupportFragmentManager(), "navigation");
        }
        smaliMethodsFieldsStringsFragment.updateUi(tempSmaliPath, title, lineNo, dexVersion);
    }

    /** Shows navigation from the authoritative business document snapshot. */
    public void showSmaliNavigationForClass(String className, String title, int lineNo) {
        int index = findTabIndex(className, 0);
        UnifiedEditorFragment fragment = index >= 0 ? getFragmentAtIndex(index) : null;
        EditorSession editorSession = fragment != null ? fragment.editorSession() : null;
        if (editorSession == null) {
            Notify_MT.Notify(this, getString(R.string.error), "Editor session not available", getString(R.string.close));
            return;
        }
        DocumentSnapshot snapshot = editorSession.document().snapshot();
        if (smaliMethodsFieldsStringsFragment == null) {
            smaliMethodsFieldsStringsFragment = new SmaliMethodFieldListFragment();
        }
        if (!smaliMethodsFieldsStringsFragment.isAdded()) {
            smaliMethodsFieldsStringsFragment.show(getSupportFragmentManager(), "navigation");
        }
        smaliMethodsFieldsStringsFragment.updateUi(snapshot, title, lineNo, dexVersion);
    }

    public void goTo(String text, String currentClassName) {
        if (!text.contains(";->")) {
            String targetClass = SmaliHelper.smali2OnlySlash(text);
            if (targetClass.equals(currentClassName)) {
                MpFeedback.show(this, " You are already in this class", null);
            } else if (classTree.getClassMap().get(targetClass) != null) {
                openClass(targetClass);
            } else {
                showClassNotfound(targetClass);
            }
        } else {
            String[] split = text.split("->");
            String className = SmaliHelper.smali2OnlySlash(split[0]);
            String methodName = split[1];
            if (className.equals(currentClassName)) {
                UnifiedEditorFragment fragment = getCurrentFragment();
                if (fragment != null) {
                    fragment.extractMethodFieldInfo(methodName);
                }
            } else if (classTree.getClassMap().get(className) != null) {
                openClassWithMethod(className, methodName);
            } else {
                showClassNotfound(className);
            }
        }
    }

    public void showClassNotfound(String targetClass) {
        Notify_MT.Notify(this, getString(R.string.error), "Class not found: " + targetClass, "Close");
    }

    private void openClassWithMethod(String className, String methodName) {
        openClass(className);
        AppExecutors.mainHandler().postDelayed(() -> {
            UnifiedEditorFragment fragment = getCurrentFragment();
            if (fragment != null) {
                fragment.extractMethodFieldInfo(methodName);
            }
        }, 500);
    }

    public void removeTabsForClass(String name, boolean isDirectory) {
        for (int i = tabs.size() - 1; i >= 0; i--) {
            String tabClass = tabs.get(i).className;
            if (isDirectory) {
                // Match children only: a bare startsWith(name) would also close tabs of
                // unrelated classes that merely share the prefix (com/foo vs com/foobar).
                if (tabClass.startsWith(name + "/")) {
                    removeTab(i);
                }
            } else {
                if (tabClass.equals(name)) {
                    removeTab(i);
                }
            }
        }
    }

    private boolean isCompilationOptionsActive() {
        // Read what a save will actually use - the classTree's options - not the
        // session holder, which resets when "Remember" is off.
        CompilationOptions options = classTree != null
                ? classTree.getCompilationOptions() : sessionOptions;
        return options.removeAllDebug || options.removeDebugSource ||
                options.removeDebugLine || options.removeDebugParam ||
                options.removeDebugPrologue || options.removeDebugLocal ||
                !options.dexVersion.equals("Keep the same");
    }


    private void showExitConfirmation() {
        List<EditorTab> modifiedTabs = businessDirtyTabs();

        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        builder.setTitle(R.string.unsaved_changes);

        if (!modifiedTabs.isEmpty()) {
            final String[] titles = new String[modifiedTabs.size()];
            final boolean[] checked = new boolean[modifiedTabs.size()];
            for (int i = 0; i < modifiedTabs.size(); i++) {
                titles[i] = modifiedTabs.get(i).title;
                checked[i] = true;
            }
            LinearLayout panel = io.github.abdurazaaqmohammed.ui.common.util.UiButtons.createMultiChoicePanel(
                    builder.getContext(),
                    java.util.Arrays.asList(titles),
                    checked,
                    getString(android.R.string.selectAll),
                    getString(R.string.invert_selection));
            builder.setView(panel);
            builder.setPositiveButton(R.string.save_and_exit, (dialog, which) -> saveMultipleTabs(modifiedTabs, checked, () -> new SaveAndExitClickListener().onClick(null, 0)));
        } else {
            builder.setMessage(R.string.compile_save_prompt);
            builder.setPositiveButton(R.string.save_and_exit, (dialog, which) -> new SaveAndExitClickListener().onClick(null, 0));
        }

        builder.setNegativeButton(R.string.minimize, (dialog, which) -> minimizeThis());
        builder.setNeutralButton(R.string.exit_directly, (dialog, which) -> exitActivity());
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    @Override
    protected String getMinimizeTitle() {
        String source = null;
        Intent launch = getIntent();
        if (launch != null) {
            String zip = launch.getStringExtra("zipFilePath");
            if (zip != null && !zip.isEmpty()) {
                source = new File(zip).getName();
            } else {
                List<String> dexPaths = launch.getStringArrayListExtra("SelectedDexFiles");
                if (dexPaths != null && !dexPaths.isEmpty()) {
                    File firstDex = new File(dexPaths.get(0));
                    String dexName = firstDex.getName();
                    String parentName = firstDex.getParentFile() != null ? firstDex.getParentFile().getName() : null;
                    source = MinimizedEditors.formatTitle(dexName, parentName);
                }
            }
        }
        return MinimizedEditors.composeLabel(this, R.string.dex_editor_plus, source);
    }

    public void minimizeThis() {
        MinimizedEditors.minimize(this, getMinimizeTitle());
    }

    private static class TabSaveEntry {
        final EditorTab tab;
        final String code;
        TabSaveEntry(EditorTab tab, String code) {
            this.tab = tab;
            this.code = code;
        }
    }

    // method for saving multiple tabs sequentially on a background thread
    public void saveMultipleTabs(final List<EditorTab> modifiedTabs, final boolean[] checked, final Runnable onProceed) {
        saveMultipleTabsInternal(modifiedTabs, checked, onProceed, null);
    }

    /** Business dirty reader: type-0 reads EditorDocument, other tab types keep the legacy mirror. */
    private boolean isBusinessDirtyTab(EditorTab tab) {
        if (tab == null) return false;
        if (tab.type != 0) return tab.isModified;
        EditorSession editorSession = session.existingEditorSession(tab.className);
        return editorSession != null && editorSession.document().isDirty();
    }

    /** Dirty tabs for back, exit, close prompt and save-all. Package-public for SearchFragment aggregation. */
    public List<EditorTab> businessDirtyTabs() {
        List<EditorTab> dirty = new ArrayList<>();
        for (EditorTab tab : tabs) {
            if (isBusinessDirtyTab(tab)) dirty.add(tab);
        }
        return dirty;
    }

    private void saveMultipleTabsInternal(final List<EditorTab> modifiedTabs, final boolean[] checked,
                                          final Runnable onProceed, final Runnable onAbort) {
        final List<EditorTab> type0 = new ArrayList<>();
        final List<TabSaveEntry> legacy = new ArrayList<>();
        for (int i = 0; i < modifiedTabs.size(); i++) {
            if (checked != null && (i >= checked.length || !checked[i])) continue;
            EditorTab tab = modifiedTabs.get(i);
            if (tab == null) continue;
            if (tab.type == 0) {
                // Business snapshot only; detached tabs have a session without a live fragment.
                if (isBusinessDirtyTab(tab)) type0.add(tab);
            } else {
                UnifiedEditorFragment fragment = (UnifiedEditorFragment) getSupportFragmentManager().findFragmentByTag("f" + tab.id);
                if (fragment != null && fragment.getEditor() != null) {
                    legacy.add(new TabSaveEntry(tab, fragment.getEditor().getText().toString()));
                } else if (tab.content != null) {
                    legacy.add(new TabSaveEntry(tab, tab.content));
                }
            }
        }
        if (!legacy.isEmpty()) {
            runLegacyTabSaves(legacy, () -> saveType0Sequentially(type0, 0, onProceed, onAbort), onAbort);
        } else {
            saveType0Sequentially(type0, 0, onProceed, onAbort);
        }
    }

    private void saveType0Sequentially(final List<EditorTab> type0, final int index,
                                       final Runnable onProceed, final Runnable onAbort) {
        if (index >= type0.size()) {
            if (onProceed != null) onProceed.run();
            return;
        }
        final EditorTab tab = type0.get(index);
        if (!isBusinessDirtyTab(tab)) {
            saveType0Sequentially(type0, index + 1, onProceed, onAbort);
            return;
        }
        // Share saveTab's model-save path (snapshot source, future tracking, error handling).
        // Advance through onSaved (runs inside finishSaveUi AFTER markSaved); a separate
        // listener aborts only on non-success so LIFO whenComplete order never races markSaved.
        final java.util.concurrent.atomic.AtomicBoolean settled = new java.util.concurrent.atomic.AtomicBoolean(false);
        saveTab(tab, () -> {
            if (!settled.compareAndSet(false, true)) return;
            if (isBusinessDirtyTab(tab)) {
                if (onAbort != null) onAbort.run();
            } else {
                saveType0Sequentially(type0, index + 1, onProceed, onAbort);
            }
        });
        final CompletableFuture<SaveResult> future = session.existingSave(tab.className);
        if (future == null) {
            if (settled.compareAndSet(false, true) && onAbort != null) onAbort.run();
            return;
        }
        future.whenComplete((result, error) -> {
            boolean okStatus = error == null && result != null
                    && (result.status() == SaveResult.Status.SAVED
                        || result.status() == SaveResult.Status.NOT_MODIFIED);
            if (!okStatus) {
                AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () -> {
                    if (settled.compareAndSet(false, true) && onAbort != null) onAbort.run();
                });
            }
        });
    }

    private void runLegacyTabSaves(final List<TabSaveEntry> toSave, final Runnable onProceed,
                                   final Runnable onAbort) {
        final ProgressManager pd = new ProgressManager(this, false)
                .setOperation(R.string.save)
                .setText(getString(R.string.saving_x, toSave.get(0).tab.title))
                .setProgress(0, toSave.size())
                .setCancellable(true)
                .setHideable(false)
                .show();

        Future<?> future = AppExecutors.io().submit(() -> {
            boolean hasChange = false;
            final List<TabSaveEntry> savedEntries = new ArrayList<>();
            try {
                for (int i = 0; i < toSave.size(); i++) {
                    if (pd.isCancelling()) break;
                    TabSaveEntry entry = toSave.get(i);
                    final EditorTab tab = entry.tab;
                    final String code = entry.code;
                    pd.setFile(tab.title);
                    pd.setText(getString(R.string.saving_x, tab.title));

                    if (!classTree.isSameAsCachedSmali(tab.className, code)) {
                        classTree.saveClassDefIfChanged(Smali.assemble(code, SharedSmaliUtils.ASSEMBLE_OPTIONS, dexVersion), code);
                        hasChange = true;
                    }
                    savedEntries.add(entry);
                    pd.setProgress(i + 1, toSave.size());
                }
                final boolean cancelled = pd.isCancelling();
                final boolean changed = hasChange;
                AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () -> {
                    applySavedTabsState(savedEntries, changed);
                    if (cancelled) {
                        MpFeedback.show(DexEditorActivity.this, getString(R.string.cancelled), null);
                        if (onAbort != null) onAbort.run();
                    } else if (onProceed != null) {
                        onProceed.run();
                    }
                });
            } catch (final Throwable e) {
                final boolean changed = hasChange;
                if (TransferCancelledException.isCancellation(e) || pd.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () -> {
                        applySavedTabsState(savedEntries, changed);
                        MpFeedback.show(DexEditorActivity.this, getString(R.string.cancelled), null);
                        if (onAbort != null) onAbort.run();
                    });
                } else {
                    final String detail = e.getMessage() != null ? e.getMessage() : e.toString();
                    AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () -> {
                        applySavedTabsState(savedEntries, changed);
                        Notify_MT.Notify(DexEditorActivity.this, "Error saving tabs", detail, "Close");
                        if (onAbort != null) onAbort.run();
                    });
                }
            } finally {
                pd.onFinished();
                pd.dismiss();
            }
        });
        pd.bindFuture(future);
    }

    private void applySavedTabsState(List<TabSaveEntry> savedEntries, boolean changed) {
        for (TabSaveEntry entry : savedEntries) {
            entry.tab.isModified = false;
            entry.tab.content = entry.code;
            entry.tab.originalContent = entry.code;
        }
        if (changed) {
            isChanged = true;
            needsModifiedTreeRebuild = true;
            refreshExplorerPage(1);
        }
        if (tabsAdapter != null) {
            tabsAdapter.notifyDataSetChanged();
        }
        handleUndoRedo();
    }

    // main method for saving a single tab
    // @tab the tab to be saved, @onSaved runs only when the save succeeded
    private void saveTab(final EditorTab tab, final Runnable onSaved) {
        if (tab == null || tab.type != 0) {
            return;
        }

        // A save still in flight after recreation stays owned by the session
        // holder: observe it here instead of starting a second save.
        CompletableFuture<SaveResult> existing = session.existingSave(tab.className);
        if (existing != null) {
            if (!existing.isDone()) {
                observeSaveCompletion(tab, existing, onSaved);
                return;
            }
            session.clearSave(tab.className);
        }

        final UnifiedEditorFragment fragment = (UnifiedEditorFragment) getSupportFragmentManager().findFragmentByTag("f" + tab.id);
        // Detached tabs have no live fragment: the business session still owns the document.
        EditorSession found = session.existingEditorSession(tab.className);
        if (found == null && fragment != null) found = fragment.editorSession();
        final EditorSession editorSession = found;
        if (editorSession == null) {
            return;
        }

        // The snapshot is the only save source: never the widget text or tab.content.
        final DocumentSnapshot snapshot = editorSession.document().snapshot();
        final String code = snapshot.region(0, snapshot.length()).toString();
        final long submittedRevision = snapshot.revision();

        final ProgressManager pd = new ProgressManager(this, false)
                .setOperation(R.string.save)
                .setText(getString(R.string.saving_x, tab.title))
                .setProgress(0, 100)
                .setCancellable(true)
                .setHideable(false)
                .show();

        final CompletableFuture<SaveResult> saveFuture = new CompletableFuture<>();
        session.trackSave(tab.className, saveFuture);

        Future<?> future = AppExecutors.io().submit(() -> {
            SaveResult result;
            try {
                pd.control().checkpoint();
                pd.setProgress(10, 100);
                if (classTree.isSameAsCachedSmali(tab.className, code)) {
                    pd.setProgress(100, 100);
                    result = new SaveResult(SaveResult.Status.NOT_MODIFIED, null,
                            submittedRevision, submittedRevision);
                } else {
                    pd.setProgress(25, 100);
                    ClassDef assembled = Smali.assemble(code, SharedSmaliUtils.ASSEMBLE_OPTIONS, dexVersion);
                    pd.control().checkpoint();
                    pd.setProgress(70, 100);
                    classTree.saveClassDefIfChanged(assembled, code);
                    pd.setProgress(100, 100);
                    result = new SaveResult(SaveResult.Status.SAVED, null,
                            submittedRevision, submittedRevision);
                }
                // Keep the legacy tab mirror in sync for recreate/restore paths;
                // it is written here, never read as the save source.
                tab.content = code;
                tab.originalContent = code;
            } catch (final Throwable e) {
                boolean cancelled = TransferCancelledException.isCancellation(e) || pd.isCancelling();
                result = new SaveResult(
                        cancelled ? SaveResult.Status.CANCELLED : SaveResult.Status.FAILED,
                        cancelled ? null : e, submittedRevision, -1L);
                if (!cancelled) {
                    final String detail = e.getMessage() != null ? e.getMessage() : e.toString();
                    AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () ->
                            Notify_MT.Notify(DexEditorActivity.this, "Error saving " + tab.title, detail, "Close"));
                }
            } finally {
                pd.onFinished();
                pd.dismiss();
            }
            saveFuture.complete(result);
        });
        pd.bindFuture(future);

        observeSaveCompletion(tab, saveFuture, onSaved);
    }

    /**
     * Observes one session-owned save future: applies the completion rule on
     * the business session, then refreshes tab UI state from the business
     * dirty flag. Never starts a second save.
     */
    private void observeSaveCompletion(final EditorTab tab, CompletableFuture<SaveResult> saveFuture,
                                       final Runnable onSaved) {
        saveFuture.whenComplete((result, error) -> {
            SaveResult outcome = error != null
                    ? new SaveResult(SaveResult.Status.FAILED, error, -1L, -1L)
                    : result;
            AppExecutors.runOnUiIfAlive(DexEditorActivity.this,
                    () -> finishSaveUi(tab, outcome, onSaved));
        });
    }

    /** Completion rule plus UI refresh for one finished save. Runs on the UI thread. */
    private void finishSaveUi(EditorTab tab, SaveResult result, Runnable onSaved) {
        SaveResult.Status status = result.status();
        EditorSession editorSession = session.existingEditorSession(tab.className);
        if (editorSession != null
                && (status == SaveResult.Status.SAVED || status == SaveResult.Status.NOT_MODIFIED)
                && editorSession.document().revision() == result.submittedRevision()) {
            // A stale completion (user edited during the save) leaves the tab dirty.
            editorSession.markSaved(result.persistedRevision());
        }

        UnifiedEditorFragment fragment = (UnifiedEditorFragment)
                getSupportFragmentManager().findFragmentByTag("f" + tab.id);
        if (fragment != null) {
            tab.isModified = fragment.isBusinessDirty();
        }
        int currentIndex = tabs.indexOf(tab);
        if (currentIndex != -1 && tabsAdapter != null) {
            tabsAdapter.notifyItemChanged(currentIndex);
        }
        if (status == SaveResult.Status.SAVED) {
            isChanged = true;
            needsModifiedTreeRebuild = true;
            refreshExplorerPage(1);
        }
        if (status == SaveResult.Status.CANCELLED) {
            MpFeedback.show(this, getString(R.string.cancelled), null);
        }
        handleUndoRedo();
        if (onSaved != null && (status == SaveResult.Status.SAVED
                || status == SaveResult.Status.NOT_MODIFIED)) {
            onSaved.run();
        }
    }

    private void exitActivity() {
        tabs.clear();
        tabNavigationHistory.clear();
        searchOrigins.clear();
        currentTabIndex = -1;
        if (classTree != null) classTree.setSaveStateListener((changed, saved) -> {});
        classTree = null;

        // Clear navigation statics to prevent state leakage
        smaliMethodsFieldsStringsFragment = null;
        lastSmaliFilePath = "";
        methodRecyclerViewState = null;
        stringsRecyclerViewState = null;

        // clear all tab data
        treeRoots.clear();
        historyNodes.clear();
        modifiedNodes.clear();
        searchNodes.clear();
        stringList.clear();
        stringsVersion++;
        // A pending strings parse may still post back; reset so a re-entry
        // into the editor (activity reuse) starts from a clean slate.
        stringsLoading = false;
        isSaved = false;
        isChanged = false;
        finish();
    }

    private boolean isSelectionModeActive() {
        Fragment currentFragment = getSupportFragmentManager().findFragmentByTag("f" + (2000 + explorerViewPager.getCurrentItem()));
        if (currentFragment instanceof ExplorerPageFragment) {
            RecyclerView rv = ((ExplorerPageFragment) currentFragment).rv;
            if (rv != null && rv.getAdapter() instanceof TreeAdapter) {
                return ((TreeAdapter) rv.getAdapter()).isSelectionMode();
            }
        }
        return false;
    }

    // cancel the batch selection
    private void cancelSelectionMode() {
        Fragment currentFragment = getSupportFragmentManager().findFragmentByTag("f" + (2000 + explorerViewPager.getCurrentItem()));
        if (currentFragment instanceof ExplorerPageFragment) {
            RecyclerView rv = ((ExplorerPageFragment) currentFragment).rv;
            if (rv != null && rv.getAdapter() instanceof TreeAdapter adapter) {
                adapter.setSelectionMode(false);
                showMultipleFabs(false);
                fabDelete.hide();
            }
        }
    }

    private void deleteRecursive(File fileOrDirectory) {
        if (fileOrDirectory.isDirectory()) {
            File[] children = fileOrDirectory.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursive(child);
                }
            }
        }
        fileOrDirectory.delete();
    }

    // show the progress dialog
    private void showProcessingProgress(boolean show) {
        if (show) {
            coreLoadCancelled = false;
            if (coreProgressDialog != null) {
                coreProgressDialog.onFinished();
                coreProgressDialog.dismiss();
            }
            coreProgressDialog = new ProgressManager(this, true)
                    .setText(getString(R.string.loading))
                    .setCancellable(true)
                    .onCancel(() -> {
                        coreLoadCancelled = true;
                        Future<?> f = coreTaskFuture;
                        if (f != null) f.cancel(true);
                        if (!stringsLoading) {
                            finish();
                        } else {
                            stringsLoading = false;
                        }
                    })
                    .setHideable(false)
                    .show();
        } else if (coreProgressDialog != null) {
            ProgressManager pm = coreProgressDialog;
            coreProgressDialog = null;
            pm.onFinished();
            pm.dismiss();
        }
    }

    private void showMultipleFabs(boolean show) {
        if (show) {
            fabBackground.setVisibility(View.VISIBLE);
            fabBackground.setTranslationY(getDip(50));
            fabBackground.setAlpha(0.0f);
            fabBackground.animate().setDuration(200L).alpha(1.0f).translationY(0.0f);
        } else {
            fabBackground.setVisibility(View.GONE);
        }
    }

    // multiple fabs for slection of tree nodes
    private void initializeFab() {
        @SuppressLint("InflateParams") View root = getLayoutInflater().inflate(R.layout.multiple_fabs, null);
        LinearLayout fabLayout = root.findViewById(R.id.linear_bg);
        fabBackground = fabLayout;
        FloatingActionButton fabInvertSelect = fabLayout.findViewById(R.id.fab_select_rest);
        FloatingActionButton fabClear = fabLayout.findViewById(R.id.fab_clear);
        FloatingActionButton fabExport = fabLayout.findViewById(R.id.fab_export);

        // Remove fabLayout from its parent (the root of multiple_fabs.xml) before adding to fabDelete's parent
        ((ViewGroup) fabLayout.getParent()).removeView(fabLayout);
        ((ViewGroup) fabDelete.getParent()).addView(fabLayout);
        fabClear.setBackgroundTintList(ColorStateList.valueOf(
                themeColor(com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFFBEBEC3)));
        fabInvertSelect.setBackgroundTintList(ColorStateList.valueOf(
                themeColor(com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFFBEBEC3)));
        if (fabExport != null) fabExport.setBackgroundTintList(ColorStateList.valueOf(
                themeColor(com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFFBEBEC3)));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            fabClear.setImageTintList(ColorStateList.valueOf(0xFFFFFFFF));
            fabInvertSelect.setImageTintList(ColorStateList.valueOf(0XFFFFFFFF));
            if (fabExport != null) fabExport.setImageTintList(ColorStateList.valueOf(0xFFFFFFFF));
        } else {
            LightingColorFilter cf = new LightingColorFilter(Color.BLACK, 0xFFFFFFFF);
            fabClear.setColorFilter(cf);
            fabInvertSelect.setColorFilter(cf);
            if (fabExport != null) fabExport.setColorFilter(cf);
        }
        if (fabExport != null) {
            fabExport.setOnClickListener(v -> showBatchExportDialog());
        }
        fabInvertSelect.setOnClickListener(v -> {
            Fragment currentFragment = getSupportFragmentManager().findFragmentByTag("f" + (2000 + explorerViewPager.getCurrentItem()));
            if (currentFragment instanceof ExplorerPageFragment) {
                RecyclerView rv = ((ExplorerPageFragment) currentFragment).rv;
                if (rv != null && rv.getAdapter() instanceof TreeAdapter) {
                    ((TreeAdapter) rv.getAdapter()).invertSelection();
                }
            }
        });
        fabClear.setOnClickListener(v -> {
            Fragment currentFragment = getSupportFragmentManager().findFragmentByTag("f" + (2000 + explorerViewPager.getCurrentItem()));
            if (currentFragment instanceof ExplorerPageFragment) {
                RecyclerView rv = ((ExplorerPageFragment) currentFragment).rv;
                if (rv != null && rv.getAdapter() instanceof TreeAdapter) {
                    ((TreeAdapter) rv.getAdapter()).clearAllSelection();
                    showMultipleFabs(false);
                    fabDelete.hide();
                    ((TreeAdapter) rv.getAdapter()).setSelectionMode(false);
                }
            }
        });
        showMultipleFabs(false);
    }


    public float getDip(int dip) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dip, getResources().getDisplayMetrics());
    }

    private void showErrorDialog(String errorMessage) {
        Notify_MT.Notify(this, getResources().getString(R.string.error), errorMessage, getResources().getString(R.string.close));
    }

    private void closeTab(int index) {
        closeTabWithPrompt(index);
    }


    @SuppressLint("NotifyDataSetChanged")
    private void removeTab(int index) {
        EditorTab removedTab = tabs.get(index);
        if (removedTab.type == 0) {
            session.closeEditorSession(removedTab.className);
        }
        tabs.remove(index);
        tabAdapter.notifyItemRemoved(index);
        tabsAdapter.notifyDataSetChanged();
        if (tabs.isEmpty()) {
            hideEditor();
        } else {
            int nextIndex = Math.max(0, index - 1);
            viewPager.setCurrentItem(nextIndex, true);
        }
    }

    private void removeTab(EditorTab tab) {
        int index = tabs.indexOf(tab);
        if (index != -1) {
            removeTab(index);
        }
    }

    private void reduceDragSensitivity(ViewPager2 viewPager) {
        try {
            Field recyclerViewField = ViewPager2.class.getDeclaredField("mRecyclerView");
            recyclerViewField.setAccessible(true);
            RecyclerView recyclerView = (RecyclerView) recyclerViewField.get(viewPager);

            Field touchSlopField = RecyclerView.class.getDeclaredField("mTouchSlop");
            touchSlopField.setAccessible(true);
            int touchSlop = (int) touchSlopField.get(recyclerView);
            touchSlopField.set(recyclerView, touchSlop * 2);
        } catch (Exception ignored) {
        }
    }

    private void setupDrawerToolbar() {
        drawerToolbar.getMenu().add(0, 0, 0, "Close other");
        drawerToolbar.getMenu().add(0, 1, 0, "Close all");
        drawerToolbar.getMenu().add(0, 2, 0, "Close unmodified");
        drawerToolbar.getMenu().add(0, 3, 0, "Close above");
        drawerToolbar.getMenu().add(0, 4, 0, "Close below");

        drawerToolbar.setOnMenuItemClickListener(item -> {
            int index = currentTabIndex;
            switch (item.getItemId()) {
                case 0: // Close other
                    if (index != -1) tabsAdapter.closeOtherTabs(index);
                    break;
                case 1: // Close all
                    tabsAdapter.closeAllTabs();
                    break;
                case 2: // Close unmodified
                    tabsAdapter.closeUnmodifiedTabs();
                    break;
                case 3: // Close above
                    if (index != -1) tabsAdapter.closeTabsAbove(index);
                    break;
                case 4: // Close below
                    if (index != -1) tabsAdapter.closeTabsBelow(index);
                    break;
            }
            return true;
        });
    }

    private void updateDrawerMenuState() {
        Menu menu = drawerToolbar.getMenu();
        int index = currentTabIndex;
        int count = tabs.size();

        menu.findItem(0).setEnabled(index != -1 && count > 1);
        menu.findItem(1).setEnabled(count > 0);
        menu.findItem(2).setEnabled(count > 0);

        MenuItem closeAbove = menu.findItem(3);
        closeAbove.setEnabled(index > 0);
        UIHelper.setMenuItemColor(closeAbove, closeAbove.isEnabled() ? onSurfaceColor() : Color.GRAY);

        MenuItem closeBelow = menu.findItem(4);
        closeBelow.setEnabled(index != -1 && index < count - 1);
        UIHelper.setMenuItemColor(closeBelow, closeBelow.isEnabled() ? onSurfaceColor() : Color.GRAY);

        // Also update other items color if needed
        UIHelper.setMenuItemColor(menu.findItem(0), menu.findItem(0).isEnabled() ? onSurfaceColor() : Color.GRAY);
        UIHelper.setMenuItemColor(menu.findItem(1), menu.findItem(1).isEnabled() ? onSurfaceColor() : Color.GRAY);
        UIHelper.setMenuItemColor(menu.findItem(2), menu.findItem(2).isEnabled() ? onSurfaceColor() : Color.GRAY);
    }

    /** One class and cursor position to restore after a search. */
    private static final class SearchOrigin {
        final String className;
        final int type;
        final int line;
        final int column;

        SearchOrigin(String className, int type, int line, int column) {
            this.className = className;
            this.type = type;
            this.line = line;
            this.column = column;
        }
    }

    public static class EditorTab {
        private static long idCounter = 1;
        public final long id;
        public String className;
        public String title;
        public String subtitle;
        public String content;
        public String originalContent;
        public final int type; // 0: Smali, 1: Java, 2: Graph
        public boolean isModified;
        public boolean isReadOnly;
        public String javaMethodName;

        // Pending navigation
        public int pendingLine = -1;
        public int pendingColumn = -1;
        public String pendingQuery = null;

        EditorTab(String className, String title, String subtitle, String content, int type) {
            this.id = idCounter++;
            this.className = className;
            this.title = title;
            this.subtitle = subtitle;
            this.content = content;
            this.originalContent = content;
            this.type = type;
            this.isModified = false;
            this.isReadOnly = false;
        }
    }

    public static class ExplorerPageFragment extends Fragment {
        FastScrollerRecyclerView rv;
        private int position;
        private RecyclerView.Adapter<?> currentAdapter;
        private int lastStringsVersion = -1;

        public static ExplorerPageFragment newInstance(int position) {
            ExplorerPageFragment fragment = new ExplorerPageFragment();
            Bundle args = new Bundle();
            args.putInt("position", position);
            fragment.setArguments(args);
            return fragment;
        }

        @Override
        public void onCreate(Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);
            if (getArguments() != null) position = getArguments().getInt("position");
        }

        @Override
        public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
            rv = new FastScrollerRecyclerView(requireContext());
            rv.setTrackVisible(false);
            rv.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            rv.setLayoutManager(new LinearLayoutManager(getContext()));

            if (position == 0) {
                rv.addOnScrollListener(new RecyclerView.OnScrollListener() {
                    @Override
                    public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                        updateSubtitle();
                    }
                });
            }

            updateUI();
            return rv;
        }

        // update the subtitle according the folder opened in the treeview
        private void updateSubtitle() {
            if (rv == null || !(rv.getLayoutManager() instanceof LinearLayoutManager lm) || !(rv.getAdapter() instanceof TreeAdapter adapter))
                return;
            DexEditorActivity activity = (DexEditorActivity) getActivity();
            if (activity == null) return;

            int firstPos = lm.findFirstVisibleItemPosition();
            if (firstPos == RecyclerView.NO_POSITION) return;

            List<TreeNode> nodes = adapter.getVisibleNodes();
            if (firstPos >= nodes.size()) return;

            TreeNode node = nodes.get(firstPos);
            View v = lm.findViewByPosition(firstPos);

            if (v != null) {
                // MT Manager style: Show the path of the current expanded folder level
                TreeNode parent = node.getParent();
                if (parent != null && parent.isExpanded()) {
                    activity.setToolbarSubtitle(parent.getFullName());
                } else if (node.isDirectory() && node.isExpanded() && v.getTop() < 0) {
                    activity.setToolbarSubtitle(node.getFullName().replace("/", "."));
                } else {
                    activity.setToolbarSubtitle(null);
                }
            }
        }

        // class node loacter in the main treeview
        public void locateNode(String className) {
            if (rv == null || rv.getAdapter() == null) return;
            TreeAdapter adapter = (TreeAdapter) rv.getAdapter();
            TreeNode target = findNodeRecursive(adapter.getRootNodes(), className);
            if (target != null) {
                for (TreeNode node = target.getParent(); node != null; node = node.getParent()) {
                    node.setExpanded(true);
                }
                adapter.refreshVisibleNodes();
                int pos = adapter.getPosition(target);
                if (pos != -1) {
                    rv.scrollToPosition(pos);
                    adapter.setHighlightedFullName(className);
                    AppExecutors.mainHandler().postDelayed(() -> adapter.setHighlightedFullName(null), 2000);
                }
            }
        }

        private TreeNode findNodeRecursive(List<TreeNode> nodes, String fullName) {
            for (TreeNode node : nodes) {
                if (node.getFullName().equals(fullName)) return node;
                TreeNode found = findNodeRecursive(node.getChildren(), fullName);
                if (found != null) return found;
            }
            return null;
        }

        @SuppressLint("NotifyDataSetChanged")
        public void updateUI() {
            if (rv == null) return;
            DexEditorActivity activity = (DexEditorActivity) getActivity();
            if (activity == null) return;

            // Reuse existing adapters for all tabs to avoid frame drops
            if (currentAdapter != null && position != 1) {
                if (currentAdapter instanceof TreeAdapter) {
                    ((TreeAdapter) currentAdapter).refreshVisibleNodes();
                } else if (currentAdapter instanceof StringAdapter stringAdapter) {
                    if (lastStringsVersion != activity.stringsVersion) {
                        stringAdapter.refresh();
                        lastStringsVersion = activity.stringsVersion;
                    } else {
                        activity.updateTranslationCounter(stringAdapter.getTranslatedCount(), activity.stringList.size());
                    }
                } else if (currentAdapter instanceof ConcatAdapter) {
                    List<? extends RecyclerView.Adapter<?>> adapters = ((ConcatAdapter) currentAdapter).getAdapters();
                    if (adapters.size() > 1) {
                        RecyclerView.Adapter<?> adapter = adapters.get(1);
                        if (adapter instanceof StringAdapter stringAdapter) {
                            if (lastStringsVersion != activity.stringsVersion) {
                                stringAdapter.refresh();
                                lastStringsVersion = activity.stringsVersion;
                            } else {
                                activity.updateTranslationCounter(stringAdapter.getTranslatedCount(), activity.stringList.size());
                            }
                        }
                    }
                } else {
                    currentAdapter.notifyDataSetChanged();
                }
                if (position != 1) return;
            }

            switch (position) {
                case 0:
                    currentAdapter = new TreeAdapter(getContext(), activity.treeRoots, new TreeAdapter.OnNodeClickListener() {
                        @Override
                        public void onNodeClick(TreeNode node) {
                            activity.openClass(node.getFullName());
                        }

                        @SuppressLint("NotifyDataSetChanged")
                        @Override
                        public void onNodeDeleted(TreeNode node) {
                            activity.deleteTreeTargetsWithUndo(Collections.singletonList(node), false, null);
                        }

                        @Override
                        public void onSelectionChanged(int count) {
                            activity.showMultipleFabs(count > 0);
                            if (count > 0) activity.fabDelete.show();
                            else activity.fabDelete.hide();
                        }

                        @Override
                        public void onSearch(TreeNode node) {
                            activity.pendingSearchPath = node.getFullName() + "/";
                            activity.explorerViewPager.setCurrentItem(2);
                        }

                        @Override
                        public void onAddClass(TreeNode node) {
                            activity.showAddClassDialog(node);
                        }

                        @Override
                        public void onRename(TreeNode node) {
                            activity.showRenameDialog(node);
                        }
                    }, false);
                    break;
                case 1:
                    // For History/Modified, we use ConcatAdapter which is slightly harder to reuse,
                    // but we can at least avoid rebuilding if not needed.
                    ConcatAdapter concatAdapter = new ConcatAdapter();
                    boolean hasRecently = !activity.historyNodes.isEmpty();
                    boolean hasModified = !activity.modifiedNodes.isEmpty();

                    if (hasRecently) {
                        concatAdapter.addAdapter(new HeaderAdapter("Recently", view ->
                            PopupMenus.show(view, menu -> menu.add("Clear all"), item -> {
                                if ("Clear all".contentEquals(Objects.requireNonNull(item.getTitle()))) {
                                    activity.historyNodes.clear();
                                    activity.refreshExplorerPage(1);
                                    return true;
                                }
                                return false;
                            })));
                        concatAdapter.addAdapter(new TreeAdapter(getContext(), activity.historyNodes, new TreeAdapter.OnNodeClickListener() {
                            @Override
                            public void onNodeClick(TreeNode node) {
                                activity.openClass(node.getFullName());
                            }

                            @Override
                            public void onNodeDeleted(TreeNode node) {
                                activity.historyNodes.remove(node);
                                activity.refreshExplorerPage(1);
                            }

                            @Override
                            public void onSelectionChanged(int count) {
                            }

                            @Override
                            public void onLocate(TreeNode node) {
                                activity.locateClass(node.getFullName());
                            }

                            @Override
                            public void onSearch(TreeNode node) {
                                activity.pendingSearchPath = node.getFullName() + "/";
                                activity.explorerViewPager.setCurrentItem(2);
                            }
                        }, true));
                    }

                    if (hasModified) {
                        concatAdapter.addAdapter(new HeaderAdapter("Modified"));
                        concatAdapter.addAdapter(new TreeAdapter(requireContext(), activity.modifiedNodes, new TreeAdapter.OnNodeClickListener() {
                            @Override
                            public void onNodeClick(TreeNode node) {
                                activity.openClass(node.getFullName());
                            }

                            @Override
                            public void onNodeDeleted(TreeNode node) { /* Modified nodes are from the tree */ }

                            @Override
                            public void onSelectionChanged(int count) {
                            }

                            @Override
                            public void onLocate(TreeNode node) {
                                activity.locateClass(node.getFullName());
                            }

                            @Override
                            public void onSearch(TreeNode node) {
                                activity.pendingSearchPath = node.getFullName() + "/";
                                activity.explorerViewPager.setCurrentItem(2);
                            }
                        }, false, true));
                    }
                    currentAdapter = concatAdapter;
                    break;
                case 2:
                    currentAdapter = new TreeAdapter(getContext(), activity.searchNodes, new TreeAdapter.OnNodeClickListener() {
                        @Override
                        public void onNodeClick(TreeNode node) {
                            activity.openClass(node.getFullName());
                        }

                        @Override
                        public void onNodeDeleted(TreeNode node) {
                            activity.searchNodes.remove(node);
                        }

                        @Override
                        public void onSelectionChanged(int count) {
                        }

                        @Override
                        public void onLocate(TreeNode node) {
                            activity.locateClass(node.getFullName());
                        }
                    }, true);
                    break;
                case 3: {
                    View header = LayoutInflater.from(getContext()).inflate(R.layout.strings_header, rv, false);
                    TextView btnReload = header.findViewById(R.id.btn_strings_reload);
                    TextView btnFilter = header.findViewById(R.id.btn_strings_filter);
                    TextView btnReplace = header.findViewById(R.id.btn_strings_replace);
                    TextView btnApply = header.findViewById(R.id.btn_strings_apply);

                    // holder trick so the click listener can reference the adapter it belongs to
                    final StringAdapter[] holder = new StringAdapter[1];
                    int onSurface = activity.onSurfaceColor();

                    StringAdapter stringAdapter = new StringAdapter(activity.stringList, text -> activity.showStringEditDialog(holder[0], btnApply, text), onSurface);
                    holder[0] = stringAdapter;
                    // MT-style "translated/total" counter in the toolbar subtitle.
                    stringAdapter.setModifiedCountListener(activity::updateTranslationCounter);
                    stringAdapter.refresh();
                    lastStringsVersion = activity.stringsVersion;

                    btnReload.setOnClickListener(v -> {
                        stringAdapter.clearModifications();
                        stringAdapter.setFilter(null);
                        btnApply.setVisibility(View.GONE);
                        activity.loadStrings();
                    });
                    btnFilter.setOnClickListener(v -> activity.showStringFilterDialog(stringAdapter));
                    btnReplace.setOnClickListener(v -> activity.showStringReplaceAllDialog());
                    btnApply.setOnClickListener(v -> activity.applyStringChanges(stringAdapter, btnApply));

                    currentAdapter = new ConcatAdapter(new SearchFragment.HeaderViewAdapter(header), stringAdapter);
                    break;
                }
            }
            if (currentAdapter != null) {
                rv.setAdapter(currentAdapter);
            }
        }
    }

    public void showStringEditDialog(final StringAdapter adapter, final View btnApply, final String original) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();

        // MT translation-mode style: the original string is shown read-only on
        // top, the editable field below holds the translation.
        final TextView originalView = new TextView(dialogContext);
        originalView.setText(original);
        originalView.setTextIsSelectable(true);
        originalView.setTextColor(onSurfaceColor());
        AppFont.applyTo(originalView);
        int textPad = (int) getDip(6);
        originalView.setPadding(textPad, textPad, textPad, textPad);
        // A long source string scrolls inside its own small viewport, capped
        // near 20% of the screen. A thin scroll wrapper keeps the text
        // selectable; ScrollingMovementMethod would break text selection.
        final NestedScrollView originalScroll =
                KeyboardUtil.boundedScroll(dialogContext, originalView, 0.20f);

        TextInputLayout editBox = MpFields.outlinedText(dialogContext,
                getString(R.string.edit_string), null, true);
        // MarginLayoutParams: TextInputLayout.onMeasure casts its params, and
        // the scroll wrapper must not leave plain LayoutParams in place.
        editBox.setLayoutParams(new TextInputLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final TextInputEditText editText = (TextInputEditText) editBox.getEditText();
        editText.setText(adapter.getPendingValue(original));
        editText.setSelection(editText.getText().length());
        // Keep the three-line floor of the old dialog for short strings.
        // Long strings wrap instead of scrolling sideways. Past the height
        // cap set below, the field scrolls its own content and shows the
        // vertical scrollbar.
        editText.setMinLines(3);
        editText.setGravity(Gravity.TOP | Gravity.START);
        editText.setHorizontallyScrolling(false);
        editText.setVerticalScrollBarEnabled(true);
        // The outer dialog scroll intercepts vertical drags past the touch
        // slop. When the field content overflows, ask the ancestors not to
        // intercept. The field then keeps the drag and its internal scroll
        // wins. The framework clears the flag on the next DOWN gesture. This
        // is the same pattern CommandHelperSettingsDialog uses for its list.
        editText.setOnTouchListener((view, event) -> {
            if (view.getParent() == null) return false;
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                view.getParent().requestDisallowInterceptTouchEvent(
                        view.canScrollVertically(1) || view.canScrollVertically(-1));
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                view.getParent().requestDisallowInterceptTouchEvent(false);
            }
            return false;
        });

        int pad = (int) getDip(16);
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad, pad, pad);
        container.addView(originalScroll);
        container.addView(editBox);
        container.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Fallback viewport: if the body needs more space than the window
        // leaves, this scroll keeps everything reachable. The title and the
        // button bar stay visible.
        final NestedScrollView scroll =
                KeyboardUtil.boundedScroll(dialogContext, container, 0.85f);

        final AlertDialog dialog = builder
                .setTitle(R.string.edit_string)
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(android.R.string.search_go, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        KeyboardUtil.focusOnShow(dialog, editText, false);
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);

        // Custom click listeners so "Search" doesn't auto-dismiss before we can read the field.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String newValue = editText.getText().toString();
            adapter.markModified(original, newValue);
            btnApply.setVisibility(adapter.hasModifications() ? View.VISIBLE : View.GONE);
            dialog.dismiss();
        });
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            dialog.dismiss();
            searchStringInClasses(original);
        });

        // Cap the field height on every measure pass instead of writing
        // LayoutParams from a layout listener: TextInputLayout casts its
        // child params during onMeasure, and swapped param types crash
        // with a ClassCastException. maxHeight keeps the type stable and
        // still scrolls the content inside the field past the cap.
        editText.setMaxHeight(Math.round(getResources().getDisplayMetrics()
                .heightPixels * 0.55f));
    }

    /** Shows the field error and the shared regex error dialog. */
    private void showInvalidRegexError(TextInputLayout field, PatternSyntaxException e) {
        String message = e.getIndex() >= 0
                ? getString(R.string.invalid_regex_at_index, e.getIndex())
                : getString(R.string.invalid_regex);
        MpFields.setError(field, message);
        if (!isFinishing() && !isDestroyed()) InvalidRegexDialog.show(this, e);
    }

    public AlertDialog showStringFilterDialog(final StringAdapter adapter) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();

        TextInputLayout filterBox = MpFields.outlinedText(dialogContext, null,
                getString(R.string.type_to_filter), false);
        MpFields.allowLongText(filterBox);
        filterBox.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final TextInputEditText editText = (TextInputEditText) filterBox.getEditText();
        editText.setId(R.id.dex_strings_filter_input);
        if (adapter.getCurrentFilter() != null) editText.setText(adapter.getCurrentFilter());

        int pad = (int) getDip(16);
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad, pad, pad);
        container.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        container.addView(filterBox);

        // Match case / regex / exactly match, like the other search dialogs of the app.
        UiStorePort.Store searchPrefs = ServiceLocator.get().uiStore().open("search_prefs");
        StringAdapter.FilterSpec current = adapter.getCurrentSpec();
        boolean matchCase = searchPrefs.getBoolean("strings_filter_match_case", false);
        boolean regex = searchPrefs.getBoolean("strings_filter_regex", false);
        boolean exactlyMatch = searchPrefs.getBoolean("strings_filter_exactly_match", false);
        if (current != null && current.active && (current.matchCase || current.regex || current.exact)) {
            matchCase = current.matchCase;
            regex = current.regex;
            exactlyMatch = current.exact;
        }
        MaterialCheckBox cbMatchCase = MpFields.checkBox(dialogContext,
                getString(R.string.match_case), matchCase, null);
        MaterialCheckBox cbRegex = MpFields.checkBox(dialogContext,
                getString(R.string.regex), regex, null);
        MaterialCheckBox cbExactlyMatch = MpFields.checkBox(dialogContext,
                getString(R.string.exactly_match), exactlyMatch, null);
        container.addView(cbMatchCase);
        container.addView(cbRegex);
        container.addView(cbExactlyMatch);

        AlertDialog filterDialog = builder
                .setTitle(R.string.filter_strings)
                .setView(container)
                .setPositiveButton(R.string.apply, null)
                .setNegativeButton(R.string.clear, (d, w) -> adapter.setFilter(null))
                .setNeutralButton(android.R.string.cancel, null)
                .create();
        SearchHistoryDropdown.attach(filterBox, editText, SearchHistoryStore.KEY_DEX_STRINGS_FILTER, this, filterDialog);
        KeyboardUtil.focusOnShow(filterDialog, editText, false);
        filterDialog.show();
        DialogUtil.keepButtonsHorizontal(filterDialog);
        // Custom click so an invalid regex keeps the dialog open instead of
        // silently closing and applying nothing.
        filterDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String filter = editText.getText().toString();
            if (cbRegex.isChecked() && !filter.isEmpty()) {
                try {
                    RegexGuard.compile(filter, cbMatchCase.isChecked());
                } catch (PatternSyntaxException e) {
                    showInvalidRegexError(filterBox, e);
                    return;
                }
            }
            StringAdapter.FilterSpec spec = new StringAdapter.FilterSpec();
            spec.query = filter;
            spec.matchCase = cbMatchCase.isChecked();
            spec.regex = cbRegex.isChecked();
            spec.exact = cbExactlyMatch.isChecked();
            spec.active = !filter.trim().isEmpty();
            try {
                adapter.applyFilter(spec);
            } catch (PatternSyntaxException e) {
                showInvalidRegexError(filterBox, e);
                return;
            }
            searchPrefs.edit()
                    .putBoolean("strings_filter_match_case", cbMatchCase.isChecked())
                    .putBoolean("strings_filter_regex", cbRegex.isChecked())
                    .putBoolean("strings_filter_exactly_match", cbExactlyMatch.isChecked())
                    .apply();
            ServiceLocator.get().searchHistoryStore().push(
                    SearchHistoryStore.KEY_DEX_STRINGS_FILTER, filter);
            filterDialog.dismiss();
        });
        return filterDialog;
    }

    public void showStringReplaceAllDialog() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();

        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) getDip(16);
        container.setPadding(pad, pad, pad, pad);

        TextInputLayout findBox = MpFields.outlinedText(dialogContext,
                getString(R.string.find), null, false);
        MpFields.allowLongText(findBox);
        final TextInputEditText etFind = (TextInputEditText) findBox.getEditText();
        TextInputLayout replaceBox = MpFields.outlinedText(dialogContext,
                getString(R.string.replace_with), null, false);
        MpFields.allowLongText(replaceBox);
        final TextInputEditText etReplace = (TextInputEditText) replaceBox.getEditText();
        final com.google.android.material.materialswitch.MaterialSwitch swMatchCase =
                MpFields.switchControl(dialogContext, getString(R.string.match_case),
                        ServiceLocator.get().uiStore().open("search_prefs")
                                .getBoolean("strings_replace_all_match_case", true), null);

        container.addView(findBox);
        container.addView(replaceBox);
        container.addView(swMatchCase);

        AlertDialog replaceAllDialog = builder
                .setTitle(R.string.replace_in_all_strings)
                .setView(container)
                .setPositiveButton(R.string.replace, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        SearchHistoryDropdown.attach(findBox, etFind, SearchHistoryStore.KEY_DEX_STRINGS_FILTER, this, replaceAllDialog);
        KeyboardUtil.focusOnShow(replaceAllDialog, etFind, false);
        replaceAllDialog.show();
        replaceAllDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String find = etFind.getText().toString();
            String replace = etReplace.getText().toString();
            if (find.isEmpty()) {
                MpFields.setError(findBox, getString(R.string.invalid_values));
                return;
            }
            ServiceLocator.get().uiStore().open("search_prefs").edit()
                    .putBoolean("strings_replace_all_match_case", swMatchCase.isChecked())
                    .apply();
            if (!find.trim().isEmpty()) {
                ServiceLocator.get().searchHistoryStore().push(SearchHistoryStore.KEY_DEX_STRINGS_FILTER, find);
            }
            new StringBatchTask(this, null, find, replace, swMatchCase.isChecked(), null).start();
            replaceAllDialog.dismiss();
        });
    }

    public void applyStringChanges(final StringAdapter adapter, final View btnApply) {
        final Map<String, String> changes = new LinkedHashMap<>(adapter.getModifiedStrings());
        if (changes.isEmpty()) return;
        new StringBatchTask(this, changes, null, null, true, () -> {
            adapter.clearModifications();
            btnApply.setVisibility(View.GONE);
            loadStrings();
        }).start();
    }

    /** Toolbar counter for the strings/translation tab: "modified/total". */
    public void updateTranslationCounter(int modified, int total) {
        if (getSupportActionBar() == null) return;
        if (explorerViewPager != null && explorerViewPager.getCurrentItem() == 3) {
            translationCounterShown = true;
            getSupportActionBar().setSubtitle(modified + "/" + total);
        }
    }

    /** Switches to the Search tab and runs a "String" type search for the given exact text. */
    public void searchStringInClasses(String query) {
        captureSearchOrigin();
        pendingStringSearchQuery = query;
        showSearchTab();
        Fragment f = getSupportFragmentManager().findFragmentByTag("f2002");
        if (f instanceof SearchFragment search && f.isAdded() && f.getView() != null) {
            pendingStringSearchQuery = null;
            search.runStringSearch(query);
        }
        // A retained Search fragment can exist without its view/activity during
        // pager changes. onResume consumes the pending query once it is ready.
    }

    private void runUsageOnSearchTab(Runnable search) {
        captureSearchOrigin();
        showSearchTab();
        Fragment f = getSupportFragmentManager().findFragmentByTag("f2002");
        if (f instanceof SearchFragment && f.isAdded()) {
            search.run();
        } else {
            pendingUsageSearch = search;
        }
    }

    public void showSearchTab() {
        try {
            if (viewPager != null && viewPager.getVisibility() == View.VISIBLE) hideEditor();
        } catch (Exception ignored) {
        }
        try {
            if (explorerViewPager != null) explorerViewPager.setCurrentItem(2, true);
        } catch (Exception ignored) {
        }
    }

    /** Reveals search results without closing an editor the user returned to. */
    public void revealSearchResultsTab() {
        if (viewPager != null && viewPager.getVisibility() == View.VISIBLE) return;
        showSearchTab();
    }

    public void searchMethodUsages(String slashClass, String methodName, String proto, boolean includeOverrides) {
        runUsageOnSearchTab(() -> {
            Fragment f = getSupportFragmentManager().findFragmentByTag("f2002");
            if (f instanceof SearchFragment) {
                ((SearchFragment) f).runMethodUsageSearch(slashClass, methodName, proto, includeOverrides);
            }
        });
    }

    public void traceMethodCallers(String slashClass, String enclosingMethodSig) {
        if (slashClass == null || enclosingMethodSig == null) return;
        int pIndex = enclosingMethodSig.indexOf('(');
        if (pIndex == -1) {
            searchMethodUsages(slashClass, enclosingMethodSig, "()V", false);
            return;
        }
        String methodName = enclosingMethodSig.substring(0, pIndex);
        String proto = enclosingMethodSig.substring(pIndex);
        searchMethodUsages(slashClass, methodName, proto, false);
    }

    public void decompileMethodToJava(String className, String methodName) {
        String code = null;
        for (int i = 0; i < tabs.size(); i++) {
            EditorTab tab = tabs.get(i);
            if (tab.className.equals(className) && tab.type == 0) {
                UnifiedEditorFragment frag = getFragmentAtIndex(i);
                code = (frag != null && frag.getEditor() != null) ? frag.getCode() : tab.content;
                break;
            }
        }
        if (code == null) {
            try {
                code = readClassSmaliFromTree(className);
            } catch (Exception ignored) {}
        }
        if (code == null) {
            MpFeedback.show(this, "Class not found", null);
            return;
        }

        String methodSmali = !TextUtils.isEmpty(methodName)
                ? SmaliMethodBody.extractMethodSmali(code, methodName) : "";
        final boolean hasMethod = !methodSmali.isEmpty();
        final String resolvedMethodName = hasMethod ? methodName : null;
        final String title = hasMethod
                ? SmaliHelper.extractSimpleName(className) + "." + methodName + ".java"
                : SmaliHelper.extractSimpleName(className) + ".java";
        for (int i = 0; i < tabs.size(); i++) {
            EditorTab existing = tabs.get(i);
            if (existing.className.equals(className) && existing.type == 1
                    && existing.title.equals(title)
                    && Objects.equals(existing.javaMethodName, resolvedMethodName)) {
                showEditor(i);
                return;
            }
        }

        final String smaliCode = hasMethod ? methodSmali : code;
        final ProgressManager pd = new ProgressManager(this, true)
                .setOperation(R.string.decompiling)
                .setText(getString(R.string.decompiling))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> task = AppExecutors.io().submit(() -> {
            try {
                int ver = dexVersion;
                try {
                    if (classTree != null) ver = classTree.getOpenedDexVersion();
                } catch (Exception ignored) {}
                final String java = Smali2Java.translate(smaliCode, ver);
                if (pd.isCancelling() || Thread.currentThread().isInterrupted()) return;
                AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () -> {
                    if (pd.isCancelling()) return;
                    if (resolvedMethodName != null) {
                        addMethodJavaTab(className, title, resolvedMethodName, java);
                    } else {
                        addTab(className, title, java, 1);
                    }
                });
            } catch (final Exception e) {
                if (pd.isCancelling() || Thread.currentThread().isInterrupted()
                        || TransferCancelledException.isCancellation(e)) return;
                AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () ->
                        Notify_MT.Notify(DexEditorActivity.this, getString(R.string.error), e.toString(), getString(R.string.close)));
            } finally {
                pd.onFinished();
                pd.dismiss();
            }
        });
        pd.bindFuture(task);
    }

    public void searchMethodOverrides(String slashClass, String methodName, String proto) {
        runUsageOnSearchTab(() -> {
            Fragment f = getSupportFragmentManager().findFragmentByTag("f2002");
            if (f instanceof SearchFragment) {
                ((SearchFragment) f).runOverrideSearch(slashClass, methodName, proto);
            }
        });
    }

    public void searchFieldUsages(String slashClass, String fieldName, String fieldType, int mode) {
        runUsageOnSearchTab(() -> {
            Fragment f = getSupportFragmentManager().findFragmentByTag("f2002");
            if (f instanceof SearchFragment) {
                ((SearchFragment) f).runFieldUsageSearch(slashClass, fieldName, fieldType, mode);
            }
        });
    }

    public void searchClassUsages(String slashClass) {
        runUsageOnSearchTab(() -> {
            Fragment f = getSupportFragmentManager().findFragmentByTag("f2002");
            if (f instanceof SearchFragment) {
                ((SearchFragment) f).runClassUsageSearch(slashClass);
            }
        });
    }

    public void searchSubclasses(String slashClass) {
        runUsageOnSearchTab(() -> {
            Fragment f = getSupportFragmentManager().findFragmentByTag("f2002");
            if (f instanceof SearchFragment) {
                ((SearchFragment) f).runSubclassSearch(slashClass);
            }
        });
    }

    private static class ExplorerTabAdapter extends FragmentStateAdapter {
        public ExplorerTabAdapter(@NonNull BaseActivity activity) {
            super(activity);
        }

        @NonNull
        @Override
        public Fragment createFragment(int position) {
            if (position == 2) return new SearchFragment();
            return ExplorerPageFragment.newInstance(position);
        }

        @Override
        public int getItemCount() {
            return 4;
        }

        @Override
        public long getItemId(int position) {
            return 2000 + position;
        }

        @Override
        public boolean containsItem(long itemId) {
            return itemId >= 2000 && itemId <= 2003;
        }
    }

    private static class StringBatchTask {
        private final WeakReference<DexEditorActivity> activityRef;
        private final Map<String, String> exactReplacements; // nullable
        private final String findSubstring;                  // nullable
        private final String replaceSubstring;
        private final boolean matchCase;
        private final Runnable onDone;
        private final Handler mainHandler = AppExecutors.mainHandler();
        private ProgressManager progressDialog;
        private volatile boolean isStopped = false;

        StringBatchTask(DexEditorActivity activity, Map<String, String> exactReplacements,
                        String findSubstring, String replaceSubstring, boolean matchCase, Runnable onDone) {
            this.activityRef = new WeakReference<>(activity);
            this.exactReplacements = exactReplacements;
            this.findSubstring = findSubstring;
            this.replaceSubstring = replaceSubstring;
            this.matchCase = matchCase;
            this.onDone = onDone;
        }

        void start() {
            final DexEditorActivity activity = activityRef.get();
            if (activity == null || activity.classTree == null) return;

            progressDialog = new ProgressManager(activity, false)
                    .setOperation(R.string.applying_changes)
                    .setText(activity.getString(R.string.applying_changes))
                    .setCancellable(true)
                    .setHideable(false);
            progressDialog.onCancel(() -> isStopped = true);
            progressDialog.show();

            final Map<String, String> openTabsContent = new HashMap<>();
            for (int i = 0; i < activity.tabs.size(); i++) {
                EditorTab tab = activity.tabs.get(i);
                if (tab.type == 0) {
                    UnifiedEditorFragment ef = activity.getFragmentAtIndex(i);
                    if (ef != null && ef.getEditor() != null) {
                        openTabsContent.put(tab.className, ef.getEditor().getText().toString());
                    } else if (tab.content != null) {
                        openTabsContent.put(tab.className, tab.content);
                    }
                }
            }

            Future<?> future = AppExecutors.io().submit(() -> {
                List<ClassDef> classes;
                synchronized (activity.classTree.getClassMap()) {
                    classes = new ArrayList<>(activity.classTree.getClassMap().values());
                }
                int total = classes.size();
                int processed = 0, replacedCount = 0, affectedClasses = 0;
                final Map<String, String> updatedTabs = new HashMap<>();
                final List<String> failedClasses = new ArrayList<>();

                for (ClassDef classDef : classes) {
                    if (isStopped) break;
                    String fullType = classDef.getType();
                    String className = fullType.substring(1, fullType.length() - 1);
                    try {
                        String original = openTabsContent.containsKey(className)
                                ? openTabsContent.get(className)
                                : activity.classTree.getSmaliByType(classDef);

                        SmaliSearchText.ReplaceResult res = SmaliSearchText.replaceLiterals(original, decoded -> {
                            String replaced = applyRules(decoded);
                            return replaced.equals(decoded) ? null : new SmaliSearchText.LiteralReplacement(replaced, 1);
                        });
                        int countInClass = res.count();

                        if (countInClass > 0) {
                            String modified = res.text();
                            boolean isOpenTab = openTabsContent.containsKey(className);
                            boolean deferToOpenTab = isOpenTab && findSubstring != null;
                            try {
                                ClassDef newDef = Smali.assemble(modified, SharedSmaliUtils.ASSEMBLE_OPTIONS, activity.dexVersion);
                                if (!deferToOpenTab) {
                                    activity.classTree.saveClassDefIfChanged(newDef, modified);
                                }
                            } catch (Exception e) {
                                if (!deferToOpenTab) {
                                    activity.classTree.saveSmali(className, modified);
                                }
                                failedClasses.add(className + (deferToOpenTab
                                        ? " (Left in open tab): " : " (Saved as raw): ") + e.getMessage());
                            }
                            replacedCount += countInClass;
                            affectedClasses++;
                            if (isOpenTab) updatedTabs.put(className, modified);
                        }
                    } catch (Exception e) {
                        failedClasses.add(className + ": " + (e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()));
                    }

                    processed++;
                    if (progressDialog != null) progressDialog.setProgress(processed, total);
                }

                if (progressDialog != null) {
                    progressDialog.onFinished();
                    progressDialog.dismiss();
                }
                final int finalReplaced = replacedCount, finalAffected = affectedClasses;
                mainHandler.post(() -> {
                    if (!updatedTabs.isEmpty()) {
                        for (Map.Entry<String, String> e : updatedTabs.entrySet()) {
                            for (int i = 0; i < activity.tabs.size(); i++) {
                                EditorTab tab = activity.tabs.get(i);
                                if (tab.className.equals(e.getKey()) && tab.type == 0) {
                                    UnifiedEditorFragment ef = activity.getFragmentAtIndex(i);
                                    String toApply = e.getValue();
                                    if (findSubstring != null) {
                                        String live = ef != null && ef.getEditor() != null
                                                ? ef.getEditor().getText().toString()
                                                : (tab.content != null ? tab.content : "");
                                        String expected = openTabsContent.get(e.getKey());
                                        if (expected == null || !live.equals(expected)) {
                                            SmaliSearchText.ReplaceResult fresh = computeReplace(live);
                                            if (fresh == null || fresh.count() == 0) continue;
                                            toApply = fresh.text();
                                        }
                                    }
                                    if (ef != null && ef.getEditor() != null) {
                                        ef.replaceTextUndoable(toApply);
                                    } else {
                                        tab.content = toApply;
                                        tab.isModified = !toApply.equals(tab.originalContent);
                                    }
                                }
                            }
                        }
                        activity.handleUndoRedo();
                        if (activity.tabsAdapter != null) activity.tabsAdapter.notifyDataSetChanged();
                    }
                    Notify_MT.Notify(activity, "Info", "Replaced " + finalReplaced + " occurrence(s) in " + finalAffected + " class(es).", "Close");
                    if (!failedClasses.isEmpty() && !activity.isFinishing() && !activity.isDestroyed()) {
                        StringBuilder errSb = new StringBuilder();
                        int limit = Math.min(failedClasses.size(), 20);
                        for (int i = 0; i < limit; i++) {
                            if (i > 0) errSb.append("\n");
                            errSb.append(failedClasses.get(i));
                        }
                        if (failedClasses.size() > 20) {
                            errSb.append("\n... and ").append(failedClasses.size() - 20).append(" more.");
                        }
                        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                                .setTitle(R.string.replacement_errors)
                                .setMessage(errSb.toString())
                                .setPositiveButton(android.R.string.ok, null));
                        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
                        AppFont.applyTo(dialog.findViewById(android.R.id.message));
                        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
                    }
                    if (finalReplaced > 0) {
                        activity.isChanged = true;
                        activity.needsModifiedTreeRebuild = true;
                        activity.refreshExplorerPage(1);
                    }
                    if (onDone != null) onDone.run();
                });
            });
            progressDialog.bindFuture(future);
        }

        private SmaliSearchText.ReplaceResult computeReplace(String source) {
            try {
                return SmaliSearchText.replaceLiterals(source, decoded -> {
                    String replaced = applyRules(decoded);
                    return replaced.equals(decoded) ? null : new SmaliSearchText.LiteralReplacement(replaced, 1);
                });
            } catch (Exception e) {
                return null;
            }
        }

        private String applyRules(String literal) {
            if (exactReplacements != null) {
                String rep = exactReplacements.get(literal);
                if (rep != null) return rep; // exact whole-literal match (used by "Apply changes")
            }
            if (findSubstring != null && !findSubstring.isEmpty()) {
                if (matchCase) {
                    return literal.replace(findSubstring, replaceSubstring);
                } else {
                    Pattern p = Pattern.compile(Pattern.quote(findSubstring), Pattern.CASE_INSENSITIVE);
                    return p.matcher(literal).replaceAll(Matcher.quoteReplacement(replaceSubstring));
                }
            }
            return literal;
        }
    }

    // Task to load DEX file
    private class LoadDexTask implements Runnable {
        @Override
        public void run() {
            try {
                if (coreLoadCancelled || Thread.currentThread().isInterrupted()
                        || isDestroyed() || session.isClosed()) return;
                boolean firstLoad = session.tree() == null;
                DexTreePort loaded = session.load();
                if (coreLoadCancelled || Thread.currentThread().isInterrupted()
                        || isDestroyed() || session.isClosed()) return;
                classTree = loaded;
                classTree.setSaveStateListener((changed, saved) -> { isChanged = changed; isSaved = saved; });
                if (firstLoad) applyPersistedCompilationOptions();
                else {
                    CompilationOptions options = classTree.getCompilationOptions();
                    sessionOptions.dexVersion = options.dexVersion;
                    sessionOptions.removeAllDebug = options.removeAllDebug;
                    sessionOptions.removeDebugSource = options.removeDebugSource;
                    sessionOptions.removeDebugLine = options.removeDebugLine;
                    sessionOptions.removeDebugParam = options.removeDebugParam;
                    sessionOptions.removeDebugPrologue = options.removeDebugPrologue;
                    sessionOptions.removeDebugLocal = options.removeDebugLocal;
                }
                // Pre-build trees in background to avoid UI lag
                final List<TreeNode> roots = classTree.buildFullTree();
                if (coreLoadCancelled || Thread.currentThread().isInterrupted()
                        || isDestroyed() || session.isClosed()) return;
                final List<TreeNode> modified = classTree.buildEditedFullTree();

                int loadedDexVer = 35;
                try {
                    loadedDexVer = classTree.getOpenedDexVersion();
                } catch (Exception ignored) {
                }
                if (loadedDexVer <= 0) loadedDexVer = dexPref.getInt("dexVer", 35);
                final int finalVer = loadedDexVer > 0 ? loadedDexVer : 35;

                AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () -> {
                    if (coreLoadCancelled || isDestroyed() || session.isClosed()) return;
                    try {
                        dexVersion = finalVer;
                        treeRoots.clear();
                        treeRoots.addAll(roots);
                        modifiedNodes.clear();
                        modifiedNodes.addAll(modified);
                        needsModifiedTreeRebuild = false;
                        needsExplorerRefresh = true;
                        // update toolbar
                        updateToolbar();
                        refreshExplorerPage(0);
                        // Strings are expensive to parse, so they load on
                        // demand when the Strings tab is opened (see the
                        // ViewPager callback) - never eagerly at startup.
                        // Only exception: the tab is already on screen here,
                        // e.g. entered via the "openTab" extra, whose tab
                        // callback ran before the class tree existed.
                        if (explorerViewPager.getCurrentItem() == 3 && stringList.isEmpty()) loadStrings();
                        if (retainedView.editorVisible && retainedView.selectedTab >= 0
                                && retainedView.selectedTab < tabs.size()) showEditor(retainedView.selectedTab);
                        else if (openTabRequested < 0) showTreeView();
                        EditorLongPressHints.showIfNeeded(DexEditorActivity.this, "dex_editor", R.string.dex_editor_plus,
                                EditorLongPressHints.minimizeHint(),
                                EditorLongPressHints.hint(R.string.lp_target_class_header, R.string.lp_action_class_menu),
                                EditorLongPressHints.hint(R.string.lp_target_method_header, R.string.lp_action_select_method),
                                EditorLongPressHints.hint(R.string.lp_target_dex_tree_item, R.string.lp_action_dex_tree_menu),
                                EditorLongPressHints.translateHint());
                    } catch (Exception e) {
                        handleUiThreadError(e);
                    }
                });
            } catch (final Exception e) {
                showProcessingProgress(false);
                if (coreLoadCancelled || TransferCancelledException.isCancellation(e)) {
                    AppExecutors.runOnUiIfAlive(DexEditorActivity.this, DexEditorActivity.this::finish);
                } else {
                    AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () -> showErrorDialog(e));
                }
            } finally {
                if (!isDestroyed()) showProcessingProgress(false);
            }
        }

        private void handleUiThreadError(Exception e) {
            MaterialAlertDialogBuilder builder = BaseDialog.builder(DexEditorActivity.this);
            builder.setTitle(getString(R.string.error));
            builder.setMessage(getString(R.string.ui_update_failed, e.getMessage()));
            builder.setPositiveButton(android.R.string.ok, null);
            try {
                AlertDialog dialog = DialogUtil.showHorizontal(builder);
                AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
                AppFont.applyTo(dialog.findViewById(android.R.id.message));
                AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
            } catch (android.view.WindowManager.BadTokenException ignored) {
                // Same swallow as Notify_MT.Dlg_Style: window token not yet valid.
            }
        }

        private void showErrorDialog(final Exception e) {
            MaterialAlertDialogBuilder builder = BaseDialog.builder(DexEditorActivity.this);
            builder.setTitle(getString(R.string.error));
            builder.setMessage(getString(R.string.failed_to_process_dex_files, e.getMessage()));
            builder.setPositiveButton(R.string.go_back, (dialog, which) -> finish());
            builder.setCancelable(false);
            try {
                AlertDialog dialog = DialogUtil.showHorizontal(builder);
                AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
                AppFont.applyTo(dialog.findViewById(android.R.id.message));
                AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
            } catch (android.view.WindowManager.BadTokenException ignored) {
                // Same swallow as Notify_MT.Dlg_Style: window token not yet valid.
            }
        }
    }

    private static final String AGGREGATE_SAVE_KEY = "__aggregate_dex_image__";

    @Override
    protected void onResume() {
        super.onResume();
        if (session != null) {
            CompletableFuture<SaveResult> running = session.existingSave(AGGREGATE_SAVE_KEY);
            if (running != null && !running.isDone()) observeAggregate(running);
        }
    }

    private class SaveAndExitClickListener implements DialogInterface.OnClickListener {
        @Override
        public void onClick(DialogInterface dialogInterface, int i) {
            if (session == null || classTree == null) return;
            // Session-owned aggregate: observe an in-flight run instead of saving twice.
            CompletableFuture<SaveResult> running = session.existingSave(AGGREGATE_SAVE_KEY);
            if (running != null && !running.isDone()) {
                observeAggregate(running);
                return;
            }
            final List<String> inputPaths = getIntent().getStringArrayListExtra("SelectedDexFiles");
            // Aggregate future is created before any tab save starts.
            final CompletableFuture<SaveResult> aggregate = new CompletableFuture<>();
            session.trackSave(AGGREGATE_SAVE_KEY, aggregate);
            observeAggregate(aggregate);

            saveMultipleTabsInternal(businessDirtyTabs(), null,
                    () -> commitImages(aggregate, inputPaths),
                    () -> aggregate.complete(new DexSaveResult(
                            SaveResult.Status.CANCELLED, null, 0L, -1L, "", -1L)));
        }
    }

    private volatile ProgressManager imageProgressDialog;

    private void commitImages(final CompletableFuture<SaveResult> aggregate,
                              final List<String> inputPaths) {
        // Runs on the UI thread after tab-save dialogs have finished: show the
        // single image-phase progress dialog here so dialogs never overlap.
        final ProgressManager pd = new ProgressManager(this, false)
                .setOperation(R.string.processing)
                .setText("...")
                .setProgress(0, Math.max(1, inputPaths == null ? 1 : inputPaths.size()))
                .setCancellable(true)
                .setHideable(false)
                .show();
        imageProgressDialog = pd;
        AppExecutors.io().submit(() -> {
            try {
                if (inputPaths == null || inputPaths.isEmpty()) {
                    aggregate.complete(new DexSaveResult(SaveResult.Status.SAVED, null, 0L, 0L, "", 0L));
                    return;
                }
                int index = 0;
                for (String path : inputPaths) {
                    if (pd.isCancelling() || Thread.currentThread().isInterrupted()) {
                        aggregate.complete(new DexSaveResult(SaveResult.Status.CANCELLED, null, 0L, -1L, "", -1L));
                        return;
                    }
                    final int step = ++index;
                    pd.setText("Compiling " + step + "/" + inputPaths.size());
                    File originalFile = new File(path);
                    File outputRoot = originalFile.getParentFile();
                    String fileName = originalFile.getName();
                    final long generation = classTree.dexGeneration(fileName);
                    final long baseRevision = 0L;
                    DexImageSnapshot snapshot = new DexImageSnapshot() {
                        @Override public DocumentId documentId() {
                            return new DocumentId("dex-image:" + fileName);
                        }
                        @Override public String dexFileName() { return fileName; }
                        @Override public long generationSnapshot() { return generation; }
                        @Override public long baseRevision() { return baseRevision; }
                    };
                    DexImageRepository repository =
                            ServiceLocator.get().dexImageRepository(classTree, outputRoot);
                    DexSaveResult result = repository.commitImage(snapshot).get();
                    if (result == null || result.status() != SaveResult.Status.SAVED) {
                        aggregate.complete(result != null ? result : new DexSaveResult(
                                SaveResult.Status.FAILED, new IllegalStateException("Empty image result"),
                                baseRevision, -1L, fileName, -1L));
                        return;
                    }
                    // Never finish on a stale generation; the editor stays open and dirty.
                    if (classTree.dexGeneration(fileName) != result.persistedGeneration()) {
                        aggregate.complete(new DexSaveResult(SaveResult.Status.CANCELLED, null,
                                baseRevision, -1L, fileName, result.persistedGeneration()));
                        return;
                    }
                    pd.setProgress(step, inputPaths.size());
                }
                aggregate.complete(new DexSaveResult(SaveResult.Status.SAVED, null, 0L, 0L, "", 0L));
            } catch (Throwable failure) {
                Throwable cause = failure;
                while (cause.getCause() != null && cause.getCause() != cause) cause = cause.getCause();
                boolean cancelled = TransferCancelledException.isCancellation(cause)
                        || cause instanceof CancellationException;
                aggregate.complete(new DexSaveResult(
                        cancelled ? SaveResult.Status.CANCELLED : SaveResult.Status.FAILED,
                        cancelled ? null : cause, 0L, -1L, "", -1L));
            } finally {
                AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () -> {
                    if (imageProgressDialog == pd) imageProgressDialog = null;
                    pd.onFinished();
                    pd.dismiss();
                });
            }
        });
    }

    private volatile CompletableFuture<SaveResult> observingAggregate;

    private void observeAggregate(final CompletableFuture<SaveResult> aggregate) {
        if (observingAggregate == aggregate) return;
        observingAggregate = aggregate;
        // Never bind or cancel the session-owned future from a dialog: dialog
        // dismissal on rotation must not cancel an in-flight save.
        aggregate.whenComplete((result, error) ->
                AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () -> {
                    ProgressManager pd = imageProgressDialog;
                    if (pd != null) {
                        imageProgressDialog = null;
                        pd.onFinished();
                        pd.dismiss();
                    }
                    if (observingAggregate == aggregate) observingAggregate = null;
                    synchronized (session) {
                        if (session.existingSave(AGGREGATE_SAVE_KEY) != aggregate) return;
                        session.clearSave(AGGREGATE_SAVE_KEY);
                    }
                    SaveResult outcome = error != null
                            ? new DexSaveResult(SaveResult.Status.FAILED, error, 0L, -1L, "", -1L)
                            : result;
                    finishAggregateUi(outcome);
                }));
    }

    private void finishAggregateUi(SaveResult outcome) {
        if (outcome != null && outcome.status() == SaveResult.Status.SAVED) {
            // Legacy clean-state bookkeeping and result contract.
            EditorPositionManager.getInstance(DexEditorActivity.this).clear();
            Intent resultIntent = new Intent();
            List<String> dexPaths = getIntent().getStringArrayListExtra("SelectedDexFiles");
            if (dexPaths != null && !dexPaths.isEmpty()) {
                resultIntent.setData(Uri.fromFile(new File(dexPaths.get(0))));
                resultIntent.putStringArrayListExtra("SelectedDexFiles", new ArrayList<>(dexPaths));
            }
            resultIntent.setFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent launch = getIntent();
            if (launch != null) {
                String zf = launch.getStringExtra("zipFilePath");
                String ze = launch.getStringExtra("zipEntryPath");
                if (zf != null) resultIntent.putExtra("zipFilePath", zf);
                if (ze != null) resultIntent.putExtra("zipEntryPath", ze);
            }
            session.keepResult();
            setEditorResult(757, resultIntent);
            finish();
            return;
        }
        if (outcome == null || outcome.status() == SaveResult.Status.CANCELLED) {
            MpFeedback.show(this, getString(R.string.cancelled), null);
            return;
        }
        final Throwable failure = outcome.failure();
        final String msg = failure != null ? failure.getMessage() : null;
        if (msg != null && msg.startsWith("COMPILE_ERROR:")) {
            String[] parts = msg.split(":", 3);
            final String faultyClass = parts.length > 1 ? parts[1] : "";
            final String error = parts.length > 2 ? parts[2] : msg;
            int line = -1;
            int column = -1;
            try {
                Matcher matcher = Pattern.compile("\\[(\\d+),(\\d+)]").matcher(error);
                if (matcher.find()) {
                    line = Integer.parseInt(Objects.requireNonNull(matcher.group(1))) - 1;
                    column = Integer.parseInt(Objects.requireNonNull(matcher.group(2))) - 1;
                }
            } catch (Exception ignored) {
            }
            final int finalLine = line;
            final int finalColumn = column;
            AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(DexEditorActivity.this)
                    .setTitle(R.string.compile_error)
                    .setMessage("Class: " + faultyClass + "\n\n" + error)
                    .setPositiveButton(R.string.fix, (d, w) -> {
                        if (finalLine != -1) {
                            openClassAtLine(faultyClass, finalLine, finalColumn, null);
                        } else {
                            openClass(faultyClass);
                        }
                    })
                    .setNegativeButton(android.R.string.cancel, null));
            AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
            AppFont.applyTo(dialog.findViewById(android.R.id.message));
            AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
            AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        } else {
            showErrorDialog("An error occurred while processing dex\n\n---StackTrace---\n\n" + failure);
        }
    }

    private TreeAdapter currentTreeAdapter() {
        try {
            Fragment currentFragment = getSupportFragmentManager().findFragmentByTag("f" + (2000 + explorerViewPager.getCurrentItem()));
            if (currentFragment instanceof ExplorerPageFragment) {
                RecyclerView rv = ((ExplorerPageFragment) currentFragment).rv;
                if (rv != null && rv.getAdapter() instanceof TreeAdapter adapter) return adapter;
            }
        } catch (Exception ignored) {}
        return null;
    }

    private void showBatchExportDialog() {
        TreeAdapter adapter = currentTreeAdapter();
        List<TreeNode> selected = adapter == null ? null : adapter.getSelectedNodes();
        if (selected == null || selected.isEmpty() || classTree == null) {
            MpFeedback.show(this, getString(R.string.dex_export_none), null);
            return;
        }
        String[] formats = {getString(R.string.dex_export_smali), getString(R.string.dex_export_dex), getString(R.string.dex_export_jar)};
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.dex_export_title)
                .setItems(formats, (d, which) -> openExportFolderPicker(selected, which))
                .setNegativeButton(android.R.string.cancel, null));
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
    }

    private void openExportFolderPicker(List<TreeNode> selected, int format) {
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_type = FilePickerDialog.DIR_SELECT;
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.preferenceKey = "dex_export";
        FilePickerDialog picker = new FilePickerDialog(this, props);
        picker.setTitle(getString(R.string.dex_export_choose_folder));
        picker.setDialogSelectionListener(files -> {
            if (files == null || files.length == 0) return;
            runBatchExport(selected, format, new File(files[0]));
        });
        picker.show();
    }

    private void runBatchExport(List<TreeNode> selected, int format, File destDir) {
        if (destDir == null || !destDir.isDirectory()) {
            showErrorDialog(getString(R.string.dex_export_none));
            return;
        }
        final ProgressManager pm = new ProgressManager(DexEditorActivity.this, false)
                .setOperation(R.string.exporting)
                .setText(getString(R.string.exporting))
                .setCancellable(true)
                .setHideable(false)
                .show();
        progressDialog = pm;
        AppExecutors.io().execute(() -> {
            try {
                List<String> types = DexBatchExporter.resolveTypes(classTree, selected);
                if (types.isEmpty()) throw new Exception(getString(R.string.dex_export_none));
                int version = classTree.getOpenedDexVersion();
                Map<String, ClassDef> defs = DexBatchExporter.resolveDefs(classTree, types, version,
                        pm.control(), pm::setProgress);
                String done;
                if (format == DexBatchExporter.FORMAT_DEX) {
                    File out = DexBatchExporter.exportDex(defs, version, destDir, "classes",
                            pm.control(), pm::setProgress);
                    done = getString(R.string.exported_to_X, out.getAbsolutePath());
                } else if (format == DexBatchExporter.FORMAT_JAR) {
                    File out = DexBatchExporter.exportJar(defs, version, getCacheDir(), destDir, "classes",
                            pm.control(), pm::setProgress);
                    done = getString(R.string.exported_to_X, out.getAbsolutePath());
                } else {
                    File smaliDir = new File(destDir, "smali");
                    smaliDir.mkdirs();
                    int n = DexBatchExporter.exportSmali(classTree, defs, smaliDir,
                            pm.control(), pm::setProgress);
                    done = getString(R.string.exported_to_X, smaliDir.getAbsolutePath()) + " (" + n + ")";
                }
                String finalDone = done;
                AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () ->
                        MpFeedback.show(DexEditorActivity.this, finalDone, null));
            } catch (Exception e) {
                boolean cancelled = pm.isCancelling() || TransferCancelledException.isCancellation(e);
                AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () -> {
                    if (cancelled) {
                        MpFeedback.show(DexEditorActivity.this, getString(R.string.cancelled), null);
                    } else {
                        showErrorDialog(e.toString());
                    }
                });
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
    }

    // batch class deletion function
    private class DeleteButtonClickListener implements View.OnClickListener {
        @Override
        public void onClick(View view) {
            Fragment currentFragment = getSupportFragmentManager().findFragmentByTag("f" + (2000 + explorerViewPager.getCurrentItem()));
            if (!(currentFragment instanceof ExplorerPageFragment)) {
                return;
            }
            RecyclerView rv = ((ExplorerPageFragment) currentFragment).rv;
            if (rv == null || !(rv.getAdapter() instanceof TreeAdapter adapter)) {
                return;
            }
            List<TreeNode> selected = adapter.getSelectedNodes();
            if (selected == null || selected.isEmpty()) {
                return;
            }
            MaterialAlertDialogBuilder builder = BaseDialog.builder(DexEditorActivity.this);
            builder.setTitle(R.string.delete);
            builder.setMessage(getString(R.string.confirm_delete_selected_count, selected.size()));
            builder.setPositiveButton(R.string.delete, (dialog, which) ->
                    deleteTreeTargetsWithUndo(new ArrayList<>(selected), true, () -> {
                        adapter.removeSelectedNodes();
                        adapter.setSelectionMode(false);
                        showMultipleFabs(false);
                        fabDelete.hide();
                    }));
            builder.setNegativeButton(android.R.string.cancel, null);
            AlertDialog dialog = DialogUtil.showHorizontal(builder);
            AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
            AppFont.applyTo(dialog.findViewById(android.R.id.message));
            AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
            AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        }
    }

    private void deleteTreeTargetsWithUndo(List<TreeNode> targets, boolean batch, Runnable uiCleanup) {
        if (classTree == null || targets == null || targets.isEmpty()) return;
        final List<String> namesToDelete = new ArrayList<>();
        final List<String> rawNames = new ArrayList<>();
        final List<Boolean> rawDirs = new ArrayList<>();
        for (TreeNode node : targets) {
            if (node == null || node.getFullName() == null) continue;
            String fullName = node.getFullName();
            namesToDelete.add(fullName + (node.isDirectory() ? "/" : ""));
            rawNames.add(fullName);
            rawDirs.add(node.isDirectory());
        }
        if (namesToDelete.isEmpty()) return;

        final List<EditorTab> closedTabSnapshots = snapshotTabsForDeletion(rawNames, rawDirs);
        final ProgressManager pm = batch
                ? new ProgressManager(this, false)
                        .setOperation(R.string.deleting_classes)
                        .setText(getString(R.string.deleting_classes))
                        .setCancellable(true)
                        .setHideable(false)
                        .show()
                : null;
        if (pm != null) progressDialog = pm;

        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                if (pm != null) pm.control().checkpoint();
                RemovalSnapshot snapshot = classTree.removeClassesWithSnapshot(namesToDelete);
                final List<TreeNode> roots = classTree.buildFullTree();
                final List<TreeNode> modified = classTree.buildEditedFullTree();
                AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () -> {
                    for (int i = 0; i < rawNames.size(); i++) {
                        removeTabsForClass(rawNames.get(i), rawDirs.get(i));
                    }
                    if (uiCleanup != null) uiCleanup.run();
                    treeRoots.clear();
                    treeRoots.addAll(roots);
                    modifiedNodes.clear();
                    modifiedNodes.addAll(modified);
                    needsModifiedTreeRebuild = false;
                    needsExplorerRefresh = true;
                    isChanged = true;
                    refreshExplorerPage(0);
                    refreshExplorerPage(1);
                    if (tabsAdapter != null) tabsAdapter.notifyDataSetChanged();
                    if (snapshot.size() > 0) showDeleteUndoSnackbar(snapshot, closedTabSnapshots);
                });
            } catch (Exception e) {
                if (pm != null && (TransferCancelledException.isCancellation(e) || pm.isCancelling())) {
                    AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () ->
                            MpFeedback.show(DexEditorActivity.this, getString(R.string.cancelled), null));
                } else {
                    AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () -> showErrorDialog(e.toString()));
                }
            } finally {
                if (pm != null) {
                    pm.onFinished();
                    pm.dismiss();
                }
            }
        });
        if (pm != null) pm.bindFuture(future);
    }

    private List<EditorTab> snapshotTabsForDeletion(List<String> rawNames, List<Boolean> rawDirs) {
        List<EditorTab> snapshots = new ArrayList<>();
        for (EditorTab tab : tabs) {
            boolean matches = false;
            for (int i = 0; i < rawNames.size(); i++) {
                String name = rawNames.get(i);
                if (rawDirs.get(i) ? tab.className.startsWith(name + "/") : tab.className.equals(name)) {
                    matches = true;
                    break;
                }
            }
            if (matches) {
                EditorTab copy = new EditorTab(tab.className, tab.title, tab.subtitle, tab.content, tab.type);
                copy.originalContent = tab.originalContent;
                copy.isModified = tab.isModified;
                copy.isReadOnly = tab.isReadOnly;
                snapshots.add(copy);
            }
        }
        return snapshots;
    }

    private void showDeleteUndoSnackbar(RemovalSnapshot snapshot, List<EditorTab> closedTabs) {
        View anchor = viewPager != null ? viewPager : getWindow().getDecorView();
        // Feedback needs an action button: quick undo after class or package deletion.
        Snackbar.make(anchor, getString(R.string.deleted_count, snapshot.size()), Snackbar.LENGTH_LONG)
                .setAction(R.string.undo, v -> undoClassDeletion(snapshot, closedTabs))
                .show();
    }

    private void undoClassDeletion(RemovalSnapshot snapshot, List<EditorTab> closedTabs) {
        if (classTree == null) return;
        AppExecutors.io().execute(() -> {
            int restored = classTree.restoreRemovedClasses(snapshot);
            final List<TreeNode> roots = classTree.buildFullTree();
            final List<TreeNode> modified = classTree.buildEditedFullTree();
            AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () -> {
                treeRoots.clear();
                treeRoots.addAll(roots);
                modifiedNodes.clear();
                modifiedNodes.addAll(modified);
                needsModifiedTreeRebuild = false;
                needsExplorerRefresh = true;
                for (EditorTab saved : closedTabs) {
                    if (getTabForClassName(saved.className, saved.type) != null) continue;
                    EditorTab copy = new EditorTab(saved.className, saved.title, saved.subtitle,
                            saved.content, saved.type);
                    copy.originalContent = saved.originalContent;
                    copy.isModified = saved.isModified;
                    copy.isReadOnly = saved.isReadOnly;
                    tabs.add(copy);
                }
                if (tabAdapter != null) tabAdapter.notifyDataSetChanged();
                if (tabsAdapter != null) tabsAdapter.notifyDataSetChanged();
                refreshExplorerPage(0);
                refreshExplorerPage(1);
                MpFeedback.show(this, getString(R.string.undo_delete_restored, restored), null);
            });
        });
    }

    public void showAddClassDialog(TreeNode node) {
        String defaultPkg = "";
        if (node != null) {
            String full = node.getFullName();
            if (node.isDirectory()) {
                defaultPkg = full.replace('/', '.');
            } else if (node.getParent() != null && node.getParent().getFullName() != null) {
                defaultPkg = node.getParent().getFullName().replace('/', '.');
            } else {
                int lastSlash = full.lastIndexOf('/');
                if (lastSlash > 0) defaultPkg = full.substring(0, lastSlash).replace('/', '.');
            }
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();

        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density + 0.5f);
        layout.setPadding(pad, pad / 2, pad, 0);

        TextInputLayout pkgBox = MpFields.outlinedText(dialogContext,
                getString(R.string.dex_add_package_name), null, false);
        pkgBox.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        EditText etPkg = (TextInputEditText) pkgBox.getEditText();
        etPkg.setInputType(InputType.TYPE_CLASS_TEXT);
        etPkg.setText(defaultPkg);
        layout.addView(pkgBox);

        LinearLayout classRow = new LinearLayout(dialogContext);
        classRow.setOrientation(LinearLayout.HORIZONTAL);
        classRow.setGravity(Gravity.CENTER_VERTICAL);

        TextInputLayout classBox = MpFields.outlinedText(dialogContext,
                getString(R.string.dex_add_class_name), null, false);
        EditText etClass = (TextInputEditText) classBox.getEditText();
        etClass.setInputType(InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams boxLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        classBox.setLayoutParams(boxLp);
        classRow.addView(classBox);

        ImageView browseBtn = new ImageView(dialogContext);
        int btnPad = (int) (12 * getResources().getDisplayMetrics().density + 0.5f);
        browseBtn.setPadding(btnPad, btnPad, btnPad, btnPad);
        browseBtn.setImageResource(R.drawable.folder_24px);
        TypedValue outValue = new TypedValue();
        dialogContext.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, outValue, true);
        browseBtn.setBackgroundResource(outValue.resourceId);
        browseBtn.setContentDescription(getString(R.string.dex_browse_smali));

        AlertDialog[] addDialogHolder = new AlertDialog[1];
        browseBtn.setOnClickListener(v -> {
            FilePickerDialog.Properties props = new FilePickerDialog.Properties();
            props.selection_type = FilePickerDialog.FILE_AND_DIR_SELECT;
            props.selection_mode = FilePickerDialog.MULTI_MODE;
            props.extensions = new String[]{".smali", ".zip", ".apk", ".jar"};
            props.preferenceKey = "dex_add_browse";
            FilePickerDialog picker = new FilePickerDialog(DexEditorActivity.this, props);
            picker.setTitle(getString(R.string.dex_select_smali_title));
            picker.setDialogSelectionListener(files -> {
                if (files == null || files.length == 0) return;
                if (addDialogHolder[0] != null && addDialogHolder[0].isShowing()) {
                    addDialogHolder[0].dismiss();
                }
                String currentPkg = etPkg.getText() != null ? etPkg.getText().toString().trim() : "";
                importSmaliFiles(files, currentPkg);
            });
            picker.show();
        });
        classRow.addView(browseBtn);

        layout.addView(classRow);

        addDialogHolder[0] = DialogUtil.showHorizontal(builder
                .setTitle(R.string.add)
                .setView(layout)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    String pkg = etPkg.getText() != null ? etPkg.getText().toString().trim() : "";
                    String cls = etClass.getText() != null ? etClass.getText().toString().trim() : "";
                    if (cls.isEmpty()) {
                        MpFeedback.show(this, getString(R.string.dex_class_name_empty), null);
                        return;
                    }
                    if (cls.endsWith(".smali")) cls = cls.substring(0, cls.length() - 6);
                    String fullPath = pkg.isEmpty() ? cls : pkg.replace('.', '/') + "/" + cls;
                    createAndSaveNewClass(fullPath, cls);
                }));
    }

    private void createAndSaveNewClass(String fullPath, String simpleName) {
        createAndSaveNewClass(fullPath, simpleName, null);
    }

    private void createAndSaveNewClass(String fullPath, String simpleName, String customSmali) {
        String smali;
        if (customSmali != null && !customSmali.trim().isEmpty()) {
            smali = customSmali;
        } else {
            smali = ".class public L" + fullPath + ";\n"
                    + ".super Ljava/lang/Object;\n"
                    + ".source \"" + simpleName + ".java\"\n\n"
                    + "# direct methods\n"
                    + ".method public constructor <init>()V\n"
                    + "    .registers 1\n\n"
                    + "    invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n"
                    + "    return-void\n"
                    + ".end method\n";
        }
        final ProgressManager pm = new ProgressManager(this, true)
                .setOperation(R.string.dex_adding_class)
                .setText(getString(R.string.dex_adding_class))
                .setCancellable(true)
                .setHideable(false)
                .show();
        progressDialog = pm;
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                pm.control().checkpoint();
                int targetVer = dexVersion > 0 ? dexVersion : (classTree != null ? classTree.getOpenedDexVersion() : 35);
                if (targetVer <= 0) targetVer = 35;
                ClassDef def = Smali.assemble(smali, SharedSmaliUtils.ASSEMBLE_OPTIONS, targetVer);
                pm.control().checkpoint();
                classTree.saveClassDef(def);
                pm.control().checkpoint();
                String actualClass = fullPath;
                String type = def.getType();
                if (type != null && type.startsWith("L") && type.endsWith(";")) {
                    actualClass = type.substring(1, type.length() - 1);
                }
                final String classToOpen = actualClass;
                final List<TreeNode> roots = classTree.buildFullTree();
                pm.control().checkpoint();
                final List<TreeNode> modified = classTree.buildEditedFullTree();
                AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () -> {
                    treeRoots.clear();
                    treeRoots.addAll(roots);
                    modifiedNodes.clear();
                    modifiedNodes.addAll(modified);
                    needsModifiedTreeRebuild = false;
                    needsExplorerRefresh = true;
                    isChanged = true;
                    refreshExplorerPage(0);
                    refreshExplorerPage(1);
                    tabsAdapter.notifyDataSetChanged();
                    openClass(classToOpen);
                });
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () ->
                            MpFeedback.show(DexEditorActivity.this, getString(R.string.cancelled), null));
                } else {
                    AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () ->
                            showErrorDialog(e.getMessage() != null ? e.getMessage() : e.toString()));
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    /** Shows MT-Manager-style rename dialog for a single class or package node. */
    public void showRenameDialog(TreeNode node) {
        if (node == null || classTree == null || classTree.getClassMap() == null) return;
        final String oldSlash = node.getFullName();
        final boolean isPackage = node.isDirectory();
        final float density = getResources().getDisplayMetrics().density;
        int pad = (int) (16 * density + 0.5f);

        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();

        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(pad, pad / 2, pad, 0);

        TextInputLayout nameBox = MpFields.outlinedText(dialogContext, null, null, false);
        nameBox.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        EditText etName = (TextInputEditText) nameBox.getEditText();
        etName.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        etName.setSingleLine(true);
        etName.setText(oldSlash);
        etName.setSelection(etName.getText().length());
        etName.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                nameBox.setError(null);
            }
        });
        layout.addView(nameBox);

        LinearLayout optRow = new LinearLayout(dialogContext);
        optRow.setOrientation(LinearLayout.HORIZONTAL);
        optRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = (int) (6 * density + 0.5f);
        optRow.setLayoutParams(rowLp);

        MaterialCheckBox cbModifyStrings = MpFields.checkBox(dialogContext,
                getString(R.string.dex_rename_modify_strings), true, null);
        LinearLayout.LayoutParams cbLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        cbModifyStrings.setLayoutParams(cbLp);
        optRow.addView(cbModifyStrings);

        TextView helpBtn = new TextView(dialogContext);
        helpBtn.setText("?");
        helpBtn.setTypeface(null, Typeface.BOLD);
        AppFont.applyTo(helpBtn);
        helpBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        helpBtn.setTextColor(onSurfaceColor());
        helpBtn.setGravity(Gravity.CENTER);
        int helpSize = (int) (48 * density + 0.5f);
        LinearLayout.LayoutParams helpLp = new LinearLayout.LayoutParams(helpSize, helpSize);
        helpLp.setMarginStart((int) (4 * density + 0.5f));
        helpBtn.setLayoutParams(helpLp);
        TypedValue outValue = new TypedValue();
        if (dialogContext.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, outValue, true)) {
            helpBtn.setBackgroundResource(outValue.resourceId);
        }
        helpBtn.setContentDescription(getString(R.string.dex_rename_modify_strings));
        helpBtn.setOnClickListener(v -> DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.dex_rename_modify_strings)
                .setMessage(R.string.dex_rename_modify_strings_help)
                .setPositiveButton(android.R.string.ok, null)));
        optRow.addView(helpBtn);
        layout.addView(optRow);

        AlertDialog dialog = builder
                .setTitle(R.string.rename)
                .setView(layout)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, null)
                .create();
        try {
            if (dialog.getWindow() != null) {
                dialog.getWindow().setSoftInputMode(
                        WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            }
        } catch (Exception ignored) {
        }
        dialog.setOnShowListener(d -> {
            etName.requestFocus();
            try {
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(etName, InputMethodManager.SHOW_IMPLICIT);
            } catch (Exception ignored) {
            }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String raw = etName.getText() != null ? etName.getText().toString() : "";
                Set<String> allClasses = classTree.snapshotClassMap().keySet();
                DexClassRenamer.ValidationResult vr = DexClassRenamer.validate(oldSlash, raw, isPackage, allClasses);
                if (vr.error() != DexClassRenamer.ValidationError.NONE) {
                    String msg = switch (vr.error()) {
                        case EMPTY -> getString(R.string.dex_rename_empty_name);
                        case INVALID_NAME -> getString(R.string.dex_rename_invalid_name);
                        case SAME_NAME -> getString(R.string.dex_rename_same_name);
                        case NO_CLASSES_IN_PACKAGE -> getString(R.string.dex_rename_no_classes);
                        case TARGET_EXISTS -> getString(R.string.dex_rename_exists, vr.conflictClass());
                        default -> getString(R.string.dex_rename_invalid_name);
                    };
                    nameBox.setError(msg);
                    return;
                }
                dialog.dismiss();
                executeRename(oldSlash, vr.normalizedTarget(), isPackage, cbModifyStrings.isChecked());
            });
        });
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
    }

    private void executeRename(String oldSlash, String newSlash, boolean isPackage, boolean modifyCommonStrings) {
        if (classTree == null) return;

        final Set<String> openSmaliTabClasses = new HashSet<>();
        final Map<String, String> openTabsContent = new HashMap<>();
        for (int i = 0; i < tabs.size(); i++) {
            EditorTab tab = tabs.get(i);
            if (tab.type == 0) {
                openSmaliTabClasses.add(tab.className);
                UnifiedEditorFragment ef = getFragmentAtIndex(i);
                String liveText = (ef != null && ef.getEditor() != null) ? ef.getEditor().getText().toString() : "";
                if (!liveText.isEmpty()) {
                    openTabsContent.put(tab.className, liveText);
                } else if (tab.content != null && !tab.content.isEmpty()) {
                    openTabsContent.put(tab.className, tab.content);
                }
            }
        }
        final Set<String> expandedPaths = new HashSet<>();
        collectExpandedPaths(treeRoots, expandedPaths);

        final AtomicBoolean cancelled = new AtomicBoolean(false);
        final java.util.concurrent.atomic.AtomicReference<ExecutorService> poolRef =
                new java.util.concurrent.atomic.AtomicReference<>();
        final ProgressManager pd = new ProgressManager(this, false)
                .setOperation(R.string.rename)
                .setText(getString(R.string.dex_rename_processing))
                .setCancellable(true)
                .setHideable(false);
        pd.onCancel(() -> {
            cancelled.set(true);
            ExecutorService p = poolRef.get();
            if (p != null) p.shutdownNow();
        });
        pd.show();
        progressDialog = pd;

        Runnable renameTask = () -> {
            try {
                Map<String, ClassDef> snapshot = classTree.snapshotClassMap();
                Map<String, String> pendingMap = classTree.getPendingSmaliMap();

                LinkedHashMap<String, String> renameMap = DexClassRenamer.buildRenameMap(
                        oldSlash, newSlash, isPackage, snapshot.keySet());
                if (renameMap.isEmpty()) return;
                DexClassRenamer.RenameContext ctx = DexClassRenamer.prepare(renameMap, modifyCommonStrings);

                Map<DexBackedDexFile, Boolean> dexRelevantCache = new HashMap<>();
                List<Map.Entry<String, ClassDef>> candidates = new ArrayList<>();
                for (Map.Entry<String, ClassDef> entry : snapshot.entrySet()) {
                    if (cancelled.get()) break;
                    String cls = entry.getKey();
                    if (renameMap.containsKey(cls)
                            || openTabsContent.containsKey(cls)
                            || pendingMap.containsKey(cls)) {
                        candidates.add(entry);
                        continue;
                    }
                    ClassDef def = entry.getValue();
                    if (def instanceof DexBackedClassDef backedDef) {
                        Boolean dexHit = dexRelevantCache.get(backedDef.dexFile);
                        if (dexHit == null) {
                            dexHit = DexClassRenamer.dexMayReference(backedDef.dexFile, ctx);
                            dexRelevantCache.put(backedDef.dexFile, dexHit);
                        }
                        if (!dexHit) {
                            continue;
                        }
                    }
                    if (DexClassRenamer.classMayReference(def, ctx)) {
                        candidates.add(entry);
                    }
                }

                if (cancelled.get()) return;

                int resolvedVer = dexVersion > 0 ? dexVersion : classTree.getOpenedDexVersion();
                final int targetVer = resolvedVer > 0 ? resolvedVer : 35;

                final int total = candidates.size();
                final AtomicInteger processed = new AtomicInteger(0);
                final AtomicInteger totalReplaced = new AtomicInteger(0);
                final AtomicInteger affectedClasses = new AtomicInteger(0);
                final Map<String, ClassDef> assembledDefs = new ConcurrentHashMap<>();
                final Map<String, String> rawPendingSmali = new ConcurrentHashMap<>();
                final Map<String, String> updatedTabsSmali = new ConcurrentHashMap<>();
                final List<String> targetErrors = Collections.synchronizedList(new ArrayList<>());
                final List<String> failedRefClasses = Collections.synchronizedList(new ArrayList<>());

                int numThreads = total > 16
                        ? Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors() - 1))
                        : 1;
                ExecutorService pool = numThreads > 1 ? AppExecutors.fixedWorkerPool(numThreads) : null;
                poolRef.set(pool);
                try {
                    if (pool == null) {
                        for (Map.Entry<String, ClassDef> entry : candidates) {
                            if (cancelled.get()) break;
                            processRenameCandidate(entry.getKey(), entry.getValue(), renameMap, ctx,
                                    openSmaliTabClasses, openTabsContent, targetVer, assembledDefs, rawPendingSmali,
                                    updatedTabsSmali, targetErrors, failedRefClasses,
                                    totalReplaced, affectedClasses);
                            int p = processed.incrementAndGet();
                            if (p % 10 == 0 || p == total) {
                                pd.setProgress(p, total);
                            }
                        }
                    } else {
                        List<Future<?>> futures = new ArrayList<>(numThreads);
                        int chunk = Math.max(1, (total + numThreads - 1) / numThreads);
                        for (int start = 0; start < total; start += chunk) {
                            final int from = start;
                            final int to = Math.min(start + chunk, total);
                            futures.add(pool.submit(() -> {
                                for (int idx = from; idx < to; idx++) {
                                    if (cancelled.get()) return;
                                    Map.Entry<String, ClassDef> entry = candidates.get(idx);
                                    processRenameCandidate(entry.getKey(), entry.getValue(), renameMap, ctx,
                                            openSmaliTabClasses, openTabsContent, targetVer, assembledDefs, rawPendingSmali,
                                            updatedTabsSmali, targetErrors, failedRefClasses,
                                            totalReplaced, affectedClasses);
                                    int p = processed.incrementAndGet();
                                    if (p % 10 == 0 || p == total) {
                                        pd.setProgress(p, total);
                                    }
                                }
                            }));
                        }
                        for (Future<?> f : futures) {
                            if (cancelled.get()) break;
                            try {
                                f.get();
                            } catch (InterruptedException | java.util.concurrent.CancellationException ignored) {
                                if (!cancelled.get()) throw ignored;
                            }
                        }
                    }
                } finally {
                    poolRef.set(null);
                    if (pool != null) pool.shutdownNow();
                }

                if (cancelled.get()) return;

                if (!targetErrors.isEmpty()) {
                    String errText = String.join("\n", targetErrors);
                    AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () ->
                            showErrorDialog(getString(R.string.dex_rename_target_failed, errText)));
                    return;
                }

                classTree.applyClassRenames(renameMap, assembledDefs, rawPendingSmali);
                final List<TreeNode> roots = classTree.buildFullTree();
                final List<TreeNode> modified = classTree.buildEditedFullTree();

                Set<String> mappedExpanded = remapExpandedPaths(expandedPaths, oldSlash, newSlash, isPackage);
                addAncestorPaths(mappedExpanded, newSlash);
                if (isPackage) mappedExpanded.add(newSlash);
                restoreExpandedPaths(roots, mappedExpanded);

                final int finalReplaced = totalReplaced.get();
                final int finalAffected = affectedClasses.get();

                AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () -> {
                    treeRoots.clear();
                    treeRoots.addAll(roots);
                    modifiedNodes.clear();
                    modifiedNodes.addAll(modified);

                    for (int i = 0; i < historyNodes.size(); i++) {
                        TreeNode hn = historyNodes.get(i);
                        String mapped = renameMap.get(hn.getFullName());
                        if (mapped != null) {
                            historyNodes.set(i, new TreeNode(
                                    SmaliHelper.extractSimpleName(mapped), mapped, 0, false));
                        }
                    }

                    // Pass 1: update open Smali tabs in place before shifting indices.
                    for (int i = 0; i < tabs.size(); i++) {
                        EditorTab tab = tabs.get(i);
                        if (tab.type != 0) continue;
                        String oldTabCls = tab.className;
                        String newCls = renameMap.get(oldTabCls);
                        String updatedSmali = updatedTabsSmali.get(oldTabCls);
                        if (newCls != null) {
                            String newTitle = SmaliHelper.extractSimpleName(newCls);
                            tab.className = newCls;
                            tab.title = newTitle;
                            tab.subtitle = null;
                            UnifiedEditorFragment ef = getFragmentAtIndex(i);
                            if (ef != null) {
                                ef.updateClassInfo(newCls, newTitle);
                                if (updatedSmali != null) {
                                    ef.replaceTextUndoable(updatedSmali);
                                }
                            } else if (updatedSmali != null) {
                                tab.content = updatedSmali;
                            }
                            if (updatedSmali != null) {
                                tab.content = updatedSmali;
                                tab.originalContent = updatedSmali;
                                // Live smali tabs project dirty state from the business session.
                                tab.isModified = ef != null && ef.isBusinessDirty();
                            }
                        } else if (updatedSmali != null) {
                            UnifiedEditorFragment ef = getFragmentAtIndex(i);
                            if (ef != null) {
                                ef.replaceTextUndoable(updatedSmali);
                            }
                            tab.content = updatedSmali;
                            tab.originalContent = updatedSmali;
                            // Live smali tabs project dirty state from the business session.
                            tab.isModified = ef != null && ef.isBusinessDirty();
                        }
                    }

                    // Pass 2: remove stale Java/Graph tabs for renamed classes while preserving selection.
                    boolean removedCurrentTab = false;
                    boolean shiftedCurrentTab = false;
                    for (int i = tabs.size() - 1; i >= 0; i--) {
                        EditorTab tab = tabs.get(i);
                        if (tab.type != 0 && renameMap.containsKey(tab.className)) {
                            tabs.remove(i);
                            if (i == currentTabIndex) {
                                removedCurrentTab = true;
                            } else if (i < currentTabIndex) {
                                currentTabIndex--;
                                shiftedCurrentTab = true;
                            }
                        }
                    }
                    tabAdapter.notifyDataSetChanged();
                    tabsAdapter.notifyDataSetChanged();
                    if (removedCurrentTab || shiftedCurrentTab) {
                        if (tabs.isEmpty()) {
                            currentTabIndex = -1;
                            hideEditor();
                        } else {
                            currentTabIndex = Math.max(0, Math.min(currentTabIndex, tabs.size() - 1));
                            viewPager.setCurrentItem(currentTabIndex, false);
                        }
                    }
                    updateToolbar();

                    needsModifiedTreeRebuild = false;
                    needsExplorerRefresh = true;
                    isChanged = true;
                    refreshExplorerPage(0);
                    refreshExplorerPage(1);

                    Notify_MT.Notify(DexEditorActivity.this,
                            getString(R.string.info),
                            getString(R.string.dex_rename_result_fmt, finalReplaced, finalAffected),
                            getString(R.string.close));

                    if (!failedRefClasses.isEmpty() && !isFinishing() && !isDestroyed()) {
                        StringBuilder errSb = new StringBuilder();
                        int limit = Math.min(failedRefClasses.size(), 20);
                        for (int i = 0; i < limit; i++) {
                            if (i > 0) errSb.append("\n");
                            errSb.append(failedRefClasses.get(i));
                        }
                        if (failedRefClasses.size() > 20) {
                            errSb.append("\n... and ").append(failedRefClasses.size() - 20).append(" more.");
                        }
                        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(DexEditorActivity.this)
                                .setTitle(R.string.replacement_errors)
                                .setMessage(errSb.toString())
                                .setPositiveButton(android.R.string.ok, null));
                        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
                        AppFont.applyTo(dialog.findViewById(android.R.id.message));
                        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
                    }
                });
            } catch (Exception e) {
                if (cancelled.get() || Thread.currentThread().isInterrupted()) return;
                AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () ->
                        showErrorDialog(e.getMessage() != null ? e.getMessage() : e.toString()));
            } finally {
                pd.onFinished();
                pd.dismiss();
            }
        };
        Future<?> future = AppExecutors.io().submit(renameTask);
        pd.bindFuture(future);
    }

    private void processRenameCandidate(String cls,
                                        ClassDef def,
                                        Map<String, String> renameMap,
                                        DexClassRenamer.RenameContext ctx,
                                        Set<String> openSmaliTabClasses,
                                        Map<String, String> openTabsContent,
                                        int targetVer,
                                        Map<String, ClassDef> assembledDefs,
                                        Map<String, String> rawPendingSmali,
                                        Map<String, String> updatedTabsSmali,
                                        List<String> targetErrors,
                                        List<String> failedRefClasses,
                                        AtomicInteger totalReplaced,
                                        AtomicInteger affectedClasses) {
        boolean isRenamedTarget = renameMap.containsKey(cls);
        try {
            String smali = openTabsContent.containsKey(cls)
                    ? openTabsContent.get(cls)
                    : classTree.getSmaliByType(def);
            DexClassRenamer.RewriteResult rr = DexClassRenamer.rewriteSmali(smali, ctx);
            if (!isRenamedTarget && rr.replacements() == 0) {
                return;
            }
            String targetName = isRenamedTarget ? renameMap.get(cls) : cls;
            try {
                ClassDef newDef = Smali.assemble(rr.text(), SharedSmaliUtils.ASSEMBLE_OPTIONS, targetVer);
                String expectedType = "L" + targetName + ";";
                if (!expectedType.equals(newDef.getType())) {
                    String mismatchMsg = "assembled type mismatch (" + newDef.getType() + ")";
                    if (isRenamedTarget) {
                        targetErrors.add(cls + ": " + mismatchMsg);
                        return;
                    }
                    rawPendingSmali.put(cls, rr.text());
                    failedRefClasses.add(cls + " (Saved as raw): " + mismatchMsg);
                } else {
                    assembledDefs.put(targetName, newDef);
                }
            } catch (Exception asmEx) {
                String msg = asmEx.getMessage() != null ? asmEx.getMessage() : asmEx.toString();
                if (isRenamedTarget) {
                    targetErrors.add(cls + ": " + msg);
                    return;
                }
                rawPendingSmali.put(cls, rr.text());
                failedRefClasses.add(cls + " (Saved as raw): " + msg);
            }
            totalReplaced.addAndGet(rr.replacements());
            affectedClasses.incrementAndGet();
            if (openSmaliTabClasses.contains(cls)) {
                updatedTabsSmali.put(cls, rr.text());
            }
        } catch (Exception e) {
            String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            if (isRenamedTarget) {
                targetErrors.add(cls + ": " + msg);
            } else {
                failedRefClasses.add(cls + ": " + msg);
            }
        }
    }

    private static void collectExpandedPaths(List<TreeNode> nodes, Set<String> out) {
        if (nodes == null) return;
        for (TreeNode n : nodes) {
            if (n.isDirectory() && n.isExpanded()) {
                out.add(n.getFullName());
            }
            if (!n.getChildren().isEmpty()) {
                collectExpandedPaths(n.getChildren(), out);
            }
        }
    }

    private static Set<String> remapExpandedPaths(Set<String> expanded,
                                                    String oldSlash,
                                                    String newSlash,
                                                    boolean isPackage) {
        Set<String> out = new HashSet<>();
        if (!isPackage) {
            out.addAll(expanded);
            return out;
        }
        String prefix = oldSlash + "/";
        for (String p : expanded) {
            if (p.equals(oldSlash)) {
                out.add(newSlash);
            } else if (p.startsWith(prefix)) {
                out.add(newSlash + p.substring(oldSlash.length()));
            } else {
                out.add(p);
            }
        }
        return out;
    }

    private static void addAncestorPaths(Set<String> out, String slashPath) {
        int idx = 0;
        while ((idx = slashPath.indexOf('/', idx)) != -1) {
            out.add(slashPath.substring(0, idx));
            idx++;
        }
    }

    private static void restoreExpandedPaths(List<TreeNode> nodes, Set<String> expanded) {
        if (nodes == null || expanded.isEmpty()) return;
        for (TreeNode n : nodes) {
            if (n.isDirectory() && expanded.contains(n.getFullName())) {
                n.setExpanded(true);
            }
            if (!n.getChildren().isEmpty()) {
                restoreExpandedPaths(n.getChildren(), expanded);
            }
        }
    }

    private static class ImportItem {
        final File file;
        final String relativePath; // e.g. "myfolder/sub/Hello" (without .smali)

        ImportItem(File file, String relativePath) {
            this.file = file;
            this.relativePath = relativePath;
        }
    }

    private void collectImportFiles(File f, String basePrefix, List<ImportItem> out) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                String nextPrefix = (basePrefix == null || basePrefix.isEmpty()) ? f.getName() : basePrefix + "/" + f.getName();
                for (File child : children) {
                    collectImportFiles(child, nextPrefix, out);
                }
            }
        } else if (f.isFile()) {
            String lower = f.getName().toLowerCase(Locale.ROOT);
            if (lower.endsWith(".smali")) {
                String simpleName = f.getName().substring(0, f.getName().length() - 6);
                String rel = (basePrefix == null || basePrefix.isEmpty()) ? simpleName : basePrefix + "/" + simpleName;
                out.add(new ImportItem(f, rel));
            } else if (lower.endsWith(".zip") || lower.endsWith(".apk") || lower.endsWith(".jar")) {
                try (ZipFile zf = new ZipFile(f)) {
                    Enumeration<? extends ZipEntry> en = zf.entries();
                    File tempDexDir = new File(getCacheDir(), "dex_import_" + System.currentTimeMillis());
                    tempDexDir.mkdirs();
                    while (en.hasMoreElements()) {
                        ZipEntry ze = en.nextElement();
                        String entryName = ze.getName();
                        if (!ze.isDirectory() && entryName.toLowerCase(Locale.ROOT).endsWith(".smali")) {
                            File target = new File(tempDexDir, entryName);
                            File parent = target.getParentFile();
                            if (parent != null && !parent.exists()) parent.mkdirs();
                            try (InputStream is = zf.getInputStream(ze);
                                 FileOutputStream fos = new FileOutputStream(target)) {
                                byte[] buf = new byte[8192];
                                int n;
                                while ((n = is.read(buf)) != -1) {
                                    fos.write(buf, 0, n);
                                }
                            }
                            String smaliPath = entryName.substring(0, entryName.length() - 6);
                            out.add(new ImportItem(target, smaliPath));
                        }
                    }
                } catch (Exception ignored) {
                }
            }
        }
    }

    /** Reads a small text file, returning null on any failure like the old FileUtil.readFile. */
    private static String readTextQuiet(File file) {
        try {
            return new String(java.nio.file.Files.readAllBytes(file.toPath()),
                    java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    private void importSmaliFiles(String[] filePaths, String targetPkg) {
        final ProgressManager pm = new ProgressManager(this, false)
                .setOperation(R.string.importing)
                .setText(getString(R.string.importing))
                .setCancellable(true)
                .setHideable(false)
                .show();
        progressDialog = pm;
        Future<?> future = AppExecutors.io().submit(() -> {
            int imported = 0;
            String firstImportedClass = null;
            try {
                int targetVer = dexVersion > 0 ? dexVersion : (classTree != null ? classTree.getOpenedDexVersion() : 35);
                if (targetVer <= 0) targetVer = 35;
                List<ImportItem> filesToProcess = new ArrayList<>();
                for (String path : filePaths) {
                    if (pm.isCancelling()) break;
                    collectImportFiles(new File(path), "", filesToProcess);
                }
                int total = filesToProcess.size();
                pm.setProgress(0, Math.max(1, total));
                for (int idx = 0; idx < total; idx++) {
                    if (pm.isCancelling()) break;
                    ImportItem item = filesToProcess.get(idx);
                    File f = item.file;
                    pm.setFile(f.getName());
                    String relPath = item.relativePath;
                    String code = readTextQuiet(f);
                    if (code == null || code.trim().isEmpty()) {
                        pm.setProgress(idx + 1, Math.max(1, total));
                        continue;
                    }

                    String cleanPkg = targetPkg == null ? "" : targetPkg.trim();
                    while (cleanPkg.startsWith("/")) cleanPkg = cleanPkg.substring(1).trim();
                    while (cleanPkg.endsWith("/")) cleanPkg = cleanPkg.substring(0, cleanPkg.length() - 1).trim();

                    String desiredPath;
                    if (!cleanPkg.isEmpty()) {
                        desiredPath = cleanPkg.replace('.', '/') + "/" + relPath;
                    } else {
                        desiredPath = relPath;
                    }

                    // Check existing .class definition
                    Matcher m = Pattern.compile("(?m)^\\.class\\s+(.*?)(L[^;\\s]+;)").matcher(code);
                    if (m.find()) {
                        String originalType = m.group(2); // e.g. "La0;"
                        if (!cleanPkg.isEmpty()) {
                            String newType = "L" + desiredPath + ";";
                            code = code.replace(originalType, newType);
                        }
                    } else {
                        code = ".class public L" + desiredPath + ";\n.super Ljava/lang/Object;\n\n" + code;
                    }

                    ClassDef def = Smali.assemble(code, SharedSmaliUtils.ASSEMBLE_OPTIONS, targetVer);
                    classTree.saveClassDef(def);

                    String finalClassName = desiredPath;
                    String type = def.getType();
                    if (type != null && type.startsWith("L") && type.endsWith(";")) {
                        finalClassName = type.substring(1, type.length() - 1);
                    }
                    classTree.getPendingSmaliMap().put(finalClassName, code);

                    if (firstImportedClass == null) {
                        firstImportedClass = finalClassName;
                    }
                    imported++;
                    pm.setProgress(idx + 1, Math.max(1, total));
                }
                final boolean cancelled = pm.isCancelling();
                final int totalImported = imported;
                final String classToOpen = firstImportedClass;
                if (cancelled && totalImported == 0) {
                    AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () ->
                            MpFeedback.show(DexEditorActivity.this, getString(R.string.cancelled), null));
                    return;
                }
                final List<TreeNode> roots = classTree.buildFullTree();
                final List<TreeNode> modified = classTree.buildEditedFullTree();
                AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () -> {
                    treeRoots.clear();
                    treeRoots.addAll(roots);
                    modifiedNodes.clear();
                    modifiedNodes.addAll(modified);
                    needsModifiedTreeRebuild = false;
                    needsExplorerRefresh = true;
                    isChanged = true;
                    refreshExplorerPage(0);
                    refreshExplorerPage(1);
                    tabsAdapter.notifyDataSetChanged();
                    MpFeedback.show(DexEditorActivity.this,
                            cancelled ? getString(R.string.cancelled) : "Imported " + totalImported + " class(es)",
                            null);
                    if (!cancelled && classToOpen != null) {
                        openClass(classToOpen);
                    }
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(DexEditorActivity.this, () ->
                        showErrorDialog(e.getMessage() != null ? e.getMessage() : e.toString()));
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private class TabAdapter extends FragmentStateAdapter {
        public TabAdapter(@NonNull BaseActivity activity) {
            super(activity);
        }

        @NonNull
        @Override
        public Fragment createFragment(int position) {
            EditorTab tab = tabs.get(position);
            if (tab.type == 2) {
                return GraphFragment.newInstance(tab.className, tab.title, tab.subtitle, tab.content);
            }
            return UnifiedEditorFragment.newInstance(tab.className, tab.title, tab.content, tab.type);
        }

        @Override
        public int getItemCount() {
            return tabs.size();
        }

        @Override
        public long getItemId(int position) {
            return tabs.get(position).id;
        }

        @Override
        public boolean containsItem(long itemId) {
            for (EditorTab tab : tabs) {
                if (tab.id == itemId) return true;
            }
            return false;
        }
    }

    private void updateDrawerHomeState() {
        if (drawerDexHome == null || drawerDexHomeTitle == null || drawerDexHomeIcon == null) return;
        boolean isHomeSelected = viewPager == null || viewPager.getVisibility() != View.VISIBLE;
        int onSurface = onSurfaceColor();
        int selectedColor = themeColor(com.google.android.material.R.attr.colorPrimary, onSurface);
        int surface = surfaceColor();
        int selectedBg = themeColor(com.google.android.material.R.attr.colorSecondaryContainer, 0xFFD6E3F0);

        drawerDexHomeTitle.setTextColor(isHomeSelected ? selectedColor : onSurface);
        drawerDexHomeIcon.setImageTintList(ColorStateList.valueOf(isHomeSelected ? selectedColor : onSurface));
        drawerDexHome.setBackgroundColor(isHomeSelected ? selectedBg : surface);

        if (drawerArscSwitch != null && drawerArscSwitchTitle != null && drawerArscSwitchIcon != null) {
            drawerArscSwitchTitle.setTextColor(onSurface);
            drawerArscSwitchIcon.setImageTintList(ColorStateList.valueOf(onSurface));
            drawerArscSwitch.setBackgroundColor(surface);
        }
    }

    public class TabsAdapter extends RecyclerView.Adapter<TabsAdapter.ViewHolder> {
        private int swipedPosition = -1;

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.tab_item, parent, false);
            return new ViewHolder(view);
        }

        @SuppressLint("SetTextI18n")
        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, @SuppressLint("RecyclerView") int position) {
            int selectedColor = themeColor(com.google.android.material.R.attr.colorPrimary, onSurfaceColor());
            float swipeWidth = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 120, getResources().getDisplayMetrics());

            // Reset sticky state
            holder.mainView.animate().cancel();
            holder.mainView.setTranslationX(position == swipedPosition ? swipeWidth : 0);

            EditorTab tab = tabs.get(position);
            boolean isSelected = (viewPager.getVisibility() == View.VISIBLE && position == currentTabIndex);
            holder.title.setText((tab.isModified ? "*" : "") + tab.title);
            int onSurface = onSurfaceColor();
            holder.title.setTextColor(isSelected ? selectedColor : onSurface);

            holder.path.setVisibility(View.VISIBLE);
            holder.path.setText(tab.className);
            if (tab.type == 1) {
                holder.icon.setImageResource(R.drawable.ic_java_mt);
            } else if (tab.type == 2) {
                holder.icon.setImageResource(R.drawable.ic_flow_diagram);
            } else {
                holder.icon.setImageResource(R.drawable.ic_edit_mt);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                holder.icon.setImageTintList(ColorStateList.valueOf(isSelected ? selectedColor : onSurface));
            } else {
                holder.icon.setColorFilter(new LightingColorFilter(onSurface, isSelected ? selectedColor : onSurface));
            }

            holder.mainView.setOnClickListener(v -> {
                int currentPos = holder.getBindingAdapterPosition();
                if (currentPos == RecyclerView.NO_POSITION) return;

                if (v.getTranslationX() != 0) {
                    v.animate().translationX(0).setDuration(150).start();
                    swipedPosition = -1;
                    return;
                }

                searchOrigins.clear();
                showEditor(currentPos);
                drawerLayout.closeDrawer(GravityCompat.START);
            });

            holder.mainView.setOnTouchListener(new View.OnTouchListener() {
                private final int touchSlop = ViewConfiguration.get(getApplicationContext()).getScaledTouchSlop();
                private float startX;
                private float initialX;
                private boolean isDragging = false;

                @SuppressLint("ClickableViewAccessibility")
                @Override
                public boolean onTouch(View v, MotionEvent event) {
                    switch (event.getAction()) {
                        case MotionEvent.ACTION_DOWN:
                            initialX = event.getRawX();
                            startX = v.getTranslationX();
                            isDragging = false;
                            break;
                        case MotionEvent.ACTION_MOVE:
                            float diff = event.getRawX() - initialX;
                            if (Math.abs(diff) > touchSlop || isDragging) {
                                isDragging = true;
                                v.setTranslationX(Math.max(0, Math.min(startX + diff, swipeWidth)));
                                v.getParent().requestDisallowInterceptTouchEvent(true);
                                return true;
                            }
                            break;
                        case MotionEvent.ACTION_UP:
                        case MotionEvent.ACTION_CANCEL:
                            if (isDragging) {
                                float target = v.getTranslationX() > swipeWidth / 3 ? swipeWidth : 0;
                                v.animate().translationX(target).setDuration(150).start();
                                int oldSwiped = swipedPosition;
                                swipedPosition = target > 0 ? holder.getBindingAdapterPosition() : -1;
                                if (oldSwiped != -1 && oldSwiped != swipedPosition) {
                                    notifyItemChanged(oldSwiped);
                                }
                                return true;
                            }
                            break;
                    }
                    return false;
                }
            });

            holder.menuView.setVisibility(View.VISIBLE);
            holder.menuClose.setOnClickListener(v -> {
                int currentPos = holder.getBindingAdapterPosition();
                if (currentPos != RecyclerView.NO_POSITION) {
                    swipedPosition = -1;
                    holder.mainView.setTranslationX(0);
                    closeTab(currentPos);
                }
            });
            holder.menuLocate.setOnClickListener(v -> {
                int currentPos = holder.getBindingAdapterPosition();
                if (currentPos != RecyclerView.NO_POSITION) {
                    swipedPosition = -1;
                    holder.mainView.animate().translationX(0).setDuration(200).start();
                    locateClass(tabs.get(currentPos).className);
                    drawerLayout.closeDrawers();
                }
            });

            // A soft material container tone instead of a hard-coded light blue, which
            // vanished against a light surface and glared against a dark one.
            holder.mainView.setBackgroundColor(isSelected
                    ? themeColor(com.google.android.material.R.attr.colorSecondaryContainer, 0xFFD6E3F0)
                    : surfaceColor());
        }

        public void closeOtherTabs(int index) {
            for (int i = tabs.size() - 1; i >= 0; i--) {
                if (i != index) {
                    closeTab(i);
                }
            }
            updateDrawerMenuState();
        }

        public void closeAllTabs() {
            for (int i = tabs.size() - 1; i >= 0; i--) {
                closeTab(i);
            }
            updateDrawerMenuState();
        }

        public void closeUnmodifiedTabs() {
            for (int i = tabs.size() - 1; i >= 0; i--) {
                if (!tabs.get(i).isModified) {
                    closeTab(i);
                }
            }
            updateDrawerMenuState();
        }

        public void closeTabsAbove(int index) {
            for (int i = index - 1; i >= 0; i--) {
                closeTab(i);
            }
            updateDrawerMenuState();
        }

        public void closeTabsBelow(int index) {
            for (int i = tabs.size() - 1; i > index; i--) {
                closeTab(i);
            }
            updateDrawerMenuState();
        }

        @Override
        public int getItemCount() {
            return tabs.size();
        }

        public static class ViewHolder extends RecyclerView.ViewHolder {
            final TextView title;
            final TextView path;
            final ImageView icon;
            final View mainView;
            final View menuView;
            final ImageView menuClose;
            final ImageView menuLocate;

            public ViewHolder(View itemView) {
                super(itemView);
                title = itemView.findViewById(R.id.tab_title);
                path = itemView.findViewById(R.id.tab_path);
                icon = itemView.findViewById(R.id.tab_icon);
                mainView = itemView.findViewById(R.id.main_view);
                menuView = itemView.findViewById(R.id.menu_view);
                menuClose = itemView.findViewById(R.id.menu_close);
                menuLocate = itemView.findViewById(R.id.menu_locate);
            }
        }
    }

    private void resolveResourceIdsInCurrentSmali() {
        UnifiedEditorFragment frag = getCurrentFragment();
        if (frag == null || frag.getEditor() == null) return;
        String currentText = frag.getEditor().getText().toString();
        java.util.List<String> dexPaths = getIntent().getStringArrayListExtra("SelectedDexFiles");
        String explicitApk = getIntent().getStringExtra("apkPath");
        java.io.File candidate = io.github.abdurazaaqmohammed.re.dex.DexResourceIdResolver
                .findCandidateArscOrApk(dexPaths, explicitApk);
        if (candidate != null) {
            applyResourceResolutionFromFile(frag, candidate, currentText);
            return;
        }
        io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog.Properties props =
                new io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog.Properties();
        props.selection_type = io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog.FILE_SELECT;
        props.selection_mode = io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog.SINGLE_MODE;
        props.extensions = new String[]{"apk", "arsc", "zip"};
        io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog picker =
                new io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog(this, props);
        picker.setTitle(getString(R.string.dex_resolve_res_pick_apk));
        picker.setDialogSelectionListener(paths -> {
            if (paths != null && paths.length > 0) {
                applyResourceResolutionFromFile(frag, new java.io.File(paths[0]), currentText);
            }
        });
        picker.show();
    }

    private void applyResourceResolutionFromFile(UnifiedEditorFragment frag,
                                                 java.io.File apkOrArsc,
                                                 String originalSmali) {
        io.github.abdurazaaqmohammed.util.misc.AppExecutors.io().execute(() -> {
            try {
                // Extraction scans the whole snapshot; keep it off the UI thread.
                if (io.github.abdurazaaqmohammed.re.dex.DexResourceIdResolver
                        .extractUniqueResourceIds(originalSmali).isEmpty()) {
                    io.github.abdurazaaqmohammed.util.misc.AppExecutors.runOnUiIfAlive(this,
                            () -> MpFeedback.show(this, this.getString(R.string.dex_resolve_res_none_found), null));
                    return;
                }
                java.util.Map<Integer, String> resMap =
                        io.github.abdurazaaqmohammed.re.dex.DexResourceIdResolver
                                .loadResourceMapFromFile(apkOrArsc);
                io.github.abdurazaaqmohammed.re.dex.DexResourceIdResolver.AnnotationResult result =
                        io.github.abdurazaaqmohammed.re.dex.DexResourceIdResolver
                                .annotateSmaliResourceIdsWithReport(originalSmali, resMap);
                io.github.abdurazaaqmohammed.util.misc.AppExecutors.runOnUiIfAlive(this, () -> {
                    // The editor is editable while the table loads; never replace
                    // newer content with the snapshot that was sent to the worker.
                    if (frag != getCurrentFragment() || frag.getEditor() == null
                            || !frag.getEditor().getText().toString().equals(originalSmali)) {
                        MpFeedback.show(this, this.getString(R.string.dex_resolve_res_stale), null);
                        return;
                    }
                    if (result.resolvedIds == 0 || result.text.equals(originalSmali)) {
                        MpFeedback.show(this, this.getString(R.string.dex_resolve_res_none_found), null);
                        return;
                    }
                    io.github.rosemoe.sora.text.Content content = frag.getEditor().getText();
                    int lastLine = content.getLineCount() - 1;
                    int lastColumn = content.getColumnCount(lastLine);
                    content.beginBatchEdit();
                    try {
                        content.replace(0, 0, lastLine, lastColumn, result.text);
                    } finally {
                        content.endBatchEdit();
                    }
                    MpFeedback.show(this, getString(R.string.dex_resolve_res_applied,
                            result.resolvedIds), null);
                });
            } catch (Exception e) {
                io.github.abdurazaaqmohammed.util.misc.AppExecutors.runOnUiIfAlive(this,
                        () -> showErrorDialog(e.getMessage()));
            }
        });
    }
}

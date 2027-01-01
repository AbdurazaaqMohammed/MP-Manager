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
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsEditor;
import io.github.abdurazaaqmohammed.app.UiPortsFiles;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.ui.common.util.SearchHistoryDropdown;
import io.github.abdurazaaqmohammed.domain.editor.SearchHistoryStore;
import io.github.abdurazaaqmohammed.ui.apk.ApkEditorSwitcher;
import io.github.abdurazaaqmohammed.feature.apk.ApkEditorSwitchTargets;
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
import io.github.abdurazaaqmohammed.re.api.DexResourceResolveApi;
import io.github.abdurazaaqmohammed.re.api.DexResourceResolveHolder;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.appcompat.app.AlertDialog;

import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.GravityCompat;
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
import io.github.abdurazaaqmohammed.domain.editor.dex.DexVersionOption;
import io.github.abdurazaaqmohammed.domain.editor.dex.EditorTabKind;
import io.github.abdurazaaqmohammed.domain.editor.dex.RemovalSnapshot;
import io.github.abdurazaaqmohammed.domain.editor.dex.SharedSmaliUtils;
import io.github.abdurazaaqmohammed.domain.dex.Smali2Java;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliHelper;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliInstructionHelper;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliMethodBody;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.DexBatchExporter;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.EditorHelper;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.EditorPositionManager;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.Notify_MT;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.SmaliSearchText;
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
import com.google.android.material.snackbar.Snackbar;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.DexClassRenamer;
import io.github.abdurazaaqmohammed.domain.editor.dex.DexMenuActionRules;
import io.github.abdurazaaqmohammed.domain.editor.dex.DexSaveRules;
import io.github.abdurazaaqmohammed.domain.editor.dex.BatchExportRules;
import io.github.abdurazaaqmohammed.domain.editor.dex.SmaliImportRules;
import io.github.abdurazaaqmohammed.domain.editor.dex.OptionsMenuStateRules;
/**
 * DexEditorActivity: The main entry point for the DEX editor.
 * Re-sequenced and refactored for better clarity and utility.
 * Author: @developer-krushna
 */
public class DexEditorActivity extends BaseActivity {

    // --- Constants and Static State ---
    static final long DOUBLE_PRESS_INTERVAL = 2000;
    DexEditorSession session;

    public EditorSession obtainEditorSession(String documentKey, String initialText) {
        return session.obtainEditorSession(documentKey, initialText);
    }
    DexParkState.EditorViewState retainedView;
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
    int currentTabIndex = -1;
    final List<TreeNode> historyNodes = new ArrayList<>();
    final List<String> stringList = new ArrayList<>();
    int stringsVersion = 0;
    /** True while the toolbar subtitle shows the translation "x/y" counter. */
    public boolean translationCounterShown;
    /** Explicit tab requested via the "openTab" extra (-1 when none). The
     *  async class-tree load must not override it with the Explorer tab. */
    int openTabRequested = -1;
    /** True while the Strings tab data is being parsed, so a repeated
     *  tab entry does not spawn a second loader / loading dialog. */
    volatile boolean stringsLoading;
    /** Token of the in-flight Strings load.
     *  A cancelled worker clears the loading state only for its own token. */
    volatile Object stringsLoadToken;
    /** The project path subtitle shown on non-translation tabs. */
    public String projectSubtitle;
    final Stack<Integer> tabNavigationHistory = new Stack<>();
    final List<DexTabNavigationController.SearchOrigin> searchOrigins = new ArrayList<>();
    boolean preserveSearchOrigins;
    boolean suppressTabHistoryPush;
    final CompilationOptions sessionOptions = new CompilationOptions();
    final List<TreeNode> treeRoots = new ArrayList<>();
    final List<TreeNode> modifiedNodes = new ArrayList<>();
    // --- Member Fields ---
    public int dexVersion;
    public final List<TreeNode> searchNodes = new ArrayList<>();
    public String pendingSearchPath = null;
    public String pendingStringSearchQuery = null;
    public Runnable pendingUsageSearch = null;
    public DexTabsAdapter tabsAdapter;
    boolean needsModifiedTreeRebuild = true;
    boolean needsExplorerRefresh = false;
    long lastBackPressTime = 0;
    UiStorePort.Store dexPref;
    Menu optionsMenu;
    boolean isJavaMode = false;
    // --- UI Components ---
    DrawerLayout drawerLayout;
    Toolbar toolbar;
    Toolbar drawerToolbar;
    View drawerDexHome;
    View drawerArscSwitch;
    ImageView drawerDexHomeIcon;
    ImageView drawerArscSwitchIcon;
    TextView drawerDexHomeTitle;
    TextView drawerArscSwitchTitle;
    ApkEditorSwitchTargets.Target arscSwitchTarget;
    ActionBarDrawerToggle drawerToggle;
    ViewPager2 viewPager;
    TabAdapter tabAdapter;
    FastScrollerRecyclerView tabsRecyclerView;
    View classListContainer;
    ViewPager2 explorerViewPager;
    FloatingActionButton fabDelete;
    LinearLayout fabBackground;
    volatile ProgressManager coreProgressDialog;
    volatile Future<?> coreTaskFuture;
    volatile boolean coreLoadCancelled;
    volatile ProgressManager progressDialog;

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
        retainedView = new ViewModelProvider(this).get(DexParkState.EditorViewState.class);
        DexParkState.ParkedDexState parked = takeParkedState(DexParkState.ParkedDexState.class);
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
    protected void onThemeChanged() { new DexMenuChrome(this).onThemeChanged(); }
    @Override
    public void onCompanionSwitchRollback() { new DexMenuChrome(this).onCompanionSwitchRollback(); }
    public boolean isLightTheme() { return new DexMenuChrome(this).isLightTheme(); }
    public int onSurfaceColor() { return new DexMenuChrome(this).onSurfaceColor(); }
    public int surfaceColor() { return new DexMenuChrome(this).surfaceColor(); }
    int themeColor(int attr, int fallback) { return new DexMenuChrome(this).themeColor(attr, fallback); }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        retainViewState();
        if (session != null) session.saveWorkspace(state);
        super.onSaveInstanceState(state);
    }

    @Override
    protected void onDestroy() { new DexExitController(this).onDestroy(this); }
    void superOnDestroy() { super.onDestroy(); }

    @Override
    public void onBackPressed() { new DexExitController(this).onBackPressed(this); }

    // ==========================================
    // Initialization & UI Setup
    // ==========================================

    // ==========================================
    // Toolbar & Menu Management
    // ==========================================

    // get the smali instruction from cursor position in editor

    public void syncCurrentTabReadOnly(boolean readOnly) {
        if (currentTabIndex < 0 || currentTabIndex >= tabs.size()) return;
        tabs.get(currentTabIndex).isReadOnly = readOnly;
        invalidateOptionsMenu();
    }

    // when closing the editor fragment tab if the class is edited then there will be a prompt for

    public UnifiedEditorFragment getCurrentFragment() { return new DexTabNavigationController(this).getCurrentFragment(); }

    public UnifiedEditorFragment getFragmentAtIndex(int index) { return new DexTabNavigationController(this).getFragmentAtIndex(index); }

    void showTreeView() { new DexTabNavigationController(this).showTreeView(); }

    public void refreshExplorerPage(int position) { new DexTabNavigationController(this).refreshExplorerPage(position); }

    public void locateClass(final String className) { new DexTabNavigationController(this).locateClass(className); }

    public void openClass(String className) { new DexTabNavigationController(this).openClass(className); }

    void openClassInSmali(String className) { new DexTabNavigationController(this).openClassInSmali(className); }

    public void openClassAtLine(String className, int lineNumber, int column, String query) { new DexTabNavigationController(this).openClassAtLine(className, lineNumber, column, query); }

    public void openSearchResult(String className) { new DexTabNavigationController(this).openSearchResult(className); }

    public void openSearchResultAtLine(String className, int lineNumber, int column, String query) { new DexTabNavigationController(this).openSearchResultAtLine(className, lineNumber, column, query); }

    public void addMethodJavaTab(String className, String title, String methodName, String code) { new DexTabNavigationController(this).addMethodJavaTab(className, title, methodName, code); }

    public void addTab(String className, String title, String code, int type) { new DexTabNavigationController(this).addTab(className, title, code, type); }

    public void addTab(String className, String title, String subtitle, String code, int type) { new DexTabNavigationController(this).addTab(className, title, subtitle, code, type); }

    public void showEditor(int index) { new DexTabNavigationController(this).showEditor(index); }

    void hideEditor() { new DexTabNavigationController(this).hideEditor(); }

    public EditorTab getTabForClassName(String className) { return new DexTabNavigationController(this).getTabForClassName(className); }

    public EditorTab getTabForClassName(String className, int tabType) { return new DexTabNavigationController(this).getTabForClassName(className, tabType); }

    public void onContentModified(String className) { new DexTabNavigationController(this).onContentModified(className); }

    boolean restoreSearchOrigin() { return new DexTabNavigationController(this).restoreSearchOrigin(); }
    void captureSearchOrigin() { new DexTabNavigationController(this).captureSearchOrigin(); }

    int findTabIndex(String className, int type) { return new DexTabNavigationController(this).findTabIndex(className, type); }

    public MinimizedEditors.ParkedState createParkedStateForMinimize() { return new DexParkState(this).createParkedStateForMinimize(); }
    void retainViewState() { new DexParkState(this).retainViewState(); }
    boolean discardStateOnDestroy() { return shouldDiscardStateOnDestroy(); }
    void promptDoublePressExit() { new DexExitController(this).promptDoublePressExit(); }
    void confirmExitIfOptionsEffective() { new DexExitController(this).confirmExitIfOptionsEffective(); }
    void showExitConfirmation() { new DexExitController(this).showExitConfirmation(); }
    protected String getMinimizeTitle() { return new DexExitController(this).getMinimizeTitle(); }
    public void minimizeThis() { new DexExitController(this).minimizeThis(); }
    void exitActivity() { new DexExitController(this).exitActivity(); }
    void initialize(Bundle savedInstanceState) { new DexEditorInitController(this).initialize(savedInstanceState); }
    void initializeExplorerTabs() { new DexEditorInitController(this).initializeExplorerTabs(); }
    void initializeLogic() { new DexEditorInitController(this).initializeLogic(); }
    public void loadStrings() { new DexEditorInitController(this).loadStrings(); }
    void finishCancelledStringsLoad(Object token) { new DexEditorInitController(this).finishCancelledStringsLoad(token); }
    void setupTabsTouchHelper() { new DexEditorInitController(this).setupTabsTouchHelper(); }
    boolean isSelectionModeActive() { return new DexFabDrawerOps(this).isSelectionModeActive(); }
    void cancelSelectionMode() { new DexFabDrawerOps(this).cancelSelectionMode(); }
    void showProcessingProgress(boolean show) { new DexFabDrawerOps(this).showProcessingProgress(show); }
    void showMultipleFabs(boolean show) { new DexFabDrawerOps(this).showMultipleFabs(show); }
    void initializeFab() { new DexFabDrawerOps(this).initializeFab(); }
    public float getDip(int dip) { return new DexFabDrawerOps(this).getDip(dip); }
    void removeTab(int index) { new DexFabDrawerOps(this).removeTab(index); }
    void removeTab(EditorTab tab) { new DexFabDrawerOps(this).removeTab(tab); }
    void updateDrawerMenuState() { new DexFabDrawerOps(this).updateDrawerMenuState(); }
    void updateToolbar() { new DexMenuChrome(this).updateToolbar(); }
    public void setToolbarSubtitle(String subtitle) { new DexMenuChrome(this).setToolbarSubtitle(subtitle); }
    public void setToolbarTitle(String title) { new DexMenuChrome(this).setToolbarTitle(title); }
    public void toggleDrawer() { new DexMenuChrome(this).toggleDrawer(); }
    public boolean onCreateOptionsMenu(Menu menu) { return new DexMenuChrome(this).onCreateOptionsMenu(menu); }
    public boolean onPrepareOptionsMenu(Menu menu) { return new DexMenuChrome(this).onPrepareOptionsMenu(menu); }
    public boolean onOptionsItemSelected(@NonNull MenuItem item) { return new DexMenuChrome(this).onOptionsItemSelected(item); }
    public void handleUndoRedo() { new DexMenuChrome(this).handleUndoRedo(); }
    public String getCurrentLineSmaliInstruction(UnifiedEditorFragment fragment) { return DexDecompileOps.getCurrentLineSmaliInstruction(this, fragment); }
    String readClassSmaliFromTree(String className) throws Exception { return DexDecompileOps.readClassSmaliFromTree(this, className); }
    String decompileClassToJava(String className) throws Exception { return DexDecompileOps.decompileClassToJava(this, className); }
    String decompileTabToJava(EditorTab tab) throws Exception { return DexDecompileOps.decompileTabToJava(this, tab); }
    public void closeCurrentTab() { new DexTabLifecycleController(this).closeCurrentTab(); }
    public void reloadCurrentTab() { new DexTabLifecycleController(this).reloadCurrentTab(); }
    void closeTabWithPrompt(int index) { new DexTabLifecycleController(this).closeTabWithPrompt(index); }
    public void smali2java(UnifiedEditorFragment fragment) { new DexTabLifecycleController(this).smali2java(fragment); }
    void toggleComment(UnifiedEditorFragment fragment) { new DexTabLifecycleController(this).toggleComment(fragment); }
    void showJumpToLineDialog(UnifiedEditorFragment fragment) { new DexTabLifecycleController(this).showJumpToLineDialog(fragment); }
    public void showSmaliNavigation(String tempSmaliPath, String title, int lineNo) { new DexSmaliNavController(this).showSmaliNavigation(tempSmaliPath, title, lineNo); }
    public void showSmaliNavigationForClass(String className, String title, int lineNo) { new DexSmaliNavController(this).showSmaliNavigationForClass(className, title, lineNo); }
    public void goTo(String text, String currentClassName) { new DexSmaliNavController(this).goTo(text, currentClassName); }
    public void removeTabsForClass(String name, boolean isDirectory) { new DexSmaliNavController(this).removeTabsForClass(name, isDirectory); }
    void saveCurrentTab() { new DexSaveController(this).saveCurrentTab(); }
    void showCompilationOptionsDialog() { new DexSaveController(this).showCompilationOptionsDialog(); }
    void applyPersistedCompilationOptions() { new DexSaveController(this).applyPersistedCompilationOptions(); }
    void resetSessionCompilationOptions() { new DexSaveController(this).resetSessionCompilationOptions(); }
    boolean isCompilationOptionsActive() { return new DexSaveController(this).isCompilationOptionsActive(); }
    public void saveMultipleTabs(final List<EditorTab> modifiedTabs, final boolean[] checked, final Runnable onProceed) { new DexSaveController(this).saveMultipleTabs(modifiedTabs, checked, onProceed); }
    public List<EditorTab> businessDirtyTabs() { return new DexSaveController(this).businessDirtyTabs(); }
    protected void onResume() { super.onResume(); new DexAggregateSaveController(this).onResume(); }
    public boolean superOnOptionsItemSelected(MenuItem item) { return super.onOptionsItemSelected(item); }
    public boolean superOnPrepareOptionsMenu(Menu menu) { return super.onPrepareOptionsMenu(menu); }
    void saveAndExitClicked() { new DexAggregateSaveController(this).saveAndExitClicked(); }
    void saveMultipleTabsInternal(final List<EditorTab> modifiedTabs, final boolean[] checked, final Runnable onProceed, final Runnable onAbort) { new DexSaveController(this).saveMultipleTabsInternal(modifiedTabs, checked, onProceed, onAbort); }
    void saveTab(final EditorTab tab, final Runnable onSaved) { new DexSaveController(this).saveTab(tab, onSaved); }
    boolean isBusinessDirtyTab(EditorTab tab) { return new DexSaveController(this).isBusinessDirtyTab(tab); }

    void showErrorDialog(String errorMessage) {
        Notify_MT.Notify(this, getResources().getString(R.string.error), errorMessage, getResources().getString(R.string.close));
    }
    void closeTab(int index) {
        closeTabWithPrompt(index);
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

    public void showStringEditDialog(final StringAdapter adapter, final View btnApply, final String original) {
        DexEditorActivityMergeHelper.showStringEditDialog(this, adapter, btnApply, original);
    }

    /** Shows the field error and the shared regex error dialog. */
    void showInvalidRegexError(TextInputLayout field, PatternSyntaxException e) { new DexStringDialogs(this).showInvalidRegexError(field, e); }

    public AlertDialog showStringFilterDialog(final StringAdapter adapter) {
        return new DexStringDialogs(this).showStringFilterDialog(adapter);
    }
    public void showStringReplaceAllDialog() { new DexStringsReplaceDialogs(this).showStringReplaceAllDialog(); }

    public void applyStringChanges(final StringAdapter adapter, final View btnApply) { new DexStringsReplaceDialogs(this).applyStringChanges(adapter, btnApply); }

    public void updateTranslationCounter(int modified, int total) { new DexStringDialogs(this).updateTranslationCounter(modified, total); }
    public void searchStringInClasses(String query) { new DexSearchLauncher(this).searchStringInClasses(query); }

    public void revealSearchResultsTab() { new DexSearchLauncher(this).revealSearchResultsTab(); }

    public void searchMethodUsages(String slashClass, String methodName, String proto, boolean includeOverrides) { new DexSearchLauncher(this).searchMethodUsages(slashClass, methodName, proto, includeOverrides); }

    public void traceMethodCallers(String slashClass, String enclosingMethodSig) { new DexSearchLauncher(this).traceMethodCallers(slashClass, enclosingMethodSig); }

    public void decompileMethodToJava(String className, String methodName) { new DexSearchLauncher(this).decompileMethodToJava(className, methodName); }

    public void searchMethodOverrides(String slashClass, String methodName, String proto) { new DexSearchLauncher(this).searchMethodOverrides(slashClass, methodName, proto); }

    public void searchFieldUsages(String slashClass, String fieldName, String fieldType, int mode) { new DexSearchLauncher(this).searchFieldUsages(slashClass, fieldName, fieldType, mode); }

    public void searchClassUsages(String slashClass) { new DexSearchLauncher(this).searchClassUsages(slashClass); }

    public void searchSubclasses(String slashClass) { new DexSearchLauncher(this).searchSubclasses(slashClass); }

    static final String AGGREGATE_SAVE_KEY = "__aggregate_dex_image__";
    volatile ProgressManager imageProgressDialog;
    volatile CompletableFuture<SaveResult> observingAggregate;
    String optionsEffectCacheKey;
    boolean optionsEffectCacheValue;

    TreeAdapter currentTreeAdapter() { return new DexBatchExportController(this).currentTreeAdapter(); }

    void showBatchExportDialog() { new DexBatchExportController(this).showBatchExportDialog(); }

    void deleteTreeTargetsWithUndo(List<TreeNode> targets, boolean batch, Runnable uiCleanup) { new DexBatchExportController(this).deleteTreeTargetsWithUndo(targets, batch, uiCleanup); }

    public void showAddClassDialog(TreeNode node) { new DexAddClassController(this).showAddClassDialog(node); }

    /** Shows MT-Manager-style rename dialog for a single class or package node. */
    public void showRenameDialog(TreeNode node) {
        new DexRenameDialogController(this).showRenameDialog(node);
    }

    void executeRename(String oldSlash, String newSlash, boolean isPackage, boolean modifyCommonStrings) { DexRenameWorkflow.executeRename(this, oldSlash, newSlash, isPackage, modifyCommonStrings); }

    void processRenameCandidate(String cls,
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
        new DexRenameDialogController(this).processRenameCandidate(cls, def, renameMap, ctx,
                openSmaliTabClasses, openTabsContent, targetVer, assembledDefs, rawPendingSmali,
                updatedTabsSmali, targetErrors, failedRefClasses,
                totalReplaced, affectedClasses);
    }

    void importSmaliFiles(String[] filePaths, String targetPkg) { DexSmaliImportController.importSmaliFiles(this, filePaths, targetPkg); }

    void updateDrawerHomeState() {
        new DexDrawerStateController(this).updateDrawerHomeState();
    }

    void resolveResourceIdsInCurrentSmali() { DexResourceResolveRunner.resolveResourceIdsInCurrentSmali(this); }

}

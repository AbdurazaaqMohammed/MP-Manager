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

class DexExitController {
    private final DexEditorActivity activity;
    DexExitController(DexEditorActivity activity) { this.activity = activity; }

    void promptDoublePressExit() {
        long currentTime = System.currentTimeMillis();
        if (currentTime - activity.lastBackPressTime < activity.DOUBLE_PRESS_INTERVAL) {
            exitActivity();
        } else {
            activity.lastBackPressTime = currentTime;
            MpFeedback.show(activity, activity.getString(R.string.press_back_again_to_exit), null);
        }
    }

    String optionsEffectKey() {
        CompilationOptions options = activity.classTree != null
                ? activity.classTree.getCompilationOptions() : activity.sessionOptions;
        return options.dexVersion + "|" + options.removeAllDebug + "|" + options.removeDebugSource
                + "|" + options.removeDebugLine + "|" + options.removeDebugParam
                + "|" + options.removeDebugPrologue + "|" + options.removeDebugLocal;
    }

    void confirmExitIfOptionsEffective() {
        String key = optionsEffectKey();
        if (key.equals(activity.optionsEffectCacheKey)) {
            if (activity.optionsEffectCacheValue) showExitConfirmation();
            else promptDoublePressExit();
            return;
        }

        final ProgressManager progress = new ProgressManager(activity, true)
                .setOperation(R.string.processing)
                .setText(activity.getString(R.string.processing))
                .setCancellable(true)
                .setHideable(false)
                .show();

        final CompilationOptions options = activity.classTree != null
                ? activity.classTree.getCompilationOptions() : activity.sessionOptions;
        final DexTreePort tree = activity.classTree;
        Future<?> task = AppExecutors.io().submit(() -> {
            // Fail safe: any scan trouble falls back to prompting.
            boolean effective = true;
            try {
                effective = tree != null && tree.optionsWouldChangeOutput(options);
                if (progress.isCancelling() || Thread.currentThread().isInterrupted()) return;
                final boolean finalEffective = effective;
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (progress.isCancelling()) return;
                    activity.optionsEffectCacheKey = key;
                    activity.optionsEffectCacheValue = finalEffective;
                    if (finalEffective) showExitConfirmation();
                    else promptDoublePressExit();
                });
            } catch (Throwable t) {
                t.printStackTrace();
                if (progress.isCancelling() || Thread.currentThread().isInterrupted()) return;
                final boolean finalEffective = effective;
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (progress.isCancelling()) return;
                    activity.optionsEffectCacheKey = key;
                    activity.optionsEffectCacheValue = finalEffective;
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

    void showExitConfirmation() {
        List<DexEditorActivity.EditorTab> modifiedTabs = activity.businessDirtyTabs();

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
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
                    activity.getString(android.R.string.selectAll),
                    activity.getString(R.string.invert_selection));
            builder.setView(panel);
            builder.setPositiveButton(R.string.save_and_exit, (dialog, which) -> activity.saveMultipleTabs(modifiedTabs, checked, () -> activity.saveAndExitClicked()));
        } else {
            builder.setMessage(R.string.compile_save_prompt);
            builder.setPositiveButton(R.string.save_and_exit, (dialog, which) -> activity.saveAndExitClicked());
        }

        builder.setNegativeButton(R.string.minimize, (dialog, which) -> minimizeThis());
        builder.setNeutralButton(R.string.exit_directly, (dialog, which) -> exitActivity());
        AlertDialog dialog = DialogUtil.showStyled(builder);
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    protected String getMinimizeTitle() {
        String source = null;
        Intent launch = activity.getIntent();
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
        return MinimizedEditors.composeLabel(activity, R.string.dex_editor_plus, source);
    }

    public void minimizeThis() {
        MinimizedEditors.minimize(activity, getMinimizeTitle());
    }

    void exitActivity() {
        activity.tabs.clear();
        activity.tabNavigationHistory.clear();
        activity.searchOrigins.clear();
        activity.currentTabIndex = -1;
        if (activity.classTree != null) activity.classTree.setSaveStateListener((changed, saved) -> {});
        activity.classTree = null;

        // Clear navigation statics to prevent state leakage
        activity.smaliMethodsFieldsStringsFragment = null;
        activity.lastSmaliFilePath = "";
        activity.methodRecyclerViewState = null;
        activity.stringsRecyclerViewState = null;

        // clear all tab data
        activity.treeRoots.clear();
        activity.historyNodes.clear();
        activity.modifiedNodes.clear();
        activity.searchNodes.clear();
        activity.stringList.clear();
        activity.stringsVersion++;
        // A pending strings parse may still post back; reset so a re-entry
        // into the editor (activity reuse) starts from a clean slate.
        activity.stringsLoading = false;
        activity.isSaved = false;
        activity.isChanged = false;
        activity.finish();
    }

    void onDestroy(DexEditorActivity activity) {
        if (activity.coreProgressDialog != null) {
            activity.coreProgressDialog.onFinished();
            activity.coreProgressDialog.dismiss();
            activity.coreProgressDialog = null;
        }
        if (activity.progressDialog != null) {
            activity.progressDialog.onFinished();
            activity.progressDialog.dismiss();
            activity.progressDialog = null;
        }
        boolean discard = activity.discardStateOnDestroy();
        if (activity.session != null) activity.session.setFinishedCleanly(discard);
        if (!discard) activity.retainViewState();
        if (discard && activity.classTree != null) activity.classTree.setSaveStateListener((changed, saved) -> {});
        activity.superOnDestroy();
        UnifiedEditorFragment.clearCache();
    }

    void onBackPressed(DexEditorActivity activity) {
        if (activity.drawerLayout.isDrawerOpen(GravityCompat.START)) {
            activity.drawerLayout.closeDrawer(GravityCompat.START);
            return;
        }

        if (activity.isSelectionModeActive()) {
            activity.cancelSelectionMode();
            return;
        }

        if (!activity.searchOrigins.isEmpty()) {
            if (activity.viewPager != null && activity.viewPager.getVisibility() == View.VISIBLE
                    && activity.viewPager.getTranslationX() != 0) {
                return;
            }
            if (activity.restoreSearchOrigin()) return;
        }

        if (activity.viewPager.getVisibility() == View.VISIBLE) {
            if (activity.viewPager.getTranslationX() != 0) return; // Ignore back while animating
            if (!activity.tabNavigationHistory.isEmpty()) {
                int lastIndex = activity.tabNavigationHistory.pop();
                if (lastIndex >= 0 && lastIndex < activity.tabs.size()) {
                    activity.viewPager.setCurrentItem(lastIndex, true);
                    return;
                }
            }
            activity.hideEditor();
            return;
        }

        if (!activity.businessDirtyTabs().isEmpty() || activity.isChanged) {
            activity.showExitConfirmation();
            return;
        }

        if (activity.isCompilationOptionsActive()) {
            // Active stripping options are only unsaved work when they would actually
            // change the dexes - a dex with no debug info to strip needs no prompt.
            activity.confirmExitIfOptionsEffective();
            return;
        }

        activity.promptDoublePressExit();
    }

}

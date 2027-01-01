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

class DexSaveController {
    private final DexEditorActivity activity;
    DexSaveController(DexEditorActivity activity) { this.activity = activity; }

    void saveCurrentTab() {
        final int index = activity.viewPager.getCurrentItem();
        if (index < 0 || index >= activity.tabs.size()) return;
        final DexEditorActivity.EditorTab tab = activity.tabs.get(index);
        saveTab(tab, () -> MpFeedback.show(activity, "Saved " + tab.title, null));
    }

    void showCompilationOptionsDialog() {
        DexCompilationDialogHelper.showCompilationOptionsDialog(activity);
    }

    /**
     * Restores the persisted compilation options (and starts the background compiler when the
     * user left it on). Called once the dex tree exists; applying the options marks every dex
     * dirty only when the persisted options actually differ from the defaults.
     */
    void applyPersistedCompilationOptions() {
        if (activity.classTree == null) return;
        if (activity.dexPref.getBoolean("compile_remember_options", true)) {
            activity.sessionOptions.dexVersion = DexVersionOption.fromPrefValue(activity.dexPref.getString("compile_dex_version", activity.sessionOptions.dexVersion.prefValue()));
            activity.sessionOptions.removeAllDebug = activity.dexPref.getBoolean("compile_remove_all_debug", activity.sessionOptions.removeAllDebug);
            activity.sessionOptions.removeDebugSource = activity.dexPref.getBoolean("compile_remove_debug_source", activity.sessionOptions.removeDebugSource);
            activity.sessionOptions.removeDebugLine = activity.dexPref.getBoolean("compile_remove_debug_line", activity.sessionOptions.removeDebugLine);
            activity.sessionOptions.removeDebugParam = activity.dexPref.getBoolean("compile_remove_debug_param", activity.sessionOptions.removeDebugParam);
            activity.sessionOptions.removeDebugPrologue = activity.dexPref.getBoolean("compile_remove_debug_prologue", activity.sessionOptions.removeDebugPrologue);
            activity.sessionOptions.removeDebugLocal = activity.dexPref.getBoolean("compile_remove_debug_local", activity.sessionOptions.removeDebugLocal);
        }
        activity.classTree.setCompilationOptions(activity.classTree.copyOptions(activity.sessionOptions));
        activity.classTree.setAutoSaveEnabled(activity.dexPref.getBoolean("compile_autosave_background", false));
    }

    /** Restores the out-of-the-box compilation options. */
    void resetSessionCompilationOptions() {
        activity.sessionOptions.dexVersion = DexVersionOption.KEEP;
        activity.sessionOptions.removeAllDebug = true;
        activity.sessionOptions.removeDebugSource = false;
        activity.sessionOptions.removeDebugLine = false;
        activity.sessionOptions.removeDebugParam = false;
        activity.sessionOptions.removeDebugPrologue = false;
        activity.sessionOptions.removeDebugLocal = false;
    }

    boolean isCompilationOptionsActive() {
        // Read what a save will actually use - the classTree's options - not the
        // session holder, which resets when "Remember" is off.
        CompilationOptions options = activity.classTree != null
                ? activity.classTree.getCompilationOptions() : activity.sessionOptions;
        return options.removeAllDebug || options.removeDebugSource ||
                options.removeDebugLine || options.removeDebugParam ||
                options.removeDebugPrologue || options.removeDebugLocal ||
                options.dexVersion.rewritesVersion();
    }

    static class TabSaveEntry {
        final DexEditorActivity.EditorTab tab;
        final String code;
        TabSaveEntry(DexEditorActivity.EditorTab tab, String code) {
            this.tab = tab;
            this.code = code;
        }
    }

    // method for saving multiple tabs sequentially on a background thread
    public void saveMultipleTabs(final List<DexEditorActivity.EditorTab> modifiedTabs, final boolean[] checked, final Runnable onProceed) {
        saveMultipleTabsInternal(modifiedTabs, checked, onProceed, null);
    }

    /** Business dirty reader: type-0 reads EditorDocument, other tab types keep the legacy mirror. */
    boolean isBusinessDirtyTab(DexEditorActivity.EditorTab tab) {
        if (tab == null) return false;
        if (tab.type != 0) return tab.isModified;
        EditorSession editorSession = activity.session.existingEditorSession(tab.className);
        return editorSession != null && editorSession.document().isDirty();
    }

    /** Dirty tabs for back, exit, close prompt and save-all. Package-public for SearchFragment aggregation. */
    public List<DexEditorActivity.EditorTab> businessDirtyTabs() {
        List<DexEditorActivity.EditorTab> dirty = new ArrayList<>();
        for (DexEditorActivity.EditorTab tab : activity.tabs) {
            if (isBusinessDirtyTab(tab)) dirty.add(tab);
        }
        return dirty;
    }

    void saveMultipleTabsInternal(final List<DexEditorActivity.EditorTab> modifiedTabs, final boolean[] checked,
                                          final Runnable onProceed, final Runnable onAbort) {
        final List<DexEditorActivity.EditorTab> type0 = new ArrayList<>();
        final List<TabSaveEntry> legacy = new ArrayList<>();
        for (int i = 0; i < modifiedTabs.size(); i++) {
            if (checked != null && (i >= checked.length || !checked[i])) continue;
            DexEditorActivity.EditorTab tab = modifiedTabs.get(i);
            if (tab == null) continue;
            if (tab.type == 0) {
                // Business snapshot only; detached tabs have a session without a live fragment.
                if (isBusinessDirtyTab(tab)) type0.add(tab);
            } else {
                UnifiedEditorFragment fragment = (UnifiedEditorFragment) activity.getSupportFragmentManager().findFragmentByTag("f" + tab.id);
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

    private void saveType0Sequentially(final List<DexEditorActivity.EditorTab> type0, final int index,
                                       final Runnable onProceed, final Runnable onAbort) {
        if (index >= type0.size()) {
            if (onProceed != null) onProceed.run();
            return;
        }
        final DexEditorActivity.EditorTab tab = type0.get(index);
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
        final CompletableFuture<SaveResult> future = activity.session.existingSave(tab.className);
        if (future == null) {
            if (settled.compareAndSet(false, true) && onAbort != null) onAbort.run();
            return;
        }
        future.whenComplete((result, error) -> {
            boolean okStatus = error == null && result != null
                    && (result.status() == SaveResult.Status.SAVED
                        || result.status() == SaveResult.Status.NOT_MODIFIED);
            if (!okStatus) {
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (settled.compareAndSet(false, true) && onAbort != null) onAbort.run();
                });
            }
        });
    }

    private void runLegacyTabSaves(final List<TabSaveEntry> toSave, final Runnable onProceed,
                                   final Runnable onAbort) {
        final ProgressManager pd = new ProgressManager(activity, false)
                .setOperation(R.string.save)
                .setText(activity.getString(R.string.saving_x, toSave.get(0).tab.title))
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
                    final DexEditorActivity.EditorTab tab = entry.tab;
                    final String code = entry.code;
                    pd.setFile(tab.title);
                    pd.setText(activity.getString(R.string.saving_x, tab.title));

                    if (!activity.classTree.isSameAsCachedSmali(tab.className, code)) {
                        activity.classTree.saveClassDefIfChanged(Smali.assemble(code, SharedSmaliUtils.ASSEMBLE_OPTIONS, activity.dexVersion), code);
                        hasChange = true;
                    }
                    savedEntries.add(entry);
                    pd.setProgress(i + 1, toSave.size());
                }
                final boolean cancelled = pd.isCancelling();
                final boolean changed = hasChange;
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    applySavedTabsState(savedEntries, changed);
                    if (cancelled) {
                        MpFeedback.show(activity, activity.getString(R.string.cancelled), null);
                        if (onAbort != null) onAbort.run();
                    } else if (onProceed != null) {
                        onProceed.run();
                    }
                });
            } catch (final Throwable e) {
                final boolean changed = hasChange;
                if (TransferCancelledException.isCancellation(e) || pd.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(activity, () -> {
                        applySavedTabsState(savedEntries, changed);
                        MpFeedback.show(activity, activity.getString(R.string.cancelled), null);
                        if (onAbort != null) onAbort.run();
                    });
                } else {
                    final String detail = e.getMessage() != null ? e.getMessage() : e.toString();
                    AppExecutors.runOnUiIfAlive(activity, () -> {
                        applySavedTabsState(savedEntries, changed);
                        Notify_MT.Notify(activity, "Error saving tabs", detail, "Close");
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
            activity.isChanged = true;
            activity.needsModifiedTreeRebuild = true;
            activity.refreshExplorerPage(1);
        }
        if (activity.tabsAdapter != null) {
            activity.tabsAdapter.notifyDataSetChanged();
        }
        activity.handleUndoRedo();
    }

    // main method for saving a single tab
    // @tab the tab to be saved, @onSaved runs only when the save succeeded
    void saveTab(final DexEditorActivity.EditorTab tab, final Runnable onSaved) {
        if (tab == null || tab.type != 0) {
            return;
        }

        // A save still in flight after recreation stays owned by the session
        // holder: observe it here instead of starting a second save.
        CompletableFuture<SaveResult> existing = activity.session.existingSave(tab.className);
        if (existing != null) {
            if (!existing.isDone()) {
                observeSaveCompletion(tab, existing, onSaved);
                return;
            }
            activity.session.clearSave(tab.className);
        }

        final UnifiedEditorFragment fragment = (UnifiedEditorFragment) activity.getSupportFragmentManager().findFragmentByTag("f" + tab.id);
        // Detached tabs have no live fragment: the business session still owns the document.
        EditorSession found = activity.session.existingEditorSession(tab.className);
        if (found == null && fragment != null) found = fragment.editorSession();
        final EditorSession editorSession = found;
        if (editorSession == null) {
            return;
        }

        // The snapshot is the only save source: never the widget text or tab.content.
        final DocumentSnapshot snapshot = editorSession.document().snapshot();
        final String code = snapshot.region(0, snapshot.length()).toString();
        final long submittedRevision = snapshot.revision();

        final ProgressManager pd = new ProgressManager(activity, false)
                .setOperation(R.string.save)
                .setText(activity.getString(R.string.saving_x, tab.title))
                .setProgress(0, 100)
                .setCancellable(true)
                .setHideable(false)
                .show();

        final CompletableFuture<SaveResult> saveFuture = new CompletableFuture<>();
        activity.session.trackSave(tab.className, saveFuture);

        Future<?> future = AppExecutors.io().submit(() -> {
            SaveResult result;
            try {
                pd.control().checkpoint();
                pd.setProgress(10, 100);
                if (DexSaveRules.defaultInstance.shouldSaveTab(tab.type, activity.classTree.isSameAsCachedSmali(tab.className, code))) {
                    pd.setProgress(25, 100);
                    ClassDef assembled = Smali.assemble(code, SharedSmaliUtils.ASSEMBLE_OPTIONS, activity.dexVersion);
                    pd.control().checkpoint();
                    pd.setProgress(70, 100);
                    activity.classTree.saveClassDefIfChanged(assembled, code);
                    pd.setProgress(100, 100);
                    result = new SaveResult(SaveResult.Status.SAVED, null,
                            submittedRevision, submittedRevision);
                } else {
                    pd.setProgress(100, 100);
                    result = new SaveResult(SaveResult.Status.NOT_MODIFIED, null,
                            submittedRevision, submittedRevision);
                }
                // Keep the legacy tab mirror in sync for recreate/restore paths;
                // it is written here, never read as the save source.
                tab.content = code;
                tab.originalContent = code;
            } catch (final Throwable e) {
                boolean cancelled = DexSaveRules.defaultInstance.isSaveCancelled(TransferCancelledException.isCancellation(e), pd.isCancelling());
                result = new SaveResult(
                        cancelled ? SaveResult.Status.CANCELLED : SaveResult.Status.FAILED,
                        cancelled ? null : e, submittedRevision, -1L);
                if (!cancelled) {
                    final String detail = DexSaveRules.defaultInstance.resolveErrorDetail(e.getMessage(), e.toString());
                    AppExecutors.runOnUiIfAlive(activity, () ->
                            Notify_MT.Notify(activity, "Error saving " + tab.title, detail, "Close"));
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
    private void observeSaveCompletion(final DexEditorActivity.EditorTab tab, CompletableFuture<SaveResult> saveFuture,
                                       final Runnable onSaved) {
        saveFuture.whenComplete((result, error) -> {
            SaveResult outcome = error != null
                    ? new SaveResult(SaveResult.Status.FAILED, error, -1L, -1L)
                    : result;
            AppExecutors.runOnUiIfAlive(activity,
                    () -> finishSaveUi(tab, outcome, onSaved));
        });
    }

    /** Completion rule plus UI refresh for one finished save. Runs on the UI thread. */
    private void finishSaveUi(DexEditorActivity.EditorTab tab, SaveResult result, Runnable onSaved) {
        SaveResult.Status status = result.status();
        EditorSession editorSession = activity.session.existingEditorSession(tab.className);
        if (editorSession != null && DexSaveRules.defaultInstance.shouldMarkSaved(true,
                status == SaveResult.Status.SAVED || status == SaveResult.Status.NOT_MODIFIED,
                editorSession.document().revision() == result.submittedRevision())) {
            // A stale completion (user edited during the save) leaves the tab dirty.
            editorSession.markSaved(result.persistedRevision());
        }

        UnifiedEditorFragment fragment = (UnifiedEditorFragment)
                activity.getSupportFragmentManager().findFragmentByTag("f" + tab.id);
        if (fragment != null) {
            tab.isModified = fragment.isBusinessDirty();
        }
        int currentIndex = activity.tabs.indexOf(tab);
        if (currentIndex != -1 && activity.tabsAdapter != null) {
            activity.tabsAdapter.notifyItemChanged(currentIndex);
        }
        if (status == SaveResult.Status.SAVED) {
            activity.isChanged = true;
            activity.needsModifiedTreeRebuild = true;
            activity.refreshExplorerPage(1);
        }
        if (status == SaveResult.Status.CANCELLED) {
            MpFeedback.show(activity, activity.getString(R.string.cancelled), null);
        }
        activity.handleUndoRedo();
        if (onSaved != null && (status == SaveResult.Status.SAVED
                || status == SaveResult.Status.NOT_MODIFIED)) {
            onSaved.run();
        }
    }
}
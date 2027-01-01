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

class DexAggregateSaveController {
    private final DexEditorActivity activity;
    DexAggregateSaveController(DexEditorActivity activity) { this.activity = activity; }

    void saveAndExitClicked() { new SaveAndExitClickListener().onClick(null, 0); }

    protected void onResume() {
        if (activity.session != null) {
            CompletableFuture<SaveResult> running = activity.session.existingSave(activity.AGGREGATE_SAVE_KEY);
            if (running != null && !running.isDone()) observeAggregate(running);
        }
    }

    private class SaveAndExitClickListener implements DialogInterface.OnClickListener {
        @Override
        public void onClick(DialogInterface dialogInterface, int i) {
            if (activity.session == null || activity.classTree == null) return;
            // Session-owned aggregate: observe an in-flight run instead of saving twice.
            CompletableFuture<SaveResult> running = activity.session.existingSave(activity.AGGREGATE_SAVE_KEY);
            if (running != null && !running.isDone()) {
                observeAggregate(running);
                return;
            }
            final List<String> inputPaths = activity.getIntent().getStringArrayListExtra("SelectedDexFiles");
            // Aggregate future is created before any tab save starts.
            final CompletableFuture<SaveResult> aggregate = new CompletableFuture<>();
            activity.session.trackSave(activity.AGGREGATE_SAVE_KEY, aggregate);
            observeAggregate(aggregate);

            activity.saveMultipleTabsInternal(activity.businessDirtyTabs(), null,
                    () -> commitImages(aggregate, inputPaths),
                    () -> aggregate.complete(new DexSaveResult(
                            SaveResult.Status.CANCELLED, null, 0L, -1L, "", -1L)));
        }
    }

    private void commitImages(final CompletableFuture<SaveResult> aggregate,
                              final List<String> inputPaths) {
        // Runs on the UI thread after tab-save dialogs have finished: show the
        // single image-phase progress dialog here so dialogs never overlap.
        final ProgressManager pd = new ProgressManager(activity, false)
                .setOperation(R.string.processing)
                .setText("...")
                .setProgress(0, Math.max(1, inputPaths == null ? 1 : inputPaths.size()))
                .setCancellable(true)
                .setHideable(false)
                .show();
        activity.imageProgressDialog = pd;
        AppExecutors.io().submit(() -> {
            try {
                if (inputPaths == null || inputPaths.isEmpty()) {
                    aggregate.complete(new DexSaveResult(SaveResult.Status.SAVED, null, 0L, 0L, "", 0L));
                    return;
                }
                int index = 0;
                for (String path : inputPaths) {
                    if (BatchExportRules.defaultInstance.isCancelRequested(pd.isCancelling(), Thread.currentThread().isInterrupted())) {
                        aggregate.complete(new DexSaveResult(SaveResult.Status.CANCELLED, null, 0L, -1L, "", -1L));
                        return;
                    }
                    final int step = ++index;
                    pd.setText(BatchExportRules.defaultInstance.imageStepText(step, inputPaths.size()));
                    File originalFile = new File(path);
                    File outputRoot = originalFile.getParentFile();
                    String fileName = originalFile.getName();
                    final long generation = activity.classTree.dexGeneration(fileName);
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
                            UiPortsEditor.dexImageRepository(activity.classTree, outputRoot);
                    DexSaveResult result = repository.commitImage(snapshot).get();
                    if (result == null || result.status() != SaveResult.Status.SAVED) {
                        aggregate.complete(result != null ? result : new DexSaveResult(
                                SaveResult.Status.FAILED, new IllegalStateException("Empty image result"),
                                baseRevision, -1L, fileName, -1L));
                        return;
                    }
                    // Never finish on a stale generation; the editor stays open and dirty.
                    if (activity.classTree.dexGeneration(fileName) != result.persistedGeneration()) {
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
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (activity.imageProgressDialog == pd) activity.imageProgressDialog = null;
                    pd.onFinished();
                    pd.dismiss();
                });
            }
        });
    }

    private void observeAggregate(final CompletableFuture<SaveResult> aggregate) {
        if (activity.observingAggregate == aggregate) return;
        activity.observingAggregate = aggregate;
        // Never bind or cancel the session-owned future from a dialog: dialog
        // dismissal on rotation must not cancel an in-flight save.
        aggregate.whenComplete((result, error) ->
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    ProgressManager pd = activity.imageProgressDialog;
                    if (pd != null) {
                        activity.imageProgressDialog = null;
                        pd.onFinished();
                        pd.dismiss();
                    }
                    if (activity.observingAggregate == aggregate) activity.observingAggregate = null;
                    synchronized (activity.session) {
                        if (activity.session.existingSave(activity.AGGREGATE_SAVE_KEY) != aggregate) return;
                        activity.session.clearSave(activity.AGGREGATE_SAVE_KEY);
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
            EditorPositionManager.getInstance(activity).clear();
            Intent resultIntent = new Intent();
            List<String> dexPaths = activity.getIntent().getStringArrayListExtra("SelectedDexFiles");
            if (dexPaths != null && !dexPaths.isEmpty()) {
                resultIntent.setData(Uri.fromFile(new File(dexPaths.get(0))));
                resultIntent.putStringArrayListExtra("SelectedDexFiles", new ArrayList<>(dexPaths));
            }
            resultIntent.setFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent launch = activity.getIntent();
            if (launch != null) {
                String zf = launch.getStringExtra("zipFilePath");
                String ze = launch.getStringExtra("zipEntryPath");
                if (zf != null) resultIntent.putExtra("zipFilePath", zf);
                if (ze != null) resultIntent.putExtra("zipEntryPath", ze);
            }
            activity.session.keepResult();
            activity.setEditorResult(757, resultIntent);
            activity.finish();
            return;
        }
        if (outcome == null || outcome.status() == SaveResult.Status.CANCELLED) {
            MpFeedback.show(activity, activity.getString(R.string.cancelled), null);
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
            AlertDialog dialog = DialogUtil.showStyled(BaseDialog.builder(activity)
                    .setTitle(R.string.compile_error)
                    .setMessage("Class: " + faultyClass + "\n\n" + error)
                    .setPositiveButton(R.string.fix, (d, w) -> {
                        if (finalLine != -1) {
                            activity.openClassAtLine(faultyClass, finalLine, finalColumn, null);
                        } else {
                            activity.openClass(faultyClass);
                        }
                    })
                    .setNegativeButton(android.R.string.cancel, null));
            AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
            AppFont.applyTo(dialog.findViewById(android.R.id.message));
            AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
            AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        } else {
            activity.showErrorDialog("An error occurred while processing dex\n\n---StackTrace---\n\n" + failure);
        }
    }
}

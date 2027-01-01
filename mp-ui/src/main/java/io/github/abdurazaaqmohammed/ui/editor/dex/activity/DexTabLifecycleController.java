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

class DexTabLifecycleController {
    private final DexEditorActivity activity;
    DexTabLifecycleController(DexEditorActivity activity) { this.activity = activity; }

    public void closeCurrentTab() {
        int index = activity.viewPager != null ? activity.viewPager.getCurrentItem() : activity.currentTabIndex;
        closeTabWithPrompt(index);
    }

    public void reloadCurrentTab() {
        final int index = activity.viewPager != null ? activity.viewPager.getCurrentItem() : activity.currentTabIndex;
        if (index < 0 || index >= activity.tabs.size()) return;
        final DexEditorActivity.EditorTab tab = activity.tabs.get(index);
        final UnifiedEditorFragment fragment = activity.getFragmentAtIndex(index);
        if (tab == null || fragment == null || activity.classTree == null || (tab.type != 0 && tab.type != 1)) {
            return;
        }
        Runnable perform = () -> {
            final ProgressManager pd = new ProgressManager(activity, true)
                    .setOperation(R.string.reload_file)
                    .setText(activity.getString(R.string.loading))
                    .setCancellable(true)
                    .setHideable(false)
                    .show();
            Future<?> task = AppExecutors.io().submit(() -> {
                try {
                    String fresh;
                    if (tab.type == 1) {
                        fresh = activity.decompileTabToJava(tab);
                    } else {
                        fresh = activity.readClassSmaliFromTree(tab.className);
                    }
                    if (pd.isCancelling() || Thread.currentThread().isInterrupted()) return;
                    if (fresh == null) fresh = "";
                    final String reloaded = fresh;
                    AppExecutors.runOnUiIfAlive(activity, () -> {
                        if (pd.isCancelling()) return;
                        fragment.replaceTextUndoable(reloaded);
                        tab.content = reloaded;
                        tab.originalContent = reloaded;
                        // Type-0 smali tabs project dirty state from the business session.
                        tab.isModified = tab.type == 0 && fragment.isBusinessDirty();
                        int tabIndex = activity.tabs.indexOf(tab);
                        if (tabIndex >= 0 && activity.tabsAdapter != null) {
                            activity.tabsAdapter.notifyItemChanged(tabIndex);
                        }
                        activity.handleUndoRedo();
                        activity.invalidateOptionsMenu();
                    });
                } catch (Throwable e) {
                    if (pd.isCancelling() || Thread.currentThread().isInterrupted()
                            || TransferCancelledException.isCancellation(e)) return;
                    AppExecutors.runOnUiIfAlive(activity, () ->
                            activity.showErrorDialog(e.getMessage() != null ? e.getMessage() : e.toString()));
                } finally {
                    pd.onFinished();
                    pd.dismiss();
                }
            });
            pd.bindFuture(task);
        };
        boolean hasUnsavedChanges = tab.type == 0 ? fragment.isBusinessDirty() : tab.isModified;
        if (hasUnsavedChanges) {
            AlertDialog dialog = DialogUtil.showStyled(BaseDialog.builder(activity)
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

    void closeTabWithPrompt(int index) {
        if (index < 0 || index >= activity.tabs.size()) return;
        final DexEditorActivity.EditorTab tab = activity.tabs.get(index);
        final String className = tab.className;

        UnifiedEditorFragment fragment = activity.getFragmentAtIndex(index);

        if (activity.isBusinessDirtyTab(tab)) {
            AlertDialog dialog = DialogUtil.showStyled(BaseDialog.builder(activity)
                    .setTitle(R.string.warning)
                    .setMessage(activity.getString(R.string.class_mod, tab.title))
                    .setPositiveButton(R.string.save, (d, w) -> {
                        activity.saveTab(tab, () -> {
                            if (fragment != null) fragment.setClosing(true);
                            clearPositionSaving(className);
                            activity.removeTab(tab);
                        });
                    })
                    .setNeutralButton(R.string.dont_save, (d, w) -> {
                        if (fragment != null) fragment.setClosing(true);
                        clearPositionSaving(className);
                        activity.removeTab(tab);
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
            activity.removeTab(tab);
        }
    }

    private void clearPositionSaving(String className) {
        EditorPositionManager.getInstance(activity).removePosition(className);
    }

    public void smali2java(UnifiedEditorFragment fragment) {
        String code = fragment.getCode();
        String className = fragment.getClassName();
        String title = SmaliHelper.extractSimpleName(className) + ".java";

        // Check if java tab already exists for this class
        for (int i = 0; i < activity.tabs.size(); i++) {
            if (activity.tabs.get(i).className.equals(className) && activity.tabs.get(i).type == 1 && activity.tabs.get(i).title.equals(title)) {
                activity.showEditor(i);
                return;
            }
        }

        final ProgressManager pd = new ProgressManager(activity, true)
                .setOperation(R.string.decompiling)
                .setText(activity.getString(R.string.decompiling))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> task = AppExecutors.io().submit(() -> {
            try {
                final String java = Smali2Java.translate(code, activity.dexVersion);
                if (pd.isCancelling() || Thread.currentThread().isInterrupted()) return;
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (pd.isCancelling()) return;
                    activity.addTab(className, title, java, 1); // adding the java item in the recent opened classes list
                });
            } catch (final Exception e) {
                if (pd.isCancelling() || Thread.currentThread().isInterrupted()
                        || TransferCancelledException.isCancellation(e)) return;
                AppExecutors.runOnUiIfAlive(activity, () ->
                        Notify_MT.Notify(activity, activity.getString(R.string.error), e.toString(), activity.getString(R.string.close)));
            } finally {
                pd.onFinished();
                pd.dismiss();
            }
        });
        pd.bindFuture(task);
    }

    void toggleComment(UnifiedEditorFragment fragment) {
        try {
            TextActionWindow window = (TextActionWindow) fragment.getEditor().getComponent(EditorTextActionWindow.class);
            window.toggleComment();
        } catch (Exception ignored) {
        }
    }

    void showJumpToLineDialog(UnifiedEditorFragment fragment) {
        CodeEditor smaliEditor = fragment.getEditor();

        DialogUtil.NumberInputHandles handles = DialogUtil.numberInputDialog(activity,
                activity.getString(R.string.jump_to_line),
                activity.getString(R.string.enter_line_to_jump_to),
                "1⋯" + smaliEditor.getLineCount(), null, false, true, null);
        handles.dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            CharSequence text = handles.input.getText();
            if (TextUtils.isEmpty(text)) {
                handles.field.setError(activity.getString(R.string.enter_line_to_jump_to));
            } else {
                try {
                    smaliEditor.jumpToLine(Integer.parseInt(text.toString()) - 1);
                    handles.dialog.dismiss();
                } catch (Exception e) {
                    handles.field.setError(activity.getString(R.string.value_is_out_of_range));
                }
            }

        });
    }
}

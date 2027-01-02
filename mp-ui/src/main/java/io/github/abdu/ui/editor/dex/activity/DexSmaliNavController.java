package io.github.abdu.ui.editor.dex.activity;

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
import io.github.abdu.app.UiPortsEditor;
import io.github.abdu.app.UiPortsFiles;
import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.domain.prefs.UiStorePort;
import io.github.abdu.ui.common.util.MinimizedEditors;
import io.github.abdu.ui.common.util.SearchHistoryDropdown;
import io.github.abdu.domain.editor.SearchHistoryStore;
import io.github.abdu.ui.apk.ApkEditorSwitcher;
import io.github.abdu.feature.apk.ApkEditorSwitchTargets;
import io.github.abdu.ui.common.base.BaseActivity;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFeedback;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.common.util.InvalidRegexDialog;
import io.github.abdu.ui.common.util.KeyboardUtil;
import io.github.abdu.ui.common.util.PopupMenus;
import io.github.abdu.domain.editor.DocumentId;
import io.github.abdu.domain.editor.DocumentSnapshot;
import io.github.abdu.domain.editor.DexImageRepository;
import io.github.abdu.domain.editor.DexImageSnapshot;
import io.github.abdu.domain.editor.DexSaveResult;
import io.github.abdu.domain.editor.EditorSession;
import io.github.abdu.domain.editor.SaveResult;
import io.github.abdu.ui.editor.dex.DexEditorSession;
import io.github.abdu.ui.editor.core.EditorLongPressHints;
import io.github.abdu.ui.editor.core.EditorSettingsActivity;
import io.github.abdu.ui.editor.core.FilePickerDialog;
import io.github.abdu.ui.editor.core.UnifiedEditorFragment;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.re.api.DexResourceResolveApi;
import io.github.abdu.re.api.DexResourceResolveHolder;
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
import io.github.abdu.ui.editor.dex.adapter.HeaderAdapter;
import io.github.abdu.ui.editor.dex.adapter.StringAdapter;
import io.github.abdu.ui.editor.dex.adapter.TreeAdapter;
import io.github.abdu.ui.editor.dex.fragment.GraphFragment;
import io.github.abdu.ui.editor.dex.fragment.SearchFragment;
import io.github.abdu.ui.editor.dex.fragment.SmaliMethodFieldListFragment;
import io.github.abdu.ui.editor.dex.model.TreeNode;
import io.github.abdu.domain.editor.dex.CompilationOptions;
import io.github.abdu.domain.editor.dex.DexTreePort;
import io.github.abdu.domain.editor.dex.DexVersionOption;
import io.github.abdu.domain.editor.dex.EditorTabKind;
import io.github.abdu.domain.editor.dex.RemovalSnapshot;
import io.github.abdu.domain.editor.dex.SharedSmaliUtils;
import io.github.abdu.domain.dex.Smali2Java;
import io.github.abdu.ui.editor.dex.smali.SmaliHelper;
import io.github.abdu.ui.editor.dex.smali.SmaliInstructionHelper;
import io.github.abdu.ui.editor.dex.smali.SmaliMethodBody;
import io.github.abdu.ui.editor.dex.utils.DexBatchExporter;
import io.github.abdu.ui.editor.dex.utils.EditorHelper;
import io.github.abdu.ui.editor.dex.utils.EditorPositionManager;
import io.github.abdu.ui.editor.dex.utils.Notify_MT;
import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.ui.editor.dex.utils.SmaliSearchText;
import io.github.abdu.ui.common.widget.FastScrollerRecyclerView;
import io.github.abdu.ui.editor.dex.views.SmaliInstructionsDialog;
import io.github.abdu.ui.editor.core.TextActionWindow;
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
import io.github.abdu.ui.editor.dex.utils.DexClassRenamer;
import io.github.abdu.domain.editor.dex.DexMenuActionRules;
import io.github.abdu.domain.editor.dex.DexSaveRules;
import io.github.abdu.domain.editor.dex.BatchExportRules;
import io.github.abdu.domain.editor.dex.SmaliImportRules;
import io.github.abdu.domain.editor.dex.OptionsMenuStateRules;

class DexSmaliNavController {
    private final DexEditorActivity activity;
    DexSmaliNavController(DexEditorActivity activity) { this.activity = activity; }

    public void showSmaliNavigation(String tempSmaliPath, String title, int lineNo) {
        activity.lastSmaliFilePath = tempSmaliPath;
        if (activity.smaliMethodsFieldsStringsFragment == null) {
            activity.smaliMethodsFieldsStringsFragment = new SmaliMethodFieldListFragment();
        }
        if (!activity.smaliMethodsFieldsStringsFragment.isAdded()) {
            activity.smaliMethodsFieldsStringsFragment.show(activity.getSupportFragmentManager(), "navigation");
        }
        activity.smaliMethodsFieldsStringsFragment.updateUi(tempSmaliPath, title, lineNo, activity.dexVersion);
    }

    public void showSmaliNavigationForClass(String className, String title, int lineNo) {
        int index = activity.findTabIndex(className, 0);
        UnifiedEditorFragment fragment = index >= 0 ? activity.getFragmentAtIndex(index) : null;
        EditorSession editorSession = fragment != null ? fragment.editorSession() : null;
        if (editorSession == null) {
            Notify_MT.Notify(activity, activity.getString(R.string.error), "Editor session not available", activity.getString(R.string.close));
            return;
        }
        DocumentSnapshot snapshot = editorSession.document().snapshot();
        if (activity.smaliMethodsFieldsStringsFragment == null) {
            activity.smaliMethodsFieldsStringsFragment = new SmaliMethodFieldListFragment();
        }
        if (!activity.smaliMethodsFieldsStringsFragment.isAdded()) {
            activity.smaliMethodsFieldsStringsFragment.show(activity.getSupportFragmentManager(), "navigation");
        }
        activity.smaliMethodsFieldsStringsFragment.updateUi(snapshot, title, lineNo, activity.dexVersion);
    }

    public void goTo(String text, String currentClassName) {
        if (!text.contains(";->")) {
            String targetClass = SmaliHelper.smali2OnlySlash(text);
            if (targetClass.equals(currentClassName)) {
                MpFeedback.show(activity, " You are already in this class", null);
            } else if (activity.classTree.getClassMap().get(targetClass) != null) {
                activity.openClass(targetClass);
            } else {
                showClassNotfound(targetClass);
            }
        } else {
            String[] split = text.split("->");
            String className = SmaliHelper.smali2OnlySlash(split[0]);
            String methodName = split[1];
            if (className.equals(currentClassName)) {
                UnifiedEditorFragment fragment = activity.getCurrentFragment();
                if (fragment != null) {
                    fragment.extractMethodFieldInfo(methodName);
                }
            } else if (activity.classTree.getClassMap().get(className) != null) {
                openClassWithMethod(className, methodName);
            } else {
                showClassNotfound(className);
            }
        }
    }

    public void showClassNotfound(String targetClass) {
        Notify_MT.Notify(activity, activity.getString(R.string.error), "Class not found: " + targetClass, "Close");
    }

    void openClassWithMethod(String className, String methodName) {
        activity.openClass(className);
        AppExecutors.mainHandler().postDelayed(() -> {
            UnifiedEditorFragment fragment = activity.getCurrentFragment();
            if (fragment != null) {
                fragment.extractMethodFieldInfo(methodName);
            }
        }, 500);
    }

    public void removeTabsForClass(String name, boolean isDirectory) {
        for (int i = activity.tabs.size() - 1; i >= 0; i--) {
            String tabClass = activity.tabs.get(i).className;
            if (isDirectory) {
                // Match children only: a bare startsWith(name) would also close tabs of
                // unrelated classes that merely share the prefix (com/foo vs com/foobar).
                if (tabClass.startsWith(name + "/")) {
                    activity.removeTab(i);
                }
            } else {
                if (tabClass.equals(name)) {
                    activity.removeTab(i);
                }
            }
        }
    }
}

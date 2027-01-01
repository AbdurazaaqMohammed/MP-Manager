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

class DexParkState {
    private final DexEditorActivity activity;
    DexParkState(DexEditorActivity activity) { this.activity = activity; }

    public MinimizedEditors.ParkedState createParkedStateForMinimize() {
        if (activity.session == null) return null;
        for (int i = 0; i < activity.tabs.size(); i++) {
            DexEditorActivity.EditorTab tab = activity.tabs.get(i);
            UnifiedEditorFragment fragment = activity.getFragmentAtIndex(i);
            if (fragment != null && fragment.getEditor() != null) {
                String currentText = fragment.getEditor().getText().toString();
                tab.content = currentText;
                tab.isModified = !currentText.equals(tab.originalContent);
            }
        }
        activity.session.setParked(true);
        return new ParkedDexState(
                activity.session,
                new ArrayList<>(activity.tabs),
                new ArrayList<>(activity.historyNodes),
                activity.currentTabIndex,
                activity.explorerViewPager != null ? activity.explorerViewPager.getCurrentItem() : 0,
                activity.viewPager != null && activity.viewPager.getVisibility() == View.VISIBLE,
                activity.isChanged,
                activity.isSaved);
    }

    static final class ParkedDexState implements MinimizedEditors.ParkedState {
        final DexEditorSession session;
        final List<DexEditorActivity.EditorTab> tabs;
        final List<TreeNode> history;
        final int selectedTab;
        final int explorerTab;
        final boolean editorVisible;
        final boolean changed;
        final boolean saved;

        ParkedDexState(DexEditorSession session, List<DexEditorActivity.EditorTab> tabs, List<TreeNode> history,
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

    void retainViewState() {
        if (activity.retainedView == null || activity.tabsAdapter == null) return;
        activity.retainedView.tabs.clear();
        activity.retainedView.tabs.addAll(activity.tabs);
        activity.retainedView.history.clear();
        activity.retainedView.history.addAll(activity.historyNodes);
        activity.retainedView.searchOrigins.clear();
        activity.retainedView.searchOrigins.addAll(activity.searchOrigins);
        activity.retainedView.selectedTab = activity.currentTabIndex;
        activity.retainedView.explorerTab = activity.explorerViewPager.getCurrentItem();
        activity.retainedView.editorVisible = activity.viewPager.getVisibility() == View.VISIBLE;
        activity.retainedView.changed = activity.isChanged;
        activity.retainedView.saved = activity.isSaved;
        activity.retainedView.initialized = true;
    }

    public static class EditorViewState extends ViewModel {
        final List<DexEditorActivity.EditorTab> tabs = new ArrayList<>();
        final List<TreeNode> history = new ArrayList<>();
        final List<DexTabNavigationController.SearchOrigin> searchOrigins = new ArrayList<>();
        int selectedTab = -1;
        int explorerTab;
        boolean editorVisible;
        boolean changed;
        boolean saved;
        boolean initialized;
    }
}

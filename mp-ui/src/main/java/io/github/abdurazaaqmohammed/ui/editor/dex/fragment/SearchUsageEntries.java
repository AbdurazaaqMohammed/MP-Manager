package io.github.abdurazaaqmohammed.ui.editor.dex.fragment;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.BackgroundColorSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.smali2.Smali;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.InvalidRegexDialog;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import com.android.tools.smali.dexlib2.iface.Annotation;
import com.android.tools.smali.dexlib2.iface.AnnotationElement;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.ExceptionHandler;
import com.android.tools.smali.dexlib2.iface.Field;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.MethodParameter;
import com.android.tools.smali.dexlib2.iface.TryBlock;
import com.android.tools.smali.dexlib2.iface.debug.DebugItem;
import com.android.tools.smali.dexlib2.iface.debug.SetSourceFile;
import com.android.tools.smali.dexlib2.iface.debug.StartLocal;
import com.android.tools.smali.dexlib2.iface.instruction.DualReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.WideLiteralInstruction;
import com.android.tools.smali.dexlib2.iface.reference.CallSiteReference;
import com.android.tools.smali.dexlib2.iface.reference.FieldReference;
import com.android.tools.smali.dexlib2.iface.reference.MethodHandleReference;
import com.android.tools.smali.dexlib2.iface.reference.MethodProtoReference;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.iface.reference.Reference;
import com.android.tools.smali.dexlib2.iface.reference.StringReference;
import com.android.tools.smali.dexlib2.iface.reference.TypeReference;
import com.android.tools.smali.dexlib2.iface.value.AnnotationEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.ArrayEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.EncodedValue;
import com.android.tools.smali.dexlib2.iface.value.EnumEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.FieldEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.IntEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.LongEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.MethodEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.MethodHandleEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.MethodTypeEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.StringEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.TypeEncodedValue;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedClassDef;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsFiles;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.editor.SearchHistoryStore;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.ui.common.util.CopyUtil;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.DexEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.dex.adapter.TreeAdapter;
import io.github.abdurazaaqmohammed.ui.editor.dex.model.TreeNode;
import io.github.abdurazaaqmohammed.domain.editor.dex.SharedSmaliUtils;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliHelper;
import io.github.abdurazaaqmohammed.domain.editor.dex.SmaliIndentFormatter;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.DexUsageHelper;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.Notify_MT;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.RegexGuard;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.TreeHelper;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.SmaliSearchText;
import io.github.abdurazaaqmohammed.ui.common.widget.FastScrollerRecyclerView;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.domain.editor.dex.SearchQueryParseRules;

/** W-13 pass 2 (R12): usage-search launch glue extracted from SearchFragment. Collaborator holds fragment back-ref {@code f}. Bodies byte-identical. */
public final class SearchUsageEntries {
    private final SearchFragment f;

    public SearchUsageEntries(SearchFragment fragment) {
        this.f = fragment;
    }

    /**
     * ReplaceTask: Handles global string/smali replacements.
     * This is a sensitive operation as it involves re-assembling classes.
     * It still carries some bugs which I left open people around
     */
    /**
     * Runs an exact "String" type search for the given text across the whole project.
     * Launched from the Strings tab ("Search" button), so the query is always a whole
     * string literal: searching {@code .json} must not surface {@code example.json}.
     */
    public void runStringSearch(String query) {
        if (!(f.getActivity() instanceof DexEditorActivity activity) || f.getView() == null) {
            if (f.getActivity() instanceof DexEditorActivity host) host.pendingStringSearchQuery = query;
            return;
        }
        f.searchResults = activity.searchNodes;
        f.lastSearchQuery = query;
        f.lastSearchType = "String";
        f.lastMatchCase = true;
        f.lastIsRegex = false;
        f.lastExactlyMatch = true;
        f.searchResults.clear();
        f.currentQuery = null;
        if (f.adapter != null) f.adapter.refreshVisibleNodes();
        f.updateUIState();
        new SearchFragment.SearchTask(f, query, "/", "String", true, true, false, true, false, null, false).start();
    }

    public void runMethodUsageSearch(String slashClass, String methodName, String proto, boolean includeOverrides) {
        DexEditorActivity activity = (DexEditorActivity) f.getActivity();
        if (activity == null || activity.classTree == null || methodName == null || proto == null) return;
        String declaring = DexUsageHelper.toType(slashClass);
        Set<String> defining = new HashSet<>();
        defining.add(declaring);
        if (includeOverrides) {
            try {
                List<ClassDef> all;
                synchronized (activity.classTree) {
                    all = new ArrayList<>(activity.classTree.getClassMap().values());
                }
                for (DexUsageHelper.OverrideEntry e : DexUsageHelper.findOverrides(declaring, methodName, proto, all, activity.classTree.getClassMap())) {
                    try {
                        defining.add(e.holder.getType());
                    } catch (Exception ignored) {
                    }
                }
            } catch (Exception ignored) {
            }
        }
        List<String> needles = new ArrayList<>();
        for (String d : defining) needles.add(d + "->" + methodName + "(");
        String display = "usages of " + methodName + proto;
        f.lastSearchQuery = "->" + methodName + "(";
        f.lastSearchType = "Smali";
        f.lastMatchCase = true;
        f.lastIsRegex = false;
        f.lastExactlyMatch = false;
        try {
            UiPortsFiles.searchHistoryStore().push(SearchHistoryStore.KEY_DEX, f.lastSearchQuery);
        } catch (Exception ignored) {
        }
        f.searchResults.clear();
        f.currentQuery = null;
        if (f.adapter != null) f.adapter.refreshVisibleNodes();
        f.updateUIState();
        new UsageSearchTask(f, UsageSearchTask.KIND_METHOD, needles, -1, display, "->" + methodName + "(", slashClass, methodName, proto, defining).start();
    }

    public void runOverrideSearch(String slashClass, String methodName, String proto) {
        DexEditorActivity activity = (DexEditorActivity) f.getActivity();
        if (activity == null || activity.classTree == null || methodName == null || proto == null) return;
        String display = "overrides of " + methodName + proto;
        f.lastSearchQuery = display;
        f.lastSearchType = "Smali";
        f.lastMatchCase = true;
        f.lastIsRegex = false;
        f.lastExactlyMatch = false;
        f.searchResults.clear();
        f.currentQuery = null;
        if (f.adapter != null) f.adapter.refreshVisibleNodes();
        f.updateUIState();
        new UsageSearchTask(f, UsageSearchTask.KIND_OVERRIDE, null, -1, display, methodName, slashClass, methodName, proto, null).start();
    }

    public void runFieldUsageSearch(String slashClass, String fieldName, String fieldType, int mode) {
        DexEditorActivity activity = (DexEditorActivity) f.getActivity();
        if (activity == null || activity.classTree == null || fieldName == null) return;
        String declaring = DexUsageHelper.toType(slashClass);
        List<String> needles = new ArrayList<>();
        needles.add(declaring + "->" + fieldName + ":");
        String display = mode == 1 ? "get usages of " + fieldName : mode == 2 ? "put usages of " + fieldName : "usages of " + fieldName;
        f.lastSearchQuery = "->" + fieldName + ":";
        f.lastSearchType = "Smali";
        f.lastMatchCase = true;
        f.lastIsRegex = false;
        f.lastExactlyMatch = false;
        try {
            UiPortsFiles.searchHistoryStore().push(SearchHistoryStore.KEY_DEX, f.lastSearchQuery);
        } catch (Exception ignored) {
        }
        f.searchResults.clear();
        f.currentQuery = null;
        if (f.adapter != null) f.adapter.refreshVisibleNodes();
        f.updateUIState();
        Set<String> defining = new HashSet<>();
        defining.add(declaring);
        new UsageSearchTask(f, UsageSearchTask.KIND_FIELD, needles, mode, display, "->" + fieldName + ":", slashClass, fieldName, fieldType, defining).start();
    }

    public void runClassUsageSearch(String slashClass) {
        DexEditorActivity activity = (DexEditorActivity) f.getActivity();
        if (activity == null || activity.classTree == null || slashClass == null) return;
        List<String> needles = new ArrayList<>();
        needles.add(DexUsageHelper.toType(slashClass));
        String display = "usages of " + slashClass.replace('/', '.');
        f.lastSearchQuery = DexUsageHelper.toType(slashClass);
        f.lastSearchType = "Smali";
        f.lastMatchCase = true;
        f.lastIsRegex = false;
        f.lastExactlyMatch = false;
        try {
            UiPortsFiles.searchHistoryStore().push(SearchHistoryStore.KEY_DEX, f.lastSearchQuery);
        } catch (Exception ignored) {
        }
        f.searchResults.clear();
        f.currentQuery = null;
        if (f.adapter != null) f.adapter.refreshVisibleNodes();
        f.updateUIState();
        new UsageSearchTask(f, UsageSearchTask.KIND_CLASS, needles, -1, display, DexUsageHelper.toType(slashClass), slashClass, null, null, null).start();
    }

    public void runSubclassSearch(String slashClass) {
        DexEditorActivity activity = (DexEditorActivity) f.getActivity();
        if (activity == null || activity.classTree == null || slashClass == null) return;
        String display = "subclasses of " + slashClass.replace('/', '.');
        f.lastSearchQuery = display;
        f.lastSearchType = "Class name";
        f.lastMatchCase = true;
        f.lastIsRegex = false;
        f.lastExactlyMatch = false;
        f.searchResults.clear();
        f.currentQuery = null;
        if (f.adapter != null) f.adapter.refreshVisibleNodes();
        f.updateUIState();
        new UsageSearchTask(f, UsageSearchTask.KIND_SUBCLASS, null, -1, display, DexUsageHelper.toType(slashClass), slashClass, null, null, null).start();
    }
}

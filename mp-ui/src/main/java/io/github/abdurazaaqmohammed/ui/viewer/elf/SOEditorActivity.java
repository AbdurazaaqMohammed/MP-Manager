package io.github.abdurazaaqmohammed.ui.viewer.elf;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.view.ContextThemeWrapper;
import androidx.appcompat.widget.AppCompatEditText;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsEditor;
import io.github.abdurazaaqmohammed.nativelib.ElfParser;
import io.github.abdurazaaqmohammed.re.api.Arm64Function;
import io.github.abdurazaaqmohammed.re.api.ArmFunctionDiscovery;
import io.github.abdurazaaqmohammed.re.api.DartAotParser;
import io.github.abdurazaaqmohammed.re.api.DartObjectPool;
import io.github.abdurazaaqmohammed.re.api.MultiEncodingStringScanner;
import io.github.abdurazaaqmohammed.re.api.DartFunctionInfo;
import io.github.abdurazaaqmohammed.re.api.ElfPatch;
import io.github.abdurazaaqmohammed.re.api.ElfStructureData;
import io.github.abdurazaaqmohammed.re.api.ElfStructureService;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.re.api.ElfPatchQueue;
import io.github.abdurazaaqmohammed.re.api.ElfStructureReader;
import io.github.abdurazaaqmohammed.re.api.ElfDynamicEditor;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.viewer.elf.FunctionDetailActivity;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * ELF shared-object (.so) structural editor. Displays the symbol/function table
 * of an ELF file with sort and filter controls, plus Structure/Strings/Search
 * tabs. Structure tab is active by default. Supports native ELF and Dart/Flutter
 * AOT (.so) files.
 */
public class SOEditorActivity extends BaseActivity {

    public static final String EXTRA_SO_PATH = "extra_so_path";
    public static final String EXTRA_ORIGINAL_PATH = "extra_original_path";
    public static final String EXTRA_ZIP_PATH = "zipFilePath";
    public static final String EXTRA_ZIP_ENTRY = "zipEntryPath";
    public static final String EXTRA_FUNCTION_ADDRESS = "re_function_address";
    private static final String KEY_EDIT_RESULT = "so_editor_edit_result";
    private static final String KEY_PENDING_FUNCTION_ADDRESS = "pending_function_address";
    Intent pendingEditResult;
    long pendingFunctionAddress = -1L;

    static final int TAB_STRUCTURE = 0;
    static final int TAB_FUNCTIONS = 1;
    static final int TAB_STRINGS = 2;
    static final int TAB_SEARCH = 3;

    // Sort modes
    static final int SORT_ADDRESS = 0;
    static final int SORT_NAME = 1;
    static final int SORT_SIZE = 2;

    // Filter modes (native ELF)
    static final int FILTER_ALL = 0;
    static final int FILTER_WITHOUT_PLT = 1;
    static final int FILTER_WITH_SYMBOLS = 2;
    static final int FILTER_WITHOUT_SYMBOLS = 3;
    static final int FILTER_PLT_STUBS = 4;

    // Filter modes (Dart)
    static final int DFILTER_ALL = 0;
    static final int DFILTER_NAMED = 1;
    static final int DFILTER_UNNAMED = 2;
    static final int DFILTER_ANONYMOUS = 3;


    Toolbar toolbar;
    TabLayout tabLayout;
    LinearLayout body;
    ScrollView scrollView;
    LinearLayout bottomBar;
    ImageButton saveBtn;
    LinearLayout searchBar;
    TextView metadataBar;
    AppCompatEditText searchInput;
    LinearLayout filterToolbar;
    TextView sortLabel;
    TextView filterLabel;

    String soPath;
    String originalPath;
    String zipFilePath;
    String zipEntryPath;
    String fileName;

    ElfParser elf;
    boolean loaded;
    boolean loading;

    boolean isDart;

    // Parsed function data
    List<FunctionEntry> allFunctions = new ArrayList<>();
    List<FunctionEntry> filteredFunctions = new ArrayList<>();

    // W-13 split: per-activity controllers (same package, package-private access).
    final SOEditorStringsTab stringsTab = new SOEditorStringsTab();
    final SOEditorSearchTab searchTab = new SOEditorSearchTab();
    final SOEditorStructureTab structureTab = new SOEditorStructureTab();
    final SOEditorOverlayScreens overlays = new SOEditorOverlayScreens();
    final SOEditorPatchDialogs patchDialogs = new SOEditorPatchDialogs();

    // W-13 P3: chrome, ELF load, function list and nav moved to satellites.
    final SOEditorChrome chrome = new SOEditorChrome();
    final SOEditorElfLoad elfLoad = new SOEditorElfLoad();
    final SOEditorFunctionList functionList = new SOEditorFunctionList();
    final SOEditorFunctionNav functionNav = new SOEditorFunctionNav();

    void buildUi() { chrome.buildUi(this); }
    void loadElf() { elfLoad.loadElf(this); }
    void rebuildFunctionList() { functionList.rebuildFunctionList(this); }
    void applySearchFilter(String query) { functionList.applySearchFilter(this, query); }
    void showSortMenu() { functionList.showSortMenu(this); }
    void showFilterMenu() { functionList.showFilterMenu(this); }
    void updateFilterLabel() { functionList.updateFilterLabel(this); }
    void openFunctionDetail(FunctionEntry fe, int initialTab, boolean openXrefs) { functionNav.openFunctionDetail(this, fe, initialTab, openXrefs); }
    void openDisassemblyAt(FunctionEntry fe) { functionNav.openDisassemblyAt(this, fe); }
    void showFunctionContextMenu(FunctionEntry fe) { functionNav.showFunctionContextMenu(this, fe); }
    String getFunctionMeta(String kind, long va) { return functionNav.getFunctionMeta(this, kind, va); }
    void setFunctionMeta(String kind, long va, String value) { functionNav.setFunctionMeta(this, kind, va, value); }

    // Sort state
    int sortMode = SORT_ADDRESS;
    boolean sortReverse = true;

    // Filter state
    boolean isDartMode = false;
    int filterMode = FILTER_WITHOUT_PLT;   // native default
    int dartFilterMode = DFILTER_ALL;       // dart default

    // UI
    RecyclerView functionRecycler;
    SOEditorFunctionList.FunctionAdapter functionAdapter;
    FrameLayout functionPane;
    TextView emptyView;

    int currentTab = TAB_STRUCTURE;
    boolean tabSelectionInitialized;

    public static final class FunctionEntry {
        public String name;
        public String rawName;
        public String demangledName;
        public String bindName;
        public long va;
        public long size;
        public long fileOffset;
        public String library;
        public boolean isPLT;
        public boolean isPltStub;
        public boolean hasSymbol;
        public boolean isDart;
        public boolean isAnonymous;
        public boolean isAnonymousClosure;
        public boolean isArm32;
        public boolean isThumb;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        soPath = getIntent().getStringExtra(EXTRA_SO_PATH);
        originalPath = getIntent().getStringExtra(EXTRA_ORIGINAL_PATH);
        zipFilePath = getIntent().getStringExtra(EXTRA_ZIP_PATH);
        zipEntryPath = getIntent().getStringExtra(EXTRA_ZIP_ENTRY);
        pendingFunctionAddress = getIntent().getLongExtra(EXTRA_FUNCTION_ADDRESS, -1L);
        if (savedInstanceState != null) {
            soPath = savedInstanceState.getString("so_path", soPath);
            originalPath = savedInstanceState.getString("original_path", originalPath);
            zipFilePath = savedInstanceState.getString("zip_path", zipFilePath);
            zipEntryPath = savedInstanceState.getString("zip_entry", zipEntryPath);
            pendingFunctionAddress = savedInstanceState.getLong(
                    KEY_PENDING_FUNCTION_ADDRESS, pendingFunctionAddress);
            pendingEditResult = savedInstanceState.getParcelable(KEY_EDIT_RESULT);
            if (pendingEditResult != null) {
                setEditorResult(757, pendingEditResult);
            }
        }
        fileName = soPath != null ? new File(soPath).getName() : "";

        buildUi();
        if (soPath != null && !soPath.isEmpty()) {
            loadElf();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("so_path", soPath);
        outState.putString("original_path", originalPath);
        outState.putString("zip_path", zipFilePath);
        outState.putString("zip_entry", zipEntryPath);
        outState.putLong(KEY_PENDING_FUNCTION_ADDRESS, pendingFunctionAddress);
        outState.putParcelable(KEY_EDIT_RESULT, pendingEditResult);
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean showExtra = soEditorShowExtraPref();
        if (showExtra != structureTab.extraVisible) {
            structureTab.extraVisible = showExtra;
            if (structureTab.structureBuilt && currentTab == TAB_STRUCTURE && structureTab.structureListContainer != null) {
                renderStructureTab();
            }
        }
    }


    // W-13 P1: strings tab moved to SOEditorStringsTab, xrefs sheet to SOEditorXrefsSheet.
    void buildStringTabUi() { stringsTab.buildStringTabUi(this); }
    void extractStrings() { stringsTab.extractStrings(this); }
    void rebuildStringList() { stringsTab.rebuildStringList(this); }
    private void applyStringFilterTo(List<StringEntry> list) { stringsTab.applyStringFilterTo(list); }
    private void applyStringSort(List<StringEntry> list) { stringsTab.applyStringSort(list); }
    private void scheduleStringSearch(String query) { stringsTab.scheduleStringSearch(this, query); }
    private void applyStringSearchFilter(String query) { stringsTab.applyStringSearchFilter(this, query); }
    private void renderStringList(List<StringEntry> list) { stringsTab.renderStringList(this, list); }
    private void updateStringFilterLabel() { stringsTab.updateStringFilterLabel(this); }
    private void showStringSortMenu() { stringsTab.showStringSortMenu(this); }
    private void showStringFilterMenu() { stringsTab.showStringFilterMenu(this); }
    private void showXrefsSheet(StringEntry se) { SOEditorXrefsSheet.showXrefsSheet(this, se); }
    private void refreshXrefTabs(LinearLayout tabBar, int selectedKind) { SOEditorXrefsSheet.refreshXrefTabs(this, tabBar, selectedKind); }
    private void renderXrefRows(LinearLayout container, StringEntry se, int kind,
            int onSurface, int onSurfaceVariant, int colorPrimary) { SOEditorXrefsSheet.renderXrefRows(this, container, se, kind, onSurface, onSurfaceVariant, colorPrimary); }
    private void updateXrefFooter(TextView footer, LinearLayout container, StringEntry se, int kind) { SOEditorXrefsSheet.updateXrefFooter(this, footer, container, se, kind); }


    // ========================================================================
    // Structure tab UI (additive feature)
    // ========================================================================

    // W-13 P2: structure tab moved to SOEditorStructureTab / SOEditorStructureExtras / SOEditorStructureRows.
    void buildStructureTabUi() { structureTab.buildStructureTabUi(this); }
    void renderStructureTab() { structureTab.renderStructureTab(this); }
    void applyStructureSearch(String query) { structureTab.applyStructureSearch(this, query); }
    void showEntryDetail(ElfStructureData.Entry e) { SOEditorStructureRows.showEntryDetail(this, e); }
    AlertDialog showDialog(MaterialAlertDialogBuilder builder) { return SOEditorStructureRows.showDialog(this, builder); }

    void updateSaveButtonState() {
        SOEditorShared.updateSaveButtonState(this, saveBtn, patchDialogs.savingPatches, patchQueue);
    }
    // W-13 P2: overlay screens moved to SOEditorOverlayScreens.
    void closeOverlayScreen() { overlays.closeOverlayScreen(this); }
    void updateOverlaySaveButton() { overlays.updateOverlaySaveButton(this); }
    private boolean soEditorShowExtraPref() { return overlays.soEditorShowExtraPref(this); }
    boolean soEditorReadableNamesPref() { return overlays.soEditorReadableNamesPref(this); }
    void setSoEditorReadableNamesPref(boolean readable) { overlays.setSoEditorReadableNamesPref(this, readable); }
    void showOverflowMenu(View anchor) { overlays.showOverflowMenu(this, anchor); }
    void showAddPatchDialog() { patchDialogs.showAddPatchDialog(this); }
    void renderChangesList() { overlays.renderChangesList(this); }


    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (overlays.overlayScreenView != null) {
            closeOverlayScreen();
            return;
        }
        super.onBackPressed();
    }
    // W-13 P2: patch/apply/save dialogs moved to SOEditorPatchDialogs.
    void confirmApplyPatches() { patchDialogs.confirmApplyPatches(this); }
    void showDataSheet() { patchDialogs.showDataSheet(this); }


    void reloadFromDiskInternal(boolean clearPatches) {
        if (clearPatches) {
            patchQueue.clear();
            updateSaveButtonState();
        }
        structureTab.resetState();
        loaded = false;
        loading = false;
        if (searchInput != null && searchInput.length() > 0) {
            searchInput.setText("");
        }
        if (currentTab == TAB_STRUCTURE) renderStructureTab();
        loadElf();
    }

    /** Queues a dynamic-structure patch from SoDynamicEditDialogs, replacing overlaps. */
    boolean queueDynamicPatch(ElfDynamicEditor.PreparedPatch prepared) {
        if (prepared == null || soPath == null) return false;
        try {
            File source = new File(soPath);
            long start = prepared.offset;
            long end = start + prepared.replacement.length;
            List<ElfPatch> overlapping = new ArrayList<>();
            for (ElfPatch existing : patchQueue.all()) {
                if (existing.offset < end && start < existing.endOffset()) {
                    overlapping.add(existing);
                }
            }
            for (ElfPatch existing : overlapping) {
                patchQueue.remove(existing.id);
                SOEditorShared.recordPatchRemove(overlays.patchUndoStack,
                        overlays.patchRedoStack, existing);
            }
            ElfPatch patch = patchQueue.add(source, start,
                    prepared.replacement, prepared.label);
            SOEditorShared.recordPatchAdd(overlays.patchUndoStack,
                    overlays.patchRedoStack, patch);
            updateSaveButtonState();
            updateOverlaySaveButton();
            if (currentTab == TAB_STRUCTURE) renderStructureTab();
            renderChangesList();
            MpFeedback.show(this, getString(R.string.so_editor_patch_added, patch.label),
                    bottomBar);
            return true;
        } catch (Exception e) {
            MpFeedback.show(this, getString(R.string.so_editor_patch_add_failed,
                    Exceptions.briefMessage(e)), bottomBar);
            return false;
        }
    }



    // W-13 P1: search tab methods moved to SOEditorSearchTab / SOEditorSearchScan.
    void buildSearchTabUi() { searchTab.buildSearchTabUi(this); }
    void refreshSearchStatus() { searchTab.refreshSearchStatus(this); }
    private void showSearchDialog() { searchTab.showSearchDialog(this); }
    private void updateDialogCheckboxVisibility(CheckBox check, int type) { searchTab.updateDialogCheckboxVisibility(check, type); }
    private void updateDialogHelperText(TextView helper, int type) { searchTab.updateDialogHelperText(this, helper, type); }
    private void runSearch(String query, int type, boolean matchOperandsOnly) { searchTab.runSearch(this, query, type, matchOperandsOnly); }
    void renderSearchResults(List<SOEditorSearchScan.SearchResult> results) { searchTab.renderSearchResults(this, results); }
    private LinearLayout makeSearchResultRow(SOEditorSearchScan.SearchResult r, int onSurface, int onSurfaceVariant) { return searchTab.makeSearchResultRow(this, r, onSurface, onSurfaceVariant); }


    // ---- Formatting / utils ----

    String formatHex(long v) {
        return String.format(Locale.US, "%08X", v & 0xFFFFFFFFL);
    }


    int dp(int d) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, d, getResources().getDisplayMetrics()));
    }

    // ========================================================================
    // Structure tab: lazy ELF structure data, Extra section, patch queue
    // ========================================================================


    final ElfPatchQueue patchQueue = new ElfPatchQueue();
    // String tab state moved to SOEditorStringsTab (W-13 P1); Dart cache stays (parseElf writes it).
    volatile List<DartObjectPool.DartStringEntry> cachedDartStrings = null;

    public static final class StringEntry {
        public String text;
        public String textLower;
        public String subtitle;
        public String addrHexLower;
        public long va;
        public long offset;
        public int size;
        public String section;
        public String encoding;
        public String tag;
        public int score;
        public int poolCount;
        public int indirectCount;
        public boolean hasVa;

        static StringEntry ofDartEntry(DartObjectPool.DartStringEntry de) {
            StringEntry se = new StringEntry();
            se.text = de.value;
            se.textLower = de.value.toLowerCase(Locale.ROOT);
            se.offset = de.fileOffset >= 0 ? de.fileOffset : de.refId;
            se.va = de.va;
            se.hasVa = de.va >= 0;
            se.size = de.byteLength;
            se.section = de.isVm ? "dart_vm" : "dart_iso";
            se.encoding = de.isTwoByte ? "utf16le" : "onebyte";
            se.poolCount = de.directPoolOffsets.length;
            se.indirectCount = de.indirectPoolCount;
            se.tag = MultiEncodingStringScanner.classifyTag(de.value);
            se.score = MultiEncodingStringScanner.scoreString(
                    de.value, se.poolCount > 0 || se.indirectCount > 0, false);
            long displayAddr = se.hasVa ? se.va : se.offset;
            se.addrHexLower = Long.toHexString(displayAddr);
            StringBuilder sub = new StringBuilder();
            sub.append(se.hasVa ? "VA " : "OFF ")
               .append(String.format(Locale.US, "%08X", displayAddr & 0xFFFFFFFFL))
               .append(" · ").append(se.size).append(" B")
               .append(" · ").append(se.section)
               .append(" · ").append(se.encoding);
            if (se.poolCount > 0) {
                sub.append(" · pool=").append(se.poolCount);
            } else if (se.indirectCount > 0) {
                sub.append(" · indirect=").append(se.indirectCount);
                if (!de.indirectOwner.isEmpty()) sub.append(" (").append(de.indirectOwner).append(')');
            }
            if (!MultiEncodingStringScanner.TAG_TEXT.equals(se.tag)) {
                sub.append(" · ").append(se.tag);
            }
            se.subtitle = sub.toString();
            return se;
        }

        static StringEntry ofHit(MultiEncodingStringScanner.Hit h) {
            StringEntry se = new StringEntry();
            se.text = h.text;
            se.textLower = h.text.toLowerCase(Locale.ROOT);
            se.offset = h.fileOffset;
            se.va = h.hasVa ? h.va : -1;
            se.hasVa = h.hasVa;
            se.size = h.byteLength;
            se.section = h.section;
            se.encoding = h.encoding;
            se.tag = h.tag;
            se.score = h.score;
            long displayAddr = se.hasVa ? se.va : se.offset;
            se.addrHexLower = Long.toHexString(displayAddr);
            StringBuilder sub = new StringBuilder();
            sub.append(se.hasVa ? "VA " : "OFF ")
               .append(String.format(Locale.US, "%08X", displayAddr & 0xFFFFFFFFL))
               .append(" · ").append(se.size).append(" B")
               .append(" · ").append(se.section)
               .append(" · ").append(se.encoding);
            if (!MultiEncodingStringScanner.TAG_TEXT.equals(se.tag)) {
                sub.append(" · ").append(se.tag);
            }
            se.subtitle = sub.toString();
            return se;
        }
    }
}

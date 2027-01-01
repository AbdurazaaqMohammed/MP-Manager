package io.github.abdurazaaqmohammed.ui.editor.core;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.domain.editor.EditorSession;
import io.github.abdurazaaqmohammed.feature.editor.ColorPreviewLanguageWrapper;
import io.github.abdurazaaqmohammed.feature.editor.CustomSyntaxManager;
import io.github.abdurazaaqmohammed.feature.editor.SyntaxApplyPolicy;
import io.github.abdurazaaqmohammed.ui.editor.arsc.ArscTextActivity;
import io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.symbols.SoraSymbolActionHost;
import io.github.abdurazaaqmohammed.ui.editor.symbols.SymbolDrawerMigration;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.zerostudio.idea.widget.editor.symbolinput.v2.SymbolDrawerView;
import io.github.rosemoe.sora.lang.Language;
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage;
import io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry;
import io.github.rosemoe.sora.widget.CodeEditor;
import io.github.abdurazaaqmohammed.ui.editor.dex.fragment.SmaliMethodFieldListFragment;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliCursorUtils;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.CustomAutoComplete;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.EditorPositionManager;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import io.github.abdurazaaqmohammed.ui.editor.core.TextActionWindow;

public class UnifiedEditorFragment extends Fragment implements SmaliMethodFieldListFragment.DialogLineNumberListener {

    public static final int TYPE_TEXT = -1;
    public static final int TYPE_SMALI = 0;
    public static final int TYPE_JAVA = 1;

    // Storage key for editor search history; string preserved across the domain store switch.
    static final String KEY_EDITOR_SEARCH = "editor_search_history";

    CodeEditor editor;
    TextActionWindow currentActionWindow;
    String lastMenuOrderSnapshot;
    final ActivityResultLauncher<Intent> externalEditorLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> UnifiedEditorLauncherOps.onExternalEditorResult(this, result));
    String pendingExportSyntaxScope;
    String pendingExportSyntaxLabel;
    boolean pendingExportSyntaxCustom;
    boolean pendingExportAsMtsx;
    final ActivityResultLauncher<Intent> syntaxExportLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> UnifiedEditorLauncherOps.onSyntaxExportResult(this, result));
    @Nullable
    Runnable pendingSyntaxImportRefresh;
    final ActivityResultLauncher<Intent> syntaxImportLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> UnifiedEditorLauncherOps.onSyntaxImportResult(this, result));
    LinearLayout searchPanel, replacePanel, linearHeader;
    SymbolDrawerView symbolInputView;
    SoraSymbolActionHost symbolActionHost;
    TextInputLayout searchInputLayout;
    EditText searchInput, replaceInput;
    View btnSearchPrev, btnSearchNext, btnReplaceToggle, btnSearchMenu, btnStopSearch;
    MaterialButton btnReplaceAll;
    //private SymbolInputView symbolInput;
    ProgressBar loadingProgress;
    TextView textviewLineNo, methodName, textviewLeft;
    //private View symbolInputContainer;

    String className = "";
    String title = "";
    // Real file name backing this editor, used to auto-detect the syntax.
    String fileName = null;
    // Syntax request bookkeeping: scope requested last, worker generation and the
    // language actually live on the editor. The policy must decide from the real
    // editor state instead of a recorded scope alone, otherwise a scope that
    // matches a previous request is never re-applied after the editor view is
    // recreated (config change) or after a dropped/failed async load, which left
    // XML/AndroidManifest.xml intermittently without highlighting.
    final SyntaxApplyPolicy syntaxPolicy = new SyntaxApplyPolicy();
    int type = TYPE_TEXT;
    boolean isSmali = false;
    String initialContentText;
    // shortcut: legacy dirty flag for non-DEX text editors only.
    // PagedTextEditorActivity still calls markSaved(). DEX smali tabs
    // use isBusinessDirty(); do not read this flag on the DEX path.
    boolean saved = true;
    boolean axml = false;
    /** ARSC resource editor uses a dedicated MT Manager-style highlighter, not generic XML. */
    boolean arscResourceSyntax = false;

    boolean matchCase = false, regex = false, wholeWord = false, replaceMode = false;
    String lastSearchQuery;
    Integer lastSearchType;
    boolean lastIgnoreCase;
    int pendingReplaceGeneration = 0;
    final List<int[]> navigationHistory = new ArrayList<>();
    int historyPointer = -1;
    boolean isNavigating = false;

    boolean isClosing = false, isReload = false, isInitializing = true, contentApplied = false;
    EditorPositionManager positionManager;
    UiStorePort.Store editorPrefs, sharedPreferences;
    UiStorePort.Store.Editor preferencesEditor;
    PackageManager packageManager;
    String savedFont = "normal";
    SmaliCursorUtils.MethodInfo currentMethodInfo;

    /** Signature of the editor theme state this fragment last applied (epoch diff). */
    String appliedThemeSignature;
    /** Registry backing the currently live TextMate language (null = global). */
    ThemeRegistry lastTextMateRegistry;

    public interface EditorCallback {
        void onContentModified(String className);
        void onUndoRedoChanged(boolean canUndo, boolean canRedo);
        void onReloadRequested();
        default boolean supportsReload() { return true; }
        default void onReloadWithCharset(String charset) { onReloadRequested(); }
        default void onCharsetChanged(String charset) { }
        default boolean supportsCharset() { return false; }
        default boolean supportsAxmlMode() { return false; }
        void onCloseRequested();
        void onPreferencesRequested();
        default boolean isAxmlMode() { return false; }
        default void onToggleAxmlMode() { }
        default void onSaveAsPlainRequested() { }
        default void onSaveAsAxmlRequested() { }
    }
    EditorCallback callback;

    public static void deliverCompletedJsonTranslation(@Nullable String path, @Nullable String jsonText) { UnifiedEditorLauncherOps.deliverCompletedJsonTranslation(path, jsonText); }

    java.io.File pendingJsonTranslationFile;
    final ActivityResultLauncher<Intent> jsonTranslationLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> UnifiedEditorLauncherOps.onJsonTranslationResult(this, result));

    public static UnifiedEditorFragment newInstance(String className, String title, String content, int type) {
        UnifiedEditorFragment fragment = new UnifiedEditorFragment();
        Bundle args = new Bundle();
        args.putString("className", className != null ? className : "");
        args.putString("title", title != null ? title : "");
        args.putString("content", content);
        args.putInt("type", type);
        fragment.setArguments(args);
        return fragment;
    }

    public void setCallback(EditorCallback callback) { this.callback = callback; }

    /** Updates cached class identity and header title when a class/package is renamed. */
    public void updateClassInfo(String newClassName, String newTitle) {
        this.className = newClassName != null ? newClassName : "";
        this.title = newTitle != null ? newTitle : "";
        if (getArguments() != null) {
            getArguments().putString("className", this.className);
            getArguments().putString("title", this.title);
        }
        if (textviewLeft != null) {
            textviewLeft.setText(!TextUtils.isEmpty(this.title) ? this.title : getString(R.string.ellipsis));
        }
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getArguments() != null) {
            className = getArguments().getString("className", "");
            title = getArguments().getString("title", "");
            initialContentText = getArguments().getString("content");
            type = getArguments().getInt("type", TYPE_TEXT);
        }
        isSmali = (type == TYPE_SMALI);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        SymbolDrawerMigration.migrate(requireContext());
        isInitializing = true;
        contentApplied = false;
        View view = inflater.inflate(R.layout.fragment_unified_editor, container, false);
        UnifiedEditorViewInitOps.initViews(this, view);
        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        UnifiedEditorViewInitOps.initializeLogic(this);
    }

    @Override
    public void onResume() {
        super.onResume();
        loadBottomBarFunctions();
        maybeApplyThemeInPlace();
        applyPreferences();
        UnifiedEditorSyntaxUiOps.reloadActionWindowIfMenuOrderChanged(this);
        UnifiedEditorLauncherOps.onResume(this);
    }

    TextView statusCursorBtn;
    TextView statusEolBtn;
    TextView statusCharsetBtn;

    void updateInteractiveStatusStrip() { UnifiedEditorStatusOps.updateInteractiveStatusStrip(this); }

    /**
     * Refresh entry point used by TextEditorActivity after tab switches and
     * encoding changes. Delegates to the interactive strip update and keeps
     * the EOL control enabled state in sync with editor editability.
     */
    public void refreshStatusStrip() { UnifiedEditorStatusOps.refreshStatusStrip(this); }

    public boolean consumePendingNavigation() { return UnifiedEditorSmaliNavOps.consumePendingNavigation(this); }

    // ---------- in-place theme refresh (theme pack v2) ----------

    public void applyThemeInPlace() { UnifiedEditorSyntaxUiOps.applyThemeInPlace(this); }

    public void maybeApplyThemeInPlace() { UnifiedEditorSyntaxUiOps.maybeApplyThemeInPlace(this); }

    /**
     * Per-editor TextMate registry when the pack ships syntax categories:
     * built from the host-owned merged theme (base editor theme + pack
     * selectors) so pack token colors are enforced without touching the
     * global registry. Null = keep the plain global registry path.
     */

    public void applyPreferences() { UnifiedEditorSyntaxUiOps.applyPreferences(this); }

    static void syncLanguageTabSize(Language lang, int tabSize) {
        if (lang instanceof ColorPreviewLanguageWrapper) {
            lang = ((ColorPreviewLanguageWrapper) lang).getDelegate();
        }
        if (lang instanceof CustomAutoComplete) {
            lang = ((CustomAutoComplete) lang).getWrappedLanguage();
        }
        if (lang instanceof TextMateLanguage) {
            ((TextMateLanguage) lang).setTabSize(tabSize);
        }
    }

    /** Use the current editor preference throughout initialization; retain the legacy fallback. */
    public static boolean resolveShowLineNumbers(UiStorePort.Store editorPrefs) {
        return editorPrefs.getBoolean("pref_show_line_numbers",
                editorPrefs.getBoolean("show_line_numbers", true));
    }

    public CodeEditor getEditor() { return editor; }

    EditorSession businessSession;
    SoraEditorBinding soraBinding;

    public void bindEditorSession(EditorSession session) { UnifiedEditorSessionOps.bindEditorSession(this, session); }

    public void attachSessionAndProject(EditorSession session, CharSequence text,
            boolean recordPosition) { UnifiedEditorSessionOps.attachSessionAndProject(this, session, text, recordPosition); }

    public EditorSession editorSession() { return businessSession; }

    public boolean undoFromBusiness() { return UnifiedEditorSessionOps.undoFromBusiness(this); }

    public boolean redoFromBusiness() { return UnifiedEditorSessionOps.redoFromBusiness(this); }

    public boolean canUndoFromBusiness() { return UnifiedEditorSessionOps.canUndoFromBusiness(this); }

    public boolean canRedoFromBusiness() { return UnifiedEditorSessionOps.canRedoFromBusiness(this); }

    public boolean isBusinessDirty() { return UnifiedEditorSessionOps.isBusinessDirty(this); }

    public void projectFromDocument() { UnifiedEditorSessionOps.projectFromDocument(this); }

    public String getCode() { return editor.getText().toString(); }
    public String getClassName() { return className; }
    public int getType() { return type; }
    public boolean isSmaliFile() { return isSmali; }
    public void setClosing(boolean closing) { this.isClosing = closing; }

    public void setText(CharSequence text) { UnifiedEditorSessionOps.setText(this, text); }

    public boolean replaceTextUndoable(CharSequence text) { return UnifiedEditorSessionOps.replaceTextUndoable(this, text); }

    boolean largeFileMode;
    boolean hasUltraLongLine;
    @Nullable
    Boolean sessionWordWrapOverride;
    @Nullable
    Boolean lastObservedPrefWordWrap;

    public void setLargeFileMode(boolean large) { UnifiedEditorLargeFileHelper.setLargeFileMode(this, large); }

    public void setLargeFileMode(boolean large, boolean longLine) { UnifiedEditorLargeFileHelper.setLargeFileMode(this, large, longLine); }

    public void setAxml(boolean axml) { this.axml = axml; }

    public boolean isAxml() { return axml; }

    // shortcut: kept for PagedTextEditorActivity, the last non-DEX caller.
    // Remove when that lane migrates to the business session dirty state.
    public void markSaved() { saved = true; }

    private void recordPosition(int line, int col) { UnifiedEditorNavigationOps.recordPosition(this, line, col); }

    public boolean canGoBack() { return historyPointer > 0; }
    public boolean canGoForward() { return historyPointer < navigationHistory.size() - 1; }

    public void navigateHistory(boolean forward) { UnifiedEditorNavigationOps.navigateHistory(this, forward); }

        public void showSearchPanel() { searchPanel.setVisibility(View.VISIBLE); }

    public void jumpToStartOfLine() { UnifiedEditorNavigationOps.jumpToStartOfLine(this); }

    public void jumpToEndOfLine() { UnifiedEditorNavigationOps.jumpToEndOfLine(this); }

    public void loadBottomBarFunctions() { UnifiedEditorBottomBarOps.loadBottomBarFunctions(this); }

    @Override
    public void onDestroyView() {
        if (symbolInputView != null) {
            symbolInputView.setOnSymbolActionListener(null);
            symbolInputView.setOnOpenManagerListener(null);
            symbolInputView.setOnOpenSettingsListener(null);
        }
        symbolActionHost = null;
        symbolInputView = null;
        // Detach the business binding with the view. Sora history stays off;
        // detach never re-enables it.
        if (soraBinding != null) {
            soraBinding.detach();
            soraBinding = null;
        }
        businessSession = null;
        // The editor view that held the applied syntax language is going away.
        // Forget the applied record so a recreated view (FragmentStateAdapter
        // page switching keeps the fragment instance while recreating views)
        // re-applies the requested scope instead of being deduped away, and
        // clear the stale view reference so an in-flight grammar load can never
        // attach a language to a destroyed editor (the completion callback
        // re-checks editor/isAdded and drops into a retryable state instead).
        syntaxPolicy.onViewDestroyed();
        contentApplied = false;
        editor = null;
        super.onDestroyView();
    }

    public void showEditMenu(View anchor) { EditorLineActionOps.showEditMenu(this, anchor); }

    public void formatCurrentDocument() { EditorLineActionOps.formatCurrentDocument(this); }

    public void cleanControlFlow() { EditorLineActionOps.cleanControlFlow(this); }

    public void compressCurrentDocument() { EditorLineActionOps.compressCurrentDocument(this); }

    static final class SyntaxEntry {
        final String label;
        @Nullable final String scope;
        final boolean custom;

        SyntaxEntry(@NonNull String label, @Nullable String scope, boolean custom) {
            this.label = label;
            this.scope = scope;
            this.custom = custom;
        }
    }

    static final class SyntaxRowHolder {
        final RadioButton radio;
        final ImageButton btnExport;
        final ImageButton btnDelete;

        SyntaxRowHolder(RadioButton radio, ImageButton btnExport, ImageButton btnDelete) {
            this.radio = radio;
            this.btnExport = btnExport;
            this.btnDelete = btnDelete;
        }
    }

    public void showSyntaxDialog() { UnifiedEditorDialogHelper.showSyntaxDialog(this); }

    ImageButton createSyntaxActionButton(@NonNull Context context, int iconRes,
            int contentDescRes, int iconColor, int borderlessBgRes) {
        return UnifiedEditorSyntaxDialogOps.createSyntaxActionButton(this, context, iconRes,
                contentDescRes, iconColor, borderlessBgRes);
    }

    void showExportFormatDialog(@NonNull SyntaxEntry entry) { UnifiedEditorSyntaxDialogOps.showExportFormatDialog(this, entry); }

    void confirmDeleteSyntax(@NonNull SyntaxEntry entry, @NonNull List<SyntaxEntry> entries,
            @NonNull int[] selectedIndex, @NonNull ArrayAdapter<SyntaxEntry> adapter) { UnifiedEditorSyntaxDialogOps.confirmDeleteSyntax(this, entry, entries, selectedIndex, adapter); }

    @NonNull
    static List<SyntaxEntry> buildVisibleSyntaxEntries(@NonNull Context context) { return UnifiedEditorSyntaxCatalog.buildVisibleSyntaxEntries(context); }

    @Nullable
    String currentEffectiveScope(@NonNull Context context) {
        if (syntaxPolicy.currentGeneration() == 0 && isSmali) {
            return CustomSyntaxManager.isBuiltInHidden(context, "Smali") ? null : "source.smali";
        }
        return syntaxPolicy.requestedScope();
    }

    static int indexOfSyntaxScope(@NonNull List<SyntaxEntry> entries, @Nullable String scope) { return UnifiedEditorSyntaxCatalog.indexOfSyntaxScope(entries, scope); }

    static int dpToPx(@NonNull Context context, int dp) { return UnifiedEditorSyntaxCatalog.dpToPx(context, dp); }

    static int resolveThemeResource(@NonNull Context context, int attr) { return UnifiedEditorSyntaxCatalog.resolveThemeResource(context, attr); }

    static int resolveThemeColor(@NonNull Context context, int attr, int fallback) { return UnifiedEditorSyntaxCatalog.resolveThemeColor(context, attr, fallback); }

    public void setFileName(String name) { UnifiedEditorSyntaxApplyOps.setFileName(this, name); }

    /**
     * Enables the dedicated highlighting for the ARSC resource editor. Only
     * ArscTextActivity calls this; ordinary XML files keep their normal syntax.
     */
    public void setArscResourceSyntax(boolean enabled) { UnifiedEditorSyntaxApplyOps.setArscResourceSyntax(this, enabled); }

    /** Re-detects and applies highlighting from the current file name / axml flag. */
    public void applyAutoSyntax() { UnifiedEditorSyntaxApplyOps.applyAutoSyntax(this); }

    public void applySyntax(String scope) { UnifiedEditorSyntaxApplyOps.applySyntax(this, scope); }

    /** Language + the TextMate registry it was built against (null registry = global). */

    /** Releases a fully loaded language that will never be attached to an editor. */

    public void showJumpToLineDialog() { UnifiedEditorDialogOps.showJumpToLineDialog(this); }

    public void showStatistics() { UnifiedEditorDialogOps.showStatistics(this); }

    void setClipboard(CharSequence text) { EditorClipboardOps.setClipboard(requireContext(), text); }

    CharSequence getClipboard() { return EditorClipboardOps.getClipboard(requireContext()); }

        public void navigateTo(int lineNum, String query) { navigateTo(lineNum, -1, query); }

    public void navigateToLine(int lineNum, int column) { UnifiedEditorNavigationOps.navigateToLine(this, lineNum, column); }

    public void navigateTo(final int lineNum, final int column, final String query) { UnifiedEditorNavigationOps.navigateTo(this, lineNum, column, query); }

    public void showMethodFieldList() { UnifiedEditorSmaliNavOps.showMethodFieldList(this); }

    public void extractMethodFieldInfo(final String target) { UnifiedEditorSmaliNavOps.extractMethodFieldInfo(this, target); }

    @Override
    public void _updateEditorLineNumber(String lineNumber) { UnifiedEditorSmaliNavOps.updateEditorLineNumber(this, lineNumber); }

    class TextActionCallback implements TextActionWindow.ItemClickCallBack {
        private final String currentClassName;
        TextActionCallback(String className) { this.currentClassName = className; }

        @Override
        public io.github.abdurazaaqmohammed.ui.editor.core.TextActionGoToHelper.GoToCapability getGoToCapability() {
            return UnifiedEditorTextActionOps.getGoToCapability(UnifiedEditorFragment.this);
        }

        @Override
        public void onClickGoTo(View view, String text) {
            UnifiedEditorTextActionOps.onClickGoTo(UnifiedEditorFragment.this, currentClassName, view, text);
        }

        private void notifyGoToDexOnly(Activity activity) {
            UnifiedEditorTextActionOps.notifyGoToDexOnly(activity);
        }

        private void handleTraceStringClick(View view, String text, String currentClassName) {
            UnifiedEditorTextActionOps.handleTraceStringClick(UnifiedEditorFragment.this, currentClassName, view, text);
        }

        @Override
        public void onClickTranslate(View view, String text) {
            UnifiedEditorTextActionOps.onClickTranslate(UnifiedEditorFragment.this, view, text);
        }

        @Override
        public void onLongClickTranslate(View view) { showAvailableTranslationDlg(); }
    }

    /** Test seam: when set, supplies PROCESS_TEXT resolvers instead of querying the package manager (emulator has no resolver). */
    @VisibleForTesting
    static Supplier<List<ResolveInfo>> translationServicesOverrideForTest;

    private void showAvailableTranslationDlg() { UnifiedEditorTranslationOps.showAvailableTranslationDlg(this); }

    public static void clearCache() { EditorTextMateOps.clearCache(); }

    public String getCurrentLineSmaliInstruction() { return UnifiedEditorSmaliNavOps.getCurrentLineSmaliInstruction(this); }

    public void searchFor(String query, boolean useRegex, boolean matchCase) { UnifiedEditorSearchOps.searchFor(this, query, useRegex, matchCase); }

    public void showFileMenu(View anchor) { UnifiedEditorFileMenuOps.showFileMenu(this, anchor); }

}